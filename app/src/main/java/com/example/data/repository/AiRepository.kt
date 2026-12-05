package com.example.data.repository

import com.example.data.model.CartItem
import com.example.data.model.CatalogItem
import com.example.data.model.CatalogType
import com.example.data.model.ChatCategoryCard
import com.example.data.model.ChatMessage
import com.example.data.model.CountryCurrencyMeta
import com.example.data.model.DeliveryAddress
import com.example.data.remote.GeminiApiService
import com.example.data.remote.GeminiConfig
import com.example.data.remote.GeminiContent
import com.example.data.remote.GeminiCredentials
import com.example.data.remote.GeminiFunctionCall
import com.example.data.remote.GeminiFunctionResponse
import com.example.data.remote.GeminiGenerateRequest
import com.example.data.remote.GeminiGenerationConfig
import com.example.data.remote.GeminiInlineData
import com.example.data.remote.GeminiPart
import com.example.data.remote.GeminiServiceFactory
import com.example.data.remote.IkeaRapidApiClient
import com.example.data.remote.SupabaseCredentials
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class SmartChatReply(
    val text: String,
    val matchedItems: List<CatalogItem>,
    val categories: List<ChatCategoryCard> = emptyList(),
    val quickReplies: List<String> = emptyList(),
    val isPlaceholderResponse: Boolean = false,
    val openCartRequested: Boolean = false,
    val openAuthRequested: Boolean = false,
    val updatedLang: String? = null,
    val updatedGuestArea: String? = null,
    val updatedAddress: DeliveryAddress? = null,
    val diagnosticNote: String? = null,
)

interface MudeefToolExecutor {
    suspend fun addToCart(item: CatalogItem, qty: Int): CartAddResult
    suspend fun clearCart()
    suspend fun archiveCurrentCart(): Boolean
    suspend fun submitOrder(
        area: String,
        address: String,
        paymentMethod: String,
        deliveryFee: Double,
    ): String?
    suspend fun cacheExternalItems(items: List<CatalogItem>) {}
}

interface AiRepository {
    suspend fun generateCatalogReply(
        userQuery: String,
        catalog: List<CatalogItem>,
        categories: List<ChatCategoryCard>,
        credentials: SupabaseCredentials,
        sessionContext: MudeefSessionContext,
        history: List<ChatMessage> = emptyList(),
        toolExecutor: MudeefToolExecutor? = null,
        lastSyncError: String? = null,
    ): SmartChatReply

    suspend fun searchByImage(
        imageBytes: ByteArray,
        mimeType: String,
        catalog: List<CatalogItem>,
        categories: List<ChatCategoryCard>,
        credentials: SupabaseCredentials,
        sessionContext: MudeefSessionContext,
        history: List<ChatMessage> = emptyList(),
        toolExecutor: MudeefToolExecutor? = null,
    ): SmartChatReply {
        val prefersArabic = sessionContext.lang == "ar"
        return SmartChatReply(
            text = if (prefersArabic) {
                "البحث بالصورة والباركود غير متاح حالياً."
            } else {
                "Image, barcode, and QR search is currently unavailable."
            },
            matchedItems = emptyList(),
            isPlaceholderResponse = true,
        )
    }
}

/**
 * Kotlin conversion of Mudeef `chatEngine.ts` (Gemini multi-turn Function Calling loop
 * with 8 agentic rounds, multi-model failover, Gulf/English auto-detection, live Supabase
 * catalog/category tools, and cart/checkout state management).
 */
class GeminiSmartChatRepository(
    private val geminiCredentialsProvider: () -> GeminiCredentials = { GeminiConfig.current() },
    private val geminiService: GeminiApiService = GeminiServiceFactory.create(),
    private val ikeaClient: IkeaRapidApiClient = IkeaRapidApiClient(),
    private val localFallback: PlaceholderSmartChatRepository = PlaceholderSmartChatRepository(ikeaClient = ikeaClient),
) : AiRepository {

    private val modelCandidates = listOf(
        "gemini-2.5-flash",
        "gemini-2.0-flash",
        "gemini-4-hydrogen",
        "gemini-3.5-flash-lite",
    )

    override suspend fun generateCatalogReply(
        userQuery: String,
        catalog: List<CatalogItem>,
        categories: List<ChatCategoryCard>,
        credentials: SupabaseCredentials,
        sessionContext: MudeefSessionContext,
        history: List<ChatMessage>,
        toolExecutor: MudeefToolExecutor?,
        lastSyncError: String?,
    ): SmartChatReply {
        val prefersArabic = sessionContext.lang == "ar" || containsArabic(userQuery)
        val geminiCreds = geminiCredentialsProvider()

        if (!geminiCreds.isConfigured) {
            val fallback = localFallback.generateCatalogReply(
                userQuery = userQuery,
                catalog = catalog,
                categories = categories,
                credentials = credentials,
                sessionContext = sessionContext,
                history = history,
                toolExecutor = toolExecutor,
                lastSyncError = lastSyncError,
            )
            val instantNotice = if (prefersArabic) {
                "إليك أبرز النتائج المتاحة لطلبك:"
            } else {
                "Here are the matching results for your request:"
            }
            return fallback.copy(
                text = if (catalog.isNotEmpty() && !fallback.text.startsWith("إليك") && !fallback.text.startsWith("هذه")) {
                    fallback.text
                } else if (catalog.isNotEmpty()) {
                    fallback.text.ifBlank { instantNotice }
                } else {
                    fallback.text
                },
                isPlaceholderResponse = false,
            )
        }

        if (catalog.isEmpty() && !credentials.isConfigured) {
            return localFallback.generateCatalogReply(
                userQuery = userQuery,
                catalog = catalog,
                categories = categories,
                credentials = credentials,
                sessionContext = sessionContext,
                history = history,
                toolExecutor = toolExecutor,
                lastSyncError = lastSyncError,
            )
        }

        return runGeminiConversation(
            geminiCreds = geminiCreds,
            userParts = listOf(GeminiPart(text = userQuery)),
            fallbackQuery = userQuery,
            catalog = catalog,
            categories = categories,
            credentials = credentials,
            sessionContext = sessionContext,
            history = history,
            toolExecutor = toolExecutor,
            lastSyncError = lastSyncError,
        )
    }

    override suspend fun searchByImage(
        imageBytes: ByteArray,
        mimeType: String,
        catalog: List<CatalogItem>,
        categories: List<ChatCategoryCard>,
        credentials: SupabaseCredentials,
        sessionContext: MudeefSessionContext,
        history: List<ChatMessage>,
        toolExecutor: MudeefToolExecutor?,
    ): SmartChatReply {
        val prefersArabic = sessionContext.lang == "ar"
        val geminiCreds = geminiCredentialsProvider()
        if (!geminiCreds.isConfigured) {
            return super.searchByImage(
                imageBytes = imageBytes,
                mimeType = mimeType,
                catalog = catalog,
                categories = categories,
                credentials = credentials,
                sessionContext = sessionContext,
                history = history,
                toolExecutor = toolExecutor,
            )
        }

        val encoded = Base64.getEncoder().encodeToString(imageBytes)
        val visualPrompt = if (prefersArabic) {
            """
            افحص هذه الصورة بدقة:
            1. إذا كانت تحتوي على باركود (Barcode) أو رمز QR، استخرج الرقم أو النص أو الرابط أو رقم الصنف (SKU) واذكره بوضوح.
            2. إذا كانت صورة منتج أو أثاث أو وجبة أو متجر، تعرّف على اسمه ونوعه بدقة.
            3. استدعِ أداة `search_catalog_and_promos` فوراً باستخدام الكلمات المفتاحية أو رقم الصنف للبحث عن المنتجات المطابقة وعرضها للعميل.
            """.trimIndent()
        } else {
            """
            Inspect this image carefully:
            1. If it contains a Barcode or QR code, decode and state the exact code, SKU, or URL clearly.
            2. If it shows a product, furniture piece, meal, or store, identify its exact name/type.
            3. Immediately call `search_catalog_and_promos` using the decoded SKU or product keywords to show matching live items.
            """.trimIndent()
        }

        val reply = runGeminiConversation(
            geminiCreds = geminiCreds,
            userParts = listOf(
                GeminiPart(inlineData = GeminiInlineData(mimeType = mimeType, data = encoded)),
                GeminiPart(text = visualPrompt),
            ),
            fallbackQuery = if (prefersArabic) "منتجات" else "products",
            catalog = catalog,
            categories = categories,
            credentials = credentials,
            sessionContext = sessionContext,
            history = history,
            toolExecutor = toolExecutor,
            lastSyncError = null,
            useFallbackOnFailure = false,
        )

        return if (reply.text.isBlank()) {
            SmartChatReply(
                text = if (prefersArabic) {
                    "تعذر تحليل الصورة حالياً. جرّب تصوير المنتج أو الباركود بشكل أوضح."
                } else {
                    "Could not analyze the image right now. Please try a clearer photo or barcode."
                },
                matchedItems = emptyList(),
                isPlaceholderResponse = true,
            )
        } else {
            reply
        }
    }

    private suspend fun runGeminiConversation(
        geminiCreds: GeminiCredentials,
        userParts: List<GeminiPart>,
        fallbackQuery: String,
        catalog: List<CatalogItem>,
        categories: List<ChatCategoryCard>,
        credentials: SupabaseCredentials,
        sessionContext: MudeefSessionContext,
        history: List<ChatMessage>,
        toolExecutor: MudeefToolExecutor?,
        lastSyncError: String?,
        useFallbackOnFailure: Boolean = true,
    ): SmartChatReply {
        var workingContext = sessionContext
        val workingCatalog = catalog.toMutableList()
        var detectedLang: String? = null
        var updatedArea: String? = null
        var updatedAddress: DeliveryAddress? = null
        var turnProducts: List<CatalogItem> = emptyList()
        var turnCategories: List<ChatCategoryCard> = emptyList()
        var addedToCartInTurn = false
        var completedOrderInTurn = false
        var openCartRequested = false
        var openAuthRequested = false

        val currentContents = mutableListOf<GeminiContent>()
        history.takeLast(16).forEach { msg ->
            if (msg.text.isNotBlank()) {
                currentContents.add(
                    GeminiContent(
                        role = if (msg.isUser) "user" else "model",
                        parts = listOf(GeminiPart(text = msg.text)),
                    ),
                )
            }
        }
        currentContents.add(
            GeminiContent(
                role = "user",
                parts = userParts,
            ),
        )

        val tools = MudeefPromptAndTools.buildTools()

        return withContext(Dispatchers.IO) {
            var finalReply = ""
            var lastError: String? = null

            for (round in 0 until 8) {
                val systemPrompt = MudeefPromptAndTools.buildSystemPrompt(workingContext)
                var candidateParts: List<GeminiPart>? = null

                for (attempt in 0 until 2) {
                    if (attempt > 0) {
                        delay(600L * attempt)
                    }
                    for (model in modelCandidates) {
                        val isGemini4 = model.startsWith("gemini-4-")
                        val request = GeminiGenerateRequest(
                            systemInstruction = GeminiContent(
                                role = "system",
                                parts = listOf(GeminiPart(text = systemPrompt)),
                            ),
                            contents = currentContents,
                            tools = tools,
                            generationConfig = GeminiGenerationConfig(
                                temperature = if (isGemini4) null else 0.7,
                                maxOutputTokens = 1024,
                                responseMimeType = null,
                            ),
                        )

                        try {
                            val response = geminiService.generateContent(
                                model = model,
                                apiKey = geminiCreds.apiKey,
                                request = request,
                            )
                            if (response.isSuccessful) {
                                val parts = response.body()
                                    ?.candidates
                                    ?.firstOrNull()
                                    ?.content
                                    ?.parts
                                if (!parts.isNullOrEmpty()) {
                                    candidateParts = parts
                                    lastError = null
                                    break
                                }
                            } else {
                                val code = response.code()
                                val errBody = response.errorBody()?.string().orEmpty()
                                lastError = "Gemini HTTP $code ($model): ${errBody.take(160)}"
                                if (isFallbackEligibleError(code, errBody)) {
                                    continue
                                } else {
                                    break
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            lastError = e.message ?: "Network error ($model)"
                            if (!isFallbackEligibleError(0, lastError)) break
                        }
                    }
                    if (candidateParts != null) break
                }

                if (candidateParts == null) break

                val functionCalls = candidateParts.mapNotNull { it.functionCall }
                val textParts = candidateParts.mapNotNull { it.text }.filter { it.isNotBlank() }

                if (functionCalls.isEmpty()) {
                    finalReply = textParts.joinToString("\n").trim()
                    break
                }

                // Record model function-call turn
                currentContents.add(GeminiContent(role = "model", parts = candidateParts))

                // Execute all tool calls
                val responseParts = mutableListOf<GeminiPart>()
                for (call in functionCalls) {
                    val outcome = executeToolCall(
                        call = call,
                        catalog = workingCatalog,
                        categories = categories,
                        context = workingContext,
                        toolExecutor = toolExecutor,
                    )
                    if (outcome.newlyFetchedItems.isNotEmpty()) {
                        val newIds = outcome.newlyFetchedItems.map { it.id }.toSet()
                        workingCatalog.removeAll { it.id in newIds }
                        workingCatalog.addAll(outcome.newlyFetchedItems)
                        toolExecutor?.cacheExternalItems(outcome.newlyFetchedItems)
                    }
                    outcome.updatedLang?.let {
                        detectedLang = it
                        workingContext = workingContext.copy(lang = it)
                    }
                    outcome.updatedGuestArea?.let {
                        updatedArea = it
                        workingContext = workingContext.copy(guestArea = it)
                    }
                    outcome.updatedAddress?.let {
                        updatedAddress = it
                        workingContext = workingContext.copy(deliveryAddress = it)
                    }
                    outcome.updatedCart?.let {
                        workingContext = workingContext.copy(cartItems = it)
                    }
                    if (outcome.products.isNotEmpty()) {
                        turnProducts = outcome.products
                    }
                    if (outcome.categories.isNotEmpty()) {
                        turnCategories = outcome.categories
                    }
                    if (outcome.addedToCart) addedToCartInTurn = true
                    if (outcome.completedOrder) completedOrderInTurn = true
                    if (outcome.openCart) openCartRequested = true
                    if (outcome.openAuth) openAuthRequested = true

                    responseParts.add(
                        GeminiPart(
                            functionResponse = GeminiFunctionResponse(
                                name = call.name,
                                response = outcome.payload,
                            ),
                        ),
                    )
                }

                currentContents.add(GeminiContent(role = "user", parts = responseParts))
            }

            if (finalReply.isBlank()) {
                if (!useFallbackOnFailure) {
                    return@withContext SmartChatReply(
                        text = "",
                        matchedItems = turnProducts,
                        categories = turnCategories,
                        isPlaceholderResponse = true,
                        diagnosticNote = lastError,
                    )
                }
                val fallback = localFallback.generateCatalogReply(
                    userQuery = fallbackQuery,
                    catalog = catalog,
                    categories = categories,
                    credentials = credentials,
                    sessionContext = workingContext,
                    history = history,
                    toolExecutor = toolExecutor,
                    lastSyncError = lastSyncError,
                )
                return@withContext fallback.copy(
                    isPlaceholderResponse = true,
                    diagnosticNote = lastError,
                )
            }

            val cleanReply = if (turnProducts.isNotEmpty()) {
                MudeefPromptAndTools.stripRawImageLinks(finalReply)
            } else {
                finalReply
            }

            val finalArabic = (detectedLang ?: workingContext.lang) == "ar"
            val quickReplies = when {
                addedToCartInTurn && !completedOrderInTurn -> if (finalArabic) {
                    listOf("🛒 فتح السلة والأرشيف", "🔍 أبحث عن صنف آخر", "🗑️ مسح السلة")
                } else {
                    listOf("🛒 Open Cart & Archive", "🔍 Search another item", "🗑️ Clear cart")
                }
                turnCategories.isNotEmpty() -> if (finalArabic) {
                    listOf("✨ المتاجر المتاحة", "🍕 أبي أطلب وجبة")
                } else {
                    listOf("✨ Active stores", "🍕 Order food")
                }
                else -> emptyList()
            }

            SmartChatReply(
                text = cleanReply,
                matchedItems = turnProducts,
                categories = turnCategories,
                quickReplies = quickReplies,
                isPlaceholderResponse = false,
                openCartRequested = openCartRequested,
                openAuthRequested = openAuthRequested,
                updatedLang = detectedLang,
                updatedGuestArea = updatedArea,
                updatedAddress = updatedAddress,
            )
        }
    }

    private data class ToolOutcome(
        val payload: Map<String, Any?>,
        val products: List<CatalogItem> = emptyList(),
        val categories: List<ChatCategoryCard> = emptyList(),
        val newlyFetchedItems: List<CatalogItem> = emptyList(),
        val addedToCart: Boolean = false,
        val completedOrder: Boolean = false,
        val openCart: Boolean = false,
        val openAuth: Boolean = false,
        val updatedLang: String? = null,
        val updatedGuestArea: String? = null,
        val updatedAddress: DeliveryAddress? = null,
        val updatedCart: List<CartItem>? = null,
    )

    private suspend fun executeToolCall(
        call: GeminiFunctionCall,
        catalog: List<CatalogItem>,
        categories: List<ChatCategoryCard>,
        context: MudeefSessionContext,
        toolExecutor: MudeefToolExecutor?,
    ): ToolOutcome {
        val args = call.args.orEmpty()
        val preferArabic = (args["lang"]?.toString() ?: context.lang) == "ar"
        val currencyMeta = CountryCurrencyMeta.forCountry(context.countryCode)

        return when (call.name) {
            "update_session_language" -> {
                val lang = if (args["lang"]?.toString() == "en") "en" else "ar"
                ToolOutcome(
                    payload = mapOf("ok" to true, "lang" to lang),
                    updatedLang = lang,
                )
            }

            "set_guest_area" -> {
                val area = args["area"]?.toString()?.trim().orEmpty()
                ToolOutcome(
                    payload = mapOf("ok" to area.isNotEmpty(), "area" to area),
                    updatedGuestArea = area.takeIf { it.isNotEmpty() },
                )
            }

            "list_catalog_entities" -> {
                val entityType = args["entity_type"]?.toString()?.lowercase() ?: "all"
                val areaFilter = args["area"]?.toString()?.trim().orEmpty()
                val activeEntities = catalog
                    .filter { it.isAvailable && it.id.startsWith("store:") }
                    .filter {
                        when (entityType) {
                            "restaurant", "cafe" -> it.type == CatalogType.RESTAURANT
                            "store" -> it.type == CatalogType.STORE
                            "company" -> it.type == CatalogType.SERVICE || it.type == CatalogType.STORE
                            else -> true
                        }
                    }
                    .sortedByDescending {
                        if (areaFilter.isNotEmpty() && it.location.contains(areaFilter, ignoreCase = true)) 1 else 0
                    }
                    .take(8)

                ToolOutcome(
                    payload = mapOf(
                        "ok" to true,
                        "count" to activeEntities.size,
                        "entities" to activeEntities.map { serializeCatalogItem(it, preferArabic) },
                    ),
                    products = activeEntities,
                )
            }

            "browse_store_categories" -> {
                val storeId = args["store_id"]?.toString()?.trim()?.removePrefix("store:").orEmpty()
                val parentCatId = args["parent_category_id"]?.toString()?.trim().orEmpty()
                val ikeaStore = catalog.firstOrNull { it.id.startsWith("store:") && IkeaRapidApiClient.isIkeaStore(it) }
                val ikeaNode = IkeaRapidApiClient.findCategoryNode(parentCatId)
                val isIkeaTarget = (ikeaStore != null && storeId == ikeaStore.storeId) ||
                    storeId.equals("ikea", ignoreCase = true) ||
                    ikeaNode != null

                val filteredCats = categories.filter { cat ->
                    val matchesStore = storeId.isEmpty() || cat.storeId == storeId
                    val matchesParent = if (parentCatId.isEmpty()) {
                        cat.parentId.isBlank()
                    } else {
                        cat.parentId == parentCatId
                    }
                    matchesStore && matchesParent
                }.take(10)

                if (filteredCats.isNotEmpty()) {
                    ToolOutcome(
                        payload = mapOf(
                            "ok" to true,
                            "categories_count" to filteredCats.size,
                            "categories" to filteredCats.map {
                                mapOf(
                                    "id" to it.id,
                                    "name" to it.displayName(preferArabic),
                                    "store_id" to it.storeId,
                                    "store_name" to it.storeName,
                                    "child_count" to it.childCount,
                                )
                            },
                            "items_count" to 0,
                            "items" to emptyList<Any>(),
                        ),
                        categories = filteredCats,
                    )
                } else if (isIkeaTarget) {
                    val resolvedStoreId = ikeaStore?.storeId?.ifBlank { "ikea" } ?: "ikea"
                    val resolvedStoreName = ikeaStore?.displayName(preferArabic)
                        ?: if (preferArabic) "المتجر" else "Store"
                    val resolvedCountry = ikeaStore?.countryCode?.ifBlank { context.countryCode } ?: context.countryCode

                    if (parentCatId.isEmpty()) {
                        val catResp = ikeaClient.fetchIkeaCategoriesLive(
                            countryCode = resolvedCountry,
                            lang = if (preferArabic) "ar" else "en",
                        )
                        val cards = IkeaRapidApiClient.toChatCategoryCards(
                            nodes = catResp.categories,
                            storeId = resolvedStoreId,
                            storeName = resolvedStoreName,
                        )
                        ToolOutcome(
                            payload = mapOf(
                                "ok" to true,
                                "source" to catResp.source,
                                "categories_count" to cards.size,
                                "categories" to cards.map {
                                    mapOf(
                                        "id" to it.id,
                                        "name" to it.displayName(preferArabic),
                                        "store_id" to it.storeId,
                                        "store_name" to it.storeName,
                                        "child_count" to it.childCount,
                                    )
                                },
                                "items_count" to 0,
                                "items" to emptyList<Any>(),
                            ),
                            categories = cards,
                        )
                    } else if (ikeaNode != null && ikeaNode.children.isNotEmpty()) {
                        val childCards = IkeaRapidApiClient.toChatCategoryCards(
                            nodes = ikeaNode.children,
                            storeId = resolvedStoreId,
                            storeName = resolvedStoreName,
                            parentId = ikeaNode.id,
                        )
                        ToolOutcome(
                            payload = mapOf(
                                "ok" to true,
                                "categories_count" to childCards.size,
                                "categories" to childCards.map {
                                    mapOf(
                                        "id" to it.id,
                                        "name" to it.displayName(preferArabic),
                                        "store_id" to it.storeId,
                                        "store_name" to it.storeName,
                                        "child_count" to it.childCount,
                                    )
                                },
                                "items_count" to 0,
                                "items" to emptyList<Any>(),
                            ),
                            categories = childCards,
                        )
                    } else {
                        val queryTerm = if (preferArabic) {
                            ikeaNode?.queryAr?.ifBlank { ikeaNode.nameAr } ?: parentCatId
                        } else {
                            ikeaNode?.queryEn?.ifBlank { ikeaNode.nameEn } ?: parentCatId
                        }
                        val ikeaRes = ikeaClient.searchIkeaLive(
                            query = queryTerm,
                            countryCode = resolvedCountry,
                            lang = if (preferArabic) "ar" else "en",
                            limit = 8,
                            endpointUrl = ikeaStore?.posEndpointUrl,
                            categoryId = ikeaNode?.categoryId,
                        )
                        val mappedItems = ikeaRes.items.map {
                            it.toCatalogItem(
                                storeId = resolvedStoreId,
                                storeNameAr = ikeaStore?.nameAr.orEmpty().ifBlank { "المتجر" },
                                storeNameEn = ikeaStore?.name.orEmpty().ifBlank { "Store" },
                                countryCode = resolvedCountry,
                                preferArabic = preferArabic,
                            )
                        }
                        ToolOutcome(
                            payload = mapOf(
                                "ok" to ikeaRes.ok,
                                "ikea_configured" to ikeaRes.configured,
                                "ikea_not_configured" to !ikeaRes.configured,
                                "error" to ikeaRes.error,
                                "categories_count" to 0,
                                "categories" to emptyList<Any>(),
                                "items_count" to mappedItems.size,
                                "items" to mappedItems.map { serializeCatalogItem(it, preferArabic) },
                            ),
                            products = mappedItems,
                            newlyFetchedItems = mappedItems,
                        )
                    }
                } else {
                    val catItems = catalog.filter { item ->
                        item.isAvailable &&
                            (item.id.startsWith("item:") || item.id.startsWith("ikea_")) &&
                            (storeId.isEmpty() || item.storeId == storeId) &&
                            (parentCatId.isEmpty() || item.categoryId == parentCatId)
                    }.take(8)
                    ToolOutcome(
                        payload = mapOf(
                            "ok" to true,
                            "categories_count" to 0,
                            "categories" to emptyList<Any>(),
                            "items_count" to catItems.size,
                            "items" to catItems.map { serializeCatalogItem(it, preferArabic) },
                        ),
                        products = catItems,
                    )
                }
            }

            "search_catalog_and_promos" -> {
                val query = args["query"]?.toString().orEmpty()
                val storeId = args["store_id"]?.toString()?.trim()?.removePrefix("store:").orEmpty()
                val entityType = args["entity_type"]?.toString()?.lowercase() ?: "all"
                val area = args["area"]?.toString()?.trim() ?: context.guestArea.orEmpty()
                val ikeaStore = catalog.firstOrNull { it.id.startsWith("store:") && IkeaRapidApiClient.isIkeaStore(it) }

                val basePool = catalog
                    .filter { it.isAvailable }
                    .filter { storeId.isEmpty() || it.storeId == storeId }
                    .filter {
                        when (entityType) {
                            "restaurant", "cafe" -> it.type == CatalogType.RESTAURANT || it.type == CatalogType.MEAL
                            "store" -> it.type == CatalogType.STORE || it.id.startsWith("item:") || it.id.startsWith("ikea_")
                            "meal" -> it.type == CatalogType.MEAL
                            "service", "company" -> it.type == CatalogType.SERVICE || it.type == CatalogType.STORE
                            else -> true
                        }
                    }

                val localMatched = if (query.isBlank()) {
                    basePool
                } else {
                    localFallback.rankMatches("$query $area".trim(), basePool)
                }

                val targetsIkea = (ikeaStore != null && storeId == ikeaStore.storeId) ||
                    storeId.equals("ikea", ignoreCase = true) ||
                    IkeaRapidApiClient.looksLikeIkeaQuery(query)

                if (targetsIkea) {
                    val resolvedStoreId = ikeaStore?.storeId?.ifBlank { "ikea" } ?: "ikea"
                    val resolvedCountry = ikeaStore?.countryCode?.ifBlank { context.countryCode } ?: context.countryCode
                    val ikeaRes = ikeaClient.searchIkeaLive(
                        query = query,
                        countryCode = resolvedCountry,
                        lang = if (preferArabic) "ar" else "en",
                        limit = 8,
                        endpointUrl = ikeaStore?.posEndpointUrl,
                    )
                    val liveItems = ikeaRes.items.map {
                        it.toCatalogItem(
                            storeId = resolvedStoreId,
                            storeNameAr = ikeaStore?.nameAr.orEmpty().ifBlank { "المتجر" },
                            storeNameEn = ikeaStore?.name.orEmpty().ifBlank { "Store" },
                            countryCode = resolvedCountry,
                            preferArabic = preferArabic,
                        )
                    }
                    val combined = (liveItems + localMatched)
                        .distinctBy { it.id }
                        .take(8)
                    val shouldShowFallbackCategories = combined.isEmpty() || IkeaRapidApiClient.isBrowseOnlyQuery(query)
                    val fallbackCategories = if (shouldShowFallbackCategories) {
                        IkeaRapidApiClient.toChatCategoryCards(
                            nodes = IkeaRapidApiClient.DEFAULT_IKEA_CATEGORIES,
                            storeId = resolvedStoreId,
                            storeName = ikeaStore?.displayName(preferArabic)
                                ?: if (preferArabic) "المتجر" else "Store",
                        )
                    } else {
                        emptyList()
                    }
                    ToolOutcome(
                        payload = mapOf(
                            "ok" to (ikeaRes.ok || combined.isNotEmpty()),
                            "ikea_configured" to ikeaRes.configured,
                            "ikea_not_configured" to !ikeaRes.configured,
                            "ikea_error" to ikeaRes.error,
                            "total" to combined.size,
                            "items" to combined.map { serializeCatalogItem(it, preferArabic) },
                        ),
                        products = combined,
                        categories = fallbackCategories,
                        newlyFetchedItems = liveItems,
                    )
                } else {
                    val ranked = localMatched.ifEmpty { basePool }.take(8)
                    ToolOutcome(
                        payload = mapOf(
                            "ok" to true,
                            "total" to ranked.size,
                            "items" to ranked.map { serializeCatalogItem(it, preferArabic) },
                        ),
                        products = ranked,
                    )
                }
            }

            "add_to_cart" -> {
                val rawId = args["item_id"]?.toString()?.trim().orEmpty()
                val qty = (args["qty"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1
                val target = catalog.firstOrNull {
                    it.id == rawId || it.id.substringAfter(":") == rawId
                }
                if (target == null || toolExecutor == null) {
                    ToolOutcome(
                        payload = mapOf("ok" to false, "error" to "Item not found in catalog: $rawId"),
                    )
                } else {
                    val result = toolExecutor.addToCart(target, qty)
                    val updatedCart = context.cartItems
                        .filterNot { result.replacedPreviousStore || it.itemId == result.addedItem.itemId } +
                        result.addedItem
                    ToolOutcome(
                        payload = mapOf(
                            "ok" to true,
                            "added" to result.addedItem.displayName(preferArabic),
                            "qty" to result.addedItem.qty,
                            "unit_price" to result.addedItem.unitPrice,
                            "subtotal" to result.subtotal,
                            "item_count" to result.itemCount,
                            "currency_code" to result.addedItem.currency,
                            "replaced_previous_store_cart" to result.replacedPreviousStore,
                        ),
                        addedToCart = true,
                        updatedCart = updatedCart,
                    )
                }
            }

            "clear_cart" -> {
                toolExecutor?.clearCart()
                ToolOutcome(
                    payload = mapOf("ok" to true, "cart_count" to 0),
                    updatedCart = emptyList(),
                )
            }

            "archive_current_cart" -> {
                val archived = toolExecutor?.archiveCurrentCart() ?: false
                ToolOutcome(
                    payload = mapOf("ok" to archived),
                    updatedCart = if (archived) emptyList() else null,
                )
            }

            "set_delivery_address" -> {
                val addr = DeliveryAddress(
                    area = args["area"]?.toString().orEmpty(),
                    block = args["block"]?.toString().orEmpty(),
                    street = args["street"]?.toString().orEmpty(),
                    house = args["house"]?.toString().orEmpty(),
                )
                ToolOutcome(
                    payload = mapOf("ok" to true, "address" to addr.summary()),
                    updatedGuestArea = addr.area.takeIf { it.isNotBlank() },
                    updatedAddress = addr,
                )
            }

            "calculate_final_checkout" -> {
                val cart = context.cartItems
                val storeId = cart.firstOrNull()?.storeId.orEmpty()
                val matchingStore = catalog.firstOrNull {
                    it.id == "store:$storeId" || it.storeId == storeId
                }
                val deliveryFee = matchingStore?.deliveryFee ?: 0.0
                val subtotal = cart.sumOf { it.lineTotal }
                val total = subtotal + deliveryFee
                ToolOutcome(
                    payload = mapOf(
                        "ok" to cart.isNotEmpty(),
                        "store_name" to (matchingStore?.displayName(preferArabic) ?: cart.firstOrNull()?.storeName.orEmpty()),
                        "subtotal" to subtotal,
                        "delivery_fee" to deliveryFee,
                        "total" to total,
                        "currency_code" to (cart.firstOrNull()?.currency ?: currencyMeta.currencyCode),
                        "eta_mins" to (matchingStore?.avgEtaMins ?: 40),
                    ),
                )
            }

            "complete_order_checkout" -> {
                val method = args["payment_method"]?.toString()?.lowercase() ?: "cash"
                val cart = context.cartItems
                if (cart.isEmpty() || toolExecutor == null) {
                    ToolOutcome(payload = mapOf("ok" to false, "error" to "Cart is empty"))
                } else {
                    val storeId = cart.firstOrNull()?.storeId.orEmpty()
                    val matchingStore = catalog.firstOrNull {
                        it.id == "store:$storeId" || it.storeId == storeId
                    }
                    val fee = matchingStore?.deliveryFee
                        ?: context.countrySetting?.defaultDeliveryFee
                        ?: 0.0
                    val defaultSaved = context.savedAddresses.firstOrNull { it.isDefault }
                        ?: context.savedAddresses.firstOrNull()
                    val addr = context.deliveryAddress ?: defaultSaved?.toDeliveryAddress()

                    if (context.currentUser == null || addr == null || addr.summary().isBlank()) {
                        ToolOutcome(
                            payload = mapOf(
                                "ok" to false,
                                "cart_checkout_opened" to true,
                                "is_guest" to (context.currentUser == null),
                                "needs_address" to (addr == null || addr.summary().isBlank()),
                                "message" to "Opened Cart & Checkout sheet so customer status, contact info, delivery address, and payment method can be verified.",
                            ),
                            openCart = true,
                        )
                    } else {
                        val status = toolExecutor.submitOrder(
                            area = addr.area.ifBlank { context.guestArea.orEmpty() },
                            address = addr.summary(),
                            paymentMethod = method,
                            deliveryFee = fee,
                        )
                        ToolOutcome(
                            payload = mapOf(
                                "ok" to (status != null),
                                "status" to (status ?: "error"),
                                "payment_method" to method,
                                "eta_mins" to (matchingStore?.avgEtaMins ?: 40),
                                "total" to (cart.sumOf { it.lineTotal } + fee),
                                "currency_code" to (cart.firstOrNull()?.currency ?: currencyMeta.currencyCode),
                            ),
                            completedOrder = status != null,
                            openCart = status != null,
                            updatedCart = if (status != null) emptyList() else null,
                        )
                    }
                }
            }

            "get_customer_insights" -> {
                val past = context.archivedOrders
                val favStore = past.groupingBy { it.storeName }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
                ToolOutcome(
                    payload = mapOf(
                        "ok" to true,
                        "total_orders" to past.size,
                        "favorite_store" to (favStore ?: ""),
                    ),
                )
            }

            else -> ToolOutcome(payload = mapOf("error" to "Unknown tool: ${call.name}"))
        }
    }

    private fun serializeCatalogItem(item: CatalogItem, preferArabic: Boolean): Map<String, Any?> =
        mapOf(
            "item_id" to item.id,
            "store_id" to item.storeId,
            "type" to item.type.code,
            "name" to item.displayName(preferArabic),
            "name_en" to item.name,
            "name_ar" to item.nameAr,
            "store_name" to item.parentName,
            "category" to item.category,
            "price" to item.price,
            "discounted_price" to item.discountedPrice,
            "delivery_fee" to item.deliveryFee,
            "eta_mins" to item.avgEtaMins,
            "currency_code" to item.currency,
            "location" to item.location,
            "available" to item.isAvailable,
            "description" to item.description,
        )

    private fun isFallbackEligibleError(statusCode: Int, message: String?): Boolean {
        if (statusCode in listOf(404, 429, 500, 502, 503, 504)) return true
        val msg = message.orEmpty().lowercase()
        return listOf(
            "404", "429", "500", "502", "503", "504",
            "unavailable", "resource_exhausted", "not_found",
            "overloaded", "timeout", "failed",
        ).any { msg.contains(it) }
    }

    private fun containsArabic(text: String): Boolean =
        text.any { ch -> ch in '\u0600'..'\u06FF' }
}

/**
 * Local bilingual (Arabic + English) smart-search engine wired directly to the live
 * Supabase catalog (`stores`, `items`, `categories`). Used as offline/unconfigured fallback.
 */
class PlaceholderSmartChatRepository(
    private val ikeaClient: IkeaRapidApiClient = IkeaRapidApiClient(),
) : AiRepository {

    override suspend fun generateCatalogReply(
        userQuery: String,
        catalog: List<CatalogItem>,
        categories: List<ChatCategoryCard>,
        credentials: SupabaseCredentials,
        sessionContext: MudeefSessionContext,
        history: List<ChatMessage>,
        toolExecutor: MudeefToolExecutor?,
        lastSyncError: String?,
    ): SmartChatReply {
        val prefersArabic = sessionContext.lang == "ar" || containsArabic(userQuery)
        val ikeaStore = catalog.firstOrNull { it.id.startsWith("store:") && IkeaRapidApiClient.isIkeaStore(it) }
        val resolvedIkeaStoreId = ikeaStore?.storeId?.ifBlank { "ikea" } ?: "ikea"
        val resolvedIkeaStoreName = ikeaStore?.displayName(prefersArabic)
            ?: if (prefersArabic) "المتجر" else "Store"
        val resolvedCountry = ikeaStore?.countryCode?.ifBlank { sessionContext.countryCode }
            ?: sessionContext.countryCode

        val catIdMatch = Regex("category_id:\\s*([A-Za-z0-9_-]+)").find(userQuery)?.groupValues?.getOrNull(1)
        val ikeaCatNode = catIdMatch?.let { IkeaRapidApiClient.findCategoryNode(it) }
        if (ikeaCatNode != null) {
            if (ikeaCatNode.children.isNotEmpty()) {
                val childCards = IkeaRapidApiClient.toChatCategoryCards(
                    nodes = ikeaCatNode.children,
                    storeId = resolvedIkeaStoreId,
                    storeName = resolvedIkeaStoreName,
                    parentId = ikeaCatNode.id,
                )
                return SmartChatReply(
                    text = if (prefersArabic) {
                        "أقسام ${ikeaCatNode.nameAr} في $resolvedIkeaStoreName:"
                    } else {
                        "${ikeaCatNode.nameEn} departments in $resolvedIkeaStoreName:"
                    },
                    matchedItems = emptyList(),
                    categories = childCards,
                    quickReplies = defaultQuickReplies(prefersArabic),
                    isPlaceholderResponse = false,
                )
            } else {
                val queryTerm = if (prefersArabic) {
                    ikeaCatNode.queryAr.ifBlank { ikeaCatNode.nameAr }
                } else {
                    ikeaCatNode.queryEn.ifBlank { ikeaCatNode.nameEn }
                }
                val ikeaRes = ikeaClient.searchIkeaLive(
                    query = queryTerm,
                    countryCode = resolvedCountry,
                    lang = if (prefersArabic) "ar" else "en",
                    limit = 8,
                    endpointUrl = ikeaStore?.posEndpointUrl,
                    categoryId = ikeaCatNode.categoryId,
                )
                if (ikeaRes.ok && ikeaRes.items.isNotEmpty()) {
                    val liveItems = ikeaRes.items.map {
                        it.toCatalogItem(
                            storeId = resolvedIkeaStoreId,
                            storeNameAr = ikeaStore?.nameAr.orEmpty().ifBlank { "المتجر" },
                            storeNameEn = ikeaStore?.name.orEmpty().ifBlank { "Store" },
                            countryCode = resolvedCountry,
                            preferArabic = prefersArabic,
                        )
                    }
                    toolExecutor?.cacheExternalItems(liveItems)
                    return SmartChatReply(
                        text = if (prefersArabic) {
                            "نتائج ${ikeaCatNode.nameAr} المتاحة (${liveItems.size}):"
                        } else {
                            "Available ${ikeaCatNode.nameEn} results (${liveItems.size}):"
                        },
                        matchedItems = liveItems,
                        quickReplies = defaultQuickReplies(prefersArabic),
                        isPlaceholderResponse = false,
                    )
                } else if (!ikeaRes.configured) {
                    return SmartChatReply(
                        text = if (prefersArabic) {
                            "عرض الأصناف المباشرة لهذا القسم غير متاح حالياً، يمكنك تصفح المتاجر المتاحة."
                        } else {
                            "Live department items are currently unavailable. Feel free to browse other active stores."
                        },
                        matchedItems = listOfNotNull(ikeaStore),
                        quickReplies = defaultQuickReplies(prefersArabic),
                        isPlaceholderResponse = false,
                    )
                }
            }
        }

        if (IkeaRapidApiClient.looksLikeIkeaQuery(userQuery)) {
            val ikeaRes = ikeaClient.searchIkeaLive(
                query = userQuery,
                countryCode = resolvedCountry,
                lang = if (prefersArabic) "ar" else "en",
                limit = 8,
                endpointUrl = ikeaStore?.posEndpointUrl,
            )
            if (ikeaRes.ok && ikeaRes.items.isNotEmpty()) {
                val liveItems = ikeaRes.items.map {
                    it.toCatalogItem(
                        storeId = resolvedIkeaStoreId,
                        storeNameAr = ikeaStore?.nameAr.orEmpty().ifBlank { "المتجر" },
                        storeNameEn = ikeaStore?.name.orEmpty().ifBlank { "Store" },
                        countryCode = resolvedCountry,
                        preferArabic = prefersArabic,
                    )
                }
                toolExecutor?.cacheExternalItems(liveItems)
                return SmartChatReply(
                    text = if (prefersArabic) {
                        "نتائج البحث المتاحة في $resolvedIkeaStoreName (${liveItems.size} منتج):"
                    } else {
                        "Available results in $resolvedIkeaStoreName (${liveItems.size} items):"
                    },
                    matchedItems = liveItems,
                    categories = if (IkeaRapidApiClient.isBrowseOnlyQuery(userQuery)) {
                        IkeaRapidApiClient.toChatCategoryCards(
                            nodes = IkeaRapidApiClient.DEFAULT_IKEA_CATEGORIES,
                            storeId = resolvedIkeaStoreId,
                            storeName = resolvedIkeaStoreName,
                        )
                    } else {
                        emptyList()
                    },
                    quickReplies = defaultQuickReplies(prefersArabic),
                    isPlaceholderResponse = false,
                )
            }
            if (!ikeaRes.configured) {
                val topCats = IkeaRapidApiClient.toChatCategoryCards(
                    nodes = IkeaRapidApiClient.DEFAULT_IKEA_CATEGORIES,
                    storeId = resolvedIkeaStoreId,
                    storeName = resolvedIkeaStoreName,
                )
                return SmartChatReply(
                    text = if (prefersArabic) {
                        "أقسام المتجر جاهزة للتصفح أدناه، اختر القسم لعرض التفاصيل."
                    } else {
                        "Store departments are ready to browse below."
                    },
                    matchedItems = listOfNotNull(ikeaStore),
                    categories = topCats,
                    quickReplies = defaultQuickReplies(prefersArabic),
                    isPlaceholderResponse = false,
                )
            }
        }

        if (!credentials.isConfigured && catalog.isEmpty()) {
            val text = if (prefersArabic) {
                "الخدمة قيد التحديث حالياً، يرجى المحاولة بعد قليل."
            } else {
                "Service is temporarily unavailable. Please try again in a moment."
            }
            return SmartChatReply(
                text = text,
                matchedItems = emptyList(),
                quickReplies = defaultQuickReplies(prefersArabic),
                isPlaceholderResponse = false,
            )
        }

        if (catalog.isEmpty()) {
            val text = if (prefersArabic) {
                "لا توجد متاجر أو منتجات متاحة حالياً، يرجى التحديث بعد قليل."
            } else {
                "No stores or items are currently available. Please try refreshing shortly."
            }
            return SmartChatReply(
                text = text,
                matchedItems = emptyList(),
                quickReplies = defaultQuickReplies(prefersArabic),
                isPlaceholderResponse = false,
            )
        }

        val matches = rankMatches(userQuery, catalog).take(8)

        val replyText = if (matches.isEmpty()) {
            val fallbackActive = catalog.filter { it.isAvailable }.take(4)
            if (fallbackActive.isNotEmpty()) {
                if (prefersArabic) {
                    "لم أجد تطابقاً مباشراً لـ «$userQuery»، وهذه أبرز الخيارات المتاحة حالياً:"
                } else {
                    "No exact match for \"$userQuery\", here are currently active options:"
                }
            } else {
                if (prefersArabic) {
                    "لم أجد نتائج مطابقة لـ «$userQuery» حالياً."
                } else {
                    "No matching items were found for \"$userQuery\"."
                }
            }
        } else {
            val availableCount = matches.count { it.isAvailable }
            if (prefersArabic) {
                "هذه أبرز النتائج المتاحة لطلبك ($availableCount نشط حالياً):"
            } else {
                "Found ${matches.size} available options ($availableCount active):"
            }
        }

        val finalItems = if (matches.isNotEmpty()) matches else catalog.filter { it.isAvailable }.take(4)

        return SmartChatReply(
            text = replyText,
            matchedItems = finalItems,
            quickReplies = defaultQuickReplies(prefersArabic),
            isPlaceholderResponse = false,
        )
    }

    private fun defaultQuickReplies(prefersArabic: Boolean): List<String> =
        if (prefersArabic) {
            listOf("🍕 أبي أطلب وجبة", "🛍️ تصفح المتاجر", "✨ المتاجر المتاحة")
        } else {
            listOf("🍕 Order food", "🛍️ Shop stores", "✨ Active stores")
        }

    internal fun rankMatches(query: String, catalog: List<CatalogItem>): List<CatalogItem> {
        val q = normalizeArabic(query.trim().lowercase())
        val wantsRestaurant = q.contains("restaurant") || q.contains("مطعم") || q.contains("مطاعم")
        val wantsStore = q.contains("store") || q.contains("shop") || q.contains("متجر") ||
            q.contains("متاجر") || q.contains("محل") || q.contains("تسوق")
        val wantsMeal = q.contains("meal") || q.contains("food") || q.contains("eat") ||
            q.contains("وجب") || q.contains("اكل") || q.contains("طعام") || q.contains("غداء") ||
            q.contains("عشاء") || q.contains("قهو") || q.contains("مشروب")
        val wantsService = q.contains("service") || q.contains("delivery") || q.contains("catering") ||
            q.contains("خدم") || q.contains("توصيل") || q.contains("حجز") || q.contains("صيان")
        val wantsAvailable = q.contains("available") || q.contains("open") || q.contains("active") ||
            q.contains("متاح") || q.contains("متوفر") || q.contains("نشط") || q.contains("مفتوح")
        val wantsFast = q.contains("fast") || q.contains("quick") || q.contains("اسرع") || q.contains("سريع")

        val stopWords = setOf(
            "restaurant", "restaurants", "store", "stores", "meal", "meals", "service", "services",
            "available", "active", "best", "top", "rated", "fastest", "delivery", "find", "search",
            "show", "me", "for", "the", "options", "what", "have", "you", "hello", "hi", "please",
            "order", "shop", "drinks", "cafes", "home", "deals", "view",
            "مطعم", "مطاعم", "متجر", "متاجر", "محل", "محلات", "وجبه", "وجبات", "خدمه", "خدمات",
            "متاح", "متاحه", "متوفر", "متوفره", "نشط", "افضل", "اسرع", "توصيل", "ابحث", "بحث",
            "عن", "في", "من", "الى", "على", "اريد", "ابي", "ابغي", "ابغى", "اكو", "شنو", "وش",
            "ايش", "ماذا", "هل", "عندكم", "موجود", "ممكن", "شوف", "عطني", "وريني", "اقترح",
            "اعرض", "كل", "جميع", "مرحبا", "اهلا", "هلا", "السلام", "عليكم", "والخدمات", "والمتاجر",
            "اطلب", "طلب", "حجز", "طعام", "اكل", "تسوق", "ادور", "عروض", "وصيانه", "ومشروبات",
        )
        val keywords = q.split(Regex("[\\s,،.؟?!🍕☕✨🛋️🏷️🛒🔍🗑️📦]+"))
            .map { it.trim() }
            .filter { it.length >= 2 && it !in stopWords }

        val anyTypeFilter = wantsRestaurant || wantsStore || wantsMeal || wantsService

        val scored = catalog.mapNotNull { item ->
            if (!item.isAvailable) return@mapNotNull null

            val typeMatches = !anyTypeFilter ||
                (wantsRestaurant && item.type == CatalogType.RESTAURANT) ||
                (wantsStore && (item.type == CatalogType.STORE || item.type == CatalogType.SERVICE || item.type == CatalogType.PRODUCT)) ||
                (wantsMeal && item.type == CatalogType.MEAL) ||
                (wantsService && (item.type == CatalogType.SERVICE || item.type == CatalogType.STORE || item.type == CatalogType.PRODUCT))

            if (!typeMatches) return@mapNotNull null

            val haystack = normalizeArabic(
                buildString {
                    append(item.name).append(' ')
                    append(item.nameAr).append(' ')
                    append(item.category).append(' ')
                    append(item.description).append(' ')
                    append(item.location).append(' ')
                    append(item.parentName)
                }.lowercase(),
            )

            val keywordHits = if (keywords.isEmpty()) 1 else keywords.count { haystack.contains(it) }
            if (keywords.isNotEmpty() && keywordHits == 0) return@mapNotNull null

            var score = keywordHits * 10.0
            if (item.isAvailable) score += 5.0
            score += (item.rating ?: 0.0)
            if (wantsFast && item.description.contains("ETA ~")) {
                val mins = Regex("ETA ~(\\d+)m").find(item.description)?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (mins != null) score += (200 - mins).coerceAtLeast(0) / 10.0
            }
            item to score
        }

        return scored
            .sortedByDescending { it.second }
            .map { it.first }
    }

    private fun normalizeArabic(input: String): String =
        input
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')

    private fun containsArabic(text: String): Boolean =
        text.any { ch -> ch in '\u0600'..'\u06FF' }
}
