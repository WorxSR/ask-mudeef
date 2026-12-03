package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.CatalogItem
import com.example.data.model.ChatMessage
import com.example.ui.theme.LocalMudeefColors
import com.example.ui.theme.MudeefLayoutMetrics
import com.example.ui.theme.MudeefResponsive
import com.example.ui.util.rememberMudeefVoiceSpeaker
import com.example.ui.util.rememberVoiceInputController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    messages: List<ChatMessage>,
    isSending: Boolean,
    isArabic: Boolean,
    isSupabaseConfigured: Boolean,
    onSendMessage: (String) -> Unit,
    onItemClick: (CatalogItem) -> Unit,
    onSelectToCart: (CatalogItem) -> Unit,
    onCategoryClick: (com.example.data.model.ChatCategoryCard) -> Unit = {},
    onOpenVisualSearch: () -> Unit = {},
    onArabicKeyboardVisibilityChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalMudeefColors.current
    var draftValue by remember { mutableStateOf(TextFieldValue("")) }
    var showArabicKeyboard by remember { mutableStateOf(false) }
    var voiceErrorNotice by remember { mutableStateOf<String?>(null) }
    var autoSpeakNextReply by remember { mutableStateOf(false) }
    var lastSpokenMessageId by remember { mutableStateOf<String?>(null) }
    val voiceSpeaker = rememberMudeefVoiceSpeaker()
    val voiceInput = rememberVoiceInputController(
        preferArabic = isArabic,
        onPartialResult = { partial ->
            voiceErrorNotice = null
            draftValue = TextFieldValue(partial, selection = TextRange(partial.length))
        },
        onFinalResult = { spoken ->
            voiceErrorNotice = null
            if (!isSending) {
                autoSpeakNextReply = true
                onSendMessage(spoken)
                draftValue = TextFieldValue("")
            } else {
                draftValue = TextFieldValue(spoken, selection = TextRange(spoken.length))
            }
        },
        onErrorMessage = { err ->
            voiceErrorNotice = err
        },
    )
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val inputFocusRequester = remember { FocusRequester() }
    val isImeVisible = WindowInsets.isImeVisible

    LaunchedEffect(showArabicKeyboard) {
        onArabicKeyboardVisibilityChange(showArabicKeyboard)
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.id, isSending) {
        val lastMsg = messages.lastOrNull()
        if (autoSpeakNextReply && !isSending && lastMsg != null && !lastMsg.isUser && lastMsg.id != lastSpokenMessageId) {
            lastSpokenMessageId = lastMsg.id
            autoSpeakNextReply = false
            voiceSpeaker.speak(lastMsg.id, lastMsg.text, isArabic)
        }
    }

    var previousViewportHeight by remember { mutableIntStateOf(0) }
    val totalListItems = messages.size + (if (isSending) 1 else 0) + 1 // +1 for bottom anchor
    val showScrollToBottom by remember(messages.size, isSending) {
        derivedStateOf {
            messages.isNotEmpty() && listState.canScrollForward
        }
    }

    LaunchedEffect(isImeVisible) {
        if (isImeVisible && showArabicKeyboard) {
            showArabicKeyboard = false
        }
    }

    // Keep newest message visible when messages update OR when keyboard / Arabic panel resizes viewport
    LaunchedEffect(messages.size, messages.lastOrNull()?.id, isSending) {
        if (messages.isEmpty()) return@LaunchedEffect
        val lastMsg = messages.last()
        val hasTallCards = !isSending && (lastMsg.matchedItems.isNotEmpty() || lastMsg.categories.isNotEmpty())
        val targetIndex = if (hasTallCards) {
            messages.lastIndex
        } else {
            (totalListItems - 1).coerceAtLeast(0)
        }
        listState.animateScrollToItem(targetIndex)
    }

    LaunchedEffect(listState, messages.size, isSending) {
        snapshotFlow { listState.layoutInfo.viewportSize.height }
            .distinctUntilChanged()
            .collect { newHeight ->
                val shrunk = previousViewportHeight > 0 && newHeight < previousViewportHeight
                previousViewportHeight = newHeight
                if (shrunk && messages.isNotEmpty()) {
                    val lastIdx = (messages.size + (if (isSending) 1 else 0)).coerceAtLeast(0)
                    listState.scrollToItem(lastIdx)
                }
            }
    }

    val quickPrompts = if (isArabic) {
        listOf(
            "🛋️ تسوق من إيكيا",
            "🍕 أبي أطلب وجبة",
            "☕ قهوة ومشروبات",
            "✨ خدمات وصيانة",
            "🏷️ أدور عروض",
        )
    } else {
        listOf(
            "🛋️ Shop IKEA",
            stringResource(R.string.prompt_chip_food),
            stringResource(R.string.prompt_chip_coffee),
            stringResource(R.string.prompt_chip_services),
            stringResource(R.string.prompt_chip_deals),
        )
    }

    val submit: () -> Unit = {
        val clean = draftValue.text.trim()
        if (clean.isNotEmpty() && !isSending) {
            onSendMessage(clean)
            draftValue = TextFieldValue("")
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .then(if (!showArabicKeyboard) Modifier.imePadding() else Modifier),
    ) {
        val layoutMetrics = MudeefResponsive.metrics(maxWidth, maxHeight)
        val horizontalPad = layoutMetrics.horizontalPadding
        val composerButtonSize = if (layoutMetrics.isNarrowPhone) 38.dp else 44.dp
        val composerIconSize = if (layoutMetrics.isNarrowPhone) 17.dp else 19.dp
        val composerGap = if (layoutMetrics.isNarrowPhone) 4.dp else 8.dp

        Column(modifier = Modifier.fillMaxSize()) {
            if (!isSupabaseConfigured) {
                SupabaseSetupBanner(
                    modifier = Modifier.padding(horizontal = horizontalPad, vertical = 8.dp),
                )
            }

            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = horizontalPad, vertical = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(if (layoutMetrics.isShortHeight) 8.dp else 14.dp),
                        modifier = Modifier.widthIn(max = 520.dp),
                    ) {
                        MinimalConciergeEmblem(emblemSize = if (layoutMetrics.isShortHeight) 52.dp else 72.dp)
                        Text(
                            text = if (isArabic) {
                                "هلا والله فيك في مُضيف! 🌿"
                            } else {
                                "Welcome to Mudeef! 🌿"
                            },
                            style = if (layoutMetrics.isNarrowPhone) {
                                MaterialTheme.typography.titleLarge
                            } else {
                                MaterialTheme.typography.headlineMedium
                            },
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = if (isArabic) {
                                "شلون أقدر أخدمك اليوم؟ اسأل عن المطاعم والمتاجر والوجبات والخدمات المتاحة لحظياً في سوبابيز."
                            } else {
                                "How can I help you today? Ask about restaurants, stores, meals, or services live from Supabase."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(
                            items = messages,
                            key = { it.id },
                        ) { message ->
                            ChatBubbleItem(
                                message = message,
                                preferArabic = isArabic,
                                isSending = isSending,
                                isSpeaking = voiceSpeaker.speakingMessageId == message.id,
                                layoutMetrics = layoutMetrics,
                                onToggleSpeak = {
                                    voiceSpeaker.speak(message.id, message.text, isArabic)
                                },
                                onItemClick = onItemClick,
                                onSelectToCart = onSelectToCart,
                                onCategoryClick = onCategoryClick,
                                onQuickReplyClick = onSendMessage,
                            )
                        }

                        if (isSending) {
                            item(key = "typing_indicator") {
                                TypingIndicatorBubble(isArabic = isArabic)
                            }
                        }

                        item(key = "chat_bottom_anchor") {
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }

                    if (showScrollToBottom) {
                        Surface(
                            onClick = {
                                coroutineScope.launch {
                                    listState.animateScrollToItem((totalListItems - 1).coerceAtLeast(0))
                                }
                            },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            border = BorderStroke(1.dp, semanticColors.hairline),
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp)
                                .defaultMinSize(minHeight = 36.dp)
                                .testTag("chat_scroll_to_bottom_button"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = stringResource(R.string.chat_scroll_bottom),
                                    tint = semanticColors.syncActive,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.chat_scroll_bottom),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            // Quick search starter chips (collapse while typing on non-empty chat to keep messages visible)
            AnimatedVisibility(visible = messages.isEmpty() || (!isImeVisible && !showArabicKeyboard)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = horizontalPad, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    quickPrompts.forEachIndexed { index, prompt ->
                        Surface(
                            onClick = { if (!isSending) onSendMessage(prompt) },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, semanticColors.hairline),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .testTag("quick_prompt_$index"),
                        ) {
                            Text(
                                text = prompt,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            )
                        }
                    }
                }
            }

            if (voiceInput.isListening || !voiceErrorNotice.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (voiceInput.isListening) {
                        semanticColors.syncContainer
                    } else {
                        semanticColors.priorityHighContainer
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad, vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Mic,
                            contentDescription = null,
                            tint = if (voiceInput.isListening) semanticColors.syncActive else semanticColors.priorityHigh,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (voiceInput.isListening) {
                                if (isArabic) "جاري الاستماع… تحدّث الآن 🎙️" else "Listening… speak now 🎙️"
                            } else {
                                voiceErrorNotice.orEmpty()
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (voiceInput.isListening) semanticColors.syncActive else semanticColors.priorityHigh,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Composer bar: Arabic keyboard + Barcode/QR/Image + Input + Voice Mic + Send
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (layoutMetrics.isNarrowPhone) 8.dp else 14.dp,
                        end = if (layoutMetrics.isNarrowPhone) 8.dp else 14.dp,
                        top = 4.dp,
                        bottom = if (showArabicKeyboard) 6.dp else 12.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(composerGap),
            ) {
                Surface(
                    onClick = {
                        val next = !showArabicKeyboard
                        showArabicKeyboard = next
                        if (next) {
                            keyboardController?.hide()
                        } else {
                            inputFocusRequester.requestFocus()
                            keyboardController?.show()
                        }
                    },
                    shape = CircleShape,
                    color = if (showArabicKeyboard) {
                        semanticColors.syncContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (showArabicKeyboard) semanticColors.syncActive else semanticColors.hairline,
                    ),
                    modifier = Modifier
                        .size(composerButtonSize)
                        .testTag("toggle_arabic_keyboard_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Outlined.Keyboard,
                                contentDescription = stringResource(R.string.cd_toggle_arabic_keyboard),
                                tint = if (showArabicKeyboard) {
                                    semanticColors.syncActive
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(composerIconSize),
                            )
                            Text(
                                text = "ع",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (showArabicKeyboard) {
                                    semanticColors.syncActive
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                lineHeight = 9.sp,
                            )
                        }
                    }
                }

                // Unified Barcode / QR / Image Search button
                Surface(
                    onClick = onOpenVisualSearch,
                    enabled = !isSending,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, semanticColors.hairline),
                    modifier = Modifier
                        .size(composerButtonSize)
                        .testTag("visual_search_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.QrCodeScanner,
                            contentDescription = if (isArabic) {
                                "بحث بالباركود أو QR أو صورة"
                            } else {
                                "Barcode, QR or Image search"
                            },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(composerIconSize),
                        )
                    }
                }

                OutlinedTextField(
                    value = draftValue,
                    onValueChange = { draftValue = it },
                    readOnly = showArabicKeyboard,
                    placeholder = {
                        Text(
                            text = if (voiceInput.isListening) {
                                if (isArabic) "استمع إليك…" else "Listening…"
                            } else if (isArabic) {
                                "اكتب طلبك أو ابحث…"
                            } else {
                                stringResource(R.string.chat_input_hint)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send,
                        hintLocales = if (isArabic) LocaleList("ar,en") else LocaleList("en,ar"),
                    ),
                    keyboardActions = KeyboardActions(onSend = { submit() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = semanticColors.hairline,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                    shape = RoundedCornerShape(26.dp),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(inputFocusRequester)
                        .testTag("chat_input"),
                )

                // Voice Conversation (Mic) button
                Surface(
                    onClick = {
                        voiceErrorNotice = null
                        if (voiceSpeaker.speakingMessageId != null) {
                            voiceSpeaker.stop()
                        }
                        voiceInput.startOrStop()
                    },
                    enabled = !isSending,
                    shape = CircleShape,
                    color = if (voiceInput.isListening) {
                        semanticColors.priorityHighContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (voiceInput.isListening) semanticColors.priorityHigh else semanticColors.hairline,
                    ),
                    modifier = Modifier
                        .size(composerButtonSize)
                        .testTag("voice_chat_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (voiceInput.isListening) Icons.Rounded.Stop else Icons.Outlined.Mic,
                            contentDescription = if (isArabic) "محادثة صوتية" else "Voice conversation",
                            tint = if (voiceInput.isListening) {
                                semanticColors.priorityHigh
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(composerIconSize),
                        )
                    }
                }

                Surface(
                    onClick = submit,
                    enabled = draftValue.text.isNotBlank() && !isSending,
                    shape = CircleShape,
                    color = if (draftValue.text.isNotBlank() && !isSending) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier
                        .size(composerButtonSize)
                        .testTag("chat_send_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = stringResource(R.string.cd_send_message),
                                tint = if (draftValue.text.isNotBlank()) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(composerIconSize),
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showArabicKeyboard) {
                ArabicKeyboardPanel(
                    canSend = draftValue.text.isNotBlank() && !isSending,
                    preferArabic = isArabic,
                    onInsert = { charToInsert ->
                        draftValue = ArabicKeyboardHelper.insertAtSelection(draftValue, charToInsert)
                    },
                    onBackspace = {
                        draftValue = ArabicKeyboardHelper.backspaceAtSelection(draftValue)
                    },
                    onSend = submit,
                    onHide = { showArabicKeyboard = false },
                    compactHeight = layoutMetrics.isShortHeight,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatBubbleItem(
    message: ChatMessage,
    preferArabic: Boolean,
    isSending: Boolean,
    isSpeaking: Boolean,
    layoutMetrics: MudeefLayoutMetrics,
    onToggleSpeak: () -> Unit,
    onItemClick: (CatalogItem) -> Unit,
    onSelectToCart: (CatalogItem) -> Unit,
    onCategoryClick: (com.example.data.model.ChatCategoryCard) -> Unit,
    onQuickReplyClick: (String) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    if (message.isUser) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.widthIn(max = layoutMetrics.userBubbleMaxWidth),
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                )
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, semanticColors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Surface(
                            onClick = onToggleSpeak,
                            shape = RoundedCornerShape(50),
                            color = if (isSpeaking) semanticColors.syncContainer else MaterialTheme.colorScheme.background,
                            border = BorderStroke(
                                1.dp,
                                if (isSpeaking) semanticColors.syncActive else semanticColors.hairline,
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 32.dp)
                                .testTag("speak_reply_${message.id}"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) {
                                        Icons.Outlined.StopCircle
                                    } else {
                                        Icons.AutoMirrored.Outlined.VolumeUp
                                    },
                                    contentDescription = null,
                                    tint = if (isSpeaking) semanticColors.syncActive else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = if (isSpeaking) {
                                        if (preferArabic) "إيقاف" else "Stop"
                                    } else {
                                        if (preferArabic) "استماع" else "Listen"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSpeaking) semanticColors.syncActive else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    if (message.isAiPlaceholder) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = stringResource(R.string.chat_ai_notice),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (message.categories.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            message.categories.forEach { cat ->
                                Surface(
                                    onClick = { if (!isSending) onCategoryClick(cat) },
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, semanticColors.hairline),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("category_card_${cat.id}"),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        val iconPrefix = categoryEmojiForIcon(cat.icon)
                                        Text(
                                            text = if (iconPrefix.isNotEmpty()) {
                                                "$iconPrefix ${cat.displayName(preferArabic)}"
                                            } else {
                                                cat.displayName(preferArabic)
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        if (cat.storeName.isNotBlank() || cat.childCount > 0) {
                                            Text(
                                                text = listOfNotNull(
                                                    cat.storeName.takeIf { it.isNotBlank() },
                                                    cat.childCount.takeIf { it > 0 }?.let {
                                                        if (preferArabic) "$it أقسام" else "$it groups"
                                                    },
                                                ).joinToString(" · "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (message.quickReplies.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            message.quickReplies.forEachIndexed { idx, chipText ->
                                Surface(
                                    onClick = { if (!isSending) onQuickReplyClick(chipText) },
                                    shape = RoundedCornerShape(50),
                                    color = semanticColors.syncContainer.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, semanticColors.syncActive.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 40.dp)
                                        .testTag("message_quick_reply_$idx"),
                                ) {
                                    Text(
                                        text = chipText,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = semanticColors.syncActive,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (message.matchedItems.isNotEmpty()) {
                if (layoutMetrics.chatMatchedItemColumns >= 2 && message.matchedItems.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        message.matchedItems.chunked(2).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                rowItems.forEach { item ->
                                    CatalogItemCard(
                                        item = item,
                                        preferArabic = preferArabic,
                                        onClick = { onItemClick(item) },
                                        onSelectToCart = onSelectToCart,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (rowItems.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        message.matchedItems.forEach { item ->
                            CatalogItemCard(
                                item = item,
                                preferArabic = preferArabic,
                                onClick = { onItemClick(item) },
                                onSelectToCart = onSelectToCart,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TypingIndicatorBubble(isArabic: Boolean) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semanticColors.hairline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
                color = semanticColors.syncActive,
            )
            Text(
                text = if (isArabic) "مُضيف يفكر…" else stringResource(R.string.chat_thinking),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun SupabaseSetupBanner(modifier: Modifier = Modifier) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = semanticColors.priorityHighContainer,
        border = BorderStroke(1.dp, semanticColors.priorityHigh.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("supabase_setup_banner"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.setup_banner_title),
                style = MaterialTheme.typography.titleMedium,
                color = semanticColors.priorityHigh,
            )
            Text(
                text = stringResource(R.string.setup_banner_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun MinimalConciergeEmblem(emblemSize: androidx.compose.ui.unit.Dp = 72.dp) {
    val strokeColor = MaterialTheme.colorScheme.outline
    val accentColor = LocalMudeefColors.current.priorityHigh
    val syncColor = LocalMudeefColors.current.syncActive

    Canvas(modifier = Modifier.size(emblemSize)) {
        val w = size.width
        val h = size.height
        drawCircle(
            color = strokeColor,
            radius = w * 0.40f,
            center = Offset(w * 0.5f, h * 0.5f),
            style = Stroke(width = 3f),
        )
        drawLine(
            color = strokeColor,
            start = Offset(w * 0.32f, h * 0.45f),
            end = Offset(w * 0.68f, h * 0.45f),
            strokeWidth = 4f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = strokeColor,
            start = Offset(w * 0.32f, h * 0.58f),
            end = Offset(w * 0.55f, h * 0.58f),
            strokeWidth = 4f,
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = accentColor,
            radius = w * 0.06f,
            center = Offset(w * 0.66f, h * 0.58f),
        )
        drawCircle(
            color = syncColor,
            radius = w * 0.05f,
            center = Offset(w * 0.78f, h * 0.22f),
        )
    }
}

private fun categoryEmojiForIcon(icon: String): String = when (icon) {
    "Sofa", "Armchair" -> "🛋️"
    "Coffee" -> "☕"
    "Tv" -> "📺"
    "BedDouble", "BedSingle" -> "🛏️"
    "DoorClosed" -> "🚪"
    "Laptop" -> "💻"
    "Table2" -> "🪑"
    "BookOpen" -> "📚"
    "UtensilsCrossed", "Utensils", "CookingPot" -> "🍽️"
    "Lamp", "LampFloor", "Lightbulb" -> "💡"
    "Archive", "Package" -> "📦"
    "Layers" -> "🧶"
    "Sparkles" -> "🪞"
    else -> ""
}
