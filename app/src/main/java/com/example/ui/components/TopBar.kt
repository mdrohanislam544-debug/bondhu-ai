package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.OrbMode
import com.example.ui.theme.KoreanCobalt
import com.example.ui.theme.LocalBondhuColors
import com.example.ui.theme.MintTeal

@Composable
fun BondhuTopBar(
    orbMode: OrbMode,
    audioLevel: Float,
    messageCount: Int,
    alwaysListeningEnabled: Boolean,
    onToggleAlwaysListening: () -> Unit,
    onStopVoiceClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onClearChatClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bondhuColors = LocalBondhuColors.current
    val errorColor = MaterialTheme.colorScheme.error

    val statusColor by animateColorAsState(
        targetValue = when (orbMode) {
            OrbMode.IDLE -> MintTeal
            OrbMode.LISTENING -> KoreanCobalt
            OrbMode.THINKING -> KoreanCobalt
            OrbMode.SPEAKING -> MintTeal
            OrbMode.ERROR -> errorColor
        },
        label = "status_dot_color"
    )

    val statusText = when (orbMode) {
        OrbMode.IDLE -> stringResource(R.string.status_ready)
        OrbMode.LISTENING -> stringResource(R.string.status_listening)
        OrbMode.THINKING -> stringResource(R.string.status_thinking)
        OrbMode.SPEAKING -> stringResource(R.string.status_speaking)
        OrbMode.ERROR -> stringResource(R.string.status_error)
    }

    val isVoiceActive = orbMode == OrbMode.LISTENING ||
        orbMode == OrbMode.SPEAKING ||
        orbMode == OrbMode.THINKING

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(bondhuColors.cardSurface)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(KoreanCobalt, MintTeal)
                            )
                        )
                ) {
                    Text(
                        text = "B",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = stringResource(R.string.top_bar_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("top_bar_title")
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (alwaysListeningEnabled) bondhuColors.mintContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .border(
                            width = 1.dp,
                            color = if (alwaysListeningEnabled) MintTeal.copy(alpha = 0.55f) else bondhuColors.cardBorder,
                            shape = RoundedCornerShape(50)
                        )
                        .clickable(onClick = onToggleAlwaysListening)
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                        .testTag("always_listen_toggle_pill")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Hearing,
                        contentDescription = stringResource(R.string.cd_toggle_always_listen),
                        tint = if (alwaysListeningEnabled) MintTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = stringResource(
                            if (alwaysListeningEnabled) R.string.always_listen_badge_on
                            else R.string.always_listen_badge_off
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (alwaysListeningEnabled) MintTeal else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AnimatedVisibility(
                    visible = isVoiceActive,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    VoiceWaveBadge(
                        orbMode = orbMode,
                        audioLevel = audioLevel,
                        onStopClick = onStopVoiceClick
                    )
                }

                AnimatedVisibility(
                    visible = !isVoiceActive && messageCount > 0,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, bondhuColors.cardBorder, RoundedCornerShape(50))
                            .clickable(onClick = onHistoryClick)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .testTag("history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Forum,
                            contentDescription = stringResource(R.string.cd_expand_history),
                            tint = KoreanCobalt,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = messageCount.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                IconButton(
                    onClick = onClearChatClick,
                    enabled = messageCount > 0,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("top_bar_clear_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteSweep,
                        contentDescription = stringResource(R.string.cd_clear_chat),
                        tint = if (messageCount > 0) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            bondhuColors.textMuted.copy(alpha = 0.45f)
                        }
                    )
                }

                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.cd_settings_button),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = bondhuColors.cardBorder
        )
    }
}
