package ai.antigem.ui.avatar3d

import ai.antigem.R
import ai.antigem.data.avatar3d.JarvisCompanionBrain.AvatarPose
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin

/**
 * Pure Compose 2D anime companion sprite renderer.
 * Displays high-res transparent PNG sprites per [AvatarPose] with a theme/pose
 * radial aura and smooth pose-reactive motion (pausing cleanly when [paused] is true).
 */
@Composable
fun Jarvis3DAvatarView(
    pose: AvatarPose,
    voiceLevel: Float,
    micLevel: Float,
    theme: String,
    compact: Boolean,
    paused: Boolean,
    statusText: String,
    modifier: Modifier = Modifier
) {
    val accent = remember(theme) { themeAccentColor(theme) }
    val tint = remember(pose, accent) { poseColor(pose, accent) }

    var phaseSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(paused) {
        if (paused) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos).coerceIn(0L, 50_000_000L)) / 1_000_000_000f
                    phaseSec = (phaseSec + dt) % 600f
                }
                lastNanos = now
            }
        }
    }

    val rawAudioLevel = when (pose) {
        AvatarPose.SPEAKING -> voiceLevel.coerceIn(0f, 1f)
        AvatarPose.LISTENING -> micLevel.coerceIn(0f, 1f)
        else -> 0f
    }
    val smoothAudio by animateFloatAsState(
        targetValue = rawAudioLevel,
        animationSpec = tween(durationMillis = 85),
        label = "animeAudioLevel"
    )

    // Pose-specific procedural kinematics
    val motionScale = if (compact) 0.75f else 1f
    var offsetYFactor = 0f
    var offsetXFactor = 0f
    var rotZ = 0f
    var scaleBoost = 1f
    var auraPulse = 0.5f

    if (!paused) {
        when (pose) {
            AvatarPose.IDLE -> {
                val breath = sin(phaseSec * 2.1f)
                offsetYFactor = breath * 0.014f * motionScale
                rotZ = sin(phaseSec * 1.15f) * 1.2f
                scaleBoost = 1f + (breath * 0.012f)
                auraPulse = 0.45f + 0.15f * sin(phaseSec * 1.6f)
            }
            AvatarPose.LISTENING -> {
                val nod = sin(phaseSec * 3.4f)
                offsetYFactor = (-0.012f + nod * 0.010f) * motionScale
                rotZ = -2.4f + sin(phaseSec * 2.0f) * 1.0f
                scaleBoost = 1.02f + smoothAudio * 0.045f
                auraPulse = 0.55f + smoothAudio * 0.42f + 0.08f * sin(phaseSec * 4.5f)
            }
            AvatarPose.SPEAKING -> {
                val bounce = abs(sin(phaseSec * 7.0f))
                offsetYFactor = (-0.010f - bounce * (0.012f + smoothAudio * 0.022f)) * motionScale
                rotZ = sin(phaseSec * 3.8f) * (1.2f + smoothAudio * 2.4f)
                scaleBoost = 1.015f + smoothAudio * 0.055f + bounce * 0.012f
                auraPulse = 0.58f + smoothAudio * 0.40f
            }
            AvatarPose.WORKING_LAPTOP -> {
                val tap = sin(phaseSec * 8.5f)
                offsetYFactor = abs(tap) * 0.010f * motionScale
                offsetXFactor = sin(phaseSec * 4.2f) * 0.008f * motionScale
                rotZ = tap * 0.9f
                scaleBoost = 1.0f + sin(phaseSec * 2.4f) * 0.008f
                auraPulse = 0.52f + 0.22f * abs(sin(phaseSec * 3.0f))
            }
            AvatarPose.SEARCHING_WEB -> {
                val scan = sin(phaseSec * 2.4f)
                offsetXFactor = scan * 0.018f * motionScale
                offsetYFactor = sin(phaseSec * 3.6f) * 0.010f * motionScale
                rotZ = scan * 3.2f
                scaleBoost = 1.02f + 0.015f * sin(phaseSec * 2.8f)
                auraPulse = 0.56f + 0.24f * sin(phaseSec * 4.0f)
            }
            AvatarPose.ALERT_DONE -> {
                val hop = abs(sin(phaseSec * 5.2f))
                offsetYFactor = -hop * 0.028f * motionScale
                rotZ = sin(phaseSec * 5.2f) * 3.0f
                scaleBoost = 1.035f + hop * 0.03f
                auraPulse = 0.72f + 0.25f * hop
            }
        }
    }

    val semanticModifier = if (statusText.isNotBlank()) {
        modifier.semantics { contentDescription = statusText }
    } else {
        modifier
    }

    Box(
        modifier = semanticModifier,
        contentAlignment = Alignment.Center
    ) {
        // Soft theme & pose aura glow behind the sprite
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = size.minDimension
            if (minDim > 1f) {
                val radius = (minDim * 0.49f).coerceAtLeast(1f)
                val alphaCore = (0.34f * auraPulse).coerceIn(0.08f, 0.55f)
                val alphaMid = (0.14f * auraPulse).coerceIn(0.04f, 0.30f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            tint.copy(alpha = alphaCore),
                            accent.copy(alpha = alphaMid),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )

                if (pose == AvatarPose.LISTENING || pose == AvatarPose.SPEAKING || pose == AvatarPose.ALERT_DONE) {
                    val ringRadius = minDim * (0.41f + smoothAudio * 0.055f)
                    drawCircle(
                        color = tint.copy(alpha = (0.28f + smoothAudio * 0.42f).coerceIn(0.15f, 0.75f)),
                        radius = ringRadius,
                        center = center,
                        style = Stroke(width = (if (compact) 1.5f else 2.2f).dp.toPx())
                    )
                }
            }
        }

        val spritePad = if (compact) 3.dp else 6.dp
        Crossfade(
            targetState = pose,
            animationSpec = tween(durationMillis = 220),
            modifier = Modifier
                .fillMaxSize()
                .padding(spritePad)
                .graphicsLayer {
                    translationX = size.width * offsetXFactor
                    translationY = size.height * offsetYFactor
                    rotationZ = rotZ
                    scaleX = scaleBoost
                    scaleY = scaleBoost
                },
            label = "animeAvatarPose"
        ) { currentPose ->
            Image(
                painter = painterResource(id = poseDrawableRes(currentPose)),
                contentDescription = statusText.ifBlank { null },
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private fun poseDrawableRes(pose: AvatarPose): Int = when (pose) {
    AvatarPose.IDLE -> R.drawable.avatar_anime_idle
    AvatarPose.LISTENING -> R.drawable.avatar_anime_listening
    AvatarPose.SPEAKING -> R.drawable.avatar_anime_speaking
    AvatarPose.WORKING_LAPTOP -> R.drawable.avatar_anime_working
    AvatarPose.SEARCHING_WEB -> R.drawable.avatar_anime_searching
    AvatarPose.ALERT_DONE -> R.drawable.avatar_anime_done
}
