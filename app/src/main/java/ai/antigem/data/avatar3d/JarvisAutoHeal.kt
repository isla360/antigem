package ai.antigem.data.avatar3d

import android.content.Context
import android.util.Log
import ai.antigem.data.agent.claude.ClaudeMcpAddRequest
import ai.antigem.data.jarvis.JarvisController
import ai.antigem.data.jarvis.JarvisPreferences
import ai.antigem.data.remote.AndroidLocalBridgeServer
import ai.antigem.data.remote.LocalServerAuth
import ai.antigem.domain.model.AgentKind
import ai.antigem.domain.model.McpServerSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong

/**
 * Automatic recovery and verification for the local `jarvis_mcp` server endpoint.
 * Ensures the Android bridge server is running, re-registers `jarvis_mcp` with the active agent
 * (including `X-Device-Id`), probes JSON-RPC `initialize`, and resets a stuck Jarvis chat when needed.
 */
object JarvisAutoHeal {
    private const val TAG = "JarvisAutoHeal"
    private const val COOLDOWN_MS = 90_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lastAutoHealAt = AtomicLong(0L)

    private val _healing = MutableStateFlow(false)
    val healing: StateFlow<Boolean> = _healing.asStateFlow()

    private val _lastHealResult = MutableStateFlow<String?>(null)
    val lastHealResult: StateFlow<String?> = _lastHealResult.asStateFlow()

    fun onMcpMissingDetected(context: Context) {
        val now = System.currentTimeMillis()
        val prev = lastAutoHealAt.get()
        if (now - prev < COOLDOWN_MS) return
        if (!lastAutoHealAt.compareAndSet(prev, now)) return

        val appCtx = context.applicationContext
        scope.launch {
            healMcpConnection(appCtx, resetSession = true)
        }
    }

    suspend fun healMcpConnection(context: Context, resetSession: Boolean = true): Result<String> {
        if (_healing.value) return Result.success("Already healing")
        _healing.value = true
        return try {
            val appCtx = context.applicationContext
            AndroidLocalBridgeServer.instance.start(appCtx)
            delay(250)

            val port = AndroidLocalBridgeServer.instance.boundPort
                .takeIf { it > 0 } ?: AndroidLocalBridgeServer.DEFAULT_PORT
            val deviceId = LocalServerAuth.key(appCtx)
            val url = "http://127.0.0.1:$port/jarvis"
            val headers = if (deviceId.isNotBlank()) mapOf("X-Device-Id" to deviceId) else emptyMap()
            val mcpName = AndroidLocalBridgeServer.JARVIS_MCP_NAME

            if (JarvisController.isAttached) {
                val vm = JarvisController.vm
                when (JarvisPreferences.agentKind ?: AgentKind.AGY) {
                    AgentKind.CLAUDE -> {
                        vm.claudeConfig.addMcp(
                            ClaudeMcpAddRequest(
                                name = mcpName,
                                transport = "http",
                                url = url,
                                headers = headers
                            ),
                            null
                        )
                        vm.claudeConfig.addRule("allow", "mcp__$mcpName")
                        delay(300)
                        vm.claudeConfig.loadMcp(null)
                    }
                    AgentKind.OPENCODE -> {
                        vm.openCodeBackend.client.addRemoteMcp(mcpName, url, headers)
                    }
                    AgentKind.CODEX -> {
                        vm.codexBackend.addRemoteMcp(mcpName, url, headers)
                    }
                    AgentKind.DSH -> {
                        val cfg = vm.dshBackend.settings.config.value
                        if (cfg != null) {
                            val server = ai.antigem.data.agent.dsh.DshMcpServer(
                                name = mcpName,
                                transport = "streamable-http",
                                url = url,
                                headers = headers
                            )
                            vm.dshBackend.settings.saveMcp(cfg.mcp.filter { it.name != mcpName } + server) {}
                        } else {
                            vm.dshBackend.settings.refresh()
                        }
                    }
                    AgentKind.AGY, AgentKind.LOCAL -> {
                        vm.saveMcpServer(
                            McpServerSpec(
                                serverName = mcpName,
                                serverUrl = url,
                                headers = headers
                            )
                        )
                        delay(350)
                        vm.refreshMcpServers(mcpName)
                        vm.loadMcpServers()
                    }
                }
            }

            val probe = probeJarvisEndpoint(url, deviceId)
            if (probe.isSuccess) {
                if (resetSession && JarvisController.isAttached) {
                    JarvisController.newSession(carry = true)
                    JarvisController.clearNotice()
                }
                val msg = "jarvis_mcp connected ($url)"
                _lastHealResult.value = msg
                if (JarvisController.isAttached) {
                    JarvisController.showProblem(msg)
                }
                Result.success(msg)
            } else {
                val err = probe.exceptionOrNull()?.message ?: "Probe failed"
                _lastHealResult.value = err
                Result.failure(IllegalStateException(err))
            }
        } catch (t: Throwable) {
            Log.w(TAG, "healMcpConnection failed: ${t.message}", t)
            val msg = t.message ?: t.javaClass.simpleName
            _lastHealResult.value = msg
            Result.failure(t)
        } finally {
            _healing.value = false
        }
    }

    private suspend fun probeJarvisEndpoint(url: String, deviceId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 3000
                    readTimeout = 3000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    if (deviceId.isNotBlank()) {
                        setRequestProperty("X-Device-Id", deviceId)
                    }
                }
                try {
                    val payload = """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05","capabilities":{},"clientInfo":{"name":"jarvis-autoheal","version":"1.0"}}}"""
                    conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        val body = runCatching {
                            conn.errorStream?.bufferedReader()?.readText().orEmpty()
                        }.getOrDefault("")
                        error("HTTP $code $body".trim())
                    }
                } finally {
                    conn.disconnect()
                }
            }
        }
}
