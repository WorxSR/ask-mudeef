package com.example.data.model

enum class BusinessType(
    val code: String,
    val labelAr: String,
    val labelEn: String,
) {
    RESTAURANT("restaurant", "مطعم", "Restaurant"),
    CAFE("cafe", "مقهى وكافيه", "Cafe"),
    STORE("store", "متجر وتجزئة", "Retail Store"),
    SERVICE("service", "خدمات", "Services"),
    ;

    fun label(preferArabic: Boolean): String = if (preferArabic) labelAr else labelEn

    companion object {
        fun fromCode(code: String?): BusinessType =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: RESTAURANT
    }
}

data class NationalIdRule(
    val fieldLabelAr: String,
    val fieldLabelEn: String,
    val placeholderAr: String,
    val placeholderEn: String,
    val hintAr: String,
    val hintEn: String,
    val maxLength: Int,
    val isNumericOnly: Boolean = true,
    val regexPattern: String,
) {
    fun fieldLabel(preferArabic: Boolean): String = if (preferArabic) fieldLabelAr else fieldLabelEn
    fun placeholder(preferArabic: Boolean): String = if (preferArabic) placeholderAr else placeholderEn
    fun hint(preferArabic: Boolean): String = if (preferArabic) hintAr else hintEn
}

object NationalIdRules {
    fun cleanId(raw: String): String = buildString {
        raw.trim().forEach { ch ->
            when (ch) {
                in '\u0660'..'\u0669' -> append('0' + (ch - '\u0660'))
                in '\u06F0'..'\u06F9' -> append('0' + (ch - '\u06F0'))
                ' ', '-' -> Unit
                else -> append(ch)
            }
        }
    }

    fun getRuleForCountry(country: CountrySetting): NationalIdRule {
        val code = country.countryCode.trim().uppercase()
        val fallback = when (code) {
            "SA" -> NationalIdRule(
                fieldLabelAr = "الهوية الوطنية / الإقامة",
                fieldLabelEn = "National ID / Iqama",
                placeholderAr = "10 أرقام تبدأ بـ 1 أو 2",
                placeholderEn = "10 digits starting with 1 or 2",
                hintAr = "يجب أن يتكون من 10 أرقام يبدأ بـ 1 أو 2",
                hintEn = "Must be 10 digits starting with 1 or 2",
                maxLength = 10,
                regexPattern = "^[12]\\d{9}$",
            )
            "AE" -> NationalIdRule(
                fieldLabelAr = "الهوية الإماراتية",
                fieldLabelEn = "Emirates ID",
                placeholderAr = "784-XXXX-XXXXXXX-X (15 رقم)",
                placeholderEn = "784XXXXXXXXXXXX (15 digits)",
                hintAr = "يتكون من 15 رقماً ويبدأ بـ 784",
                hintEn = "15 digits starting with 784",
                maxLength = 18,
                regexPattern = "^784\\d{12}$",
            )
            "BH" -> NationalIdRule(
                fieldLabelAr = "الرقم الشخصي (CPR)",
                fieldLabelEn = "Personal Number (CPR)",
                placeholderAr = "9 أرقام",
                placeholderEn = "9 digits",
                hintAr = "يجب أن يتكون من 9 أرقام",
                hintEn = "Must be 9 digits",
                maxLength = 9,
                regexPattern = "^\\d{9}$",
            )
            "QA" -> NationalIdRule(
                fieldLabelAr = "البطاقة الشخصية القطرية",
                fieldLabelEn = "Qatar ID (QID)",
                placeholderAr = "11 رقم",
                placeholderEn = "11 digits",
                hintAr = "يجب أن يتكون من 11 رقماً",
                hintEn = "Must be 11 digits",
                maxLength = 11,
                regexPattern = "^\\d{11}$",
            )
            "OM" -> NationalIdRule(
                fieldLabelAr = "الرقم المدني العُماني",
                fieldLabelEn = "Oman Civil Number",
                placeholderAr = "8 أو 9 أرقام",
                placeholderEn = "8 or 9 digits",
                hintAr = "يتكون من 8 إلى 9 أرقام",
                hintEn = "8 to 9 digits",
                maxLength = 9,
                regexPattern = "^\\d{8,9}$",
            )
            "EG" -> NationalIdRule(
                fieldLabelAr = "الرقم القومي المصري",
                fieldLabelEn = "Egyptian National ID",
                placeholderAr = "14 رقم يبدأ بـ 2 أو 3",
                placeholderEn = "14 digits starting with 2 or 3",
                hintAr = "يجب أن يتكون من 14 رقماً ويبدأ بـ 2 أو 3",
                hintEn = "Must be 14 digits starting with 2 or 3",
                maxLength = 14,
                regexPattern = "^[23]\\d{13}$",
            )
            "JO" -> NationalIdRule(
                fieldLabelAr = "الرقم الوطني الأردني",
                fieldLabelEn = "Jordanian National ID",
                placeholderAr = "10 أرقام",
                placeholderEn = "10 digits",
                hintAr = "يجب أن يتكون من 10 أرقام",
                hintEn = "Must be 10 digits",
                maxLength = 10,
                regexPattern = "^\\d{10}$",
            )
            else -> NationalIdRule(
                fieldLabelAr = "الرقم المدني للمفوّض",
                fieldLabelEn = "Manager Civil ID",
                placeholderAr = "12 رقم",
                placeholderEn = "12 digits",
                hintAr = "يجب أن يتكون الرقم المدني من 12 رقماً",
                hintEn = "Civil ID must be 12 digits",
                maxLength = 12,
                regexPattern = "^\\d{12}$",
            )
        }

        val dbLen = country.nationalIdLength
        val dbRegex = country.nationalIdRegex.takeIf { it.isNotBlank() }
            ?: dbLen?.let { "^\\d{$it}$" }

        return fallback.copy(
            fieldLabelAr = country.nationalIdLabelAr.ifBlank { fallback.fieldLabelAr },
            fieldLabelEn = country.nationalIdLabelEn.ifBlank { fallback.fieldLabelEn },
            placeholderAr = country.nationalIdPlaceholderAr.ifBlank { fallback.placeholderAr },
            placeholderEn = country.nationalIdPlaceholderEn.ifBlank { fallback.placeholderEn },
            hintAr = country.nationalIdHintAr.ifBlank { fallback.hintAr },
            hintEn = country.nationalIdHintEn.ifBlank { fallback.hintEn },
            maxLength = dbLen ?: fallback.maxLength,
            regexPattern = dbRegex ?: fallback.regexPattern,
        )
    }

    fun validateNationalId(raw: String, country: CountrySetting): Boolean {
        val cleaned = cleanId(raw)
        if (cleaned.isBlank()) return false
        val rule = getRuleForCountry(country)
        return runCatching {
            Regex(rule.regexPattern).matches(cleaned)
        }.getOrElse {
            cleaned.length >= 8 && cleaned.all { it.isDigit() }
        }
    }
}

data class PosProviderMeta(
    val id: String,
    val displayName: String,
    val labelAr: String,
    val labelEn: String,
    val defaultBaseUrl: String,
    val branchIdLabelAr: String,
    val branchIdLabelEn: String,
    val branchIdPlaceholder: String,
    val endpointPlaceholder: String,
    val authHeaderHint: String,
) {
    fun label(preferArabic: Boolean): String = if (preferArabic) labelAr else labelEn
    fun branchIdLabel(preferArabic: Boolean): String = if (preferArabic) branchIdLabelAr else branchIdLabelEn
}

object PosProviderCatalog {
    val providers: List<PosProviderMeta> = listOf(
        PosProviderMeta(
            id = "foodics",
            displayName = "Foodics",
            labelAr = "فوديكس (Foodics)",
            labelEn = "Foodics",
            defaultBaseUrl = "https://api.foodics.com/v5",
            branchIdLabelAr = "معرّف الفرع في Foodics",
            branchIdLabelEn = "Foodics Branch ID",
            branchIdPlaceholder = "branch_9b2f10",
            endpointPlaceholder = "https://api.foodics.com/v5",
            authHeaderHint = "Bearer Token",
        ),
        PosProviderMeta(
            id = "simphony",
            displayName = "Oracle Simphony",
            labelAr = "أوراكل سيمفوني (Oracle Simphony)",
            labelEn = "Oracle Simphony",
            defaultBaseUrl = "https://api.simphony.oracle.com/v1",
            branchIdLabelAr = "معرّف الموقع (Revenue Center / Loc)",
            branchIdLabelEn = "Location / Revenue Center ID",
            branchIdPlaceholder = "loc_104",
            endpointPlaceholder = "https://your-org.simphony.oracle.com/api",
            authHeaderHint = "Bearer / OAuth Token",
        ),
        PosProviderMeta(
            id = "square",
            displayName = "Square",
            labelAr = "سكوير (Square POS)",
            labelEn = "Square POS",
            defaultBaseUrl = "https://connect.squareup.com/v2",
            branchIdLabelAr = "معرّف الموقع (Location ID)",
            branchIdLabelEn = "Square Location ID",
            branchIdPlaceholder = "L9X8W7...",
            endpointPlaceholder = "https://connect.squareup.com/v2",
            authHeaderHint = "Bearer Access Token",
        ),
        PosProviderMeta(
            id = "lightspeed",
            displayName = "Lightspeed",
            labelAr = "لايت سبيد (Lightspeed)",
            labelEn = "Lightspeed",
            defaultBaseUrl = "https://api.lightspeedapp.com/API/V3",
            branchIdLabelAr = "معرّف الحساب / المتجر",
            branchIdLabelEn = "Account / Shop ID",
            branchIdPlaceholder = "shop_2201",
            endpointPlaceholder = "https://api.lightspeedapp.com/API/V3",
            authHeaderHint = "Bearer OAuth Token",
        ),
        PosProviderMeta(
            id = "odoo",
            displayName = "Odoo POS",
            labelAr = "أودو (Odoo POS)",
            labelEn = "Odoo POS",
            defaultBaseUrl = "https://your-company.odoo.com/api",
            branchIdLabelAr = "معرّف نقطة البيع / القاعدة",
            branchIdLabelEn = "POS Config / DB Name",
            branchIdPlaceholder = "pos_main",
            endpointPlaceholder = "https://your-company.odoo.com/api",
            authHeaderHint = "API Key / Bearer",
        ),
        PosProviderMeta(
            id = "shopify",
            displayName = "Shopify",
            labelAr = "شوبيفاي (Shopify POS)",
            labelEn = "Shopify",
            defaultBaseUrl = "https://your-store.myshopify.com/admin/api/2025-01",
            branchIdLabelAr = "معرّف الموقع (Location ID)",
            branchIdLabelEn = "Shopify Location ID",
            branchIdPlaceholder = "6849102",
            endpointPlaceholder = "https://your-store.myshopify.com/admin/api/2025-01",
            authHeaderHint = "X-Shopify-Access-Token",
        ),
        PosProviderMeta(
            id = "woocommerce",
            displayName = "WooCommerce",
            labelAr = "ووكومرس (WooCommerce)",
            labelEn = "WooCommerce",
            defaultBaseUrl = "https://your-store.com/wp-json/wc/v3",
            branchIdLabelAr = "معرّف المتجر / الفرع (اختياري)",
            branchIdLabelEn = "Store / Branch Code (optional)",
            branchIdPlaceholder = "main-branch",
            endpointPlaceholder = "https://your-store.com/wp-json/wc/v3",
            authHeaderHint = "Consumer Key / Bearer",
        ),
        PosProviderMeta(
            id = "custom",
            displayName = "Custom REST API",
            labelAr = "واجهة برمجية مخصصة (REST API)",
            labelEn = "Custom REST API",
            defaultBaseUrl = "https://api.your-pos.com/v1",
            branchIdLabelAr = "معرّف الفرع / المتجر",
            branchIdLabelEn = "Branch / Store ID",
            branchIdPlaceholder = "store_01",
            endpointPlaceholder = "https://api.your-pos.com/v1",
            authHeaderHint = "Bearer / X-API-Key",
        ),
    )

    fun getMeta(providerNameOrId: String?): PosProviderMeta {
        val q = providerNameOrId?.trim().orEmpty()
        return providers.firstOrNull {
            it.displayName.equals(q, ignoreCase = true) ||
                it.id.equals(q, ignoreCase = true)
        } ?: providers.first()
    }
}

enum class PlanTierId(
    val code: String,
    val rank: Int,
    val labelAr: String,
    val labelEn: String,
    val highlightsAr: List<String>,
    val highlightsEn: List<String>,
) {
    BRONZE(
        code = "bronze",
        rank = 0,
        labelAr = "الباقة البرونزية",
        labelEn = "Bronze Plan",
        highlightsAr = listOf("حساب منشأة وتصنيف أساسي", "استقبال الطلبات من المنصة", "ربط قناة إشعارات واحدة"),
        highlightsEn = listOf("Base store & catalog profile", "Platform order intake", "Single notification channel"),
    ),
    SILVER(
        code = "silver",
        rank = 1,
        labelAr = "الباقة الفضية",
        labelEn = "Silver Plan",
        highlightsAr = listOf("ربط مباشر مع نظام الكاشير (POS)", "فواتير ودفتر مالي متكامل", "إدارة المنتجات والعروض"),
        highlightsEn = listOf("Direct POS integration", "Full ledger & financial docs", "Products & offers management"),
    ),
    GOLD(
        code = "gold",
        rank = 2,
        labelAr = "الباقة الذهبية",
        labelEn = "Gold Plan",
        highlightsAr = listOf("وكيل ذكي متكامل للمبيعات", "تقارير وتسويات آلية فورية", "إدارة الشكاوى والمرتجعات"),
        highlightsEn = listOf("Full smart sales agent", "Automated settlements & reports", "Complaints & returns workflow"),
    ),
    PLATINUM(
        code = "platinum",
        rank = 3,
        labelAr = "الباقة البلاتينية",
        labelEn = "Platinum Plan",
        highlightsAr = listOf("كامل الصلاحيات وربط متعدد الفروع", "أولوية قصوى في البحث والدعم", "تسويات وميزات تشغيلية متقدمة"),
        highlightsEn = listOf("Full multi-branch permissions", "Top search & support priority", "Advanced settlement controls"),
    ),
    ;

    fun label(preferArabic: Boolean): String = if (preferArabic) labelAr else labelEn
    fun highlights(preferArabic: Boolean): List<String> = if (preferArabic) highlightsAr else highlightsEn

    companion object {
        fun fromCode(raw: String?): PlanTierId =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: SILVER
    }
}

enum class BillingCycle(
    val code: String,
    val months: Int,
    val discountPct: Int,
    val labelAr: String,
    val labelEn: String,
) {
    MONTHLY("monthly", 1, 0, "شهري (1 شهر)", "Monthly (1 mo)"),
    THREE_MONTHS("3_months", 3, 5, "3 شهور (خصم 5%)", "3 Months (-5%)"),
    SIX_MONTHS("6_months", 6, 10, "6 شهور (خصم 10%)", "6 Months (-10%)"),
    YEARLY("yearly", 12, 15, "سنوي (خصم 15%)", "Yearly (-15%)"),
    ;

    fun label(preferArabic: Boolean): String = if (preferArabic) labelAr else labelEn

    companion object {
        fun fromCode(raw: String?): BillingCycle =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: MONTHLY
    }
}

enum class SubscriptionPaymentMethod(val code: String) {
    PAYMENT_LINK("payment_link"),
    KNET("knet"),
    BANK_TRANSFER("bank_transfer"),
    CASH("cash"),
    ;

    val isInstantOnline: Boolean
        get() = this == PAYMENT_LINK || this == KNET

    companion object {
        fun fromCode(raw: String?): SubscriptionPaymentMethod =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PAYMENT_LINK
    }
}

data class TenantRecord(
    val id: String = "",
    val userId: String = "",
    val countryCode: String = "KW",
    val businessType: BusinessType = BusinessType.RESTAURANT,
    val businessName: String = "",
    val managerName: String = "",
    val managerCivilId: String = "",
    val commercialRegistration: String = "",
    val posProvider: String = "Foodics",
    val posEndpointUrl: String = PosProviderCatalog.providers.first().defaultBaseUrl,
    val posStoreId: String = "",
    val posApiKeyMasked: String = "",
    val allowReadProducts: Boolean = true,
    val allowReadCategories: Boolean = true,
    val allowReadOffers: Boolean = true,
    val whatsappBusinessNumber: String = "",
    val notificationEmail: String = "",
    val paymentMerchantId: String = "",
    val agentTokenMasked: String = "",
    val capReceiveOrders: Boolean = true,
    val capHandleReturns: Boolean = true,
    val capCollectPayments: Boolean = true,
    val capResolveComplaints: Boolean = true,
    val capNotifyCustomer: Boolean = true,
    val status: String = "active",
    val planTier: PlanTierId = PlanTierId.SILVER,
    val isActive: Boolean = true,
    val walletBalance: Double = 0.0,
    val paymentVerified: Boolean = true,
    val storeArea: String = "",
    val storeLogoUrl: String = "",
    val isStoreLinked: Boolean = false,
)

data class TenantOnboardingPayload(
    val countryCode: String,
    val businessType: BusinessType,
    val businessName: String,
    val managerName: String,
    val managerCivilId: String,
    val commercialRegistration: String,
    val posProvider: String = "Foodics",
    val posEndpointUrl: String = PosProviderCatalog.providers.first().defaultBaseUrl,
    val posStoreId: String = "",
    val posApiKey: String = "",
    val allowReadProducts: Boolean = true,
    val allowReadCategories: Boolean = true,
    val allowReadOffers: Boolean = true,
    val whatsappBusinessNumber: String = "",
    val notificationEmail: String = "",
    val paymentMerchantId: String = "",
    val agentApiToken: String = "",
    val capReceiveOrders: Boolean = true,
    val capHandleReturns: Boolean = true,
    val capCollectPayments: Boolean = true,
    val capResolveComplaints: Boolean = true,
    val capNotifyCustomer: Boolean = true,
    val planTier: PlanTierId = PlanTierId.BRONZE,
    val billingCycle: BillingCycle = BillingCycle.MONTHLY,
    val paymentMethod: SubscriptionPaymentMethod = SubscriptionPaymentMethod.PAYMENT_LINK,
    val paymentReference: String = "",
    val activateImmediately: Boolean = true,
)

data class PosConnectionTestResult(
    val ok: Boolean,
    val message: String,
    val httpCode: Int? = null,
    val itemCount: Int? = null,
    val availableCount: Int? = null,
    val previewSummary: String = "",
    val offerCount: Int? = null,
    val categoryCount: Int? = null,
    val groupSummary: String = "",
)
