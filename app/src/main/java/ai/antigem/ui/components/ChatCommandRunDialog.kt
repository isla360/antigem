package ai.antigem.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ai.antigem.data.run.RunManager
import ai.antigem.theme.ClaudeTerracotta
import ai.antigem.ui.ide.ManagedExecutionRunnerSheet
import ai.antigem.i18n.L

/**
 * Runs a chat bash command via [RunManager] so it starts in a compact overlay, can be expanded for interactive
 * editing, minimized back to compact mode, or sent to the background without stopping the running process.
 */
@Composable
fun ChatCommandRunDialog(command: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val runs by RunManager.runs.collectAsState()
    var runId by remember { mutableStateOf<String?>(null) }
    var isExpanded by remember { mutableStateOf(false) }
    val activeRun = runId?.let { id -> runs.find { it.id == id } }

    Dialog(
        onDismissRequest = {
            if (activeRun != null && isExpanded) {
                isExpanded = false
            } else {
                onDismiss()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = activeRun == null || !isExpanded,
            usePlatformDefaultWidth = false
        )
    ) {
        if (activeRun != null) {
            val sizeModifier = if (isExpanded) {
                Modifier.fillMaxWidth(0.97f).fillMaxHeight(0.92f)
            } else {
                Modifier.fillMaxWidth(0.95f).height(310.dp)
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ai.antigem.theme.AppColors.editorBg,
                border = BorderStroke(1.dp, ai.antigem.theme.AppColors.editorBorder),
                modifier = sizeModifier
                    .imePadding()
                    .clip(RoundedCornerShape(16.dp))
            ) {
                ManagedExecutionRunnerSheet(
                    entry = activeRun,
                    isExpanded = isExpanded,
                    onToggleExpand = { isExpanded = !isExpanded },
                    onMinimizeToBackground = onDismiss,
                    onRestart = { RunManager.restart(context, activeRun.id) },
                    onStop = { RunManager.stop(activeRun.id) },
                    onCloseAndStop = {
                        RunManager.remove(activeRun.id)
                        onDismiss()
                    }
                )
            }
        } else {
            CommandConfirmCard(
                initial = command,
                onCancel = onDismiss,
                onRunBackground = { cmd ->
                    RunManager.start(
                        context = context,
                        name = L.components.chatCommandRun.chatCommand,
                        command = cmd,
                        folder = "",
                        origin = "chat"
                    )
                    onDismiss()
                },
                onRun = { cmd ->
                    val entry = RunManager.start(
                        context = context,
                        name = L.components.chatCommandRun.chatCommand,
                        command = cmd,
                        folder = "",
                        origin = "chat"
                    )
                    runId = entry.id
                    isExpanded = false
                }
            )
        }
    }
}

@Composable
private fun CommandConfirmCard(
    initial: String,
    onCancel: () -> Unit,
    onRunBackground: (String) -> Unit,
    onRun: (String) -> Unit
) {
    var value by remember { mutableStateOf(TextFieldValue(initial, selection = TextRange(initial.length))) }
    val focusRequester = remember { FocusRequester() }
    val canRun = value.text.isNotBlank()
    // A one-line command runs on Enter; a multi-line one (heredocs, scripts) needs Enter for new lines, so Shift+Enter / the button run it
    val singleLine = !initial.contains('\n')
    val run = { if (canRun) onRun(value.text.trim()) }

    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ai.antigem.theme.AppColors.editorBg,
        border = BorderStroke(1.dp, ai.antigem.theme.AppColors.editorBorder),
        shadowElevation = 16.dp,
        modifier = Modifier.fillMaxWidth(0.94f).imePadding()
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(ClaudeTerracotta.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Terminal, null, tint = ClaudeTerracotta, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(L.components.chatCommandRun.runInTerminal, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(L.components.chatCommandRun.opensANewTerminalSessionEdit, fontSize = 12.sp, color = ai.antigem.theme.AppColors.editorMuted)
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ai.antigem.theme.AppColors.terminalBg,
                border = BorderStroke(1.dp, ClaudeTerracotta.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text("$ ", fontFamily = FontFamily.Monospace, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ClaudeTerracotta)
                    androidx.compose.foundation.text.BasicTextField(
                        value = value,
                        onValueChange = { value = it },
                        singleLine = singleLine,
                        maxLines = if (singleLine) 1 else 12,
                        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp, color = ai.antigem.theme.AppColors.onTerminal(ai.antigem.theme.AppColors.editorText)),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(ClaudeTerracotta),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            imeAction = if (singleLine) ImeAction.Go else ImeAction.Default
                        ),
                        keyboardActions = KeyboardActions(onGo = { run() }),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                            .onPreviewKeyEvent { e ->
                                val enter = e.key == Key.Enter || e.key == Key.NumPadEnter
                                if (enter && e.type == KeyEventType.KeyDown && (singleLine || e.isShiftPressed)) { run(); true } else false
                            }
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCancel) { Text(L.common.cancel, color = ai.antigem.theme.AppColors.editorMuted) }
                Spacer(Modifier.width(6.dp))
                OutlinedButton(
                    onClick = { if (canRun) onRunBackground(value.text.trim()) },
                    enabled = canRun,
                    border = BorderStroke(1.dp, ClaudeTerracotta.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ClaudeTerracotta),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text(L.homescreen.settings.background)
                }
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = run,
                    enabled = canRun,
                    colors = ButtonDefaults.buttonColors(containerColor = ClaudeTerracotta, contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 16.dp)
                ) {
                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(L.common.run)
                }
            }
        }
    }
}
