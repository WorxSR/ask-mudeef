package com.example.ui.components

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Payment
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BillingCycle
import com.example.data.model.CountrySetting
import com.example.data.model.PlanTierId
import com.example.data.model.SubscriptionCalculator
import com.example.data.model.SubscriptionPaymentMethod
import com.example.data.model.TenantSubscriptionRow
import com.example.data.model.formatCurrencyAmount
import com.example.ui.theme.LocalMudeefColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProviderSubscriptionPlanSection(
    preferArabic: Boolean,
    selectedCountry: CountrySetting,
    selectedPlan: PlanTierId,
    selectedCycle: BillingCycle,
    selectedPaymentMethod: SubscriptionPaymentMethod,
    paymentReference: String,
    onSelectPlan: (PlanTierId) -> Unit,
    onSelectCycle: (BillingCycle) -> Unit,
    onSelectPaymentMethod: (SubscriptionPaymentMethod) -> Unit,
    onPaymentReferenceChange: (String) -> Unit,
) {
    val semanticColors = LocalMudeefColors.current
    val quote = remember(selectedCountry, selectedPlan, selectedCycle) {
        SubscriptionCalculator.computeBillingCycleQuote(selectedCountry, selectedPlan, selectedCycle)
    }
    val paymentMethods = remember(selectedCountry) {
        SubscriptionCalculator.getSubscriptionPaymentMethodsForCountry(selectedCountry)
    }
    val isPaidPlan = quote.totalWithVat > 0.0

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semanticColors.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("provider_section_subscription"),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (preferArabic) "٢. باقة الاشتراك والدفع" else "2. Subscription Plan & Checkout",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (preferArabic) {
                        "اختر الباقة ودورة الفوترة المناسبة لدولة ${selectedCountry.displayName(true)} (${selectedCountry.currencyCode})."
                    } else {
                        "Choose your plan tier and billing cycle in ${selectedCountry.displayName(false)} (${selectedCountry.currencyCode})."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Plan Tier Cards
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val twoCol = maxWidth >= 520.dp
                val plans = PlanTierId.entries
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (twoCol) {
                        plans.chunked(2).forEach { rowPlans ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                rowPlans.forEach { tier ->
                                    PlanTierCard(
                                        tier = tier,
                                        selected = selectedPlan == tier,
                                        country = selectedCountry,
                                        preferArabic = preferArabic,
                                        onClick = { onSelectPlan(tier) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    } else {
                        plans.forEach { tier ->
                            PlanTierCard(
                                tier = tier,
                                selected = selectedPlan == tier,
                                country = selectedCountry,
                                preferArabic = preferArabic,
                                onClick = { onSelectPlan(tier) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = semanticColors.hairline)

            // Billing Cycle Pills
            Text(
                text = if (preferArabic) "دورة الاشتراك والفوترة" else "Billing Cycle",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                BillingCycle.entries.forEach { cycle ->
                    val selected = selectedCycle == cycle
                    Surface(
                        onClick = { onSelectCycle(cycle) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else semanticColors.hairline,
                        ),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .semantics(mergeDescendants = true) {}
                            .testTag("provider_cycle_${cycle.code}"),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = cycle.label(preferArabic),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            if (isPaidPlan) {
                HorizontalDivider(color = semanticColors.hairline)

                Text(
                    text = if (preferArabic) {
                        "طريقة السداد المتاحة في ${selectedCountry.displayName(true)}"
                    } else {
                        "Payment Method for ${selectedCountry.displayName(false)}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    paymentMethods.forEach { option ->
                        val isSelected = selectedPaymentMethod == option.id
                        Surface(
                            onClick = { onSelectPaymentMethod(option.id) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) semanticColors.syncContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.background,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) semanticColors.syncActive else semanticColors.hairline,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .semantics(mergeDescendants = true) {}
                                .testTag("provider_pay_method_${option.id.code}"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { onSelectPaymentMethod(option.id) },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = option.label(preferArabic),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = option.description(preferArabic),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                if (selectedPaymentMethod == SubscriptionPaymentMethod.BANK_TRANSFER ||
                    selectedPaymentMethod == SubscriptionPaymentMethod.CASH
                ) {
                    OutlinedTextField(
                        value = paymentReference,
                        onValueChange = onPaymentReferenceChange,
                        label = {
                            Text(
                                if (preferArabic) "مرجع الحوالة أو الإيصال (اختياري)" else "Transfer / Receipt Reference (optional)",
                            )
                        },
                        placeholder = { Text("TRX-2026...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_payment_reference_input"),
                    )
                }
            }

            // Financial Quote Breakdown Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = semanticColors.syncContainer.copy(alpha = 0.25f),
                border = BorderStroke(1.dp, semanticColors.syncActive.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("provider_subscription_summary_box"),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (preferArabic) "ملخص قيمة الاشتراك" else "Subscription Cost Summary",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    QuoteLineRow(
                        label = if (preferArabic) "السعر الأساسي (${quote.months} شهر)" else "Base Subtotal (${quote.months} mo)",
                        value = formatCurrencyAmount(quote.grossSubtotal, quote.decimals, quote.currencyCode),
                    )
                    if (quote.cycleDiscountAmount > 0.0) {
                        QuoteLineRow(
                            label = if (preferArabic) "خصم الدورة (${quote.cycleDiscountPct}%)" else "Cycle Discount (${quote.cycleDiscountPct}%)",
                            value = "-${formatCurrencyAmount(quote.cycleDiscountAmount, quote.decimals, quote.currencyCode)}",
                        )
                    }
                    if (quote.vatPct > 0.0) {
                        QuoteLineRow(
                            label = if (preferArabic) "الضريبة المضافة (${quote.vatPct}%)" else "VAT (${quote.vatPct}%)",
                            value = formatCurrencyAmount(quote.vatAmount, quote.decimals, quote.currencyCode),
                        )
                    }
                    HorizontalDivider(color = semanticColors.hairline)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (preferArabic) "الإجمالي المستحق" else "Net Payable",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (quote.totalWithVat <= 0.0) {
                                if (preferArabic) "مجاني — تفعيل فوري ✓" else "FREE — Instant Activation ✓"
                            } else {
                                formatCurrencyAmount(quote.totalWithVat, quote.decimals, quote.currencyCode)
                            },
                            style = MaterialTheme.typography.titleMedium,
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

@Composable
private fun PlanTierCard(
    tier: PlanTierId,
    selected: Boolean,
    country: CountrySetting,
    preferArabic: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalMudeefColors.current
    val monthlyPrice = SubscriptionCalculator.getPlanMonthlyPrice(country, tier)
    val priceText = if (monthlyPrice <= 0.0) {
        if (preferArabic) "مجاني" else "Free"
    } else {
        "${formatCurrencyAmount(monthlyPrice, country.currencyDecimals, country.currencyCode)} / ${if (preferArabic) "شهر" else "mo"}"
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) semanticColors.syncContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.background,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) semanticColors.syncActive else semanticColors.hairline,
        ),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .semantics(mergeDescendants = true) {}
            .testTag("provider_plan_card_${tier.code}"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tier.label(preferArabic),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) semanticColors.syncActive else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = priceText,
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            tier.highlights(preferArabic).forEach { bullet ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = if (selected) semanticColors.syncActive else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = bullet,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProviderPendingCheckoutSection(
    sub: TenantSubscriptionRow,
    country: CountrySetting,
    preferArabic: Boolean,
    isConfirming: Boolean,
    onConfirmPayment: () -> Unit,
    onOpenPausedDashboard: () -> Unit,
) {
    val context = LocalContext.current
    val semanticColors = LocalMudeefColors.current
    val method = SubscriptionPaymentMethod.fromCode(sub.paymentMethod)
    val methodLabel = SubscriptionCalculator.getPaymentMethodLabel(sub.paymentMethod, country, preferArabic)
    val amountText = formatCurrencyAmount(sub.amount, country.currencyDecimals, sub.currencyCode)

    Surface(
        shape = MaterialTheme.shapes.large,
        color = semanticColors.priorityMediumContainer.copy(alpha = 0.25f),
        border = BorderStroke(1.5.dp, semanticColors.priorityMedium.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("provider_pending_checkout_section"),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (method.isInstantOnline) Icons.Outlined.Payment else Icons.Outlined.HourglassTop,
                    contentDescription = null,
                    tint = semanticColors.priorityMedium,
                    modifier = Modifier.size(28.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (preferArabic) "استكمال سداد الاشتراك وتفعيل المنشأة" else "Complete Subscription Payment & Activation",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${sub.planTier.label(preferArabic)} · ${sub.billingCycle.label(preferArabic)} · $methodLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, semanticColors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QuoteLineRow(
                        label = if (preferArabic) "مرجع العقد" else "Contract Reference",
                        value = sub.contractRef,
                    )
                    QuoteLineRow(
                        label = if (preferArabic) "طريقة السداد" else "Payment Method",
                        value = methodLabel,
                    )
                    HorizontalDivider(color = semanticColors.hairline)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (preferArabic) "المبلغ المطلوب" else "Amount Due",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = amountText,
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (method.isInstantOnline && sub.paymentLinkUrl.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sub.paymentLinkUrl)))
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("provider_open_payment_link_button"),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (preferArabic) "فتح رابط السداد الآمن" else "Open Secure Payment Link")
                }
            } else {
                Text(
                    text = if (preferArabic) {
                        "طلب الاشتراك مسجل بانتظار تأكيد استلام المبلغ. يمكنك فتح لوحة التحكم بوضع المعاينة الموقوف مؤقتاً حتى إتمام التفعيل."
                    } else {
                        "Your subscription request is awaiting funds verification. You can open the dashboard in paused mode until verified."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    onClick = onOpenPausedDashboard,
                    enabled = !isConfirming,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("provider_open_paused_dashboard_button"),
                ) {
                    Text(
                        if (preferArabic) "فتح لوحة التحكم (موقوف حتى السداد)" else "Open Dashboard (Paused Until Paid)",
                    )
                }

                Button(
                    onClick = onConfirmPayment,
                    enabled = !isConfirming,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("provider_confirm_payment_button"),
                ) {
                    if (isConfirming) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(Icons.Outlined.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (isConfirming) {
                            if (preferArabic) "جاري تأكيد التفعيل..." else "Activating..."
                        } else if (method.isInstantOnline) {
                            if (preferArabic) "ادفع وفعّل المنشأة الآن" else "Pay & Activate Now"
                        } else {
                            if (preferArabic) "تأكيد الاستلام والتفعيل" else "Confirm Receipt & Activate"
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun QuoteLineRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
