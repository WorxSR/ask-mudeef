package com.example.data.repository

import com.example.data.model.BusinessType
import com.example.data.model.CatalogImportParseResult
import com.example.data.model.CatalogImportSource
import com.example.data.model.CatalogItem
import com.example.data.model.DuplicateResolution
import com.example.data.model.PlanTierId
import com.example.data.model.PosConnectionTestResult
import com.example.data.model.PosProviderCatalog
import com.example.data.model.TenantOnboardingPayload
import com.example.data.model.TenantRecord
import com.example.data.model.UserSession
import com.example.data.remote.SupabaseApiService
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseCredentials
import com.example.data.remote.SupabaseServiceFactory
import com.example.data.util.CatalogImportParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

class TenantOnboardingRepository(
    private val credentialsProvider: () -> SupabaseCredentials = { SupabaseConfig.current() },
    private val apiServiceFactory: (SupabaseCredentials) -> SupabaseApiService = { SupabaseServiceFactory.create(it) },
    private val posHttpProbe: suspend (provider: String, url: String, branchId: String, apiKey: String?) -> Pair<Int, String> = { provider, url, branchId, apiKey ->
        defaultPosHttpProbe(provider, url, branchId, apiKey)
    },
    private val posBodyFetcher: suspend (provider: String, url: String, branchId: String, apiKey: String?) -> Triple<Int, String, String> = { provider, url, branchId, apiKey ->
        defaultPosBodyFetch(provider, url, branchId, apiKey)
    },
) {
    suspend fun fetchExistingTenant(
        userId: String,
        userAccessToken: String?,
        ownerProfileId: String = userId,
        preferArabic: Boolean = true,
    ): TenantRecord? {
        val cleanProfileId = ownerProfileId.ifBlank { userId }.trim()
        val cleanUserId = userId.trim()
        if (cleanProfileId.isBlank() && cleanUserId.isBlank()) return null
        val creds = credentialsProvider()
        if (!creds.isConfigured) return null

        return try {
            withContext(Dispatchers.IO) {
                val api = apiServiceFactory(creds)
                val bearerHeader = userAccessToken?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }

                val storeRow = queryLinkedStoreRowsPrimary(
                    api = api,
                    ownerProfileId = cleanProfileId,
                    authUserId = cleanUserId,
                    bearerHeader = bearerHeader,
                ).firstOrNull()
                val tenantRow = queryExistingTenantRows(
                    api = api,
                    ownerProfileId = cleanProfileId,
                    authUserId = cleanUserId,
                    userEmail = "",
                    bearerHeader = bearerHeader,
                ).firstOrNull()

                when {
                    storeRow != null -> mapStoreRowToTenantRecord(
                        storeRow = storeRow,
                        tenantOverlay = tenantRow?.let { mapTenantRow(it) },
                        fallbackOwnerId = cleanProfileId.ifBlank { cleanUserId },
                        preferArabic = preferArabic,
                    )
                    tenantRow != null -> mapTenantRow(tenantRow)
                    else -> null
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchLinkedTenants(
        userId: String,
        userAccessToken: String?,
        ownerProfileId: String = userId,
        userEmail: String = "",
        preferArabic: Boolean = true,
    ): List<TenantRecord> {
        val cleanProfileId = ownerProfileId.ifBlank { userId }.trim()
        val cleanUserId = userId.trim()
        val cleanEmail = userEmail.trim()
        if (cleanProfileId.isBlank() && cleanUserId.isBlank() && cleanEmail.isBlank()) return emptyList()
        val creds = credentialsProvider()
        if (!creds.isConfigured) return emptyList()

        return try {
            withContext(Dispatchers.IO) {
                val api = apiServiceFactory(creds)
                val bearerHeader = userAccessToken?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }

                val storeRows = queryAllLinkedStoreRows(
                    api = api,
                    ownerProfileId = cleanProfileId,
                    authUserId = cleanUserId,
                    userEmail = cleanEmail,
                    bearerHeader = bearerHeader,
                )
                val tenantRows = queryExistingTenantRows(
                    api = api,
                    ownerProfileId = cleanProfileId,
                    authUserId = cleanUserId,
                    userEmail = cleanEmail,
                    bearerHeader = bearerHeader,
                )
                val mappedTenants = tenantRows.map { mapTenantRow(it) }
                val matchedTenantIds = mutableSetOf<String>()

                val storeBackedRecords = storeRows.map { storeRow ->
                    val storeId = str(storeRow, "id", "uuid")
                    val storeOwner = str(storeRow, "owner_id", "user_id")
                    val overlay = mappedTenants.firstOrNull { t ->
                        (storeId.isNotBlank() && (t.id == storeId || t.posStoreId == storeId))
                    } ?: if (storeRows.size == 1 && mappedTenants.size == 1) {
                        mappedTenants.firstOrNull { t ->
                            t.userId == storeOwner || t.userId == cleanProfileId || t.userId == cleanUserId
                        }
                    } else {
                        null
                    }
                    if (overlay != null) {
                        matchedTenantIds += overlay.id.ifBlank { overlay.posStoreId.ifBlank { overlay.businessName } }
                    }
                    mapStoreRowToTenantRecord(
                        storeRow = storeRow,
                        tenantOverlay = overlay,
                        fallbackOwnerId = cleanProfileId.ifBlank { cleanUserId },
                        preferArabic = preferArabic,
                    )
                }

                val remainingTenants = mappedTenants.filterNot { t ->
                    val key = t.id.ifBlank { t.posStoreId.ifBlank { t.businessName } }
                    key in matchedTenantIds || storeBackedRecords.any { s ->
                        (t.id.isNotBlank() && (s.id == t.id || s.posStoreId == t.id)) ||
                            (t.businessName.isNotBlank() && s.businessName.equals(t.businessName, ignoreCase = true))
                    }
                }

                (storeBackedRecords + remainingTenants)
                    .distinctBy { record ->
                        record.id.ifBlank { record.posStoreId.ifBlank { record.businessName.lowercase() } }
                    }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun queryLinkedStoreRowsPrimary(
        api: SupabaseApiService,
        ownerProfileId: String,
        authUserId: String,
        bearerHeader: String?,
    ): List<Map<String, Any?>> {
        if (ownerProfileId.isNotBlank()) {
            val byOwnerProfile = runCatching {
                api.queryTable(
                    tableName = "stores",
                    filters = mapOf("owner_id" to "eq.$ownerProfileId"),
                    limit = 50,
                    authorization = bearerHeader,
                )
            }.getOrNull()
            if (byOwnerProfile != null && byOwnerProfile.isSuccessful) {
                val rows = byOwnerProfile.body().orEmpty()
                if (rows.isNotEmpty()) return rows
            }
        }
        if (authUserId.isNotBlank() && authUserId != ownerProfileId) {
            val byAuthOwner = runCatching {
                api.queryTable(
                    tableName = "stores",
                    filters = mapOf("owner_id" to "eq.$authUserId"),
                    limit = 50,
                    authorization = bearerHeader,
                )
            }.getOrNull()
            if (byAuthOwner != null && byAuthOwner.isSuccessful) {
                val rows = byAuthOwner.body().orEmpty()
                if (rows.isNotEmpty()) return rows
            }
        }
        return emptyList()
    }

    private suspend fun queryAllLinkedStoreRows(
        api: SupabaseApiService,
        ownerProfileId: String,
        authUserId: String,
        userEmail: String,
        bearerHeader: String?,
    ): List<Map<String, Any?>> {
        val collected = linkedMapOf<String, Map<String, Any?>>()
        fun addRows(rows: List<Map<String, Any?>>) {
            rows.forEachIndexed { idx, row ->
                val key = str(row, "id", "uuid").ifBlank {
                    str(row, "name_en", "name_ar", "name").ifBlank { "row_${collected.size}_$idx" }
                }
                if (!collected.containsKey(key)) {
                    collected[key] = row
                }
            }
        }

        val candidateIds = listOf(ownerProfileId, authUserId).filter { it.isNotBlank() }.distinct()
        for (idCol in listOf("owner_id", "user_id")) {
            for (idVal in candidateIds) {
                val res = runCatching {
                    api.queryTable(
                        tableName = "stores",
                        filters = mapOf(idCol to "eq.$idVal"),
                        limit = 50,
                        authorization = bearerHeader,
                    )
                }.getOrNull()
                if (res != null && res.isSuccessful) {
                    addRows(res.body().orEmpty())
                }
            }
        }

        if (userEmail.isNotBlank()) {
            for (emailCol in listOf("email", "notification_email", "owner_email", "manager_email")) {
                val res = runCatching {
                    api.queryTable(
                        tableName = "stores",
                        filters = mapOf(emailCol to "ilike.$userEmail"),
                        limit = 50,
                        authorization = bearerHeader,
                    )
                }.getOrNull()
                if (res != null && res.isSuccessful) {
                    addRows(res.body().orEmpty())
                }
            }
        }

        return collected.values.toList()
    }

    private suspend fun queryExistingTenantRows(
        api: SupabaseApiService,
        ownerProfileId: String,
        authUserId: String,
        userEmail: String,
        bearerHeader: String?,
    ): List<Map<String, Any?>> {
        val collected = linkedMapOf<String, Map<String, Any?>>()
        fun addRows(rows: List<Map<String, Any?>>) {
            rows.forEachIndexed { idx, row ->
                val key = str(row, "id", "uuid").ifBlank {
                    str(row, "business_name").ifBlank { "tenant_${collected.size}_$idx" }
                }
                if (!collected.containsKey(key)) {
                    collected[key] = row
                }
            }
        }

        val candidateIds = listOf(ownerProfileId, authUserId).filter { it.isNotBlank() }.distinct()
        for (idCol in listOf("user_id", "owner_id")) {
            for (id in candidateIds) {
                val res = runCatching {
                    api.queryTable(
                        tableName = "tenants",
                        filters = mapOf(idCol to "eq.$id"),
                        limit = 50,
                        authorization = bearerHeader,
                    )
                }.getOrNull()
                if (res != null && res.isSuccessful) {
                    addRows(res.body().orEmpty())
                }
            }
        }
        if (userEmail.isNotBlank()) {
            for (emailCol in listOf("notification_email", "email")) {
                val res = runCatching {
                    api.queryTable(
                        tableName = "tenants",
                        filters = mapOf(emailCol to "ilike.$userEmail"),
                        limit = 50,
                        authorization = bearerHeader,
                    )
                }.getOrNull()
                if (res != null && res.isSuccessful) {
                    addRows(res.body().orEmpty())
                }
            }
        }
        return collected.values.toList()
    }

    suspend fun testPosConnection(
        provider: String,
        baseUrl: String,
        branchId: String,
        apiKey: String?,
        preferArabic: Boolean,
    ): PosConnectionTestResult {
        val cleanUrl = baseUrl.trim()
        val validUrl = runCatching {
            val uri = URI(cleanUrl)
            (uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("http", ignoreCase = true)) &&
                !uri.host.isNullOrBlank()
        }.getOrDefault(false)

        if (!validUrl) {
            return PosConnectionTestResult(
                ok = false,
                message = if (preferArabic) {
                    "رابط نقطة البيع غير صالح. أدخل رابطاً يبدأ بـ https:// أو http://."
                } else {
                    "Invalid POS endpoint URL. Enter a valid https:// or http:// URL."
                },
            )
        }

        return try {
            withContext(Dispatchers.IO) {
                val (code, detail) = posHttpProbe(provider, cleanUrl, branchId.trim(), apiKey?.trim())
                if (code in 200..299) {
                    PosConnectionTestResult(
                        ok = true,
                        message = if (preferArabic) {
                            "تم الاتصال بنجاح بـ $provider (HTTP $code)"
                        } else {
                            "Connected successfully to $provider (HTTP $code)"
                        },
                    )
                } else {
                    val hint = detail.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
                    PosConnectionTestResult(
                        ok = false,
                        message = if (preferArabic) {
                            "فشل التحقق من الاتصال مع $provider (HTTP $code)$hint"
                        } else {
                            "POS connection check returned HTTP $code$hint"
                        },
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PosConnectionTestResult(
                ok = false,
                message = e.message?.takeIf { it.isNotBlank() } ?: if (preferArabic) {
                    "تعذر الوصول إلى خادم نقطة البيع."
                } else {
                    "Unable to reach POS endpoint."
                },
            )
        }
    }

    suspend fun fetchLivePosCatalog(
        provider: String,
        baseUrl: String,
        branchId: String,
        apiKey: String?,
        existingItems: List<CatalogItem> = emptyList(),
        duplicateResolution: DuplicateResolution = DuplicateResolution.SKIP,
        preferArabic: Boolean = true,
    ): CatalogImportParseResult {
        val cleanUrl = baseUrl.trim()
        val validUrl = runCatching {
            val uri = URI(cleanUrl)
            (uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("http", ignoreCase = true)) &&
                !uri.host.isNullOrBlank()
        }.getOrDefault(false)

        if (!validUrl) {
            val err = if (preferArabic) {
                "رابط مكتبة المنتجات / نقطة البيع غير صالح. يجب أن يبدأ بـ https:// أو http://."
            } else {
                "Invalid POS / Library endpoint URL. Must start with https:// or http://."
            }
            return CatalogImportParseResult(
                source = CatalogImportSource.POS_URL,
                sourceLabel = cleanUrl,
                httpError = err,
                errors = listOf(err),
            )
        }

        return try {
            withContext(Dispatchers.IO) {
                val (code, detail, body) = posBodyFetcher(provider, cleanUrl, branchId.trim(), apiKey?.trim())
                if (code !in 200..299) {
                    val hint = detail.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
                    val err = if (preferArabic) {
                        "فشل جلب المنتجات من $provider (HTTP $code)$hint"
                    } else {
                        "POS endpoint returned HTTP $code$hint"
                    }
                    return@withContext CatalogImportParseResult(
                        source = CatalogImportSource.POS_URL,
                        sourceLabel = cleanUrl,
                        httpCode = code,
                        httpError = err,
                        errors = listOf(err),
                    )
                }

                if (body.isBlank()) {
                    val err = if (preferArabic) {
                        "تم الاتصال (HTTP $code) لكن الاستجابة فارغة ولا تحتوي على منتجات."
                    } else {
                        "Connected (HTTP $code) but response body is empty with no products."
                    }
                    return@withContext CatalogImportParseResult(
                        source = CatalogImportSource.POS_URL,
                        sourceLabel = cleanUrl,
                        httpCode = code,
                        httpError = err,
                        errors = listOf(err),
                    )
                }

                CatalogImportParser.parseAutoText(
                    rawText = body,
                    source = CatalogImportSource.POS_URL,
                    sourceLabel = cleanUrl,
                    existingItems = existingItems,
                    duplicateResolution = duplicateResolution,
                    preferArabic = preferArabic,
                ).copy(httpCode = code)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val err = e.message?.takeIf { it.isNotBlank() } ?: if (preferArabic) {
                "تعذر الاتصال برابط المكتبة لسحب المنتجات."
            } else {
                "Unable to fetch live catalog from the endpoint."
            }
            CatalogImportParseResult(
                source = CatalogImportSource.POS_URL,
                sourceLabel = cleanUrl,
                httpError = err,
                errors = listOf(err),
            )
        }
    }

    suspend fun inspectPosLibraryCatalog(
        provider: String,
        baseUrl: String,
        branchId: String,
        apiKey: String?,
        existingItems: List<CatalogItem> = emptyList(),
        duplicateResolution: DuplicateResolution = DuplicateResolution.SKIP,
        preferArabic: Boolean = true,
    ): Pair<PosConnectionTestResult, CatalogImportParseResult> {
        val parsed = fetchLivePosCatalog(
            provider = provider,
            baseUrl = baseUrl,
            branchId = branchId,
            apiKey = apiKey,
            existingItems = existingItems,
            duplicateResolution = duplicateResolution,
            preferArabic = preferArabic,
        )
        val uniqueCandidates = parsed.candidates.filterNot { it.duplicateWithinBatch }
        val total = uniqueCandidates.size
        val available = uniqueCandidates.count { it.draft.isAvailable }
        val offerCount = parsed.offerCount
        val categoryCount = parsed.categoryCount
        val dupCount = parsed.candidates.count { it.isDuplicate || it.duplicateWithinBatch }
        val sampleNames = parsed.candidates.take(3).joinToString(" · ") {
            if (preferArabic) it.draft.nameAr.ifBlank { it.draft.nameEn } else it.draft.nameEn.ifBlank { it.draft.nameAr }
        }
        val groupSummary = parsed.groupDescriptions.entries.take(3).joinToString(" · ") { (k, v) ->
            "$k: $v"
        }

        val testResult = when {
            parsed.httpError != null -> PosConnectionTestResult(
                ok = false,
                message = parsed.httpError,
                httpCode = parsed.httpCode,
            )
            total == 0 -> {
                val parseErr = parsed.errors.firstOrNull().orEmpty()
                PosConnectionTestResult(
                    ok = false,
                    message = if (preferArabic) {
                        "الرابط متصل (HTTP ${parsed.httpCode ?: 200}) لكن لم يتم العثور على منتجات صالحة للمراجعة. ${parseErr}".trim()
                    } else {
                        "Endpoint reachable (HTTP ${parsed.httpCode ?: 200}), but no valid products were parsed. ${parseErr}".trim()
                    },
                    httpCode = parsed.httpCode,
                    itemCount = 0,
                    availableCount = 0,
                    offerCount = 0,
                    categoryCount = 0,
                )
            }
            else -> {
                val msg = if (preferArabic) {
                    "تم فحص الرابط بنجاح ✓ · $total صنف ($available متاح، $offerCount عرض، $categoryCount تصنيف، $dupCount مكرر)"
                } else {
                    "Verified live library ✓ · $total items ($available available, $offerCount offers, $categoryCount categories, $dupCount duplicates)"
                }
                PosConnectionTestResult(
                    ok = true,
                    message = msg,
                    httpCode = parsed.httpCode,
                    itemCount = total,
                    availableCount = available,
                    previewSummary = sampleNames,
                    offerCount = offerCount,
                    categoryCount = categoryCount,
                    groupSummary = groupSummary,
                )
            }
        }
        return testResult to parsed
    }

    suspend fun submitTenantOnboarding(
        payload: TenantOnboardingPayload,
        user: UserSession?,
        preferArabic: Boolean,
    ): Result<TenantRecord> {
        if (user == null || user.userId.isBlank()) {
            return Result.failure(
                IllegalStateException(
                    if (preferArabic) {
                        "يرجى تسجيل الدخول بحسابك أولاً لحفظ ملف المنشأة."
                    } else {
                        "Please sign in first to save your establishment profile."
                    },
                ),
            )
        }

        val creds = credentialsProvider()
        if (!creds.isConfigured) {
            return Result.failure(
                IllegalStateException(
                    if (preferArabic) {
                        "الربط مع السحابة غير مهيأ حالياً لحفظ تسجيل المنشأة."
                    } else {
                        "Backend service is not configured yet to save establishment onboarding."
                    },
                ),
            )
        }

        return try {
            withContext(Dispatchers.IO) {
                val api = apiServiceFactory(creds)
                val bearerHeader = user.accessToken.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
                val body = buildMap<String, Any?> {
                    put("user_id", user.userId)
                    put("country_code", payload.countryCode.trim().uppercase())
                    put("business_type", payload.businessType.code)
                    put("business_name", payload.businessName.trim())
                    put("manager_name", payload.managerName.trim())
                    if (payload.managerCivilId.isNotBlank()) {
                        put("manager_civil_id", payload.managerCivilId.trim())
                    }
                    put("commercial_registration", payload.commercialRegistration.trim())
                    put("pos_provider", payload.posProvider.trim())
                    put("pos_endpoint_url", payload.posEndpointUrl.trim())
                    put("pos_store_id", payload.posStoreId.trim())
                    if (payload.posApiKey.isNotBlank()) {
                        put("pos_api_key", payload.posApiKey.trim())
                        put("pos_api_key_masked", maskSecret(payload.posApiKey.trim()))
                    }
                    put("allow_read_products", payload.allowReadProducts)
                    put("allow_read_categories", payload.allowReadCategories)
                    put("allow_read_offers", payload.allowReadOffers)
                    put("whatsapp_business_number", payload.whatsappBusinessNumber.trim())
                    put("notification_email", payload.notificationEmail.trim())
                    put("payment_merchant_id", payload.paymentMerchantId.trim())
                    if (payload.agentApiToken.isNotBlank()) {
                        put("agent_api_token", payload.agentApiToken.trim())
                        put("agent_token_masked", maskSecret(payload.agentApiToken.trim()))
                    }
                    put("cap_receive_orders", payload.capReceiveOrders)
                    put("cap_handle_returns", payload.capHandleReturns)
                    put("cap_collect_payments", payload.capCollectPayments)
                    put("cap_resolve_complaints", payload.capResolveComplaints)
                    put("cap_notify_customer", payload.capNotifyCustomer)
                    put("plan_tier", payload.planTier.code)
                    put("is_active", payload.activateImmediately)
                    put("status", if (payload.activateImmediately) "active" else "pending_payment")
                    put("onboarding_tasks", mapOf("payment_verified" to payload.activateImmediately))
                }

                var res = api.upsertRow(
                    tableName = "tenants",
                    payload = body,
                    authorization = bearerHeader,
                    onConflict = "user_id",
                )
                if (!res.isSuccessful && res.code() == 400) {
                    res = api.upsertRow(
                        tableName = "tenants",
                        payload = body,
                        authorization = bearerHeader,
                        onConflict = null,
                    )
                }

                if (!res.isSuccessful) {
                    val errorBody = res.errorBody()?.string()?.trim().orEmpty()
                    val detail = errorBody.takeIf { it.isNotBlank() }?.take(160)
                        ?: "HTTP ${res.code()}"
                    return@withContext Result.failure(
                        IllegalStateException(
                            if (preferArabic) {
                                "تعذر حفظ بيانات المنشأة ($detail)"
                            } else {
                                "Unable to save establishment setup ($detail)"
                            },
                        ),
                    )
                }

                val savedRow = res.body().orEmpty().firstOrNull()
                val record = if (savedRow != null) {
                    mapTenantRow(savedRow)
                } else {
                    TenantRecord(
                        userId = user.userId,
                        countryCode = payload.countryCode,
                        businessType = payload.businessType,
                        businessName = payload.businessName,
                        managerName = payload.managerName,
                        managerCivilId = maskSecret(payload.managerCivilId),
                        commercialRegistration = payload.commercialRegistration,
                        posProvider = payload.posProvider,
                        posEndpointUrl = payload.posEndpointUrl,
                        posStoreId = payload.posStoreId,
                        posApiKeyMasked = maskSecret(payload.posApiKey),
                        allowReadProducts = payload.allowReadProducts,
                        allowReadCategories = payload.allowReadCategories,
                        allowReadOffers = payload.allowReadOffers,
                        whatsappBusinessNumber = payload.whatsappBusinessNumber,
                        notificationEmail = payload.notificationEmail,
                        paymentMerchantId = payload.paymentMerchantId,
                        agentTokenMasked = maskSecret(payload.agentApiToken),
                        capReceiveOrders = payload.capReceiveOrders,
                        capHandleReturns = payload.capHandleReturns,
                        capCollectPayments = payload.capCollectPayments,
                        capResolveComplaints = payload.capResolveComplaints,
                        capNotifyCustomer = payload.capNotifyCustomer,
                        status = if (payload.activateImmediately) "active" else "pending_payment",
                        planTier = payload.planTier,
                        isActive = payload.activateImmediately,
                        paymentVerified = payload.activateImmediately,
                    )
                }
                Result.success(record)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun mapTenantRow(row: Map<String, Any?>): TenantRecord {
        val rawCivilId = str(row, "manager_civil_id")
        val rawPosKey = str(row, "pos_api_key_masked").ifBlank { maskSecret(str(row, "pos_api_key")) }
        val rawAgentToken = str(row, "agent_token_masked").ifBlank { maskSecret(str(row, "agent_api_token")) }
        return TenantRecord(
            id = str(row, "id", "uuid"),
            userId = str(row, "user_id", "owner_id"),
            countryCode = str(row, "country_code").uppercase().ifBlank { "KW" },
            businessType = BusinessType.fromCode(str(row, "business_type")),
            businessName = str(row, "business_name"),
            managerName = str(row, "manager_name"),
            managerCivilId = if (rawCivilId.isNotBlank() && !rawCivilId.contains("•")) {
                maskSecret(rawCivilId)
            } else {
                rawCivilId
            },
            commercialRegistration = str(row, "commercial_registration"),
            posProvider = str(row, "pos_provider").ifBlank { "Foodics" },
            posEndpointUrl = str(row, "pos_endpoint_url")
                .ifBlank { PosProviderCatalog.getMeta(str(row, "pos_provider")).defaultBaseUrl },
            posStoreId = str(row, "pos_store_id"),
            posApiKeyMasked = rawPosKey,
            allowReadProducts = bool(row, "allow_read_products") ?: true,
            allowReadCategories = bool(row, "allow_read_categories") ?: true,
            allowReadOffers = bool(row, "allow_read_offers") ?: true,
            whatsappBusinessNumber = str(row, "whatsapp_business_number"),
            notificationEmail = str(row, "notification_email"),
            paymentMerchantId = str(row, "payment_merchant_id"),
            agentTokenMasked = rawAgentToken,
            capReceiveOrders = bool(row, "cap_receive_orders") ?: true,
            capHandleReturns = bool(row, "cap_handle_returns") ?: true,
            capCollectPayments = bool(row, "cap_collect_payments") ?: true,
            capResolveComplaints = bool(row, "cap_resolve_complaints") ?: true,
            capNotifyCustomer = bool(row, "cap_notify_customer") ?: true,
            status = str(row, "status").ifBlank { "active" },
            planTier = PlanTierId.fromCode(str(row, "plan_tier")),
            isActive = bool(row, "is_active") ?: !str(row, "status").equals("pending_payment", ignoreCase = true),
            walletBalance = num(row, "wallet_balance") ?: 0.0,
            paymentVerified = extractPaymentVerified(row["onboarding_tasks"])
                ?: (bool(row, "is_active") ?: true),
        )
    }

    private fun mapStoreRowToTenantRecord(
        storeRow: Map<String, Any?>,
        tenantOverlay: TenantRecord?,
        fallbackOwnerId: String,
        preferArabic: Boolean,
    ): TenantRecord {
        val storeId = str(storeRow, "id", "uuid")
        val ownerId = str(storeRow, "owner_id", "user_id").ifBlank { fallbackOwnerId }
        val nameAr = str(storeRow, "name_ar", "title_ar", "business_name")
        val nameEn = str(storeRow, "name_en", "name", "title", "business_name")
        val resolvedName = if (preferArabic && nameAr.isNotBlank()) {
            nameAr
        } else {
            nameEn.ifBlank { nameAr }
        }

        val rawStatus = str(storeRow, "status").lowercase()
        val isActiveFlag = bool(storeRow, "is_active", "is_available", "available") ?: true
        val normalizedStatus = when {
            rawStatus in setOf("active", "open", "available", "approved", "verified") -> "active"
            rawStatus.isNotBlank() -> rawStatus
            isActiveFlag -> "active"
            else -> "inactive"
        }

        val posProvider = str(storeRow, "pos_provider")
            .ifBlank { tenantOverlay?.posProvider.orEmpty() }
            .ifBlank { "Foodics" }
        val posEndpointUrl = str(storeRow, "pos_endpoint_url")
            .ifBlank { tenantOverlay?.posEndpointUrl.orEmpty() }
            .ifBlank { PosProviderCatalog.getMeta(posProvider).defaultBaseUrl }
        val resolvedPosStoreId = str(storeRow, "pos_store_id")
            .ifBlank { tenantOverlay?.posStoreId.orEmpty() }
            .ifBlank { storeId }

        return TenantRecord(
            id = storeId.ifBlank { tenantOverlay?.id.orEmpty() },
            userId = ownerId,
            countryCode = str(storeRow, "country_code")
                .uppercase()
                .ifBlank { tenantOverlay?.countryCode ?: "KW" },
            businessType = BusinessType.fromCode(
                str(storeRow, "type", "business_type")
                    .ifBlank { tenantOverlay?.businessType?.code },
            ),
            businessName = resolvedName.ifBlank { tenantOverlay?.businessName.orEmpty() },
            managerName = str(storeRow, "manager_name")
                .ifBlank { tenantOverlay?.managerName.orEmpty() },
            managerCivilId = tenantOverlay?.managerCivilId.orEmpty(),
            commercialRegistration = str(storeRow, "commercial_registration", "cr_number")
                .ifBlank { tenantOverlay?.commercialRegistration.orEmpty() },
            posProvider = posProvider,
            posEndpointUrl = posEndpointUrl,
            posStoreId = resolvedPosStoreId,
            posApiKeyMasked = tenantOverlay?.posApiKeyMasked.orEmpty(),
            allowReadProducts = tenantOverlay?.allowReadProducts ?: true,
            allowReadCategories = tenantOverlay?.allowReadCategories ?: true,
            allowReadOffers = tenantOverlay?.allowReadOffers ?: true,
            whatsappBusinessNumber = str(storeRow, "whatsapp_business_number", "phone", "whatsapp")
                .ifBlank { tenantOverlay?.whatsappBusinessNumber.orEmpty() },
            notificationEmail = str(storeRow, "notification_email", "email")
                .ifBlank { tenantOverlay?.notificationEmail.orEmpty() },
            paymentMerchantId = str(storeRow, "payment_merchant_id")
                .ifBlank { tenantOverlay?.paymentMerchantId.orEmpty() },
            agentTokenMasked = tenantOverlay?.agentTokenMasked.orEmpty(),
            capReceiveOrders = tenantOverlay?.capReceiveOrders ?: true,
            capHandleReturns = tenantOverlay?.capHandleReturns ?: true,
            capCollectPayments = tenantOverlay?.capCollectPayments ?: true,
            capResolveComplaints = tenantOverlay?.capResolveComplaints ?: true,
            capNotifyCustomer = tenantOverlay?.capNotifyCustomer ?: true,
            status = normalizedStatus,
            planTier = tenantOverlay?.planTier ?: PlanTierId.fromCode(str(storeRow, "plan_tier")),
            isActive = tenantOverlay?.isActive ?: isActiveFlag,
            walletBalance = tenantOverlay?.walletBalance ?: (num(storeRow, "wallet_balance") ?: 0.0),
            paymentVerified = tenantOverlay?.paymentVerified ?: isActiveFlag,
            storeArea = str(storeRow, "area_ar", "area_en", "location", "city", "area"),
            storeLogoUrl = str(storeRow, "logo_url", "cover_url", "image_url", "image"),
            isStoreLinked = true,
        )
    }

    private fun extractPaymentVerified(raw: Any?): Boolean? {
        val map = raw as? Map<*, *> ?: return null
        val flag = map["payment_verified"] ?: return null
        return when (flag) {
            is Boolean -> flag
            is String -> flag.equals("true", ignoreCase = true)
            is Number -> flag.toInt() != 0
            else -> null
        }
    }

    private fun num(row: Map<String, Any?>, vararg keys: String): Double? {
        for (k in keys) {
            val raw = row[k] ?: continue
            when (raw) {
                is Number -> return raw.toDouble()
                is String -> raw.toDoubleOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun maskSecret(secret: String): String {
        val clean = secret.trim()
        if (clean.isEmpty()) return ""
        return if (clean.length <= 4) "••••" else "••••${clean.takeLast(4)}"
    }

    private fun str(row: Map<String, Any?>, vararg keys: String): String {
        for (k in keys) {
            val v = row[k]?.toString()?.trim()
            if (!v.isNullOrEmpty() && v != "null") return v
        }
        return ""
    }

    private fun bool(row: Map<String, Any?>, vararg keys: String): Boolean? {
        for (k in keys) {
            val raw = row[k] ?: continue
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

    companion object {
        private val probeClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .build()
        }

        private fun buildPosRequest(
            provider: String,
            url: String,
            branchId: String,
            apiKey: String?,
            acceptHeader: String,
        ): Request {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("Accept", acceptHeader)
                .header("User-Agent", "MudeefPosCatalogSync/1.0")
                .get()

            if (!apiKey.isNullOrBlank()) {
                val meta = PosProviderCatalog.getMeta(provider)
                if (meta.id == "shopify") {
                    reqBuilder.header("X-Shopify-Access-Token", apiKey)
                } else {
                    reqBuilder.header("Authorization", "Bearer $apiKey")
                    reqBuilder.header("X-API-Key", apiKey)
                }
            }
            if (branchId.isNotBlank()) {
                reqBuilder.header("X-Branch-Id", branchId)
            }
            return reqBuilder.build()
        }

        private fun defaultPosHttpProbe(
            provider: String,
            url: String,
            branchId: String,
            apiKey: String?,
        ): Pair<Int, String> {
            val req = buildPosRequest(provider, url, branchId, apiKey, "application/json")
            probeClient.newCall(req).execute().use { resp ->
                return resp.code to resp.message
            }
        }

        private fun defaultPosBodyFetch(
            provider: String,
            url: String,
            branchId: String,
            apiKey: String?,
        ): Triple<Int, String, String> {
            val req = buildPosRequest(provider, url, branchId, apiKey, "application/json, text/csv, text/plain, */*")
            probeClient.newCall(req).execute().use { resp ->
                val rawBytes = resp.body?.source()?.use { src ->
                    src.request(2L * 1024L * 1024L)
                    val buffer = src.buffer
                    val readLen = minOf(buffer.size, 2L * 1024L * 1024L)
                    buffer.readByteArray(readLen)
                } ?: ByteArray(0)
                val bodyText = String(rawBytes, StandardCharsets.UTF_8)
                return Triple(resp.code, resp.message, bodyText)
            }
        }
    }
}
