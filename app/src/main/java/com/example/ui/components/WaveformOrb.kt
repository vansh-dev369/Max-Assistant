package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ui.MaxOrbState
import com.example.ui.theme.HudAmberThinking
import com.example.ui.theme.HudCoralError
import com.example.ui.theme.HudCyanGlow
import com.example.ui.theme.HudCyanPrimary
import com.example.ui.theme.HudTealAccent
import com.example.ui.theme.HudVoidBackground
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun WaveformOrb(
    orbState: MaxOrbState,
    audioLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "max_orb_loop")

    val rotationOuter by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer_rotation"
    )

    val rotationInner by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner_rotation"
    )

    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val idleBreath by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idle_breath"
    )

    val smoothedAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "smoothed_audio"
    )

    val activeAccent by animateColorAsState(
        targetValue = when (orbState) {
            MaxOrbState.IDLE -> HudCyanPrimary
            MaxOrbState.LISTENING -> HudCyanGlow
            MaxOrbState.THINKING -> HudAmberThinking
            MaxOrbState.SPEAKING -> HudTealAccent
            MaxOrbState.ERROR -> HudCoralError
        },
        animationSpec = tween(250),
        label = "orb_accent"
    )

    val stateLabel = when (orbState) {
        MaxOrbState.IDLE -> "TAP TO SPEAK"
        MaxOrbState.LISTENING -> "LISTENING"
        MaxOrbState.THINKING -> "PROCESSING"
        MaxOrbState.SPEAKING -> "SPEAKING"
        MaxOrbState.ERROR -> "TAP TO RETRY"
    }

    val stateIcon = when (orbState) {
        MaxOrbState.IDLE -> Icons.Filled.Mic
        MaxOrbState.LISTENING -> Icons.Filled.GraphicEq
        MaxOrbState.THINKING -> Icons.Filled.Psychology
        MaxOrbState.SPEAKING -> Icons.Filled.VolumeUp
        MaxOrbState.ERROR -> Icons.Filled.WarningAmber
    }

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(196.dp)
            .clip(CircleShape)
            .testTag("orb_mic_button")
            .semantics { contentDescription = "Max Voice Orb: $stateLabel" }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = activeAccent),
                onClick = onClick
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f

            val dynamicBoost = when (orbState) {
                MaxOrbState.LISTENING -> 0.16f + smoothedAudio * 0.84f
                MaxOrbState.SPEAKING -> 0.25f + smoothedAudio * 0.75f
                MaxOrbState.THINKING -> 0.48f
                MaxOrbState.IDLE -> (idleBreath - 0.92f) * 1.4f
                MaxOrbState.ERROR -> 0.2f
            }

            // Ambient radial halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        activeAccent.copy(alpha = 0.26f + dynamicBoost * 0.2f),
                        activeAccent.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxRadius
                ),
                radius = maxRadius,
                center = center
            )

            // Outer dashed tactical reticle
            val outerRingRadius = maxRadius * 0.84f
            drawCircle(
                color = activeAccent.copy(alpha = 0.35f),
                radius = outerRingRadius,
                center = center,
                style = Stroke(
                    width = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f), rotationOuter)
                )
            )

            // Thinking orbital sweep arc
            if (orbState == MaxOrbState.THINKING) {
                drawArc(
                    color = HudAmberThinking,
                    startAngle = rotationInner * 1.6f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(center.x - outerRingRadius, center.y - outerRingRadius),
                    size = androidx.compose.ui.geometry.Size(outerRingRadius * 2f, outerRingRadius * 2f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Circular 48-bar reactive audio spectrum ring
            val barCount = 48
            val baseBarRadius = maxRadius * 0.56f
            for (i in 0 until barCount) {
                val angleRad = (i.toFloat() / barCount) * 2f * PI.toFloat() +
                    (rotationOuter * PI.toFloat() / 180f) * 0.25f
                val harmonic = sin(i * 0.55f + wavePhase * 2f) * 0.5f + 0.5f
                val harmonic2 = cos(i * 0.35f - wavePhase * 1.5f) * 0.5f + 0.5f
                val barMagnitude = when (orbState) {
                    MaxOrbState.LISTENING -> 4.dp.toPx() + (smoothedAudio * 24.dp.toPx() * (0.4f + 0.6f * harmonic))
                    MaxOrbState.SPEAKING -> 5.dp.toPx() + (smoothedAudio * 22.dp.toPx() * (0.35f + 0.65f * harmonic2))
                    MaxOrbState.THINKING -> 6.dp.toPx() + (12.dp.toPx() * harmonic)
                    MaxOrbState.IDLE -> 3.dp.toPx() + (4.dp.toPx() * harmonic * idleBreath)
                    MaxOrbState.ERROR -> 4.dp.toPx()
                }
                val startR = baseBarRadius
                val endR = baseBarRadius + barMagnitude
                val sx = center.x + cos(angleRad) * startR
                val sy = center.y + sin(angleRad) * startR
                val ex = center.x + cos(angleRad) * endR
                val ey = center.y + sin(angleRad) * endR

                drawLine(
                    color = activeAccent.copy(alpha = 0.45f + 0.55f * harmonic),
                    start = Offset(sx, sy),
                    end = Offset(ex, ey),
                    strokeWidth = 2.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Inner glowing core circle
            val coreRadius = maxRadius * (0.46f * if (orbState == MaxOrbState.IDLE) idleBreath else 1f)
            drawCircle(
                color = HudVoidBackground.copy(alpha = 0.88f),
                radius = coreRadius,
                center = center
            )
            drawCircle(
                color = activeAccent.copy(alpha = 0.85f),
                radius = coreRadius,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = stateIcon,
                contentDescription = null,
                tint = activeAccent,
                modifier = Modifier.size(30.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stateLabel,
                style = MaterialTheme.typography.labelSmall,
                color = activeAccent
            )
        }
    }
}
