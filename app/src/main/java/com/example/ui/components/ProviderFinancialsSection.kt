package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.CountrySetting
import com.example.data.model.FinancialDocType
import com.example.data.model.FinancialDocumentDraft
import com.example.data.model.FinancialDocumentRow
import com.example.data.model.FinancialLedgerCalculator
import com.example.data.model.FinancialLineItem
import com.example.data.model.TenantRecord
import com.example.data.model.formatCurrencyAmount
import com.example.ui.ProviderDashboardUiState
import com.example.ui.theme.LocalMudeefColors
import com.example.ui.util.TenantDashboardPreferences
import com.example.ui.util.ThermalReceiptUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProviderFinancialsSection(
    ownerId: String,
    tenant: TenantRecord,
    activeCountry: CountrySetting,
    preferArabic: Boolean,
    dashboardState: ProviderDashboardUiState,
    handheldEnabled: Boolean,
    businessLogoUrl: String,
    onHandheldChanged: (Boolean) -> Unit,
    onLogoUrlChanged: (String) -> Unit,
    onCreateDocument: (FinancialDocumentDraft, Boolean) -> Unit,
    onOpenReceipt: (FinancialDocumentRow) -> Unit,
) {
    val context = LocalContext.current
    val semanticColors = LocalMudeefColors.current
    val currencyCode = activeCountry.currencyCode
    val decimals = activeCountry.currencyDecimals

    var docFilter by remember { mutableStateOf<FinancialDocType?>(null) }
    var searchTerm by remember { mutableStateOf("") }
    var showLogoConfig by remember { mutableStateOf(false) }
    var createModalType by remember { mutableStateOf<FinancialDocType?>(null) }

    val ledger = remember(dashboardState.financialDocs) {
        FinancialLedgerCalculator.buildLedgerWithRunningBalance(dashboardState.financialDocs)
    }
    val summary = remember(dashboardState.financialDocs) {
        FinancialLedgerCalculator.computeFinancialSummary(dashboardState.financialDocs)
    }
    val filteredLedger = remember(ledger, docFilter, searchTerm) {
        ledger.filter { entry ->
            val matchesType = docFilter == null || entry.doc.docType == docFilter
            val q = searchTerm.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                entry.doc.docNumber.lowercase().contains(q) ||
                entry.doc.customerName.lowercase().contains(q) ||
                entry.doc.relatedDocNumber.lowercase().contains(q) ||
                entry.doc.reason.lowercase().contains(q)
            matchesType && matchesQuery
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val isCompact = maxWidth < 560.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("provider_financials_section"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header + Handheld 58mm Print + Receipt Logo controls
            val headerTitleBlock: @Composable (Modifier) -> Unit = { colMod ->
                Column(modifier = colMod) {
                    Text(
                        text = if (preferArabic) {
                            "الماليات والفواتير والدفتر المحاسبي (الدائن والمدين)"
                        } else {
                            "Financials, Invoicing & Accounting Ledger (Debit / Credit)"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (preferArabic) {
                            "مرجع محاسبي للتسوية مع إشعارات الدائن والمدين وطباعة الهاندهيلد 58mm."
                        } else {
                            "Reconciliation ledger tracking revenues, refunds, Credit/Debit Notes & 58mm thermal printing."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val headerControlsRow: @Composable () -> Unit = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, semanticColors.hairline),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable {
                                val next = !handheldEnabled
                                TenantDashboardPreferences.setHandheldEnabled(context, ownerId, next)
                                onHandheldChanged(next)
                            }
                            .testTag("financials_handheld_toggle"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Checkbox(
                                checked = handheldEnabled,
                                onCheckedChange = { next ->
                                    TenantDashboardPreferences.setHandheldEnabled(context, ownerId, next)
                                    onHandheldChanged(next)
                                },
                            )
                            Icon(
                                Icons.Outlined.Print,
                                contentDescription = null,
                                tint = semanticColors.syncActive,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (preferArabic) "هاندهيلد 58mm" else "Handheld 58mm",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { showLogoConfig = !showLogoConfig },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("financials_logo_button"),
                    ) {
                        Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (preferArabic) "شعار الريسيت" else "Receipt Logo")
                    }
                }
            }

            if (isCompact) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    headerTitleBlock(Modifier.fillMaxWidth())
                    headerControlsRow()
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    headerTitleBlock(Modifier.weight(1f))
                    Spacer(modifier = Modifier.width(12.dp))
                    headerControlsRow()
                }
            }

            if (showLogoConfig) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = semanticColors.syncContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, semanticColors.syncActive.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = businessLogoUrl,
                            onValueChange = { url ->
                                TenantDashboardPreferences.setBusinessLogoUrl(context, ownerId, url)
                                onLogoUrlChanged(url)
                            },
                            label = { Text(if (preferArabic) "رابط شعار المنشأة (Logo URL)" else "Business Logo URL") },
                            placeholder = { Text("https://example.com/logo.png") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = semanticColors.syncActive,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (preferArabic) "يظهر أعلى شريط الطباعة الحراري 58mm" else "Displayed at the top of 58mm thermal receipts",
                                style = MaterialTheme.typography.labelSmall,
                                color = semanticColors.syncActive,
                            )
                        }
                    }
                }
            }

            if (dashboardState.financialsIsDemo) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = semanticColors.priorityMediumContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, semanticColors.priorityMedium.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (preferArabic) {
                            "عرض تجريبي لحركات الدفتر المحاسبي — يتم حفظ المستندات الجديدة محلياً وتلقائياً في جدول tenant_financial_documents عند توفره."
                        } else {
                            "Sample ledger view — newly issued documents sync to tenant_financial_documents when enabled on your workspace."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            // 4 KPI Summary Cards
            val countsValue = if (preferArabic) {
                "${summary.invoiceCount} فاتورة · ${summary.creditNoteCount} دائن · ${summary.debitNoteCount} مدين"
            } else {
                "${summary.invoiceCount} Inv · ${summary.creditNoteCount} CN · ${summary.debitNoteCount} DN"
            }
            if (isCompact) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FinancialKpiCard(
                            title = if (preferArabic) "إجمالي الإيرادات (دائن)" else "Total Revenue (Credit)",
                            value = "+${formatCurrencyAmount(summary.totalCredit, decimals, currencyCode)}",
                            icon = Icons.AutoMirrored.Outlined.TrendingUp,
                            accentColor = semanticColors.syncActive,
                            modifier = Modifier.weight(1f),
                        )
                        FinancialKpiCard(
                            title = if (preferArabic) "الاسترجاعات والتسويات (مدين)" else "Refunds & Debits",
                            value = "-${formatCurrencyAmount(summary.totalDebit, decimals, currencyCode)}",
                            icon = Icons.AutoMirrored.Outlined.TrendingDown,
                            accentColor = semanticColors.priorityHigh,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FinancialKpiCard(
                            title = if (preferArabic) "صافي الرصيد للتسوية" else "Net Reconciliation",
                            value = formatCurrencyAmount(summary.netBalance, decimals, currencyCode),
                            icon = Icons.Outlined.Balance,
                            accentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        FinancialKpiCard(
                            title = if (preferArabic) "الفواتير والإشعارات" else "Invoices & Notes",
                            value = countsValue,
                            icon = Icons.Outlined.Receipt,
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FinancialKpiCard(
                        title = if (preferArabic) "إجمالي الإيرادات (دائن)" else "Total Revenue (Credit)",
                        value = "+${formatCurrencyAmount(summary.totalCredit, decimals, currencyCode)}",
                        icon = Icons.AutoMirrored.Outlined.TrendingUp,
                        accentColor = semanticColors.syncActive,
                        modifier = Modifier.weight(1f),
                    )
                    FinancialKpiCard(
                        title = if (preferArabic) "الاسترجاعات والتسويات (مدين)" else "Refunds & Debits",
                        value = "-${formatCurrencyAmount(summary.totalDebit, decimals, currencyCode)}",
                        icon = Icons.AutoMirrored.Outlined.TrendingDown,
                        accentColor = semanticColors.priorityHigh,
                        modifier = Modifier.weight(1f),
                    )
                    FinancialKpiCard(
                        title = if (preferArabic) "صافي الرصيد للتسوية" else "Net Reconciliation",
                        value = formatCurrencyAmount(summary.netBalance, decimals, currencyCode),
                        icon = Icons.Outlined.Balance,
                        accentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    FinancialKpiCard(
                        title = if (preferArabic) "الفواتير والإشعارات" else "Invoices & Notes",
                        value = countsValue,
                        icon = Icons.Outlined.Receipt,
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Action Buttons Row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Button(
                    onClick = { createModalType = FinancialDocType.INVOICE },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("financials_new_invoice_btn"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (preferArabic) "فاتورة مبيعات" else "New Invoice")
                }

                OutlinedButton(
                    onClick = { createModalType = FinancialDocType.CREDIT_NOTE },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("financials_new_credit_note_btn"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (preferArabic) "إشعار دائن (استرجاع)" else "Credit Note (Refund)")
                }

                OutlinedButton(
                    onClick = { createModalType = FinancialDocType.DEBIT_NOTE },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("financials_new_debit_note_btn"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (preferArabic) "إشعار مدين" else "Debit Note")
                }

                OutlinedButton(
                    onClick = {
                        ThermalReceiptUtils.exportLedgerCsvAndShare(
                            context = context,
                            tenant = tenant,
                            ledger = filteredLedger,
                            currencyCode = currencyCode,
                            decimals = decimals,
                            preferArabic = preferArabic,
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("financials_export_btn"),
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (preferArabic) "تصدير Excel (CSV)" else "Export Excel (CSV)")
                }
            }

            // Search & Filter Row
            val filterChipsRow: @Composable () -> Unit = {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = docFilter == null,
                        onClick = { docFilter = null },
                        label = { Text(if (preferArabic) "الكل" else "All") },
                    )
                    FinancialDocType.entries.forEach { t ->
                        FilterChip(
                            selected = docFilter == t,
                            onClick = { docFilter = if (docFilter == t) null else t },
                            label = { Text(t.label(preferArabic)) },
                        )
                    }
                }
            }

            if (isCompact) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchTerm,
                        onValueChange = { searchTerm = it },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        placeholder = {
                            Text(if (preferArabic) "بحث برقم الفاتورة أو العميل..." else "Search doc # or customer...")
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("financials_search_input"),
                    )
                    filterChipsRow()
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = searchTerm,
                        onValueChange = { searchTerm = it },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        placeholder = {
                            Text(if (preferArabic) "بحث برقم الفاتورة أو العميل..." else "Search doc # or customer...")
                        },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("financials_search_input"),
                    )
                    filterChipsRow()
                }
            }

            // Ledger Entries List
            if (filteredLedger.isEmpty()) {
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
                            Icons.Outlined.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = if (preferArabic) "لا توجد حركات مالية مطابقة." else "No matching financial documents.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filteredLedger.forEach { entry ->
                        val doc = entry.doc
                        val badgeColor = when (doc.docType) {
                            FinancialDocType.CREDIT_NOTE -> semanticColors.priorityHigh
                            FinancialDocType.DEBIT_NOTE -> semanticColors.priorityMedium
                            else -> semanticColors.syncActive
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, semanticColors.hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ledger_row_${doc.docNumber}"),
                        ) {
                            val docInfoBlock: @Composable (Modifier) -> Unit = { colMod ->
                                Column(modifier = colMod) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = doc.docNumber,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = badgeColor.copy(alpha = 0.14f),
                                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)),
                                        ) {
                                            Text(
                                                text = doc.docType.label(preferArabic),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = badgeColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = doc.customerName.ifBlank { "-" } +
                                            (doc.relatedDocNumber.takeIf { it.isNotBlank() }?.let { " · Ref: $it" }.orEmpty()),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    if (doc.reason.isNotBlank()) {
                                        Text(
                                            text = doc.reason,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            val deltaText = if (entry.creditAmount > 0.0) {
                                "+${formatCurrencyAmount(entry.creditAmount, decimals, doc.currencyCode)}"
                            } else {
                                "-${formatCurrencyAmount(entry.debitAmount, decimals, doc.currencyCode)}"
                            }
                            val amountBlock: @Composable (Modifier, Alignment.Horizontal) -> Unit = { colMod, align ->
                                Column(
                                    horizontalAlignment = align,
                                    modifier = colMod,
                                ) {
                                    Text(
                                        text = deltaText,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = if (entry.creditAmount > 0.0) semanticColors.syncActive else semanticColors.priorityHigh,
                                    )
                                    Text(
                                        text = (if (preferArabic) "الرصيد: " else "Bal: ") +
                                            formatCurrencyAmount(entry.runningBalance, decimals, currencyCode),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            val printBtn: @Composable () -> Unit = {
                                OutlinedButton(
                                    onClick = { onOpenReceipt(doc) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("ledger_print_${doc.docNumber}"),
                                ) {
                                    Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (preferArabic) "طباعة / إيميل" else "Print / Email")
                                }
                            }

                            if (isCompact) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    docInfoBlock(Modifier.fillMaxWidth())
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        amountBlock(Modifier.weight(1f), Alignment.Start)
                                        printBtn()
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    docInfoBlock(Modifier.weight(1.3f))
                                    amountBlock(Modifier.weight(0.9f), Alignment.End)
                                    printBtn()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    createModalType?.let { type ->
        CreateFinancialDocumentDialog(
            docType = type,
            countryCode = tenant.countryCode,
            currencyCode = currencyCode,
            decimals = decimals,
            preferArabic = preferArabic,
            handheldEnabled = handheldEnabled,
            isSaving = dashboardState.isSavingDoc,
            onDismiss = { createModalType = null },
            onSubmit = { draft ->
                onCreateDocument(draft, handheldEnabled)
                createModalType = null
            },
        )
    }
}

@Composable
private fun FinancialKpiCard(
    title: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, LocalMudeefColors.current.hairline),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CreateFinancialDocumentDialog(
    docType: FinancialDocType,
    countryCode: String,
    currencyCode: String,
    decimals: Int,
    preferArabic: Boolean,
    handheldEnabled: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (FinancialDocumentDraft) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    var customerName by remember { mutableStateOf("") }
    var customerEmail by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var relatedDocNumber by remember { mutableStateOf("") }
    var paymentMethod by remember {
        mutableStateOf(
            when (countryCode.uppercase()) {
                "EG" -> "InstaPay"
                "SA" -> "Mada"
                else -> "KNET"
            },
        )
    }
    var itemName by remember {
        mutableStateOf(
            when (docType) {
                FinancialDocType.CREDIT_NOTE -> if (preferArabic) "استرجاع صنف / مبلغ" else "Refunded Item / Amount"
                FinancialDocType.DEBIT_NOTE -> if (preferArabic) "تسوية / رسوم إضافية" else "Debit Adjustment / Fee"
                else -> if (preferArabic) "طلب مبيعات" else "Sales Order"
            },
        )
    }
    var itemQty by remember { mutableStateOf("1") }
    var itemPrice by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, semanticColors.hairline),
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth()
                .testTag("create_financial_doc_dialog"),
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
                        text = if (preferArabic) "إصدار ${docType.labelAr}" else "Issue ${docType.labelEn}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = if (preferArabic) "إغلاق" else "Close")
                    }
                }
                HorizontalDivider(color = semanticColors.hairline)

                OutlinedTextField(
                    value = customerName,
                    onValueChange = { customerName = it; error = null },
                    label = { Text(if (preferArabic) "اسم العميل *" else "Customer Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customerEmail,
                        onValueChange = { customerEmail = it },
                        label = { Text(if (preferArabic) "البريد الإلكتروني" else "Email") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = customerPhone,
                        onValueChange = { customerPhone = it },
                        label = { Text(if (preferArabic) "الجوال" else "Phone") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (docType == FinancialDocType.CREDIT_NOTE || docType == FinancialDocType.DEBIT_NOTE) {
                    OutlinedTextField(
                        value = relatedDocNumber,
                        onValueChange = { relatedDocNumber = it },
                        label = { Text(if (preferArabic) "رقم الفاتورة المرجعية" else "Related Invoice #") },
                        placeholder = { Text("INV-2026-1001") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = itemName,
                    onValueChange = { itemName = it },
                    label = { Text(if (preferArabic) "البند / الوصف" else "Item / Description") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = itemQty,
                        onValueChange = { itemQty = it },
                        label = { Text(if (preferArabic) "الكمية" else "Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.7f),
                    )
                    OutlinedTextField(
                        value = itemPrice,
                        onValueChange = { itemPrice = it; error = null },
                        label = { Text(if (preferArabic) "السعر ($currencyCode)" else "Unit Price ($currencyCode)") },
                        placeholder = { Text("0.${"0".repeat(decimals)}") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1.3f),
                    )
                    OutlinedTextField(
                        value = paymentMethod,
                        onValueChange = { paymentMethod = it },
                        label = { Text(if (preferArabic) "الدفع" else "Pay") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(if (preferArabic) "السبب / ملاحظات التسوية" else "Reason / Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = semanticColors.priorityHigh)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(if (preferArabic) "إلغاء" else "Cancel")
                    }
                    Button(
                        onClick = {
                            val qty = (itemQty.toIntOrNull() ?: 1).coerceAtLeast(1)
                            val price = itemPrice.trim().toDoubleOrNull() ?: 0.0
                            if (price <= 0.0) {
                                error = if (preferArabic) "أدخل مبلغاً صحيحاً أكبر من 0" else "Enter a valid amount > 0"
                                return@Button
                            }
                            onSubmit(
                                FinancialDocumentDraft(
                                    docType = docType,
                                    relatedDocNumber = relatedDocNumber,
                                    countryCode = countryCode,
                                    currencyCode = currencyCode,
                                    customerName = customerName.ifBlank { if (preferArabic) "عميل نقدي" else "Walk-in Customer" },
                                    customerEmail = customerEmail,
                                    customerPhone = customerPhone,
                                    paymentMethod = paymentMethod,
                                    items = listOf(FinancialLineItem(name = itemName.ifBlank { "Item" }, qty = qty, unitPrice = price, total = qty * price)),
                                    reason = reason,
                                ),
                            )
                        },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("create_financial_doc_submit"),
                    ) {
                        Text(
                            if (handheldEnabled) {
                                if (preferArabic) "حفظ وفتح ريسيت 58mm" else "Save & Open 58mm"
                            } else {
                                if (preferArabic) "حفظ المستند" else "Save Document"
                            },
                        )
                    }
                }
            }
        }
    }
}
