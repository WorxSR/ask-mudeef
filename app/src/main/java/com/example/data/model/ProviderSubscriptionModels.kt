package com.example.data.model

import java.net.URLEncoder
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

data class SubscriptionPaymentMethodOption(
    val id: SubscriptionPaymentMethod,
    val labelAr: String,
    val labelEn: String,
    val descAr: String,
    val descEn: String,
    val instantSandbox: Boolean,
) {
    fun label(preferArabic: Boolean): String = if (preferArabic) labelAr else labelEn
    fun description(preferArabic: Boolean): String = if (preferArabic) descAr else descEn
}

data class CyclePriceQuote(
    val monthlyPrice: Double,
    val months: Int,
    val grossSubtotal: Double,
    val cycleDiscountPct: Int,
    val cycleDiscountAmount: Double,
    val discountedSubtotal: Double,
    val vatPct: Double,
    val vatAmount: Double,
    val totalWithVat: Double,
    val currencyCode: String,
    val decimals: Int,
)

data class SubscriptionProgressMetrics(
    val percentRemaining: Int = 0,
    val daysRemaining: Int = 0,
    val daysElapsed: Int = 0,
    val totalDays: Int = 30,
    val remainingProratedValue: Double = 0.0,
    val isActive: Boolean = false,
    val isPendingPayment: Boolean = false,
    val isExpired: Boolean = false,
)

data class UpgradeSettlementQuote(
    val targetPlan: PlanTierId,
    val billingCycle: BillingCycle,
    val grossWithVat: Double,
    val subtotalBeforeVat: Double,
    val vatAmount: Double,
    val proratedCurrentCredit: Double,
    val ledgerNoteDeduction: Double,
    val ledgerNoteAddition: Double,
    val settledNoteIds: List<String>,
    val netPayable: Double,
    val currencyCode: String,
    val decimals: Int,
)

data class DowngradeSettlementQuote(
    val currentPlan: PlanTierId,
    val targetPlan: PlanTierId,
    val billingCycle: BillingCycle,
    val daysRemaining: Int,
    val totalDays: Int,
    val percentRemaining: Int,
    val paidAmount: Double,
    val remainingCurrentCredit: Double,
    val targetPlanCost: Double,
    val debitNoteAmount: Double,
    val walletCreditAfterSettlement: Double,
    val netPayable: Double,
    val currencyCode: String,
    val decimals: Int,
)

data class TenantSubscriptionRow(
    val id: String,
    val tenantId: String = "",
    val ownerId: String = "",
    val planTier: PlanTierId = PlanTierId.BRONZE,
    val status: String = "active",
    val actionType: String = "initial",
    val billingCycle: BillingCycle = BillingCycle.MONTHLY,
    val countryCode: String = "KW",
    val currencyCode: String = "KWD",
    val baseMonthlyPrice: Double = 0.0,
    val monthsCount: Int = 1,
    val cycleDiscountPct: Int = 0,
    val vatPct: Double = 0.0,
    val vatAmount: Double = 0.0,
    val amount: Double = 0.0,
    val recognizedRevenue: Double = 0.0,
    val paymentMethod: String = SubscriptionPaymentMethod.PAYMENT_LINK.code,
    val paymentReference: String = "",
    val paymentLinkUrl: String = "",
    val contractRef: String = "",
    val startsAtMs: Long = System.currentTimeMillis(),
    val endsAtMs: Long = System.currentTimeMillis() + 30L * DAY_MS,
    val paidAtMs: Long? = null,
    val notes: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    companion object {
        const val DAY_MS = 24L * 3600L * 1000L
    }
}

data class SettlementRow(
    val id: String,
    val tenantId: String = "",
    val subscriptionId: String = "",
    val ownerId: String = "",
    val contractRef: String = "",
    val planTier: String = "bronze",
    val countryCode: String = "KW",
    val currencyCode: String = "KWD",
    val totalAmount: Double = 0.0,
    val paymentMethod: String = "payment_link",
    val status: String = "pending",
    val notes: String = "",
    val settledAtMs: Long? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
)

data class TenantWalletTransaction(
    val id: String,
    val tenantId: String = "",
    val ownerId: String = "",
    val subscriptionId: String = "",
    val settlementId: String = "",
    val financialDocumentId: String = "",
    val txType: String = "downgrade_settlement_credit",
    val amount: Double = 0.0,
    val balanceAfter: Double = 0.0,
    val currencyCode: String = "KWD",
    val referenceNo: String = "",
    val notes: String = "",
    val status: String = "pending_settlement",
    val createdAtMs: Long = System.currentTimeMillis(),
)

data class ProviderBillingState(
    val subscriptions: List<TenantSubscriptionRow> = emptyList(),
    val activeSub: TenantSubscriptionRow? = null,
    val pendingSub: TenantSubscriptionRow? = null,
    val progress: SubscriptionProgressMetrics = SubscriptionProgressMetrics(),
    val platformDocs: List<FinancialDocumentRow> = emptyList(),
    val openPlatformNotes: List<FinancialDocumentRow> = emptyList(),
    val walletBalance: Double = 0.0,
    val pendingWalletCredit: Double = 0.0,
    val walletTransactions: List<TenantWalletTransaction> = emptyList(),
    val settlements: List<SettlementRow> = emptyList(),
)

object SubscriptionCalculator {
    private const val DAY_MS = 24L * 3600L * 1000L

    fun roundDecimals(value: Double, decimals: Int = 3): Double {
        val factor = 10.0.pow(decimals.coerceIn(0, 3))
        return (value * factor).roundToLong() / factor
    }

    fun getPlanMonthlyPrice(country: CountrySetting, planTier: PlanTierId): Double = when (planTier) {
        PlanTierId.BRONZE -> country.planBronzePrice ?: 0.0
        PlanTierId.SILVER -> country.planSilverPrice ?: 10.0
        PlanTierId.GOLD -> country.planGoldPrice ?: 20.0
        PlanTierId.PLATINUM -> country.planPlatinumPrice ?: 30.0
    }

    fun getSubscriptionPaymentMethodsForCountry(
        country: CountrySetting,
    ): List<SubscriptionPaymentMethodOption> {
        val cc = country.countryCode.trim().uppercase().ifBlank { "KW" }
        val gwLabelAr = country.resolvedPaymentGatewayLabel(preferArabic = true)
        val gwLabelEn = country.resolvedPaymentGatewayLabel(preferArabic = false)
        val localSummaryAr = PaymentMethodOption.forCountry(country)
            .filter { it.id != "cash" }
            .joinToString(" / ") { it.labelAr }
        val localSummaryEn = PaymentMethodOption.forCountry(country)
            .filter { it.id != "cash" }
            .joinToString(" / ") { it.labelEn }
        val countryNameAr = country.displayName(preferArabic = true)
        val countryNameEn = country.displayName(preferArabic = false)

        return buildList {
            add(
                SubscriptionPaymentMethodOption(
                    id = SubscriptionPaymentMethod.PAYMENT_LINK,
                    labelAr = "رابط دفع إلكتروني — $gwLabelAr",
                    labelEn = "Payment Link — $gwLabelEn",
                    descAr = "الافتراضي في $countryNameAr — سداد فوري عبر $gwLabelAr" +
                        if (localSummaryAr.isNotBlank()) " ($localSummaryAr)" else "",
                    descEn = "Default in $countryNameEn — instant checkout via $gwLabelEn" +
                        if (localSummaryEn.isNotBlank()) " ($localSummaryEn)" else "",
                    instantSandbox = true,
                ),
            )
            // Show direct KNET only when country uses MyFatoorah in Kuwait
            if (cc == "KW" && country.paymentGateway.equals("myfatoorah", ignoreCase = true)) {
                add(
                    SubscriptionPaymentMethodOption(
                        id = SubscriptionPaymentMethod.KNET,
                        labelAr = "كي-نت (KNET)",
                        labelEn = "KNET",
                        descAr = "سداد مباشر عبر شبكة كي-نت الكويتية وبوابة ماي فاتورة",
                        descEn = "Direct Kuwaiti KNET debit checkout via MyFatoorah",
                        instantSandbox = true,
                    ),
                )
            }
            add(
                SubscriptionPaymentMethodOption(
                    id = SubscriptionPaymentMethod.BANK_TRANSFER,
                    labelAr = "تحويل بنكي (Bank Transfer)",
                    labelEn = "Bank Transfer",
                    descAr = "تحويل بنكي لحساب المنصة — يُفعّل بعد مراجعة وتأكيد استلام الحوالة",
                    descEn = "Wire transfer — activated once Platform Admin verifies funds receipt",
                    instantSandbox = false,
                ),
            )
            add(
                SubscriptionPaymentMethodOption(
                    id = SubscriptionPaymentMethod.CASH,
                    labelAr = "نقداً (Cash)",
                    labelEn = "Cash",
                    descAr = "سداد نقدي معتمد — يُفعّل الاشتراك فور تأكيد الاستلام وإصدار الفاتورة",
                    descEn = "Authorized cash receipt — activated upon Admin revenue verification",
                    instantSandbox = false,
                ),
            )
        }
    }

    fun getPaymentMethodLabel(
        methodId: String?,
        country: CountrySetting,
        preferArabic: Boolean,
    ): String {
        val clean = methodId?.trim().orEmpty().lowercase()
        val options = getSubscriptionPaymentMethodsForCountry(country)
        options.firstOrNull { it.id.code == clean }?.let {
            return it.label(preferArabic)
        }
        return when (clean) {
            "wallet_credit" -> if (preferArabic) "رصيد محفظة المنشأة" else "Provider Wallet Credit"
            "settlement_note" -> if (preferArabic) "إشعار تسوية" else "Settlement Note"
            "knet" -> if (preferArabic) "كي-نت (KNET)" else "KNET"
            "bank_transfer" -> if (preferArabic) "تحويل بنكي (Bank Transfer)" else "Bank Transfer"
            "cash" -> if (preferArabic) "نقداً (Cash)" else "Cash"
            else -> if (preferArabic) "رابط الدفع الإلكتروني" else "Online Payment Link"
        }
    }

    fun computeBillingCycleQuote(
        country: CountrySetting,
        planTier: PlanTierId,
        cycle: BillingCycle,
    ): CyclePriceQuote {
        val decimals = country.currencyDecimals.coerceIn(0, 3)
        val currencyCode = country.currencyCode.ifBlank { "KWD" }
        val monthlyPrice = getPlanMonthlyPrice(country, planTier)
        val grossSubtotal = roundDecimals(monthlyPrice * cycle.months, decimals)
        val cycleDiscountAmount = roundDecimals((grossSubtotal * cycle.discountPct) / 100.0, decimals)
        val discountedSubtotal = roundDecimals(max(0.0, grossSubtotal - cycleDiscountAmount), decimals)
        val vatPct = country.vatPercent ?: 0.0
        val vatAmount = roundDecimals((discountedSubtotal * vatPct) / 100.0, decimals)
        val totalWithVat = roundDecimals(discountedSubtotal + vatAmount, decimals)
        return CyclePriceQuote(
            monthlyPrice = monthlyPrice,
            months = cycle.months,
            grossSubtotal = grossSubtotal,
            cycleDiscountPct = cycle.discountPct,
            cycleDiscountAmount = cycleDiscountAmount,
            discountedSubtotal = discountedSubtotal,
            vatPct = vatPct,
            vatAmount = vatAmount,
            totalWithVat = totalWithVat,
            currencyCode = currencyCode,
            decimals = decimals,
        )
    }

    fun computeSubscriptionProgress(
        sub: TenantSubscriptionRow?,
        decimals: Int = 3,
        nowMs: Long = System.currentTimeMillis(),
    ): SubscriptionProgressMetrics {
        if (sub == null) return SubscriptionProgressMetrics()
        val totalMs = max(DAY_MS, sub.endsAtMs - sub.startsAtMs).toDouble()
        val remainingMs = max(0L, sub.endsAtMs - nowMs).toDouble()
        val totalDays = max(1, Math.round(totalMs / DAY_MS.toDouble()).toInt())
        val daysRemaining = max(0, ceil(remainingMs / DAY_MS.toDouble()).toInt())
        val daysElapsed = max(0, min(totalDays, totalDays - daysRemaining))

        val isPendingPayment = sub.status == "pending_payment" || sub.status == "pending_signature"
        val isActive = sub.status == "active" && remainingMs > 0.0
        val isExpired = sub.status == "expired" || (sub.status == "active" && remainingMs <= 0.0)
        val percentRemaining = if (isPendingPayment) {
            0
        } else {
            max(0, min(100, Math.round((remainingMs / totalMs) * 100.0).toInt()))
        }
        val basisAmount = if (sub.recognizedRevenue > 0.0) sub.recognizedRevenue else sub.amount
        val remainingProratedValue = if (isActive) {
            roundDecimals((basisAmount * remainingMs) / totalMs, decimals)
        } else {
            0.0
        }

        return SubscriptionProgressMetrics(
            percentRemaining = percentRemaining,
            daysRemaining = daysRemaining,
            daysElapsed = daysElapsed,
            totalDays = totalDays,
            remainingProratedValue = remainingProratedValue,
            isActive = isActive,
            isPendingPayment = isPendingPayment,
            isExpired = isExpired,
        )
    }

    fun buildSubscriptionPaymentLink(
        contractRef: String,
        amount: Double,
        currency: String,
        gateway: String = "gateway",
        countryCode: String = "KW",
    ): String {
        val safeRef = URLEncoder.encode(contractRef, "UTF-8")
        val safeGw = URLEncoder.encode(gateway.ifBlank { "gateway" }, "UTF-8")
        val safeCountry = URLEncoder.encode(countryCode.ifBlank { "KW" }, "UTF-8")
        val safeCurr = URLEncoder.encode(currency.ifBlank { "KWD" }, "UTF-8")
        return "https://mudeef.me/pay/$safeGw/$safeRef?country=$safeCountry&amount=$amount&currency=$safeCurr"
    }

    fun computeUpgradeQuote(
        country: CountrySetting,
        targetPlan: PlanTierId,
        billingCycle: BillingCycle,
        activeSub: TenantSubscriptionRow?,
        openPlatformNotes: List<FinancialDocumentRow>,
        nowMs: Long = System.currentTimeMillis(),
    ): UpgradeSettlementQuote {
        val decimals = country.currencyDecimals.coerceIn(0, 3)
        val quote = computeBillingCycleQuote(country, targetPlan, billingCycle)
        val progress = computeSubscriptionProgress(activeSub, decimals, nowMs)
        val proratedCurrentCredit = if (progress.isActive) progress.remainingProratedValue else 0.0

        var ledgerNoteDeduction = 0.0
        val settledNoteIds = mutableListOf<String>()
        openPlatformNotes.forEach { note ->
            if (!note.status.equals("posted", ignoreCase = true)) return@forEach
            if (note.docType == FinancialDocType.CREDIT_NOTE || note.docType == FinancialDocType.DEBIT_NOTE) {
                ledgerNoteDeduction += note.amount
                settledNoteIds.add(note.id)
            }
        }
        val roundedDeduction = roundDecimals(ledgerNoteDeduction, decimals)
        val netPayable = roundDecimals(
            max(0.0, quote.totalWithVat - proratedCurrentCredit - roundedDeduction),
            decimals,
        )

        return UpgradeSettlementQuote(
            targetPlan = targetPlan,
            billingCycle = billingCycle,
            grossWithVat = quote.totalWithVat,
            subtotalBeforeVat = quote.discountedSubtotal,
            vatAmount = quote.vatAmount,
            proratedCurrentCredit = proratedCurrentCredit,
            ledgerNoteDeduction = roundedDeduction,
            ledgerNoteAddition = 0.0,
            settledNoteIds = settledNoteIds,
            netPayable = netPayable,
            currencyCode = quote.currencyCode,
            decimals = decimals,
        )
    }

    fun computeDowngradeSettlementQuote(
        country: CountrySetting,
        activeSub: TenantSubscriptionRow?,
        targetPlan: PlanTierId,
        billingCycle: BillingCycle,
        nowMs: Long = System.currentTimeMillis(),
    ): DowngradeSettlementQuote? {
        if (activeSub == null || activeSub.planTier == PlanTierId.BRONZE || activeSub.status != "active") {
            return null
        }
        if (targetPlan.rank >= activeSub.planTier.rank) {
            return null
        }
        val decimals = country.currencyDecimals.coerceIn(0, 3)
        val progress = computeSubscriptionProgress(activeSub, decimals, nowMs)
        val paidAmount = if (activeSub.recognizedRevenue > 0.0) activeSub.recognizedRevenue else activeSub.amount
        val remainingCurrentCredit = progress.remainingProratedValue
        val targetPlanCost = if (targetPlan == PlanTierId.BRONZE) {
            0.0
        } else {
            computeBillingCycleQuote(country, targetPlan, billingCycle).totalWithVat
        }
        val walletCreditAfterSettlement = roundDecimals(max(0.0, remainingCurrentCredit - targetPlanCost), decimals)
        val netPayable = roundDecimals(max(0.0, targetPlanCost - remainingCurrentCredit), decimals)
        val debitNoteAmount = if (walletCreditAfterSettlement > 0.0) walletCreditAfterSettlement else remainingCurrentCredit

        return DowngradeSettlementQuote(
            currentPlan = activeSub.planTier,
            targetPlan = targetPlan,
            billingCycle = if (targetPlan == PlanTierId.BRONZE) BillingCycle.YEARLY else billingCycle,
            daysRemaining = progress.daysRemaining,
            totalDays = progress.totalDays,
            percentRemaining = progress.percentRemaining,
            paidAmount = paidAmount,
            remainingCurrentCredit = remainingCurrentCredit,
            targetPlanCost = targetPlanCost,
            debitNoteAmount = debitNoteAmount,
            walletCreditAfterSettlement = walletCreditAfterSettlement,
            netPayable = netPayable,
            currencyCode = country.currencyCode.ifBlank { "KWD" },
            decimals = decimals,
        )
    }
}
