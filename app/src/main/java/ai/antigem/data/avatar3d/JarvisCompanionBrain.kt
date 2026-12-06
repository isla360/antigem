package ai.antigem.data.avatar3d

import android.app.Application
import ai.antigem.data.daemon.IdeDaemonManager
import ai.antigem.data.jarvis.JarvisController
import ai.antigem.data.jarvis.JarvisController.Phase
import ai.antigem.data.jarvis.JarvisManagers
import ai.antigem.data.jarvis.JarvisPreferences
import ai.antigem.data.jarvis.JarvisTasks
import ai.antigem.data.jarvis.JarvisVoice
import ai.antigem.data.local.LocalEnvironmentManager
import ai.antigem.data.remote.AgyHubClient
import ai.antigem.data.voice.AgyVoiceCall
import ai.antigem.domain.model.AgentKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Coordinates the autonomous Jarvis 3D companion state across voice turns, live full-duplex calls,
 * background tasks, missions/plans, and web research without attaching to the user's project chat.
 */
object JarvisCompanionBrain {

    enum class AvatarPose {
        IDLE,
        LISTENING,
        SPEAKING,
        WORKING_LAPTOP,
        SEARCHING_WEB,
        ALERT_DONE
    }

    enum class WindowMode {
        MINI,
        CHAT_WINDOW
    }

    data class ChatEntry(
        val key: String,
        val isUser: Boolean,
        val text: String,
        val isLiveCaption: Boolean = false,
        val isDivider: Boolean = false
    )

    data class CompanionState(
        val pose: AvatarPose = AvatarPose.IDLE,
        val voiceLevel: Float = 0f,
        val micLevel: Float = 0f,
        val liveCallActive: Boolean = false,
        val liveCallPhase: AgyVoiceCall.Phase = AgyVoiceCall.Phase.IDLE,
        val liveCallMuted: Boolean = false,
        val latestBubble: String = "",
        val bubbleIsUser: Boolean = false,
        val statusLabel: String = "",
        val activeTasks: Int = 0,
        val stalledTasks: Int = 0,
        val needsAttention: Boolean = false
    )

    private val WEB_KEYWORDS = Regex(
        "(?i)(web|search|online|internet|browser|fetch|http|github|research|lookup|بحث|ويب|إنترنت|نت|ابحث)"
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var attached = false
    private var lastKnownDoneIds = emptySet<String>()
    private var donePulseUntil = 0L

    private val _state = MutableStateFlow(CompanionState())
    val state: StateFlow<CompanionState> = _state.asStateFlow()

    val windowMode = MutableStateFlow(WindowMode.MINI)
    val liveCallOwnedByJarvis = MutableStateFlow(false)

    private val tickerLevel = MutableStateFlow(0f to 0f)
    private val dismissedBubbleKey = MutableStateFlow("")
    private val bubbleExpiryTick = MutableStateFlow(0L)
    private var trackedBubbleText = ""
    private var idleBubbleAt = 0L
    private var bubbleExpiryJob: Job? = null
    private val hub by lazy { AgyHubClient() }

    fun attach(@Suppress("UNUSED_PARAMETER") application: Application) {
        if (attached) return
        attached = true

        // Monitor active state and emit smooth 45ms voice/mic levels during speaking or listening.
        scope.launch {
            while (isActive) {
                val p = JarvisController.phase.value
                val callSt = AgyVoiceCall.state.value
                val activeAudio = p == Phase.LISTENING || p == Phase.SPEAKING ||
                    (callSt.active && (callSt.agentSpeaking || callSt.userSpeaking))
                if (activeAudio) {
                    val vLvl = when {
                        callSt.active && callSt.agentSpeaking -> AgyVoiceCall.voiceLevel.value
                        JarvisVoice.speaking.value -> JarvisVoice.level.value
                        p == Phase.SPEAKING -> JarvisController.level()
                        else -> 0f
                    }.coerceIn(0f, 1f)
                    val mLvl = when {
                        callSt.active && callSt.userSpeaking -> AgyVoiceCall.micLevel.value
                        p == Phase.LISTENING -> JarvisController.level()
                        else -> 0f
                    }.coerceIn(0f, 1f)
                    tickerLevel.value = vLvl to mLvl
                    delay(45)
                } else {
                    if (tickerLevel.value.first != 0f || tickerLevel.value.second != 0f) {
                        tickerLevel.value = 0f to 0f
                    }
                    delay(180)
                }
            }
        }

        // Core state aggregator.
        scope.launch {
            val controllerFlow = combine(
                JarvisController.phase,
                JarvisController.steps,
                JarvisController.heard,
                JarvisController.said,
                JarvisController.mcpProblem
            ) { phase, steps, heard, said, mcpProblem ->
                ControllerSnap(phase, steps, heard, said, mcpProblem)
            }

            val callAndLevelsFlow = combine(
                AgyVoiceCall.state,
                tickerLevel,
                JarvisTasks.tasks,
                JarvisController.log
            ) { callState, levels, tasks, log ->
                EnvSnap(callState, levels.first, levels.second, tasks, log)
            }

            combine(controllerFlow, callAndLevelsFlow, dismissedBubbleKey, bubbleExpiryTick) { ctrl, env, dismissed, _ ->
                val callSt = env.callState
                if (callSt.phase == AgyVoiceCall.Phase.IDLE && liveCallOwnedByJarvis.value) {
                    liveCallOwnedByJarvis.value = false
                }

                val tasks = env.tasks
                val activeTasksList = tasks.filter { it.active }
                val activeCount = activeTasksList.size
                val stalledCount = activeTasksList.count { it.state == JarvisTasks.State.STALLED }
                val needsAttention = ctrl.mcpProblem || activeTasksList.any { it.state.needsUser } || stalledCount > 0

                val doneIds = tasks.filter { it.state == JarvisTasks.State.DONE }.map { it.id }.toSet()
                if (lastKnownDoneIds.isNotEmpty() && (doneIds - lastKnownDoneIds).isNotEmpty()) {
                    donePulseUntil = System.currentTimeMillis() + 8000L
                }
                lastKnownDoneIds = doneIds

                val stepText = ctrl.steps.lastOrNull()?.text.orEmpty()
                val newestTask = activeTasksList.firstOrNull()
                val taskSummary = newestTask?.let {
                    listOf(it.title, it.note.takeIf { n -> n.isNotBlank() && n != "Working" })
                        .filterNotNull()
                        .joinToString(" · ")
                }.orEmpty()
                val combinedWorkText = "$stepText $taskSummary"

                val pose = when {
                    (callSt.active && callSt.agentSpeaking) || ctrl.phase == Phase.SPEAKING -> AvatarPose.SPEAKING
                    (callSt.active && callSt.userSpeaking) || ctrl.phase == Phase.LISTENING -> AvatarPose.LISTENING
                    (ctrl.phase == Phase.THINKING || activeCount > 0) && WEB_KEYWORDS.containsMatchIn(combinedWorkText) -> AvatarPose.SEARCHING_WEB
                    ctrl.phase == Phase.THINKING || activeCount > 0 || (callSt.active && callSt.phase == AgyVoiceCall.Phase.CONNECTING) -> AvatarPose.WORKING_LAPTOP
                    needsAttention || System.currentTimeMillis() < donePulseUntil -> AvatarPose.ALERT_DONE
                    else -> AvatarPose.IDLE
                }

                val lastCallLine = callSt.lines.lastOrNull()
                val lastLogLine = env.log.lastOrNull { it.first != JarvisController.LOG_DIVIDER }

                var bubbleText = ""
                var bubbleIsUser = false
                when {
                    callSt.active && lastCallLine != null && lastCallLine.text.isNotBlank() -> {
                        bubbleText = lastCallLine.text.trim()
                        bubbleIsUser = lastCallLine.role == AgyVoiceCall.Role.USER
                    }
                    ctrl.phase == Phase.LISTENING && ctrl.heard.isNotBlank() -> {
                        bubbleText = ctrl.heard.trim()
                        bubbleIsUser = true
                    }
                    ctrl.phase == Phase.SPEAKING && ctrl.said.isNotBlank() -> {
                        bubbleText = ctrl.said.trim()
                        bubbleIsUser = false
                    }
                    pose == AvatarPose.SEARCHING_WEB || pose == AvatarPose.WORKING_LAPTOP -> {
                        bubbleText = stepText.ifBlank { taskSummary }
                        bubbleIsUser = false
                    }
                    needsAttention && stalledCount > 0 -> {
                        bubbleText = activeTasksList.firstOrNull { it.state == JarvisTasks.State.STALLED }?.title.orEmpty()
                        bubbleIsUser = false
                    }
                    lastLogLine != null && System.currentTimeMillis() - (JarvisPreferences.lastActivityAt.value) < 30_000L -> {
                        bubbleText = lastLogLine.second.trim()
                        bubbleIsUser = lastLogLine.first == "You"
                    }
                }

                val rawBubble = bubbleText.trim().take(160)
                val stablePose = (pose == AvatarPose.IDLE || pose == AvatarPose.ALERT_DONE) && !callSt.active
                val now = System.currentTimeMillis()
                val finalBubble = when {
                    rawBubble.isBlank() -> {
                        trackedBubbleText = ""
                        idleBubbleAt = 0L
                        bubbleExpiryJob?.cancel()
                        ""
                    }
                    rawBubble == dismissed -> {
                        bubbleExpiryJob?.cancel()
                        ""
                    }
                    !stablePose -> {
                        trackedBubbleText = rawBubble
                        idleBubbleAt = 0L
                        bubbleExpiryJob?.cancel()
                        rawBubble
                    }
                    else -> {
                        if (trackedBubbleText != rawBubble || idleBubbleAt == 0L) {
                            trackedBubbleText = rawBubble
                            idleBubbleAt = now
                            bubbleExpiryJob?.cancel()
                            bubbleExpiryJob = scope.launch {
                                delay(6_050L)
                                bubbleExpiryTick.value += 1L
                            }
                        }
                        if (now - idleBubbleAt >= 6_000L) "" else rawBubble
                    }
                }

                val statusLabel = when {
                    callSt.active && callSt.phase != AgyVoiceCall.Phase.LIVE -> callSt.statusText
                    stepText.isNotBlank() -> stepText
                    taskSummary.isNotBlank() -> taskSummary
                    else -> ""
                }

                CompanionState(
                    pose = pose,
                    voiceLevel = env.voiceLevel,
                    micLevel = env.micLevel,
                    liveCallActive = callSt.active,
                    liveCallPhase = callSt.phase,
                    liveCallMuted = callSt.muted,
                    latestBubble = finalBubble,
                    bubbleIsUser = bubbleIsUser,
                    statusLabel = statusLabel.take(90),
                    activeTasks = activeCount,
                    stalledTasks = stalledCount,
                    needsAttention = needsAttention
                )
            }.collect { _state.value = it }
        }
    }

    private data class ControllerSnap(
        val phase: Phase,
        val steps: List<JarvisController.Step>,
        val heard: String,
        val said: String,
        val mcpProblem: Boolean
    )

    private data class EnvSnap(
        val callState: AgyVoiceCall.State,
        val voiceLevel: Float,
        val micLevel: Float,
        val tasks: List<JarvisTasks.Task>,
        val log: List<Pair<String, String>>
    )

    fun toggleLiveCall(context: android.content.Context) {
        if (AgyVoiceCall.state.value.active) {
            AgyVoiceCall.end()
            liveCallOwnedByJarvis.value = false
            return
        }
        if (JarvisController.isAttached && !JarvisController.hasMic()) {
            JarvisController.showProblem("Allow microphone permission first")
            return
        }
        liveCallOwnedByJarvis.value = true
        AgyVoiceCall.start(context.applicationContext, "Jarvis 3D Live") {
            prepareJarvisLiveChat()
        }
        AgyVoiceCall.setMinimized(true)
    }

    private suspend fun prepareJarvisLiveChat(): Pair<String, Int> {
        val vm = JarvisController.vm
        val model = JarvisPreferences.modelId.value.ifBlank { vm.agyBackend.selectedModelId.value }
        val modelEnum = AgyHubClient.resolveModelEnum(model)
        val rawWs = IdeDaemonManager.activeProject.value?.path
            ?: LocalEnvironmentManager.getHomeDir(JarvisController.app).absolutePath
        val ws = if (rawWs.startsWith("file://")) rawWs else "file://$rawWs"

        val existing = JarvisPreferences.currentChatId.value
            .takeIf { it.isNotBlank() && JarvisPreferences.currentChatAgent.value == AgentKind.AGY.name }

        val id = if (existing != null) {
            val known = vm.agyBackend.conversations.value.any { it.id == existing }
            if (!known) {
                val res = hub.startCascade(existing, modelEnum, ws)
                val err = res.exceptionOrNull()?.message
                if (res.isFailure && err?.contains("already exists", ignoreCase = true) != true) {
                    val fresh = UUID.randomUUID().toString()
                    hub.startCascade(fresh, modelEnum, ws).getOrThrow()
                    JarvisPreferences.currentChatId.set(fresh)
                    JarvisPreferences.currentChatAgent.set(AgentKind.AGY.name)
                    JarvisPreferences.addChatId(fresh)
                    fresh
                } else {
                    existing
                }
            } else {
                existing
            }
        } else {
            val fresh = UUID.randomUUID().toString()
            hub.startCascade(fresh, modelEnum, ws).getOrThrow()
            JarvisPreferences.currentChatId.set(fresh)
            JarvisPreferences.currentChatAgent.set(AgentKind.AGY.name)
            JarvisPreferences.addChatId(fresh)
            fresh
        }

        val modelNum = runCatching {
            exa.language_server_pb.Model.valueOf(modelEnum).value
        }.getOrDefault(0)
        return id to modelNum
    }

    fun dismissBubble() {
        val current = _state.value.latestBubble
        if (current.isNotBlank()) {
            dismissedBubbleKey.value = current
        }
        bubbleExpiryJob?.cancel()
        bubbleExpiryTick.value += 1L
    }

    fun clearMessages() {
        dismissedBubbleKey.value = _state.value.latestBubble.ifBlank { "__cleared__" }
        trackedBubbleText = ""
        idleBubbleAt = 0L
        donePulseUntil = 0L
        bubbleExpiryJob?.cancel()
        JarvisController.clearLog()
        bubbleExpiryTick.value += 1L
    }

    fun submitMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.equals("/clear", ignoreCase = true) ||
            trimmed.equals("/cls", ignoreCase = true) ||
            trimmed == "/مسح"
        ) {
            clearMessages()
            return
        }
        dismissedBubbleKey.value = ""
        idleBubbleAt = 0L
        JarvisController.submitText(text)
    }

    fun submitAutoPlan(goal: String) {
        val trimmed = goal.trim()
        if (trimmed.isEmpty()) return
        val prompt = buildString {
            append("[Auto-Plan Mode] Create an autonomous mission plan using `jarvis_mission_set` with `autopilot=true`, ")
            append("delegate heavy work to background tasks with `jarvis_task_start` so we never block the chat, ")
            append("search the web whenever current documentation/facts are needed, and report concise progress.\n\n")
            append("Goal: ").append(trimmed)
        }
        JarvisController.submitText(prompt)
    }

    fun submitWebSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        JarvisController.submitText("Search the web thoroughly and summarize the latest verified facts for: $trimmed")
    }

    fun submitProjectCheck() {
        JarvisController.submitText(
            "Check all active projects, running/stalled tasks, and GitHub workflow/build status. " +
                "Resume or diagnose anything stuck and give me a concise status summary."
        )
    }

    fun nudgeTask(scope: CoroutineScope, taskId: String) {
        scope.launch {
            JarvisTasks.reply(
                taskId,
                "Status check: please summarize your current progress, resolve any blocker, or continue to completion.",
                interrupt = false
            )
        }
    }

    fun mergedChatEntries(
        log: List<Pair<String, String>>,
        callLines: List<AgyVoiceCall.Line>
    ): List<ChatEntry> {
        val list = ArrayList<ChatEntry>(log.size + callLines.size)
        log.forEachIndexed { idx, (who, text) ->
            when (who) {
                JarvisController.LOG_DIVIDER -> list += ChatEntry(
                    key = "log_div_$idx",
                    isUser = false,
                    text = text,
                    isDivider = true
                )
                else -> list += ChatEntry(
                    key = "log_$idx",
                    isUser = who == "You",
                    text = text
                )
            }
        }
        if (callLines.isNotEmpty()) {
            list += ChatEntry(
                key = "call_div",
                isUser = false,
                text = "Live Voice Call",
                isDivider = true
            )
            callLines.takeLast(30).forEach { line ->
                if (line.text.isNotBlank()) {
                    list += ChatEntry(
                        key = "call_${line.key}",
                        isUser = line.role == AgyVoiceCall.Role.USER,
                        text = line.text,
                        isLiveCaption = true
                    )
                }
            }
        }
        return list
    }
}
