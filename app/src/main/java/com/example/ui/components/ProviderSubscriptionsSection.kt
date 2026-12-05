package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BillingCycle
import com.example.data.model.CountrySetting
import com.example.data.model.PlanTierId
import com.example.data.model.ProviderBillingState
import com.example.data.model.SubscriptionCalculator
import com.example.data.model.SubscriptionPaymentMethod
import com.example.data.model.TenantRecord
import com.example.data.model.formatCurrencyAmount
import com.example.ui.theme.LocalMudeefColors
import com.example.ui.util.ThermalReceiptUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProviderSubscriptionsSection(
    tenant: TenantRecord,
    activeCountry: CountrySetting,
    billingState: ProviderBillingState,
    preferArabic: Boolean,
    isSubmitting: Boolean,
    subscriptionNotice: Pair<Boolean, String>?,
    onClearNotice: () -> Unit,
    onRefreshBilling: () -> Unit,
    onConfirmPendingPayment: (SubscriptionPaymentMethod, String) -> Unit,
    onSubmitUpgrade: (PlanTierId, BillingCycle, SubscriptionPaymentMethod, String, Boolean) -> Unit,
    onSubmitDowngrade: (PlanTierId, BillingCycle) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val decimals = activeCountry.currencyDecimals.coerceIn(0, 3)
    val currency = activeCountry.currencyCode.ifBlank { "KWD" }
    val activeSub = billingState.activeSub
    val pendingSub = billingState.pendingSub
    val progress = billingState.progress
    val currentPlan = activeSub?.planTier ?: tenant.planTier
    val isCurrentlyActive = tenant.isActive && !tenant.status.equals("pending_payment", ignoreCase = true)

    var showUpgradeModal by remember { mutableStateOf(false) }
    var showDowngradeModal by remember { mutableStateOf(false) }
    var showHistoryModal by remember { mutableStateOf(false) }
    var walletExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("provider_subscriptions_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (subscriptionNotice != null) {
            val (ok, msg) = subscriptionNotice
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (ok) semanticColors.syncContainer else semanticColors.priorityHighContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subscription_notice_banner"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = if (ok) semanticColors.syncActive else semanticColors.priorityHigh,
                    )
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ok) semanticColors.syncActive else semanticColors.priorityHigh,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onClearNotice, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Pending Payment Alert Banner
        if (pendingSub != null || !isCurrentlyActive) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = semanticColors.priorityMediumContainer.copy(alpha = 0.28f),
                border = BorderStroke(1.5.dp, semanticColors.priorityMedium),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subscription_pending_alert_banner"),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.HourglassTop,
                            contentDescription = null,
                            tint = semanticColors.priorityMedium,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (preferArabic) {
                                    "اشتراك بانتظار السداد — المنشأة موقوفة مؤقتاً"
                                } else {
                                    "Payment Pending — Establishment Paused"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            val subInfo = if (pendingSub != null) {
                                "${pendingSub.contractRef} · ${formatCurrencyAmount(pendingSub.amount, decimals, pendingSub.currencyCode)} · " +
                                    SubscriptionCalculator.getPaymentMethodLabel(pendingSub.paymentMethod, activeCountry, preferArabic)
                            } else {
                                if (preferArabic) "يرجى إتمام السداد لتفعيل كامل الصلاحيات." else "Complete subscription payment to activate your store."
                            }
                            Text(
                                text = subInfo,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (pendingSub != null) {
                        Button(
                            onClick = {
                                val method = SubscriptionPaymentMethod.fromCode(pendingSub.paymentMethod)
                                onConfirmPendingPayment(method, pendingSub.paymentReference)
                            },
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("subscription_pay_pending_button"),
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Icon(Icons.Outlined.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (preferArabic) "سداد وتفعيل الاشتراك الآن" else "Pay & Activate Now",
                            )
                        }
                    }
                }
            }
        }

        // Countdown Ring + Summary Card
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, semanticColors.hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                val isCompact = maxWidth < 560.dp

                val ringColor = when {
                    pendingSub != null || !isCurrentlyActive -> semanticColors.priorityMedium
                    progress.percentRemaining <= 20 -> semanticColors.priorityHigh
                    else -> semanticColors.syncActive
                }
                val trackColor = semanticColors.hairline.copy(alpha = 0.5f)
                val sweepRatio = (progress.percentRemaining / 100f).coerceIn(0f, 1f)

                val countdownRing: @Composable () -> Unit = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(132.dp)
                                .testTag("subscription_countdown_ring"),
                        ) {
                            Canvas(modifier = Modifier.size(124.dp)) {
                                val strokePx = 12.dp.toPx()
                                val arcSize = Size(size.width - strokePx, size.height - strokePx)
                                val topLeft = Offset(strokePx / 2f, strokePx / 2f)
                                drawArc(
                                    color = trackColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                )
                                drawArc(
                                    color = ringColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f * sweepRatio,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${progress.percentRemaining}%",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = ringColor,
                                )
                                Text(
                                    text = "${progress.daysRemaining} / ${progress.totalDays} d",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        if (activeSub != null) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = semanticColors.syncContainer.copy(alpha = 0.45f),
                            ) {
                                Text(
                                    text = if (preferArabic) {
                                        "ينتهي: ${ThermalReceiptUtils.formatDateOnly(activeSub.endsAtMs)}"
                                    } else {
                                        "Ends: ${ThermalReceiptUtils.formatDateOnly(activeSub.endsAtMs)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semanticColors.syncActive,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }

                val metricsBlock: @Composable (Modifier) -> Unit = { mod ->
                    Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (preferArabic) "نظرة عامة على الاشتراك والمحفظة" else "Subscription & Wallet Overview",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            IconButton(onClick = onRefreshBilling, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Outlined.Refresh, contentDescription = if (preferArabic) "تحديث" else "Refresh")
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            SubMetricCard(
                                title = if (preferArabic) "الباقة الحالية" else "Current Plan",
                                value = currentPlan.label(preferArabic),
                                subtitle = currentPlan.highlights(preferArabic).firstOrNull().orEmpty(),
                                modifier = Modifier.weight(1f),
                            )
                            SubMetricCard(
                                title = if (preferArabic) "حالة التفعيل" else "Activation Status",
                                value = if (isCurrentlyActive) {
                                    if (preferArabic) "مفعّلة ✓" else "Active ✓"
                                } else {
                                    if (preferArabic) "موقوفة (بانتظار السداد)" else "Paused (Unpaid)"
                                },
                                subtitle = activeSub?.billingCycle?.label(preferArabic) ?: (if (preferArabic) "دورة قياسية" else "Standard Cycle"),
                                modifier = Modifier.weight(1f),
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            SubMetricCard(
                                title = if (preferArabic) "الإيراد المحصّل" else "Paid Revenue",
                                value = formatCurrencyAmount(activeSub?.recognizedRevenue ?: 0.0, decimals, currency),
                                subtitle = activeSub?.contractRef.orEmpty().ifBlank { "-" },
                                modifier = Modifier.weight(1f),
                            )
                            SubMetricCard(
                                title = if (preferArabic) "القيمة المتبقية النسبية" else "Prorated Remaining",
                                value = formatCurrencyAmount(progress.remainingProratedValue, decimals, currency),
                                subtitle = if (preferArabic) "${progress.daysRemaining} يوم متبقي" else "${progress.daysRemaining} days left",
                                modifier = Modifier.weight(1f),
                            )
                        }

                        // Action Buttons Row
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            val hasHigherPlan = PlanTierId.entries.any { it.rank > currentPlan.rank }
                            if (hasHigherPlan) {
                                Button(
                                    onClick = { showUpgradeModal = true },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("subscription_open_upgrade_button"),
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.TrendingUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (preferArabic) "ترقية الباقة" else "Upgrade Plan")
                                }
                            }
                            if (activeSub != null && activeSub.planTier != PlanTierId.BRONZE && activeSub.status == "active") {
                                OutlinedButton(
                                    onClick = { showDowngradeModal = true },
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = semanticColors.priorityMedium),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("subscription_open_downgrade_button"),
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.TrendingDown, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (preferArabic) "تخفيض وتسوية" else "Downgrade & Settle")
                                }
                            }
                            OutlinedButton(
                                onClick = { showHistoryModal = true },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("subscription_open_history_button"),
                            ) {
                                Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (preferArabic) "السجل والتصدير" else "History & Export")
                            }
                        }
                    }
                }

                if (isCompact) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        countdownRing()
                        metricsBlock(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        countdownRing()
                        metricsBlock(Modifier.weight(1f))
                    }
                }
            }
        }

        // Provider Wallet + Expandable Ledger
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, semanticColors.hairline),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("subscription_wallet_card"),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Surface(shape = RoundedCornerShape(12.dp), color = semanticColors.syncContainer) {
                            Icon(
                                Icons.Outlined.AccountBalanceWallet,
                                contentDescription = null,
                                tint = semanticColors.syncActive,
                                modifier = Modifier.padding(10.dp).size(22.dp),
                            )
                        }
                        Column {
                            Text(
                                text = if (preferArabic) "محفظة المنشأة وأرصدة التسوية" else "Provider Wallet & Settlement Credits",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = buildString {
                                    append(formatCurrencyAmount(billingState.walletBalance, decimals, currency))
                                    if (billingState.pendingWalletCredit > 0.0) {
                                        val pendingStr = formatCurrencyAmount(billingState.pendingWalletCredit, decimals, currency)
                                        append(if (preferArabic) " (+ $pendingStr معلق)" else " (+ $pendingStr pending)")
                                    }
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = semanticColors.syncActive,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { walletExpanded = !walletExpanded },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("wallet_ledger_toggle"),
                    ) {
                        Icon(if (walletExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (preferArabic) "الحركات (${billingState.walletTransactions.size})" else "Ledger (${billingState.walletTransactions.size})")
                    }
                }

                AnimatedVisibility(visible = walletExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HorizontalDivider(color = semanticColors.hairline)
                        if (billingState.walletTransactions.isEmpty()) {
                            Text(
                                text = if (preferArabic) "لا توجد حركات مسجلة في المحفظة بعد." else "No wallet ledger transactions recorded yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            billingState.walletTransactions.forEach { tx ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tx.notes.ifBlank { tx.txType }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                        Text("${tx.referenceNo} · ${tx.status} · ${ThermalReceiptUtils.formatDateOnly(tx.createdAtMs)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        text = "${if (tx.amount >= 0) "+" else ""}${formatCurrencyAmount(tx.amount, decimals, tx.currencyCode)}",
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = if (tx.amount >= 0) semanticColors.syncActive else semanticColors.priorityHigh,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Platform Billing Invoices & Adjustment Notes
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, semanticColors.hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = if (preferArabic) "فواتير وإشعارات رسوم المنصة (${billingState.platformDocs.size})" else "Platform Billing Invoices & Notes (${billingState.platformDocs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (billingState.platformDocs.isEmpty()) {
                    Text(
                        text = if (preferArabic) "لا توجد فواتير أو إشعارات اشتراك صادرة بعد." else "No subscription invoices or notes issued yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    billingState.platformDocs.forEach { doc ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, semanticColors.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${doc.docNumber} · ${doc.docType.label(preferArabic)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${doc.status} · ${ThermalReceiptUtils.formatDateOnly(doc.issuedAtMs)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = formatCurrencyAmount(doc.amount, decimals, doc.currencyCode),
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = semanticColors.syncActive,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showUpgradeModal) {
        UpgradeSubscriptionDialog(
            currentPlan = currentPlan,
            activeCountry = activeCountry,
            billingState = billingState,
            preferArabic = preferArabic,
            isSubmitting = isSubmitting,
            onDismiss = { showUpgradeModal = false },
            onSubmitUpgrade = onSubmitUpgrade,
        )
    }

    if (showDowngradeModal) {
        DowngradeSubscriptionDialog(
            activeCountry = activeCountry,
            billingState = billingState,
            preferArabic = preferArabic,
            isSubmitting = isSubmitting,
            onDismiss = { showDowngradeModal = false },
            onSubmitDowngrade = onSubmitDowngrade,
        )
    }

    if (showHistoryModal) {
        SubscriptionHistoryDialog(
            tenant = tenant,
            activeCountry = activeCountry,
            billingState = billingState,
            preferArabic = preferArabic,
            onDismiss = { showHistoryModal = false },
        )
    }
}

@Composable
private fun SubMetricCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, LocalMudeefColors.current.hairline),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
