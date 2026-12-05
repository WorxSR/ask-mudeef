package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.CatalogItem
import com.example.ui.components.AccountSheet
import com.example.ui.components.AuthScreen
import com.example.ui.components.CartSheet
import com.example.ui.components.ChatScreen
import com.example.ui.components.CountrySettingsSheet
import com.example.ui.components.ExploreScreen
import com.example.ui.components.ItemDetailSheet
import com.example.ui.components.MudeefAnimatedSplashOverlay
import com.example.ui.components.MudeefBranchLogo
import com.example.ui.components.MudeefFabMenu
import com.example.ui.components.VisualSearchSheet
import com.example.ui.theme.LocalMudeefColors
import com.example.ui.theme.MudeefLayoutMetrics
import com.example.ui.theme.MudeefResponsive
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MudeefApp(viewModel: MudeefViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isImeVisible = WindowInsets.isImeVisible
    val layoutDirection = if (state.isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    var selectedItem by remember { mutableStateOf<CatalogItem?>(null) }
    var showSplash by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        viewModel.detectCurrentCountry(context)
    }

    LaunchedEffect(showSplash) {
        if (showSplash) {
            delay(2900L)
            showSplash = false
        }
    }

    BackHandler(enabled = state.selectedTab == MudeefTab.EXPLORE) {
        viewModel.selectTab(MudeefTab.CHAT)
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        var isTabletViewport by remember { mutableStateOf(false) }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val screenWidth = maxWidth
            val screenHeight = maxHeight
            val layoutMetrics = MudeefResponsive.metrics(screenWidth, screenHeight)
            isTabletViewport = layoutMetrics.isTablet

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.systemBars,
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding),
                ) {
                    if (layoutMetrics.useNavigationRail) {
                        MudeefNavigationRail(
                            selectedTab = state.selectedTab,
                            onSelectTab = viewModel::selectTab,
                        )
                        VerticalDivider(color = LocalMudeefColors.current.hairline)
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        val paneMaxWidth = if (state.selectedTab == MudeefTab.EXPLORE) {
                            layoutMetrics.exploreMaxContentWidth
                        } else {
                            layoutMetrics.chatMaxContentWidth
                        }
                        Column(
                            modifier = Modifier
                                .widthIn(max = paneMaxWidth)
                                .fillMaxSize(),
                        ) {
                            MudeefHeaderBar(
                                state = state,
                                layoutMetrics = layoutMetrics,
                                onOpenCountrySheet = viewModel::openCountrySheet,
                                onToggleSpeechMute = viewModel::toggleSpeechMute,
                                onOpenCartSheet = viewModel::openCartSheet,
                            )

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
                                        isSpeechMuted = state.isSpeechMuted,
                                        isSupabaseConfigured = state.isSupabaseConfigured,
                                        onSendMessage = { query -> viewModel.sendChatMessage(query) },
                                        onItemClick = { selectedItem = it },
                                        onSelectToCart = { viewModel.selectItemToCart(it) },
                                        onCategoryClick = { viewModel.browseCategory(it) },
                                        onOpenVisualSearch = viewModel::openVisualSearchSheet,
                                        onToggleLanguage = viewModel::toggleLanguage,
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

                                if (!isImeVisible) {
                                    val fabBottomOffset = if (state.selectedTab == MudeefTab.CHAT) 120.dp else 16.dp
                                    MudeefFabMenu(
                                        currentUser = state.currentUser,
                                        selectedTab = state.selectedTab,
                                        activeFilter = state.activeFilter,
                                        isArabic = state.isArabic,
                                        defaultHorizontal = layoutMetrics.isShortHeight || screenWidth > screenHeight,
                                        maxMenuWidth = screenWidth,
                                        maxMenuHeight = (screenHeight - fabBottomOffset - 130.dp).coerceAtLeast(180.dp),
                                        onSelectTab = viewModel::selectTab,
                                        onSelectGroup = viewModel::openCatalogGroup,
                                        onOpenProfile = viewModel::openAccountOrAuth,
                                        onNewChat = viewModel::startNewChat,
                                        onOpenImageSearch = viewModel::openVisualSearchSheet,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(
                                                end = 14.dp,
                                                bottom = fabBottomOffset,
                                            ),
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
            lastCompletedOrder = state.lastCompletedOrder,
            selectedTab = state.cartSheetTab,
            preferArabic = state.isArabic,
            activeCountry = state.activeCountry,
            deliveryFee = state.cartDeliveryFee,
            etaMins = state.cartEtaMins,
            currentUser = state.currentUser,
            savedAddresses = state.savedAddresses,
            installmentVerification = state.installmentVerification,
            onSelectTab = viewModel::switchCartSheetTab,
            onDismiss = viewModel::closeCartSheet,
            onDismissCompletedOrder = viewModel::dismissCompletedOrder,
            onUpdateQuantity = viewModel::updateCartQuantity,
            onRemoveItem = viewModel::removeCartItem,
            onClearCart = { viewModel.clearCart(postChatNotice = false) },
            onArchiveCart = viewModel::archiveCurrentCart,
            onRequireAuthForCheckout = viewModel::openAuthForCheckout,
            onUpdateContactInfo = { name, phone -> viewModel.updateContactInfo(name, phone) },
            onAddSavedAddress = viewModel::addSavedAddress,
            onSelectSavedAddress = viewModel::selectSavedAddress,
            onVerifyInstallment = viewModel::verifyInstallmentAccount,
            onResetInstallmentVerification = viewModel::resetInstallmentVerification,
            onSubmitOrder = viewModel::submitOrder,
            onRestoreOrder = viewModel::restoreArchivedOrder,
            onDeleteOrder = viewModel::deleteArchivedOrder,
            onClearAllArchive = viewModel::clearAllArchivedOrders,
        )
    }

    if (state.isAccountSheetOpen) {
        state.currentUser?.let { activeUser ->
            AccountSheet(
                user = activeUser,
                savedAddresses = state.savedAddresses,
                preferArabic = state.isArabic,
                onDismiss = viewModel::closeAccountSheet,
                onUpdateContact = { name, phone -> viewModel.updateContactInfo(name, phone) },
                onAddAddress = viewModel::addSavedAddress,
                onSelectAddress = viewModel::selectSavedAddress,
                onDeleteAddress = viewModel::deleteSavedAddress,
                onSignOut = { viewModel.signOut(context) },
                activeCountry = state.activeCountry,
                isTabletOverride = isTabletViewport,
                availableCountries = state.availableCountries,
                catalog = state.catalog,
                tenantState = state.tenantOnboarding,
                dashboardState = state.providerDashboard,
                onToggleLanguage = viewModel::toggleLanguage,
                onLoadExistingTenant = viewModel::loadExistingTenant,
                onRefreshDashboard = { viewModel.loadProviderDashboard() },
                onTestPosConnection = viewModel::testPosConnection,
                onClearPosTestResult = viewModel::clearPosTestResult,
                onSubmitOnboarding = viewModel::submitTenantOnboarding,
                onSyncCatalog = viewModel::syncProviderCatalog,
                onAddProductOrOffer = viewModel::addMerchantProductOrOffer,
                onToggleProductAvailability = viewModel::toggleMerchantProductAvailability,
                onUpdateOrderStatus = viewModel::updateTenantOrderStatus,
                onIssueInvoiceFromOrder = viewModel::createInvoiceFromOrder,
                onCreateFinancialDocument = viewModel::createFinancialDocument,
                onClearLastCreatedDoc = viewModel::clearLastCreatedFinancialDoc,
                onSaveComplaintReturn = viewModel::saveComplaintReturn,
                onClearDashboardMessage = viewModel::clearProviderDashboardMessage,
                onRequireAuthForEstablishment = viewModel::openAuthForEstablishment,
                onSaveTenantSetup = viewModel::saveDashboardTenantSetup,
                onConfirmPendingSubscriptionPayment = { method, ref ->
                    viewModel.confirmPendingSubscriptionPayment(method, ref)
                },
                onDismissPendingCheckout = viewModel::dismissPendingCheckoutToDashboard,
                onSubmitUpgrade = viewModel::submitSubscriptionUpgrade,
                onSubmitDowngrade = viewModel::submitSubscriptionDowngrade,
                onClearSubscriptionNotice = viewModel::clearSubscriptionNotice,
                onRefreshBilling = { viewModel.refreshProviderBilling() },
                customerWalletBalance = state.customerWalletBalance,
                archivedOrdersCount = state.archivedOrders.size,
                onOpenOrderArchive = viewModel::openOrderArchiveFromAccount,
                onSelectLinkedTenant = viewModel::selectLinkedTenant,
                onSaveProfileContact = { name, phone, walletPhone ->
                    viewModel.updateContactInfo(name, phone, walletPhone)
                },
                onInspectPosCatalog = { provider, endpointUrl, branchId, apiKey ->
                    viewModel.inspectPosLibraryCatalog(provider, endpointUrl, branchId, apiKey)
                },
                onPublishImportedCatalog = viewModel::publishImportedCatalogItems,
            )
        }
    }

    if (state.isAuthScreenOpen) {
        AuthScreen(
            preferArabic = state.isArabic,
            isLoading = state.authIsLoading,
            pendingCheckout = state.pendingCheckoutAfterAuth,
            errorMessage = state.authError,
            noticeMessage = state.authNotice,
            onBack = viewModel::closeAuthScreen,
            onSignInEmail = viewModel::signInWithEmail,
            onSignUpEmail = viewModel::signUpWithEmail,
            onGoogleSignIn = { viewModel.signInWithGoogle(context) },
            onGoogleBrowserSignIn = { viewModel.signInWithGoogle(context, forceBrowserFallback = true) },
            onClearMessages = viewModel::clearAuthMessages,
            activeCountry = state.activeCountry,
            isTabletOverride = isTabletViewport,
            availableCountries = state.availableCountries,
            tenantState = state.tenantOnboarding,
            onToggleLanguage = viewModel::toggleLanguage,
            onLoadExistingTenant = viewModel::loadExistingTenant,
            onTestPosConnection = viewModel::testPosConnection,
            onClearPosTestResult = viewModel::clearPosTestResult,
            onSubmitOnboarding = viewModel::submitTenantOnboarding,
            onConfirmPendingSubscriptionPayment = { method, ref ->
                viewModel.confirmPendingSubscriptionPayment(method, ref)
            },
            onDismissPendingCheckout = viewModel::dismissPendingCheckoutToDashboard,
        )
    }

        if (state.isVisualSearchSheetOpen) {
            VisualSearchSheet(
                preferArabic = state.isArabic,
                onDismiss = viewModel::closeVisualSearchSheet,
                onImageSelected = { uri -> viewModel.searchByImageUri(context, uri) },
            )
        }

        if (state.isCountrySheetOpen) {
            CountrySettingsSheet(
                resolution = state.countryResolution,
                availableCountries = state.availableCountries,
                preferArabic = state.isArabic,
                isDetecting = state.isDetectingCountry,
                onDetectLocation = {
                    viewModel.detectCurrentCountry(context, forceClearManualOverride = true)
                },
                onSelectCountry = viewModel::selectCountry,
                onToggleLanguage = viewModel::toggleLanguage,
                onDismiss = viewModel::closeCountrySheet,
            )
        }

        MudeefAnimatedSplashOverlay(
            visible = showSplash,
            isArabic = state.isArabic,
            onDismiss = { showSplash = false },
        )
    }
}

@Composable
private fun MudeefHeaderBar(
    state: MudeefUiState,
    layoutMetrics: MudeefLayoutMetrics,
    onOpenCountrySheet: () -> Unit,
    onToggleSpeechMute: () -> Unit,
    onOpenCartSheet: (CartSheetTab) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val pillMinHeight = if (layoutMetrics.isUltraNarrowPhone) 38.dp else 40.dp
    val pillMinWidth = if (layoutMetrics.isUltraNarrowPhone) 40.dp else 44.dp
    val pillHorizontalPad = if (layoutMetrics.isNarrowPhone) 8.dp else 10.dp
    val activeCountry = state.activeCountry

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = layoutMetrics.headerHorizontalPadding,
                end = if (layoutMetrics.isNarrowPhone) 8.dp else 12.dp,
                top = if (layoutMetrics.isShortHeight) 6.dp else 10.dp,
                bottom = if (layoutMetrics.isShortHeight) 6.dp else 8.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            Surface(
                shape = CircleShape,
                color = semanticColors.syncContainer,
                modifier = Modifier
                    .size(30.dp)
                    .testTag("header_mudeef_logo"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    MudeefBranchLogo(
                        modifier = Modifier.size(21.dp),
                    )
                }
            }

            Text(
                text = if (state.isArabic) "مضيف" else stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("brand_logo_title"),
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(layoutMetrics.headerPillSpacing),
        ) {
            // Current Country Flag & Country Settings Pill (from country_setting table, default Kuwait)
            val countryDesc = if (state.isArabic) {
                "إعدادات الدولة: ${activeCountry.displayName(true)} (${activeCountry.currencyCode})"
            } else {
                "Country settings: ${activeCountry.displayName(false)} (${activeCountry.currencyCode})"
            }
            Surface(
                onClick = onOpenCountrySheet,
                shape = RoundedCornerShape(50),
                color = semanticColors.syncContainer,
                border = BorderStroke(1.dp, semanticColors.syncActive.copy(alpha = 0.45f)),
                modifier = Modifier
                    .defaultMinSize(minWidth = pillMinWidth, minHeight = pillMinHeight)
                    .semantics { contentDescription = countryDesc }
                    .testTag("header_country_pill"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(
                        horizontal = if (layoutMetrics.isUltraNarrowPhone) 7.dp else pillHorizontalPad,
                        vertical = 6.dp,
                    ),
                ) {
                    Text(
                        text = activeCountry.flagEmoji,
                        fontSize = if (layoutMetrics.isUltraNarrowPhone) 15.sp else 16.sp,
                        modifier = Modifier.testTag("header_country_flag"),
                    )
                    if (!layoutMetrics.isUltraNarrowPhone) {
                        Text(
                            text = if (layoutMetrics.isTabletOrLandscape) {
                                "${activeCountry.displayName(state.isArabic)} · ${activeCountry.currencyCode}"
                            } else {
                                activeCountry.currencyCode
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = semanticColors.syncActive,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("header_country_label"),
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = null,
                        tint = semanticColors.syncActive,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            // Speaker Mute / Unmute button
            val muteDesc = if (state.isSpeechMuted) {
                if (state.isArabic) "إلغاء كتم الصوت" else "Unmute speech"
            } else {
                if (state.isArabic) "كتم الصوت" else "Mute speech"
            }
            Surface(
                onClick = onToggleSpeechMute,
                shape = CircleShape,
                color = if (state.isSpeechMuted) {
                    semanticColors.priorityHighContainer
                } else {
                    semanticColors.syncContainer
                },
                border = BorderStroke(
                    1.dp,
                    if (state.isSpeechMuted) {
                        semanticColors.priorityHigh.copy(alpha = 0.55f)
                    } else {
                        semanticColors.syncActive.copy(alpha = 0.55f)
                    },
                ),
                modifier = Modifier
                    .defaultMinSize(minWidth = pillMinWidth, minHeight = pillMinHeight)
                    .semantics { contentDescription = muteDesc }
                    .testTag("header_speech_mute_button"),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = pillHorizontalPad, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = if (state.isSpeechMuted) {
                            Icons.AutoMirrored.Outlined.VolumeOff
                        } else {
                            Icons.AutoMirrored.Outlined.VolumeUp
                        },
                        contentDescription = null,
                        tint = if (state.isSpeechMuted) {
                            semanticColors.priorityHigh
                        } else {
                            semanticColors.syncActive
                        },
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Cart & Archive Pill
            val cartDesc = stringResource(R.string.cd_open_cart)
            val hasCartOrArchive = state.cartCount > 0 || state.archivedOrders.isNotEmpty()
            Surface(
                onClick = {
                    onOpenCartSheet(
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
                    .defaultMinSize(minWidth = pillMinWidth, minHeight = pillMinHeight)
                    .semantics { contentDescription = cartDesc }
                    .testTag("cart_header_pill"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = pillHorizontalPad, vertical = 6.dp),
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
                            maxLines = 1,
                        )
                    }
                }
            }
        }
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
                        Icons.Rounded.GridView
                    } else {
                        Icons.Outlined.GridView
                    },
                    contentDescription = null,
                )
            },
            label = { Text(stringResource(R.string.nav_explore)) },
            modifier = Modifier.testTag("rail_tab_explore"),
        )
    }
}
