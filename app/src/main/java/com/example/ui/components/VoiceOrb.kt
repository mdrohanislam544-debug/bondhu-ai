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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.OrbPulseSpeed
import com.example.ui.OrbMode
import com.example.ui.theme.KoreanCobalt
import com.example.ui.theme.LocalBondhuColors
import com.example.ui.theme.MintTeal
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun VoiceOrb(
    orbMode: OrbMode,
    pulseSpeed: OrbPulseSpeed,
    audioLevel: Float,
    orbSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentDesc = stringResource(R.string.cd_voice_orb)
    val interactionSource = remember { MutableInteractionSource() }
    val bondhuColors = LocalBondhuColors.current
    val errorColor = MaterialTheme.colorScheme.error

    val baseDuration = when (orbMode) {
        OrbMode.IDLE -> pulseSpeed.durationMs
        OrbMode.LISTENING -> (pulseSpeed.durationMs * 0.6f).toInt().coerceAtLeast(850)
        OrbMode.THINKING -> (pulseSpeed.durationMs * 0.55f).toInt().coerceAtLeast(800)
        OrbMode.SPEAKING -> (pulseSpeed.durationMs * 0.5f).toInt().coerceAtLeast(750)
        OrbMode.ERROR -> 2600
    }

    val infiniteTransition = rememberInfiniteTransition(label = "orb_infinite")

    val breathPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = baseDuration, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_breath"
    )

    val ripplePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = baseDuration + 500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_ripple"
    )

    val rotationDegrees by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (orbMode == OrbMode.THINKING) 2600 else 9000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_rotation"
    )

    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_wave"
    )

    val reactiveAudio by animateFloatAsState(
        targetValue = when (orbMode) {
            OrbMode.LISTENING -> audioLevel.coerceIn(0.12f, 1f)
            OrbMode.SPEAKING -> 0.5f + 0.3f * sin(wavePhase * 2f) * 0.5f + 0.15f
            OrbMode.THINKING -> 0.35f
            OrbMode.IDLE -> 0.08f
            OrbMode.ERROR -> 0.04f
        },
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 300f),
        label = "orb_audio_reactivity"
    )

    val primaryAccent = if (orbMode == OrbMode.ERROR) errorColor else KoreanCobalt
    val secondaryAccent = if (orbMode == OrbMode.ERROR) errorColor.copy(alpha = 0.7f) else MintTeal

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(orbSize)
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .testTag("voice_orb")
            .semantics {
                this.contentDescription = contentDesc
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f
            val coreBaseRadius = maxRadius * (0.46f + 0.03f * breathPhase + 0.04f * reactiveAudio)

            // Soft minimal ambient wash
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to primaryAccent.copy(alpha = 0.14f + 0.08f * reactiveAudio),
                        0.55f to secondaryAccent.copy(alpha = 0.08f + 0.04f * breathPhase),
                        1.0f to Color.Transparent
                    ),
                    center = center,
                    radius = maxRadius * 0.96f
                ),
                radius = maxRadius * 0.96f,
                center = center
            )

            // Crisp expanding hairline ripple
            for (index in 0..1) {
                val offsetPhase = (ripplePhase + index * 0.5f) % 1f
                val ringRadius = coreBaseRadius + (maxRadius * 0.38f * offsetPhase)
                val ringAlpha = (1f - offsetPhase) * (0.28f + 0.24f * reactiveAudio)
                val ringColor = if (index == 0) primaryAccent else secondaryAccent
                drawCircle(
                    color = ringColor.copy(alpha = ringAlpha.coerceIn(0f, 0.55f)),
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = 1.4.dp.toPx())
                )
            }

            // Precision Korean Cobalt + Mint Teal orbital ring
            rotate(degrees = rotationDegrees, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        0.0f to primaryAccent.copy(alpha = 0.85f),
                        0.35f to secondaryAccent.copy(alpha = 0.85f),
                        0.7f to primaryAccent.copy(alpha = 0.25f),
                        1.0f to primaryAccent.copy(alpha = 0.85f),
                        center = center
                    ),
                    radius = coreBaseRadius * 1.18f,
                    center = center,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Crisp elevated circle core
            drawCircle(
                color = bondhuColors.cardSurface,
                radius = coreBaseRadius,
                center = center
            )
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        primaryAccent.copy(alpha = 0.16f),
                        secondaryAccent.copy(alpha = 0.12f)
                    ),
                    start = Offset(center.x - coreBaseRadius, center.y - coreBaseRadius),
                    end = Offset(center.x + coreBaseRadius, center.y + coreBaseRadius)
                ),
                radius = coreBaseRadius,
                center = center
            )
            drawCircle(
                color = primaryAccent.copy(alpha = 0.28f),
                radius = coreBaseRadius,
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )
        }

        // Center crisp icon
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(orbSize * 0.34f)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(primaryAccent, secondaryAccent)
                    )
                )
        ) {
            Icon(
                imageVector = if (orbMode == OrbMode.LISTENING || orbMode == OrbMode.SPEAKING) {
                    Icons.Rounded.GraphicEq
                } else {
                    Icons.Rounded.Mic
                },
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(orbSize * 0.18f)
            )
        }
    }
}

@Composable
fun VoiceWaveBadge(
    orbMode: OrbMode,
    audioLevel: Float,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isListening = orbMode == OrbMode.LISTENING
    val isSpeaking = orbMode == OrbMode.SPEAKING
    val isThinking = orbMode == OrbMode.THINKING
    val bondhuColors = LocalBondhuColors.current

    val accentColor by animateColorAsState(
        targetValue = when (orbMode) {
            OrbMode.LISTENING -> KoreanCobalt
            OrbMode.SPEAKING -> MintTeal
            OrbMode.THINKING -> KoreanCobalt
            else -> bondhuColors.textMuted
        },
        label = "badge_accent"
    )

    val containerBg by animateColorAsState(
        targetValue = when (orbMode) {
            OrbMode.LISTENING -> bondhuColors.cobaltContainer
            OrbMode.SPEAKING -> bondhuColors.mintContainer
            OrbMode.THINKING -> bondhuColors.cobaltContainer
            else -> bondhuColors.cardSurface
        },
        label = "badge_bg"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "voice_wave_badge")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isThinking) 1200 else 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val labelText = when {
        isListening -> stringResource(R.string.status_listening)
        isSpeaking -> stringResource(R.string.status_speaking)
        isThinking -> stringResource(R.string.status_thinking)
        else -> stringResource(R.string.status_ready)
    }

    val stopLabel = stringResource(R.string.stop_voice_label)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .background(containerBg)
            .border(1.dp, accentColor.copy(alpha = 0.38f), RoundedCornerShape(50))
            .clickable(
                role = Role.Button,
                onClick = onStopClick
            )
            .padding(start = 12.dp, end = 10.dp, top = 6.dp, bottom = 6.dp)
            .testTag("voice_wave_badge")
    ) {
        // 4 crisp animated wave bars
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.5.dp),
            modifier = Modifier.height(16.dp)
        ) {
            val baseAmps = listOf(0.55f, 0.95f, 0.72f, 0.85f)
            baseAmps.forEachIndexed { idx, base ->
                val wave = (0.35f + 0.65f * ((sin(phase + idx * 1.15f) + 1f) * 0.5f))
                val boost = if (isListening) (0.35f + 0.65f * audioLevel.coerceIn(0f, 1f)) else 1f
                val barHeight = (4f + 11f * base * wave * boost).coerceIn(4f, 16f)
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .height(barHeight.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accentColor)
                )
            }
        }

        Text(
            text = labelText,
            style = MaterialTheme.typography.labelMedium,
            color = accentColor
        )

        if (isSpeaking || isListening) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(accentColor)
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = stringResource(R.string.cd_stop_speaking),
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = stopLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }
    }
}
