package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SupportAgent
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.ComplaintTicketStatus
import com.example.data.model.ComplaintTicketType
import com.example.data.model.CountrySetting
import com.example.data.model.TenantComplaintReturn
import com.example.data.model.TenantOrderRow
import com.example.data.model.formatCurrencyAmount
import com.example.ui.theme.LocalMudeefColors
import com.example.ui.util.ThermalReceiptUtils
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProviderSalesOrdersSection(
    orders: List<TenantOrderRow>,
    activeCountry: CountrySetting,
    preferArabic: Boolean,
    onUpdateOrderStatus: (orderId: String, newStatus: String) -> Unit,
    onIssueInvoiceForOrder: (TenantOrderRow) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    var statusFilter by remember { mutableStateOf<String?>(null) }

    val filtered = remember(orders, statusFilter) {
        if (statusFilter == null) orders else orders.filter { it.status.equals(statusFilter, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("provider_sales_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                null to (if (preferArabic) "الكل (${orders.size})" else "All (${orders.size})"),
                "pending" to (if (preferArabic) "قيد المراجعة" else "Pending"),
                "preparing" to (if (preferArabic) "قيد التحضير" else "Preparing"),
                "delivered" to (if (preferArabic) "مكتمل" else "Delivered"),
                "returned" to (if (preferArabic) "مسترجع" else "Returned"),
            ).forEach { (code, label) ->
                FilterChip(
                    selected = statusFilter == code,
                    onClick = { statusFilter = code },
                    label = { Text(label) },
                )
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
                        Icons.Outlined.ShoppingBag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp),
                    )
                    Text(
                        text = if (preferArabic) {
                            "لا توجد طلبات مبيعات مطابقة حالياً."
                        } else {
                            "No matching sales orders found right now."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                filtered.forEach { order ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, semanticColors.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "#${order.trackingNumber}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = semanticColors.syncContainer,
                                    ) {
                                        Text(
                                            text = order.status,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = semanticColors.syncActive,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = formatCurrencyAmount(
                                        order.totalAmount,
                                        activeCountry.currencyDecimals,
                                        order.currencyCode.ifBlank { activeCountry.currencyCode },
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = semanticColors.syncActive,
                                )
                            }

                            Text(
                                text = "${order.customerName} · ${order.customerArea.ifBlank { order.customerAddress }} · ${order.paymentMethod}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { onUpdateOrderStatus(order.id, "preparing") },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                                ) {
                                    Text(if (preferArabic) "بدء التحضير" else "Prepare")
                                }
                                OutlinedButton(
                                    onClick = { onUpdateOrderStatus(order.id, "delivered") },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                                ) {
                                    Text(if (preferArabic) "تم التسليم" else "Delivered")
                                }
                                Button(
                                    onClick = { onIssueInvoiceForOrder(order) },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (preferArabic) "إصدار فاتورة وريسيت" else "Issue Invoice & Receipt")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProviderComplaintsSection(
    complaints: List<TenantComplaintReturn>,
    activeCountry: CountrySetting,
    preferArabic: Boolean,
    handheldEnabled: Boolean,
    onSaveTicket: (ticket: TenantComplaintReturn, issueCreditNote: Boolean, autoPrintPrompt: Boolean) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    var statusFilter by remember { mutableStateOf<ComplaintTicketStatus?>(null) }
    var editingTicket by remember { mutableStateOf<TenantComplaintReturn?>(null) }

    val filtered = remember(complaints, statusFilter) {
        if (statusFilter == null) complaints else complaints.filter { it.status == statusFilter }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val isCompact = maxWidth < 560.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("provider_complaints_section"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val chipsRow: @Composable (Modifier) -> Unit = { rowMod ->
                Row(
                    modifier = rowMod.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text(if (preferArabic) "الكل (${complaints.size})" else "All (${complaints.size})") },
                    )
                    ComplaintTicketStatus.entries.forEach { st ->
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = if (statusFilter == st) null else st },
                            label = { Text(st.label(preferArabic)) },
                        )
                    }
                }
            }

            val newTicketBtn: @Composable (Modifier) -> Unit = { btnMod ->
                Button(
                    onClick = {
                        val seq = 2001 + complaints.size
                        editingTicket = TenantComplaintReturn(
                            id = UUID.randomUUID().toString(),
                            ticketNumber = "RET-$seq",
                            type = ComplaintTicketType.RETURN,
                            currencyCode = activeCountry.currencyCode,
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = btnMod
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("complaints_new_ticket_button"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (preferArabic) "تسجيل شكوى / استرجاع" else "New Ticket / Return")
                }
            }

            if (isCompact) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    chipsRow(Modifier.fillMaxWidth())
                    newTicketBtn(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    chipsRow(Modifier.weight(1f))
                    Spacer(modifier = Modifier.width(8.dp))
                    newTicketBtn(Modifier)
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
                            Icons.Outlined.SupportAgent,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = if (preferArabic) {
                                "لا توجد شكاوى أو طلبات استرجاع مسجلة حالياً."
                            } else {
                                "No complaints or return requests logged yet."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    filtered.forEach { ticket ->
                        val statusColor = when (ticket.status) {
                            ComplaintTicketStatus.RESOLVED, ComplaintTicketStatus.REFUNDED -> semanticColors.syncActive
                            ComplaintTicketStatus.IN_PROGRESS -> semanticColors.priorityMedium
                            ComplaintTicketStatus.OPEN -> semanticColors.priorityHigh
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, semanticColors.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            val ticketInfoBlock: @Composable (Modifier) -> Unit = { colMod ->
                                Column(modifier = colMod, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = ticket.ticketNumber,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = statusColor.copy(alpha = 0.14f),
                                        ) {
                                            Text(
                                                text = "${ticket.type.label(preferArabic)} · ${ticket.status.label(preferArabic)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = statusColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${ticket.customerName.ifBlank { "-" }} · ${ticket.reason}",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    Text(
                                        text = ThermalReceiptUtils.formatTimestamp(ticket.createdAtMs) +
                                            (ticket.resolutionNotes.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            val manageButton: @Composable () -> Unit = {
                                OutlinedButton(
                                    onClick = { editingTicket = ticket },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                ) {
                                    Text(if (preferArabic) "إدارة / تسوية" else "Manage / Resolve")
                                }
                            }

                            if (isCompact) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    ticketInfoBlock(Modifier.fillMaxWidth())
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (ticket.refundAmount > 0.0) {
                                            Text(
                                                text = formatCurrencyAmount(
                                                    ticket.refundAmount,
                                                    activeCountry.currencyDecimals,
                                                    ticket.currencyCode,
                                                ),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                color = semanticColors.priorityHigh,
                                            )
                                        } else {
                                            Spacer(modifier = Modifier.width(1.dp))
                                        }
                                        manageButton()
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    ticketInfoBlock(Modifier.weight(1f))
                                    if (ticket.refundAmount > 0.0) {
                                        Text(
                                            text = formatCurrencyAmount(
                                                ticket.refundAmount,
                                                activeCountry.currencyDecimals,
                                                ticket.currencyCode,
                                            ),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            color = semanticColors.priorityHigh,
                                        )
                                    }
                                    manageButton()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingTicket?.let { ticket ->
        ComplaintResolutionDialog(
            initialTicket = ticket,
            currencyCode = activeCountry.currencyCode,
            preferArabic = preferArabic,
            handheldEnabled = handheldEnabled,
            onDismiss = { editingTicket = null },
            onSave = { updated, issueCreditNote ->
                onSaveTicket(updated, issueCreditNote, handheldEnabled)
                editingTicket = null
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComplaintResolutionDialog(
    initialTicket: TenantComplaintReturn,
    currencyCode: String,
    preferArabic: Boolean,
    handheldEnabled: Boolean,
    onDismiss: () -> Unit,
    onSave: (TenantComplaintReturn, Boolean) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    var type by remember { mutableStateOf(initialTicket.type) }
    var status by remember { mutableStateOf(initialTicket.status) }
    var customerName by remember { mutableStateOf(initialTicket.customerName) }
    var relatedDoc by remember { mutableStateOf(initialTicket.relatedDocNumber) }
    var reason by remember { mutableStateOf(initialTicket.reason) }
    var refundText by remember {
        mutableStateOf(if (initialTicket.refundAmount > 0.0) initialTicket.refundAmount.toString() else "")
    }
    var resolutionNotes by remember { mutableStateOf(initialTicket.resolutionNotes) }
    var issueCreditNote by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, semanticColors.hairline),
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth()
                .testTag("complaint_resolution_dialog"),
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
                        text = if (preferArabic) "إدارة التذكرة #${initialTicket.ticketNumber}" else "Manage Ticket #${initialTicket.ticketNumber}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = null)
                    }
                }
                HorizontalDivider(color = semanticColors.hairline)

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ComplaintTicketType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.label(preferArabic)) },
                        )
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ComplaintTicketStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.label(preferArabic)) },
                        )
                    }
                }

                OutlinedTextField(
                    value = customerName,
                    onValueChange = { customerName = it },
                    label = { Text(if (preferArabic) "اسم العميل" else "Customer Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = relatedDoc,
                        onValueChange = { relatedDoc = it },
                        label = { Text(if (preferArabic) "رقم الفاتورة / الطلب" else "Order / Invoice #") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = refundText,
                        onValueChange = { refundText = it },
                        label = { Text(if (preferArabic) "مبلغ الاسترجاع ($currencyCode)" else "Refund ($currencyCode)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(if (preferArabic) "سبب الشكوى / الاسترجاع *" else "Reason *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = resolutionNotes,
                    onValueChange = { resolutionNotes = it },
                    label = { Text(if (preferArabic) "إجراء المعالجة والحل" else "Resolution Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                val parsedRefund = refundText.trim().toDoubleOrNull() ?: 0.0
                if (parsedRefund > 0.0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Checkbox(checked = issueCreditNote, onCheckedChange = { issueCreditNote = it })
                        Text(
                            text = if (preferArabic) {
                                "إصدار إشعار دائن تلقائياً في الدفتر المالي" + if (handheldEnabled) " (مع ريسيت 58mm)" else ""
                            } else {
                                "Automatically issue Credit Note in Financials ledger"
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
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
                            onSave(
                                initialTicket.copy(
                                    type = type,
                                    status = if (issueCreditNote) ComplaintTicketStatus.REFUNDED else status,
                                    customerName = customerName.trim(),
                                    relatedDocNumber = relatedDoc.trim(),
                                    reason = reason.trim(),
                                    refundAmount = parsedRefund,
                                    resolutionNotes = resolutionNotes.trim(),
                                ),
                                issueCreditNote,
                            )
                        },
                        enabled = reason.isNotBlank(),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(if (preferArabic) "حفظ التحديث" else "Save Resolution")
                    }
                }
            }
        }
    }
}
