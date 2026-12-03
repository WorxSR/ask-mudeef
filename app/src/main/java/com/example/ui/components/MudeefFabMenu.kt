package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.CatalogFilter
import com.example.data.model.UserSession
import com.example.ui.MudeefTab
import com.example.ui.theme.LocalMudeefColors

/**
 * Expandable Speed-Dial FAB Menu using Mudeef's branch emblem on the primary FAB,
 * housing Groups / Catalog navigation, Smart Chat switcher, Profile, Image/QR search,
 * Language toggle, and Vertical/Horizontal layout switch.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MudeefFabMenu(
    currentUser: UserSession?,
    selectedTab: MudeefTab,
    activeFilter: CatalogFilter,
    isArabic: Boolean,
    defaultHorizontal: Boolean,
    maxMenuWidth: Dp,
    maxMenuHeight: Dp,
    onSelectTab: (MudeefTab) -> Unit,
    onSelectGroup: (CatalogFilter) -> Unit,
    onOpenProfile: () -> Unit,
    onNewChat: () -> Unit,
    onOpenImageSearch: () -> Unit,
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
    val smartChatLabel = if (isArabic) "المحادثة" else "Chat"
    val newChatLabel = if (isArabic) "محادثة جديدة" else "New Chat"
    val groupsLabel = if (isArabic) "المجموعات" else "Groups"
    val imageSearchLabel = if (isArabic) "بحث بالصورة" else "Image / QR"

    val groupItems = listOf(
        Triple(CatalogFilter.ALL, stringResource(R.string.filter_all), "fab_group_all"),
        Triple(CatalogFilter.RESTAURANTS, stringResource(R.string.filter_restaurants), "fab_group_restaurants"),
        Triple(CatalogFilter.MEALS, stringResource(R.string.filter_meals), "fab_group_meals"),
        Triple(CatalogFilter.SERVICES, stringResource(R.string.filter_services), "fab_group_services"),
    )

    val runAndClose: (() -> Unit) -> Unit = { action ->
        isOpen = false
        action()
    }

    val renderVerticalMenu: @Composable () -> Unit = {
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .widthIn(max = (maxMenuWidth - 28.dp).coerceAtLeast(220.dp))
                .heightIn(max = maxMenuHeight.coerceAtLeast(180.dp))
                .verticalScroll(rememberScrollState()),
        ) {
            // 1. Groups quick card (المجموعات + category chips)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (selectedTab == MudeefTab.EXPLORE) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    } else {
                        semanticColors.hairline
                    },
                ),
                shadowElevation = 4.dp,
                modifier = Modifier.testTag("fab_groups_card"),
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Surface(
                        onClick = { runAndClose { onSelectGroup(CatalogFilter.ALL) } },
                        shape = RoundedCornerShape(50),
                        color = if (selectedTab == MudeefTab.EXPLORE && activeFilter == CatalogFilter.ALL) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .testTag("fab_action_groups"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            val headerActive = selectedTab == MudeefTab.EXPLORE && activeFilter == CatalogFilter.ALL
                            Icon(
                                imageVector = Icons.Outlined.GridView,
                                contentDescription = null,
                                tint = if (headerActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = groupsLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (headerActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        groupItems.forEach { (filter, label, tag) ->
                            val isSelected = selectedTab == MudeefTab.EXPLORE && activeFilter == filter
                            FabGroupChip(
                                label = label,
                                selected = isSelected,
                                onClick = { runAndClose { onSelectGroup(filter) } },
                                modifier = Modifier.testTag(tag),
                            )
                        }
                    }
                }
            }

            // 2. Smart Chat switch (when browsing Groups) + New Chat
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selectedTab == MudeefTab.EXPLORE) {
                    FabActionPill(
                        icon = Icons.Outlined.ChatBubbleOutline,
                        label = smartChatLabel,
                        compact = false,
                        highlighted = false,
                        onClick = { runAndClose { onSelectTab(MudeefTab.CHAT) } },
                        modifier = Modifier.testTag("fab_action_chat"),
                    )
                }
                FabActionPill(
                    icon = Icons.Outlined.AddComment,
                    label = newChatLabel,
                    compact = false,
                    highlighted = false,
                    onClick = { runAndClose(onNewChat) },
                    modifier = Modifier.testTag("fab_action_new_chat"),
                )
            }

            // 3. Profile, Image/QR search & Orientation toggle
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FabActionPill(
                    icon = Icons.Outlined.QrCodeScanner,
                    label = imageSearchLabel,
                    compact = false,
                    highlighted = false,
                    onClick = { runAndClose(onOpenImageSearch) },
                    modifier = Modifier.testTag("fab_action_image_search"),
                )
                ProfileActionPill(
                    currentUser = currentUser,
                    profileLabel = profileLabel,
                    compact = false,
                    onClick = { runAndClose(onOpenProfile) },
                )
                OrientationToggleChip(
                    useHorizontal = useHorizontal,
                    isArabic = isArabic,
                    onClick = { useHorizontal = !useHorizontal },
                )
            }
        }
    }

    val renderHorizontalMenu: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .widthIn(max = (maxMenuWidth - 88.dp).coerceAtLeast(180.dp))
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (selectedTab == MudeefTab.EXPLORE) {
                FabActionPill(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    label = smartChatLabel,
                    compact = true,
                    highlighted = false,
                    onClick = { runAndClose { onSelectTab(MudeefTab.CHAT) } },
                    modifier = Modifier.testTag("fab_action_chat"),
                )
            }

            FabActionPill(
                icon = Icons.Outlined.GridView,
                label = groupsLabel,
                compact = true,
                highlighted = selectedTab == MudeefTab.EXPLORE && activeFilter == CatalogFilter.ALL,
                onClick = { runAndClose { onSelectGroup(CatalogFilter.ALL) } },
                modifier = Modifier.testTag("fab_action_groups"),
            )

            groupItems.drop(1).forEach { (filter, label, tag) ->
                val isSelected = selectedTab == MudeefTab.EXPLORE && activeFilter == filter
                FabGroupChip(
                    label = label,
                    selected = isSelected,
                    onClick = { runAndClose { onSelectGroup(filter) } },
                    modifier = Modifier.testTag(tag),
                )
            }

            FabActionPill(
                icon = Icons.Outlined.AddComment,
                label = newChatLabel,
                compact = true,
                highlighted = false,
                onClick = { runAndClose(onNewChat) },
                modifier = Modifier.testTag("fab_action_new_chat"),
            )

            FabActionPill(
                icon = Icons.Outlined.QrCodeScanner,
                label = imageSearchLabel,
                compact = true,
                highlighted = false,
                onClick = { runAndClose(onOpenImageSearch) },
                modifier = Modifier.testTag("fab_action_image_search"),
            )

            ProfileActionPill(
                currentUser = currentUser,
                profileLabel = profileLabel,
                compact = true,
                onClick = { runAndClose(onOpenProfile) },
            )

            OrientationToggleChip(
                useHorizontal = useHorizontal,
                isArabic = isArabic,
                onClick = { useHorizontal = !useHorizontal },
            )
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
                renderHorizontalMenu()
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
                renderVerticalMenu()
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
    Box(contentAlignment = Alignment.TopEnd) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = if (isOpen) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primary,
            border = BorderStroke(
                width = if (currentUser != null && !isOpen) 1.5.dp else 1.dp,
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
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.cd_mudeef_logo),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .size(26.dp)
                            .testTag("fab_more_dots_icon"),
                    )
                }
            }
        }

        if (currentUser != null && !isOpen) {
            Box(
                modifier = Modifier
                    .padding(2.dp)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(semanticColors.syncActive)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                    .testTag("fab_signed_in_badge"),
            )
        }
    }
}

@Composable
private fun ProfileActionPill(
    currentUser: UserSession?,
    profileLabel: String,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        onClick = onClick,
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
                horizontal = if (compact) 10.dp else 14.dp,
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
}

@Composable
private fun FabGroupChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else semanticColors.hairline,
        ),
        modifier = modifier.defaultMinSize(minHeight = 36.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun OrientationToggleChip(
    useHorizontal: Boolean,
    isArabic: Boolean,
    onClick: () -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, semanticColors.hairline),
        shadowElevation = 3.dp,
        modifier = Modifier
            .size(44.dp)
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

@Composable
private fun FabActionPill(
    icon: ImageVector,
    label: String,
    compact: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (highlighted) MaterialTheme.colorScheme.primary else semanticColors.hairline,
        ),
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
                tint = if (highlighted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (highlighted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun UserAvatarBadge(
    user: UserSession?,
    size: Dp,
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
