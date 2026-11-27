package ai.antigem.ui.ide

import ai.antigem.ui.components.terminalKeySemantics
import ai.antigem.ui.components.SelectTextSheet
import ai.antigem.ui.components.a11yMinTouchTarget
import ai.antigem.ui.components.addReadOutputA11yAction
import ai.antigem.ui.components.rememberTalkBackOn
import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import ai.antigem.data.local.LocalPtySession
import ai.antigem.theme.ClaudeTerracotta
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import java.util.UUID
import kotlinx.coroutines.flow.first
import ai.antigem.i18n.L

data class IdeExecutionRequest(
    val id: String = UUID.randomUUID().toString(),
    val profileName: String,
    val command: String,
    val workingDir: String? = null
)

private enum class IdeKeyModifierState { OFF, ONE_SHOT, LOCKED }

@Composable
fun IdeExecutionRunnerSheet(
    request: IdeExecutionRequest,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    var sessionKey by remember { mutableStateOf(request.id) }
    var terminalTextSize by remember { mutableIntStateOf((13 * density.density).toInt().coerceIn(16, 60)) }
    var currentTerminalView by remember { mutableStateOf<TerminalView?>(null) }
    var ctrlState by remember { mutableStateOf(IdeKeyModifierState.OFF) }
    var altState by remember { mutableStateOf(IdeKeyModifierState.OFF) }
    // TalkBack's "Read terminal output": the whole output as selectable text
    var a11yTranscript by remember { mutableStateOf<String?>(null) }
    // taller keys while TalkBack is on
    val talkBackOn = rememberTalkBackOn()

    // Remote mode: the command runs on the server, in its own tmux session reached over SSH (a PC in use only when it
    // allows a shell for this phone; otherwise here)
    val remoteRun = ai.antigem.data.preferences.AuthPreferences.remoteShell
    val runSessionName = remember(sessionKey) { "antigem-run-" + UUID.randomUUID().toString().take(8) }

    val ptySession = remember(sessionKey) {
        val displayCmd = request.command
        val escapedCmd = displayCmd.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")
        val wrappedCmd = "echo -e \"\\033[1;32m▶ $escapedCmd\\033[0m\"; $displayCmd"
        if (remoteRun) {
            val prefs = ai.antigem.data.preferences.AuthPreferences(context)
            val (host, port, user, pass) = kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                listOf(
                    prefs.termuxSshHost.first(), prefs.termuxSshPort.first().toString(),
                    prefs.termuxSshUser.first(), prefs.termuxSshPass.first()
                )
            }
            val dir = request.workingDir?.takeIf { it.isNotBlank() }
            val cdPart = if (dir != null) "cd '" + dir.replace("'", "'\\''") + "' 2>/dev/null; " else ""
            LocalPtySession(
                id = "ide_run_${UUID.randomUUID()}",
                initialTitle = request.profileName,
                context = context,
                isSsh = true,
                sshHost = host,
                sshPort = port.toIntOrNull() ?: 22,
                sshUser = user,
                sshPass = pass,
                tmuxSessionName = runSessionName,
                initialCommand = cdPart + wrappedCmd
            )
        } else {
            LocalPtySession(
                id = "ide_run_${UUID.randomUUID()}",
                initialTitle = request.profileName,
                context = context,
                forceShell = "bash",
                initialWorkingDir = request.workingDir,
                initialCommand = wrappedCmd
            )
        }
    }

    val isExited by ptySession.isExited.collectAsState()

    DisposableEffect(ptySession) {
        onDispose {
            if (remoteRun) {
                ptySession.close()
                ai.antigem.data.remote.RemoteServerManager.killTmuxSession(runSessionName)
            } else {
                closeWithChildren(ptySession)
            }
        }
    }

    // The session is its own TerminalSessionClient, so the view only repaints when told to
    DisposableEffect(ptySession, currentTerminalView) {
        val tv = currentTerminalView
        if (tv == null) return@DisposableEffect onDispose {}
        val listener: () -> Unit = { tv.post { tv.onScreenUpdated(); tv.invalidate() } }
        ptySession.addTextChangedListener(listener)
        onDispose { ptySession.removeTextChangedListener(listener) }
    }

    fun sendKeyToTerminal(keyCode: Int, fallbackString: String) {
        sendIdeTerminalKey(
            tv = currentTerminalView,
            ptySession = ptySession,
            keyCode = keyCode,
            fallbackString = fallbackString,
            ctrlState = ctrlState,
            altState = altState,
            onConsumeOneShotCtrl = { ctrlState = IdeKeyModifierState.OFF },
            onConsumeOneShotAlt = { altState = IdeKeyModifierState.OFF }
        )
    }

    Surface(
        color = ai.antigem.theme.AppColors.editorBg,
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Header Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ai.antigem.theme.AppColors.editorPanel)
                    .border(BorderStroke(0.5.dp, ai.antigem.theme.AppColors.editorBorder))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (!isExited) ai.antigem.theme.AppColors.success else ai.antigem.theme.AppColors.danger)
                    )

                    Column {
                        Text(
                            text = request.profileName,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (!isExited) L.ide.executionRunner.runningCommand(request.command) else L.ide.executionRunner.finishedExited,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (!isExited) ai.antigem.theme.AppColors.success else ai.antigem.theme.AppColors.danger
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Re-run / Restart
                    IconButton(
                        onClick = {
                            closeWithChildren(ptySession)
                            sessionKey = UUID.randomUUID().toString()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = L.common.restart,
                            tint = Color.LightGray,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // Stop / Interrupt (Ctrl+C)
                    IconButton(
                        onClick = {
                            if (!isExited) {
                                ptySession.write("\u0003")
                            } else {
                                ptySession.close()
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = L.common.stop,
                            tint = if (!isExited) ai.antigem.theme.AppColors.danger else Color.DarkGray,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // Clear Screen
                    IconButton(
                        onClick = {
                            try {
                                ptySession.terminalSession.reset()
                                ptySession.write("\u000c")
                            } catch (_: Exception) {}
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ClearAll,
                            contentDescription = L.common.clear,
                            tint = Color.LightGray,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // Close
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = L.common.close,
                            tint = Color.LightGray,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // Interactive Native Termux Terminal View
            IdeTerminalViewport(
                sessionKey = sessionKey,
                ptySession = ptySession,
                terminalTextSize = terminalTextSize,
                ctrlState = ctrlState,
                altState = altState,
                showKeyboardOnMount = true,
                onTextSizeChange = { terminalTextSize = it },
                onTerminalViewReady = { currentTerminalView = it },
                onConsumeOneShotCtrl = { ctrlState = IdeKeyModifierState.OFF },
                onReadOutputA11y = { a11yTranscript = it },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )

            // Bottom Extra Keys Bar (Quick access to terminal navigation)
            IdeExtraKeysBar(
                ctrlState = ctrlState,
                altState = altState,
                talkBackOn = talkBackOn,
                onCtrlChange = { ctrlState = it },
                onAltChange = { altState = it },
                onSendKey = ::sendKeyToTerminal
            )
        }

        // TalkBack's "Read terminal output" (the terminal's actions menu)
        a11yTranscript?.let { text ->
            SelectTextSheet(text, onDismiss = { a11yTranscript = null }, title = L.components.a11y.terminalOutput, plainText = true)
        }
    }
}

/**
 * Interactive terminal sheet backed by an existing [RunManager] entry.
 * Disposing this composable keeps [entry]'s session running in the background.
 */
@Composable
fun ManagedExecutionRunnerSheet(
    entry: ai.antigem.data.run.RunEntry,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onMinimizeToBackground: () -> Unit,
    onRestart: () -> Unit,
    onStop: () -> Unit,
    onCloseAndStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

    var terminalTextSize by remember { mutableIntStateOf((13 * density.density).toInt().coerceIn(16, 60)) }
    var currentTerminalView by remember { mutableStateOf<TerminalView?>(null) }
    var ctrlState by remember { mutableStateOf(IdeKeyModifierState.OFF) }
    var altState by remember { mutableStateOf(IdeKeyModifierState.OFF) }
    var a11yTranscript by remember { mutableStateOf<String?>(null) }
    val talkBackOn = rememberTalkBackOn()

    val ptySession = entry.session
    val isExited by ptySession.isExited.collectAsState()
    val isRunning = entry.status == ai.antigem.data.run.RunStatus.RUNNING && !isExited

    // Keep RunManager as sole owner of entry.session lifecycle; only attach/detach UI listener here.
    DisposableEffect(ptySession, currentTerminalView) {
        val tv = currentTerminalView ?: return@DisposableEffect onDispose {}
        val listener: () -> Unit = { tv.post { tv.onScreenUpdated(); tv.invalidate() } }
        ptySession.addTextChangedListener(listener)
        onDispose { ptySession.removeTextChangedListener(listener) }
    }

    var wasExpanded by remember { mutableStateOf(isExpanded) }
    LaunchedEffect(isExpanded) {
        if (wasExpanded && !isExpanded) {
            currentTerminalView?.let { tv ->
                tv.clearFocus()
                val imm = tv.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.hideSoftInputFromWindow(tv.windowToken, 0)
            }
            focusManager.clearFocus(force = true)
        }
        wasExpanded = isExpanded
    }

    val dotColor = when {
        isRunning -> ai.antigem.theme.AppColors.success
        entry.status == ai.antigem.data.run.RunStatus.SUCCEEDED -> ai.antigem.theme.AppColors.success
        entry.status == ai.antigem.data.run.RunStatus.FAILED -> ai.antigem.theme.AppColors.danger
        entry.status == ai.antigem.data.run.RunStatus.STOPPED -> ai.antigem.theme.AppColors.editorMuted
        else -> ai.antigem.theme.AppColors.danger
    }

    Surface(
        color = ai.antigem.theme.AppColors.editorBg,
        modifier = modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ai.antigem.theme.AppColors.editorPanel)
                    .border(BorderStroke(0.5.dp, ai.antigem.theme.AppColors.editorBorder))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Column {
                        Text(
                            text = entry.name,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isRunning) L.ide.executionRunner.runningCommand(entry.command) else L.ide.executionRunner.finishedExited,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (isRunning) ai.antigem.theme.AppColors.success else dotColor
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Expand / Collapse
                    IconButton(
                        onClick = onToggleExpand,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = if (isExpanded) L.components.localTerminal.minimizeRestore else L.components.localTerminal.maximize,
                            tint = Color.LightGray,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // Minimize to background (keeps RunManager process running)
                    IconButton(
                        onClick = onMinimizeToBackground,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = L.chat.screen.minimizeToBubble,
                            tint = ClaudeTerracotta,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Re-run / Restart
                    IconButton(
                        onClick = onRestart,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = L.common.restart,
                            tint = Color.LightGray,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    // Stop / Interrupt
                    IconButton(
                        onClick = onStop,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = L.common.stop,
                            tint = if (isRunning) ai.antigem.theme.AppColors.danger else Color.DarkGray,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    // Close & Stop
                    IconButton(
                        onClick = onCloseAndStop,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = L.common.close,
                            tint = Color.LightGray,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            IdeTerminalViewport(
                sessionKey = "${entry.id}@${entry.startedAt}",
                ptySession = ptySession,
                terminalTextSize = terminalTextSize,
                ctrlState = ctrlState,
                altState = altState,
                showKeyboardOnMount = isExpanded,
                onTextSizeChange = { terminalTextSize = it },
                onTerminalViewReady = { currentTerminalView = it },
                onConsumeOneShotCtrl = { ctrlState = IdeKeyModifierState.OFF },
                onReadOutputA11y = { a11yTranscript = it },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )

            if (isExpanded) {
                IdeExtraKeysBar(
                    ctrlState = ctrlState,
                    altState = altState,
                    talkBackOn = talkBackOn,
                    onCtrlChange = { ctrlState = it },
                    onAltChange = { altState = it },
                    onSendKey = { keyCode, fallbackString ->
                        sendIdeTerminalKey(
                            tv = currentTerminalView,
                            ptySession = ptySession,
                            keyCode = keyCode,
                            fallbackString = fallbackString,
                            ctrlState = ctrlState,
                            altState = altState,
                            onConsumeOneShotCtrl = { ctrlState = IdeKeyModifierState.OFF },
                            onConsumeOneShotAlt = { altState = IdeKeyModifierState.OFF }
                        )
                    }
                )
            }
        }

        a11yTranscript?.let { text ->
            SelectTextSheet(text, onDismiss = { a11yTranscript = null }, title = L.components.a11y.terminalOutput, plainText = true)
        }
    }
}

private fun sendIdeTerminalKey(
    tv: TerminalView?,
    ptySession: LocalPtySession,
    keyCode: Int,
    fallbackString: String,
    ctrlState: IdeKeyModifierState,
    altState: IdeKeyModifierState,
    onConsumeOneShotCtrl: () -> Unit,
    onConsumeOneShotAlt: () -> Unit
) {
    if (tv == null) return
    val currentSession = ptySession.terminalSession

    val isCtrl = ctrlState != IdeKeyModifierState.OFF
    val isAlt = altState != IdeKeyModifierState.OFF

    val event = KeyEvent(
        0L, 0L, KeyEvent.ACTION_DOWN, keyCode, 0,
        (if (isCtrl) KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON else 0) or
            (if (isAlt) KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON else 0)
    )

    val handled = tv.mClient?.onKeyDown(keyCode, event, currentSession) == true
    if (!handled) {
        ptySession.write(fallbackString)
    }

    if (ctrlState == IdeKeyModifierState.ONE_SHOT) onConsumeOneShotCtrl()
    if (altState == IdeKeyModifierState.ONE_SHOT) onConsumeOneShotAlt()
}

@Composable
private fun IdeTerminalViewport(
    sessionKey: String,
    ptySession: LocalPtySession,
    terminalTextSize: Int,
    ctrlState: IdeKeyModifierState,
    altState: IdeKeyModifierState,
    showKeyboardOnMount: Boolean,
    onTextSizeChange: (Int) -> Unit,
    onTerminalViewReady: (TerminalView) -> Unit,
    onConsumeOneShotCtrl: () -> Unit,
    onReadOutputA11y: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentCtrlState by rememberUpdatedState(ctrlState)
    val currentAltState by rememberUpdatedState(altState)
    val currentTextSize by rememberUpdatedState(terminalTextSize)

    Box(
        modifier = modifier
            .background(ai.antigem.theme.AppColors.terminalBg)
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        key(sessionKey) {
            AndroidView(
                factory = { ctx ->
                    TerminalView(ctx, null).apply {
                        setTextSize(currentTextSize)
                        isFocusable = true
                        isFocusableInTouchMode = true
                        addReadOutputA11yAction(onReadOutputA11y)

                        setTerminalViewClient(object : TerminalViewClient {
                            override fun onScale(scale: Float): Float {
                                if (scale < 0.92f || scale > 1.08f) {
                                    val doIncrease = scale > 1.0f
                                    val newSize = if (doIncrease) currentTextSize + 1 else currentTextSize - 1
                                    if (newSize in 16..60) {
                                        onTextSizeChange(newSize)
                                        this@apply.setTextSize(newSize)
                                    }
                                    return 1.0f
                                }
                                return scale
                            }

                            override fun onSingleTapUp(e: MotionEvent) {
                                this@apply.requestFocus()
                                val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                                imm.showSoftInput(this@apply, 0)
                            }

                            override fun shouldBackButtonBeMappedToEscape(): Boolean = false
                            override fun shouldEnforceCharBasedInput(): Boolean = false
                            override fun shouldUseCtrlSpaceWorkaround(): Boolean = false
                            override fun isTerminalViewSelected(): Boolean = true
                            override fun copyModeChanged(copyMode: Boolean) {}

                            override fun onKeyDown(keyCode: Int, e: KeyEvent, session: TerminalSession): Boolean {
                                val isCtrl = e.isCtrlPressed || currentCtrlState != IdeKeyModifierState.OFF

                                if (isCtrl && keyCode == KeyEvent.KEYCODE_C) {
                                    ptySession.write("\u0003")
                                    if (currentCtrlState == IdeKeyModifierState.ONE_SHOT) onConsumeOneShotCtrl()
                                    return true
                                }
                                return false
                            }

                            override fun onKeyUp(keyCode: Int, e: KeyEvent): Boolean = false
                            override fun onLongPress(event: MotionEvent): Boolean = false
                            override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession): Boolean = false

                            override fun readControlKey(): Boolean = currentCtrlState != IdeKeyModifierState.OFF
                            override fun readAltKey(): Boolean = currentAltState != IdeKeyModifierState.OFF
                            override fun readShiftKey(): Boolean = false
                            override fun readFnKey(): Boolean = false

                            override fun onEmulatorSet() {
                                post {
                                    onScreenUpdated()
                                    invalidate()
                                }
                            }

                            override fun logError(tag: String, message: String) {}
                            override fun logWarn(tag: String, message: String) {}
                            override fun logInfo(tag: String, message: String) {}
                            override fun logDebug(tag: String, message: String) {}
                            override fun logVerbose(tag: String, message: String) {}
                            override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {}
                            override fun logStackTrace(tag: String, e: Exception) {}
                        })

                        setTerminalInputListener(object : TerminalView.TerminalInputListener {
                            override fun onTerminalInput(text: String) {
                                ptySession.write(text)
                            }
                            override fun onTerminalInputCodePoint(prependEscape: Boolean, codePoint: Int) {
                                ptySession.writeCodePoint(prependEscape, codePoint)
                            }
                        })

                        setTerminalSizeListener { cols, rows, widthPx, heightPx ->
                            ptySession.updateSize(cols, rows, widthPx, heightPx)
                        }

                        attachSession(ptySession.terminalSession)
                        onTerminalViewReady(this)

                        if (showKeyboardOnMount) {
                            post {
                                requestFocus()
                                val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                                imm.showSoftInput(this, 0)
                            }
                        }
                    }
                },
                update = { tv ->
                    onTerminalViewReady(tv)
                    tv.setTextSize(terminalTextSize)
                    tv.setTerminalInputListener(object : TerminalView.TerminalInputListener {
                        override fun onTerminalInput(text: String) {
                            ptySession.write(text)
                        }
                        override fun onTerminalInputCodePoint(prependEscape: Boolean, codePoint: Int) {
                            ptySession.writeCodePoint(prependEscape, codePoint)
                        }
                    })
                    tv.setTerminalSizeListener { cols, rows, widthPx, heightPx ->
                        ptySession.updateSize(cols, rows, widthPx, heightPx)
                    }
                    if (tv.currentSession != ptySession.terminalSession) {
                        tv.attachSession(ptySession.terminalSession)
                    }
                    tv.post {
                        tv.onScreenUpdated()
                        tv.invalidate()
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun IdeExtraKeysBar(
    ctrlState: IdeKeyModifierState,
    altState: IdeKeyModifierState,
    talkBackOn: Boolean,
    onCtrlChange: (IdeKeyModifierState) -> Unit,
    onAltChange: (IdeKeyModifierState) -> Unit,
    onSendKey: (Int, String) -> Unit
) {
    Surface(
        color = ai.antigem.theme.AppColors.editorBg,
        border = BorderStroke(0.5.dp, ai.antigem.theme.AppColors.editorBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            IdeTermKey(label = "ESC", modifier = Modifier.weight(1f).a11yMinTouchTarget(talkBackOn)) {
                onSendKey(KeyEvent.KEYCODE_ESCAPE, "\u001B")
            }
            IdeTermKey(label = "TAB", modifier = Modifier.weight(1f).a11yMinTouchTarget(talkBackOn)) {
                onSendKey(KeyEvent.KEYCODE_TAB, "\t")
            }
            IdeTermKey(
                label = L.ide.executionRunner.ctrl,
                isActive = ctrlState != IdeKeyModifierState.OFF,
                isLocked = ctrlState == IdeKeyModifierState.LOCKED,
                modifier = Modifier.weight(1f).a11yMinTouchTarget(talkBackOn),
                onClick = {
                    onCtrlChange(if (ctrlState == IdeKeyModifierState.OFF) IdeKeyModifierState.ONE_SHOT else IdeKeyModifierState.OFF)
                },
                onLongClick = {
                    onCtrlChange(if (ctrlState == IdeKeyModifierState.LOCKED) IdeKeyModifierState.OFF else IdeKeyModifierState.LOCKED)
                }
            )
            IdeTermKey(
                label = L.ide.executionRunner.alt,
                isActive = altState != IdeKeyModifierState.OFF,
                isLocked = altState == IdeKeyModifierState.LOCKED,
                modifier = Modifier.weight(1f).a11yMinTouchTarget(talkBackOn),
                onClick = {
                    onAltChange(if (altState == IdeKeyModifierState.OFF) IdeKeyModifierState.ONE_SHOT else IdeKeyModifierState.OFF)
                },
                onLongClick = {
                    onAltChange(if (altState == IdeKeyModifierState.LOCKED) IdeKeyModifierState.OFF else IdeKeyModifierState.LOCKED)
                }
            )
            IdeTermKey(label = "↑", modifier = Modifier.weight(1f).a11yMinTouchTarget(talkBackOn)) {
                onSendKey(KeyEvent.KEYCODE_DPAD_UP, "\u001B[A")
            }
            IdeTermKey(label = "↓", modifier = Modifier.weight(1f).a11yMinTouchTarget(talkBackOn)) {
                onSendKey(KeyEvent.KEYCODE_DPAD_DOWN, "\u001B[B")
            }
            IdeTermKey(label = "←", modifier = Modifier.weight(1f).a11yMinTouchTarget(talkBackOn)) {
                onSendKey(KeyEvent.KEYCODE_DPAD_LEFT, "\u001B[D")
            }
            IdeTermKey(label = "→", modifier = Modifier.weight(1f).a11yMinTouchTarget(talkBackOn)) {
                onSendKey(KeyEvent.KEYCODE_DPAD_RIGHT, "\u001B[C")
            }
        }
    }
}

/** Kills the command and everything it started (see RunManager.killTree). */
private fun closeWithChildren(session: LocalPtySession) = ai.antigem.data.run.RunManager.killTree(session)

@Composable
private fun IdeTermKey(
    label: String,
    isActive: Boolean = false,
    isLocked: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    onLongClick: (() -> Unit)? = null
) {
    var isPressed by remember { mutableStateOf(false) }

    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)

    val keyModifier = modifier.pointerInput(Unit) {
        detectTapGestures(
            onPress = {
                isPressed = true
                try {
                    tryAwaitRelease()
                } finally {
                    isPressed = false
                }
            },
            onTap = {
                currentOnClick()
            },
            onLongPress = {
                currentOnLongClick?.invoke()
            }
        )
    }

    val backgroundColor = when {
        isPressed -> ai.antigem.theme.AppColors.editorLine
        isLocked -> ClaudeTerracotta.copy(alpha = 0.5f)
        isActive -> ClaudeTerracotta.copy(alpha = 0.25f)
        else -> ai.antigem.theme.AppColors.editorPanel
    }

    val textColor = when {
        isPressed -> Color.White
        isLocked -> Color.White
        isActive -> ClaudeTerracotta
        else -> ai.antigem.theme.AppColors.editorText
    }

    val border = when {
        isLocked -> BorderStroke(1.dp, ClaudeTerracotta)
        isActive -> BorderStroke(0.5.dp, ClaudeTerracotta.copy(alpha = 0.5f))
        else -> BorderStroke(0.5.dp, ai.antigem.theme.AppColors.editorBorder)
    }

    Surface(
        modifier = keyModifier
            // TalkBack: the key's full name, a double-tap presses it, CTRL / ALT say their state
            .terminalKeySemantics(label, isActive, isLocked, currentOnClick, currentOnLongClick)
            .height(32.dp)
            .clip(RoundedCornerShape(6.dp)),
        color = backgroundColor,
        border = border,
        shape = RoundedCornerShape(6.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (isActive || isLocked || isPressed) FontWeight.Bold else FontWeight.SemiBold,
                color = textColor
            )
        }
    }
}
