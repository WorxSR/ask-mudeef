package com.example.data.remote

import com.example.data.model.CatalogItem
import com.example.data.model.CatalogType
import com.example.data.model.ChatCategoryCard
import com.example.data.model.CountryCurrencyMeta
import com.example.data.model.CountrySetting
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

interface SupabaseApiService {
    @GET("rest/v1/{table}")
    suspend fun fetchTable(
        @Path("table") tableName: String,
        @Query("select") select: String = "*",
        @Query("limit") limit: Int = 1000,
    ): Response<List<Map<String, Any?>>>

    @POST("rest/v1/rpc/{fn}")
    suspend fun callRpc(
        @Path("fn") functionName: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>,
        @retrofit2.http.Header("Authorization") authorization: String? = null,
    ): Response<Any?>

    @GET("rest/v1/{table}")
    suspend fun queryTable(
        @Path("table") tableName: String,
        @Query("select") select: String = "*",
        @Query("limit") limit: Int = 50,
        @retrofit2.http.QueryMap filters: Map<String, String> = emptyMap(),
        @retrofit2.http.Header("Authorization") authorization: String? = null,
    ): Response<List<Map<String, Any?>>>

    @Headers("Prefer: return=representation")
    @POST("rest/v1/orders")
    suspend fun createOrder(
        @Body payload: Map<String, @JvmSuppressWildcards Any?>,
        @retrofit2.http.Header("Authorization") authorization: String? = null,
    ): Response<List<Map<String, Any?>>>

    @Headers("Prefer: resolution=merge-duplicates,return=representation")
    @POST("rest/v1/{table}")
    suspend fun upsertRow(
        @Path("table") tableName: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>,
        @retrofit2.http.Header("Authorization") authorization: String? = null,
        @Query("on_conflict") onConflict: String? = null,
    ): Response<List<Map<String, Any?>>>
}

object SupabaseServiceFactory {
    fun create(credentials: SupabaseCredentials): SupabaseApiService {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val builder = original.newBuilder()
                    .header("apikey", credentials.anonKey)
                    .header("Accept", "application/json")
                if (original.header("Authorization").isNullOrBlank()) {
                    builder.header("Authorization", "Bearer ${credentials.anonKey}")
                }
                chain.proceed(builder.build())
            }
            .addInterceptor(logging)
            .build()

        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        return Retrofit.Builder()
            .baseUrl(credentials.normalizedBaseUrl)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(SupabaseApiService::class.java)
    }
}

object SupabaseRecordMapper {

    fun mapStoreRow(row: Map<String, Any?>, preferArabic: Boolean = false): CatalogItem? {
        val rawId = firstString(row, "id", "uuid") ?: return null
        val nameEn = firstString(row, "name_en", "name", "title").orEmpty()
        val nameAr = firstString(row, "name_ar", "title_ar").orEmpty()
        if (nameEn.isBlank() && nameAr.isBlank()) return null

        val rawType = firstString(row, "type").orEmpty().lowercase()
        val mappedType = when (rawType) {
            "restaurant" -> CatalogType.RESTAURANT
            "store", "shop", "retail" -> CatalogType.STORE
            "meal", "food" -> CatalogType.MEAL
            else -> CatalogType.SERVICE
        }

        val status = firstString(row, "status").orEmpty().lowercase()
        val isActive = if (status.isNotEmpty()) {
            status == "active" || status == "open" || status == "available"
        } else {
            firstBoolean(row, "is_available", "available", "is_active") ?: true
        }

        val areaEn = firstString(row, "area_en", "location", "city", "area").orEmpty()
        val areaAr = firstString(row, "area_ar").orEmpty()
        val area = if (preferArabic && areaAr.isNotBlank()) areaAr else areaEn.ifBlank { areaAr }

        val country = firstString(row, "country_code").orEmpty().uppercase().ifBlank { "KW" }
        val currency = firstString(row, "currency", "currency_code").orEmpty().ifBlank {
            when (country) {
                "KW" -> "KWD"
                "AE" -> "AED"
                "SA" -> "SAR"
                "BH" -> "BHD"
                "QA" -> "QAR"
                "OM" -> "OMR"
                "EG" -> "EGP"
                "JO" -> "JOD"
                else -> "KWD"
            }
        }

        val eta = firstDouble(row, "avg_eta_mins")?.toInt()
        val deliveryFee = firstDouble(row, "delivery_fee", "price")
        val minOrder = firstDouble(row, "min_order_amount")
        val fulfillment = firstString(row, "fulfillment_mode")
            ?.replace("_", " ")
            .orEmpty()

        val descriptionParts = buildList {
            if (eta != null) add("ETA ~${eta}m")
            if (minOrder != null) add("Min $minOrder $currency")
            if (fulfillment.isNotBlank()) add(fulfillment)
        }

        return CatalogItem(
            id = "store:$rawId",
            type = mappedType,
            name = nameEn.ifBlank { nameAr },
            nameAr = nameAr,
            category = firstString(row, "category", "pos_provider", "type").orEmpty(),
            description = firstString(row, "description", "description_ar")
                ?: descriptionParts.joinToString(" · "),
            price = deliveryFee,
            deliveryFee = deliveryFee,
            minOrderAmount = minOrder,
            avgEtaMins = eta,
            countryCode = country,
            currency = currency,
            rating = firstDouble(row, "rating", "stars"),
            imageUrl = firstString(row, "cover_url", "logo_url", "image_url", "image"),
            location = area,
            parentName = "",
            storeId = rawId,
            posProvider = firstString(row, "pos_provider").orEmpty(),
            posEndpointUrl = firstString(row, "pos_endpoint_url").orEmpty(),
            isAvailable = isActive,
            updatedAt = System.currentTimeMillis(),
        )
    }

    fun mapItemRow(
        row: Map<String, Any?>,
        storeNameById: Map<String, String> = emptyMap(),
        categoryNameById: Map<String, String> = emptyMap(),
    ): CatalogItem? {
        val rawId = firstString(row, "id", "uuid") ?: return null
        val nameEn = firstString(row, "name_en", "name", "title").orEmpty()
        val nameAr = firstString(row, "name_ar", "title_ar").orEmpty()
        if (nameEn.isBlank() && nameAr.isBlank()) return null

        val storeId = firstString(row, "store_id").orEmpty()
        val categoryId = firstString(row, "category_id").orEmpty()
        val rawType = firstString(row, "type", "item_type", "offering_kind").orEmpty().lowercase()
        val rawCategory = categoryId.takeIf { it.isNotBlank() }?.let { categoryNameById[it] }
            ?: firstString(row, "category", "category_name", "tag").orEmpty()
        val mappedType = when (rawType) {
            "service", "services" -> CatalogType.SERVICE
            "restaurant" -> CatalogType.RESTAURANT
            "store" -> CatalogType.STORE
            "product", "products", "retail", "merchandise", "stationery", "goods", "book", "books", "library", "supplies" -> CatalogType.PRODUCT
            "meal", "food", "dish", "drink", "beverage" -> CatalogType.MEAL
            else -> {
                val catLower = rawCategory.lowercase()
                if (catLower.contains("مكتب") || catLower.contains("قرطاس") || catLower.contains("كتب") ||
                    catLower.contains("stationery") || catLower.contains("office") || catLower.contains("book") ||
                    catLower.contains("supplies")
                ) {
                    CatalogType.PRODUCT
                } else {
                    CatalogType.MEAL
                }
            }
        }

        val status = firstString(row, "status").orEmpty().lowercase()
        val inStock = firstBoolean(row, "in_stock", "is_available", "available", "is_active")
        val isAvailable = when {
            inStock != null -> inStock
            status.isNotEmpty() -> status == "active" || status == "available"
            else -> true
        }

        val rawPrice = firstDouble(row, "price", "unit_price", "cost", "amount")
        val oldPrice = firstDouble(row, "old_price", "original_price", "compare_at_price", "regular_price")
        val explicitDiscounted = firstDouble(row, "discounted_price", "promo_price", "offer_price", "sale_price")
        val price: Double?
        val discounted: Double?
        if (oldPrice != null && rawPrice != null && oldPrice > rawPrice && rawPrice > 0.0) {
            price = oldPrice
            discounted = explicitDiscounted?.takeIf { it > 0.0 && it < oldPrice } ?: rawPrice
        } else {
            price = rawPrice ?: oldPrice
            discounted = explicitDiscounted?.takeIf { price == null || (it > 0.0 && it < price) }
        }

        return CatalogItem(
            id = "item:$rawId",
            type = mappedType,
            name = nameEn.ifBlank { nameAr },
            nameAr = nameAr,
            category = rawCategory,
            categoryId = categoryId,
            description = firstString(row, "description_ar", "description_en", "description", "desc", "details").orEmpty(),
            price = price,
            discountedPrice = discounted,
            countryCode = firstString(row, "country_code").orEmpty().uppercase().ifBlank { "KW" },
            currency = firstString(row, "currency", "currency_code").orEmpty().ifBlank { "KWD" },
            rating = firstDouble(row, "rating", "stars"),
            imageUrl = firstString(row, "image_url", "image", "photo_url", "thumbnail", "thumbnail_url", "cover_url"),
            location = firstString(row, "area_en", "area_ar", "location").orEmpty(),
            parentName = storeNameById[storeId]
                ?: firstString(row, "store_name", "restaurant_name").orEmpty(),
            storeId = storeId,
            externalSku = firstString(row, "external_sku", "sku").orEmpty(),
            calories = firstDouble(row, "calories")?.toInt(),
            stockLabel = firstString(row, "stock_label").orEmpty(),
            isAvailable = isAvailable,
            updatedAt = System.currentTimeMillis(),
        )
    }

    fun mapCategoryRow(
        row: Map<String, Any?>,
        storeNameById: Map<String, String> = emptyMap(),
        childCountByParent: Map<String, Int> = emptyMap(),
    ): ChatCategoryCard? {
        val rawId = firstString(row, "id", "uuid") ?: return null
        val nameEn = firstString(row, "name_en", "name", "title").orEmpty()
        val nameAr = firstString(row, "name_ar", "title_ar").orEmpty()
        if (nameEn.isBlank() && nameAr.isBlank()) return null

        val storeId = firstString(row, "store_id").orEmpty()
        val parentId = firstString(row, "parent_id", "parent_category_id").orEmpty()
        return ChatCategoryCard(
            id = rawId,
            name = nameEn.ifBlank { nameAr },
            nameAr = nameAr,
            storeId = storeId,
            storeName = storeNameById[storeId].orEmpty(),
            parentId = parentId,
            childCount = childCountByParent[rawId] ?: 0,
        )
    }

    fun mapCountrySettingRow(row: Map<String, Any?>): CountrySetting? {
        val rawCode = firstString(row, "country_code", "code", "iso_code", "iso2")
            ?.uppercase()
            ?.takeIf { it.length == 2 }
            ?: return null

        val defaults = CountryCurrencyMeta.forCountry(rawCode)
        val isActive = when {
            row.containsKey("is_active") -> firstBoolean(row, "is_active") ?: true
            row.containsKey("active") -> firstBoolean(row, "active") ?: true
            row.containsKey("enabled") -> firstBoolean(row, "enabled") ?: true
            row.containsKey("status") -> {
                val st = firstString(row, "status").orEmpty().lowercase()
                st.isEmpty() || st == "active" || st == "enabled" || st == "open"
            }
            else -> true
        }

        val nameEn = firstString(row, "country_name_en", "name_en", "name", "country_name")
            ?: when (rawCode) {
                "KW" -> "Kuwait"
                "SA" -> "Saudi Arabia"
                "AE" -> "United Arab Emirates"
                "BH" -> "Bahrain"
                "QA" -> "Qatar"
                "OM" -> "Oman"
                "EG" -> "Egypt"
                "JO" -> "Jordan"
                else -> rawCode
            }
        val nameAr = firstString(row, "country_name_ar", "name_ar")
            ?: when (rawCode) {
                "KW" -> "الكويت"
                "SA" -> "السعودية"
                "AE" -> "الإمارات"
                "BH" -> "البحرين"
                "QA" -> "قطر"
                "OM" -> "عُمان"
                "EG" -> "مصر"
                "JO" -> "الأردن"
                else -> nameEn
            }

        val flagEmoji = firstString(row, "flag_emoji", "flag", "emoji")
            ?.takeIf { it.isNotBlank() }
            ?: CountrySetting.flagForCountryCode(rawCode)

        val currencyCode = firstString(row, "currency_code", "currency")
            ?.uppercase()
            ?: defaults.currencyCode
        val currencySymbolEn = firstString(row, "currency_symbol_en", "currency_symbol")
            ?: currencyCode
        val currencySymbolAr = firstString(row, "currency_symbol_ar")
            ?: defaults.currencySymbolAr
        val decimals = firstDouble(row, "currency_decimals", "decimals")?.toInt()?.coerceIn(0, 3)
            ?: defaults.currencyDecimals

        val dialCode = firstString(row, "dial_code", "phone_code", "calling_code").orEmpty()
        val defaultArea = firstString(row, "default_area", "default_city", "capital").orEmpty()
        val deliveryFee = firstDouble(row, "delivery_fee", "default_delivery_fee")
        val minOrder = firstDouble(row, "min_order_amount", "min_order")
        val vatPercent = firstDouble(row, "vat_pct", "vat_percent", "vat_rate", "tax_rate", "tax_percent")
        val conciergeFeePercent = firstDouble(row, "concierge_fee_percent", "service_fee_percent")
        val supportPhone = firstString(row, "support_phone", "whatsapp", "customer_care_phone").orEmpty()

        val rawPaymentMethods = parseStringList(row["payment_methods"] ?: row["enabled_payment_methods"])
            .map { com.example.data.model.PaymentMethodOption.normalizeCode(it) }
            .filter { it.isNotEmpty() }
            .ifEmpty { defaults.paymentMethods }

        val rawInstallmentProviders = parseStringList(
            row["installment_providers"]
                ?: row["installment_methods"]
                ?: row["installment_options"]
                ?: row["bnpl_providers"],
        )
            .map { com.example.data.model.PaymentMethodOption.normalizeCode(it) }
            .filter { it.isNotEmpty() }
            .toMutableList()

        if (firstBoolean(row, "valu_enabled", "allow_valu") == true && "valu" !in rawInstallmentProviders) {
            rawInstallmentProviders.add("valu")
        }
        if (firstBoolean(row, "souhoola_enabled", "allow_souhoola") == true && "souhoola" !in rawInstallmentProviders) {
            rawInstallmentProviders.add("souhoola")
        }

        val installmentsEnabledFlag = firstBoolean(
            row,
            "installments_enabled",
            "supports_installments",
            "allow_installments",
            "bnpl_enabled",
        )
        val mergedPaymentMethods = buildList {
            rawPaymentMethods.forEach { if (it !in this) add(it) }
            if (installmentsEnabledFlag != false) {
                rawInstallmentProviders.forEach { if (it !in this) add(it) }
                if (firstBoolean(row, "paymob_enabled", "allow_paymob") == true && "paymob" !in this) {
                    add("paymob")
                }
                if (firstBoolean(row, "instapay_enabled", "allow_instapay") == true && "instapay" !in this) {
                    add("instapay")
                }
            }
        }.filterNot { code ->
            installmentsEnabledFlag == false && com.example.data.model.PaymentMethodOption.isInstallmentCode(code)
        }

        val termsUrl = firstString(row, "terms_url", "terms_of_service_url", "tos_url", "terms_link").orEmpty()
        val refundUrl = firstString(row, "refund_url", "refund_policy_url", "returns_url", "refund_link").orEmpty()
        val privacyUrl = firstString(row, "privacy_url", "privacy_policy_url", "privacy_link").orEmpty()
        val termsContentAr = firstString(row, "terms_ar", "terms_content_ar", "terms_of_service_ar").orEmpty()
        val termsContentEn = firstString(row, "terms_en", "terms_content_en", "terms_content", "terms_of_service").orEmpty()
        val refundContentAr = firstString(row, "refund_ar", "refund_policy_ar", "refund_content_ar").orEmpty()
        val refundContentEn = firstString(row, "refund_en", "refund_policy_en", "refund_policy", "refund_content").orEmpty()
        val privacyContentAr = firstString(row, "privacy_ar", "privacy_content_ar", "privacy_policy_ar").orEmpty()
        val privacyContentEn = firstString(row, "privacy_en", "privacy_content_en", "privacy_policy", "privacy_content").orEmpty()
        val legalEntity = firstString(row, "legal_entity", "company_name", "operator_name").orEmpty()
        val governingLaw = firstString(row, "governing_law", "jurisdiction").orEmpty()
        val partnerUrl = firstString(
            row,
            "partner_url",
            "establishment_url",
            "merchant_url",
            "join_url",
            "join_partner_url",
            "join_establishment_url",
            "business_signup_url",
            "partner_signup_url",
            "vendor_url",
        ).orEmpty()
        val paymentGateway = firstString(row, "payment_gateway", "default_payment_gateway").orEmpty()
        val paymentGatewayLabelAr = firstString(row, "payment_gateway_label_ar", "gateway_label_ar").orEmpty()
        val paymentGatewayLabelEn = firstString(row, "payment_gateway_label_en", "gateway_label_en").orEmpty()
        val nationalIdLabelAr = firstString(row, "national_id_label_ar", "civil_id_label_ar").orEmpty()
        val nationalIdLabelEn = firstString(row, "national_id_label_en", "civil_id_label_en").orEmpty()
        val nationalIdRegex = firstString(row, "national_id_regex", "national_id_pattern", "civil_id_regex").orEmpty()
        val nationalIdLength = firstDouble(row, "national_id_length", "civil_id_length")?.toInt()?.takeIf { it > 0 }
        val nationalIdHintAr = firstString(row, "national_id_hint_ar", "civil_id_hint_ar").orEmpty()
        val nationalIdHintEn = firstString(row, "national_id_hint_en", "civil_id_hint_en").orEmpty()
        val nationalIdPlaceholderAr = firstString(row, "national_id_placeholder_ar", "civil_id_placeholder_ar").orEmpty()
        val nationalIdPlaceholderEn = firstString(row, "national_id_placeholder_en", "civil_id_placeholder_en").orEmpty()
        val planBronzePrice = firstDouble(row, "plan_bronze_price")
        val planSilverPrice = firstDouble(row, "plan_silver_price")
        val planGoldPrice = firstDouble(row, "plan_gold_price")
        val planPlatinumPrice = firstDouble(row, "plan_platinum_price")

        val knownKeys = setOf(
            "id", "uuid", "created_at", "updated_at",
            "country_code", "code", "iso_code", "iso2",
            "country_name_en", "name_en", "name", "country_name",
            "country_name_ar", "name_ar",
            "flag_emoji", "flag", "emoji",
            "currency_code", "currency",
            "currency_symbol_en", "currency_symbol", "currency_symbol_ar",
            "currency_decimals", "decimals",
            "dial_code", "phone_code", "calling_code",
            "default_area", "default_city", "capital",
            "delivery_fee", "default_delivery_fee",
            "min_order_amount", "min_order",
            "vat_pct", "vat_percent", "vat_rate", "tax_rate", "tax_percent",
            "concierge_fee_percent", "service_fee_percent",
            "support_phone", "whatsapp", "customer_care_phone",
            "payment_methods", "enabled_payment_methods",
            "installment_providers", "installment_methods", "installment_options", "bnpl_providers",
            "installments_enabled", "supports_installments", "allow_installments", "bnpl_enabled",
            "valu_enabled", "allow_valu", "souhoola_enabled", "allow_souhoola",
            "paymob_enabled", "allow_paymob", "instapay_enabled", "allow_instapay",
            "is_active", "active", "enabled", "status",
            "terms_url", "terms_of_service_url", "tos_url", "terms_link",
            "refund_url", "refund_policy_url", "returns_url", "refund_link",
            "privacy_url", "privacy_policy_url", "privacy_link",
            "terms_ar", "terms_content_ar", "terms_of_service_ar",
            "terms_en", "terms_content_en", "terms_content", "terms_of_service",
            "refund_ar", "refund_policy_ar", "refund_content_ar",
            "refund_en", "refund_policy_en", "refund_policy", "refund_content",
            "privacy_ar", "privacy_content_ar", "privacy_policy_ar",
            "privacy_en", "privacy_content_en", "privacy_policy", "privacy_content",
            "legal_entity", "company_name", "operator_name",
            "governing_law", "jurisdiction",
            "partner_url", "establishment_url", "merchant_url",
            "join_url", "join_partner_url", "join_establishment_url",
            "business_signup_url", "partner_signup_url", "vendor_url",
            "payment_gateway", "default_payment_gateway",
            "payment_gateway_label_ar", "gateway_label_ar",
            "payment_gateway_label_en", "gateway_label_en",
            "national_id_label_ar", "civil_id_label_ar",
            "national_id_label_en", "civil_id_label_en",
            "national_id_regex", "national_id_pattern", "civil_id_regex",
            "national_id_length", "civil_id_length",
            "national_id_hint_ar", "civil_id_hint_ar",
            "national_id_hint_en", "civil_id_hint_en",
            "national_id_placeholder_ar", "civil_id_placeholder_ar",
            "national_id_placeholder_en", "civil_id_placeholder_en",
            "plan_bronze_price", "plan_silver_price", "plan_gold_price", "plan_platinum_price",
        )
        val extras = buildMap {
            row.forEach { (k, v) ->
                if (k !in knownKeys && v != null) {
                    val str = v.toString().trim()
                    if (str.isNotEmpty() && str != "null") {
                        put(k, str)
                    }
                }
            }
        }

        return CountrySetting(
            id = firstString(row, "id", "uuid") ?: rawCode.lowercase(),
            countryCode = rawCode,
            nameEn = nameEn,
            nameAr = nameAr,
            flagEmoji = flagEmoji,
            currencyCode = currencyCode,
            currencySymbolEn = currencySymbolEn,
            currencySymbolAr = currencySymbolAr,
            currencyDecimals = decimals,
            dialCode = dialCode,
            defaultArea = defaultArea,
            defaultDeliveryFee = deliveryFee,
            minOrderAmount = minOrder,
            vatPercent = vatPercent,
            conciergeFeePercent = conciergeFeePercent,
            supportPhone = supportPhone,
            paymentMethods = mergedPaymentMethods,
            installmentProviders = rawInstallmentProviders,
            installmentsEnabled = installmentsEnabledFlag,
            isActive = isActive,
            termsUrl = termsUrl,
            refundUrl = refundUrl,
            privacyUrl = privacyUrl,
            termsContentAr = termsContentAr,
            termsContentEn = termsContentEn,
            refundContentAr = refundContentAr,
            refundContentEn = refundContentEn,
            privacyContentAr = privacyContentAr,
            privacyContentEn = privacyContentEn,
            legalEntity = legalEntity,
            governingLaw = governingLaw,
            partnerUrl = partnerUrl,
            paymentGateway = paymentGateway,
            paymentGatewayLabelAr = paymentGatewayLabelAr,
            paymentGatewayLabelEn = paymentGatewayLabelEn,
            nationalIdLabelAr = nationalIdLabelAr,
            nationalIdLabelEn = nationalIdLabelEn,
            nationalIdRegex = nationalIdRegex,
            nationalIdLength = nationalIdLength,
            nationalIdHintAr = nationalIdHintAr,
            nationalIdHintEn = nationalIdHintEn,
            nationalIdPlaceholderAr = nationalIdPlaceholderAr,
            nationalIdPlaceholderEn = nationalIdPlaceholderEn,
            planBronzePrice = planBronzePrice,
            planSilverPrice = planSilverPrice,
            planGoldPrice = planGoldPrice,
            planPlatinumPrice = planPlatinumPrice,
            extraSettings = extras,
        )
    }

    private fun parseStringList(raw: Any?): List<String> = when (raw) {
        is List<*> -> raw.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() && s != "null" } }
        is String -> raw.removePrefix("[").removeSuffix("]")
            .split(",")
            .map { it.trim().trim('"', '\'') }
            .filter { it.isNotEmpty() && it != "null" }
        else -> emptyList()
    }

    private fun firstString(row: Map<String, Any?>, vararg keys: String): String? {
        for (key in keys) {
            val value = row[key]?.toString()?.trim()
            if (!value.isNullOrEmpty() && value != "null") return value
        }
        return null
    }

    private fun firstDouble(row: Map<String, Any?>, vararg keys: String): Double? {
        for (key in keys) {
            val raw = row[key] ?: continue
            when (raw) {
                is Number -> return raw.toDouble()
                is String -> raw.toDoubleOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun firstBoolean(row: Map<String, Any?>, vararg keys: String): Boolean? {
        for (key in keys) {
            val raw = row[key] ?: continue
            when (raw) {
                is Boolean -> return raw
                is String -> {
                    if (raw.equals("true", ignoreCase = true)) return true
                    if (raw.equals("false", ignoreCase = true)) return false
                }
                is Number -> return raw.toInt() != 0
            }
        }
        return null
    }
}
