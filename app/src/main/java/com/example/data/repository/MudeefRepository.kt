package com.example.data.repository

import com.example.data.local.ArchivedOrderEntity
import com.example.data.local.CartItemEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.MudeefDao
import com.example.data.model.ArchivedOrder
import com.example.data.model.CartItem
import com.example.data.model.CatalogItem
import com.example.data.model.CatalogType
import com.example.data.model.ChatCategoryCard
import com.example.data.model.ChatMessage
import com.example.data.model.CountrySetting
import com.example.data.model.InstallmentCheckStatus
import com.example.data.model.InstallmentVerificationResult
import com.example.data.model.MudeefMoshi
import com.example.data.model.PaymentMethodOption
import com.example.data.model.RealtimeStatus
import com.example.data.model.SyncOverview
import com.example.data.model.formatCurrencyAmount
import com.example.data.model.toDomain
import com.example.data.model.toEntity
import com.example.data.remote.SupabaseApiService
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseCredentials
import com.example.data.remote.SupabaseRealtimeClient
import com.example.data.remote.SupabaseRecordMapper
import com.example.data.remote.SupabaseServiceFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

data class CartAddResult(
    val addedItem: CartItem,
    val subtotal: Double,
    val itemCount: Int,
    val replacedPreviousStore: Boolean,
)

class MudeefRepository(
    private val dao: MudeefDao,
    private val scope: CoroutineScope,
    private val credentialsProvider: () -> SupabaseCredentials = { SupabaseConfig.current() },
    private val apiServiceFactory: (SupabaseCredentials) -> SupabaseApiService = { SupabaseServiceFactory.create(it) },
) {
    private val realtimeClient = SupabaseRealtimeClient(scope)

    private val _syncOverview = MutableStateFlow(SyncOverview())
    val syncOverview: StateFlow<SyncOverview> = _syncOverview.asStateFlow()

    private val _categories = MutableStateFlow<List<ChatCategoryCard>>(emptyList())
    val categoriesFlow: StateFlow<List<ChatCategoryCard>> = _categories.asStateFlow()

    private val _countrySettings = MutableStateFlow<List<CountrySetting>>(emptyList())
    val countrySettingsFlow: StateFlow<List<CountrySetting>> = _countrySettings.asStateFlow()

    val catalogFlow: Flow<List<CatalogItem>> = dao.observeCatalog().map { list ->
        list.map { it.toDomain() }
    }

    val chatMessagesFlow: Flow<List<ChatMessage>> = combine(
        dao.observeChatMessages(),
        catalogFlow,
    ) { messages, catalog ->
        val byId = catalog.associateBy { it.id }
        messages.map { it.toDomain(byId) }
    }

    val cartItemsFlow: Flow<List<CartItem>> = dao.observeCartItems().map { list ->
        list.map { it.toDomain() }
    }

    val archivedOrdersFlow: Flow<List<ArchivedOrder>> = dao.observeArchivedOrders().map { list ->
        list.map { it.toDomain() }
    }

    init {
        scope.launch {
            realtimeClient.changeSignals.collect {
                syncFromSupabase()
            }
        }
    }

    fun startRealtimeIfConfigured() {
        val creds = credentialsProvider()
        if (!creds.isConfigured) {
            _syncOverview.value = _syncOverview.value.copy(
                status = RealtimeStatus.SETUP_REQUIRED,
                statusMessage = null,
            )
            return
        }
        _syncOverview.value = _syncOverview.value.copy(status = RealtimeStatus.CONNECTING)
        realtimeClient.connect(creds)
        scope.launch {
            syncFromSupabase()
        }
    }

    fun stopRealtime() {
        realtimeClient.disconnect()
    }

    suspend fun syncFromSupabase(): Result<Unit> {
        val creds = credentialsProvider()
        if (!creds.isConfigured) {
            _syncOverview.value = _syncOverview.value.copy(
                status = RealtimeStatus.SETUP_REQUIRED,
                statusMessage = "Supabase credentials missing",
            )
            return Result.success(Unit)
        }

        _syncOverview.value = _syncOverview.value.copy(status = RealtimeStatus.SYNCING)

        return try {
            withContext(Dispatchers.IO) {
                val api = apiServiceFactory(creds)
                val preferArabic = Locale.getDefault().language == "ar"

                val storeRows = fetchRawTable(api, "stores")
                val categoryRows = fetchRawTable(api, "categories")
                val itemRows = fetchRawTable(api, "items")
                val countryRows = fetchCountrySettingRows(api)
                if (countryRows.isNotEmpty()) {
                    _countrySettings.value = countryRows
                }

                val stores = storeRows.mapNotNull { row ->
                    SupabaseRecordMapper.mapStoreRow(row, preferArabic = preferArabic)
                }

                val storeNameById = storeRows.mapNotNull { row ->
                    val id = row["id"]?.toString()?.trim()
                    val name = if (preferArabic) {
                        row["name_ar"]?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                            ?: row["name_en"]?.toString()?.trim()
                    } else {
                        row["name_en"]?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                            ?: row["name_ar"]?.toString()?.trim()
                    }
                    if (!id.isNullOrEmpty() && !name.isNullOrEmpty()) id to name else null
                }.toMap()

                val categoryNameById = categoryRows.mapNotNull { row ->
                    val id = row["id"]?.toString()?.trim()
                    val name = if (preferArabic) {
                        row["name_ar"]?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                            ?: row["name_en"]?.toString()?.trim()
                    } else {
                        row["name_en"]?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                            ?: row["name_ar"]?.toString()?.trim()
                    }
                    if (!id.isNullOrEmpty() && !name.isNullOrEmpty()) id to name else null
                }.toMap()

                val childCounts = categoryRows
                    .mapNotNull { row ->
                        (row["parent_id"] ?: row["parent_category_id"])?.toString()?.trim()
                            ?.takeIf { it.isNotEmpty() && it != "null" }
                    }
                    .groupingBy { it }
                    .eachCount()

                _categories.value = categoryRows.mapNotNull { row ->
                    SupabaseRecordMapper.mapCategoryRow(
                        row = row,
                        storeNameById = storeNameById,
                        childCountByParent = childCounts,
                    )
                }

                val items = itemRows.mapNotNull { row ->
                    SupabaseRecordMapper.mapItemRow(
                        row = row,
                        storeNameById = storeNameById,
                        categoryNameById = categoryNameById,
                    )
                }

                val combined = stores + items
                CatalogType.entries.forEach { type ->
                    val ofType = combined.filter { it.type == type }.map { it.toEntity() }
                    dao.replaceCatalogByType(type.code, ofType)
                }

                val now = System.currentTimeMillis()
                _syncOverview.value = SyncOverview(
                    status = RealtimeStatus.LIVE,
                    storeCount = stores.size,
                    itemCount = items.size,
                    categoryCount = categoryRows.size,
                    lastSyncedAt = now,
                    statusMessage = null,
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _syncOverview.value = _syncOverview.value.copy(
                status = RealtimeStatus.ERROR,
                statusMessage = e.message,
            )
            Result.failure(e)
        }
    }

    suspend fun getCatalogSnapshot(): List<CatalogItem> =
        dao.getCatalogOnce().map { it.toDomain() }

    suspend fun upsertExternalCatalogItems(items: List<CatalogItem>) {
        if (items.isNotEmpty()) {
            dao.upsertCatalogItems(items.map { it.toEntity() })
        }
    }

    fun getCategoriesSnapshot(): List<ChatCategoryCard> = _categories.value

    suspend fun getCartSnapshot(): List<CartItem> =
        dao.getCartItemsOnce().map { it.toDomain() }

    suspend fun getChatHistorySnapshot(): List<ChatMessage> {
        val byId = dao.getCatalogOnce().map { it.toDomain() }.associateBy { it.id }
        return dao.getChatMessagesOnce().map { it.toDomain(byId) }
    }

    suspend fun saveUserMessage(text: String) {
        dao.insertMessage(
            ChatMessageEntity(
                id = UUID.randomUUID().toString(),
                isUser = true,
                text = text,
                matchedItemIds = "",
                categoriesSerialized = "",
                quickRepliesSerialized = "",
                isAiPlaceholder = false,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun saveAssistantMessage(
        text: String,
        matchedItems: List<CatalogItem>,
        categories: List<ChatCategoryCard> = emptyList(),
        quickReplies: List<String> = emptyList(),
        isAiPlaceholder: Boolean,
    ) {
        dao.insertMessage(
            ChatMessageEntity(
                id = UUID.randomUUID().toString(),
                isUser = false,
                text = text,
                matchedItemIds = matchedItems.joinToString(",") { it.id },
                categoriesSerialized = MudeefMoshi.encodeCategories(categories),
                quickRepliesSerialized = MudeefMoshi.encodeStrings(quickReplies),
                isAiPlaceholder = isAiPlaceholder,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun clearChat() {
        dao.clearChatMessages()
    }

    suspend fun addToCart(item: CatalogItem, qtyToAdd: Int = 1): CartAddResult {
        val current = dao.getCartItemsOnce()
        val targetStoreId = item.storeId.ifBlank { item.id }
        val existingStoreId = current.firstOrNull()?.storeId
        val replacedPreviousStore =
            current.isNotEmpty() && !existingStoreId.isNullOrBlank() && existingStoreId != targetStoreId

        if (replacedPreviousStore) {
            dao.clearCart()
        }

        val existingItem = if (replacedPreviousStore) null else current.firstOrNull { it.itemId == item.id }
        val safeDelta = qtyToAdd.coerceAtLeast(1)
        val nextQty = (existingItem?.qty ?: 0) + safeDelta
        val entity = CartItemEntity(
            itemId = item.id,
            storeId = targetStoreId,
            storeName = item.parentName.ifBlank { item.nameAr.ifBlank { item.name } },
            name = item.name,
            nameAr = item.nameAr,
            externalSku = item.externalSku,
            price = item.price ?: 0.0,
            discountedPrice = item.discountedPrice,
            currency = item.currency.ifBlank { "KWD" },
            imageUrl = item.imageUrl,
            qty = nextQty,
            addedAt = existingItem?.addedAt ?: System.currentTimeMillis(),
        )
        dao.upsertCartItem(entity)

        val updated = dao.getCartItemsOnce().map { it.toDomain() }
        return CartAddResult(
            addedItem = entity.toDomain(),
            subtotal = updated.sumOf { it.lineTotal },
            itemCount = updated.sumOf { it.qty },
            replacedPreviousStore = replacedPreviousStore,
        )
    }

    suspend fun updateCartQuantity(itemId: String, delta: Int) {
        val existing = dao.getCartItemsOnce().firstOrNull { it.itemId == itemId } ?: return
        val nextQty = existing.qty + delta
        if (nextQty <= 0) {
            dao.deleteCartItem(itemId)
        } else {
            dao.upsertCartItem(existing.copy(qty = nextQty))
        }
    }

    suspend fun removeCartItem(itemId: String) {
        dao.deleteCartItem(itemId)
    }

    suspend fun clearCart() {
        dao.clearCart()
    }

    suspend fun archiveCurrentCart(): ArchivedOrder? {
        val current = dao.getCartItemsOnce().map { it.toDomain() }
        if (current.isEmpty()) return null
        val orderId = UUID.randomUUID().toString()
        val first = current.first()
        val total = current.sumOf { it.lineTotal }
        val entity = ArchivedOrderEntity(
            id = orderId,
            storeId = first.storeId,
            storeName = first.storeName,
            itemsJson = MudeefMoshi.encodeCartItems(current),
            totalAmount = total,
            subtotal = total,
            deliveryFee = 0.0,
            currency = first.currency,
            status = "archived",
            createdAt = System.currentTimeMillis(),
        )
        dao.insertArchivedOrder(entity)
        dao.clearCart()
        return entity.toDomain()
    }

    suspend fun submitOrSaveOrder(
        customerArea: String,
        customerAddress: String,
        paymentMethod: String = "cash",
        deliveryFee: Double = 0.0,
        customerName: String = "",
        customerPhone: String = "",
        customerEmail: String = "",
        userId: String = "",
        userAccessToken: String? = null,
    ): ArchivedOrder? {
        val current = dao.getCartItemsOnce().map { it.toDomain() }
        if (current.isEmpty()) return null
        val first = current.first()
        val subtotal = current.sumOf { it.lineTotal }
        val safeDeliveryFee = deliveryFee.coerceAtLeast(0.0)
        val total = subtotal + safeDeliveryFee
        val trackingNumber = "MDF-${UUID.randomUUID().toString().replace("-", "").take(6).uppercase(Locale.US)}"
        var status = "saved_local"

        val creds = credentialsProvider()
        if (creds.isConfigured) {
            runCatching {
                withContext(Dispatchers.IO) {
                    val api = apiServiceFactory(creds)
                    val bearerHeader = userAccessToken?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
                    val basePayload = mapOf<String, Any?>(
                        "store_id" to first.storeId.removePrefix("store:"),
                        "total_amount" to total,
                        "currency_code" to first.currency,
                        "delivery_area" to customerArea,
                        "delivery_address" to customerAddress,
                        "payment_method" to paymentMethod,
                        "status" to "pending",
                    )
                    val richPayload = basePayload + buildMap {
                        if (userId.isNotBlank()) put("user_id", userId)
                        if (customerName.isNotBlank()) put("customer_name", customerName)
                        if (customerPhone.isNotBlank()) put("customer_phone", customerPhone)
                        if (customerEmail.isNotBlank()) put("customer_email", customerEmail)
                    }
                    val res = api.createOrder(richPayload, authorization = bearerHeader)
                    if (res.isSuccessful) {
                        status = "submitted_supabase"
                    } else if (res.code() == 400 && richPayload.size > basePayload.size) {
                        // Retry with minimal schema columns if optional contact columns don't exist in orders table
                        val retry = api.createOrder(basePayload, authorization = bearerHeader)
                        if (retry.isSuccessful) {
                            status = "submitted_supabase"
                        }
                    }
                }
            }
        }

        val entity = ArchivedOrderEntity(
            id = UUID.randomUUID().toString(),
            storeId = first.storeId,
            storeName = first.storeName,
            itemsJson = MudeefMoshi.encodeCartItems(current),
            totalAmount = total,
            currency = first.currency,
            customerArea = customerArea.trim(),
            customerAddress = customerAddress.trim(),
            status = status,
            trackingNumber = trackingNumber,
            subtotal = subtotal,
            deliveryFee = safeDeliveryFee,
            paymentMethod = paymentMethod.trim().ifBlank { "cash" },
            customerName = customerName.trim(),
            customerPhone = customerPhone.trim(),
            createdAt = System.currentTimeMillis(),
        )
        dao.insertArchivedOrder(entity)
        dao.clearCart()
        return entity.toDomain()
    }

    suspend fun restoreArchivedOrder(order: ArchivedOrder) {
        if (order.items.isEmpty()) return
        dao.clearCart()
        dao.upsertCartItems(order.items.map { it.toEntity() })
    }

    suspend fun deleteArchivedOrder(orderId: String) {
        dao.deleteArchivedOrder(orderId)
    }

    suspend fun clearAllArchivedOrders() {
        dao.clearAllArchivedOrders()
    }

    suspend fun syncCountrySettings(): Result<List<CountrySetting>> {
        val creds = credentialsProvider()
        if (!creds.isConfigured) {
            return Result.success(_countrySettings.value)
        }
        return try {
            val loaded = withContext(Dispatchers.IO) {
                val api = apiServiceFactory(creds)
                fetchCountrySettingRows(api)
            }
            if (loaded.isNotEmpty()) {
                _countrySettings.value = loaded
            }
            Result.success(_countrySettings.value)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun verifyInstallmentEligibility(
        rawPhone: String,
        providerId: String,
        countrySetting: CountrySetting,
        orderTotal: Double,
        currency: String,
        userAccessToken: String? = null,
        preferArabic: Boolean = true,
    ): InstallmentVerificationResult {
        val normalizedProvider = PaymentMethodOption.normalizeCode(providerId)
        val providerLabel = PaymentMethodOption.forCode(normalizedProvider).label(preferArabic)
        val trimmedPhone = rawPhone.trim()
        val decimals = countrySetting.currencyDecimals
        val totalFormatted = formatCurrencyAmount(orderTotal, decimals, currency)
        val candidates = normalizePhoneCandidates(trimmedPhone, countrySetting.dialCode)
        val digitsCount = candidates.maxOfOrNull { c -> c.count { it.isDigit() } } ?: 0

        if (digitsCount < 8) {
            return InstallmentVerificationResult(
                status = InstallmentCheckStatus.UNAVAILABLE,
                providerId = normalizedProvider,
                phone = trimmedPhone,
                orderTotal = orderTotal,
                currency = currency,
                message = if (preferArabic) {
                    "يرجى إدخال رقم هاتف صحيح مرتبط بحساب $providerLabel للتحقق من الرصيد."
                } else {
                    "Please enter a valid phone number linked to your $providerLabel account."
                },
            )
        }

        val creds = credentialsProvider()
        if (!creds.isConfigured) {
            return InstallmentVerificationResult(
                status = InstallmentCheckStatus.UNAVAILABLE,
                providerId = normalizedProvider,
                phone = trimmedPhone,
                orderTotal = orderTotal,
                currency = currency,
                message = if (preferArabic) {
                    "خدمة التحقق الفوري من رصيد $providerLabel غير متاحة حالياً. يمكنك التحويل فوراً لإحدى طرق الدفع المباشر بالأسفل."
                } else {
                    "Live balance verification for $providerLabel is currently unavailable. Switch to a direct payment method below."
                },
            )
        }

        return try {
            withContext(Dispatchers.IO) {
                val api = apiServiceFactory(creds)
                val bearerHeader = userAccessToken?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
                val primaryPhone = candidates.firstOrNull { it.startsWith("+") }
                    ?: candidates.firstOrNull()
                    ?: trimmedPhone

                // 1) Try dedicated Supabase RPC functions if provisioned
                for (rpcName in listOf("check_installment_eligibility", "verify_installment_limit")) {
                    val rpcRes = runCatching {
                        api.callRpc(
                            functionName = rpcName,
                            payload = mapOf(
                                "phone" to primaryPhone,
                                "provider" to normalizedProvider,
                                "country_code" to countrySetting.countryCode,
                                "amount" to orderTotal,
                            ),
                            authorization = bearerHeader,
                        )
                    }.getOrNull()

                    if (rpcRes != null && rpcRes.isSuccessful) {
                        val rawBody = rpcRes.body()
                        val map = (rawBody as? Map<*, *>)
                            ?: (rawBody as? List<*>)?.firstOrNull() as? Map<*, *>
                        if (map != null) {
                            return@withContext evaluateEligibilityMap(
                                map = map,
                                providerId = normalizedProvider,
                                providerLabel = providerLabel,
                                phone = primaryPhone,
                                orderTotal = orderTotal,
                                currency = currency,
                                decimals = decimals,
                                totalFormatted = totalFormatted,
                                preferArabic = preferArabic,
                            )
                        }
                    }
                }

                // 2) Query customer installment/wallet/profile tables filtered by normalized phone candidates
                val orFilter = "(${candidates.joinToString(",") { "phone.eq.$it" }})"
                var anyTableRespondedSuccess = false
                val candidateTables = listOf(
                    "installment_accounts",
                    "customer_wallets",
                    "user_profiles",
                    "profiles",
                )

                for (table in candidateTables) {
                    val res = runCatching {
                        api.queryTable(
                            tableName = table,
                            filters = mapOf("or" to orFilter),
                            authorization = bearerHeader,
                        )
                    }.getOrNull()

                    if (res != null && res.isSuccessful) {
                        anyTableRespondedSuccess = true
                        val rows = res.body().orEmpty()
                        val matchingRow = rows.firstOrNull { row ->
                            val rowProvider = extractString(row, "provider", "provider_id", "installment_provider")
                            val providerMatches = rowProvider == null ||
                                PaymentMethodOption.normalizeCode(rowProvider) == normalizedProvider
                            val isEnabled = extractBoolean(row, "is_active", "enabled", "active") ?: true
                            providerMatches && isEnabled
                        }
                        if (matchingRow != null) {
                            val limit = extractNumeric(
                                matchingRow,
                                "${normalizedProvider}_limit",
                                "${normalizedProvider}_balance",
                                "installment_limit",
                                "available_limit",
                                "available_balance",
                                "credit_limit",
                                "wallet_balance",
                                "balance",
                                "limit",
                            )
                            if (limit != null) {
                                return@withContext buildLimitOutcome(
                                    availableLimit = limit,
                                    explicitEligible = extractBoolean(matchingRow, "eligible", "is_eligible", "approved"),
                                    serverMessage = null,
                                    providerId = normalizedProvider,
                                    providerLabel = providerLabel,
                                    phone = primaryPhone,
                                    orderTotal = orderTotal,
                                    currency = currency,
                                    decimals = decimals,
                                    totalFormatted = totalFormatted,
                                    preferArabic = preferArabic,
                                )
                            }
                        }
                    }
                }

                if (anyTableRespondedSuccess) {
                    InstallmentVerificationResult(
                        status = InstallmentCheckStatus.ACCOUNT_NOT_FOUND,
                        providerId = normalizedProvider,
                        phone = primaryPhone,
                        orderTotal = orderTotal,
                        currency = currency,
                        message = if (preferArabic) {
                            "لم يتم العثور على رصيد تقسيط فعّال في $providerLabel للرقم ($primaryPhone) يغطي قيمة الطلب ($totalFormatted). يمكنك التحويل مباشرة إلى الدفع كاش أو إنستاباي أو باي موب."
                        } else {
                            "No active $providerLabel installment limit was found for ($primaryPhone) covering $totalFormatted. Switch directly to Cash, InstaPay, Paymob, or Card below."
                        },
                    )
                } else {
                    InstallmentVerificationResult(
                        status = InstallmentCheckStatus.UNAVAILABLE,
                        providerId = normalizedProvider,
                        phone = primaryPhone,
                        orderTotal = orderTotal,
                        currency = currency,
                        message = if (preferArabic) {
                            "تعذر التحقق من رصيد $providerLabel في الوقت الحالي للرقم ($primaryPhone). يمكنك اختيار طريقة دفع بديلة بالأسفل لإتمام الطلب فوراً."
                        } else {
                            "Unable to verify $providerLabel balance right now for ($primaryPhone). Choose an alternative payment method below to complete your order."
                        },
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            InstallmentVerificationResult(
                status = InstallmentCheckStatus.UNAVAILABLE,
                providerId = normalizedProvider,
                phone = trimmedPhone,
                orderTotal = orderTotal,
                currency = currency,
                message = if (preferArabic) {
                    "حدث تعذر مؤقت أثناء فحص حساب $providerLabel. يمكنك التحويل لطريقة دفع مباشرة بالأسفل."
                } else {
                    "Temporary error checking $providerLabel account. Switch to a direct payment method below."
                },
            )
        }
    }

    private fun evaluateEligibilityMap(
        map: Map<*, *>,
        providerId: String,
        providerLabel: String,
        phone: String,
        orderTotal: Double,
        currency: String,
        decimals: Int,
        totalFormatted: String,
        preferArabic: Boolean,
    ): InstallmentVerificationResult {
        val found = extractBoolean(map, "found", "account_found", "exists")
        val explicitEligible = extractBoolean(map, "eligible", "approved", "is_eligible", "covered")
        val limit = extractNumeric(
            map,
            "available_limit",
            "available_balance",
            "credit_limit",
            "${providerId}_limit",
            "${providerId}_balance",
            "limit",
            "balance",
        )
        val serverMessage = extractString(map, "message_ar", "message", "reason")

        if (found == false) {
            return InstallmentVerificationResult(
                status = InstallmentCheckStatus.ACCOUNT_NOT_FOUND,
                providerId = providerId,
                phone = phone,
                orderTotal = orderTotal,
                currency = currency,
                message = serverMessage ?: if (preferArabic) {
                    "لا يوجد حساب تقسيط مسجل في $providerLabel لهذا الرقم ($phone). يمكنك التحويل لطريقة دفع أخرى بالأسفل."
                } else {
                    "No $providerLabel account found for ($phone). Please switch to another payment method below."
                },
            )
        }

        if (limit != null) {
            return buildLimitOutcome(
                availableLimit = limit,
                explicitEligible = explicitEligible,
                serverMessage = serverMessage,
                providerId = providerId,
                providerLabel = providerLabel,
                phone = phone,
                orderTotal = orderTotal,
                currency = currency,
                decimals = decimals,
                totalFormatted = totalFormatted,
                preferArabic = preferArabic,
            )
        }

        return if (explicitEligible == true) {
            InstallmentVerificationResult(
                status = InstallmentCheckStatus.ELIGIBLE,
                providerId = providerId,
                phone = phone,
                orderTotal = orderTotal,
                currency = currency,
                message = serverMessage ?: if (preferArabic) {
                    "تم التحقق من حساب $providerLabel للرقم ($phone) وهو مؤهل لتغطية الطلب ($totalFormatted)."
                } else {
                    "$providerLabel account ($phone) verified and eligible for $totalFormatted."
                },
            )
        } else {
            InstallmentVerificationResult(
                status = InstallmentCheckStatus.INSUFFICIENT_BALANCE,
                providerId = providerId,
                phone = phone,
                orderTotal = orderTotal,
                currency = currency,
                message = serverMessage ?: if (preferArabic) {
                    "رصيد $providerLabel لهذا الرقم لا يغطي قيمة الطلب ($totalFormatted). يمكنك التحويل فوراً لإحدى طرق الدفع المباشر بالأسفل."
                } else {
                    "$providerLabel limit does not cover this purchase ($totalFormatted). Switch to a direct payment method below."
                },
            )
        }
    }

    private fun buildLimitOutcome(
        availableLimit: Double,
        explicitEligible: Boolean?,
        serverMessage: String?,
        providerId: String,
        providerLabel: String,
        phone: String,
        orderTotal: Double,
        currency: String,
        decimals: Int,
        totalFormatted: String,
        preferArabic: Boolean,
    ): InstallmentVerificationResult {
        val limitFormatted = formatCurrencyAmount(availableLimit, decimals, currency)
        val covered = availableLimit + 1e-6 >= orderTotal && explicitEligible != false
        return if (covered) {
            InstallmentVerificationResult(
                status = InstallmentCheckStatus.ELIGIBLE,
                providerId = providerId,
                phone = phone,
                availableLimit = availableLimit,
                orderTotal = orderTotal,
                currency = currency,
                message = serverMessage ?: if (preferArabic) {
                    "الرصيد المتاح في $providerLabel ($limitFormatted) يغطي قيمة المشتريات ($totalFormatted) ✓"
                } else {
                    "Available $providerLabel limit ($limitFormatted) covers your order ($totalFormatted) ✓"
                },
            )
        } else {
            InstallmentVerificationResult(
                status = InstallmentCheckStatus.INSUFFICIENT_BALANCE,
                providerId = providerId,
                phone = phone,
                availableLimit = availableLimit,
                orderTotal = orderTotal,
                currency = currency,
                message = serverMessage ?: if (preferArabic) {
                    "الرصيد المتاح في $providerLabel ($limitFormatted) لا يغطي إجمالي الطلب ($totalFormatted). يمكنك التحويل للدفع كاش أو إنستاباي أو باي موب بالأسفل."
                } else {
                    "Available $providerLabel limit ($limitFormatted) does not cover the order total ($totalFormatted). Switch to Cash, InstaPay, Paymob, or Card below."
                },
            )
        }
    }

    private fun extractString(map: Map<*, *>, vararg keys: String): String? {
        for (key in keys) {
            val v = map[key]?.toString()?.trim()
            if (!v.isNullOrEmpty() && v != "null") return v
        }
        return null
    }

    private fun extractNumeric(map: Map<*, *>, vararg keys: String): Double? {
        for (key in keys) {
            val raw = map[key] ?: continue
            when (raw) {
                is Number -> return raw.toDouble()
                is String -> raw.toDoubleOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun extractBoolean(map: Map<*, *>, vararg keys: String): Boolean? {
        for (key in keys) {
            val raw = map[key] ?: continue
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
        fun normalizePhoneCandidates(rawPhone: String, dialCode: String): List<String> {
            val ascii = buildString {
                rawPhone.trim().forEach { ch ->
                    when (ch) {
                        in '\u0660'..'\u0669' -> append('0' + (ch - '\u0660'))
                        in '\u06F0'..'\u06F9' -> append('0' + (ch - '\u06F0'))
                        ' ', '-', '(', ')', '.' -> Unit
                        else -> append(ch)
                    }
                }
            }
            if (ascii.isBlank()) return emptyList()

            val digitsOnly = ascii.filter { it.isDigit() }
            if (digitsOnly.isEmpty()) return emptyList()
            val dialDigits = dialCode.filter { it.isDigit() }

            return buildList {
                add(ascii)
                add(digitsOnly)
                if (dialDigits.isNotEmpty()) {
                    when {
                        digitsOnly.startsWith("00$dialDigits") -> {
                            val local = digitsOnly.removePrefix("00$dialDigits")
                            add("+$dialDigits$local")
                            add("$dialDigits$local")
                            add("0$local")
                        }
                        digitsOnly.startsWith(dialDigits) -> {
                            val local = digitsOnly.removePrefix(dialDigits).trimStart('0')
                            add("+$dialDigits$local")
                            add("$dialDigits$local")
                            add("0$local")
                            add(local)
                        }
                        digitsOnly.startsWith("0") -> {
                            val localNoZero = digitsOnly.drop(1)
                            add("+$dialDigits$localNoZero")
                            add("$dialDigits$localNoZero")
                            add("0$localNoZero")
                        }
                        else -> {
                            add("+$dialDigits$digitsOnly")
                            add("$dialDigits$digitsOnly")
                            add("0$digitsOnly")
                        }
                    }
                }
            }.map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
        }
    }

    private suspend fun fetchCountrySettingRows(api: SupabaseApiService): List<CountrySetting> {
        val primary = runCatching { api.fetchTable(tableName = "country_setting") }.getOrNull()
        val rows = when {
            primary != null && primary.isSuccessful -> primary.body().orEmpty()
            primary == null || primary.code() == 404 -> {
                val secondary = runCatching { api.fetchTable(tableName = "country_settings") }.getOrNull()
                if (secondary != null && secondary.isSuccessful) secondary.body().orEmpty() else emptyList()
            }
            else -> emptyList()
        }
        return rows.mapNotNull { SupabaseRecordMapper.mapCountrySettingRow(it) }
    }

    private suspend fun fetchRawTable(
        api: SupabaseApiService,
        table: String,
    ): List<Map<String, Any?>> {
        val response = api.fetchTable(tableName = table)
        if (!response.isSuccessful) {
            throw IllegalStateException("Supabase HTTP ${response.code()} on $table")
        }
        return response.body().orEmpty()
    }
}
