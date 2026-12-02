package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.CatalogItem
import com.example.ui.components.CartSheet
import com.example.ui.components.ChatScreen
import com.example.ui.components.ExploreScreen
import com.example.ui.components.ItemDetailSheet
import com.example.ui.components.SupabaseStatusSheet
import com.example.ui.components.SyncStatusPill
import com.example.ui.theme.LocalMudeefColors

@Composable
fun MudeefApp(viewModel: MudeefViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var selectedItem by remember { mutableStateOf<CatalogItem?>(null) }
    var showSyncSheet by remember { mutableStateOf(false) }

    BackHandler(enabled = state.selectedTab == MudeefTab.EXPLORE) {
        viewModel.selectTab(MudeefTab.CHAT)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            BoxWithConstraints {
                if (maxWidth < 720.dp) {
                    MudeefBottomBar(
                        selectedTab = state.selectedTab,
                        onSelectTab = viewModel::selectTab,
                    )
                }
            }
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val isExpanded = maxWidth >= 720.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (isExpanded) {
                    MudeefNavigationRail(
                        selectedTab = state.selectedTab,
                        onSelectTab = viewModel::selectTab,
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxSize(),
                    ) {
                        // Minimalist Header with Sync Pill, Cart Pill, Language Toggle, and Clear Chat
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (state.isArabic) "مضيف" else stringResource(R.string.app_name),
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                // Language Toggle Pill
                                val switchDesc = stringResource(R.string.cd_switch_lang)
                                Surface(
                                    onClick = viewModel::toggleLanguage,
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, LocalMudeefColors.current.hairline),
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                                        .semantics { contentDescription = switchDesc }
                                        .testTag("language_toggle_pill"),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = if (state.isArabic) "EN" else "ع",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }

                                // Cart & Archive Pill
                                val cartDesc = stringResource(R.string.cd_open_cart)
                                val hasCartOrArchive = state.cartCount > 0 || state.archivedOrders.isNotEmpty()
                                Surface(
                                    onClick = {
                                        viewModel.openCartSheet(
                                            if (state.cartCount == 0 && state.archivedOrders.isNotEmpty()) {
                                                CartSheetTab.ARCHIVE
                                            } else {
                                                CartSheetTab.CART
                                            },
                                        )
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = if (state.cartCount > 0) {
                                        LocalMudeefColors.current.syncContainer
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (hasCartOrArchive) {
                                            LocalMudeefColors.current.syncActive.copy(alpha = 0.6f)
                                        } else {
                                            LocalMudeefColors.current.hairline
                                        },
                                    ),
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                                        .semantics { contentDescription = cartDesc }
                                        .testTag("cart_header_pill"),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ShoppingCart,
                                            contentDescription = null,
                                            tint = if (state.cartCount > 0) {
                                                LocalMudeefColors.current.syncActive
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            modifier = Modifier.size(16.dp),
                                        )
                                        if (state.cartCount > 0) {
                                            Text(
                                                text = state.cartCount.toString(),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = LocalMudeefColors.current.syncActive,
                                            )
                                        }
                                    }
                                }

                                SyncStatusPill(
                                    status = state.syncOverview.status,
                                    onClick = { showSyncSheet = true },
                                )

                                if (state.selectedTab == MudeefTab.CHAT && state.chatMessages.isNotEmpty()) {
                                    IconButton(
                                        onClick = viewModel::clearChat,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("clear_chat_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteSweep,
                                            contentDescription = stringResource(R.string.chat_clear),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = LocalMudeefColors.current.hairline)

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) {
                            when (state.selectedTab) {
                                MudeefTab.CHAT -> ChatScreen(
                                    messages = state.chatMessages,
                                    isSending = state.isSending,
                                    isArabic = state.isArabic,
                                    isSupabaseConfigured = state.isSupabaseConfigured,
                                    onSendMessage = { query -> viewModel.sendChatMessage(query) },
                                    onItemClick = { selectedItem = it },
                                    onSelectToCart = { viewModel.selectItemToCart(it) },
                                )

                                MudeefTab.EXPLORE -> ExploreScreen(
                                    items = state.filteredCatalog,
                                    activeFilter = state.activeFilter,
                                    availableOnly = state.availableOnly,
                                    searchQuery = state.searchQuery,
                                    preferArabic = state.isArabic,
                                    isSupabaseConfigured = state.isSupabaseConfigured,
                                    onFilterChange = viewModel::setFilter,
                                    onToggleAvailableOnly = viewModel::toggleAvailableOnly,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onItemClick = { selectedItem = it },
                                    onSelectToCart = {
                                        viewModel.selectItemToCart(it)
                                        viewModel.selectTab(MudeefTab.CHAT)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedItem?.let { item ->
        ItemDetailSheet(
            item = item,
            preferArabic = state.isArabic,
            onDismiss = { selectedItem = null },
            onAskInChat = { target ->
                val name = target.displayName(state.isArabic)
                val prompt = if (state.isArabic) {
                    "أخبرني بالمزيد عن $name"
                } else {
                    "Tell me about $name"
                }
                selectedItem = null
                viewModel.selectTab(MudeefTab.CHAT)
                viewModel.sendChatMessage(prompt)
            },
            onSelectToCart = { target ->
                selectedItem = null
                viewModel.selectItemToCart(target)
                viewModel.selectTab(MudeefTab.CHAT)
            },
        )
    }

    if (state.isCartSheetOpen) {
        CartSheet(
            cartItems = state.cartItems,
            archivedOrders = state.archivedOrders,
            selectedTab = state.cartSheetTab,
            preferArabic = state.isArabic,
            onSelectTab = viewModel::switchCartSheetTab,
            onDismiss = viewModel::closeCartSheet,
            onUpdateQuantity = viewModel::updateCartQuantity,
            onRemoveItem = viewModel::removeCartItem,
            onClearCart = { viewModel.clearCart(postChatNotice = false) },
            onArchiveCart = viewModel::archiveCurrentCart,
            onSubmitOrder = viewModel::submitOrder,
            onRestoreOrder = viewModel::restoreArchivedOrder,
            onDeleteOrder = viewModel::deleteArchivedOrder,
        )
    }

    if (showSyncSheet) {
        SupabaseStatusSheet(
            overview = state.syncOverview,
            isConfigured = state.isSupabaseConfigured,
            onDismiss = { showSyncSheet = false },
            onRefreshNow = viewModel::refreshCatalog,
        )
    }
}

@Composable
private fun MudeefBottomBar(
    selectedTab: MudeefTab,
    onSelectTab: (MudeefTab) -> Unit,
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        NavigationBarItem(
            selected = selectedTab == MudeefTab.CHAT,
            onClick = { onSelectTab(MudeefTab.CHAT) },
            icon = {
                Icon(
                    imageVector = if (selectedTab == MudeefTab.CHAT) {
                        Icons.Rounded.ChatBubble
                    } else {
                        Icons.Outlined.ChatBubbleOutline
                    },
                    contentDescription = null,
                )
            },
            label = { Text(stringResource(R.string.nav_chat)) },
            modifier = Modifier.testTag("nav_tab_chat"),
        )
        NavigationBarItem(
            selected = selectedTab == MudeefTab.EXPLORE,
            onClick = { onSelectTab(MudeefTab.EXPLORE) },
            icon = {
                Icon(
                    imageVector = if (selectedTab == MudeefTab.EXPLORE) {
                        Icons.Rounded.Explore
                    } else {
                        Icons.Outlined.Explore
                    },
                    contentDescription = null,
                )
            },
            label = { Text(stringResource(R.string.nav_explore)) },
            modifier = Modifier.testTag("nav_tab_explore"),
        )
    }
}

@Composable
private fun MudeefNavigationRail(
    selectedTab: MudeefTab,
    onSelectTab: (MudeefTab) -> Unit,
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        NavigationRailItem(
            selected = selectedTab == MudeefTab.CHAT,
            onClick = { onSelectTab(MudeefTab.CHAT) },
            icon = {
                Icon(
                    imageVector = if (selectedTab == MudeefTab.CHAT) {
                        Icons.Rounded.ChatBubble
                    } else {
                        Icons.Outlined.ChatBubbleOutline
                    },
                    contentDescription = null,
                )
            },
            label = { Text(stringResource(R.string.nav_chat)) },
            modifier = Modifier.testTag("rail_tab_chat"),
        )
        NavigationRailItem(
            selected = selectedTab == MudeefTab.EXPLORE,
            onClick = { onSelectTab(MudeefTab.EXPLORE) },
            icon = {
                Icon(
                    imageVector = if (selectedTab == MudeefTab.EXPLORE) {
                        Icons.Rounded.Explore
                    } else {
                        Icons.Outlined.Explore
                    },
                    contentDescription = null,
                )
            },
            label = { Text(stringResource(R.string.nav_explore)) },
            modifier = Modifier.testTag("rail_tab_explore"),
        )
    }
}
