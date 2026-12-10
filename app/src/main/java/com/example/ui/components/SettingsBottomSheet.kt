package com.example.ui.components

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Waves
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppThemeMode
import com.example.data.AssistantTone
import com.example.data.BondhuSettings
import com.example.data.OrbPulseSpeed
import com.example.data.VoiceInputLanguage
import com.example.ui.theme.KoreanCobalt
import com.example.ui.theme.LocalBondhuColors
import com.example.ui.theme.MintTeal
import com.example.voice.CartesiaTtsStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    settings: BondhuSettings,
    cartesiaStatus: CartesiaTtsStatus,
    apiKeyPromptMessage: String?,
    hasConversation: Boolean,
    isAccessibilityEnabled: Boolean,
    isNotificationAccessEnabled: Boolean,
    onSaveApiKey: (String) -> Unit,
    onSaveCartesiaApiKey: (String) -> Unit,
    onTestCartesiaVoice: (Boolean) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onVoiceRepliesToggle: (Boolean) -> Unit,
    onAlwaysListeningToggle: (Boolean) -> Unit,
    onAutoReplyToggle: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onManageAutoReplyRules: () -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onVoiceInputLanguageChange: (VoiceInputLanguage) -> Unit,
    onOrbPulseSpeedChange: (OrbPulseSpeed) -> Unit,
    onAssistantToneChange: (AssistantTone) -> Unit,
    onClearConversation: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val bondhuColors = LocalBondhuColors.current
    val clipboardManager = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    @Suppress("DEPRECATION")
    val composeClipboardManager = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draftApiKey by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var showApiKey by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey.isBlank()) }
    var draftCartesiaKey by remember(settings.cartesiaManualApiKey) { mutableStateOf(settings.cartesiaManualApiKey) }
    var showCartesiaKey by remember { mutableStateOf(false) }
    var clipboardEmptyNotice by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .testTag("settings_sheet_title")
            )

            val needsCartesiaAttention = !settings.cartesiaApiKeyConfigured ||
                cartesiaStatus is CartesiaTtsStatus.MissingKey ||
                cartesiaStatus is CartesiaTtsStatus.Error

            val renderCartesiaCard: @Composable () -> Unit = {
                CartesiaVoiceSettingsCard(
                    settings = settings,
                    cartesiaStatus = cartesiaStatus,
                    draftCartesiaKey = draftCartesiaKey,
                    showCartesiaKey = showCartesiaKey,
                    onDraftChange = {
                        draftCartesiaKey = it
                        clipboardEmptyNotice = false
                    },
                    onToggleVisibility = { showCartesiaKey = !showCartesiaKey },
                    onPasteClick = {
                        val clipData = clipboardManager?.primaryClip
                        val androidClipText = if (clipData != null && clipData.itemCount > 0) {
                            clipData.getItemAt(0).coerceToText(context)?.toString()?.trim().orEmpty()
                        } else {
                            ""
                        }
                        @Suppress("DEPRECATION")
                        val composeClipText = composeClipboardManager.getText()?.text?.trim().orEmpty()
                        val pastedText = androidClipText.ifEmpty { composeClipText }
                        if (pastedText.isNotEmpty()) {
                            draftCartesiaKey = pastedText
                            clipboardEmptyNotice = false
                        } else {
                            clipboardEmptyNotice = true
                        }
                    },
                    onSaveCartesiaApiKey = onSaveCartesiaApiKey,
                    onTestCartesiaVoice = onTestCartesiaVoice
                )
            }

            if (needsCartesiaAttention) {
                renderCartesiaCard()
            }

            // Gemini API Key Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(bondhuColors.cardSurface)
                    .border(
                        width = 1.dp,
                        color = if (settings.geminiApiKey.isBlank()) {
                            KoreanCobalt.copy(alpha = 0.55f)
                        } else {
                            bondhuColors.cardBorder
                        },
                        shape = RoundedCornerShape(22.dp)
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Key,
                            contentDescription = null,
                            tint = KoreanCobalt,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.settings_api_key_label),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (settings.geminiApiKey.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MintTeal,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.settings_api_key_saved),
                                style = MaterialTheme.typography.labelSmall,
                                color = MintTeal
                            )
                        }
                    }
                }

                if (!apiKeyPromptMessage.isNullOrBlank()) {
                    Text(
                        text = apiKeyPromptMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = KoreanCobalt,
                        modifier = Modifier.testTag("missing_api_key_banner")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draftApiKey,
                        onValueChange = {
                            draftApiKey = it
                            clipboardEmptyNotice = false
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (draftApiKey.isNotBlank()) {
                                    onSaveApiKey(draftApiKey)
                                }
                            }
                        ),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.settings_api_key_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = bondhuColors.textMuted
                            )
                        },
                        visualTransformation = if (showApiKey) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { showApiKey = !showApiKey },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (showApiKey) {
                                        Icons.Outlined.VisibilityOff
                                    } else {
                                        Icons.Outlined.Visibility
                                    },
                                    contentDescription = stringResource(R.string.cd_toggle_api_key_visibility),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = KoreanCobalt,
                            unfocusedBorderColor = bondhuColors.cardBorder,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            cursorColor = KoreanCobalt,
                            focusedContainerColor = bondhuColors.canvasBackground,
                            unfocusedContainerColor = bondhuColors.canvasBackground
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("api_key_input")
                    )

                    val pasteCd = stringResource(R.string.cd_paste_api_key)
                    OutlinedButton(
                        onClick = {
                            val clipData = clipboardManager?.primaryClip
                            val androidClipText = if (clipData != null && clipData.itemCount > 0) {
                                clipData.getItemAt(0).coerceToText(context)?.toString()?.trim().orEmpty()
                            } else {
                                ""
                            }
                            @Suppress("DEPRECATION")
                            val composeClipText = composeClipboardManager.getText()?.text?.trim().orEmpty()
                            val pastedText = androidClipText.ifEmpty { composeClipText }
                            if (pastedText.isNotEmpty()) {
                                draftApiKey = pastedText
                                clipboardEmptyNotice = false
                            } else {
                                clipboardEmptyNotice = true
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, KoreanCobalt.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = bondhuColors.cobaltContainer,
                            contentColor = KoreanCobalt
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .semantics { contentDescription = pasteCd }
                            .testTag("paste_api_key_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentPaste,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = stringResource(R.string.settings_api_key_paste),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                if (clipboardEmptyNotice) {
                    Text(
                        text = stringResource(R.string.settings_api_key_clipboard_empty),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("clipboard_empty_notice")
                    )
                }

                Button(
                    onClick = { onSaveApiKey(draftApiKey) },
                    enabled = draftApiKey.isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KoreanCobalt,
                        contentColor = Color.White,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = bondhuColors.textMuted
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("save_api_key_button")
                ) {
                    Text(
                        text = stringResource(R.string.settings_api_key_save),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                if (settings.geminiApiKey.isBlank()) {
                    Text(
                        text = stringResource(R.string.settings_api_key_preview_tip),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Appearance (Light / Dark / System) Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(bondhuColors.cardSurface)
                    .border(1.dp, bondhuColors.cardBorder, RoundedCornerShape(22.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = null,
                        tint = KoreanCobalt,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.settings_theme_label),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AppThemeMode.entries.forEach { mode ->
                        OptionChip(
                            label = mode.label,
                            selected = mode == settings.themeMode,
                            onClick = { onThemeModeChange(mode) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Voice Replies & Speed Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(bondhuColors.cardSurface)
                    .border(1.dp, bondhuColors.cardBorder, RoundedCornerShape(22.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RecordVoiceOver,
                            contentDescription = null,
                            tint = MintTeal,
                            modifier = Modifier.size(21.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.settings_voice_replies),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_voice_replies_desc),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = settings.voiceRepliesEnabled,
                        onCheckedChange = onVoiceRepliesToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = MintTeal,
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                            uncheckedBorderColor = bondhuColors.cardBorder
                        ),
                        modifier = Modifier.testTag("voice_replies_switch")
                    )
                }

                if (settings.voiceRepliesEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.settings_speech_speed),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = String.format(java.util.Locale.US, "%.2fx", settings.speechRate),
                                style = MaterialTheme.typography.labelLarge,
                                color = KoreanCobalt
                            )
                        }
                        Slider(
                            value = settings.speechRate,
                            onValueChange = onSpeechRateChange,
                            valueRange = 0.75f..1.4f,
                            colors = SliderDefaults.colors(
                                thumbColor = KoreanCobalt,
                                activeTrackColor = KoreanCobalt,
                                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Hearing,
                            contentDescription = null,
                            tint = KoreanCobalt,
                            modifier = Modifier.size(21.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.settings_always_listen),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_always_listen_desc),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = settings.alwaysListeningEnabled,
                        onCheckedChange = onAlwaysListeningToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = KoreanCobalt,
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                            uncheckedBorderColor = bondhuColors.cardBorder
                        ),
                        modifier = Modifier.testTag("always_listening_switch")
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.settings_voice_lang_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VoiceInputLanguage.entries.forEach { lang ->
                            OptionChip(
                                label = lang.label,
                                selected = lang == settings.voiceInputLanguage,
                                onClick = { onVoiceInputLanguageChange(lang) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            if (!needsCartesiaAttention) {
                renderCartesiaCard()
            }

            // Hands-Free Device Control (Accessibility Service) Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(bondhuColors.cardSurface)
                    .border(
                        width = 1.dp,
                        color = if (isAccessibilityEnabled) MintTeal.copy(alpha = 0.45f) else bondhuColors.cardBorder,
                        shape = RoundedCornerShape(22.dp)
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccessibilityNew,
                        contentDescription = null,
                        tint = if (isAccessibilityEnabled) MintTeal else KoreanCobalt,
                        modifier = Modifier.size(21.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_hands_free_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(
                                if (isAccessibilityEnabled) R.string.settings_hands_free_enabled
                                else R.string.settings_hands_free_disabled
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isAccessibilityEnabled) MintTeal else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenAccessibilitySettings,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isAccessibilityEnabled) MintTeal.copy(alpha = 0.5f) else KoreanCobalt.copy(alpha = 0.5f)
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isAccessibilityEnabled) bondhuColors.mintContainer else bondhuColors.cobaltContainer,
                        contentColor = if (isAccessibilityEnabled) MintTeal else KoreanCobalt
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("accessibility_settings_button")
                ) {
                    Text(
                        text = stringResource(
                            if (isAccessibilityEnabled) R.string.settings_hands_free_manage
                            else R.string.settings_hands_free_button
                        ),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            // Automatic Friend Reply (Notification Access) Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(bondhuColors.cardSurface)
                    .border(
                        width = 1.dp,
                        color = if (settings.autoReplyMessagesEnabled && isNotificationAccessEnabled) {
                            MintTeal.copy(alpha = 0.45f)
                        } else {
                            bondhuColors.cardBorder
                        },
                        shape = RoundedCornerShape(22.dp)
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = if (isNotificationAccessEnabled) MintTeal else KoreanCobalt,
                            modifier = Modifier.size(21.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.settings_auto_reply_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(
                                    if (isNotificationAccessEnabled) R.string.settings_notification_access_enabled
                                    else R.string.settings_notification_access_disabled
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isNotificationAccessEnabled) MintTeal else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = settings.autoReplyMessagesEnabled,
                        onCheckedChange = onAutoReplyToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = MintTeal,
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                            uncheckedBorderColor = bondhuColors.cardBorder
                        ),
                        modifier = Modifier.testTag("auto_reply_switch")
                    )
                }

                OutlinedButton(
                    onClick = onOpenNotificationAccessSettings,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isNotificationAccessEnabled) MintTeal.copy(alpha = 0.5f) else KoreanCobalt.copy(alpha = 0.5f)
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isNotificationAccessEnabled) bondhuColors.mintContainer else bondhuColors.cobaltContainer,
                        contentColor = if (isNotificationAccessEnabled) MintTeal else KoreanCobalt
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("notification_access_button")
                ) {
                    Text(
                        text = stringResource(
                            if (isNotificationAccessEnabled) R.string.settings_notification_access_manage
                            else R.string.settings_notification_access_button
                        ),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                OutlinedButton(
                    onClick = onManageAutoReplyRules,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, KoreanCobalt.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = bondhuColors.cobaltContainer,
                        contentColor = KoreanCobalt
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("settings_manage_auto_reply_button")
                ) {
                    Text(
                        text = stringResource(R.string.hud_auto_reply_manage_rules),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            // Orb Pulse & Assistant Tone Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(bondhuColors.cardSurface)
                    .border(1.dp, bondhuColors.cardBorder, RoundedCornerShape(22.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Waves,
                            contentDescription = null,
                            tint = KoreanCobalt,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.settings_orb_pulse),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OrbPulseSpeed.entries.forEach { speed ->
                            OptionChip(
                                label = speed.label,
                                selected = speed == settings.orbPulseSpeed,
                                onClick = { onOrbPulseSpeedChange(speed) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MintTeal,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.settings_tone),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AssistantTone.entries.forEach { tone ->
                            OptionChip(
                                label = tone.label,
                                selected = tone == settings.assistantTone,
                                onClick = { onAssistantToneChange(tone) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            if (hasConversation) {
                OutlinedButton(
                    onClick = {
                        onClearConversation()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("settings_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.settings_clear_history),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun OptionChip(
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
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) bondhuColors.cobaltContainer else bondhuColors.canvasBackground
            )
            .border(
                width = 1.dp,
                color = if (selected) KoreanCobalt else bondhuColors.cardBorder,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) KoreanCobalt else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CartesiaVoiceSettingsCard(
    settings: BondhuSettings,
    cartesiaStatus: CartesiaTtsStatus,
    draftCartesiaKey: String,
    showCartesiaKey: Boolean,
    onDraftChange: (String) -> Unit,
    onToggleVisibility: () -> Unit,
    onPasteClick: () -> Unit,
    onSaveCartesiaApiKey: (String) -> Unit,
    onTestCartesiaVoice: (Boolean) -> Unit
) {
    val bondhuColors = LocalBondhuColors.current
    val isCartesiaError = cartesiaStatus is CartesiaTtsStatus.Error
    val isCartesiaReadyOrActive = cartesiaStatus is CartesiaTtsStatus.FreeNeuralActive ||
        (settings.cartesiaApiKeyConfigured &&
            cartesiaStatus !is CartesiaTtsStatus.MissingKey &&
            !isCartesiaError)
    val cartesiaStatusText = when (cartesiaStatus) {
        is CartesiaTtsStatus.Active -> "সক্রিয় (${cartesiaStatus.modelId} • বাংলা ভয়েস)"
        is CartesiaTtsStatus.FreeNeuralActive -> "সক্রিয় — ফ্রি HD বাংলা নিউরাল ভয়েস (${cartesiaStatus.engineName})"
        is CartesiaTtsStatus.Error -> cartesiaStatus.message
        is CartesiaTtsStatus.MissingKey -> "সক্রিয় — ফ্রি HD বাংলা নিউরাল ভয়েস চলছে (Cartesia Key ঐচ্ছিক)"
        is CartesiaTtsStatus.Ready -> when {
            settings.cartesiaManualApiKey.isNotBlank() ->
                stringResource(R.string.settings_cartesia_status_ready_manual)
            settings.cartesiaUsingSecretsKey ->
                stringResource(R.string.settings_cartesia_status_ready_secrets)
            else ->
                "সক্রিয় — ফ্রি HD বাংলা নিউরাল ভয়েস চলছে"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(bondhuColors.cardSurface)
            .border(
                width = 1.dp,
                color = when {
                    isCartesiaError -> MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
                    isCartesiaReadyOrActive -> MintTeal.copy(alpha = 0.45f)
                    else -> bondhuColors.cardBorder
                },
                shape = RoundedCornerShape(22.dp)
            )
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.RecordVoiceOver,
                contentDescription = null,
                tint = if (isCartesiaError) MaterialTheme.colorScheme.error else MintTeal,
                modifier = Modifier.size(19.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_cartesia_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = cartesiaStatusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = when {
                        isCartesiaError -> MaterialTheme.colorScheme.error
                        isCartesiaReadyOrActive -> MintTeal
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.testTag("cartesia_status_text")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { onTestCartesiaVoice(false) },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, bondhuColors.hudCyan.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = bondhuColors.cobaltContainer,
                    contentColor = bondhuColors.hudCyan
                ),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("test_cartesia_female_button")
            ) {
                Text(
                    text = stringResource(R.string.settings_cartesia_test_female),
                    style = MaterialTheme.typography.labelLarge
                )
            }
            OutlinedButton(
                onClick = { onTestCartesiaVoice(true) },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MintTeal.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = bondhuColors.mintContainer,
                    contentColor = MintTeal
                ),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("test_cartesia_male_button")
            ) {
                Text(
                    text = stringResource(R.string.settings_cartesia_test_male),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = draftCartesiaKey,
                onValueChange = onDraftChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (draftCartesiaKey.isNotBlank()) {
                            onSaveCartesiaApiKey(draftCartesiaKey)
                        }
                    }
                ),
                placeholder = {
                    Text(
                        text = stringResource(R.string.settings_cartesia_key_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = bondhuColors.textMuted
                    )
                },
                visualTransformation = if (showCartesiaKey) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    IconButton(
                        onClick = onToggleVisibility,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (showCartesiaKey) {
                                Icons.Outlined.VisibilityOff
                            } else {
                                Icons.Outlined.Visibility
                            },
                            contentDescription = stringResource(R.string.cd_toggle_api_key_visibility),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MintTeal,
                    unfocusedBorderColor = bondhuColors.cardBorder,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    cursorColor = MintTeal,
                    focusedContainerColor = bondhuColors.canvasBackground,
                    unfocusedContainerColor = bondhuColors.canvasBackground
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("cartesia_api_key_input")
            )

            val pasteCd = stringResource(R.string.cd_paste_api_key)
            OutlinedButton(
                onClick = onPasteClick,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MintTeal.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = bondhuColors.mintContainer,
                    contentColor = MintTeal
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .semantics { contentDescription = pasteCd }
                    .testTag("paste_cartesia_key_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentPaste,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = stringResource(R.string.settings_api_key_paste),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        Button(
            onClick = { onSaveCartesiaApiKey(draftCartesiaKey) },
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MintTeal,
                contentColor = Color.Black
            ),
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("save_cartesia_key_button")
        ) {
            Text(
                text = stringResource(R.string.settings_cartesia_key_save),
                style = MaterialTheme.typography.labelLarge
            )
        }

        Text(
            text = stringResource(R.string.settings_cartesia_key_tip),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
