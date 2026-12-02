package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CatalogItem
import com.example.data.model.ChatMessage
import com.example.ui.theme.LocalMudeefColors

@Composable
fun ChatScreen(
    messages: List<ChatMessage>,
    isSending: Boolean,
    isArabic: Boolean,
    isSupabaseConfigured: Boolean,
    onSendMessage: (String) -> Unit,
    onItemClick: (CatalogItem) -> Unit,
    onSelectToCart: (CatalogItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalMudeefColors.current
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, isSending) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val quickPrompts = if (isArabic) {
        listOf(
            "🍕 أبي أطلب وجبة",
            "☕ قهوة ومشروبات",
            "✨ خدمات وصيانة",
            "🛋️ تسوق من المتاجر",
            "🏷️ أدور عروض",
        )
    } else {
        listOf(
            stringResource(R.string.prompt_chip_food),
            stringResource(R.string.prompt_chip_coffee),
            stringResource(R.string.prompt_chip_services),
            stringResource(R.string.prompt_chip_stores),
            stringResource(R.string.prompt_chip_deals),
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        if (!isSupabaseConfigured) {
            SupabaseSetupBanner(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }

        if (messages.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    MinimalConciergeEmblem()
                    Text(
                        text = if (isArabic) {
                            "هلا والله فيك في مُضيف! 🌿"
                        } else {
                            "Welcome to Mudeef! 🌿"
                        },
                        style = MaterialTheme.typography.headlineMedium,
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
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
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
                        onItemClick = onItemClick,
                        onSelectToCart = onSelectToCart,
                        onQuickReplyClick = onSendMessage,
                    )
                }

                if (isSending) {
                    item(key = "typing_indicator") {
                        TypingIndicatorBubble(isArabic = isArabic)
                    }
                }
            }
        }

        // Quick search starter chips (matching ChatWidget.tsx)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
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

        // Composer bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val submit = {
                val clean = draft.trim()
                if (clean.isNotEmpty() && !isSending) {
                    onSendMessage(clean)
                    draft = ""
                }
            }

            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = {
                    Text(
                        text = if (isArabic) {
                            "اكتب طلبك أو ابحث عن مطعم، وجبة، متجر…"
                        } else {
                            stringResource(R.string.chat_input_hint)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Send,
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
                    .testTag("chat_input"),
            )

            Surface(
                onClick = submit,
                enabled = draft.isNotBlank() && !isSending,
                shape = CircleShape,
                color = if (draft.isNotBlank() && !isSending) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("chat_send_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.cd_send_message),
                            tint = if (draft.isNotBlank()) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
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
    onItemClick: (CatalogItem) -> Unit,
    onSelectToCart: (CatalogItem) -> Unit,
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
                modifier = Modifier.widthIn(max = 320.dp),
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
private fun MinimalConciergeEmblem() {
    val strokeColor = MaterialTheme.colorScheme.outline
    val accentColor = LocalMudeefColors.current.priorityHigh
    val syncColor = LocalMudeefColors.current.syncActive

    Canvas(modifier = Modifier.size(72.dp)) {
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
