package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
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
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UpgradeSubscriptionDialog(
    currentPlan: PlanTierId,
    activeCountry: CountrySetting,
    billingState: ProviderBillingState,
    preferArabic: Boolean,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmitUpgrade: (PlanTierId, BillingCycle, SubscriptionPaymentMethod, String, Boolean) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val higherPlans = remember(currentPlan) { PlanTierId.entries.filter { it.rank > currentPlan.rank } }
    if (higherPlans.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    var targetPlan by remember(higherPlans) { mutableStateOf(higherPlans.first()) }
    var billingCycle by remember { mutableStateOf(BillingCycle.MONTHLY) }
    val paymentMethods = remember(activeCountry) {
        SubscriptionCalculator.getSubscriptionPaymentMethodsForCountry(activeCountry)
    }
    var paymentMethod by remember { mutableStateOf(SubscriptionPaymentMethod.PAYMENT_LINK) }
    var paymentRef by remember { mutableStateOf("") }
    var applyWallet by remember(billingState.walletBalance) { mutableStateOf(billingState.walletBalance > 0.0) }

    LaunchedEffect(paymentMethods) {
        if (paymentMethods.none { it.id == paymentMethod }) {
            paymentMethod = SubscriptionPaymentMethod.PAYMENT_LINK
        }
    }

    val quote = remember(activeCountry, targetPlan, billingCycle, billingState.activeSub, billingState.openPlatformNotes) {
        SubscriptionCalculator.computeUpgradeQuote(
            country = activeCountry,
            targetPlan = targetPlan,
            billingCycle = billingCycle,
            activeSub = billingState.activeSub,
            openPlatformNotes = billingState.openPlatformNotes,
        )
    }
    val walletUsed = remember(applyWallet, billingState.walletBalance, quote.netPayable) {
        if (applyWallet && billingState.walletBalance > 0.0) {
            SubscriptionCalculator.roundDecimals(min(billingState.walletBalance, quote.netPayable), quote.decimals)
        } else {
            0.0
        }
    }
    val netAfterWallet = remember(quote.netPayable, walletUsed, quote.decimals) {
        SubscriptionCalculator.roundDecimals(max(0.0, quote.netPayable - walletUsed), quote.decimals)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, semanticColors.hairline),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .testTag("subscription_upgrade_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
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
                        Icon(Icons.AutoMirrored.Outlined.TrendingUp, contentDescription = null, tint = semanticColors.syncActive)
                        Text(
                            text = if (preferArabic) "ترقية باقة الاشتراك" else "Upgrade Subscription Plan",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = null)
                    }
                }
                HorizontalDivider(color = semanticColors.hairline)

                Text(
                    text = if (preferArabic) "اختر الباقة المستهدفة:" else "Select Target Plan:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    higherPlans.forEach { tier ->
                        val selected = targetPlan == tier
                        val monthly = SubscriptionCalculator.getPlanMonthlyPrice(activeCountry, tier)
                        Surface(
                            onClick = { targetPlan = tier },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) semanticColors.syncContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.background,
                            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) semanticColors.syncActive else semanticColors.hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("upgrade_plan_option_${tier.code}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(tier.label(preferArabic), fontWeight = FontWeight.Bold)
                                Text(
                                    text = formatCurrencyAmount(monthly, quote.decimals, quote.currencyCode) + if (preferArabic) "/شهر" else "/mo",
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                Text(
                    text = if (preferArabic) "دورة الفوترة:" else "Billing Cycle:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BillingCycle.entries.forEach { c ->
                        val sel = billingCycle == c
                        Surface(
                            onClick = { billingCycle = c },
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else semanticColors.hairline),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(
                                    text = c.label(preferArabic),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                if (billingState.walletBalance > 0.0) {
                    Surface(
                        onClick = { applyWallet = !applyWallet },
                        shape = RoundedCornerShape(12.dp),
                        color = semanticColors.syncContainer.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, semanticColors.syncActive.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("upgrade_apply_wallet_toggle"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Checkbox(checked = applyWallet, onCheckedChange = { applyWallet = it })
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (preferArabic) "خصم من رصيد محفظة المنشأة" else "Apply Provider Wallet Balance",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = if (preferArabic) {
                                        "المتاح: ${formatCurrencyAmount(billingState.walletBalance, quote.decimals, quote.currencyCode)}"
                                    } else {
                                        "Available: ${formatCurrencyAmount(billingState.walletBalance, quote.decimals, quote.currencyCode)}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semanticColors.syncActive,
                                )
                            }
                        }
                    }
                }

                // Quote Summary
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, semanticColors.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        QuoteLineRow(
                            label = if (preferArabic) "قيمة الباقة الجديدة (شامل الضريبة)" else "New Plan Gross (incl. VAT)",
                            value = formatCurrencyAmount(quote.grossWithVat, quote.decimals, quote.currencyCode),
                        )
                        if (quote.proratedCurrentCredit > 0.0) {
                            QuoteLineRow(
                                label = if (preferArabic) "خصم رصيد الأيام المتبقية" else "Prorated Remaining Credit",
                                value = "-${formatCurrencyAmount(quote.proratedCurrentCredit, quote.decimals, quote.currencyCode)}",
                            )
                        }
                        if (quote.ledgerNoteDeduction > 0.0) {
                            QuoteLineRow(
                                label = if (preferArabic) "تسوية إشعارات مالية مفتوحة" else "Open Settlement Notes",
                                value = "-${formatCurrencyAmount(quote.ledgerNoteDeduction, quote.decimals, quote.currencyCode)}",
                            )
                        }
                        if (walletUsed > 0.0) {
                            QuoteLineRow(
                                label = if (preferArabic) "المستخدم من المحفظة" else "Wallet Credit Deduction",
                                value = "-${formatCurrencyAmount(walletUsed, quote.decimals, quote.currencyCode)}",
                            )
                        }
                        HorizontalDivider(color = semanticColors.hairline)
                        QuoteLineRow(
                            label = if (preferArabic) "الصافي المطلوب سداده" else "Net Payable",
                            value = formatCurrencyAmount(netAfterWallet, quote.decimals, quote.currencyCode),
                        )
                    }
                }

                if (netAfterWallet > 0.0) {
                    Text(
                        text = if (preferArabic) "طريقة الدفع:" else "Payment Method:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        paymentMethods.forEach { opt ->
                            val sel = paymentMethod == opt.id
                            Surface(
                                onClick = { paymentMethod = opt.id },
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) semanticColors.syncContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, if (sel) semanticColors.syncActive else semanticColors.hairline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    RadioButton(selected = sel, onClick = { paymentMethod = opt.id })
                                    Text(opt.label(preferArabic), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    if (!paymentMethod.isInstantOnline) {
                        OutlinedTextField(
                            value = paymentRef,
                            onValueChange = { paymentRef = it },
                            label = { Text(if (preferArabic) "مرجع الدفع / التحويل" else "Payment Reference") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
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
                            onSubmitUpgrade(targetPlan, billingCycle, paymentMethod, paymentRef.trim(), applyWallet)
                            onDismiss()
                        },
                        enabled = !isSubmitting,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("upgrade_confirm_submit_button"),
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(if (preferArabic) "تأكيد الترقية" else "Confirm Upgrade")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DowngradeSubscriptionDialog(
    activeCountry: CountrySetting,
    billingState: ProviderBillingState,
    preferArabic: Boolean,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmitDowngrade: (PlanTierId, BillingCycle) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val activeSub = billingState.activeSub ?: return
    val lowerPlans = remember(activeSub.planTier) { PlanTierId.entries.filter { it.rank < activeSub.planTier.rank } }
    if (lowerPlans.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    var targetPlan by remember(lowerPlans) { mutableStateOf(lowerPlans.last()) }
    var billingCycle by remember { mutableStateOf(BillingCycle.MONTHLY) }
    val quote = remember(activeCountry, activeSub, targetPlan, billingCycle) {
        SubscriptionCalculator.computeDowngradeSettlementQuote(
            country = activeCountry,
            activeSub = activeSub,
            targetPlan = targetPlan,
            billingCycle = billingCycle,
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, semanticColors.hairline),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .testTag("subscription_downgrade_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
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
                        Icon(Icons.AutoMirrored.Outlined.TrendingDown, contentDescription = null, tint = semanticColors.priorityMedium)
                        Text(
                            text = if (preferArabic) "تخفيض الباقة وتسوية الرصيد" else "Downgrade & Period Settlement",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = null)
                    }
                }
                HorizontalDivider(color = semanticColors.hairline)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    lowerPlans.forEach { tier ->
                        val selected = targetPlan == tier
                        val monthly = SubscriptionCalculator.getPlanMonthlyPrice(activeCountry, tier)
                        Surface(
                            onClick = { targetPlan = tier },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) semanticColors.priorityMediumContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.background,
                            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) semanticColors.priorityMedium else semanticColors.hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("downgrade_plan_option_${tier.code}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(tier.label(preferArabic), fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (monthly <= 0.0) {
                                        if (preferArabic) "مجاني" else "Free"
                                    } else {
                                        formatCurrencyAmount(monthly, activeCountry.currencyDecimals, activeCountry.currencyCode)
                                    },
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                if (targetPlan != PlanTierId.BRONZE) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BillingCycle.entries.forEach { c ->
                            val sel = billingCycle == c
                            Surface(
                                onClick = { billingCycle = c },
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else semanticColors.hairline),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    Text(
                                        text = c.label(preferArabic),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }

                if (quote != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, semanticColors.hairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("downgrade_quote_summary"),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            QuoteLineRow(
                                label = if (preferArabic) "الإيراد المدفوع للباقة الحالية" else "Paid Revenue (Current Plan)",
                                value = formatCurrencyAmount(quote.paidAmount, quote.decimals, quote.currencyCode),
                            )
                            QuoteLineRow(
                                label = if (preferArabic) "رصيد الأيام المتبقية (${quote.daysRemaining} يوم / ${quote.percentRemaining}%)" else "Prorated Remaining (${quote.daysRemaining}d / ${quote.percentRemaining}%)",
                                value = formatCurrencyAmount(quote.remainingCurrentCredit, quote.decimals, quote.currencyCode),
                            )
                            QuoteLineRow(
                                label = if (preferArabic) "تكلفة الباقة المستهدفة" else "Target Plan Cost",
                                value = formatCurrencyAmount(quote.targetPlanCost, quote.decimals, quote.currencyCode),
                            )
                            HorizontalDivider(color = semanticColors.hairline)
                            QuoteLineRow(
                                label = if (preferArabic) "إشعار مدين / رصيد محفظة معلق" else "Debit Note / Pending Wallet Credit",
                                value = formatCurrencyAmount(quote.walletCreditAfterSettlement, quote.decimals, quote.currencyCode),
                            )
                        }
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
                            onSubmitDowngrade(targetPlan, billingCycle)
                            onDismiss()
                        },
                        enabled = !isSubmitting && quote != null,
                        colors = ButtonDefaults.buttonColors(containerColor = semanticColors.priorityMedium),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("downgrade_confirm_submit_button"),
                    ) {
                        Text(if (preferArabic) "تأكيد التخفيض وإصدار التسوية" else "Confirm Downgrade & Settle")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubscriptionHistoryDialog(
    tenant: TenantRecord,
    activeCountry: CountrySetting,
    billingState: ProviderBillingState,
    preferArabic: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val semanticColors = LocalMudeefColors.current
    var filterMode by remember { mutableStateOf("all") } // 1m, 3m, custom, all
    var customFrom by remember { mutableStateOf("") }
    var customTo by remember { mutableStateOf("") }

    val filteredSubscriptions = remember(billingState.subscriptions, filterMode, customFrom, customTo) {
        val now = System.currentTimeMillis()
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        when (filterMode) {
            "1m" -> {
                val cutoff = now - 30L * 24L * 3600L * 1000L
                billingState.subscriptions.filter { it.createdAtMs >= cutoff }
            }
            "3m" -> {
                val cutoff = now - 90L * 24L * 3600L * 1000L
                billingState.subscriptions.filter { it.createdAtMs >= cutoff }
            }
            "custom" -> {
                val fromMs = customFrom.trim().takeIf { it.length == 10 }?.let { runCatching { sdf.parse(it)?.time }.getOrNull() }
                val toMs = customTo.trim().takeIf { it.length == 10 }?.let { runCatching { sdf.parse(it)?.time } .getOrNull()?.plus(86_399_999L) }
                billingState.subscriptions.filter { sub ->
                    (fromMs == null || sub.createdAtMs >= fromMs) &&
                        (toMs == null || sub.createdAtMs <= toMs)
                }
            }
            else -> billingState.subscriptions
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, semanticColors.hairline),
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxWidth()
                .testTag("subscription_history_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (preferArabic) "سجل الاشتراكات والتصدير (${filteredSubscriptions.size})" else "Subscription History & Export (${filteredSubscriptions.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = null)
                    }
                }
                HorizontalDivider(color = semanticColors.hairline)

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        "1m" to (if (preferArabic) "آخر شهر" else "Last 1M"),
                        "3m" to (if (preferArabic) "آخر 3 شهور" else "Last 3M"),
                        "custom" to (if (preferArabic) "فترة مخصصة" else "Custom Range"),
                        "all" to (if (preferArabic) "الكل" else "All"),
                    ).forEach { (key, label) ->
                        val sel = filterMode == key
                        Surface(
                            onClick = { filterMode = key },
                            shape = RoundedCornerShape(50),
                            color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else semanticColors.hairline),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .testTag("history_filter_$key"),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                if (filterMode == "custom") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customFrom,
                            onValueChange = { customFrom = it },
                            label = { Text(if (preferArabic) "من (YYYY-MM-DD)" else "From (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = customTo,
                            onValueChange = { customTo = it },
                            label = { Text(if (preferArabic) "إلى (YYYY-MM-DD)" else "To (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (filteredSubscriptions.isEmpty()) {
                    Text(
                        text = if (preferArabic) "لا توجد سجلات مطابقة في الفترة المختارة." else "No subscription records match the selected period.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filteredSubscriptions.forEach { sub ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, semanticColors.hairline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "${sub.planTier.label(preferArabic)} · ${sub.contractRef}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${sub.billingCycle.label(preferArabic)} · ${ThermalReceiptUtils.formatDateOnly(sub.startsAtMs)} → ${ThermalReceiptUtils.formatDateOnly(sub.endsAtMs)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = formatCurrencyAmount(sub.recognizedRevenue.takeIf { it > 0 } ?: sub.amount, activeCountry.currencyDecimals, sub.currencyCode),
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            color = semanticColors.syncActive,
                                        )
                                        Text(
                                            text = sub.status,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            ThermalReceiptUtils.exportSubscriptionsCsvAndShare(
                                context = context,
                                tenant = tenant,
                                subscriptions = filteredSubscriptions,
                                country = activeCountry,
                                preferArabic = preferArabic,
                            )
                        },
                        enabled = filteredSubscriptions.isNotEmpty(),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("history_export_csv_button"),
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (preferArabic) "تصدير CSV" else "Export CSV")
                    }
                    Button(
                        onClick = {
                            ThermalReceiptUtils.printSubscriptionsHtml(
                                context = context,
                                tenant = tenant,
                                subscriptions = filteredSubscriptions,
                                country = activeCountry,
                                preferArabic = preferArabic,
                            )
                        },
                        enabled = filteredSubscriptions.isNotEmpty(),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("history_print_pdf_button"),
                    ) {
                        Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (preferArabic) "طباعة / PDF" else "Print / PDF")
                    }
                }
            }
        }
    }
}
