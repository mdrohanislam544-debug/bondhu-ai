package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.control.AutoReplyStatus
import com.example.control.AutoReplySummary
import com.example.control.isWithinQuietHours
import com.example.data.AutoReplyMode
import com.example.data.BondhuSettings
import com.example.ui.theme.LocalBondhuColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class LogFilter(val label: String) {
    ALL("All"),
    SENT("Sent"),
    PRIORITY("Priority ★"),
    SKIPPED("Skipped")
}

private fun formatMinutesOfDay(totalMinutes: Int): String {
    val clean = ((totalMinutes % 1440) + 1440) % 1440
    val hour24 = clean / 60
    val minute = clean % 60
    val amPm = if (hour24 < 12) "AM" else "PM"
    val hour12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    return String.format(Locale.US, "%d:%02d %s", hour12, minute, amPm)
}

@Composable
fun AutoReplyHudCard(
    settings: BondhuSettings,
    isNotificationAccessEnabled: Boolean,
    logs: List<AutoReplySummary>,
    onToggleAutoReply: (Boolean) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenRulesAndLogsSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bondhuColors = LocalBondhuColors.current
    val isActiveReady = settings.autoReplyMessagesEnabled && isNotificationAccessEnabled
    val borderColor = when {
        !isNotificationAccessEnabled -> bondhuColors.hudAmber
        isActiveReady -> bondhuColors.hudGreen
        else -> bondhuColors.hudCyan
    }
    val latestLog = logs.firstOrNull()
    val sentCount = remember(logs) { logs.count { it.status == AutoReplyStatus.SENT } }
    val priorityCount = remember(settings.autoReplyCustomRules) {
        settings.autoReplyCustomRules.count { it.isPriority }
    }
    val quietNow = remember(settings.quietHoursEnabled, settings.quietStartMinutes, settings.quietEndMinutes) {
        if (!settings.quietHoursEnabled) {
            false
        } else {
            val cal = Calendar.getInstance()
            val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            isWithinQuietHours(settings.quietStartMinutes, settings.quietEndMinutes, nowMin)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        borderColor.copy(alpha = 0.11f),
                        bondhuColors.hudPanelBg
                    )
                )
            )
            .border(1.2.dp, borderColor.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
            .padding(horizontal = 13.dp, vertical = 11.dp)
            .testTag("auto_reply_hud_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(borderColor.copy(alpha = 0.18f))
                        .border(1.dp, borderColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = borderColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.hud_auto_reply_title),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.hud_auto_reply_anti_loop),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp
                            ),
                            color = bondhuColors.hudCyan,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(bondhuColors.hudCyan.copy(alpha = 0.14f))
                                .border(1.dp, bondhuColors.hudCyan.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.hud_auto_reply_apps),
                        style = MaterialTheme.typography.labelSmall,
                        color = bondhuColors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Switch(
                checked = settings.autoReplyMessagesEnabled,
                onCheckedChange = onToggleAutoReply,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.Black,
                    checkedTrackColor = bondhuColors.hudGreen,
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    uncheckedTrackColor = bondhuColors.canvasBackground,
                    uncheckedBorderColor = bondhuColors.cardBorder
                ),
                modifier = Modifier.testTag("auto_reply_hud_switch")
            )
        }

        // Compact Pro Telemetry Pills Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val modeLabel = if (settings.autoReplyMode == AutoReplyMode.ALL_MESSAGES) {
                "Mode: All"
            } else {
                "Mode: Specific (${settings.autoReplyCustomRules.size})"
            }
            HudTelemetryPill(
                text = modeLabel,
                color = bondhuColors.hudCyan
            )
            HudTelemetryPill(
                text = "Sent: $sentCount",
                color = if (sentCount > 0) bondhuColors.hudGreen else bondhuColors.hudSilver
            )
            if (priorityCount > 0) {
                HudTelemetryPill(
                    text = "★ VIP: $priorityCount",
                    color = bondhuColors.hudAmber
                )
            }
            if (settings.quietHoursEnabled) {
                HudTelemetryPill(
                    text = if (quietNow) {
                        "Sleep ON (${formatMinutesOfDay(settings.quietEndMinutes)} পর্যন্ত)"
                    } else {
                        "Sleep: ${formatMinutesOfDay(settings.quietStartMinutes)}"
                    },
                    color = if (quietNow) bondhuColors.hudAmber else bondhuColors.hudCyan
                )
            }
        }

        if (!isNotificationAccessEnabled) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(bondhuColors.hudAmber.copy(alpha = 0.14f))
                    .border(1.dp, bondhuColors.hudAmber.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = bondhuColors.hudAmber,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.hud_auto_reply_permission_needed),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }

            Button(
                onClick = onOpenNotificationSettings,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = bondhuColors.hudAmber,
                    contentColor = Color.Black
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("hud_notification_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.hud_auto_reply_open_settings),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }

        // Latest live status snippet
        val statusLine = when {
            latestLog == null && isActiveReady && quietNow ->
                "Sleep Hours চলছে — শুধু ★ Priority বন্ধুদের মেসেজে রিপ্লাই যাবে।"
            latestLog == null && isActiveReady ->
                "সচল • ইনকামিং মেসেজের জন্য Direct Reply প্রস্তুত।"
            latestLog == null ->
                "অন করলে সব বা নির্দিষ্ট বন্ধুর মেসেজে নিজেই রিপ্লাই যাবে।"
            latestLog.status == AutoReplyStatus.SENT ->
                "${if (latestLog.isPriority) "★ " else ""}[${latestLog.appLabel}] ${latestLog.senderName} → \"${latestLog.replyText}\""
            latestLog.status == AutoReplyStatus.FAILED ->
                "ব্যর্থ: [${latestLog.appLabel}] ${latestLog.senderName} (${latestLog.note})"
            else ->
                "বিরতি: [${latestLog.appLabel}] ${latestLog.senderName} (${latestLog.note})"
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(bondhuColors.canvasBackground.copy(alpha = 0.70f))
                .border(1.dp, bondhuColors.cardBorder.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                .padding(horizontal = 9.dp, vertical = 7.dp)
                .testTag("auto_reply_latest_status")
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            latestLog?.status == AutoReplyStatus.SENT -> bondhuColors.hudGreen
                            latestLog?.status == AutoReplyStatus.FAILED -> bondhuColors.hudDangerRed
                            isActiveReady -> bondhuColors.hudGreen
                            else -> bondhuColors.textMuted
                        }
                    )
            )
            Text(
                text = statusLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedButton(
            onClick = onOpenRulesAndLogsSheet,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, bondhuColors.hudCyan.copy(alpha = 0.55f)),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = bondhuColors.hudCyan.copy(alpha = 0.10f),
                contentColor = bondhuColors.hudCyan
            ),
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("open_auto_reply_sheet_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "${stringResource(R.string.hud_auto_reply_manage_pro)} (${settings.autoReplyCustomRules.size} নিয়ম • ${logs.size} লগ)",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HudTelemetryPill(
    text: String,
    color: Color
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp
        ),
        color = color,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.42f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoReplyConfigSheet(
    settings: BondhuSettings,
    isNotificationAccessEnabled: Boolean,
    logs: List<AutoReplySummary>,
    onToggleAutoReply: (Boolean) -> Unit,
    onModeChange: (AutoReplyMode) -> Unit,
    onSaveDefaultText: (String) -> Unit,
    onAddRule: (String, String, Boolean) -> Unit,
    onToggleRulePriority: (String) -> Unit,
    onRemoveRule: (String) -> Unit,
    onToggleQuietHours: (Boolean) -> Unit,
    onQuietWindowChange: (Int, Int) -> Unit,
    onClearLogs: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val bondhuColors = LocalBondhuColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draftFriendName by remember { mutableStateOf("") }
    var draftCustomReply by remember { mutableStateOf("") }
    var draftIsPriority by remember { mutableStateOf(false) }
    var draftDefaultReply by remember(settings.autoReplyDefaultText) {
        mutableStateOf(settings.autoReplyDefaultText)
    }
    var selectedLogFilter by remember { mutableStateOf(LogFilter.ALL) }

    val quietActiveNow = remember(settings.quietHoursEnabled, settings.quietStartMinutes, settings.quietEndMinutes) {
        if (!settings.quietHoursEnabled) {
            false
        } else {
            val cal = Calendar.getInstance()
            val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            isWithinQuietHours(settings.quietStartMinutes, settings.quietEndMinutes, nowMin)
        }
    }

    val filteredLogs = remember(logs, selectedLogFilter) {
        when (selectedLogFilter) {
            LogFilter.ALL -> logs
            LogFilter.SENT -> logs.filter { it.status == AutoReplyStatus.SENT }
            LogFilter.PRIORITY -> logs.filter { it.isPriority }
            LogFilter.SKIPPED -> logs.filter { it.status != AutoReplyStatus.SENT }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = bondhuColors.canvasBackground,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header + ON/OFF Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = bondhuColors.hudCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = stringResource(R.string.settings_auto_reply_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "${stringResource(R.string.hud_auto_reply_apps)} • ${stringResource(R.string.hud_auto_reply_anti_loop)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = bondhuColors.textMuted
                    )
                }

                Switch(
                    checked = settings.autoReplyMessagesEnabled,
                    onCheckedChange = onToggleAutoReply,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = bondhuColors.hudGreen
                    ),
                    modifier = Modifier.testTag("auto_reply_sheet_switch")
                )
            }

            // Notification Access Status & Direct Settings Button
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(bondhuColors.hudPanelBg)
                    .border(
                        width = 1.dp,
                        color = if (isNotificationAccessEnabled) bondhuColors.hudGreen.copy(alpha = 0.55f)
                        else bondhuColors.hudAmber.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isNotificationAccessEnabled) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = if (isNotificationAccessEnabled) bondhuColors.hudGreen else bondhuColors.hudAmber,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = stringResource(
                            if (isNotificationAccessEnabled) R.string.settings_notification_access_enabled
                            else R.string.hud_auto_reply_permission_needed
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Button(
                    onClick = onOpenNotificationSettings,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isNotificationAccessEnabled) bondhuColors.hudCyan.copy(alpha = 0.16f)
                        else bondhuColors.hudAmber,
                        contentColor = if (isNotificationAccessEnabled) bondhuColors.hudCyan else Color.Black
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("notification_settings_button_sheet")
                ) {
                    Text(
                        text = stringResource(
                            if (isNotificationAccessEnabled) R.string.settings_notification_access_manage
                            else R.string.hud_auto_reply_open_settings
                        ),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            // Reply Mode (All Messages vs Specific Contacts) + Default Offline Reply
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(bondhuColors.hudPanelBg)
                    .border(1.dp, bondhuColors.cardBorder, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = bondhuColors.hudCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "রিপ্লাই মোড",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ModeSelectChip(
                        label = stringResource(R.string.hud_auto_reply_mode_all),
                        selected = settings.autoReplyMode == AutoReplyMode.ALL_MESSAGES,
                        onClick = { onModeChange(AutoReplyMode.ALL_MESSAGES) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_all_messages_chip")
                    )
                    ModeSelectChip(
                        label = stringResource(R.string.hud_auto_reply_mode_specific),
                        selected = settings.autoReplyMode == AutoReplyMode.SPECIFIC_CONTACTS,
                        onClick = { onModeChange(AutoReplyMode.SPECIFIC_CONTACTS) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_specific_contacts_chip")
                    )
                }

                if (settings.autoReplyMode == AutoReplyMode.ALL_MESSAGES) {
                    Text(
                        text = stringResource(R.string.hud_auto_reply_default_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = draftDefaultReply,
                            onValueChange = { draftDefaultReply = it },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.hud_auto_reply_default_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = bondhuColors.textMuted
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = bondhuColors.hudCyan,
                                unfocusedBorderColor = bondhuColors.cardBorder,
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("auto_reply_default_input")
                        )
                        Button(
                            onClick = { onSaveDefaultText(draftDefaultReply) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = bondhuColors.hudCyan,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("save_default_reply_button")
                        ) {
                            Text(
                                text = stringResource(R.string.hud_auto_reply_save_default),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }

            // Quiet / Sleep Hours Pro Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(bondhuColors.hudPanelBg)
                    .border(
                        width = 1.dp,
                        color = if (settings.quietHoursEnabled) bondhuColors.hudAmber.copy(alpha = 0.55f)
                        else bondhuColors.cardBorder,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = null,
                            tint = if (settings.quietHoursEnabled) bondhuColors.hudAmber else bondhuColors.hudCyan,
                            modifier = Modifier.size(19.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.hud_quiet_hours_title),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.hud_quiet_hours_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = bondhuColors.textMuted
                            )
                        }
                    }

                    Switch(
                        checked = settings.quietHoursEnabled,
                        onCheckedChange = onToggleQuietHours,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = bondhuColors.hudAmber
                        ),
                        modifier = Modifier.testTag("quiet_hours_switch")
                    )
                }

                if (settings.quietHoursEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuietTimeStepperCard(
                            label = "শুরু (Sleep Start)",
                            timeFormatted = formatMinutesOfDay(settings.quietStartMinutes),
                            onMinus30 = {
                                val next = ((settings.quietStartMinutes - 30) + 1440) % 1440
                                onQuietWindowChange(next, settings.quietEndMinutes)
                            },
                            onPlus30 = {
                                val next = (settings.quietStartMinutes + 30) % 1440
                                onQuietWindowChange(next, settings.quietEndMinutes)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        QuietTimeStepperCard(
                            label = "শেষ (Wake Up)",
                            timeFormatted = formatMinutesOfDay(settings.quietEndMinutes),
                            onMinus30 = {
                                val next = ((settings.quietEndMinutes - 30) + 1440) % 1440
                                onQuietWindowChange(settings.quietStartMinutes, next)
                            },
                            onPlus30 = {
                                val next = (settings.quietEndMinutes + 30) % 1440
                                onQuietWindowChange(settings.quietStartMinutes, next)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Quick Sleep Presets
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            Triple("11PM–7AM", 23 * 60, 7 * 60),
                            Triple("12AM–8AM", 0, 8 * 60),
                            Triple("10PM–6AM", 22 * 60, 6 * 60)
                        ).forEach { (label, sMin, eMin) ->
                            val isPresetSelected = settings.quietStartMinutes == sMin && settings.quietEndMinutes == eMin
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isPresetSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isPresetSelected) Color.Black else bondhuColors.hudAmber,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isPresetSelected) bondhuColors.hudAmber
                                        else bondhuColors.hudAmber.copy(alpha = 0.12f)
                                    )
                                    .clickable { onQuietWindowChange(sMin, eMin) }
                                    .padding(vertical = 6.dp)
                            )
                        }
                    }

                    Text(
                        text = if (quietActiveNow) {
                            "স্ট্যাটাস: এখন Sleep Hours সচল (শুধু ★ Priority কনট্যাক্ট রিপ্লাই পাবে)"
                        } else {
                            "স্ট্যাটাস: স্ট্যান্ডবাই — ${formatMinutesOfDay(settings.quietStartMinutes)} থেকে সচল হবে"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (quietActiveNow) bondhuColors.hudAmber else bondhuColors.hudCyan
                    )
                }
            }

            // Specific Contact + Smart Priority + Custom Reply Rules
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(bondhuColors.hudPanelBg)
                    .border(1.dp, bondhuColors.hudCyan.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.hud_auto_reply_rules_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                OutlinedTextField(
                    value = draftFriendName,
                    onValueChange = { draftFriendName = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.hud_auto_reply_friend_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = bondhuColors.textMuted
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = bondhuColors.hudCyan,
                        unfocusedBorderColor = bondhuColors.cardBorder,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auto_reply_friend_input")
                )

                OutlinedTextField(
                    value = draftCustomReply,
                    onValueChange = { draftCustomReply = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.hud_auto_reply_reply_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = bondhuColors.textMuted
                        )
                    },
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = bondhuColors.hudCyan,
                        unfocusedBorderColor = bondhuColors.cardBorder,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auto_reply_text_input")
                )

                // Smart Priority Contact toggle chip
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (draftIsPriority) bondhuColors.hudAmber.copy(alpha = 0.16f)
                            else bondhuColors.canvasBackground
                        )
                        .border(
                            1.dp,
                            if (draftIsPriority) bondhuColors.hudAmber else bondhuColors.cardBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { draftIsPriority = !draftIsPriority }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("priority_rule_toggle")
                ) {
                    Icon(
                        imageVector = if (draftIsPriority) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                        contentDescription = null,
                        tint = if (draftIsPriority) bondhuColors.hudAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.hud_priority_contact_label),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (draftIsPriority) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (draftIsPriority) bondhuColors.hudAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }

                Button(
                    onClick = {
                        val name = draftFriendName.trim()
                        val reply = draftCustomReply.trim()
                        if (name.isNotEmpty()) {
                            onAddRule(name, reply, draftIsPriority)
                            draftFriendName = ""
                            draftCustomReply = ""
                            draftIsPriority = false
                        }
                    },
                    enabled = draftFriendName.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = bondhuColors.hudGreen,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("add_auto_reply_rule_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.hud_auto_reply_add_rule),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }

                if (settings.autoReplyCustomRules.isEmpty()) {
                    Text(
                        text = stringResource(R.string.hud_auto_reply_rules_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = bondhuColors.textMuted
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        settings.autoReplyCustomRules.forEach { rule ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bondhuColors.canvasBackground)
                                    .border(
                                        1.dp,
                                        if (rule.isPriority) bondhuColors.hudAmber.copy(alpha = 0.65f)
                                        else bondhuColors.cardBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp)
                            ) {
                                IconButton(
                                    onClick = { onToggleRulePriority(rule.id) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("toggle_priority_${rule.id}")
                                ) {
                                    Icon(
                                        imageVector = if (rule.isPriority) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                                        contentDescription = stringResource(R.string.cd_toggle_priority_rule),
                                        tint = if (rule.isPriority) bondhuColors.hudAmber else bondhuColors.textMuted
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = rule.contactName,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = if (rule.isPriority) bondhuColors.hudAmber else bondhuColors.hudCyan
                                        )
                                        if (rule.isPriority) {
                                            Text(
                                                text = "PRIORITY",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 9.sp
                                                ),
                                                color = Color.Black,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(bondhuColors.hudAmber)
                                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (rule.customReply.isNotBlank()) {
                                            "↳ ${rule.customReply}"
                                        } else {
                                            "↳ AI স্মার্ট কথা (নিজে থেকে জবাব দেবে)"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (rule.customReply.isNotBlank()) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            bondhuColors.hudCyan
                                        }
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveRule(rule.id) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("remove_rule_${rule.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_remove_auto_reply_rule),
                                        tint = bondhuColors.hudDangerRed
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live Auto-Reply History & Filterable Logs
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(bondhuColors.hudPanelBg)
                    .border(1.dp, bondhuColors.cardBorder, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${stringResource(R.string.hud_auto_reply_logs_title)} (${filteredLogs.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (logs.isNotEmpty()) {
                        TextButton(
                            onClick = onClearLogs,
                            modifier = Modifier.testTag("clear_auto_reply_logs_button")
                        ) {
                            Text(
                                text = stringResource(R.string.hud_auto_reply_clear_logs),
                                style = MaterialTheme.typography.labelMedium,
                                color = bondhuColors.hudDangerRed
                            )
                        }
                    }
                }

                // Filter Chips
                if (logs.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LogFilter.entries.forEach { filter ->
                            val selected = selectedLogFilter == filter
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) bondhuColors.hudCyan else bondhuColors.canvasBackground)
                                    .border(
                                        1.dp,
                                        if (selected) bondhuColors.hudCyan else bondhuColors.cardBorder,
                                        RoundedCornerShape(50)
                                    )
                                    .clickable { selectedLogFilter = filter }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                    .testTag("log_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                if (filteredLogs.isEmpty()) {
                    Text(
                        text = stringResource(R.string.hud_auto_reply_logs_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = bondhuColors.textMuted
                    )
                } else {
                    val timeFmt = remember { SimpleDateFormat("hh:mm a", Locale.US) }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filteredLogs.take(20).forEach { entry ->
                            val badgeColor = when (entry.status) {
                                AutoReplyStatus.SENT -> bondhuColors.hudGreen
                                AutoReplyStatus.FAILED -> bondhuColors.hudDangerRed
                                AutoReplyStatus.SKIPPED_NO_RULE,
                                AutoReplyStatus.SKIPPED_COOLDOWN,
                                AutoReplyStatus.SKIPPED_QUIET_HOURS -> bondhuColors.hudAmber
                            }
                            val statusLabel = when (entry.status) {
                                AutoReplyStatus.SENT -> "SENT"
                                AutoReplyStatus.FAILED -> "FAILED"
                                AutoReplyStatus.SKIPPED_NO_RULE -> "NO RULE"
                                AutoReplyStatus.SKIPPED_COOLDOWN -> "10s COOLDOWN"
                                AutoReplyStatus.SKIPPED_QUIET_HOURS -> "QUIET PAUSE"
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bondhuColors.canvasBackground)
                                    .border(1.dp, badgeColor.copy(alpha = 0.42f), RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = entry.appLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp
                                            ),
                                            color = bondhuColors.hudCyan,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(bondhuColors.hudCyan.copy(alpha = 0.14f))
                                                .padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                        if (entry.isPriority) {
                                            Text(
                                                text = "★ VIP",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 10.sp
                                                ),
                                                color = bondhuColors.hudAmber
                                            )
                                        }
                                        Text(
                                            text = entry.senderName,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "$statusLabel • ${timeFmt.format(Date(entry.timestampMs))}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        ),
                                        color = badgeColor
                                    )
                                }
                                Text(
                                    text = "“${entry.incomingText}”",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (entry.replyText.isNotBlank()) {
                                    Text(
                                        text = "↳ ${entry.replyText}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = bondhuColors.hudGreen,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(bondhuColors.hudGreen.copy(alpha = 0.08f))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                } else if (entry.note.isNotBlank()) {
                                    Text(
                                        text = entry.note,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuietTimeStepperCard(
    label: String,
    timeFormatted: String,
    onMinus30: () -> Unit,
    onPlus30: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bondhuColors = LocalBondhuColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bondhuColors.canvasBackground)
            .border(1.dp, bondhuColors.cardBorder, RoundedCornerShape(12.dp))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = bondhuColors.textMuted
        )
        Text(
            text = timeFormatted,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = bondhuColors.hudAmber
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "-30m",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = bondhuColors.hudCyan,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(bondhuColors.hudCyan.copy(alpha = 0.14f))
                    .clickable(onClick = onMinus30)
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            )
            Text(
                text = "+30m",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = bondhuColors.hudCyan,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(bondhuColors.hudCyan.copy(alpha = 0.14f))
                    .clickable(onClick = onPlus30)
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun ModeSelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bondhuColors = LocalBondhuColors.current

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) bondhuColors.hudCyan.copy(alpha = 0.22f)
                else bondhuColors.canvasBackground
            )
            .border(
                width = 1.dp,
                color = if (selected) bondhuColors.hudCyan else bondhuColors.cardBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) bondhuColors.hudCyan else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
