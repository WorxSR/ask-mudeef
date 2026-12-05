package com.example.data.repository

import com.example.data.model.BatchCatalogPublishSummary
import com.example.data.model.BusinessType
import com.example.data.model.CatalogImportCandidate
import com.example.data.model.CatalogItem
import com.example.data.model.CatalogType
import com.example.data.model.ComplaintTicketStatus
import com.example.data.model.ComplaintTicketType
import com.example.data.model.DuplicateResolution
import com.example.data.model.FinancialDocType
import com.example.data.model.FinancialDocumentDraft
import com.example.data.model.FinancialDocumentRow
import com.example.data.model.FinancialLineItem
import com.example.data.model.TenantComplaintReturn
import com.example.data.model.TenantDashboardSnapshot
import com.example.data.model.TenantOrderRow
import com.example.data.model.TenantProductDraft
import com.example.data.model.TenantRecord
import com.example.data.model.UserSession
import com.example.data.remote.SupabaseApiService
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseCredentials
import com.example.data.remote.SupabaseRecordMapper
import com.example.data.remote.SupabaseServiceFactory
import com.example.data.util.CatalogImportParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

data class MerchantCatalogLoadResult(
    val items: List<CatalogItem> = emptyList(),
    val groupDescriptions: Map<String, String> = emptyMap(),
)

class TenantDashboardRepository(
    private val credentialsProvider: () -> SupabaseCredentials = { SupabaseConfig.current() },
    private val apiServiceFactory: (SupabaseCredentials) -> SupabaseApiService = { SupabaseServiceFactory.create(it) },
) {
    suspend fun loadDashboardSnapshot(
        tenant: TenantRecord,
        user: UserSession?,
        currencyCode: String,
    ): TenantDashboardSnapshot {
        val creds = credentialsProvider()
        val ownerId = tenant.userId.ifBlank { user?.effectiveProfileId ?: user?.userId.orEmpty() }
        val bearer = user?.accessToken?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }

        if (!creds.isConfigured || ownerId.isBlank()) {
            return TenantDashboardSnapshot(
                financialDocs = buildSampleFinancialDocuments(ownerId.ifBlank { "preview" }, tenant, currencyCode),
                financialsIsDemo = true,
                orders = emptyList(),
                complaints = emptyList(),
                complaintsIsDemo = false,
            )
        }

        return try {
            withContext(Dispatchers.IO) {
                val api = apiServiceFactory(creds)

                // 1. Financial documents (tenant_financial_documents)
                val finRes = runCatching {
                    api.queryTable(
                        tableName = "tenant_financial_documents",
                        filters = mapOf("owner_id" to "eq.$ownerId"),
                        limit = 100,
                        authorization = bearer,
                    )
                }.getOrNull()
                val financialsIsDemo: Boolean
                val financialDocs: List<FinancialDocumentRow> = if (finRes != null && finRes.isSuccessful) {
                    val rows = finRes.body().orEmpty()
                        .mapNotNull { mapFinancialDocRow(it, currencyCode) }
                        .filterNot { it.accountScope.equals("platform_admin", ignoreCase = true) }
                    if (rows.isEmpty()) {
                        financialsIsDemo = false
                        emptyList()
                    } else {
                        financialsIsDemo = false
                        rows.sortedByDescending { it.issuedAtMs }
                    }
                } else {
                    financialsIsDemo = true
                    buildSampleFinancialDocuments(ownerId, tenant, currencyCode)
                }

                // 2. Merchant orders (orders table scoped by store_id or tenant_id or country_code)
                val storeScopeId = tenant.posStoreId.ifBlank { tenant.id }
                val ordersRes = runCatching {
                    if (storeScopeId.isNotBlank()) {
                        api.queryTable(
                            tableName = "orders",
                            filters = mapOf("store_id" to "eq.$storeScopeId"),
                            limit = 60,
                            authorization = bearer,
                        )
                    } else {
                        api.queryTable(
                            tableName = "orders",
                            filters = mapOf("country_code" to "eq.${tenant.countryCode}"),
                            limit = 40,
                            authorization = bearer,
                        )
                    }
                }.getOrNull()
                val fallbackOrdersRes = if (ordersRes != null && ordersRes.isSuccessful && !ordersRes.body().isNullOrEmpty()) {
                    ordersRes
                } else {
                    runCatching {
                        api.queryTable(
                            tableName = "orders",
                            filters = mapOf("country_code" to "eq.${tenant.countryCode}"),
                            limit = 30,
                            authorization = bearer,
                        )
                    }.getOrNull()
                }
                val orders = if (fallbackOrdersRes != null && fallbackOrdersRes.isSuccessful) {
                    fallbackOrdersRes.body().orEmpty().mapNotNull { mapOrderRow(it, currencyCode) }
                        .sortedByDescending { it.createdAtMs }
                } else {
                    emptyList()
                }

                // 3. Complaints & returns (tenant_complaints_returns table)
                val compRes = runCatching {
                    api.queryTable(
                        tableName = "tenant_complaints_returns",
                        filters = mapOf("owner_id" to "eq.$ownerId"),
                        limit = 80,
                        authorization = bearer,
                    )
                }.getOrNull()
                val complaintsIsDemo: Boolean
                val complaints: List<TenantComplaintReturn> = if (compRes != null && compRes.isSuccessful) {
                    complaintsIsDemo = false
                    compRes.body().orEmpty().mapNotNull { mapComplaintRow(it, currencyCode) }
                        .sortedByDescending { it.createdAtMs }
                } else {
                    complaintsIsDemo = true
                    emptyList()
                }

                TenantDashboardSnapshot(
                    financialDocs = financialDocs,
                    financialsIsDemo = financialsIsDemo,
                    orders = orders,
                    complaints = complaints,
                    complaintsIsDemo = complaintsIsDemo,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            TenantDashboardSnapshot(
                financialDocs = buildSampleFinancialDocuments(ownerId, tenant, currencyCode),
                financialsIsDemo = true,
            )
        }
    }

    suspend fun fetchMerchantCatalogItems(
        tenant: TenantRecord,
        user: UserSession?,
    ): MerchantCatalogLoadResult {
        val creds = credentialsProvider()
        if (!creds.isConfigured) return MerchantCatalogLoadResult()
        val scopeIds = listOf(tenant.posStoreId, tenant.id)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        if (scopeIds.isEmpty()) return MerchantCatalogLoadResult()

        return try {
            withContext(Dispatchers.IO) {
                val api = apiServiceFactory(creds)
                val bearer = user?.accessToken?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }

                val categoryRows = mutableListOf<Map<String, Any?>>()
                for (scopeId in scopeIds) {
                    val catRes = runCatching {
                        api.queryTable(
                            tableName = "categories",
                            filters = mapOf("store_id" to "eq.$scopeId"),
                            limit = 500,
                            authorization = bearer,
                        )
                    }.getOrNull()
                    if (catRes != null && catRes.isSuccessful && !catRes.body().isNullOrEmpty()) {
                        categoryRows += catRes.body().orEmpty()
                        break
                    }
                }

                val categoryNameById = linkedMapOf<String, String>()
                val groupDescriptions = linkedMapOf<String, String>()
                categoryRows.forEach { row ->
                    val cid = str(row, "id", "uuid")
                    val cName = str(row, "name_ar", "name_en", "name", "title")
                    if (cid.isNotBlank() && cName.isNotBlank()) {
                        categoryNameById[cid] = cName
                    }
                    val cDesc = str(row, "description_ar", "description_en", "description", "details")
                    if (cName.isNotBlank() && cDesc.isNotBlank()) {
                        groupDescriptions[cName] = cDesc
                    }
                }

                val itemRows = mutableListOf<Map<String, Any?>>()
                for (scopeId in scopeIds) {
                    val itemsRes = runCatching {
                        api.queryTable(
                            tableName = "items",
                            filters = mapOf("store_id" to "eq.$scopeId"),
                            limit = 1000,
                            authorization = bearer,
                        )
                    }.getOrNull()
                    if (itemsRes != null && itemsRes.isSuccessful && !itemsRes.body().isNullOrEmpty()) {
                        itemRows += itemsRes.body().orEmpty()
                        break
                    }
                }

                val storeNameById = scopeIds.associateWith { tenant.businessName }
                val mappedItems = CatalogImportParser.deduplicateCatalogItems(
                    itemRows.mapNotNull { row ->
                        SupabaseRecordMapper.mapItemRow(
                            row = row,
                            storeNameById = storeNameById,
                            categoryNameById = categoryNameById,
                        )
                    },
                )

                MerchantCatalogLoadResult(
                    items = mappedItems,
                    groupDescriptions = groupDescriptions,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            MerchantCatalogLoadResult()
        }
    }

    suspend fun createFinancialDocument(
        ownerId: String,
        draft: FinancialDocumentDraft,
        existingCount: Int,
        userAccessToken: String?,
    ): FinancialDocumentRow {
        val year = SimpleDateFormat("yyyy", Locale.US).format(Date())
        val seq = existingCount + 1001
        val docNumber = "${draft.docType.prefix}-$year-$seq"
        val totalAmount = draft.items.sumOf { it.total }.coerceAtLeast(0.0)
        val nowMs = System.currentTimeMillis()
        val localId = UUID.randomUUID().toString()

        val row = FinancialDocumentRow(
            id = localId,
            ownerId = ownerId,
            docNumber = docNumber,
            docType = draft.docType,
            relatedDocNumber = draft.relatedDocNumber.trim(),
            countryCode = draft.countryCode,
            currencyCode = draft.currencyCode,
            customerName = draft.customerName.trim(),
            customerEmail = draft.customerEmail.trim(),
            customerPhone = draft.customerPhone.trim(),
            paymentMethod = draft.paymentMethod.trim(),
            items = draft.items,
            amount = totalAmount,
            reason = draft.reason.trim(),
            issuedAtMs = nowMs,
        )

        val creds = credentialsProvider()
        if (!creds.isConfigured || ownerId.isBlank()) return row

        return try {
            withContext(Dispatchers.IO) {
                val api = apiServiceFactory(creds)
                val bearer = userAccessToken?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
                val payload = buildMap<String, Any?> {
                    put("owner_id", ownerId)
                    put("doc_number", docNumber)
                    put("doc_type", draft.docType.code)
                    if (draft.relatedDocNumber.isNotBlank()) put("related_doc_number", draft.relatedDocNumber.trim())
                    put("country_code", draft.countryCode)
                    put("currency_code", draft.currencyCode)
                    put("customer_name", draft.customerName.trim())
                    if (draft.customerEmail.isNotBlank()) put("customer_email", draft.customerEmail.trim())
                    if (draft.customerPhone.isNotBlank()) put("customer_phone", draft.customerPhone.trim())
                    if (draft.paymentMethod.isNotBlank()) put("payment_method", draft.paymentMethod.trim())
                    put(
                        "items",
                        draft.items.map { item ->
                            mapOf(
                                "name" to item.name,
                                "qty" to item.qty,
                                "unit_price" to item.unitPrice,
                                "total" to item.total,
                            )
                        },
                    )
                    put("amount", totalAmount)
                    if (draft.reason.isNotBlank()) put("reason", draft.reason.trim())
                    put("issued_at", formatIsoTimestamp(nowMs))
                }
                val res = api.upsertRow(
                    tableName = "tenant_financial_documents",
                    payload = payload,
                    authorization = bearer,
                    onConflict = "doc_number",
                )
                val inserted = if (res.isSuccessful) res.body().orEmpty().firstOrNull() else null
                if (inserted != null) mapFinancialDocRow(inserted, draft.currencyCode) ?: row else row
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            row
        }
    }

    suspend fun upsertMerchantItem(
        tenant: TenantRecord,
        draft: TenantProductDraft,
        user: UserSession?,
        existingItems: List<CatalogItem> = emptyList(),
        preferArabic: Boolean = true,
    ): Result<CatalogItem> {
        val creds = credentialsProvider()
        val matchedExisting = CatalogImportParser.findExistingMatch(draft, existingItems)
        val rawExistingId = matchedExisting?.id
            ?.removePrefix("item:")
            ?.removePrefix("store:")
            ?.trim()
            ?.takeIf { it.isNotBlank() }

        val id = rawExistingId ?: UUID.randomUUID().toString()
        val mappedType = when {
            draft.isService -> CatalogType.SERVICE
            draft.itemType != null -> draft.itemType
            else -> when (tenant.businessType) {
                BusinessType.STORE -> CatalogType.PRODUCT
                BusinessType.SERVICE -> CatalogType.SERVICE
                BusinessType.RESTAURANT, BusinessType.CAFE -> CatalogType.MEAL
            }
        }
        val currency = when (tenant.countryCode.uppercase()) {
            "SA" -> "SAR"
            "AE" -> "AED"
            "BH" -> "BHD"
            "QA" -> "QAR"
            "OM" -> "OMR"
            "EG" -> "EGP"
            "JO" -> "JOD"
            else -> "KWD"
        }
        val effectiveAvailable = draft.isAvailable && (draft.stockQty == null || draft.stockQty > 0)
        val stockLabel = when {
            draft.stockQty != null && draft.stockQty <= 0 -> if (preferArabic) "نفد المخزون (0)" else "Out of stock (0)"
            draft.stockQty != null -> if (preferArabic) "المتوفر: ${draft.stockQty}" else "In stock: ${draft.stockQty}"
            !effectiveAvailable -> if (preferArabic) "موقوف" else "Paused"
            else -> matchedExisting?.stockLabel.orEmpty()
        }
        val resolvedSku = draft.externalSku.trim().ifBlank { matchedExisting?.externalSku.orEmpty() }
        val resolvedImageUrl = draft.imageUrl.trim()
            .ifBlank { matchedExisting?.imageUrl.orEmpty() }
            .ifBlank { null }
        val resolvedDescription = draft.description.ifBlank {
            draft.groupDescription.ifBlank { matchedExisting?.description.orEmpty() }
        }
        val localItem = CatalogItem(
            id = "item:$id",
            type = mappedType,
            name = draft.nameEn.ifBlank { draft.nameAr },
            nameAr = draft.nameAr.ifBlank { draft.nameEn },
            category = draft.category.ifBlank { matchedExisting?.category.orEmpty() },
            description = resolvedDescription,
            price = draft.price,
            discountedPrice = draft.discountedPrice?.takeIf { it > 0.0 && it < draft.price },
            countryCode = tenant.countryCode,
            currency = currency,
            imageUrl = resolvedImageUrl,
            parentName = tenant.businessName,
            storeId = tenant.posStoreId.ifBlank { tenant.id },
            externalSku = resolvedSku,
            stockLabel = stockLabel,
            isAvailable = effectiveAvailable,
            updatedAt = System.currentTimeMillis(),
        )
        if (!creds.isConfigured || user == null) return Result.success(localItem)

        return try {
            withContext(Dispatchers.IO) {
                val api = apiServiceFactory(creds)
                val bearer = user.accessToken.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
                val minimalPayload = buildMap<String, Any?> {
                    if (rawExistingId != null) put("id", rawExistingId)
                    put("name_en", localItem.name)
                    put("name_ar", localItem.nameAr)
                    put("type", mappedType.code)
                    put("category", localItem.category.ifBlank { "General" })
                    put("description", localItem.description)
                    put("price", draft.price)
                    if (localItem.discountedPrice != null) {
                        put("discounted_price", localItem.discountedPrice)
                    }
                    put("country_code", tenant.countryCode)
                    put("currency_code", currency)
                    if (localItem.storeId.isNotBlank()) put("store_id", localItem.storeId)
                    put("is_available", effectiveAvailable)
                    put("status", if (effectiveAvailable) "active" else "unavailable")
                }
                val basePayload = buildMap<String, Any?> {
                    putAll(minimalPayload)
                    if (!resolvedImageUrl.isNullOrBlank()) put("image_url", resolvedImageUrl)
                }
                val fullPayload = buildMap<String, Any?> {
                    putAll(basePayload)
                    if (resolvedSku.isNotBlank()) put("external_sku", resolvedSku)
                    if (stockLabel.isNotBlank()) put("stock_label", stockLabel)
                }

                val conflictCol = if (rawExistingId != null) "id" else null
                var res = api.upsertRow(
                    tableName = "items",
                    payload = fullPayload,
                    authorization = bearer,
                    onConflict = conflictCol,
                )
                if (!res.isSuccessful && res.code() == 400) {
                    res = api.upsertRow(
                        tableName = "items",
                        payload = basePayload,
                        authorization = bearer,
                        onConflict = conflictCol,
                    )
                }
                if (!res.isSuccessful && res.code() == 400) {
                    val safePayload = if (mappedType == CatalogType.PRODUCT) {
                        minimalPayload + ("type" to CatalogType.SERVICE.code)
                    } else {
                        minimalPayload
                    }
                    res = api.upsertRow(
                        tableName = "items",
                        payload = safePayload,
                        authorization = bearer,
                        onConflict = conflictCol,
                    )
                }
                if (!res.isSuccessful && res.code() == 400) {
                    val corePayload = buildMap<String, Any?> {
                        if (rawExistingId != null) put("id", rawExistingId)
                        put("name_en", localItem.name)
                        put("name_ar", localItem.nameAr)
                        put("type", if (mappedType == CatalogType.PRODUCT) CatalogType.SERVICE.code else mappedType.code)
                        put("category", localItem.category.ifBlank { "General" })
                        put("description", localItem.description)
                        put("price", draft.price)
                        if (localItem.discountedPrice != null) put("discounted_price", localItem.discountedPrice)
                        if (localItem.storeId.isNotBlank()) put("store_id", localItem.storeId)
                        if (!resolvedImageUrl.isNullOrBlank()) put("image_url", resolvedImageUrl)
                    }
                    res = api.upsertRow(
                        tableName = "items",
                        payload = corePayload,
                        authorization = bearer,
                        onConflict = conflictCol,
                    )
                }
                val savedRow = if (res.isSuccessful) res.body().orEmpty().firstOrNull() else null
                val rawSavedId = savedRow?.get("id")?.toString()?.trim()?.takeIf { it.isNotBlank() } ?: id
                Result.success(localItem.copy(id = "item:$rawSavedId"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(localItem)
        }
    }

    suspend fun upsertMerchantItemsBatch(
        tenant: TenantRecord,
        candidates: List<CatalogImportCandidate>,
        duplicateResolution: DuplicateResolution,
        user: UserSession?,
        existingItems: List<CatalogItem>,
        preferArabic: Boolean = true,
    ): BatchCatalogPublishSummary {
        val workingExisting = existingItems.toMutableList()
        val published = mutableListOf<CatalogItem>()
        var addedCount = 0
        var updatedCount = 0
        var skippedDuplicateCount = 0
        var disabledOutOfStockCount = 0

        for (candidate in candidates) {
            if (candidate.duplicateWithinBatch) {
                skippedDuplicateCount += 1
                continue
            }
            val existingMatch = candidate.matchedExistingItem
                ?: CatalogImportParser.findExistingMatch(candidate.draft, workingExisting)

            if (!candidate.selected) {
                if (existingMatch != null) skippedDuplicateCount += 1
                continue
            }
            if (existingMatch != null && duplicateResolution == DuplicateResolution.SKIP) {
                skippedDuplicateCount += 1
                continue
            }

            val saved = upsertMerchantItem(
                tenant = tenant,
                draft = candidate.draft,
                user = user,
                existingItems = workingExisting,
                preferArabic = preferArabic,
            ).getOrNull() ?: continue

            if (existingMatch != null) {
                updatedCount += 1
                workingExisting.removeAll { it.id == existingMatch.id }
            } else {
                addedCount += 1
            }
            if (!saved.isAvailable) {
                disabledOutOfStockCount += 1
            }
            workingExisting.add(0, saved)
            published += saved
        }

        return BatchCatalogPublishSummary(
            addedCount = addedCount,
            updatedCount = updatedCount,
            skippedDuplicateCount = skippedDuplicateCount,
            disabledOutOfStockCount = disabledOutOfStockCount,
            publishedItems = published,
        )
    }

    suspend fun toggleMerchantItemAvailability(
        item: CatalogItem,
        isAvailable: Boolean,
        user: UserSession?,
    ): Boolean {
        val creds = credentialsProvider()
        val rawId = item.id.removePrefix("item:").removePrefix("store:")
        if (!creds.isConfigured || user == null || rawId.isBlank()) return true
        return try {
            withContext(Dispatchers.IO) {
                val api = apiServiceFactory(creds)
                val bearer = user.accessToken.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
                val payload = mapOf(
                    "id" to rawId,
                    "is_available" to isAvailable,
                    "status" to if (isAvailable) "active" else "unavailable",
                )
                var res = api.upsertRow(
                    tableName = "items",
                    payload = payload,
                    authorization = bearer,
                    onConflict = "id",
                )
                if (!res.isSuccessful && res.code() == 400) {
                    res = api.upsertRow(
                        tableName = "items",
                        payload = mapOf(
                            "id" to rawId,
                            "in_stock" to isAvailable,
                            "status" to if (isAvailable) "active" else "unavailable",
                        ),
                        authorization = bearer,
                        onConflict = "id",
                    )
                }
                if (!res.isSuccessful && res.code() == 400) {
                    res = api.upsertRow(
                        tableName = "items",
                        payload = mapOf(
                            "id" to rawId,
                            "status" to if (isAvailable) "active" else "unavailable",
                        ),
                        authorization = bearer,
                        onConflict = "id",
                    )
                }
                res.isSuccessful
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun updateOrderStatus(
        orderId: String,
        newStatus: String,
        user: UserSession?,
    ): Boolean {
        val creds = credentialsProvider()
        if (!creds.isConfigured || user == null || orderId.isBlank()) return true
        return try {
            withContext(Dispatchers.IO) {
                val api = apiServiceFactory(creds)
                val bearer = user.accessToken.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
                val res = api.upsertRow(
                    tableName = "orders",
                    payload = mapOf("id" to orderId, "status" to newStatus),
                    authorization = bearer,
                    onConflict = "id",
                )
                res.isSuccessful
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun upsertComplaintReturn(
        ownerId: String,
        ticket: TenantComplaintReturn,
        userAccessToken: String?,
    ): TenantComplaintReturn {
        val creds = credentialsProvider()
        if (!creds.isConfigured || ownerId.isBlank()) return ticket
        return try {
            withContext(Dispatchers.IO) {
                val api = apiServiceFactory(creds)
                val bearer = userAccessToken?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
                val payload = buildMap<String, Any?> {
                    put("owner_id", ownerId)
                    put("ticket_number", ticket.ticketNumber)
                    put("ticket_type", ticket.type.code)
                    if (ticket.relatedDocNumber.isNotBlank()) put("related_doc_number", ticket.relatedDocNumber)
                    put("customer_name", ticket.customerName)
                    if (ticket.customerPhone.isNotBlank()) put("customer_phone", ticket.customerPhone)
                    if (ticket.customerEmail.isNotBlank()) put("customer_email", ticket.customerEmail)
                    put("reason", ticket.reason)
                    put("refund_amount", ticket.refundAmount)
                    put("currency_code", ticket.currencyCode)
                    put("status", ticket.status.code)
                    put("resolution_notes", ticket.resolutionNotes)
                }
                val res = api.upsertRow(
                    tableName = "tenant_complaints_returns",
                    payload = payload,
                    authorization = bearer,
                    onConflict = "ticket_number",
                )
                val saved = if (res.isSuccessful) res.body().orEmpty().firstOrNull() else null
                if (saved != null) mapComplaintRow(saved, ticket.currencyCode) ?: ticket else ticket
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ticket
        }
    }

    private fun mapFinancialDocRow(row: Map<String, Any?>, fallbackCurrency: String): FinancialDocumentRow? {
        val docNumber = str(row, "doc_number")
        if (docNumber.isBlank()) return null
        val id = str(row, "id", "uuid").ifBlank { docNumber }
        val items = parseLineItems(row["items"])
        val amount = num(row, "amount", "total") ?: items.sumOf { it.total }
        return FinancialDocumentRow(
            id = id,
            ownerId = str(row, "owner_id", "user_id"),
            docNumber = docNumber,
            docType = FinancialDocType.fromCode(str(row, "doc_type", "type")),
            relatedDocNumber = str(row, "related_doc_number", "reference_number"),
            countryCode = str(row, "country_code").uppercase().ifBlank { "KW" },
            currencyCode = str(row, "currency_code", "currency").uppercase().ifBlank { fallbackCurrency },
            customerName = str(row, "customer_name"),
            customerEmail = str(row, "customer_email"),
            customerPhone = str(row, "customer_phone"),
            paymentMethod = str(row, "payment_method"),
            items = items,
            amount = amount,
            reason = str(row, "reason", "notes"),
            accountScope = str(row, "account_scope"),
            subscriptionId = str(row, "subscription_id"),
            status = str(row, "status").ifBlank { "posted" },
            issuedAtMs = parseIsoTimestamp(str(row, "issued_at", "created_at")) ?: System.currentTimeMillis(),
        )
    }

    private fun mapOrderRow(row: Map<String, Any?>, fallbackCurrency: String): TenantOrderRow? {
        val id = str(row, "id", "uuid")
        val tracking = str(row, "tracking_number", "order_number").ifBlank { id.take(8) }
        if (id.isBlank() && tracking.isBlank()) return null
        return TenantOrderRow(
            id = id.ifBlank { tracking },
            trackingNumber = tracking,
            customerName = str(row, "customer_name").ifBlank { "Customer" },
            customerPhone = str(row, "customer_phone", "phone"),
            customerEmail = str(row, "customer_email", "email"),
            customerArea = str(row, "customer_area", "area"),
            customerAddress = str(row, "customer_address", "address"),
            paymentMethod = str(row, "payment_method").ifBlank { "cash" },
            totalAmount = num(row, "total_amount", "total") ?: 0.0,
            currencyCode = str(row, "currency", "currency_code").ifBlank { fallbackCurrency },
            status = str(row, "status").ifBlank { "pending" },
            itemsSummary = str(row, "items_summary", "notes"),
            createdAtMs = parseIsoTimestamp(str(row, "created_at")) ?: System.currentTimeMillis(),
        )
    }

    private fun mapComplaintRow(row: Map<String, Any?>, fallbackCurrency: String): TenantComplaintReturn? {
        val ticketNumber = str(row, "ticket_number", "id")
        if (ticketNumber.isBlank()) return null
        return TenantComplaintReturn(
            id = str(row, "id", "uuid").ifBlank { ticketNumber },
            ownerId = str(row, "owner_id", "user_id"),
            ticketNumber = ticketNumber,
            type = ComplaintTicketType.fromCode(str(row, "ticket_type", "type")),
            relatedDocNumber = str(row, "related_doc_number", "order_number"),
            customerName = str(row, "customer_name"),
            customerPhone = str(row, "customer_phone"),
            customerEmail = str(row, "customer_email"),
            reason = str(row, "reason", "description"),
            refundAmount = num(row, "refund_amount", "amount") ?: 0.0,
            currencyCode = str(row, "currency_code", "currency").ifBlank { fallbackCurrency },
            status = ComplaintTicketStatus.fromCode(str(row, "status")),
            resolutionNotes = str(row, "resolution_notes"),
            createdAtMs = parseIsoTimestamp(str(row, "created_at")) ?: System.currentTimeMillis(),
        )
    }

    private fun parseLineItems(raw: Any?): List<FinancialLineItem> {
        val list = raw as? List<*> ?: return emptyList()
        return list.mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            val name = map["name"]?.toString()?.trim().orEmpty()
            val qty = (map["qty"] as? Number)?.toInt() ?: 1
            val unitPrice = (map["unit_price"] as? Number)?.toDouble() ?: 0.0
            val total = (map["total"] as? Number)?.toDouble() ?: (qty * unitPrice)
            if (name.isBlank() && total <= 0.0) null
            else FinancialLineItem(name = name, qty = qty, unitPrice = unitPrice, total = total)
        }
    }

    private fun buildSampleFinancialDocuments(
        ownerId: String,
        tenant: TenantRecord,
        currencyCode: String,
    ): List<FinancialDocumentRow> {
        val now = System.currentTimeMillis()
        val defaultMethod = when (tenant.countryCode.uppercase()) {
            "EG" -> "InstaPay"
            "SA" -> "Mada"
            else -> "KNET"
        }
        return listOf(
            FinancialDocumentRow(
                id = "demo-inv-1002",
                ownerId = ownerId,
                docNumber = "INV-2026-1002",
                docType = FinancialDocType.INVOICE,
                countryCode = tenant.countryCode,
                currencyCode = currencyCode,
                customerName = "طلب توصيل #1002",
                paymentMethod = defaultMethod,
                items = listOf(FinancialLineItem(name = tenant.businessName.ifBlank { "Mudeef Order" }, qty = 2, unitPrice = 6.500, total = 13.000)),
                amount = 13.000,
                issuedAtMs = now - 3_600_000L,
            ),
            FinancialDocumentRow(
                id = "demo-cn-1001",
                ownerId = ownerId,
                docNumber = "CN-2026-1001",
                docType = FinancialDocType.CREDIT_NOTE,
                relatedDocNumber = "INV-2026-1001",
                countryCode = tenant.countryCode,
                currencyCode = currencyCode,
                customerName = "استرجاع عميل",
                paymentMethod = defaultMethod,
                items = listOf(FinancialLineItem(name = "استرجاع صنف", qty = 1, unitPrice = 2.500, total = 2.500)),
                amount = 2.500,
                reason = "استرجاع جزئي عبر وكيل خدمة العملاء",
                issuedAtMs = now - 7_200_000L,
            ),
            FinancialDocumentRow(
                id = "demo-inv-1001",
                ownerId = ownerId,
                docNumber = "INV-2026-1001",
                docType = FinancialDocType.INVOICE,
                countryCode = tenant.countryCode,
                currencyCode = currencyCode,
                customerName = "عميل الكاشير",
                paymentMethod = defaultMethod,
                items = listOf(FinancialLineItem(name = "طلب مبيعات مباشر", qty = 1, unitPrice = 18.500, total = 18.500)),
                amount = 18.500,
                issuedAtMs = now - 14_400_000L,
            ),
        )
    }

    private fun str(row: Map<String, Any?>, vararg keys: String): String {
        for (k in keys) {
            val v = row[k]?.toString()?.trim()
            if (!v.isNullOrEmpty() && v != "null") return v
        }
        return ""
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

    private fun formatIsoTimestamp(epochMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(epochMs))
    }

    private fun parseIsoTimestamp(raw: String): Long? {
        if (raw.isBlank()) return null
        val cleaned = raw.substringBefore(".").substringBefore("+").removeSuffix("Z")
        return runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            sdf.parse(cleaned)?.time
        }.getOrNull()
    }
}
