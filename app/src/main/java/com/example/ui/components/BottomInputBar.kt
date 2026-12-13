package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.QuickActionType
import com.example.ui.theme.KoreanCobalt
import com.example.ui.theme.LocalBondhuColors
import com.example.ui.theme.MintTeal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun BottomInputBar(
    inputText: String,
    pendingAttachmentPath: String?,
    pendingAttachmentPaths: List<String> = emptyList(),
    isListening: Boolean,
    alwaysListeningEnabled: Boolean,
    isThinking: Boolean,
    isSpeaking: Boolean,
    voiceRepliesEnabled: Boolean,
    onInputChanged: (String) -> Unit,
    onSendClick: () -> Unit,
    onAttachPhotoClick: () -> Unit,
    onClearAttachmentClick: () -> Unit,
    onRemoveAttachmentPath: ((String) -> Unit)? = null,
    onMicClick: () -> Unit,
    onSpeakerClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onCreateImageClick: () -> Unit,
    onToggleAlwaysListenClick: () -> Unit,
    onQuickActionClick: (QuickActionType) -> Unit,
    modifier: Modifier = Modifier
) {
    val bondhuColors = LocalBondhuColors.current
    var isFocused by remember { mutableStateOf(false) }
    val effectiveAttachments = remember(pendingAttachmentPath, pendingAttachmentPaths) {
        if (pendingAttachmentPaths.isNotEmpty()) {
            pendingAttachmentPaths
        } else {
            listOfNotNull(pendingAttachmentPath?.takeIf { it.isNotBlank() })
        }
    }
    val hasAttachment = effectiveAttachments.isNotEmpty()
    val canSend = (inputText.isNotBlank() || hasAttachment) && !isThinking

    val dockBorderColor by animateColorAsState(
        targetValue = when {
            isListening -> bondhuColors.hudCyan
            alwaysListeningEnabled -> bondhuColors.hudGreen.copy(alpha = 0.78f)
            isFocused || canSend -> bondhuColors.hudCyan.copy(alpha = 0.72f)
            else -> bondhuColors.hudCyan.copy(alpha = 0.35f)
        },
        label = "dock_border"
    )

    val micPulseTransition = rememberInfiniteTransition(label = "mic_pulse")
    val micScale by micPulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.08f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mic_scale"
    )

    val micContainerColor by animateColorAsState(
        targetValue = when {
            isListening -> bondhuColors.hudCyan
            alwaysListeningEnabled -> bondhuColors.mintContainer
            else -> bondhuColors.hudPanelBg
        },
        label = "mic_bg"
    )
    val micIconTint by animateColorAsState(
        targetValue = when {
            isListening -> Color.Black
            alwaysListeningEnabled -> bondhuColors.hudGreen
            else -> bondhuColors.hudCyan
        },
        label = "mic_tint"
    )

    val speakerContainerColor by animateColorAsState(
        targetValue = when {
            isSpeaking -> bondhuColors.hudGreen
            voiceRepliesEnabled -> bondhuColors.mintContainer
            else -> bondhuColors.hudPanelBg
        },
        label = "speaker_bg"
    )
    val speakerIconTint by animateColorAsState(
        targetValue = when {
            isSpeaking -> Color.Black
            voiceRepliesEnabled -> bondhuColors.hudGreen
            else -> bondhuColors.textMuted
        },
        label = "speaker_tint"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(top = 4.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Pending photo preview strip when user attached 1–3 photos for analysis or combining/editing
        AnimatedVisibility(visible = hasAttachment) {
            PendingAttachmentStrip(
                imagePaths = effectiveAttachments,
                onRemovePath = { path ->
                    if (onRemoveAttachmentPath != null) {
                        onRemoveAttachmentPath(path)
                    } else {
                        onClearAttachmentClick()
                    }
                },
                onClearAllClick = onClearAttachmentClick
            )
        }

        // Crisp quick action chips + easy Settings access
        QuickActionChipsRow(
            alwaysListeningEnabled = alwaysListeningEnabled,
            onQuickActionClick = onQuickActionClick,
            onAnalyzePhotoClick = onAttachPhotoClick,
            onToggleAlwaysListenClick = onToggleAlwaysListenClick,
            onCreateImageClick = onCreateImageClick,
            onSettingsClick = onSettingsClick
        )

        // Floating rounded 24dp Cyber-HUD Input Dock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(bondhuColors.hudPanelBg)
                .border(width = 1.dp, color = dockBorderColor, shape = RoundedCornerShape(24.dp))
                .padding(start = 6.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Mic button
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .scale(micScale)
                    .size(48.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(micContainerColor)
                    .border(
                        width = 1.dp,
                        color = when {
                            isListening -> KoreanCobalt
                            alwaysListeningEnabled -> MintTeal.copy(alpha = 0.5f)
                            else -> bondhuColors.cardBorder
                        },
                        shape = CircleShape
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true),
                        role = Role.Button,
                        onClick = onMicClick
                    )
                    .testTag("mic_button")
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                    contentDescription = stringResource(
                        if (isListening) R.string.cd_mic_button_stop else R.string.cd_mic_button_start
                    ),
                    tint = micIconTint,
                    modifier = Modifier.size(21.dp)
                )
            }

            // Speaker / Stop voice button
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(speakerContainerColor)
                    .border(
                        width = 1.dp,
                        color = when {
                            isSpeaking -> MintTeal
                            voiceRepliesEnabled -> MintTeal.copy(alpha = 0.35f)
                            else -> bondhuColors.cardBorder
                        },
                        shape = CircleShape
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true),
                        role = Role.Button,
                        onClick = onSpeakerClick
                    )
                    .testTag("speaker_button")
            ) {
                Icon(
                    imageVector = when {
                        isSpeaking -> Icons.Rounded.StopCircle
                        voiceRepliesEnabled -> Icons.AutoMirrored.Rounded.VolumeUp
                        else -> Icons.AutoMirrored.Rounded.VolumeOff
                    },
                    contentDescription = stringResource(
                        when {
                            isSpeaking -> R.string.cd_speaker_stop
                            voiceRepliesEnabled -> R.string.cd_speaker_mute
                            else -> R.string.cd_speaker_unmute
                        }
                    ),
                    tint = speakerIconTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Lag-free text input field
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (inputText.isEmpty()) {
                    Text(
                        text = stringResource(R.string.input_placeholder),
                        style = MaterialTheme.typography.bodyLarge,
                        color = bondhuColors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = inputText,
                    onValueChange = onInputChanged,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(KoreanCobalt),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (canSend) onSendClick()
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused }
                        .testTag("prompt_input")
                )
            }

            // Attach Photo / Screenshot button (Android Photo Picker - zero permission)
            IconButton(
                onClick = onAttachPhotoClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("attach_photo_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddPhotoAlternate,
                    contentDescription = stringResource(R.string.cd_attach_photo),
                    tint = if (hasAttachment) MintTeal else KoreanCobalt,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Crisp Send button
            IconButton(
                onClick = onSendClick,
                enabled = canSend,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("send_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (canSend) KoreanCobalt else MaterialTheme.colorScheme.surfaceVariant
                        )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.cd_send_button),
                        tint = if (canSend) Color.White else bondhuColors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PendingAttachmentStrip(
    imagePaths: List<String>,
    onRemovePath: (String) -> Unit,
    onClearAllClick: () -> Unit
) {
    val bondhuColors = LocalBondhuColors.current

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(bondhuColors.cardSurface)
            .border(1.dp, MintTeal.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                imagePaths.forEach { path ->
                    AttachmentThumbItem(
                        imagePath = path,
                        onRemoveClick = { onRemovePath(path) }
                    )
                }
            }
            Text(
                text = if (imagePaths.size > 1) {
                    stringResource(R.string.attached_multi_photo_hint, imagePaths.size)
                } else {
                    stringResource(R.string.attached_photo_hint)
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onClearAllClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("remove_attachment_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_remove_attachment),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun AttachmentThumbItem(
    imagePath: String,
    onRemoveClick: () -> Unit
) {
    val bondhuColors = LocalBondhuColors.current
    val previewBitmap by produceState<Bitmap?>(initialValue = null, key1 = imagePath) {
        value = withContext(Dispatchers.IO) {
            val file = File(imagePath)
            if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
        }
    }
    Box(modifier = Modifier.size(48.dp)) {
        val loaded = previewBitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = stringResource(R.string.cd_attached_image),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, bondhuColors.cardBorder, RoundedCornerShape(10.dp))
                    .clickable(onClick = onRemoveClick)
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(18.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.72f))
                .clickable(onClick = onRemoveClick)
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.cd_remove_attachment),
                tint = Color.White,
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@Composable
private fun QuickActionChipsRow(
    alwaysListeningEnabled: Boolean,
    onQuickActionClick: (QuickActionType) -> Unit,
    onAnalyzePhotoClick: () -> Unit,
    onToggleAlwaysListenClick: () -> Unit,
    onCreateImageClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ActionChipItem(
            label = stringResource(R.string.chip_always_listen),
            icon = Icons.Rounded.Hearing,
            iconTint = if (alwaysListeningEnabled) Color.White else MintTeal,
            highlighted = alwaysListeningEnabled,
            onClick = onToggleAlwaysListenClick,
            testTag = "chip_always_listen"
        )
        ActionChipItem(
            label = stringResource(R.string.chip_fiverr_auto_gig),
            icon = Icons.Rounded.AutoAwesome,
            iconTint = MintTeal,
            onClick = { onQuickActionClick(QuickActionType.FIVERR_AUTO_GIG) },
            testTag = "chip_fiverr_auto_gig"
        )
        ActionChipItem(
            label = stringResource(R.string.chip_fiverr_client_reply),
            icon = Icons.Rounded.Forum,
            iconTint = KoreanCobalt,
            onClick = { onQuickActionClick(QuickActionType.FIVERR_CLIENT_REPLY) },
            testTag = "chip_fiverr_client_reply"
        )
        ActionChipItem(
            label = stringResource(R.string.chip_fiverr_free_app),
            icon = Icons.Rounded.Code,
            iconTint = MintTeal,
            onClick = { onQuickActionClick(QuickActionType.FIVERR_FREE_APP_CODE) },
            testTag = "chip_fiverr_free_app"
        )
        ActionChipItem(
            label = stringResource(R.string.chip_fiverr_delivery),
            icon = Icons.Rounded.RocketLaunch,
            iconTint = KoreanCobalt,
            onClick = { onQuickActionClick(QuickActionType.FIVERR_DELIVERY_PACK) },
            testTag = "chip_fiverr_delivery"
        )
        ActionChipItem(
            label = stringResource(R.string.chip_create_image),
            icon = Icons.Rounded.Image,
            iconTint = KoreanCobalt,
            onClick = onCreateImageClick,
            testTag = "chip_create_image"
        )
        ActionChipItem(
            label = stringResource(R.string.chip_analyze_photo),
            icon = Icons.Rounded.PhotoCamera,
            iconTint = KoreanCobalt,
            onClick = onAnalyzePhotoClick,
            testTag = "chip_analyze_photo"
        )
        ActionChipItem(
            label = stringResource(R.string.chip_google_location),
            icon = Icons.Rounded.LocationOn,
            iconTint = MintTeal,
            onClick = { onQuickActionClick(QuickActionType.GOOGLE_LOCATION) },
            testTag = "chip_google_location"
        )
        ActionChipItem(
            label = stringResource(R.string.chip_welcome),
            icon = Icons.Rounded.WavingHand,
            iconTint = MintTeal,
            onClick = { onQuickActionClick(QuickActionType.WELCOME_GREETING) },
            testTag = "chip_welcome"
        )
        ActionChipItem(
            label = stringResource(R.string.chip_write_code),
            icon = Icons.Rounded.Code,
            iconTint = KoreanCobalt,
            onClick = { onQuickActionClick(QuickActionType.WRITE_APP_WEB_CODE) },
            testTag = "chip_write_code"
        )
        ActionChipItem(
            label = stringResource(R.string.chip_open_youtube),
            icon = Icons.Rounded.SmartDisplay,
            iconTint = KoreanCobalt,
            onClick = { onQuickActionClick(QuickActionType.OPEN_YOUTUBE) },
            testTag = "chip_open_youtube"
        )
        ActionChipItem(
            label = stringResource(R.string.chip_open_tiktok),
            icon = Icons.Rounded.PlayCircleOutline,
            iconTint = MintTeal,
            onClick = { onQuickActionClick(QuickActionType.OPEN_TIKTOK) },
            testTag = "chip_open_tiktok"
        )
        ActionChipItem(
            label = stringResource(R.string.chip_open_facebook),
            icon = Icons.Rounded.Public,
            iconTint = KoreanCobalt,
            onClick = { onQuickActionClick(QuickActionType.OPEN_FACEBOOK) },
            testTag = "chip_open_facebook"
        )
        ActionChipItem(
            label = stringResource(R.string.chip_open_instagram),
            icon = Icons.Rounded.CameraAlt,
            iconTint = MintTeal,
            onClick = { onQuickActionClick(QuickActionType.OPEN_INSTAGRAM) },
            testTag = "chip_open_instagram"
        )
        ActionChipItem(
            label = stringResource(R.string.chip_business_advice),
            icon = Icons.Rounded.Storefront,
            iconTint = MintTeal,
            onClick = { onQuickActionClick(QuickActionType.BUSINESS_ADVICE) },
            testTag = "chip_business_advice"
        )
        ActionChipItem(
            label = stringResource(R.string.settings_title),
            icon = Icons.Outlined.Settings,
            iconTint = KoreanCobalt,
            onClick = onSettingsClick,
            testTag = "quick_settings_chip"
        )
    }
}

@Composable
private fun ActionChipItem(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    val bondhuColors = LocalBondhuColors.current

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .background(if (highlighted) MintTeal else bondhuColors.cardSurface)
            .border(
                width = 1.dp,
                color = if (highlighted) MintTeal else bondhuColors.cardBorder,
                shape = RoundedCornerShape(50)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (highlighted) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
