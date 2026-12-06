package ai.antigem.ui.avatar3d

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.antigem.data.avatar3d.JarvisAutoHeal
import ai.antigem.data.avatar3d.JarvisCompanionBrain
import ai.antigem.data.avatar3d.JarvisCompanionBrain.AvatarPose
import ai.antigem.data.jarvis.JarvisController
import ai.antigem.data.jarvis.JarvisLauncher
import ai.antigem.data.jarvis.JarvisManagers
import ai.antigem.data.jarvis.JarvisPreferences
import ai.antigem.data.jarvis.JarvisTasks
import ai.antigem.data.voice.AgyVoiceCall
import kotlinx.coroutines.launch

private enum class InputActionMode { NORMAL, AUTO_PLAN, WEB_SEARCH }

internal fun themeAccentColor(theme: String): Color = when (theme) {
    "violet" -> Color(0xFFA855F7)
    "emerald" -> Color(0xFF22C55E)
    "gold" -> Color(0xFFF59E0B)
    else -> Color(0xFF22D3EE)
}

internal fun poseDisplayLabel(pose: AvatarPose, s: AvatarStrings): String = when (pose) {
    AvatarPose.IDLE -> s.poseIdle
    AvatarPose.LISTENING -> s.poseListening
    AvatarPose.SPEAKING -> s.poseSpeaking
    AvatarPose.WORKING_LAPTOP -> s.poseWorking
    AvatarPose.SEARCHING_WEB -> s.poseSearching
    AvatarPose.ALERT_DONE -> s.poseDone
}

internal fun poseColor(pose: AvatarPose, accent: Color): Color = when (pose) {
    AvatarPose.SPEAKING -> Color(0xFF22C55E)
    AvatarPose.LISTENING -> accent
    AvatarPose.WORKING_LAPTOP -> Color(0xFF8B5CF6)
    AvatarPose.SEARCHING_WEB -> Color(0xFF38BDF8)
    AvatarPose.ALERT_DONE -> Color(0xFFF59E0B)
    AvatarPose.IDLE -> accent
}

/**
 * Centered, draggable, freely resizable floating 3D companion + instant chat + autonomous plans & controls.
 * Works identically inside Antigravity and inside the system overlay (`WindowManager`).
 */
@Composable
fun JarvisFloatingChatWindow(
    onMinimize: () -> Unit,
    onDragWindow: (dx: Float, dy: Float) -> Unit,
    onResizeWindow: (dw: Float, dh: Float) -> Unit,
    onToggleSizePreset: () -> Unit,
    onTalk: () -> Unit,
    onToggleLiveCall: () -> Unit,
    onNoticeAction: (String) -> Unit,
    isExpandedPreset: Boolean,
    floatingOverApps: Boolean,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onMinimize)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = rememberAvatarStrings()

    val companion by JarvisCompanionBrain.state.collectAsState()
    val callState by AgyVoiceCall.state.collectAsState()
    val log by JarvisController.log.collectAsState()
    val notice by JarvisController.notice.collectAsState()
    val mcpProblem by JarvisController.mcpProblem.collectAsState()
    val tasks by JarvisTasks.tasks.collectAsState()
    val managers by JarvisManagers.managers.collectAsState()

    val theme by JarvisPreferences.avatar3dTheme.state.collectAsState()
    val avatarSizePref by JarvisPreferences.avatar3dSize.state.collectAsState()
    val quiet by JarvisPreferences.quietMode.state.collectAsState()
    val handsFree by JarvisPreferences.handsFree.state.collectAsState()
    val floatApps by JarvisPreferences.floating.state.collectAsState()
    val voiceChatId by JarvisPreferences.currentChatId.state.collectAsState()

    val healing by JarvisAutoHeal.healing.collectAsState()
    val healResult by JarvisAutoHeal.lastHealResult.collectAsState()

    val accent = themeAccentColor(theme)
    val stateTint = poseColor(companion.pose, accent)
    var selectedTab by remember { mutableIntStateOf(0) }
    var stageExpanded by remember { mutableStateOf(true) }
    var input by remember { mutableStateOf("") }
    var inputMode by remember { mutableStateOf(InputActionMode.NORMAL) }

    val entries = remember(log, callState.lines) {
        JarvisCompanionBrain.mergedChatEntries(log, callState.lines)
    }
    val listState = rememberLazyListState()
    LaunchedEffect(entries.size, selectedTab) {
        if (selectedTab == 0 && entries.isNotEmpty()) {
            runCatching { listState.scrollToItem(entries.size - 1) }
        }
    }

    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xF5111B2E), Color(0xF8080D18))
                )
            )
            .border(1.2.dp, stateTint.copy(alpha = 0.52f), shape)
    ) {
        Column(Modifier.fillMaxSize()) {
            // ---- Draggable Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.04f))
                    .pointerInput(Unit) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            onDragWindow(drag.x, drag.y)
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.DragIndicator,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.45f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(stateTint)
                )
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        s.title,
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        companion.statusLabel.ifBlank { poseDisplayLabel(companion.pose, s) },
                        color = stateTint.copy(alpha = 0.9f),
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Live Call 1-tap toggle
                val callColor = if (companion.liveCallActive) Color(0xFFEF4444) else Color(0xFF22C55E)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(callColor.copy(alpha = 0.18f))
                        .border(1.dp, callColor.copy(alpha = 0.55f), RoundedCornerShape(50))
                        .clickable { onToggleLiveCall() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (companion.liveCallActive) Icons.Filled.CallEnd else Icons.Filled.Phone,
                        contentDescription = null,
                        tint = callColor,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (companion.liveCallActive) s.endCall else s.liveCall,
                        color = Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(Modifier.width(4.dp))
                SmallIconBtn(
                    icon = Icons.Outlined.DeleteSweep,
                    desc = s.clearChat,
                    tint = Color.White.copy(alpha = 0.78f),
                    onClick = { JarvisCompanionBrain.clearMessages() }
                )
                SmallIconBtn(
                    icon = if (isExpandedPreset) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    desc = if (isExpandedPreset) s.restoreSize else s.expandSize,
                    tint = Color.White.copy(alpha = 0.78f),
                    onClick = onToggleSizePreset
                )
                SmallIconBtn(
                    icon = Icons.Filled.Remove,
                    desc = s.minimize,
                    tint = accent,
                    onClick = onMinimize
                )
            }

            // ---- Collapsible Interactive 3D Avatar Stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (stageExpanded) 132.dp else 54.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(stateTint.copy(alpha = 0.14f), Color.Transparent)
                        )
                    )
            ) {
                Jarvis3DAvatarView(
                    pose = companion.pose,
                    voiceLevel = companion.voiceLevel,
                    micLevel = companion.micLevel,
                    theme = theme,
                    compact = !stageExpanded,
                    paused = false,
                    statusText = companion.statusLabel,
                    modifier = Modifier
                        .align(if (stageExpanded) Alignment.Center else Alignment.CenterStart)
                        .then(if (stageExpanded) Modifier.fillMaxSize() else Modifier.width(68.dp).fillMaxHeight())
                )

                // Floating stage overlay badges & live call controls
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (!stageExpanded) {
                        Spacer(Modifier.width(64.dp))
                    }
                    val stagePillText = companion.latestBubble.ifBlank { poseDisplayLabel(companion.pose, s) }
                    Text(
                        stagePillText,
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xB8090E1A))
                            .border(0.8.dp, stateTint.copy(alpha = 0.45f), RoundedCornerShape(50))
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (companion.liveCallActive) {
                            SmallIconBtn(
                                icon = if (companion.liveCallMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                desc = if (companion.liveCallMuted) s.unmute else s.mute,
                                tint = if (companion.liveCallMuted) Color(0xFFF59E0B) else Color(0xFF22C55E),
                                onClick = { AgyVoiceCall.toggleMute() }
                            )
                        }
                        SmallIconBtn(
                            icon = if (stageExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            desc = null,
                            tint = Color.White.copy(alpha = 0.7f),
                            onClick = { stageExpanded = !stageExpanded }
                        )
                    }
                }
            }

            // ---- MCP / Notice Alert Banner (with 1-tap auto-heal)
            if (mcpProblem || notice != null) {
                val n = notice
                val warnColor = if (mcpProblem || n?.action == "setup") Color(0xFFF59E0B) else Color(0xFFEF4444)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(warnColor.copy(alpha = 0.14f))
                        .border(1.dp, warnColor.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        n?.text ?: "jarvis_mcp connection issue",
                        color = Color.White,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (healing) "…" else if (mcpProblem || n?.action == "setup") "Fix" else "Action",
                        color = Color.Black,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(warnColor)
                            .clickable(enabled = !healing) {
                                if (mcpProblem || n?.action == "setup") {
                                    scope.launch { JarvisAutoHeal.healMcpConnection(context, resetSession = true) }
                                } else {
                                    n?.action?.let(onNoticeAction) ?: JarvisController.clearNotice()
                                }
                            }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            // ---- Tabs Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TabChip(s.tabChat, selectedTab == 0, accent, Modifier.weight(1f)) { selectedTab = 0 }
                val badge = if (companion.activeTasks > 0) " (${companion.activeTasks})" else ""
                TabChip(s.tabPlans + badge, selectedTab == 1, accent, Modifier.weight(1f)) { selectedTab = 1 }
                TabChip(s.tabControl, selectedTab == 2, accent, Modifier.weight(1f)) { selectedTab = 2 }
            }

            // ---- Tab Body
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    0 -> ChatTab(
                        s = s,
                        accent = accent,
                        entries = entries,
                        listState = listState,
                        input = input,
                        inputMode = inputMode,
                        onInputChange = { input = it },
                        onModeChange = { mode ->
                            if (input.isNotBlank() && mode != InputActionMode.NORMAL) {
                                val text = input
                                input = ""
                                inputMode = InputActionMode.NORMAL
                                if (mode == InputActionMode.AUTO_PLAN) JarvisCompanionBrain.submitAutoPlan(text)
                                else JarvisCompanionBrain.submitWebSearch(text)
                            } else {
                                inputMode = if (inputMode == mode) InputActionMode.NORMAL else mode
                            }
                        },
                        onSend = {
                            val text = input.trim()
                            if (text.isNotEmpty()) {
                                input = ""
                                when (inputMode) {
                                    InputActionMode.AUTO_PLAN -> JarvisCompanionBrain.submitAutoPlan(text)
                                    InputActionMode.WEB_SEARCH -> JarvisCompanionBrain.submitWebSearch(text)
                                    InputActionMode.NORMAL -> JarvisCompanionBrain.submitMessage(text)
                                }
                                inputMode = InputActionMode.NORMAL
                            }
                        },
                        onCheckProjects = { JarvisCompanionBrain.submitProjectCheck() },
                        onToggleLiveCall = onToggleLiveCall,
                        onTalk = onTalk,
                        liveCallActive = companion.liveCallActive
                    )
                    1 -> PlansAndTasksTab(
                        s = s,
                        accent = accent,
                        mission = managers[JarvisManagers.VOICE]?.mission ?: JarvisManagers.Mission(),
                        tasks = tasks,
                        onToggleAutopilot = { on -> JarvisManagers.setAutopilot(JarvisManagers.VOICE, on) },
                        onNudgeTask = { id -> JarvisCompanionBrain.nudgeTask(scope, id) },
                        onOpenTask = { id ->
                            onMinimize()
                            if (floatingOverApps) JarvisLauncher.openApp(context)
                            JarvisController.vm.selectConversation(id)
                            JarvisController.vm.requestViewMode("CHAT")
                        },
                        onStopTask = { id -> scope.launch { JarvisTasks.stop(id) } },
                        onDismissTask = { id -> JarvisTasks.close(id) },
                        onClearFinished = { JarvisTasks.clearFinished() }
                    )
                    else -> ControlsTab(
                        s = s,
                        accent = accent,
                        theme = theme,
                        avatarSize = avatarSizePref,
                        quiet = quiet,
                        handsFree = handsFree,
                        floatApps = floatApps,
                        healing = healing,
                        healResult = healResult,
                        voiceChatId = voiceChatId,
                        floatingOverApps = floatingOverApps,
                        onFixMcp = { scope.launch { JarvisAutoHeal.healMcpConnection(context, resetSession = true) } },
                        onThemeSelect = { JarvisPreferences.avatar3dTheme.set(it) },
                        onSizeSelect = { JarvisPreferences.avatar3dSize.set(it) },
                        onQuietToggle = { JarvisPreferences.quietMode.set(it) },
                        onHandsFreeToggle = { JarvisController.setHandsFree(it) },
                        onFloatToggle = { JarvisPreferences.floating.set(it) },
                        onNewSession = { JarvisController.newSession(carry = true) },
                        onStopAll = { JarvisController.stopEverything() },
                        onOpenVoiceChat = {
                            if (voiceChatId.isNotBlank()) {
                                onMinimize()
                                if (floatingOverApps) JarvisLauncher.openApp(context)
                                JarvisController.vm.selectConversation(voiceChatId)
                                JarvisController.vm.requestViewMode("CHAT")
                            }
                        },
                        onOpenSettings = {
                            onMinimize()
                            if (floatingOverApps) JarvisLauncher.openApp(context)
                            JarvisController.requestSettings("JARVIS")
                        }
                    )
                }
            }
        }

        // ---- Bottom-Right Interactive Resize Handle
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(28.dp)
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        onResizeWindow(drag.x, drag.y)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(12.dp)) {
                val c = accent.copy(alpha = 0.78f)
                drawLine(c, Offset(size.width * 0.35f, size.height), Offset(size.width, size.height * 0.35f), strokeWidth = 2f, cap = StrokeCap.Round)
                drawLine(c, Offset(size.width * 0.72f, size.height), Offset(size.width, size.height * 0.72f), strokeWidth = 2f, cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun ChatTab(
    s: AvatarStrings,
    accent: Color,
    entries: List<JarvisCompanionBrain.ChatEntry>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    input: String,
    inputMode: InputActionMode,
    onInputChange: (String) -> Unit,
    onModeChange: (InputActionMode) -> Unit,
    onSend: () -> Unit,
    onCheckProjects: () -> Unit,
    onToggleLiveCall: () -> Unit,
    onTalk: () -> Unit,
    liveCallActive: Boolean
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
        // Quick Action Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QuickActionChip(
                label = s.chipAutoPlan,
                icon = Icons.Filled.AutoAwesome,
                color = Color(0xFF8B5CF6),
                active = inputMode == InputActionMode.AUTO_PLAN
            ) { onModeChange(InputActionMode.AUTO_PLAN) }
            QuickActionChip(
                label = s.chipWebSearch,
                icon = Icons.Filled.Language,
                color = Color(0xFF38BDF8),
                active = inputMode == InputActionMode.WEB_SEARCH
            ) { onModeChange(InputActionMode.WEB_SEARCH) }
            QuickActionChip(
                label = s.chipCheckProjects,
                icon = Icons.Filled.Refresh,
                color = accent,
                active = false
            ) { onCheckProjects() }
            QuickActionChip(
                label = s.chipLiveCall,
                icon = Icons.Filled.Phone,
                color = Color(0xFF22C55E),
                active = liveCallActive
            ) { onToggleLiveCall() }
        }

        // Message List
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            if (entries.isEmpty()) {
                item(key = "empty") {
                    Text(
                        s.emptyChatTip,
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp)
                    )
                }
            }
            items(entries, key = { it.key }) { item ->
                if (item.isDivider) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).height(1.dp).background(Color.White.copy(alpha = 0.1f)))
                        Text(
                            item.text,
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        Box(Modifier.weight(1f).height(1.dp).background(Color.White.copy(alpha = 0.1f)))
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        horizontalArrangement = if (item.isUser) Arrangement.End else Arrangement.Start
                    ) {
                        SelectionContainer {
                            Text(
                                text = item.text,
                                color = Color.White.copy(alpha = if (item.isUser) 0.96f else 0.88f),
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp,
                                modifier = Modifier
                                    .widthIn(max = 260.dp)
                                    .clip(RoundedCornerShape(14.dp, 14.dp, if (item.isUser) 4.dp else 14.dp, if (item.isUser) 14.dp else 4.dp))
                                    .background(
                                        when {
                                            item.isLiveCaption && item.isUser -> Color(0xFF22C55E).copy(alpha = 0.18f)
                                            item.isLiveCaption -> Color(0xFF38BDF8).copy(alpha = 0.14f)
                                            item.isUser -> accent.copy(alpha = 0.18f)
                                            else -> Color.White.copy(alpha = 0.07f)
                                        }
                                    )
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Input Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 10.dp, end = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val placeholder = when (inputMode) {
                InputActionMode.AUTO_PLAN -> s.autoPlanHint
                InputActionMode.WEB_SEARCH -> s.webSearchHint
                InputActionMode.NORMAL -> s.inputHint
            }
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                placeholder = { Text(placeholder, color = Color.White.copy(alpha = 0.42f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.weight(1f),
                maxLines = 3,
                shape = RoundedCornerShape(18.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = accent,
                    focusedBorderColor = accent.copy(alpha = 0.75f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                    focusedContainerColor = Color.White.copy(alpha = 0.05f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.03f)
                )
            )
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.22f))
                    .border(1.dp, accent.copy(alpha = 0.6f), CircleShape)
                    .clickable { if (input.isNotBlank()) onSend() else onTalk() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (input.isNotBlank()) Icons.Filled.Send else Icons.Filled.Mic,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun PlansAndTasksTab(
    s: AvatarStrings,
    accent: Color,
    mission: JarvisManagers.Mission,
    tasks: List<JarvisTasks.Task>,
    onToggleAutopilot: (Boolean) -> Unit,
    onNudgeTask: (String) -> Unit,
    onOpenTask: (String) -> Unit,
    onStopTask: (String) -> Unit,
    onDismissTask: (String) -> Unit,
    onClearFinished: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "mission_card") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.activeMission, color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(
                        if (mission.autopilot) s.autopilotOn else s.autopilotOff,
                        color = if (mission.autopilot) Color(0xFF22C55E) else Color.White.copy(alpha = 0.6f),
                        fontSize = 10.5.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (mission.autopilot) Color(0xFF22C55E).copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f))
                            .clickable { onToggleAutopilot(!mission.autopilot) }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                if (mission.isEmpty) {
                    Text(s.noMission, color = Color.White.copy(alpha = 0.6f), fontSize = 11.5.sp, lineHeight = 16.sp)
                } else {
                    Text(mission.goal, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    if (mission.steps.isNotEmpty()) {
                        val frac = (mission.doneCount.toFloat() / mission.steps.size.coerceAtLeast(1)).coerceIn(0f, 1f)
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.1f))) {
                            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(50)).background(accent))
                        }
                        mission.steps.forEach { st ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    if (st.status == "done") Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (st.status == "done") Color(0xFF22C55E) else if (st.status == "doing") accent else Color.White.copy(alpha = 0.45f),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "${st.n}. ${st.text}",
                                    color = Color.White.copy(alpha = if (st.status == "done") 0.6f else 0.9f),
                                    fontSize = 11.5.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "tasks_hdr") {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(s.backgroundTasks, color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (tasks.any { !it.active }) {
                    Text(
                        s.clearFinished,
                        color = accent,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable { onClearFinished() }.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        if (tasks.isEmpty()) {
            item(key = "no_tasks") {
                Text(s.noTasks, color = Color.White.copy(alpha = 0.55f), fontSize = 11.5.sp)
            }
        } else {
            items(tasks.take(15), key = { it.id }) { t ->
                val c = when (t.state) {
                    JarvisTasks.State.DONE -> Color(0xFF22C55E)
                    JarvisTasks.State.FAILED -> Color(0xFFEF4444)
                    JarvisTasks.State.STALLED -> Color(0xFFF97316)
                    JarvisTasks.State.NEEDS_APPROVAL, JarvisTasks.State.NEEDS_ANSWER -> Color(0xFFF59E0B)
                    JarvisTasks.State.RUNNING -> Color(0xFF8B5CF6)
                    else -> accent
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.04f))
                        .border(1.dp, c.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .clickable { onOpenTask(t.id) }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(c))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${t.agent.name.lowercase()} · ${t.state.label}${if (t.note.isNotBlank()) " · ${t.note}" else ""}",
                            color = c.copy(alpha = 0.9f),
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (t.state == JarvisTasks.State.STALLED || t.state == JarvisTasks.State.FAILED) {
                        SmallIconBtn(Icons.Filled.PlayArrow, s.nudgeTask, Color(0xFFF97316)) { onNudgeTask(t.id) }
                    }
                    SmallIconBtn(Icons.Filled.OpenInNew, s.openChat, Color.White.copy(alpha = 0.75f)) { onOpenTask(t.id) }
                    if (t.active) SmallIconBtn(Icons.Filled.Stop, s.stop, Color(0xFFEF4444)) { onStopTask(t.id) }
                    else SmallIconBtn(Icons.Filled.Close, s.dismiss, Color.White.copy(alpha = 0.5f)) { onDismissTask(t.id) }
                }
            }
        }
    }
}

@Composable
private fun ControlsTab(
    s: AvatarStrings,
    accent: Color,
    theme: String,
    avatarSize: String,
    quiet: Boolean,
    handsFree: Boolean,
    floatApps: Boolean,
    healing: Boolean,
    healResult: String?,
    voiceChatId: String,
    @Suppress("UNUSED_PARAMETER") floatingOverApps: Boolean,
    onFixMcp: () -> Unit,
    onThemeSelect: (String) -> Unit,
    onSizeSelect: (String) -> Unit,
    onQuietToggle: (Boolean) -> Unit,
    onHandsFreeToggle: (Boolean) -> Unit,
    onFloatToggle: (Boolean) -> Unit,
    onNewSession: () -> Unit,
    onStopAll: () -> Unit,
    onOpenVoiceChat: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1-Tap MCP Auto-Heal
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(accent.copy(alpha = 0.14f))
                .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                .clickable(enabled = !healing) { onFixMcp() }
                .padding(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Build, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (healing) s.fixingMcp else s.fixMcpBtn,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (!healResult.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(healResult, color = Color.White.copy(alpha = 0.72f), fontSize = 10.5.sp)
            }
        }

        // Theme selector
        Text(s.themeLabel, color = Color.White.copy(alpha = 0.78f), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("cyan" to "Cyan", "violet" to "Violet", "emerald" to "Emerald", "gold" to "Gold").forEach { (id, label) ->
                val c = themeAccentColor(id)
                TabChip(label, theme == id, c) { onThemeSelect(id) }
            }
        }

        // Size selector
        Text(s.sizeLabel, color = Color.White.copy(alpha = 0.78f), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("small" to s.sizeSmall, "normal" to s.sizeNormal, "large" to s.sizeLarge).forEach { (id, label) ->
                TabChip(label, avatarSize == id, accent) { onSizeSelect(id) }
            }
        }

        ToggleLine(s.quietMode, quiet, onQuietToggle)
        ToggleLine(s.handsFree, handsFree, onHandsFreeToggle)
        ToggleLine(s.floatOverApps, floatApps, onFloatToggle)

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ActionPill(s.newSession, accent, onNewSession)
            if (voiceChatId.isNotBlank()) ActionPill(s.openFullChat, accent, onOpenVoiceChat)
            ActionPill(s.fullSettings, accent, onOpenSettings)
            ActionPill(s.stopAll, Color(0xFFEF4444), onStopAll)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun TabChip(
    label: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f))
            .border(1.dp, if (selected) accent.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.14f), RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun QuickActionChip(
    label: String,
    icon: ImageVector,
    color: Color,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) color.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f))
            .border(1.dp, color.copy(alpha = if (active) 0.8f else 0.36f), RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ToggleLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.03f))
            .clickable { onChange(!checked) }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ActionPill(label: String, color: Color, onClick: () -> Unit) {
    Text(
        label,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

@Composable
private fun SmallIconBtn(icon: ImageVector, desc: String?, tint: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(16.dp))
    }
}
