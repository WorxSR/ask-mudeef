package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.UserSession
import com.example.ui.theme.LocalMudeefColors

/**
 * Expandable Speed-Dial FAB Menu supporting both vertical and horizontal layouts,
 * showing Language, Barcode/QR/Image search, Profile (with user avatar), and New Chat.
 */
@Composable
fun MudeefFabMenu(
    currentUser: UserSession?,
    isArabic: Boolean,
    defaultHorizontal: Boolean,
    maxMenuWidth: androidx.compose.ui.unit.Dp,
    onOpenProfile: () -> Unit,
    onNewChat: () -> Unit,
    onOpenImageSearch: () -> Unit,
    onToggleLanguage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalMudeefColors.current
    var isOpen by remember { mutableStateOf(false) }
    var useHorizontal by remember(defaultHorizontal) { mutableStateOf(defaultHorizontal) }

    val profileLabel = when {
        currentUser != null -> currentUser.displayName.substringBefore(" ").take(10)
        isArabic -> "حسابي"
        else -> "Profile"
    }
    val newChatLabel = if (isArabic) "محادثة جديدة" else "New Chat"
    val imageSearchLabel = if (isArabic) "بحث بالصورة" else "Image / QR"
    val langLabel = if (isArabic) "EN" else "عربي"

    val runAndClose: (() -> Unit) -> Unit = { action ->
        isOpen = false
        action()
    }

    val renderActionItems: @Composable (Boolean) -> Unit = { compactHorizontal ->
        // 1. Profile item (with user avatar photo if available)
        Surface(
            onClick = { runAndClose(onOpenProfile) },
            shape = RoundedCornerShape(50),
            color = if (currentUser != null) semanticColors.syncContainer else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                if (currentUser != null) semanticColors.syncActive.copy(alpha = 0.6f) else semanticColors.hairline,
            ),
            shadowElevation = 4.dp,
            modifier = Modifier
                .defaultMinSize(minHeight = 44.dp)
                .testTag("account_header_pill"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(
                    horizontal = if (compactHorizontal) 10.dp else 14.dp,
                    vertical = 8.dp,
                ),
            ) {
                UserAvatarBadge(
                    user = currentUser,
                    size = 24.dp,
                    tint = if (currentUser != null) semanticColors.syncActive else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = profileLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (currentUser != null) semanticColors.syncActive else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // 2. New Chat item
        FabActionPill(
            icon = Icons.Outlined.AddComment,
            label = newChatLabel,
            compact = compactHorizontal,
            onClick = { runAndClose(onNewChat) },
            modifier = Modifier.testTag("fab_action_new_chat"),
        )

        // 3. Barcode / QR / Image Search item
        FabActionPill(
            icon = Icons.Outlined.QrCodeScanner,
            label = imageSearchLabel,
            compact = compactHorizontal,
            onClick = { runAndClose(onOpenImageSearch) },
            modifier = Modifier.testTag("fab_action_image_search"),
        )

        // 4. Language toggle item
        FabActionPill(
            icon = Icons.Outlined.Translate,
            label = langLabel,
            compact = compactHorizontal,
            onClick = { runAndClose(onToggleLanguage) },
            modifier = Modifier.testTag("language_toggle_pill"),
        )

        // Orientation switch (Vertical <-> Horizontal)
        Surface(
            onClick = { useHorizontal = !useHorizontal },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, semanticColors.hairline),
            shadowElevation = 3.dp,
            modifier = Modifier
                .size(40.dp)
                .testTag("fab_orientation_toggle"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (useHorizontal) Icons.Outlined.SwapVert else Icons.Outlined.SwapHoriz,
                    contentDescription = if (isArabic) "تبديل اتجاه القائمة رأسي أو أفقي" else "Toggle vertical or horizontal menu",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }

    if (useHorizontal) {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnimatedVisibility(
                visible = isOpen,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = (maxMenuWidth - 88.dp).coerceAtLeast(180.dp))
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    renderActionItems(true)
                }
            }

            MainFabButton(
                currentUser = currentUser,
                isOpen = isOpen,
                isArabic = isArabic,
                onClick = { isOpen = !isOpen },
            )
        }
    } else {
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AnimatedVisibility(
                visible = isOpen,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    renderActionItems(false)
                }
            }

            MainFabButton(
                currentUser = currentUser,
                isOpen = isOpen,
                isArabic = isArabic,
                onClick = { isOpen = !isOpen },
            )
        }
    }
}

@Composable
private fun MainFabButton(
    currentUser: UserSession?,
    isOpen: Boolean,
    isArabic: Boolean,
    onClick: () -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isOpen) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primary,
        border = BorderStroke(
            width = if (currentUser != null && !isOpen) 2.dp else 1.dp,
            color = if (currentUser != null && !isOpen) semanticColors.syncActive else semanticColors.hairline,
        ),
        shadowElevation = 6.dp,
        modifier = Modifier
            .size(54.dp)
            .testTag("fab_menu_toggle"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isOpen) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = if (isArabic) "إغلاق القائمة" else "Close menu",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            } else if (currentUser != null) {
                UserAvatarBadge(
                    user = currentUser,
                    size = 46.dp,
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = if (isArabic) "قائمة الأدوات" else "Tools menu",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun FabActionPill(
    icon: ImageVector,
    label: String,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semanticColors.hairline),
        shadowElevation = 4.dp,
        modifier = modifier.defaultMinSize(minHeight = 44.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(
                horizontal = if (compact) 10.dp else 14.dp,
                vertical = 8.dp,
            ),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun UserAvatarBadge(
    user: UserSession?,
    size: androidx.compose.ui.unit.Dp,
    tint: Color,
) {
    val semanticColors = LocalMudeefColors.current
    if (user?.avatarUrl?.isNotBlank() == true) {
        AsyncImage(
            model = user.avatarUrl,
            contentDescription = user.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(semanticColors.syncContainer),
        )
    } else if (user != null) {
        val initial = user.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "U"
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(semanticColors.syncContainer),
        ) {
            Text(
                text = initial,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = semanticColors.syncActive,
            )
        }
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(size),
        ) {
            Icon(
                imageVector = Icons.Outlined.Person,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.fillMaxSize(0.72f),
            )
        }
    }
}

