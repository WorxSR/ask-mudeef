package com.example.ui.components

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.KeyboardHide
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.SpaceBar
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalMudeefColors

object ArabicKeyboardHelper {
    fun insertAtSelection(current: TextFieldValue, insertion: String): TextFieldValue {
        val text = current.text
        val start = current.selection.min.coerceIn(0, text.length)
        val end = current.selection.max.coerceIn(start, text.length)
        val updated = buildString {
            append(text.substring(0, start))
            append(insertion)
            append(text.substring(end))
        }
        val cursor = start + insertion.length
        return TextFieldValue(
            text = updated,
            selection = TextRange(cursor),
        )
    }

    fun backspaceAtSelection(current: TextFieldValue): TextFieldValue {
        val text = current.text
        if (text.isEmpty()) return current
        val start = current.selection.min.coerceIn(0, text.length)
        val end = current.selection.max.coerceIn(start, text.length)
        return if (start != end) {
            val updated = text.removeRange(start, end)
            TextFieldValue(text = updated, selection = TextRange(start))
        } else if (start > 0) {
            val deleteFrom = Character.offsetByCodePoints(text, start, -1)
            val updated = text.removeRange(deleteFrom, start)
            TextFieldValue(text = updated, selection = TextRange(deleteFrom))
        } else {
            current
        }
    }

    fun showSystemInputMethodPicker(context: Context) {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showInputMethodPicker()
    }
}

@Composable
fun ArabicKeyboardPanel(
    canSend: Boolean,
    preferArabic: Boolean,
    onInsert: (String) -> Unit,
    onBackspace: () -> Unit,
    onSend: () -> Unit,
    onHide: () -> Unit,
    onToggleLanguage: () -> Unit = {},
    modifier: Modifier = Modifier,
    compactHeight: Boolean = false,
) {
    val semanticColors = LocalMudeefColors.current
    val context = LocalContext.current
    var symbolsMode by remember { mutableStateOf(false) }
    val keyHeight = if (compactHeight) 36.dp else 42.dp
    val rowSpacing = if (compactHeight) 4.dp else 6.dp

    val row1 = when {
        !symbolsMode && preferArabic -> listOf("ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج", "د")
        !symbolsMode && !preferArabic -> listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
        preferArabic -> listOf("١", "٢", "٣", "٤", "٥", "٦", "٧", "٨", "٩", "٠", "؟", "،")
        else -> listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    }

    val row2 = when {
        !symbolsMode && preferArabic -> listOf("ش", "س", "ي", "ب", "ل", "ا", "ت", "ن", "م", "ك", "ط")
        !symbolsMode && !preferArabic -> listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
        preferArabic -> listOf("أ", "إ", "آ", "لأ", "لإ", "ؤ", "ئ", "ء", "؛", ":", "!")
        else -> listOf("@", "#", "$", "%", "&", "-", "+", "(", ")")
    }

    val row3 = when {
        !symbolsMode && preferArabic -> listOf("ئ", "ء", "ؤ", "ر", "لا", "ى", "ة", "و", "ز", "ظ")
        !symbolsMode && !preferArabic -> listOf("z", "x", "c", "v", "b", "n", "m")
        preferArabic -> listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        else -> listOf("*", "\"", "'", ":", ";", "!", "?")
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        modifier = modifier
            .fillMaxWidth()
            .testTag("builtin_arabic_keyboard"),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(rowSpacing),
            ) {
                HorizontalDivider(color = semanticColors.hairline)

                // Compact top strip: label + switch system IME picker + close
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (preferArabic) "لوحة المفاتيح · عربي" else "Keyboard · English",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            onClick = { ArabicKeyboardHelper.showSystemInputMethodPicker(context) },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, semanticColors.hairline),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Language,
                                    contentDescription = if (preferArabic) "تبديل لوحة النظام" else "System keyboards",
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = if (preferArabic) "لوحة النظام" else "System IME",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Surface(
                            onClick = onHide,
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, semanticColors.hairline),
                            modifier = Modifier.testTag("arabic_keyboard_hide_button"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.KeyboardHide,
                                    contentDescription = if (preferArabic) "إخفاء لوحة المفاتيح" else "Hide keyboard",
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = if (preferArabic) "إغلاق" else "Hide",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Force standard left-to-right physical key grid so key columns match Gboard
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(rowSpacing),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            row1.forEach { keyChar ->
                                KeyboardCharKey(
                                    label = keyChar,
                                    onClick = { onInsert(keyChar) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(keyHeight),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            row2.forEach { keyChar ->
                                KeyboardCharKey(
                                    label = keyChar,
                                    onClick = { onInsert(keyChar) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(keyHeight),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Surface(
                                onClick = { symbolsMode = !symbolsMode },
                                shape = RoundedCornerShape(8.dp),
                                color = if (symbolsMode) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(1.dp, semanticColors.hairline),
                                modifier = Modifier
                                    .weight(1.35f)
                                    .height(keyHeight)
                                    .testTag("arabic_keyboard_symbols_toggle"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = when {
                                            symbolsMode && preferArabic -> "أبج"
                                            symbolsMode -> "ABC"
                                            preferArabic -> "أ/١٢"
                                            else -> "123"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (symbolsMode) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            }

                            row3.forEach { keyChar ->
                                KeyboardCharKey(
                                    label = keyChar,
                                    onClick = { onInsert(keyChar) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(keyHeight),
                                )
                            }

                            Surface(
                                onClick = onBackspace,
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, semanticColors.hairline),
                                modifier = Modifier
                                    .weight(1.35f)
                                    .height(keyHeight)
                                    .testTag("arabic_keyboard_backspace"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Backspace,
                                        contentDescription = if (preferArabic) "حذف" else "Backspace",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }

                        // Bottom action row with embedded Language Switch key
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            // Embedded App & Keyboard Language toggle key
                            Surface(
                                onClick = onToggleLanguage,
                                shape = RoundedCornerShape(8.dp),
                                color = semanticColors.syncContainer,
                                border = BorderStroke(1.dp, semanticColors.syncActive.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .weight(1.45f)
                                    .height(keyHeight)
                                    .defaultMinSize(minWidth = 48.dp)
                                    .testTag("keyboard_language_toggle"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Translate,
                                        contentDescription = if (preferArabic) "تغيير اللغة إلى الإنجليزية" else "Switch language to Arabic",
                                        modifier = Modifier.size(14.dp),
                                        tint = semanticColors.syncActive,
                                    )
                                    Text(
                                        text = if (preferArabic) "EN" else "عربي",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = semanticColors.syncActive,
                                        maxLines = 1,
                                    )
                                }
                            }

                            KeyboardCharKey(
                                label = if (preferArabic) "،" else ",",
                                onClick = { onInsert(if (preferArabic) "، " else ", ") },
                                modifier = Modifier
                                    .weight(0.9f)
                                    .height(keyHeight),
                            )

                            Surface(
                                onClick = { onInsert(" ") },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, semanticColors.hairline),
                                modifier = Modifier
                                    .weight(3.3f)
                                    .height(keyHeight)
                                    .testTag("arabic_keyboard_space"),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.SpaceBar,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = if (preferArabic) " عربي " else " English ",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            KeyboardCharKey(
                                label = if (preferArabic) "؟" else "?",
                                onClick = { onInsert(if (preferArabic) "؟" else "?") },
                                modifier = Modifier
                                    .weight(0.9f)
                                    .height(keyHeight),
                            )

                            Surface(
                                onClick = { if (canSend) onSend() },
                                enabled = canSend,
                                shape = RoundedCornerShape(8.dp),
                                color = if (canSend) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier
                                    .weight(1.45f)
                                    .height(keyHeight)
                                    .testTag("arabic_keyboard_send"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = if (preferArabic) "إرسال" else "Send",
                                        modifier = Modifier.size(18.dp),
                                        tint = if (canSend) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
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
private fun KeyboardCharKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, semanticColors.hairline),
        modifier = modifier,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.background(MaterialTheme.colorScheme.surface),
        ) {
            Text(
                text = label,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}
