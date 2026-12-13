package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.ChatTurn
import com.example.ui.ActionBannerState
import com.example.ui.ActionBannerType
import com.example.ui.AiRequestState
import com.example.ui.OrbMode
import com.example.ui.theme.KoreanCobalt
import com.example.ui.theme.LocalBondhuColors
import com.example.ui.theme.MintTeal
import com.example.util.ImageExportHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatConversationFeed(
    turns: List<ChatTurn>,
    aiState: AiRequestState,
    orbMode: OrbMode,
    isGeneratingImage: Boolean,
    activeSpeakingTurnId: String?,
    liveTranscript: String,
    transientNotice: String?,
    canRetry: Boolean,
    onToggleSpeakTurn: (turnId: String, text: String) -> Unit,
    onStopSpeaking: () -> Unit,
    onRetry: () -> Unit,
    onDismissNotice: () -> Unit,
    onShowNotice: (String) -> Unit,
    modifier: Modifier = Modifier,
    actionBanner: ActionBannerState? = null,
    onDismissActionBanner: () -> Unit = {},
    onAutoFillFiverr: (String) -> Unit = {},
    onOpenAccessibilitySettings: () -> Unit = {}
) {
    val listState = rememberLazyListState()
    val bondhuColors = LocalBondhuColors.current

    val lastAssistantTurnId = remember(turns) {
        turns.lastOrNull { !it.isUser }?.id
    }
    val latestTextLength = turns.lastOrNull()?.text?.length ?: 0

    LaunchedEffect(turns.size, latestTextLength, liveTranscript.isNotBlank()) {
        if (turns.isNotEmpty()) {
            listState.animateScrollToItem(turns.lastIndex)
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ActionStatusBanner(
            banner = actionBanner,
            onDismiss = onDismissActionBanner,
            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
        )

        // Notice / Error banner cleanly pinned at the top of the feed when present
        AnimatedVisibility(
            visible = !transientNotice.isNullOrBlank() || aiState is AiRequestState.Error,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut()
        ) {
            val bannerMessage = when {
                !transientNotice.isNullOrBlank() -> transientNotice
                aiState is AiRequestState.Error -> aiState.message
                else -> ""
            }
            val isErrorBanner = aiState is AiRequestState.Error || canRetry

            if (bannerMessage.isNotBlank()) {
                val borderColor = if (isErrorBanner) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                } else {
                    KoreanCobalt.copy(alpha = 0.35f)
                }
                val bgColor = if (isErrorBanner) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    bondhuColors.cardSurface
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(bgColor)
                        .border(1.dp, borderColor, RoundedCornerShape(20.dp))
                        .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = bannerMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isErrorBanner) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.weight(1f)
                    )
                    if (canRetry || aiState is AiRequestState.Error) {
                        TextButton(
                            onClick = onRetry,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = KoreanCobalt,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.retry_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = KoreanCobalt
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismissNotice,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cd_close_sheet),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Live speech transcript pill while listening
        AnimatedVisibility(
            visible = liveTranscript.isNotBlank(),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(bondhuColors.cobaltContainer)
                    .border(1.dp, KoreanCobalt.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = KoreanCobalt,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "“$liveTranscript”",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Scrollable 8K Korean Minimalist chat thread
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("live_response_card"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            itemsIndexed(
                items = turns,
                key = { _, turn -> turn.id }
            ) { index, turn ->
                val isTurnSpeaking = orbMode == OrbMode.SPEAKING && (
                    activeSpeakingTurnId == turn.id ||
                        (activeSpeakingTurnId == null && turn.id == lastAssistantTurnId)
                    )

                ChatMessageBubble(
                    turn = turn,
                    isSpeakingThisTurn = isTurnSpeaking,
                    isGlobalThinking = aiState is AiRequestState.Loading && index == turns.lastIndex,
                    isGeneratingImage = isGeneratingImage && index == turns.lastIndex,
                    onToggleSpeak = { onToggleSpeakTurn(turn.id, turn.text) },
                    onStopSpeaking = onStopSpeaking,
                    onShowNotice = onShowNotice,
                    onAutoFillFiverr = onAutoFillFiverr,
                    isLatestAssistant = turn.id == lastAssistantTurnId
                )
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    turn: ChatTurn,
    isSpeakingThisTurn: Boolean,
    isGlobalThinking: Boolean,
    isGeneratingImage: Boolean,
    onToggleSpeak: () -> Unit,
    onStopSpeaking: () -> Unit,
    onShowNotice: (String) -> Unit,
    onAutoFillFiverr: (String) -> Unit,
    isLatestAssistant: Boolean
) {
    val bondhuColors = LocalBondhuColors.current
    val timeLabel = remember(turn.createdAt) { formatBubbleTime(turn.createdAt) }

    if (turn.isUser) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = 22.dp,
                            topEnd = 22.dp,
                            bottomStart = 22.dp,
                            bottomEnd = 6.dp
                        )
                    )
                    .background(bondhuColors.userBubbleBackground)
                    .border(
                        width = 1.dp,
                        color = bondhuColors.userBubbleBorder,
                        shape = RoundedCornerShape(
                            topStart = 22.dp,
                            topEnd = 22.dp,
                            bottomStart = 22.dp,
                            bottomEnd = 6.dp
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!turn.imagePath.isNullOrBlank()) {
                    GeneratedImagePreview(imagePath = turn.imagePath)
                }
                if (turn.text.isNotBlank()) {
                    Text(
                        text = turn.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(
                    modifier = Modifier.align(Alignment.End),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (turn.text.isNotBlank()) {
                        SpeakTogglePillButton(
                            isSpeaking = isSpeakingThisTurn,
                            onClick = {
                                if (isSpeakingThisTurn) onStopSpeaking() else onToggleSpeak()
                            },
                            testTag = "speak_item_${turn.id}"
                        )
                    }
                    Text(
                        text = stringResource(R.string.you_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = KoreanCobalt
                    )
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = bondhuColors.textMuted
                    )
                }
            }
        }
    } else {
        val bubbleShape = RoundedCornerShape(
            topStart = 6.dp,
            topEnd = 22.dp,
            bottomStart = 22.dp,
            bottomEnd = 22.dp
        )
        val borderColor = if (isSpeakingThisTurn) {
            MintTeal.copy(alpha = 0.55f)
        } else {
            bondhuColors.cardBorder
        }

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterStart
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .clip(bubbleShape)
                    .background(bondhuColors.cardSurface)
                    .border(width = 1.dp, color = borderColor, shape = bubbleShape)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header: Brand Badge + Timestamp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isSpeakingThisTurn) MintTeal else KoreanCobalt)
                        )
                        Text(
                            text = stringResource(R.string.top_bar_title),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isSpeakingThisTurn) MintTeal else KoreanCobalt
                        )
                    }

                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = bondhuColors.textMuted
                    )
                }

                // Generated AI Image card when present
                val imagePath = turn.imagePath
                if (!imagePath.isNullOrBlank()) {
                    GeneratedImagePreview(imagePath = imagePath)
                }

                // Formatted body text (Bengali + English crisp paragraphs, bullets, code)
                if (turn.text.isNotBlank()) {
                    FormattedChatBody(text = turn.text)
                } else if (turn.isStreaming || isGlobalThinking) {
                    if (isGeneratingImage) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(bondhuColors.cobaltContainer)
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                        ) {
                            CircularProgressIndicator(
                                color = KoreanCobalt,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.generating_image_status),
                                style = MaterialTheme.typography.bodyMedium,
                                color = KoreanCobalt
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.status_thinking),
                            style = MaterialTheme.typography.bodyMedium,
                            color = KoreanCobalt
                        )
                    }
                }

                // Action Bar: Copy + Listen/Stop + Save Image
                if (!turn.isStreaming && (turn.text.isNotBlank() || !imagePath.isNullOrBlank())) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = bondhuColors.cardBorder.copy(alpha = 0.7f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (turn.text.isNotBlank()) {
                            CopyPillButton(
                                textToCopy = turn.text,
                                testTag = if (isLatestAssistant) "copy_response_button" else "copy_item_${turn.id}"
                            )

                            SpeakTogglePillButton(
                                isSpeaking = isSpeakingThisTurn,
                                onClick = {
                                    if (isSpeakingThisTurn) onStopSpeaking() else onToggleSpeak()
                                },
                                testTag = if (isLatestAssistant) "speak_response_button" else "speak_item_${turn.id}"
                            )
                        }

                        if (!imagePath.isNullOrBlank()) {
                            SaveImagePillButton(
                                imagePath = imagePath,
                                onShowNotice = onShowNotice,
                                testTag = "save_image_${turn.id}"
                            )
                        }

                        if (turn.text.isNotBlank() && com.example.ai.isFiverrContentTurn(turn.text)) {
                            AutoFillFiverrPillButton(
                                onClick = { onAutoFillFiverr(turn.text) },
                                testTag = if (isLatestAssistant) "auto_fill_fiverr_button" else "auto_fill_fiverr_${turn.id}"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GeneratedImagePreview(imagePath: String) {
    val bondhuColors = LocalBondhuColors.current
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = imagePath) {
        value = withContext(Dispatchers.IO) {
            val file = File(imagePath)
            if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
        }
    }

    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded.asImageBitmap(),
            contentDescription = stringResource(R.string.cd_generated_image),
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, bondhuColors.cardBorder, RoundedCornerShape(16.dp))
        )
    }
}

@Composable
private fun SaveImagePillButton(
    imagePath: String,
    onShowNotice: (String) -> Unit,
    testTag: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bondhuColors = LocalBondhuColors.current
    val savedMsg = stringResource(R.string.image_saved_gallery)
    val failedMsg = stringResource(R.string.image_save_failed)
    var saved by remember(imagePath) { mutableStateOf(false) }

    val tint = if (saved) MintTeal else MaterialTheme.colorScheme.onSurfaceVariant
    val bg = if (saved) bondhuColors.mintContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    val borderColor = if (saved) MintTeal.copy(alpha = 0.4f) else bondhuColors.cardBorder

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .clickable {
                scope.launch {
                    val ok = ImageExportHelper.saveImageToGallery(context, imagePath)
                    if (ok) {
                        saved = true
                        onShowNotice(savedMsg)
                    } else {
                        onShowNotice(failedMsg)
                    }
                }
            }
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = if (saved) Icons.Rounded.Check else Icons.Outlined.Download,
            contentDescription = stringResource(R.string.save_image_label),
            tint = tint,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = stringResource(R.string.save_image_label),
            style = MaterialTheme.typography.labelMedium,
            color = tint
        )
    }
}

@Composable
private fun FormattedChatBody(text: String) {
    val lines = remember(text) { text.trim().lines() }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        var inCodeBlock = false
        var codeLang = ""
        val codeBuffer = StringBuilder()

        lines.forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("```")) {
                if (inCodeBlock) {
                    val codeContent = codeBuffer.toString().trimEnd()
                    val langLabel = codeLang
                    codeBuffer.clear()
                    codeLang = ""
                    inCodeBlock = false
                    if (codeContent.isNotEmpty()) {
                        CodeBlockCard(codeContent = codeContent, languageLabel = langLabel)
                    }
                } else {
                    inCodeBlock = true
                    codeLang = trimmed.removePrefix("```").trim()
                }
                return@forEach
            }

            if (inCodeBlock) {
                codeBuffer.appendLine(rawLine)
                return@forEach
            }

            if (trimmed.isEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                return@forEach
            }

            val isBullet = trimmed.startsWith("- ") ||
                trimmed.startsWith("* ") ||
                trimmed.startsWith("• ")
            val isHeading = trimmed.startsWith("#")

            when {
                isHeading -> {
                    val headingText = trimmed.trimStart('#').trim()
                    if (headingText.isNotEmpty()) {
                        Text(
                            text = headingText,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                isBullet -> {
                    val bulletBody = trimmed.drop(2).trim().replace("**", "")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 9.dp)
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(MintTeal)
                        )
                        Text(
                            text = bulletBody,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                else -> {
                    Text(
                        text = trimmed.replace("**", ""),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (inCodeBlock && codeBuffer.isNotEmpty()) {
            CodeBlockCard(
                codeContent = codeBuffer.toString().trimEnd(),
                languageLabel = codeLang
            )
        }
    }
}

@Composable
private fun CodeBlockCard(
    codeContent: String,
    languageLabel: String
) {
    val bondhuColors = LocalBondhuColors.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var copied by remember(codeContent) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, bondhuColors.cardBorder, RoundedCornerShape(16.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(bondhuColors.cardSurface.copy(alpha = 0.65f))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = languageLabel.ifBlank { "code" }.uppercase(Locale.US),
                style = MaterialTheme.typography.labelSmall,
                color = KoreanCobalt
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable {
                        clipboardManager.setText(AnnotatedString(codeContent))
                        copied = true
                        scope.launch {
                            delay(1800L)
                            copied = false
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = if (copied) Icons.Rounded.Check else Icons.Outlined.ContentCopy,
                    contentDescription = stringResource(R.string.copy_code_label),
                    tint = if (copied) MintTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = stringResource(if (copied) R.string.copied_label else R.string.copy_code_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (copied) MintTeal else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = bondhuColors.cardBorder)
        Text(
            text = codeContent,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.Monospace
            ),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(12.dp)
        )
    }
}

@Composable
private fun CopyPillButton(
    textToCopy: String,
    testTag: String
) {
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val bondhuColors = LocalBondhuColors.current
    var copied by remember(textToCopy) { mutableStateOf(false) }

    val tint = if (copied) MintTeal else MaterialTheme.colorScheme.onSurfaceVariant
    val bg = if (copied) bondhuColors.mintContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    val borderColor = if (copied) MintTeal.copy(alpha = 0.4f) else bondhuColors.cardBorder

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .clickable {
                clipboardManager.setText(AnnotatedString(textToCopy))
                copied = true
                scope.launch {
                    delay(1800L)
                    copied = false
                }
            }
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = if (copied) Icons.Rounded.Check else Icons.Outlined.ContentCopy,
            contentDescription = stringResource(
                if (copied) R.string.copied_label else R.string.cd_copy_response
            ),
            tint = tint,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = stringResource(if (copied) R.string.copied_label else R.string.copy_label),
            style = MaterialTheme.typography.labelMedium,
            color = tint
        )
    }
}

@Composable
private fun SpeakTogglePillButton(
    isSpeaking: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val bondhuColors = LocalBondhuColors.current
    val tint = if (isSpeaking) KoreanCobalt else MaterialTheme.colorScheme.onSurfaceVariant
    val bg = if (isSpeaking) bondhuColors.cobaltContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    val borderColor = if (isSpeaking) KoreanCobalt.copy(alpha = 0.45f) else bondhuColors.cardBorder

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = if (isSpeaking) Icons.Rounded.StopCircle else Icons.Rounded.PlayArrow,
            contentDescription = stringResource(
                if (isSpeaking) R.string.cd_stop_speaking else R.string.cd_speak_response
            ),
            tint = tint,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = stringResource(
                if (isSpeaking) R.string.stop_voice_label else R.string.speak_label
            ),
            style = MaterialTheme.typography.labelMedium,
            color = tint
        )
    }
}

@Composable
private fun AutoFillFiverrPillButton(
    onClick: () -> Unit,
    testTag: String
) {
    val bondhuColors = LocalBondhuColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .background(bondhuColors.mintContainer)
            .border(1.dp, MintTeal.copy(alpha = 0.55f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = stringResource(R.string.auto_fill_fiverr_label),
            tint = MintTeal,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = stringResource(R.string.auto_fill_fiverr_label),
            style = MaterialTheme.typography.labelMedium,
            color = MintTeal
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationHistorySheet(
    turns: List<ChatTurn>,
    onDismiss: () -> Unit,
    onClearHistory: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    val bondhuColors = LocalBondhuColors.current

    LaunchedEffect(turns.size) {
        if (turns.isNotEmpty()) {
            listState.animateScrollToItem(turns.lastIndex)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = bondhuColors.cardSurface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.history_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (turns.isNotEmpty()) {
                    IconButton(
                        onClick = onClearHistory,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_clear_chat),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (turns.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = bondhuColors.textMuted
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    itemsIndexed(turns, key = { _, t -> t.id }) { _, turn ->
                        val isUser = turn.isUser
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth(0.9f)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(
                                        if (isUser) bondhuColors.userBubbleBackground
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isUser) bondhuColors.userBubbleBorder else bondhuColors.cardBorder,
                                        shape = RoundedCornerShape(20.dp)
                                    )
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isUser) stringResource(R.string.you_label) else stringResource(R.string.top_bar_title),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isUser) KoreanCobalt else MintTeal
                                    )
                                    Text(
                                        text = formatBubbleTime(turn.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = bondhuColors.textMuted
                                    )
                                }
                                if (!turn.imagePath.isNullOrBlank()) {
                                    Text(
                                        text = if (isUser) "📷 Photo attached" else "🖼️ Image generated",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = KoreanCobalt
                                    )
                                }
                                Text(
                                    text = turn.text.ifBlank { "…" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ActionStatusBanner(
    banner: ActionBannerState?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAccessibilitySettings: () -> Unit = {}
) {
    val bondhuColors = LocalBondhuColors.current

    AnimatedVisibility(
        visible = banner != null,
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut(),
        modifier = modifier
    ) {
        val current = banner ?: return@AnimatedVisibility
        val isNotFound = current.type == ActionBannerType.NOT_FOUND
        val needsAccessibilityButton = current.message.contains("Accessibility", ignoreCase = true)
        val accent = if (isNotFound) bondhuColors.hudDangerRed else bondhuColors.hudCyan
        val bgColor = if (isNotFound) {
            bondhuColors.hudDangerRed.copy(alpha = 0.16f)
        } else {
            bondhuColors.hudCyan.copy(alpha = 0.14f)
        }
        val statusBadge = when (current.type) {
            ActionBannerType.STARTING -> stringResource(R.string.action_status_starting)
            ActionBannerType.STARTED -> stringResource(R.string.action_status_started)
            ActionBannerType.NOT_FOUND -> stringResource(R.string.action_status_not_found)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(bgColor)
                .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                .testTag("action_status_banner")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.18f))
            ) {
                if (current.type == ActionBannerType.STARTING) {
                    CircularProgressIndicator(
                        color = accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (isNotFound) Icons.Rounded.SearchOff else Icons.Rounded.PlayArrow,
                        contentDescription = statusBadge,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "${current.title} • $statusBadge",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
                Text(
                    text = current.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("action_status_message")
                )
            }

            if (needsAccessibilityButton) {
                TextButton(
                    onClick = onOpenAccessibilitySettings,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("banner_open_accessibility_button")
                ) {
                    Text(
                        text = stringResource(R.string.open_settings_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = accent
                    )
                }
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_dismiss_action_banner),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun formatBubbleTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    val formatter = SimpleDateFormat("h:mm a", Locale.getDefault())
    return formatter.format(Date(epochMs))
}
