package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.Power
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.CatalogItem
import com.example.data.model.CatalogType
import com.example.data.model.CountrySetting
import com.example.data.model.FinancialLedgerCalculator
import com.example.data.model.PosConnectionTestResult
import com.example.data.model.PosProviderCatalog
import com.example.data.model.TenantProductDraft
import com.example.data.model.TenantRecord
import com.example.data.model.formatCurrencyAmount
import com.example.ui.ProviderDashboardUiState
import com.example.ui.theme.LocalMudeefColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProviderOverviewSection(
    tenant: TenantRecord,
    activeCountry: CountrySetting,
    preferArabic: Boolean,
    dashboardState: ProviderDashboardUiState,
    productCount: Int,
    offerCount: Int,
    isTestingPos: Boolean,
    posTestResult: PosConnectionTestResult?,
    onTestPosConnection: () -> Unit,
    onSyncCatalog: () -> Unit,
    onEditSetup: () -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val posMeta = remember(tenant.posProvider) { PosProviderCatalog.getMeta(tenant.posProvider) }
    val summary = remember(dashboardState.financialDocs) {
        FinancialLedgerCalculator.computeFinancialSummary(dashboardState.financialDocs)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val isCompact = maxWidth < 560.dp
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("provider_overview_section"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Quick KPI Grid
            if (isCompact) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OverviewStatTile(
                            label = if (preferArabic) "صافي المبيعات" else "Net Revenue",
                            value = formatCurrencyAmount(summary.netBalance, activeCountry.currencyDecimals, activeCountry.currencyCode),
                            modifier = Modifier.weight(1f),
                        )
                        OverviewStatTile(
                            label = if (preferArabic) "المنتجات / العروض" else "Products / Offers",
                            value = "$productCount / $offerCount",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OverviewStatTile(
                            label = if (preferArabic) "الطلبات الواردة" else "Orders",
                            value = dashboardState.orders.size.toString(),
                            modifier = Modifier.weight(1f),
                        )
                        OverviewStatTile(
                            label = if (preferArabic) "شكاوى ومرتجعات" else "Tickets",
                            value = dashboardState.complaints.size.toString(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OverviewStatTile(
                        label = if (preferArabic) "صافي المبيعات" else "Net Revenue",
                        value = formatCurrencyAmount(summary.netBalance, activeCountry.currencyDecimals, activeCountry.currencyCode),
                        modifier = Modifier.weight(1f),
                    )
                    OverviewStatTile(
                        label = if (preferArabic) "المنتجات / العروض" else "Products / Offers",
                        value = "$productCount / $offerCount",
                        modifier = Modifier.weight(1f),
                    )
                    OverviewStatTile(
                        label = if (preferArabic) "الطلبات الواردة" else "Orders",
                        value = dashboardState.orders.size.toString(),
                        modifier = Modifier.weight(1f),
                    )
                    OverviewStatTile(
                        label = if (preferArabic) "شكاوى ومرتجعات" else "Tickets",
                        value = dashboardState.complaints.size.toString(),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Cashier & POS Terminal Control Card
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, semanticColors.hairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("provider_cashier_pos_card"),
            ) {
                Column(
                    modifier = Modifier.padding(if (isCompact) 14.dp else 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.widthIn(min = 220.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = semanticColors.syncContainer,
                            ) {
                                Icon(
                                    Icons.Outlined.PointOfSale,
                                    contentDescription = null,
                                    tint = semanticColors.syncActive,
                                    modifier = Modifier
                                        .padding(10.dp)
                                        .size(22.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = if (preferArabic) "مراقبة الكاشير ونقطة البيع (POS)" else "Cashier & POS Terminal Monitor",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "${posMeta.label(preferArabic)} · ${tenant.posEndpointUrl}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = semanticColors.syncContainer,
                        ) {
                            Text(
                                text = if (preferArabic) "مربوط ومفعّل ✓" else "Connected ✓",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = semanticColors.syncActive,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }

                    HorizontalDivider(color = semanticColors.hairline)

                    if (isCompact) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TerminalInfoBadge(
                                    title = posMeta.branchIdLabel(preferArabic),
                                    value = tenant.posStoreId.ifBlank { if (preferArabic) "الفرع الرئيسي" else "Main Terminal" },
                                    modifier = Modifier.weight(1f),
                                )
                                TerminalInfoBadge(
                                    title = if (preferArabic) "السجل التجاري" else "Commercial Reg",
                                    value = tenant.commercialRegistration.ifBlank { "-" },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TerminalInfoBadge(
                                    title = if (preferArabic) "بوابة الدفع" else "Payment Gateway",
                                    value = "${activeCountry.resolvedPaymentGatewayLabel(preferArabic)} (${tenant.paymentMerchantId.ifBlank { "-" }})",
                                    modifier = Modifier.weight(1f),
                                )
                                TerminalInfoBadge(
                                    title = if (preferArabic) "مفتاح POS" else "POS API Key",
                                    value = tenant.posApiKeyMasked.ifBlank { if (preferArabic) "مهيأ" else "Configured" },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            TerminalInfoBadge(
                                title = posMeta.branchIdLabel(preferArabic),
                                value = tenant.posStoreId.ifBlank { if (preferArabic) "الفرع الرئيسي" else "Main Terminal" },
                                modifier = Modifier.weight(1f),
                            )
                            TerminalInfoBadge(
                                title = if (preferArabic) "السجل التجاري" else "Commercial Reg",
                                value = tenant.commercialRegistration.ifBlank { "-" },
                                modifier = Modifier.weight(1f),
                            )
                            TerminalInfoBadge(
                                title = if (preferArabic) "بوابة الدفع" else "Payment Gateway",
                                value = "${activeCountry.resolvedPaymentGatewayLabel(preferArabic)} (${tenant.paymentMerchantId.ifBlank { "-" }})",
                                modifier = Modifier.weight(1f),
                            )
                            TerminalInfoBadge(
                                title = if (preferArabic) "مفتاح POS" else "POS API Key",
                                value = tenant.posApiKeyMasked.ifBlank { if (preferArabic) "مهيأ" else "Configured" },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CapabilityChip(if (preferArabic) "قراءة المنتجات" else "Read Products", tenant.allowReadProducts)
                    CapabilityChip(if (preferArabic) "قراءة التصنيفات" else "Read Categories", tenant.allowReadCategories)
                    CapabilityChip(if (preferArabic) "قراءة العروض" else "Read Offers", tenant.allowReadOffers)
                    CapabilityChip(if (preferArabic) "استلام الطلبات" else "Receive Orders", tenant.capReceiveOrders)
                    CapabilityChip(if (preferArabic) "معالجة المرتجعات" else "Handle Returns", tenant.capHandleReturns)
                    CapabilityChip(if (preferArabic) "حل الشكاوى" else "Resolve Complaints", tenant.capResolveComplaints)
                }

                if (posTestResult != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (posTestResult.ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = if (posTestResult.ok) semanticColors.syncActive else semanticColors.priorityHigh,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = posTestResult.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (posTestResult.ok) semanticColors.syncActive else semanticColors.priorityHigh,
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onSyncCatalog,
                        enabled = !dashboardState.isSyncingCatalog,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("dashboard_sync_catalog_button"),
                    ) {
                        if (dashboardState.isSyncingCatalog) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (dashboardState.isSyncingCatalog) {
                                if (preferArabic) "جاري مزامنة الكتالوج..." else "Syncing Catalog..."
                            } else {
                                if (preferArabic) "مزامنة المنتجات والعروض" else "Sync Products & Offers"
                            },
                        )
                    }

                    OutlinedButton(
                        onClick = onTestPosConnection,
                        enabled = !isTestingPos,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("dashboard_test_pos_button"),
                    ) {
                        Icon(Icons.Outlined.Power, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (preferArabic) "اختبار اتصال الكاشير" else "Test Cashier POS")
                    }

                    OutlinedButton(
                        onClick = onEditSetup,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("dashboard_edit_setup_button"),
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (preferArabic) "تهيئة بيانات المنشأة والربط" else "Edit POS & Entity Setup")
                    }
                }
            }
        }
        }
    }
}

@Composable
internal fun ProviderProductsOffersSection(
    tenant: TenantRecord,
    activeCountry: CountrySetting,
    preferArabic: Boolean,
    merchantItems: List<CatalogItem>,
    isSavingItem: Boolean,
    onAddProductOrOffer: (TenantProductDraft) -> Unit,
    onToggleAvailability: (CatalogItem, Boolean) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    var search by remember { mutableStateOf("") }
    var offersOnly by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(merchantItems, search, offersOnly) {
        val q = search.trim().lowercase()
        merchantItems.filter { item ->
            val matchesOffer = !offersOnly || item.hasDiscount
            val matchesSearch = q.isEmpty() ||
                item.name.lowercase().contains(q) ||
                item.nameAr.lowercase().contains(q) ||
                item.category.lowercase().contains(q)
            matchesOffer && matchesSearch
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val isCompact = maxWidth < 560.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("provider_products_section"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isCompact) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text(if (preferArabic) "بحث في منتجات وعروض المنشأة..." else "Search products & offers...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { offersOnly = !offersOnly },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Icon(Icons.Outlined.LocalOffer, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (offersOnly) (if (preferArabic) "العروض ✓" else "Offers ✓") else (if (preferArabic) "العروض" else "Offers"),
                                maxLines = 1,
                            )
                        }
                        Button(
                            onClick = { showAddDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("dashboard_add_product_button"),
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (preferArabic) "منتج / عرض جديد" else "Add Item", maxLines = 1)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text(if (preferArabic) "بحث في منتجات وعروض المنشأة..." else "Search products & offers...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = { offersOnly = !offersOnly },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 52.dp),
                    ) {
                        Icon(Icons.Outlined.LocalOffer, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (offersOnly) (if (preferArabic) "العروض فقط ✓" else "Offers Only ✓") else (if (preferArabic) "العروض" else "Offers"))
                    }
                    Button(
                        onClick = { showAddDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("dashboard_add_product_button"),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (preferArabic) "منتج / عرض جديد" else "Add Product / Offer")
                    }
                }
            }

            if (filtered.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, semanticColors.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(28.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Inventory2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = if (preferArabic) {
                                "لا توجد منتجات أو عروض مضافة لـ ${tenant.businessName} بعد. اضغط \"منتج / عرض جديد\" للإضافة."
                            } else {
                                "No products or offers found for ${tenant.businessName} yet. Tap \"Add Product / Offer\" to publish."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filtered.forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, semanticColors.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            val titleBlock: @Composable (Modifier) -> Unit = { colMod ->
                                Column(modifier = colMod) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = item.displayName(preferArabic),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (item.hasDiscount) {
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = semanticColors.priorityHighContainer,
                                            ) {
                                                Text(
                                                    text = if (preferArabic) "عرض خاص" else "OFFER",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = semanticColors.priorityHigh,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "${item.category.ifBlank { item.type.code }} · ${item.description}".trimEnd(' ', '·'),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            val priceBlock: @Composable (Alignment.Horizontal) -> Unit = { align ->
                                Column(horizontalAlignment = align) {
                                    val effective = item.effectivePrice ?: 0.0
                                    Text(
                                        text = formatCurrencyAmount(effective, activeCountry.currencyDecimals, item.currency),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = semanticColors.syncActive,
                                    )
                                    if (item.hasDiscount && item.price != null) {
                                        Text(
                                            text = formatCurrencyAmount(item.price, activeCountry.currencyDecimals, item.currency),
                                            style = MaterialTheme.typography.labelSmall,
                                            textDecoration = TextDecoration.LineThrough,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            val switchRow: @Composable () -> Unit = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (item.isAvailable) {
                                            if (preferArabic) "متاح" else "Active"
                                        } else {
                                            if (preferArabic) "مخفي" else "Paused"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.isAvailable) semanticColors.syncActive else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Switch(
                                        checked = item.isAvailable,
                                        onCheckedChange = { onToggleAvailability(item, it) },
                                    )
                                }
                            }

                            if (isCompact) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    titleBlock(Modifier.fillMaxWidth())
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        priceBlock(Alignment.Start)
                                        switchRow()
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    titleBlock(Modifier.weight(1f))
                                    priceBlock(Alignment.End)
                                    switchRow()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        CreateProductOfferDialog(
            currencyCode = activeCountry.currencyCode,
            preferArabic = preferArabic,
            isSaving = isSavingItem,
            onDismiss = { showAddDialog = false },
            onSubmit = { draft ->
                onAddProductOrOffer(draft)
                showAddDialog = false
            },
        )
    }
}

@Composable
private fun CreateProductOfferDialog(
    currencyCode: String,
    preferArabic: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (TenantProductDraft) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    var nameAr by remember { mutableStateOf("") }
    var nameEn by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var offerPriceText by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var isService by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, semanticColors.hairline),
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .testTag("create_product_offer_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (preferArabic) "إضافة منتج أو عرض ترويجي" else "Add Product or Offer",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = null)
                    }
                }
                HorizontalDivider(color = semanticColors.hairline)

                OutlinedTextField(
                    value = nameAr,
                    onValueChange = { nameAr = it },
                    label = { Text(if (preferArabic) "الاسم بالعربية *" else "Arabic Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = nameEn,
                    onValueChange = { nameEn = it },
                    label = { Text(if (preferArabic) "الاسم بالإنجليزية" else "English Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text(if (preferArabic) "التصنيف (مثال: مشويات / عروض)" else "Category") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text(if (preferArabic) "السعر ($currencyCode) *" else "Price ($currencyCode) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = offerPriceText,
                        onValueChange = { offerPriceText = it },
                        label = { Text(if (preferArabic) "سعر العرض (اختياري)" else "Offer Price (Optional)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(if (preferArabic) "وصف مختصر" else "Description") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (preferArabic) "تصنيف كخدمة بدلاً من منتج" else "List as a Service instead of Product",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Switch(checked = isService, onCheckedChange = { isService = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                        Text(if (preferArabic) "إلغاء" else "Cancel")
                    }
                    Button(
                        onClick = {
                            val price = priceText.trim().toDoubleOrNull() ?: return@Button
                            onSubmit(
                                TenantProductDraft(
                                    nameAr = nameAr.trim(),
                                    nameEn = nameEn.trim(),
                                    category = category.trim(),
                                    price = price,
                                    discountedPrice = offerPriceText.trim().toDoubleOrNull(),
                                    description = description.trim(),
                                    isService = isService,
                                ),
                            )
                        },
                        enabled = !isSaving && (nameAr.isNotBlank() || nameEn.isNotBlank()) && (priceText.toDoubleOrNull() ?: 0.0) > 0.0,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(if (preferArabic) "نشر المنتج / العرض" else "Publish Item")
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewStatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, LocalMudeefColors.current.hairline),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun TerminalInfoBadge(title: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, LocalMudeefColors.current.hairline),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CapabilityChip(label: String, enabled: Boolean) {
    val semanticColors = LocalMudeefColors.current
    Surface(
        shape = RoundedCornerShape(50),
        color = if (enabled) semanticColors.syncContainer else MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, if (enabled) semanticColors.syncActive.copy(alpha = 0.45f) else semanticColors.hairline),
    ) {
        Text(
            text = (if (enabled) "✓ " else "— ") + label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) semanticColors.syncActive else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}
