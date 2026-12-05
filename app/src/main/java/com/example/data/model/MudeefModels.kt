package com.example.data.model

import com.example.data.local.ArchivedOrderEntity
import com.example.data.local.CartItemEntity
import com.example.data.local.CatalogItemEntity
import com.example.data.local.ChatMessageEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

enum class CatalogType(val code: String) {
    RESTAURANT("restaurant"),
    STORE("store"),
    PRODUCT("product"),
    MEAL("meal"),
    SERVICE("service"),
    ;

    companion object {
        fun fromCode(code: String): CatalogType {
            val clean = code.trim().lowercase()
            return entries.firstOrNull { it.code.equals(clean, ignoreCase = true) }
                ?: when (clean) {
                    "product", "products", "item", "items", "goods", "merchandise",
                    "retail", "stationery", "book", "books", "library", "supplies",
                    "office", "school", "electronics", "cosmetics", "gift", "gifts",
                    "منتج", "منتجات", "ادوات مكتبية", "أدوات مكتبية", "قرطاسية", "سلعة" -> PRODUCT
                    "meal", "meals", "food", "dish", "drink", "drinks", "beverage",
                    "وجبة", "طعام" -> MEAL
                    "restaurant", "cafe", "مطعم", "كافيه" -> RESTAURANT
                    "store", "shop", "market", "bookstore", "متجر", "مكتبة" -> STORE
                    else -> SERVICE
                }
        }
    }
}

enum class CatalogFilter {
    ALL,
    RESTAURANTS,
    MEALS,
    SERVICES,
}

enum class RealtimeStatus {
    SETUP_REQUIRED,
    CONNECTING,
    SYNCING,
    LIVE,
    ERROR,
}

data class CountryCurrencyMeta(
    val countryCode: String,
    val currencyCode: String,
    val currencySymbolAr: String,
    val currencyDecimals: Int,
    val paymentMethods: List<String>,
) {
    companion object {
        fun forCountry(code: String?): CountryCurrencyMeta = when (code?.trim()?.uppercase()) {
            "SA" -> CountryCurrencyMeta("SA", "SAR", "ر.س", 2, listOf("cash", "mada", "apple_pay", "card"))
            "AE" -> CountryCurrencyMeta("AE", "AED", "د.إ", 2, listOf("cash", "apple_pay", "card"))
            "BH" -> CountryCurrencyMeta("BH", "BHD", "د.ب", 3, listOf("cash", "benefit", "card"))
            "QA" -> CountryCurrencyMeta("QA", "QAR", "ر.ق", 2, listOf("cash", "naps", "card"))
            "OM" -> CountryCurrencyMeta("OM", "OMR", "ر.ع", 3, listOf("cash", "thawani", "card"))
            "EG" -> CountryCurrencyMeta("EG", "EGP", "ج.م", 2, listOf("cash", "instapay", "paymob", "valu", "souhoola"))
            "JO" -> CountryCurrencyMeta("JO", "JOD", "د.أ", 3, listOf("cash", "card", "valu", "souhoola"))
            else -> CountryCurrencyMeta("KW", "KWD", "د.ك", 3, listOf("cash", "knet", "apple_pay", "card"))
        }
    }
}

data class PaymentMethodOption(
    val id: String,
    val labelAr: String,
    val labelEn: String,
    val descAr: String,
    val descEn: String,
    val isInstallment: Boolean = false,
) {
    fun label(preferArabic: Boolean): String = if (preferArabic) labelAr else labelEn
    fun description(preferArabic: Boolean): String = if (preferArabic) descAr else descEn

    companion object {
        private val INSTALLMENT_IDS = setOf("valu", "souhoola", "tabby", "tamara")

        fun normalizeCode(raw: String): String {
            val clean = raw.trim().lowercase()
                .replace('-', '_')
                .replace(' ', '_')
            return when (clean) {
                "val_u", "valu", "فاليو" -> "valu"
                "souhoola", "sohoola", "suhoola", "سهولة" -> "souhoola"
                "paymob", "pay_mob", "paymob_card", "باي_موب", "بايموب" -> "paymob"
                "instapay", "insta_pay", "انستاباي", "إنستاباي" -> "instapay"
                "cod", "cash_on_delivery", "كاش", "نقدا", "نقداً" -> "cash"
                "tabby", "تابي" -> "tabby"
                "tamara", "تمارا" -> "tamara"
                "knet", "k_net", "كي_نت" -> "knet"
                "mada", "مدى" -> "mada"
                "applepay", "apple_pay" -> "apple_pay"
                "credit_card", "debit_card", "visa", "mastercard", "card" -> "card"
                else -> clean
            }
        }

        fun isInstallmentCode(code: String): Boolean =
            normalizeCode(code) in INSTALLMENT_IDS

        fun forCountry(country: CountrySetting): List<PaymentMethodOption> {
            val baseMethods = country.paymentMethods
                .map { normalizeCode(it) }
                .filter { it.isNotEmpty() }
            val installmentMethods = if (country.installmentsEnabled != false) {
                country.installmentProviders
                    .map { normalizeCode(it) }
                    .filter { it.isNotEmpty() }
            } else {
                emptyList()
            }
            val merged = (baseMethods + installmentMethods)
                .filterNot { country.installmentsEnabled == false && isInstallmentCode(it) }
                .distinct()
                .ifEmpty { CountryCurrencyMeta.forCountry(country.countryCode).paymentMethods }
            return merged.map { forCode(it) }
        }

        fun forCode(code: String): PaymentMethodOption = when (normalizeCode(code)) {
            "cash" -> PaymentMethodOption(
                id = "cash",
                labelAr = "الدفع نقداً عند الاستلام (كاش)",
                labelEn = "Cash on Delivery",
                descAr = "ادفع نقداً لمندوب التوصيل عند استلام الطلب",
                descEn = "Pay cash to the courier upon delivery",
            )
            "knet" -> PaymentMethodOption(
                id = "knet",
                labelAr = "كي نت (KNET)",
                labelEn = "KNET",
                descAr = "بطاقة السحب الآلي المحلية في الكويت",
                descEn = "Kuwait local debit network",
            )
            "mada" -> PaymentMethodOption(
                id = "mada",
                labelAr = "مدى (Mada)",
                labelEn = "Mada",
                descAr = "بطاقة مدى البنكية في السعودية",
                descEn = "Saudi local Mada card",
            )
            "apple_pay" -> PaymentMethodOption(
                id = "apple_pay",
                labelAr = "Apple Pay / الدفع السريع",
                labelEn = "Express Wallet Pay",
                descAr = "دفع سريع ومؤمّن عند التوصيل أو التأكيد",
                descEn = "Fast digital payment on confirmation",
            )
            "instapay" -> PaymentMethodOption(
                id = "instapay",
                labelAr = "إنستاباي (InstaPay)",
                labelEn = "InstaPay",
                descAr = "تحويل فوري عبر شبكة إنستاباي في مصر",
                descEn = "Instant bank transfer via InstaPay Egypt",
            )
            "paymob" -> PaymentMethodOption(
                id = "paymob",
                labelAr = "باي موب (Paymob)",
                labelEn = "Paymob (Cards & Wallets)",
                descAr = "الدفع الإلكتروني بالبطاقات البنكية والمحافظ عبر باي موب",
                descEn = "Pay online via cards or mobile wallets through Paymob",
            )
            "valu" -> PaymentMethodOption(
                id = "valu",
                labelAr = "تقسيط فاليو (valU)",
                labelEn = "valU Installments",
                descAr = "قسّط مشترياتك عبر فاليو بعد التحقق من رصيد رقم هاتفك",
                descEn = "Split payments with valU after checking your phone account limit",
                isInstallment = true,
            )
            "souhoola" -> PaymentMethodOption(
                id = "souhoola",
                labelAr = "تقسيط سهولة (Souhoola)",
                labelEn = "Souhoola Installments",
                descAr = "قسّط عبر سهولة بعد التحقق من تغطية رصيد حسابك",
                descEn = "Installments via Souhoola after verifying your available limit",
                isInstallment = true,
            )
            "tabby" -> PaymentMethodOption(
                id = "tabby",
                labelAr = "تقسيط تابي (Tabby)",
                labelEn = "Tabby Installments",
                descAr = "قسّط مشترياتك على دفعات شهرية عبر تابي",
                descEn = "Pay in monthly installments with Tabby",
                isInstallment = true,
            )
            "tamara" -> PaymentMethodOption(
                id = "tamara",
                labelAr = "تقسيط تمارا (Tamara)",
                labelEn = "Tamara Installments",
                descAr = "قسّط مشترياتك على دفعات عبر تمارا",
                descEn = "Split your purchase into installments with Tamara",
                isInstallment = true,
            )
            "benefit" -> PaymentMethodOption(
                id = "benefit",
                labelAr = "بنفت (Benefit)",
                labelEn = "BenefitPay",
                descAr = "الدفع عبر شبكة بنفت في البحرين",
                descEn = "Bahrain local Benefit network",
            )
            "naps" -> PaymentMethodOption(
                id = "naps",
                labelAr = "نابس (NAPS)",
                labelEn = "NAPS",
                descAr = "بطاقة السحب القطرية NAPS",
                descEn = "Qatar local NAPS debit card",
            )
            "thawani" -> PaymentMethodOption(
                id = "thawani",
                labelAr = "ثواني (Thawani)",
                labelEn = "Thawani Pay",
                descAr = "محفظة ثواني في سلطنة عُمان",
                descEn = "Oman Thawani digital payment",
            )
            else -> PaymentMethodOption(
                id = "card",
                labelAr = "بطاقة بنكية (Visa / Mastercard)",
                labelEn = "Credit / Debit Card",
                descAr = "الدفع بالبطاقة البنكية أو جهاز الدفع عند التسليم",
                descEn = "Pay by credit/debit card or POS terminal at door",
            )
        }
    }
}

enum class InstallmentCheckStatus {
    IDLE,
    CHECKING,
    ELIGIBLE,
    INSUFFICIENT_BALANCE,
    ACCOUNT_NOT_FOUND,
    UNAVAILABLE,
}

data class InstallmentVerificationResult(
    val status: InstallmentCheckStatus = InstallmentCheckStatus.IDLE,
    val providerId: String = "",
    val phone: String = "",
    val availableLimit: Double? = null,
    val orderTotal: Double = 0.0,
    val currency: String = "",
    val message: String = "",
) {
    val isApproved: Boolean
        get() = status == InstallmentCheckStatus.ELIGIBLE

    val shouldSuggestFallback: Boolean
        get() = status == InstallmentCheckStatus.INSUFFICIENT_BALANCE ||
            status == InstallmentCheckStatus.ACCOUNT_NOT_FOUND ||
            status == InstallmentCheckStatus.UNAVAILABLE
}

fun formatCurrencyAmount(amount: Double, decimals: Int = 3, currency: String = "KWD"): String {
    val safeDecimals = decimals.coerceIn(0, 3)
    val formatted = String.format(java.util.Locale.US, "%.${safeDecimals}f", amount)
    return if (currency.isBlank()) formatted else "$formatted $currency"
}

enum class LegalDocumentType {
    TERMS,
    REFUND,
    PRIVACY,
    ;

    fun title(preferArabic: Boolean): String = when (this) {
        TERMS -> if (preferArabic) "شروط الخدمة" else "Terms of Service"
        REFUND -> if (preferArabic) "سياسة الاسترداد" else "Refund Policy"
        PRIVACY -> if (preferArabic) "سياسة الخصوصية" else "Privacy Policy"
    }

    fun defaultUrl(): String = when (this) {
        TERMS -> "https://mudeef.me/terms"
        REFUND -> "https://mudeef.me/terms"
        PRIVACY -> "https://mudeef.me/privacy"
    }
}

data class CountrySetting(
    val id: String = "kw",
    val countryCode: String = "KW",
    val nameEn: String = "Kuwait",
    val nameAr: String = "الكويت",
    val flagEmoji: String = "🇰🇼",
    val currencyCode: String = "KWD",
    val currencySymbolEn: String = "KWD",
    val currencySymbolAr: String = "د.ك",
    val currencyDecimals: Int = 3,
    val dialCode: String = "+965",
    val defaultArea: String = "Kuwait City",
    val defaultDeliveryFee: Double? = null,
    val minOrderAmount: Double? = null,
    val vatPercent: Double? = null,
    val conciergeFeePercent: Double? = null,
    val supportPhone: String = "",
    val paymentMethods: List<String> = listOf("cash", "knet", "apple_pay", "card"),
    val installmentProviders: List<String> = emptyList(),
    val installmentsEnabled: Boolean? = null,
    val isActive: Boolean = true,
    val termsUrl: String = "",
    val refundUrl: String = "",
    val privacyUrl: String = "",
    val termsContentAr: String = "",
    val termsContentEn: String = "",
    val refundContentAr: String = "",
    val refundContentEn: String = "",
    val privacyContentAr: String = "",
    val privacyContentEn: String = "",
    val legalEntity: String = "",
    val governingLaw: String = "",
    val partnerUrl: String = "",
    val paymentGateway: String = "",
    val paymentGatewayLabelAr: String = "",
    val paymentGatewayLabelEn: String = "",
    val nationalIdLabelAr: String = "",
    val nationalIdLabelEn: String = "",
    val nationalIdRegex: String = "",
    val nationalIdLength: Int? = null,
    val nationalIdHintAr: String = "",
    val nationalIdHintEn: String = "",
    val nationalIdPlaceholderAr: String = "",
    val nationalIdPlaceholderEn: String = "",
    val planBronzePrice: Double? = null,
    val planSilverPrice: Double? = null,
    val planGoldPrice: Double? = null,
    val planPlatinumPrice: Double? = null,
    val extraSettings: Map<String, String> = emptyMap(),
) {
    fun displayName(preferArabic: Boolean): String =
        if (preferArabic && nameAr.isNotBlank()) nameAr else nameEn.ifBlank { nameAr.ifBlank { countryCode } }

    fun displayCurrencySymbol(preferArabic: Boolean): String =
        if (preferArabic && currencySymbolAr.isNotBlank()) {
            currencySymbolAr
        } else {
            currencySymbolEn.ifBlank { currencyCode }
        }

    fun resolvePartnerUrl(): String =
        partnerUrl.trim().takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ?: "https://mudeef.me"

    fun resolvedPaymentGateway(): String =
        paymentGateway.trim().lowercase().ifBlank {
            when (countryCode.trim().uppercase()) {
                "KW" -> "knet"
                "SA" -> "mada"
                "AE" -> "paytabs"
                "BH" -> "benefit"
                "QA" -> "naps"
                "OM" -> "thawani"
                "EG" -> "instapay"
                "JO" -> "paytabs"
                else -> "card"
            }
        }

    fun resolvedPaymentGatewayLabel(preferArabic: Boolean): String {
        val custom = if (preferArabic) {
            paymentGatewayLabelAr.ifBlank { paymentGatewayLabelEn }
        } else {
            paymentGatewayLabelEn.ifBlank { paymentGatewayLabelAr }
        }
        if (custom.isNotBlank()) return custom
        return when (resolvedPaymentGateway()) {
            "instapay" -> if (preferArabic) "إنستاباي (InstaPay)" else "InstaPay"
            "knet" -> if (preferArabic) "كي نت (KNET)" else "KNET"
            "mada" -> if (preferArabic) "مدى (Mada)" else "Mada"
            "benefit" -> if (preferArabic) "بنفت (Benefit)" else "BenefitPay"
            "naps" -> if (preferArabic) "نابس (NAPS)" else "NAPS"
            "thawani" -> if (preferArabic) "ثواني (Thawani)" else "Thawani"
            "paytabs" -> if (preferArabic) "باي تابس (PayTabs)" else "PayTabs"
            "paymob" -> if (preferArabic) "باي موب (Paymob)" else "Paymob"
            else -> if (preferArabic) "بوابة البطاقات البنكية" else "Card Gateway"
        }
    }

    fun resolvePolicyUrl(type: LegalDocumentType): String = when (type) {
        LegalDocumentType.TERMS -> termsUrl.trim().takeIf { it.startsWith("http") } ?: type.defaultUrl()
        LegalDocumentType.REFUND -> refundUrl.trim().takeIf { it.startsWith("http") }
            ?: termsUrl.trim().takeIf { it.startsWith("http") }
            ?: type.defaultUrl()
        LegalDocumentType.PRIVACY -> privacyUrl.trim().takeIf { it.startsWith("http") } ?: type.defaultUrl()
    }

    fun customPolicyContent(type: LegalDocumentType, preferArabic: Boolean): String? {
        val raw = when (type) {
            LegalDocumentType.TERMS -> if (preferArabic) {
                termsContentAr.ifBlank { termsContentEn }
            } else {
                termsContentEn.ifBlank { termsContentAr }
            }
            LegalDocumentType.REFUND -> if (preferArabic) {
                refundContentAr.ifBlank { refundContentEn }
            } else {
                refundContentEn.ifBlank { refundContentAr }
            }
            LegalDocumentType.PRIVACY -> if (preferArabic) {
                privacyContentAr.ifBlank { privacyContentEn }
            } else {
                privacyContentEn.ifBlank { privacyContentAr }
            }
        }
        return raw.trim().takeIf { it.isNotBlank() }
    }

    fun supportsMobileWallet(): Boolean {
        listOf(
            "mobile_wallet_enabled",
            "supports_mobile_wallet",
            "wallet_phone_enabled",
            "allow_mobile_wallet",
            "ewallet_enabled",
            "phone_wallet_enabled",
        ).forEach { key ->
            val raw = extraSettings[key]?.trim()?.lowercase()
            if (raw == "true" || raw == "1" || raw == "yes") return true
            if (raw == "false" || raw == "0" || raw == "no") return false
        }

        val upperCode = countryCode.trim().uppercase()
        if (upperCode == "EG") return true

        val phoneWalletCodes = setOf(
            "instapay",
            "paymob",
            "vodafone_cash",
            "orange_cash",
            "etisalat_cash",
            "we_pay",
            "mobile_wallet",
            "phone_wallet",
            "ewallet",
            "wallet",
            "stc_pay",
            "urpay",
            "thawani",
            "benefit",
            "benefitpay",
            "cliq",
            "zain_cash",
        )
        val normalizedMethods = paymentMethods.map { PaymentMethodOption.normalizeCode(it) }
        val normalizedGateway = paymentGateway.trim().lowercase().replace('-', '_').replace(' ', '_')
        return normalizedMethods.any { it in phoneWalletCodes } || normalizedGateway in phoneWalletCodes
    }

    fun mobileWalletLabel(preferArabic: Boolean): String = if (countryCode.trim().uppercase() == "EG") {
        if (preferArabic) {
            "رقم المحفظة / الهاتف المرتبط بالبنك (إنستاباي / فودافون كاش)"
        } else {
            "Bank / Mobile Wallet Phone (InstaPay / e-Wallet)"
        }
    } else {
        if (preferArabic) {
            "رقم هاتف المحفظة المرتبط بالحساب البنكي"
        } else {
            "Bank-Linked Mobile Wallet Phone"
        }
    }

    fun mobileWalletPlaceholder(preferArabic: Boolean): String = if (countryCode.trim().uppercase() == "EG") {
        if (preferArabic) "مثال: 01012345678" else "e.g. 01012345678"
    } else {
        val sampleDial = dialCode.ifBlank { "+965" }
        if (preferArabic) "مثال: $sampleDial..." else "e.g. $sampleDial..."
    }

    fun toCurrencyMeta(): CountryCurrencyMeta = CountryCurrencyMeta(
        countryCode = countryCode,
        currencyCode = currencyCode.ifBlank { "KWD" },
        currencySymbolAr = currencySymbolAr.ifBlank { currencyCode.ifBlank { "د.ك" } },
        currencyDecimals = currencyDecimals.coerceIn(0, 3),
        paymentMethods = paymentMethods.ifEmpty { CountryCurrencyMeta.forCountry(countryCode).paymentMethods },
    )

    companion object {
        fun flagForCountryCode(code: String?): String {
            val clean = code?.trim()?.uppercase().orEmpty()
            if (clean.length != 2 || clean.any { it !in 'A'..'Z' }) return "🏳️"
            val first = Character.toChars(0x1F1E6 + (clean[0] - 'A'))
            val second = Character.toChars(0x1F1E6 + (clean[1] - 'A'))
            return String(first) + String(second)
        }

        fun kuwaitDefault(): CountrySetting = CountrySetting(
            id = "kw_default",
            countryCode = "KW",
            nameEn = "Kuwait",
            nameAr = "الكويت",
            flagEmoji = "🇰🇼",
            currencyCode = "KWD",
            currencySymbolEn = "KWD",
            currencySymbolAr = "د.ك",
            currencyDecimals = 3,
            dialCode = "+965",
            defaultArea = "Kuwait City",
            paymentMethods = listOf("cash", "knet", "apple_pay", "card"),
            isActive = true,
        )

        /**
         * Resolves the country from Supabase `country_setting` rows for [detectedCountryCode].
         * If the detected country is null, blank, or NOT listed in [availableCountries],
         * falls back to Kuwait ("KW") from [availableCountries] (or built-in Kuwait default).
         */
        fun resolveForCountry(
            detectedCountryCode: String?,
            availableCountries: List<CountrySetting>,
            detectedCountryName: String? = null,
            locationSource: String = "default",
        ): CountryResolution {
            val activeRows = availableCountries.filter { it.isActive }
            val normalizedDetected = detectedCountryCode?.trim()?.uppercase()?.takeIf { it.length == 2 }

            val matched = if (normalizedDetected != null) {
                activeRows.firstOrNull { it.countryCode.equals(normalizedDetected, ignoreCase = true) }
            } else {
                null
            }

            if (matched != null) {
                return CountryResolution(
                    activeCountry = matched,
                    detectedCountryCode = normalizedDetected,
                    detectedCountryName = detectedCountryName,
                    matchedInTable = true,
                    locationSource = locationSource,
                )
            }

            val kuwaitFromTable = activeRows.firstOrNull { it.countryCode.equals("KW", ignoreCase = true) }
            return CountryResolution(
                activeCountry = kuwaitFromTable ?: kuwaitDefault(),
                detectedCountryCode = normalizedDetected,
                detectedCountryName = detectedCountryName,
                matchedInTable = false,
                locationSource = locationSource,
            )
        }
    }
}

data class CountryResolution(
    val activeCountry: CountrySetting = CountrySetting.kuwaitDefault(),
    val detectedCountryCode: String? = null,
    val detectedCountryName: String? = null,
    val matchedInTable: Boolean = false,
    val locationSource: String = "default",
)

data class CatalogItem(
    val id: String,
    val type: CatalogType,
    val name: String,
    val nameAr: String = "",
    val category: String = "",
    val categoryId: String = "",
    val description: String = "",
    val price: Double? = null,
    val discountedPrice: Double? = null,
    val deliveryFee: Double? = null,
    val minOrderAmount: Double? = null,
    val avgEtaMins: Int? = null,
    val countryCode: String = "KW",
    val currency: String = "KWD",
    val rating: Double? = null,
    val imageUrl: String? = null,
    val location: String = "",
    val parentName: String = "",
    val storeId: String = "",
    val externalSku: String = "",
    val calories: Int? = null,
    val stockLabel: String = "",
    val posProvider: String = "",
    val posEndpointUrl: String = "",
    val productUrl: String? = null,
    val isAvailable: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val effectivePrice: Double?
        get() = discountedPrice ?: price

    val hasDiscount: Boolean
        get() = discountedPrice != null && (price == null || discountedPrice < price)

    fun displayName(preferArabic: Boolean): String =
        if (preferArabic && nameAr.isNotBlank()) nameAr else name.ifBlank { nameAr }
}

data class ChatCategoryCard(
    val id: String,
    val name: String,
    val nameAr: String = "",
    val storeId: String = "",
    val storeName: String = "",
    val parentId: String = "",
    val childCount: Int = 0,
    val icon: String = "",
    val queryAr: String = "",
    val queryEn: String = "",
) {
    fun displayName(preferArabic: Boolean): String =
        if (preferArabic && nameAr.isNotBlank()) nameAr else name.ifBlank { nameAr }
}

data class DeliveryAddress(
    val area: String = "",
    val block: String = "",
    val street: String = "",
    val house: String = "",
) {
    fun summary(): String = listOf(area, block, street, house)
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(", ")
}

data class UserSession(
    val userId: String,
    val email: String,
    val fullName: String = "",
    val phone: String = "",
    val avatarUrl: String? = null,
    val provider: String = "email",
    val accessToken: String,
    val refreshToken: String = "",
    val expiresAtEpochSec: Long = 0L,
    val role: String = "",
    val profileId: String = "",
    val walletBalance: Double = 0.0,
    val walletPhone: String = "",
) {
    val displayName: String
        get() = fullName.ifBlank { email.substringBefore("@").ifBlank { "User" } }

    val effectiveProfileId: String
        get() = profileId.ifBlank { userId }

    val isServiceProvider: Boolean
        get() = isProviderRole(role)

    fun roleLabel(preferArabic: Boolean): String = if (isServiceProvider) {
        if (preferArabic) "مزود خدمة" else "Service Provider"
    } else {
        if (preferArabic) "عميل" else "Customer"
    }

    companion object {
        fun isProviderRole(rawRole: String?): Boolean {
            val normalized = rawRole.orEmpty().trim().lowercase()
            if (normalized.isBlank()) return false
            if (normalized in setOf("customer", "client", "user", "buyer", "guest", "عميل", "مستخدم", "زبون")) {
                return false
            }
            return normalized in setOf(
                "provider",
                "service_provider",
                "service provider",
                "merchant",
                "vendor",
                "store_owner",
                "owner",
                "partner",
                "establishment",
                "مزود خدمة",
                "مزود_خدمة",
                "مقدم خدمة",
                "تاجر",
                "منشأة",
                "بروفيدر",
            ) ||
                normalized.contains("provider") ||
                normalized.contains("مزود") ||
                normalized.contains("merchant")
        }
    }
}

data class SavedAddress(
    val id: String,
    val userId: String = "",
    val label: String = "",
    val area: String,
    val block: String = "",
    val street: String = "",
    val house: String = "",
    val phone: String = "",
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun summary(): String = listOf(area, block, street, house)
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(", ")

    fun toDeliveryAddress(): DeliveryAddress = DeliveryAddress(
        area = area,
        block = block,
        street = street,
        house = house,
    )
}

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val matchedItems: List<CatalogItem> = emptyList(),
    val categories: List<ChatCategoryCard> = emptyList(),
    val quickReplies: List<String> = emptyList(),
    val isAiPlaceholder: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

data class CartItem(
    val itemId: String,
    val storeId: String = "",
    val storeName: String = "",
    val name: String,
    val nameAr: String = "",
    val externalSku: String = "",
    val price: Double = 0.0,
    val discountedPrice: Double? = null,
    val currency: String = "KWD",
    val imageUrl: String? = null,
    val qty: Int = 1,
    val addedAt: Long = System.currentTimeMillis(),
) {
    val unitPrice: Double
        get() = discountedPrice ?: price

    val lineTotal: Double
        get() = unitPrice * qty

    fun displayName(preferArabic: Boolean): String =
        if (preferArabic && nameAr.isNotBlank()) nameAr else name.ifBlank { nameAr }
}

data class ArchivedOrder(
    val id: String,
    val storeId: String = "",
    val storeName: String = "",
    val items: List<CartItem> = emptyList(),
    val totalAmount: Double = 0.0,
    val currency: String = "KWD",
    val customerArea: String = "",
    val customerAddress: String = "",
    val status: String = "archived",
    val trackingNumber: String = "",
    val subtotal: Double = 0.0,
    val deliveryFee: Double = 0.0,
    val paymentMethod: String = "cash",
    val customerName: String = "",
    val customerPhone: String = "",
    val createdAt: Long = System.currentTimeMillis(),
) {
    val isDraft: Boolean
        get() = status == "archived" || status == "draft_archived"
}

data class SyncOverview(
    val status: RealtimeStatus = RealtimeStatus.SETUP_REQUIRED,
    val storeCount: Int = 0,
    val itemCount: Int = 0,
    val categoryCount: Int = 0,
    val lastSyncedAt: Long? = null,
    val statusMessage: String? = null,
)

internal object MudeefMoshi {
    val instance: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val stringListAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, String::class.java)
        instance.adapter<List<String>>(type)
    }

    private val cartListAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, CartItem::class.java)
        instance.adapter<List<CartItem>>(type)
    }

    private val categoryListAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, ChatCategoryCard::class.java)
        instance.adapter<List<ChatCategoryCard>>(type)
    }

    private val savedAddressListAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, SavedAddress::class.java)
        instance.adapter<List<SavedAddress>>(type)
    }

    fun encodeStrings(items: List<String>): String =
        if (items.isEmpty()) "" else stringListAdapter.toJson(items)

    fun decodeStrings(raw: String): List<String> =
        if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching { stringListAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
        }

    fun encodeCartItems(items: List<CartItem>): String = cartListAdapter.toJson(items)

    fun decodeCartItems(raw: String): List<CartItem> =
        if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching { cartListAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
        }

    fun encodeCategories(items: List<ChatCategoryCard>): String =
        if (items.isEmpty()) "" else categoryListAdapter.toJson(items)

    fun decodeCategories(raw: String): List<ChatCategoryCard> =
        if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching { categoryListAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
        }

    fun encodeSavedAddresses(items: List<SavedAddress>): String =
        if (items.isEmpty()) "" else savedAddressListAdapter.toJson(items)

    fun decodeSavedAddresses(raw: String): List<SavedAddress> =
        if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching { savedAddressListAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
        }
}

fun CatalogItemEntity.toDomain(): CatalogItem = CatalogItem(
    id = id,
    type = CatalogType.fromCode(type),
    name = name,
    nameAr = nameAr,
    category = category,
    categoryId = categoryId,
    description = description,
    price = price,
    discountedPrice = discountedPrice,
    deliveryFee = deliveryFee,
    minOrderAmount = minOrderAmount,
    avgEtaMins = avgEtaMins,
    countryCode = countryCode,
    currency = currency,
    rating = rating,
    imageUrl = imageUrl,
    location = location,
    parentName = parentName,
    storeId = storeId,
    externalSku = externalSku,
    calories = calories,
    stockLabel = stockLabel,
    posProvider = posProvider,
    posEndpointUrl = posEndpointUrl,
    productUrl = productUrl,
    isAvailable = isAvailable,
    updatedAt = updatedAt,
)

fun CatalogItem.toEntity(): CatalogItemEntity = CatalogItemEntity(
    id = id,
    type = type.code,
    name = name,
    nameAr = nameAr,
    category = category,
    categoryId = categoryId,
    description = description,
    price = price,
    discountedPrice = discountedPrice,
    deliveryFee = deliveryFee,
    minOrderAmount = minOrderAmount,
    avgEtaMins = avgEtaMins,
    countryCode = countryCode,
    currency = currency,
    rating = rating,
    imageUrl = imageUrl,
    location = location,
    parentName = parentName,
    storeId = storeId,
    externalSku = externalSku,
    calories = calories,
    stockLabel = stockLabel,
    posProvider = posProvider,
    posEndpointUrl = posEndpointUrl,
    productUrl = productUrl,
    isAvailable = isAvailable,
    updatedAt = updatedAt,
)

fun ChatMessageEntity.toDomain(catalogById: Map<String, CatalogItem>): ChatMessage {
    val items = matchedItemIds
        .split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { catalogById[it] }
    return ChatMessage(
        id = id,
        isUser = isUser,
        text = text,
        matchedItems = items,
        categories = MudeefMoshi.decodeCategories(categoriesSerialized),
        quickReplies = MudeefMoshi.decodeStrings(quickRepliesSerialized),
        isAiPlaceholder = isAiPlaceholder,
        createdAt = createdAt,
    )
}

fun CartItemEntity.toDomain(): CartItem = CartItem(
    itemId = itemId,
    storeId = storeId,
    storeName = storeName,
    name = name,
    nameAr = nameAr,
    externalSku = externalSku,
    price = price,
    discountedPrice = discountedPrice,
    currency = currency,
    imageUrl = imageUrl,
    qty = qty,
    addedAt = addedAt,
)

fun CartItem.toEntity(): CartItemEntity = CartItemEntity(
    itemId = itemId,
    storeId = storeId,
    storeName = storeName,
    name = name,
    nameAr = nameAr,
    externalSku = externalSku,
    price = price,
    discountedPrice = discountedPrice,
    currency = currency,
    imageUrl = imageUrl,
    qty = qty,
    addedAt = addedAt,
)

fun ArchivedOrderEntity.toDomain(): ArchivedOrder = ArchivedOrder(
    id = id,
    storeId = storeId,
    storeName = storeName,
    items = MudeefMoshi.decodeCartItems(itemsJson),
    totalAmount = totalAmount,
    currency = currency,
    customerArea = customerArea,
    customerAddress = customerAddress,
    status = status,
    trackingNumber = trackingNumber,
    subtotal = subtotal,
    deliveryFee = deliveryFee,
    paymentMethod = paymentMethod,
    customerName = customerName,
    customerPhone = customerPhone,
    createdAt = createdAt,
)
