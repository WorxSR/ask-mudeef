package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BillingCycle
import com.example.data.model.CatalogImportCandidate
import com.example.data.model.CatalogImportSource
import com.example.data.model.CatalogItem
import com.example.data.model.CatalogType
import com.example.data.model.CountrySetting
import com.example.data.model.DuplicateResolution
import com.example.data.model.FinancialDocumentDraft
import com.example.data.model.FinancialDocumentRow
import com.example.data.model.PlanTierId
import com.example.data.model.ProviderDashboardTab
import com.example.data.model.SubscriptionPaymentMethod
import com.example.data.model.TenantComplaintReturn
import com.example.data.model.TenantOnboardingPayload
import com.example.data.model.TenantOrderRow
import com.example.data.model.TenantProductDraft
import com.example.data.model.TenantRecord
import com.example.data.model.UserSession
import com.example.data.util.CatalogImportParser
import com.example.ui.ProviderDashboardUiState
import com.example.ui.TenantOnboardingUiState
import com.example.ui.theme.LocalMudeefColors
import com.example.ui.util.TenantDashboardPreferences

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProviderDashboardDialog(
    tenant: TenantRecord,
    activeCountry: CountrySetting,
    preferArabic: Boolean,
    currentUser: UserSession?,
    catalog: List<CatalogItem>,
    tenantState: TenantOnboardingUiState,
    dashboardState: ProviderDashboardUiState,
    onToggleLanguage: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onRefreshDashboard: () -> Unit,
    onTestPosConnection: (provider: String, endpointUrl: String, branchId: String, apiKey: String) -> Unit,
    onSyncCatalog: () -> Unit,
    onAddProductOrOffer: (TenantProductDraft) -> Unit,
    onToggleProductAvailability: (CatalogItem, Boolean) -> Unit,
    onUpdateOrderStatus: (String, String) -> Unit,
    onIssueInvoiceFromOrder: (TenantOrderRow, Boolean) -> Unit,
    onCreateFinancialDocument: (FinancialDocumentDraft, Boolean) -> Unit,
    onClearLastCreatedDoc: () -> Unit,
    onSaveComplaintReturn: (TenantComplaintReturn, Boolean, Boolean) -> Unit,
    onClearDashboardMessage: () -> Unit,
    onSwitchToSetup: () -> Unit = {},
    onDismiss: () -> Unit,
    showMobileWebsiteHint: Boolean = false,
    availableCountries: List<CountrySetting> = emptyList(),
    onSaveTenantSetup: (TenantOnboardingPayload) -> Unit = {},
    onConfirmPendingSubscriptionPayment: (SubscriptionPaymentMethod, String) -> Unit = { _, _ -> },
    onSubmitUpgrade: (PlanTierId, BillingCycle, SubscriptionPaymentMethod, String, Boolean) -> Unit = { _, _, _, _, _ -> },
    onSubmitDowngrade: (PlanTierId, BillingCycle) -> Unit = { _, _ -> },
    onClearSubscriptionNotice: () -> Unit = {},
    onRefreshBilling: () -> Unit = {},
    onInspectPosCatalog: (provider: String, endpointUrl: String, branchId: String, apiKey: String) -> Unit = { _, _, _, _ -> },
    onPublishImportedCatalog: (List<CatalogImportCandidate>, DuplicateResolution) -> Unit = { _, _ -> },
) {
    BackHandler(enabled = true) { onDismiss() }

    val context = LocalContext.current
    val semanticColors = LocalMudeefColors.current
    val ownerId = remember(currentUser?.userId, tenant.userId) {
        currentUser?.userId?.ifBlank { tenant.userId } ?: tenant.userId.ifBlank { "default" }
    }

    var selectedTab by remember { mutableStateOf(ProviderDashboardTab.OVERVIEW) }
    var showSetupEditor by remember { mutableStateOf(false) }
    var importDialogInitialSource by remember { mutableStateOf<CatalogImportSource?>(null) }
    var handheldEnabled by remember(ownerId) {
        mutableStateOf(TenantDashboardPreferences.isHandheldEnabled(context, ownerId))
    }
    var businessLogoUrl by remember(ownerId) {
        mutableStateOf(TenantDashboardPreferences.getBusinessLogoUrl(context, ownerId))
    }
    var activeReceiptDoc by remember { mutableStateOf<FinancialDocumentRow?>(null) }

    LaunchedEffect(dashboardState.lastCreatedDoc?.id) {
        val doc = dashboardState.lastCreatedDoc ?: return@LaunchedEffect
        activeReceiptDoc = doc
        onClearLastCreatedDoc()
    }

    val merchantItems = remember(catalog, dashboardState.localProducts, tenant) {
        val localIds = dashboardState.localProducts.map { it.id }.toSet()
        val merged = (dashboardState.localProducts + catalog).distinctBy { it.id }
        val storeScope = tenant.posStoreId.ifBlank { tenant.id }
        val scoped = merged.filter { item ->
            item.type != CatalogType.RESTAURANT &&
                item.type != CatalogType.STORE &&
                (
                    item.id in localIds ||
                        (storeScope.isNotBlank() && item.storeId == storeScope) ||
                        (tenant.businessName.isNotBlank() && item.parentName.contains(tenant.businessName, ignoreCase = true))
                    )
        }
        val effective = scoped.ifEmpty {
            merged.filter { item ->
                item.countryCode.equals(tenant.countryCode, ignoreCase = true) &&
                    item.type != CatalogType.RESTAURANT &&
                    item.type != CatalogType.STORE
            }.take(25)
        }
        CatalogImportParser.deduplicateCatalogItems(effective)
    }
    val offerCount = remember(merchantItems) { merchantItems.count { it.hasDiscount } }
    val mergedGroupDescriptions = remember(
        dashboardState.groupDescriptions,
        dashboardState.livePosCatalogPreview,
        tenantState.posCatalogPreview,
    ) {
        dashboardState.groupDescriptions +
            (dashboardState.livePosCatalogPreview ?: tenantState.posCatalogPreview)?.groupDescriptions.orEmpty()
    }
    val categoryCount = remember(
        merchantItems,
        mergedGroupDescriptions,
        tenantState.posTestResult,
    ) {
        val itemCategories = merchantItems.mapNotNull {
            it.category.trim().takeIf { cat -> cat.isNotBlank() }?.lowercase()
        }.distinct().size
        maxOf(
            itemCategories,
            mergedGroupDescriptions.size,
            tenantState.posTestResult?.categoryCount ?: 0,
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isCompact = maxWidth < 600.dp

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (isCompact) 0.dp else 20.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(if (isCompact) 0.dp else 24.dp),
                    color = MaterialTheme.colorScheme.background,
                    tonalElevation = 4.dp,
                    border = if (isCompact) null else BorderStroke(1.dp, semanticColors.hairline),
                    modifier = Modifier
                        .widthIn(max = 1140.dp)
                        .fillMaxSize()
                        .testTag("provider_dashboard_dialog"),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Top header bar
                        Surface(color = MaterialTheme.colorScheme.surface) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = if (isCompact) 8.dp else 16.dp, vertical = 10.dp),
                                ) {
                                    IconButton(
                                        onClick = onDismiss,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("dashboard_back_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = if (preferArabic) "رجوع" else "Back",
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = "${activeCountry.flagEmoji} ${tenant.businessName.ifBlank { if (preferArabic) "لوحة المنشأة" else "Merchant Console" }}",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(1f, fill = false)
                                                    .testTag("dashboard_title"),
                                            )
                                            val isDashboardActive = tenant.isActive && !tenant.status.equals("pending_payment", ignoreCase = true)
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = if (isDashboardActive) semanticColors.syncContainer else semanticColors.priorityMediumContainer,
                                                modifier = Modifier
                                                    .semantics(mergeDescendants = true) {}
                                                    .testTag("dashboard_status_badge"),
                                            ) {
                                                Text(
                                                    text = if (isDashboardActive) {
                                                        if (preferArabic) "مفعّلة ✓" else "Active ✓"
                                                    } else {
                                                        if (preferArabic) "موقوفة (بانتظار السداد)" else "Paused (Unpaid)"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isDashboardActive) semanticColors.syncActive else semanticColors.priorityMedium,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${tenant.posProvider} · ${activeCountry.currencyCode} · ${tenant.notificationEmail.ifBlank { currentUser?.email.orEmpty() }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    IconButton(
                                        onClick = onRefreshDashboard,
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(Icons.Outlined.Refresh, contentDescription = if (preferArabic) "تحديث" else "Refresh")
                                    }
                                    if (!isCompact) {
                                        OutlinedButton(
                                            onClick = { showSetupEditor = true },
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("dashboard_setup_button"),
                                        ) {
                                            Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (preferArabic) "الإعدادات" else "Setup")
                                        }
                                        OutlinedButton(
                                            onClick = onToggleLanguage,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                        ) {
                                            Icon(Icons.Outlined.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (preferArabic) "English" else "العربية")
                                        }
                                        OutlinedButton(
                                            onClick = onOpenInBrowser,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                        ) {
                                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (preferArabic) "المتصفح" else "Browser")
                                        }
                                    }
                                    IconButton(
                                        onClick = onDismiss,
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(Icons.Outlined.Close, contentDescription = if (preferArabic) "إغلاق" else "Close")
                                    }
                                }

                                if (isCompact) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                                    ) {
                                        OutlinedButton(
                                            onClick = { showSetupEditor = true },
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("dashboard_setup_button"),
                                        ) {
                                            Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (preferArabic) "الإعدادات" else "Setup")
                                        }
                                        OutlinedButton(
                                            onClick = onToggleLanguage,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                        ) {
                                            Icon(Icons.Outlined.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (preferArabic) "English" else "العربية")
                                        }
                                        OutlinedButton(
                                            onClick = onOpenInBrowser,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                        ) {
                                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (preferArabic) "المتصفح" else "Browser")
                                        }
                                    }
                                }
                            }
                        }

                        // Tabs Bar
                        PrimaryScrollableTabRow(
                            selectedTabIndex = selectedTab.ordinal,
                            containerColor = MaterialTheme.colorScheme.surface,
                            edgePadding = if (isCompact) 12.dp else 16.dp,
                        ) {
                            ProviderDashboardTab.entries.forEach { tab ->
                                Tab(
                                    selected = selectedTab == tab,
                                    onClick = {
                                        selectedTab = tab
                                        onClearDashboardMessage()
                                    },
                                    text = {
                                        Text(
                                            text = tab.label(preferArabic),
                                            fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                        )
                                    },
                                    modifier = Modifier.testTag("dashboard_tab_${tab.name.lowercase()}"),
                                )
                            }
                        }

                        if (dashboardState.isLoading) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        } else {
                            HorizontalDivider(color = semanticColors.hairline)
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .imePadding()
                                .padding(horizontal = if (isCompact) 14.dp else 24.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (showMobileWebsiteHint) {
                                ProviderMobileWebsiteHintBanner(
                                    preferArabic = preferArabic,
                                    onOpenWebsite = onOpenInBrowser,
                                )
                            }
                        if (!dashboardState.actionMessage.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = semanticColors.syncContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(12.dp),
                                ) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = semanticColors.syncActive, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = dashboardState.actionMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = semanticColors.syncActive,
                                    )
                                }
                            }
                        }

                        when (selectedTab) {
                            ProviderDashboardTab.OVERVIEW -> ProviderOverviewSection(
                                tenant = tenant,
                                activeCountry = activeCountry,
                                preferArabic = preferArabic,
                                dashboardState = dashboardState,
                                productCount = merchantItems.size,
                                offerCount = offerCount,
                                categoryCount = categoryCount,
                                isTestingPos = tenantState.isTestingPos,
                                posTestResult = tenantState.posTestResult,
                                onTestPosConnection = {
                                    onTestPosConnection(tenant.posProvider, tenant.posEndpointUrl, tenant.posStoreId, "")
                                },
                                onSyncCatalog = onSyncCatalog,
                                onEditSetup = { showSetupEditor = true },
                                onInspectLivePosCatalog = {
                                    importDialogInitialSource = CatalogImportSource.POS_URL
                                    onInspectPosCatalog(tenant.posProvider, tenant.posEndpointUrl, tenant.posStoreId, "")
                                },
                                merchantItems = merchantItems,
                                groupDescriptions = mergedGroupDescriptions,
                            )

                            ProviderDashboardTab.PRODUCTS_OFFERS -> ProviderProductsOffersSection(
                                tenant = tenant,
                                activeCountry = activeCountry,
                                preferArabic = preferArabic,
                                merchantItems = merchantItems,
                                isSavingItem = dashboardState.isSavingItem,
                                onAddProductOrOffer = onAddProductOrOffer,
                                onToggleAvailability = onToggleProductAvailability,
                                onOpenBulkImport = {
                                    importDialogInitialSource = CatalogImportSource.PASTE_TEXT
                                },
                            )

                            ProviderDashboardTab.SALES_ORDERS -> ProviderSalesOrdersSection(
                                orders = dashboardState.orders,
                                activeCountry = activeCountry,
                                preferArabic = preferArabic,
                                onUpdateOrderStatus = onUpdateOrderStatus,
                                onIssueInvoiceForOrder = { order ->
                                    onIssueInvoiceFromOrder(order, handheldEnabled)
                                },
                            )

                            ProviderDashboardTab.FINANCIALS -> ProviderFinancialsSection(
                                ownerId = ownerId,
                                tenant = tenant,
                                activeCountry = activeCountry,
                                preferArabic = preferArabic,
                                dashboardState = dashboardState,
                                handheldEnabled = handheldEnabled,
                                businessLogoUrl = businessLogoUrl,
                                onHandheldChanged = { handheldEnabled = it },
                                onLogoUrlChanged = { businessLogoUrl = it },
                                onCreateDocument = onCreateFinancialDocument,
                                onOpenReceipt = { activeReceiptDoc = it },
                            )

                            ProviderDashboardTab.COMPLAINTS_RETURNS -> ProviderComplaintsSection(
                                complaints = dashboardState.complaints,
                                activeCountry = activeCountry,
                                preferArabic = preferArabic,
                                handheldEnabled = handheldEnabled,
                                onSaveTicket = onSaveComplaintReturn,
                            )

                            ProviderDashboardTab.SUBSCRIPTIONS -> ProviderSubscriptionsSection(
                                tenant = tenant,
                                activeCountry = activeCountry,
                                billingState = dashboardState.billingState,
                                preferArabic = preferArabic,
                                isSubmitting = dashboardState.isSubmittingSubscription,
                                subscriptionNotice = dashboardState.subscriptionNotice,
                                onClearNotice = onClearSubscriptionNotice,
                                onRefreshBilling = onRefreshBilling,
                                onConfirmPendingPayment = onConfirmPendingSubscriptionPayment,
                                onSubmitUpgrade = onSubmitUpgrade,
                                onSubmitDowngrade = onSubmitDowngrade,
                            )
                        }
                    }
                }
            }
        }
        }
    }

    if (showSetupEditor) {
        ProviderSetupEditorDialog(
            tenant = tenant,
            activeCountry = activeCountry,
            availableCountries = availableCountries,
            preferArabic = preferArabic,
            isSaving = dashboardState.isSavingTenantSetup,
            isTestingPos = tenantState.isTestingPos,
            posTestResult = tenantState.posTestResult,
            onTestPosConnection = onTestPosConnection,
            onSaveSetup = onSaveTenantSetup,
            onDismiss = { showSetupEditor = false },
            isInspectingPosCatalog = tenantState.isInspectingPosCatalog,
            onInspectPosCatalog = onInspectPosCatalog,
            onOpenLivePosReview = {
                importDialogInitialSource = CatalogImportSource.POS_URL
            },
        )
    }

    importDialogInitialSource?.let { initialSource ->
        CatalogImportReviewDialog(
            tenant = tenant,
            activeCountry = activeCountry,
            preferArabic = preferArabic,
            existingItems = merchantItems,
            initialSource = initialSource,
            livePosPreview = dashboardState.livePosCatalogPreview ?: tenantState.posCatalogPreview,
            isInspectingPosUrl = dashboardState.isInspectingPosCatalog || tenantState.isInspectingPosCatalog,
            isPublishingBatch = dashboardState.isPublishingCatalogBatch,
            onInspectPosUrl = onInspectPosCatalog,
            onConfirmPublish = { selectedCandidates, resolution ->
                onPublishImportedCatalog(selectedCandidates, resolution)
                importDialogInitialSource = null
                selectedTab = ProviderDashboardTab.PRODUCTS_OFFERS
            },
            onDismiss = { importDialogInitialSource = null },
        )
    }

    activeReceiptDoc?.let { doc ->
        ThermalReceiptDialog(
            doc = doc,
            tenant = tenant,
            businessLogoUrl = businessLogoUrl,
            decimals = activeCountry.currencyDecimals,
            preferArabic = preferArabic,
            onDismiss = { activeReceiptDoc = null },
        )
    }
}
