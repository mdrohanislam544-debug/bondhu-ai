package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChangeHistory
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import com.example.BuildConfig
import com.example.R
import com.example.data.AssistantTone
import com.example.data.AvatarPersonaMode
import com.example.data.HudTaskItem
import com.example.data.OrbPulseSpeed
import com.example.ui.OrbMode
import com.example.ui.QuickActionType
import com.example.ui.theme.LocalBondhuColors
import com.example.voice.CartesiaTtsStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun rememberHudChamferShape(cutSize: Dp = 10.dp): Shape {
    val cutPx = with(LocalDensity.current) { cutSize.toPx() }
    return GenericShape { size, _ ->
        val c = cutPx.coerceAtMost(minOf(size.width, size.height) * 0.35f)
        moveTo(c, 0f)
        lineTo(size.width - c, 0f)
        lineTo(size.width, c)
        lineTo(size.width, size.height - c)
        lineTo(size.width - c, size.height)
        lineTo(c, size.height)
        lineTo(0f, size.height - c)
        lineTo(0f, c)
        close()
    }
}

@Composable
fun CyberGridBackground(
    modifier: Modifier = Modifier
) {
    val bondhuColors = LocalBondhuColors.current
    val gridColor = bondhuColors.hudGridLine
    val cyanGlow = bondhuColors.hudCyan
    val headerGlow = bondhuColors.hudHeaderGreen

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bondhuColors.canvasBackground)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Top tactical emerald glow wash
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to headerGlow.copy(alpha = if (bondhuColors.isDark) 0.24f else 0.10f),
                        0.18f to headerGlow.copy(alpha = if (bondhuColors.isDark) 0.08f else 0.03f),
                        0.38f to Color.Transparent
                    )
                )
            )

            // Center-right cyan ambient hologram glow
            val glowCenter = Offset(size.width * 0.68f, size.height * 0.45f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        cyanGlow.copy(alpha = if (bondhuColors.isDark) 0.14f else 0.06f),
                        Color.Transparent
                    ),
                    center = glowCenter,
                    radius = size.minDimension * 0.62f
                ),
                radius = size.minDimension * 0.62f,
                center = glowCenter
            )

            // Orthogonal blueprint grid lines
            val spacing = 30.dp.toPx()
            val lineAlpha = if (bondhuColors.isDark) 0.58f else 0.45f
            val strokePx = 0.85.dp.toPx()

            var x = 0f
            while (x <= size.width) {
                drawLine(
                    color = gridColor.copy(alpha = lineAlpha),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = strokePx
                )
                x += spacing
            }

            var y = 0f
            while (y <= size.height) {
                drawLine(
                    color = gridColor.copy(alpha = lineAlpha),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = strokePx
                )
                y += spacing
            }
        }
    }
}

@Composable
fun CyberHudTopBar(
    orbMode: OrbMode,
    alwaysListeningEnabled: Boolean,
    messageCount: Int,
    isFullChatVisible: Boolean,
    onBackToHudClick: () -> Unit,
    onToggleAlwaysListening: () -> Unit,
    onLogClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bondhuColors = LocalBondhuColors.current

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            bondhuColors.hudHeaderGreen.copy(alpha = if (bondhuColors.isDark) 0.88f else 0.88f),
                            bondhuColors.hudHeaderGreen.copy(alpha = if (bondhuColors.isDark) 0.42f else 0.62f),
                            bondhuColors.canvasBackground.copy(alpha = 0.0f)
                        )
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            // Left slot: HUD Back button when in Full Chat, else Live Mic Pill
            if (isFullChatVisible) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .background(bondhuColors.hudPanelBg.copy(alpha = 0.85f))
                        .border(1.dp, bondhuColors.hudCyan.copy(alpha = 0.7f), RoundedCornerShape(50))
                        .clickable(onClick = onBackToHudClick)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("back_to_hud_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.hud_back_to_hud),
                        tint = bondhuColors.hudCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.hud_back_to_hud),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        color = Color.White
                    )
                }
            } else {
                val isMicLive = alwaysListeningEnabled || orbMode == OrbMode.LISTENING
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isMicLive) bondhuColors.hudPanelBg.copy(alpha = 0.9f)
                            else Color.Black.copy(alpha = 0.25f)
                        )
                        .border(
                            width = 1.dp,
                            color = if (isMicLive) bondhuColors.hudCyan else Color.White.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(50)
                        )
                        .clickable(onClick = onToggleAlwaysListening)
                        .padding(horizontal = 9.dp, vertical = 6.dp)
                        .testTag("always_listen_toggle_pill")
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isMicLive) bondhuColors.hudGreen else Color.White.copy(alpha = 0.55f))
                    )
                    Text(
                        text = stringResource(
                            if (alwaysListeningEnabled) R.string.always_listen_badge_on
                            else R.string.always_listen_badge_off
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        softWrap = false,
                        color = Color.White
                    )
                }
            }

            // Center Brand Logo + BONDHU AI
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChangeHistory,
                    contentDescription = null,
                    tint = bondhuColors.hudCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.hud_brand_title),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.1.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = Color.White,
                    modifier = Modifier.testTag("top_bar_title")
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1,
                    color = bondhuColors.hudCyan,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(bondhuColors.hudCyan.copy(alpha = 0.14f))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                        .testTag("top_bar_version")
                )
            }

            // Right LOG pill button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(50))
                    .background(bondhuColors.hudGreen.copy(alpha = 0.28f))
                    .border(1.2.dp, bondhuColors.hudGreen, RoundedCornerShape(50))
                    .clickable(onClick = onLogClick)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
                    .testTag("history_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(bondhuColors.hudGreen)
                )
                Text(
                    text = if (messageCount > 0) {
                        "${stringResource(R.string.hud_log_button)} $messageCount"
                    } else {
                        stringResource(R.string.hud_log_button)
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    maxLines = 1,
                    softWrap = false,
                    color = Color.White
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            bondhuColors.hudCyan.copy(alpha = 0.42f),
                            bondhuColors.hudGreen.copy(alpha = 0.45f),
                            Color.Transparent
                        )
                    )
                )
        )
    }
}

@Composable
fun DualCameraScreenBar(
    isLiveCameraActive: Boolean,
    isScreenShareActive: Boolean,
    onLiveCameraClick: () -> Unit,
    onShareScreenClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bondhuColors = LocalBondhuColors.current
    val chamferShape = rememberHudChamferShape(10.dp)

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HudActionTile(
            label = stringResource(
                if (isLiveCameraActive) R.string.hud_stop_camera else R.string.hud_live_camera
            ),
            icon = Icons.Rounded.PhotoCamera,
            accentColor = if (isLiveCameraActive) bondhuColors.hudGreen else bondhuColors.hudCyan,
            panelColor = bondhuColors.hudPanelBg,
            shape = chamferShape,
            onClick = onLiveCameraClick,
            modifier = Modifier
                .weight(1f)
                .testTag("live_camera_button")
        )
        HudActionTile(
            label = stringResource(
                if (isScreenShareActive) R.string.hud_stop_screen else R.string.hud_share_screen
            ),
            icon = Icons.Rounded.AddToQueue,
            accentColor = if (isScreenShareActive) bondhuColors.hudGreen else bondhuColors.hudCyan,
            panelColor = bondhuColors.hudPanelBg,
            shape = chamferShape,
            onClick = onShareScreenClick,
            modifier = Modifier
                .weight(1f)
                .testTag("share_screen_button")
        )
    }
}

@Composable
private fun HudActionTile(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    panelColor: Color,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.14f),
                        panelColor
                    )
                )
            )
            .border(1.2.dp, accentColor.copy(alpha = 0.72f), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(accentColor.copy(alpha = 0.18f))
                .border(1.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(7.dp))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentColor,
                modifier = Modifier.size(15.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.75.sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun VoiceGenderSwitchBar(
    isMaleVoice: Boolean,
    onToggleMaleVoice: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    cartesiaStatus: CartesiaTtsStatus? = null,
    onVoiceStatusClick: (() -> Unit)? = null
) {
    val bondhuColors = LocalBondhuColors.current
    val chamferShape = rememberHudChamferShape(10.dp)
    val activeAccent = if (isMaleVoice) bondhuColors.hudGreen else bondhuColors.hudCyan

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(chamferShape)
            .background(bondhuColors.hudPanelBg)
            .border(1.dp, activeAccent.copy(alpha = 0.62f), chamferShape)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("voice_gender_bar"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = stringResource(R.string.cd_voice_gender_switch),
                tint = activeAccent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(R.string.voice_switch_label),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp
                ),
                maxLines = 1,
                softWrap = false,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (cartesiaStatus != null) {
                val (badgeText, badgeColor) = when (cartesiaStatus) {
                    is CartesiaTtsStatus.MissingKey ->
                        stringResource(R.string.voice_status_hd_bn) to activeAccent
                    is CartesiaTtsStatus.Error ->
                        stringResource(R.string.voice_status_error) to bondhuColors.hudDangerRed
                    is CartesiaTtsStatus.Ready,
                    is CartesiaTtsStatus.Active,
                    is CartesiaTtsStatus.FreeNeuralActive ->
                        stringResource(R.string.voice_status_hd_bn) to activeAccent
                }
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = badgeColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeColor.copy(alpha = 0.14f))
                        .border(0.8.dp, badgeColor.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .then(
                            if (onVoiceStatusClick != null) {
                                Modifier.clickable(onClick = onVoiceStatusClick)
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("voice_cartesia_status_pill")
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = stringResource(R.string.voice_switch_female),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (!isMaleVoice) FontWeight.ExtraBold else FontWeight.Medium
                ),
                maxLines = 1,
                softWrap = false,
                color = if (!isMaleVoice) bondhuColors.hudCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onToggleMaleVoice(false) }
                    .padding(horizontal = 3.dp, vertical = 4.dp)
            )
            Switch(
                checked = isMaleVoice,
                onCheckedChange = onToggleMaleVoice,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.Black,
                    checkedTrackColor = bondhuColors.hudGreen,
                    uncheckedThumbColor = Color.Black,
                    uncheckedTrackColor = bondhuColors.hudCyan,
                    uncheckedBorderColor = bondhuColors.hudCyan
                ),
                modifier = Modifier.testTag("voice_gender_switch")
            )
            Text(
                text = stringResource(R.string.voice_switch_male),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (isMaleVoice) FontWeight.ExtraBold else FontWeight.Medium
                ),
                maxLines = 1,
                softWrap = false,
                color = if (isMaleVoice) bondhuColors.hudGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onToggleMaleVoice(true) }
                    .padding(horizontal = 3.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun TranscriptHudPanel(
    orbMode: OrbMode,
    assistantTone: AssistantTone,
    assistantText: String,
    userText: String,
    isSpeaking: Boolean = orbMode == OrbMode.SPEAKING,
    isGeneratingImage: Boolean = false,
    latestImagePath: String? = null,
    onTogglePlayMute: (() -> Unit)? = null,
    onSaveImageClick: ((String) -> Unit)? = null,
    onSelectTone: (AssistantTone) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bondhuColors = LocalBondhuColors.current
    val chamferShape = rememberHudChamferShape(12.dp)

    val statusBadge = when (orbMode) {
        OrbMode.LISTENING -> stringResource(R.string.status_listening)
        OrbMode.THINKING -> stringResource(R.string.status_thinking)
        OrbMode.SPEAKING -> stringResource(R.string.status_speaking)
        OrbMode.ERROR -> stringResource(R.string.status_error)
        OrbMode.IDLE -> stringResource(R.string.status_ready)
    }

    val statusColor = when (orbMode) {
        OrbMode.LISTENING -> bondhuColors.hudCyan
        OrbMode.THINKING -> bondhuColors.hudAmber
        OrbMode.SPEAKING -> bondhuColors.hudGreen
        OrbMode.ERROR -> bondhuColors.hudDangerRed
        OrbMode.IDLE -> bondhuColors.hudCyan
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(chamferShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        bondhuColors.hudPanelBg,
                        bondhuColors.hudPanelBg.copy(alpha = 0.96f)
                    )
                )
            )
            .border(1.2.dp, bondhuColors.hudCyan.copy(alpha = 0.72f), chamferShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp)
            .testTag("transcript_hud_panel"),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.hud_transcript_title),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.2.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(statusColor.copy(alpha = 0.14f))
                        .border(1.dp, statusColor.copy(alpha = 0.5f), RoundedCornerShape(50))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Text(
                        text = statusBadge.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            letterSpacing = 0.6.sp
                        ),
                        color = statusColor
                    )
                }
            }

            // Quick Brief vs Friendly response style switcher
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(bondhuColors.canvasBackground.copy(alpha = 0.75f))
                    .border(1.dp, bondhuColors.cardBorder, RoundedCornerShape(50))
                    .padding(2.dp)
            ) {
                listOf(AssistantTone.CONCISE, AssistantTone.FRIENDLY).forEach { tone ->
                    val selected = assistantTone == tone
                    Text(
                        text = tone.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                            fontSize = 10.sp
                        ),
                        color = if (selected) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) bondhuColors.hudCyan else Color.Transparent)
                            .clickable { onSelectTone(tone) }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("hud_tone_${tone.name.lowercase()}")
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.hud_transcript_ai_label),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        ),
                        color = bondhuColors.hudCyan
                    )
                    if (assistantText.isNotBlank() && onTogglePlayMute != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isSpeaking) bondhuColors.hudGreen.copy(alpha = 0.2f)
                                    else bondhuColors.hudCyan.copy(alpha = 0.14f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isSpeaking) bondhuColors.hudGreen else bondhuColors.hudCyan.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(50)
                                )
                                .clickable(role = Role.Button, onClick = onTogglePlayMute)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                .testTag("hud_transcript_play_mute_button")
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Rounded.StopCircle else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(
                                    if (isSpeaking) R.string.cd_stop_speaking else R.string.cd_speak_response
                                ),
                                tint = if (isSpeaking) bondhuColors.hudGreen else bondhuColors.hudCyan,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = stringResource(
                                    if (isSpeaking) R.string.stop_voice_label else R.string.speak_label
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = if (isSpeaking) bondhuColors.hudGreen else bondhuColors.hudCyan
                            )
                        }
                    }
                }
                Text(
                    text = assistantText.ifBlank { stringResource(R.string.hud_transcript_idle_ai) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = stringResource(R.string.hud_transcript_user_label),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    ),
                    color = bondhuColors.hudCyan
                )
                Text(
                    text = userText.ifBlank { stringResource(R.string.hud_transcript_idle_user) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (isGeneratingImage) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(bondhuColors.hudCyan.copy(alpha = 0.12f))
                    .border(1.dp, bondhuColors.hudCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("hud_transcript_image_loading")
            ) {
                CircularProgressIndicator(
                    color = bondhuColors.hudCyan,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.generating_image_status),
                    style = MaterialTheme.typography.labelMedium,
                    color = bondhuColors.hudCyan
                )
            }
        } else if (!latestImagePath.isNullOrBlank()) {
            val previewBitmap by produceState<Bitmap?>(initialValue = null, key1 = latestImagePath) {
                value = withContext(Dispatchers.IO) {
                    val file = File(latestImagePath)
                    if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
                }
            }
            val loaded = previewBitmap
            if (loaded != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(bondhuColors.canvasBackground.copy(alpha = 0.65f))
                        .border(1.dp, bondhuColors.hudCyan.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(6.dp)
                ) {
                    Image(
                        bitmap = loaded.asImageBitmap(),
                        contentDescription = stringResource(R.string.cd_generated_image),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClick)
                            .testTag("hud_transcript_generated_image")
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.cd_generated_image),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.chip_create_image),
                            style = MaterialTheme.typography.labelSmall,
                            color = bondhuColors.hudCyan
                        )
                    }
                    if (onSaveImageClick != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .background(bondhuColors.hudGreen.copy(alpha = 0.16f))
                                .border(1.dp, bondhuColors.hudGreen.copy(alpha = 0.6f), RoundedCornerShape(50))
                                .clickable { onSaveImageClick(latestImagePath) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("hud_save_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = stringResource(R.string.save_image_label),
                                tint = bondhuColors.hudGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.save_image_label),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = bondhuColors.hudGreen
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CircuitHubSection(
    orbMode: OrbMode,
    pulseSpeed: OrbPulseSpeed,
    audioLevel: Float,
    personaMode: AvatarPersonaMode,
    alwaysListeningEnabled: Boolean,
    onSelectPersona: (AvatarPersonaMode) -> Unit,
    onOrbClick: () -> Unit,
    onStopStartAiClick: () -> Unit,
    onQuickLiveClick: () -> Unit,
    onMemoryClick: () -> Unit,
    onChatClick: () -> Unit,
    onSoulClick: () -> Unit,
    onSettingClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bondhuColors = LocalBondhuColors.current
    val cardColors = listOf(
        bondhuColors.hudCyan,
        bondhuColors.hudAmber,
        bondhuColors.hudGreen,
        bondhuColors.hudSilver
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        // PCB / Circuit Traces drawn cleanly behind the module cards & hologram ring
        Canvas(modifier = Modifier.fillMaxSize()) {
            val leftColEnd = size.width * 0.405f
            val rightCenterX = size.width * 0.72f
            val rightCenterY = size.height * 0.49f
            val ringRadius = (size.width * 0.21f).coerceAtMost(size.height * 0.34f)
            val targetX = (rightCenterX - ringRadius).coerceAtLeast(leftColEnd + 16.dp.toPx())

            val startYFractions = listOf(0.13f, 0.375f, 0.62f, 0.865f)
            val endYFractions = listOf(0.32f, 0.44f, 0.56f, 0.68f)
            val elbowOffsets = listOf(0.28f, 0.46f, 0.46f, 0.28f)
            val spanX = (targetX - leftColEnd).coerceAtLeast(12f)

            startYFractions.forEachIndexed { idx, syFrac ->
                val color = cardColors[idx]
                val sy = size.height * syFrac
                val ty = size.height * endYFractions[idx]
                val elbowX = leftColEnd + spanX * elbowOffsets[idx]
                val preTargetX = targetX - 6.dp.toPx()

                val path = Path().apply {
                    moveTo(leftColEnd - 4.dp.toPx(), sy)
                    lineTo(elbowX, sy)
                    lineTo(preTargetX, ty)
                    lineTo(targetX + 4.dp.toPx(), ty)
                }

                // Soft outer trace glow
                drawPath(
                    path = path,
                    color = color.copy(alpha = 0.30f),
                    style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                // Crisp inner circuit wire
                drawPath(
                    path = path,
                    color = color.copy(alpha = 0.94f),
                    style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                // Terminal junction node at hologram ring
                drawCircle(
                    color = color.copy(alpha = 0.35f),
                    radius = 5.dp.toPx(),
                    center = Offset(targetX, ty)
                )
                drawCircle(
                    color = color,
                    radius = 2.8.dp.toPx(),
                    center = Offset(targetX, ty)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Module Stack: MEMORY, CHAT, SOUL, SETTING
            Column(
                modifier = Modifier
                    .weight(0.41f)
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircuitModuleCard(
                    title = stringResource(R.string.hud_module_memory),
                    icon = Icons.Rounded.Psychology,
                    accentColor = bondhuColors.hudCyan,
                    onClick = onMemoryClick,
                    modifier = Modifier.testTag("module_memory")
                )
                CircuitModuleCard(
                    title = stringResource(R.string.hud_module_chat),
                    icon = Icons.Rounded.Forum,
                    accentColor = bondhuColors.hudAmber,
                    onClick = onChatClick,
                    modifier = Modifier.testTag("module_chat")
                )
                CircuitModuleCard(
                    title = stringResource(R.string.hud_module_soul),
                    icon = Icons.Rounded.AutoAwesome,
                    accentColor = bondhuColors.hudGreen,
                    onClick = onSoulClick,
                    modifier = Modifier.testTag("module_soul")
                )
                CircuitModuleCard(
                    title = stringResource(R.string.hud_module_setting),
                    icon = Icons.Rounded.Settings,
                    accentColor = bondhuColors.hudSilver,
                    onClick = onSettingClick,
                    modifier = Modifier.testTag("module_setting")
                )
            }

            Spacer(modifier = Modifier.weight(0.06f))

            // Right Hologram Frame + Orb|Female|Male Selector + STOP/START AI
            Column(
                modifier = Modifier.weight(0.53f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PersonaSelectorRow(
                    selected = personaMode,
                    onSelect = onSelectPersona
                )

                HologramAvatarFrame(
                    orbMode = orbMode,
                    pulseSpeed = pulseSpeed,
                    audioLevel = audioLevel,
                    personaMode = personaMode,
                    onClick = onOrbClick
                )

                val isAiActive = orbMode == OrbMode.LISTENING ||
                    orbMode == OrbMode.SPEAKING ||
                    orbMode == OrbMode.THINKING ||
                    alwaysListeningEnabled

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val pillColor by animateColorAsState(
                        targetValue = if (isAiActive) bondhuColors.hudDangerRed else bondhuColors.hudGreen,
                        label = "stop_start_ai_color"
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .background(pillColor.copy(alpha = 0.90f))
                            .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(50))
                            .clickable(role = Role.Button, onClick = onStopStartAiClick)
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag("stop_start_ai_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                        Text(
                            text = stringResource(
                                if (isAiActive) R.string.hud_stop_ai else R.string.hud_start_ai
                            ),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp
                            ),
                            color = Color.White
                        )
                    }

                    // Quick Always-On Live Mic toggle circle button
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(
                                if (alwaysListeningEnabled) bondhuColors.hudCyan
                                else bondhuColors.hudPanelBg
                            )
                            .border(1.4.dp, bondhuColors.hudCyan, CircleShape)
                            .clickable(role = Role.Button, onClick = onQuickLiveClick)
                            .testTag("hud_quick_live_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Hearing,
                            contentDescription = stringResource(R.string.cd_toggle_always_listen),
                            tint = if (alwaysListeningEnabled) Color.Black else bondhuColors.hudCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CircuitModuleCard(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bondhuColors = LocalBondhuColors.current
    val chamferShape = rememberHudChamferShape(8.dp)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(chamferShape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.24f),
                        bondhuColors.hudPanelBg
                    )
                )
            )
            .border(1.2.dp, accentColor.copy(alpha = 0.85f), chamferShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 8.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(accentColor.copy(alpha = 0.22f))
                .border(1.dp, accentColor.copy(alpha = 0.65f), RoundedCornerShape(7.dp))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accentColor,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.9.sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.dp, accentColor, CircleShape)
        )
    }
}

@Composable
private fun PersonaSelectorRow(
    selected: AvatarPersonaMode,
    onSelect: (AvatarPersonaMode) -> Unit
) {
    val bondhuColors = LocalBondhuColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bondhuColors.hudPanelBg)
            .border(1.dp, bondhuColors.hudCyan.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AvatarPersonaMode.entries.forEach { mode ->
            val isSelected = mode == selected
            val activeFill = when (mode) {
                AvatarPersonaMode.MALE -> bondhuColors.hudGreen
                else -> bondhuColors.hudCyan
            }
            val tabWeight = if (mode == AvatarPersonaMode.FEMALE) 1.25f else 0.9f
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(tabWeight)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (isSelected) activeFill else Color.Transparent)
                    .clickable(role = Role.Tab, onClick = { onSelect(mode) })
                    .padding(horizontal = 3.dp, vertical = 8.dp)
                    .testTag("persona_tab_${mode.name.lowercase()}")
            ) {
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 11.sp,
                        letterSpacing = 0.sp,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium
                    ),
                    color = if (isSelected) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun HologramAvatarFrame(
    orbMode: OrbMode,
    pulseSpeed: OrbPulseSpeed,
    audioLevel: Float,
    personaMode: AvatarPersonaMode,
    onClick: () -> Unit
) {
    val bondhuColors = LocalBondhuColors.current
    val ringColor by animateColorAsState(
        targetValue = when (orbMode) {
            OrbMode.SPEAKING -> bondhuColors.hudGreen
            OrbMode.LISTENING -> bondhuColors.hudCyan
            OrbMode.THINKING -> bondhuColors.hudAmber
            OrbMode.ERROR -> bondhuColors.hudDangerRed
            OrbMode.IDLE -> bondhuColors.hudCyan
        },
        label = "hologram_ring_color"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "hologram_anim")
    val spinDegrees by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (orbMode == OrbMode.THINKING) 2000 else 7500,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "hologram_spin"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = pulseSpeed.durationMs / 2, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hologram_pulse"
    )

    val frameSize = 158.dp
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(frameSize)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("hologram_avatar_button")
    ) {
        if (personaMode == AvatarPersonaMode.ORB) {
            VoiceOrb(
                orbMode = orbMode,
                pulseSpeed = pulseSpeed,
                audioLevel = audioLevel,
                orbSize = frameSize,
                onClick = onClick
            )
        } else {
            val resId = if (personaMode == AvatarPersonaMode.FEMALE) {
                R.drawable.img_avatar_female
            } else {
                R.drawable.img_avatar_male
            }
            val desc = stringResource(R.string.cd_voice_orb)

            // Outer glowing hologram reticle + counter-rotating segmented ticks
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f - 4.dp.toPx()
                val levelBoost = if (orbMode == OrbMode.LISTENING) audioLevel * 0.28f else 0f

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ringColor.copy(alpha = (0.24f * pulse + levelBoost).coerceIn(0.08f, 0.5f)),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius + 4.dp.toPx()
                    ),
                    radius = radius + 4.dp.toPx(),
                    center = center
                )

                drawCircle(
                    color = ringColor.copy(alpha = (0.30f * pulse + levelBoost).coerceIn(0.12f, 0.75f)),
                    radius = radius + 1.5.dp.toPx(),
                    center = center,
                    style = Stroke(width = 5.5.dp.toPx())
                )

                // Counter-rotating dashed reticle ring
                rotate(degrees = -spinDegrees * 0.6f, pivot = center) {
                    val dashArcs = 8
                    for (i in 0 until dashArcs) {
                        drawArc(
                            color = ringColor.copy(alpha = 0.55f),
                            startAngle = i * (360f / dashArcs),
                            sweepAngle = 18f,
                            useCenter = false,
                            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                rotate(degrees = spinDegrees, pivot = center) {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            0.0f to ringColor,
                            0.35f to ringColor.copy(alpha = 0.30f),
                            0.72f to bondhuColors.hudGreen.copy(alpha = 0.88f),
                            1.0f to ringColor,
                            center = center
                        ),
                        radius = radius - 3.dp.toPx(),
                        center = center,
                        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            Image(
                painter = painterResource(id = resId),
                contentDescription = desc,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(frameSize - 18.dp)
                    .clip(CircleShape)
                    .border(1.dp, ringColor.copy(alpha = 0.45f), CircleShape)
                    .background(Color.Black)
            )
        }
    }
}

@Composable
fun BottomHudCardsRow(
    tasks: List<HudTaskItem>,
    onHeadlinesBriefingClick: () -> Unit,
    onQuickActionClick: (QuickActionType) -> Unit,
    onToggleTask: (String) -> Unit,
    onAddTaskClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bondhuColors = LocalBondhuColors.current
    val remainingCount = tasks.count { !it.isDone }
    val progress = if (tasks.isEmpty()) 0f else tasks.count { it.isDone }.toFloat() / tasks.size.toFloat()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // TODAY HEADLINES / Smart Quick Briefings
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(14.dp))
                .background(bondhuColors.hudPanelBg)
                .border(1.dp, bondhuColors.hudCyan.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.hud_today_headlines),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(bondhuColors.hudCyan.copy(alpha = 0.16f))
                        .border(1.dp, bondhuColors.hudCyan.copy(alpha = 0.6f), CircleShape)
                        .clickable(onClick = onHeadlinesBriefingClick)
                        .testTag("headlines_briefing_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.hud_today_headlines),
                        tint = bondhuColors.hudCyan,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            HeadlineItemRow(
                text = stringResource(R.string.chip_fiverr_auto_gig),
                accentColor = bondhuColors.hudGreen,
                onClick = { onQuickActionClick(QuickActionType.FIVERR_AUTO_GIG) }
            )
            HeadlineItemRow(
                text = stringResource(R.string.chip_fiverr_client_reply),
                accentColor = bondhuColors.hudCyan,
                onClick = { onQuickActionClick(QuickActionType.FIVERR_CLIENT_REPLY) }
            )
            HeadlineItemRow(
                text = stringResource(R.string.chip_fiverr_free_app),
                accentColor = bondhuColors.hudCyan,
                onClick = { onQuickActionClick(QuickActionType.FIVERR_FREE_APP_CODE) }
            )
        }

        // TODAY TASKS Checklist Card
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(14.dp))
                .background(bondhuColors.hudPanelBg)
                .border(1.dp, bondhuColors.hudCyan.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "${stringResource(R.string.hud_today_tasks)}, $remainingCount left",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.4.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = bondhuColors.hudAmber,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(bondhuColors.hudCyan.copy(alpha = 0.16f))
                        .border(1.dp, bondhuColors.hudCyan.copy(alpha = 0.6f), CircleShape)
                        .clickable(onClick = onAddTaskClick)
                        .testTag("add_task_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.hud_add_task_title),
                        tint = bondhuColors.hudCyan,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Progress bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(bondhuColors.hudGridLine)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0.08f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (progress >= 1f) bondhuColors.hudGreen else bondhuColors.hudCyan
                        )
                )
            }

            tasks.take(3).forEach { task ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onToggleTask(task.id) }
                        .padding(vertical = 3.dp)
                        .testTag("hud_task_${task.id}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(15.dp)
                            .clip(CircleShape)
                            .background(if (task.isDone) bondhuColors.hudGreen else Color.Transparent)
                            .border(
                                width = 1.4.dp,
                                color = if (task.isDone) bondhuColors.hudGreen else bondhuColors.hudCyan,
                                shape = CircleShape
                            )
                    ) {
                        if (task.isDone) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.labelSmall.copy(
                            textDecoration = if (task.isDone) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (task.isDone) bondhuColors.textMuted else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeadlineItemRow(
    text: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .width(2.5.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(50))
                .background(accentColor)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
