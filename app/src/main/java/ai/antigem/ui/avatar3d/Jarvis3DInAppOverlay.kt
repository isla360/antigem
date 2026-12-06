package ai.antigem.ui.avatar3d

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.antigem.data.avatar3d.JarvisCompanionBrain
import ai.antigem.data.avatar3d.JarvisCompanionBrain.AvatarPose
import ai.antigem.data.avatar3d.JarvisCompanionBrain.WindowMode
import ai.antigem.data.jarvis.JarvisController
import ai.antigem.data.jarvis.JarvisController.Phase
import ai.antigem.data.jarvis.JarvisPreferences
import ai.antigem.ui.jarvis.JarvisQuickSettings
import kotlin.math.roundToInt

/**
 * In-app Jarvis 3D overlay:
 * - [WindowMode.MINI]: draggable floating 3D avatar with floating mini utterance/status bubbles & quick controls.
 * - [WindowMode.CHAT_WINDOW]: centered, draggable, freely resizable floating chat & command center.
 */
@Composable
fun Jarvis3DInAppOverlay(
    onTalk: () -> Unit,
    onNoticeAction: (String) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val s = rememberAvatarStrings()

    val companion by JarvisCompanionBrain.state.collectAsState()
    val phase by JarvisController.phase.collectAsState()
    val windowMode by JarvisCompanionBrain.windowMode.collectAsState()
    val panelOpen by JarvisController.panelOpen.collectAsState()
    val quickOpen by JarvisController.quickSettingsOpen.collectAsState()
    val notice by JarvisController.notice.collectAsState()
    val theme by JarvisPreferences.avatar3dTheme.state.collectAsState()
    val sizePref by JarvisPreferences.avatar3dSize.state.collectAsState()
    val orbSide by JarvisPreferences.orbSide.state.collectAsState()
    val orbY by JarvisPreferences.orbY.state.collectAsState()

    val accent = themeAccentColor(theme)
    val stateTint = poseColor(companion.pose, accent)
    val showChatWindow = windowMode == WindowMode.CHAT_WINDOW || panelOpen

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val screenH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val maxWDp = maxWidth
        val maxHDp = maxHeight

        if (showChatWindow) {
            var winW by remember { mutableFloatStateOf(JarvisPreferences.floatingChatWidthDp.value) }
            var winH by remember { mutableFloatStateOf(JarvisPreferences.floatingChatHeightDp.value) }
            var winOffX by remember { mutableFloatStateOf(0f) }
            var winOffY by remember { mutableFloatStateOf(0f) }
            var isExpandedPreset by remember { mutableStateOf(false) }

            val minW = 265f
            val minH = 330f
            val maxAllowedW = (maxWDp.value - 12f).coerceAtLeast(minW)
            val maxAllowedH = (maxHDp.value - 48f).coerceAtLeast(minH)
            val clampedW = winW.coerceIn(minW, maxAllowedW)
            val clampedH = winH.coerceIn(minH, maxAllowedH)

            val winWPx = with(density) { clampedW.dp.toPx() }
            val winHPx = with(density) { clampedH.dp.toPx() }
            val maxOffX = ((screenW - winWPx) * 0.5f).coerceAtLeast(0f)
            val maxOffY = ((screenH - winHPx) * 0.5f).coerceAtLeast(0f)

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                JarvisFloatingChatWindow(
                    onMinimize = {
                        JarvisController.panelOpen.value = false
                        JarvisCompanionBrain.windowMode.value = WindowMode.MINI
                    },
                    onDragWindow = { dx, dy ->
                        winOffX = (winOffX + dx).coerceIn(-maxOffX, maxOffX)
                        winOffY = (winOffY + dy).coerceIn(-maxOffY, maxOffY)
                    },
                    onResizeWindow = { dw, dh ->
                        val dwDp = with(density) { dw.toDp().value }
                        val dhDp = with(density) { dh.toDp().value }
                        winW = (winW + dwDp).coerceIn(minW, maxAllowedW)
                        winH = (winH + dhDp).coerceIn(minH, maxAllowedH)
                        JarvisPreferences.floatingChatWidthDp.set(winW)
                        JarvisPreferences.floatingChatHeightDp.set(winH)
                    },
                    onToggleSizePreset = {
                        isExpandedPreset = !isExpandedPreset
                        if (isExpandedPreset) {
                            winW = (maxWDp.value - 18f).coerceIn(minW, maxAllowedW)
                            winH = (maxHDp.value * 0.82f).coerceIn(minH, maxAllowedH)
                            winOffX = 0f
                            winOffY = 0f
                        } else {
                            winW = 340f.coerceIn(minW, maxAllowedW)
                            winH = 500f.coerceIn(minH, maxAllowedH)
                        }
                        JarvisPreferences.floatingChatWidthDp.set(winW)
                        JarvisPreferences.floatingChatHeightDp.set(winH)
                    },
                    onTalk = onTalk,
                    onToggleLiveCall = { JarvisCompanionBrain.toggleLiveCall(context) },
                    onNoticeAction = onNoticeAction,
                    isExpandedPreset = isExpandedPreset,
                    floatingOverApps = false,
                    modifier = Modifier
                        .offset { IntOffset(winOffX.roundToInt(), winOffY.roundToInt()) }
                        .size(clampedW.dp, clampedH.dp)
                )
            }
        } else {
            // ---- MINI FLOATING 3D AVATAR + FLOATING MINI UTTERANCE BUBBLES
            val baseDp = when (sizePref) {
                "small" -> 84.dp
                "large" -> 124.dp
                else -> 104.dp
            }
            val activeBoost = if (companion.pose == AvatarPose.WORKING_LAPTOP ||
                companion.pose == AvatarPose.SEARCHING_WEB ||
                companion.pose == AvatarPose.SPEAKING
            ) 12.dp else 0.dp
            val avatarDp = baseDp + activeBoost
            val avatarPx = with(density) { avatarDp.toPx() }
            val marginPx = with(density) { 8.dp.toPx() }
            val topPx = with(density) { 58.dp.toPx() }
            val bottomPx = with(density) { 86.dp.toPx() }
            val usableH = (screenH - topPx - bottomPx - avatarPx).coerceAtLeast(1f)

            var dragging by remember { mutableStateOf(false) }
            var dragX by remember { mutableFloatStateOf(0f) }
            var dragY by remember { mutableFloatStateOf(0f) }

            val baseX = if (orbSide == "left") marginPx else (screenW - marginPx - avatarPx).coerceAtLeast(0f)
            val baseY = topPx + orbY.coerceIn(0f, 1f) * usableH
            val posX = if (dragging) dragX else baseX
            val posY = if (dragging) dragY else baseY
            val onLeftSide = (posX + avatarPx * 0.5f) < (screenW * 0.5f)

            // Floating mini utterance / status bubble beside or above the avatar
            val bubbleText = companion.latestBubble
            val bubbleMaxW = with(density) { 210.dp.toPx() }
            val bubbleX = if (onLeftSide) {
                (posX + avatarPx + marginPx).coerceAtMost((screenW - bubbleMaxW - marginPx).coerceAtLeast(0f))
            } else {
                (posX - bubbleMaxW - marginPx).coerceAtLeast(marginPx)
            }
            val bubbleY = (posY + avatarPx * 0.12f).coerceIn(topPx, (screenH - bottomPx).coerceAtLeast(topPx))

            // 1. Notice chip if present
            notice?.let { n ->
                Row(
                    modifier = Modifier
                        .offset { IntOffset(marginPx.roundToInt(), topPx.roundToInt()) }
                        .widthIn(max = 310.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xF0101827))
                        .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                        .clickable { JarvisController.clearNotice() }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(n.text, color = Color.White, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    n.action?.let { act ->
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (act == "mic") "Allow" else "Fix",
                            color = Color.Black,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xFFF59E0B))
                                .clickable { onNoticeAction(act) }
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // 2. Floating Mini Utterance / Work Bubble
            AnimatedVisibility(
                visible = bubbleText.isNotBlank(),
                enter = fadeIn() + scaleIn(initialScale = 0.88f),
                exit = fadeOut() + scaleOut(targetScale = 0.9f),
                modifier = Modifier.offset { IntOffset(bubbleX.roundToInt(), bubbleY.roundToInt()) }
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 96.dp, max = 210.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xEE131E33), Color(0xEE090E1A))))
                        .border(1.dp, stateTint.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                        .clickable { JarvisCompanionBrain.windowMode.value = WindowMode.CHAT_WINDOW }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(stateTint))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            poseDisplayLabel(companion.pose, s),
                            color = stateTint,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = s.dismiss,
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { JarvisCompanionBrain.dismissBubble() }
                        )
                    }
                    if (bubbleText.isNotBlank()) {
                        Text(
                            bubbleText,
                            color = Color.White.copy(alpha = 0.94f),
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        s.tapToExpand,
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 9.sp
                    )
                }
            }

            // 3. Floating 3D Avatar + quick action mini pills
            Column(
                modifier = Modifier.offset { IntOffset(posX.roundToInt(), posY.roundToInt()) },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(avatarDp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.radialGradient(
                                listOf(stateTint.copy(alpha = 0.16f), Color(0x66080D18))
                            )
                        )
                        .border(1.2.dp, stateTint.copy(alpha = 0.48f), RoundedCornerShape(24.dp))
                        .pointerInput(screenW, screenH, avatarPx) {
                            detectDragGestures(
                                onDragStart = {
                                    dragging = true
                                    dragX = baseX
                                    dragY = baseY
                                },
                                onDrag = { change, drag ->
                                    change.consume()
                                    dragX = (dragX + drag.x).coerceIn(0f, (screenW - avatarPx).coerceAtLeast(0f))
                                    dragY = (dragY + drag.y).coerceIn(topPx, (screenH - bottomPx - avatarPx).coerceAtLeast(topPx))
                                },
                                onDragEnd = {
                                    dragging = false
                                    val side = if (dragX + avatarPx * 0.5f < screenW * 0.5f) "left" else "right"
                                    val ratio = ((dragY - topPx) / usableH).coerceIn(0f, 1f)
                                    JarvisPreferences.orbSide.set(side)
                                    JarvisPreferences.orbY.set(ratio)
                                },
                                onDragCancel = { dragging = false }
                            )
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = {
                                    val currentPhase = JarvisController.phase.value
                                    if (currentPhase == Phase.LISTENING || currentPhase == Phase.SPEAKING) {
                                        JarvisController.cancelCapture()
                                        JarvisController.silence()
                                    } else {
                                        JarvisCompanionBrain.windowMode.value = WindowMode.CHAT_WINDOW
                                    }
                                },
                                onLongPress = { JarvisCompanionBrain.windowMode.value = WindowMode.CHAT_WINDOW }
                            )
                        }
                ) {
                    Jarvis3DAvatarView(
                        pose = companion.pose,
                        voiceLevel = companion.voiceLevel,
                        micLevel = companion.micLevel,
                        theme = theme,
                        compact = true,
                        paused = false,
                        statusText = companion.statusLabel,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (companion.activeTasks > 0 || companion.needsAttention) {
                        val badgeColor = if (companion.needsAttention) Color(0xFFF59E0B) else Color(0xFF8B5CF6)
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(badgeColor)
                                .border(1.5.dp, Color(0xFF0A0F1C), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (companion.needsAttention) "!" else companion.activeTasks.coerceAtMost(9).toString(),
                                color = Color.White,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                // Mini quick controls under avatar: Chat Window, Mic & Live Call
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xD80A101E))
                        .border(0.8.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.ChatBubble,
                        contentDescription = s.tabChat,
                        tint = accent,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { JarvisCompanionBrain.windowMode.value = WindowMode.CHAT_WINDOW }
                    )
                    val listening = phase == Phase.LISTENING
                    Icon(
                        if (listening) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = if (listening) s.stop else s.poseListening,
                        tint = if (listening) Color(0xFFEF4444) else accent,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { onTalk() }
                    )
                    val callTint = if (companion.liveCallActive) Color(0xFFEF4444) else Color(0xFF22C55E)
                    Icon(
                        if (companion.liveCallActive) Icons.Filled.CallEnd else Icons.Filled.Phone,
                        contentDescription = s.liveCall,
                        tint = callTint,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { JarvisCompanionBrain.toggleLiveCall(context) }
                    )
                }
            }
        }
    }

    if (quickOpen) {
        JarvisQuickSettings(onClose = { JarvisController.quickSettingsOpen.value = false })
    }
}
