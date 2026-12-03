package com.example.data.remote

import com.example.data.model.CatalogItem
import com.example.data.model.CatalogType
import com.example.data.model.ChatCategoryCard
import com.example.data.model.CountryCurrencyMeta
import com.example.data.model.MudeefMoshi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class IkeaCategoryNode(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val icon: String,
    val queryAr: String = "",
    val queryEn: String = "",
    val categoryId: String? = null,
    val children: List<IkeaCategoryNode> = emptyList(),
)

data class IkeaLiveItem(
    val itemId: String,
    val externalSku: String,
    val nameAr: String,
    val nameEn: String,
    val descAr: String,
    val descEn: String,
    val price: Double,
    val apiCurrency: String? = null,
    val imageUrl: String? = null,
    val productUrl: String? = null,
    val inStock: Boolean = true,
    val stockLabelAr: String,
    val stockLabelEn: String,
) {
    fun toCatalogItem(
        storeId: String,
        storeNameAr: String,
        storeNameEn: String,
        countryCode: String,
        preferArabic: Boolean,
    ): CatalogItem {
        val cc = countryCode.trim().uppercase().ifBlank { "KW" }
        val currency = apiCurrency?.takeIf { it.isNotBlank() }
            ?: CountryCurrencyMeta.forCountry(cc).currencyCode
        val parentLabel = if (preferArabic) {
            storeNameAr.ifBlank { storeNameEn }
        } else {
            storeNameEn.ifBlank { storeNameAr }
        }
        return CatalogItem(
            id = itemId,
            type = CatalogType.STORE,
            name = nameEn.ifBlank { nameAr },
            nameAr = nameAr.ifBlank { nameEn },
            category = "IKEA",
            description = if (preferArabic) descAr else descEn,
            price = price.takeIf { it > 0.0 },
            countryCode = cc,
            currency = currency,
            imageUrl = imageUrl,
            parentName = parentLabel.ifBlank { if (preferArabic) "ايكيا" else "IKEA" },
            storeId = storeId,
            externalSku = externalSku,
            stockLabel = if (preferArabic) stockLabelAr else stockLabelEn,
            posProvider = "ikea_rapidapi",
            productUrl = productUrl,
            isAvailable = inStock,
            updatedAt = System.currentTimeMillis(),
        )
    }
}

data class IkeaSearchResponse(
    val ok: Boolean,
    val configured: Boolean,
    val items: List<IkeaLiveItem>,
    val error: String? = null,
    val endpointUsed: String? = null,
)

data class IkeaCategoriesResponse(
    val ok: Boolean,
    val source: String,
    val categories: List<IkeaCategoryNode>,
)

/**
 * Kotlin conversion of `ikeaRapidApi.ts` – Adapter for RapidAPI IKEA (`ikea10`).
 * Fetches live product availability, pricing, SKUs, and product links using `BuildConfig.RAPIDAPI_KEY`.
 */
class IkeaRapidApiClient(
    private val credentialsProvider: () -> IkeaRapidApiCredentials = { IkeaConfig.current() },
    private val httpClient: OkHttpClient = defaultOkHttpClient(),
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
) {
    private data class CategoriesCacheEntry(
        val expiresAt: Long,
        val source: String,
        val categories: List<IkeaCategoryNode>,
    )

    private data class SearchCacheEntry(
        val expiresAt: Long,
        val data: IkeaSearchResponse,
    )

    private val categoriesCache = ConcurrentHashMap<String, CategoriesCacheEntry>()
    private val unsupportedEndpoints = ConcurrentHashMap<String, Long>()
    private val searchCache = LinkedHashMap<String, SearchCacheEntry>(64, 0.75f, true)
    private val inFlightSearches = ConcurrentHashMap<String, CompletableDeferred<IkeaSearchResponse>>()
    private val anyJsonAdapter = MudeefMoshi.instance.adapter(Any::class.java)

    suspend fun fetchIkeaCategoriesLive(
        countryCode: String,
        lang: String,
        categoriesEndpoint: String? = null,
        host: String? = null,
        fallbackCategories: List<IkeaCategoryNode> = DEFAULT_IKEA_CATEGORIES,
    ): IkeaCategoriesResponse {
        val fallbackTree = fallbackCategories.ifEmpty { DEFAULT_IKEA_CATEGORIES }
        val normalizedLang = if (lang.equals("ar", ignoreCase = true)) "ar" else "en"
        val cacheKey = "${countryCode.lowercase()}:$normalizedLang:${categoriesEndpoint ?: "default"}"
        val now = timeProvider()
        val cached = categoriesCache[cacheKey]
        if (cached != null && cached.expiresAt > now) {
            return IkeaCategoriesResponse(ok = true, source = cached.source, categories = cached.categories)
        }

        val creds = credentialsProvider()
        if (!creds.isConfigured || categoriesEndpoint.isNullOrBlank()) {
            return IkeaCategoriesResponse(ok = true, source = "db_config", categories = fallbackTree)
        }

        val target = resolveRapidApiTarget(
            endpointUrl = categoriesEndpoint,
            host = host ?: creds.host,
            defaultPath = "/api/ikea/v1/categories",
        )
        val unsupportedUntil = unsupportedEndpoints[target.baseUrl]
        if (unsupportedUntil != null && unsupportedUntil > now) {
            return IkeaCategoriesResponse(ok = true, source = "db_config", categories = fallbackTree)
        }

        return withContext(Dispatchers.IO) {
            try {
                val url = buildUrl(
                    baseUrl = target.baseUrl,
                    queryParams = mapOf(
                        "country" to countryCode.trim().ifBlank { "KW" }.lowercase(),
                        "language" to normalizedLang,
                    ),
                )
                if (url != null) {
                    val req = Request.Builder()
                        .url(url)
                        .get()
                        .header("X-RapidAPI-Key", creds.apiKey)
                        .header("X-RapidAPI-Host", target.host)
                        .header("Accept", "application/json")
                        .build()

                    httpClient.newCall(req).execute().use { res ->
                        if (res.isSuccessful) {
                            val rawBody = res.body?.string().orEmpty()
                            val parsedJson = parseJsonAny(rawBody)
                            val rawArr: List<Any?> = when (parsedJson) {
                                is List<*> -> parsedJson
                                is Map<*, *> -> {
                                    (parsedJson["categories"] as? List<*>)
                                        ?: (parsedJson["results"] as? List<*>)
                                        ?: (parsedJson["data"] as? List<*>)
                                        ?: emptyList<Any?>()
                                }
                                else -> emptyList()
                            }
                            val normalized = normalizeRemoteCategories(rawArr)
                            if (normalized.isNotEmpty()) {
                                categoriesCache[cacheKey] = CategoriesCacheEntry(
                                    expiresAt = timeProvider() + CATEGORIES_CACHE_TTL_MS,
                                    source = "live_api",
                                    categories = normalized,
                                )
                                return@withContext IkeaCategoriesResponse(
                                    ok = true,
                                    source = "live_api",
                                    categories = normalized,
                                )
                            }
                        } else {
                            unsupportedEndpoints[target.baseUrl] = timeProvider() + UNSUPPORTED_ENDPOINT_TTL_MS
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                unsupportedEndpoints[target.baseUrl] = timeProvider() + 5 * 60 * 1000L
            }

            categoriesCache[cacheKey] = CategoriesCacheEntry(
                expiresAt = timeProvider() + 2 * 60 * 1000L,
                source = "db_config",
                categories = fallbackTree,
            )
            IkeaCategoriesResponse(ok = true, source = "db_config", categories = fallbackTree)
        }
    }

    suspend fun searchIkeaLive(
        query: String,
        countryCode: String = "KW",
        lang: String = "ar",
        limit: Int = 10,
        endpointUrl: String? = null,
        host: String? = null,
        categoryId: String? = null,
        categoryProductsEndpoint: String? = null,
    ): IkeaSearchResponse {
        val creds = credentialsProvider()
        val language = if (lang.equals("ar", ignoreCase = true)) "ar" else "en"
        val keyword = normalizeIkeaKeyword(query, language)
        val country = countryCode.trim().ifBlank { "KW" }.lowercase()
        val maxItems = limit.coerceIn(1, 20)

        val target = resolveRapidApiTarget(
            endpointUrl = endpointUrl,
            host = host ?: creds.host,
            defaultPath = "/api/ikea/v1/search",
        )

        val searchCacheKey = "$country:$language:${keyword.lowercase()}:${categoryId.orEmpty()}:${target.baseUrl}:$maxItems"
        val now = timeProvider()
        synchronized(searchCache) {
            val cached = searchCache[searchCacheKey]
            if (cached != null && cached.expiresAt > now) {
                return cached.data
            }
        }

        val deferred = CompletableDeferred<IkeaSearchResponse>()
        val existing = inFlightSearches.putIfAbsent(searchCacheKey, deferred)
        if (existing != null) {
            return existing.await()
        }

        return try {
            val result = withContext(Dispatchers.IO) {
                val rapidRes = if (creds.isConfigured) {
                    executeSearchRequest(
                        apiKey = creds.apiKey,
                        host = target.host,
                        baseUrl = target.baseUrl,
                        keyword = keyword,
                        country = country,
                        language = language,
                        maxItems = maxItems,
                        categoryId = categoryId,
                        categoryProductsEndpoint = categoryProductsEndpoint,
                    )
                } else {
                    null
                }
                if (rapidRes != null && rapidRes.ok && rapidRes.items.isNotEmpty()) {
                    rapidRes
                } else {
                    val publicRes = executePublicIkeaSearch(
                        keyword = keyword,
                        country = country,
                        language = language,
                        maxItems = maxItems,
                    )
                    if (publicRes.ok && publicRes.items.isNotEmpty()) {
                        publicRes
                    } else {
                        rapidRes ?: publicRes
                    }
                }
            }
            if (result.ok && result.items.isNotEmpty()) {
                synchronized(searchCache) {
                    if (searchCache.size >= 150) {
                        val firstKey = searchCache.keys.firstOrNull()
                        if (firstKey != null) searchCache.remove(firstKey)
                    }
                    searchCache[searchCacheKey] = SearchCacheEntry(
                        expiresAt = timeProvider() + SEARCH_CACHE_TTL_MS,
                        data = result,
                    )
                }
            }
            deferred.complete(result)
            result
        } catch (e: CancellationException) {
            deferred.cancel(e)
            throw e
        } catch (e: Exception) {
            val failure = IkeaSearchResponse(
                ok = false,
                configured = true,
                items = emptyList(),
                endpointUsed = target.baseUrl,
                error = e.message ?: "Network error calling IKEA search",
            )
            deferred.complete(failure)
            failure
        } finally {
            inFlightSearches.remove(searchCacheKey, deferred)
        }
    }

    private fun executePublicIkeaSearch(
        keyword: String,
        country: String,
        language: String,
        maxItems: Int,
    ): IkeaSearchResponse {
        val publicUrl = buildUrl(
            baseUrl = "https://sik.search.blue.cdtapps.com/$country/$language/search-result-page",
            queryParams = mapOf(
                "q" to keyword,
                "c" to "sr",
                "size" to maxItems.toString(),
            ),
        ) ?: return IkeaSearchResponse(
            ok = false,
            configured = true,
            items = emptyList(),
            error = "Invalid public IKEA search URL",
        )

        return try {
            val req = Request.Builder()
                .url(publicUrl)
                .get()
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { res ->
                val bodyStr = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return IkeaSearchResponse(
                        ok = false,
                        configured = true,
                        items = emptyList(),
                        endpointUsed = publicUrl.toString(),
                        error = "IKEA search HTTP ${res.code}",
                    )
                }
                val parsed = parseJsonAny(bodyStr)
                parseSearchPayload(
                    payload = parsed,
                    countryCode = country,
                    lang = language,
                    limit = maxItems,
                    usedEndpoint = publicUrl.toString(),
                )
            }
        } catch (e: Exception) {
            IkeaSearchResponse(
                ok = false,
                configured = true,
                items = emptyList(),
                endpointUsed = publicUrl.toString(),
                error = e.message ?: "Network error querying IKEA catalog",
            )
        }
    }

    private fun executeSearchRequest(
        apiKey: String,
        host: String,
        baseUrl: String,
        keyword: String,
        country: String,
        language: String,
        maxItems: Int,
        categoryId: String?,
        categoryProductsEndpoint: String?,
    ): IkeaSearchResponse {
        var rawArray: List<Map<String, Any?>> = emptyList()
        val searchHttpUrl = buildUrl(
            baseUrl = baseUrl,
            queryParams = mapOf(
                "country" to country,
                "language" to language,
                "query" to keyword,
                "page" to "1",
                "sort" to "relevance",
            ),
        ) ?: return IkeaSearchResponse(
            ok = false,
            configured = true,
            items = emptyList(),
            error = "Invalid RapidAPI IKEA search URL: $baseUrl",
        )
        var usedEndpoint = searchHttpUrl.toString()

        // If a numeric categoryId & categoryProductsEndpoint are passed, probe it first
        if (!categoryId.isNullOrBlank() && !categoryProductsEndpoint.isNullOrBlank() && categoryId.all { it.isDigit() }) {
            val encodedId = URLEncoder.encode(categoryId, "UTF-8")
            val catPath = categoryProductsEndpoint.replace("{category_id}", encodedId)
            val catTarget = resolveRapidApiTarget(endpointUrl = catPath, host = host, defaultPath = catPath)
            val unsupportedUntil = unsupportedEndpoints[catTarget.baseUrl]
            if (unsupportedUntil == null || unsupportedUntil <= timeProvider()) {
                val catUrl = buildUrl(
                    baseUrl = catTarget.baseUrl,
                    queryParams = mapOf(
                        "country" to country,
                        "language" to language,
                        "page" to "1",
                    ),
                )
                if (catUrl != null) {
                    runCatching {
                        val req = Request.Builder()
                            .url(catUrl)
                            .get()
                            .header("X-RapidAPI-Key", apiKey)
                            .header("X-RapidAPI-Host", host)
                            .header("Accept", "application/json")
                            .build()
                        httpClient.newCall(req).execute().use { res ->
                            if (res.isSuccessful) {
                                val parsed = parseJsonAny(res.body?.string().orEmpty())
                                val arr = extractItemsArray(parsed)
                                if (arr.isNotEmpty()) {
                                    rawArray = arr
                                    usedEndpoint = catUrl.toString()
                                }
                            } else {
                                unsupportedEndpoints[catTarget.baseUrl] = timeProvider() + UNSUPPORTED_ENDPOINT_TTL_MS
                            }
                        }
                    }
                }
            }
        }

        if (rawArray.isEmpty()) {
            val req = Request.Builder()
                .url(searchHttpUrl)
                .get()
                .header("X-RapidAPI-Key", apiKey)
                .header("X-RapidAPI-Host", host)
                .header("Accept", "application/json")
                .build()

            httpClient.newCall(req).execute().use { res ->
                val bodyStr = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return IkeaSearchResponse(
                        ok = false,
                        configured = true,
                        items = emptyList(),
                        endpointUsed = searchHttpUrl.toString(),
                        error = "RapidAPI HTTP ${res.code} (${searchHttpUrl.encodedPath}): ${bodyStr.take(200)}",
                    )
                }
                val parsed = parseJsonAny(bodyStr)
                return parseSearchPayload(
                    payload = parsed,
                    countryCode = country,
                    lang = language,
                    limit = maxItems,
                    usedEndpoint = searchHttpUrl.toString(),
                )
            }
        }

        return buildResponseFromRawArray(
            rawArray = rawArray,
            countryCode = country,
            lang = language,
            limit = maxItems,
            usedEndpoint = usedEndpoint,
        )
    }

    internal fun parseJsonAny(rawJson: String): Any? =
        if (rawJson.isBlank()) null else runCatching { anyJsonAdapter.fromJson(rawJson) }.getOrNull()

    private fun buildUrl(baseUrl: String, queryParams: Map<String, String>): HttpUrl? {
        val parsed = baseUrl.toHttpUrlOrNull() ?: return null
        val builder = parsed.newBuilder()
        queryParams.forEach { (k, v) ->
            builder.setQueryParameter(k, v)
        }
        return builder.build()
    }

    companion object {
        private const val CATEGORIES_CACHE_TTL_MS = 30 * 60 * 1000L
        private const val UNSUPPORTED_ENDPOINT_TTL_MS = 60 * 60 * 1000L
        private const val SEARCH_CACHE_TTL_MS = 5 * 60 * 1000L

        val DEFAULT_IKEA_CATEGORIES: List<IkeaCategoryNode> = listOf(
            IkeaCategoryNode(
                id = "living_room",
                nameAr = "غرف المعيشة",
                nameEn = "Living Room",
                icon = "Sofa",
                queryAr = "كنبة",
                queryEn = "sofa",
                children = listOf(
                    IkeaCategoryNode("sofas", "كنب وصوفا", "Sofas & Sectionals", "Sofa", "كنبة", "sofa"),
                    IkeaCategoryNode("armchairs", "كراسي استرخاء", "Armchairs", "Armchair", "كرسي استرخاء", "armchair"),
                    IkeaCategoryNode("coffee_tables", "طاولات قهوة", "Coffee Tables", "Coffee", "طاولة قهوة", "coffee table"),
                    IkeaCategoryNode("tv_units", "وحدات تلفزيون", "TV & Media Units", "Tv", "طاولة تلفزيون", "tv bench"),
                ),
            ),
            IkeaCategoryNode(
                id = "bedroom",
                nameAr = "غرف النوم",
                nameEn = "Bedroom",
                icon = "BedDouble",
                queryAr = "سرير",
                queryEn = "bed",
                children = listOf(
                    IkeaCategoryNode("beds", "أسرّة", "Beds", "BedDouble", "سرير", "bed"),
                    IkeaCategoryNode("wardrobes", "خزائن ودواليب", "Wardrobes", "DoorClosed", "خزانة", "wardrobe"),
                    IkeaCategoryNode("mattresses", "مراتب", "Mattresses", "BedSingle", "مرتبة", "mattress"),
                ),
            ),
            IkeaCategoryNode(
                id = "workspace",
                nameAr = "المكتب والدراسة",
                nameEn = "Home Office",
                icon = "Laptop",
                queryAr = "مكتب",
                queryEn = "desk",
                children = listOf(
                    IkeaCategoryNode("desks", "مكاتب", "Desks", "Table2", "مكتب", "desk"),
                    IkeaCategoryNode("office_chairs", "كراسي مكتب", "Office Chairs", "Armchair", "كرسي مكتب", "office chair"),
                    IkeaCategoryNode("bookcases", "مكتبات ورفوف", "Bookcases & Shelves", "BookOpen", "رفوف", "bookcase"),
                ),
            ),
            IkeaCategoryNode(
                id = "dining_kitchen",
                nameAr = "المطبخ وغرف الطعام",
                nameEn = "Kitchen & Dining",
                icon = "UtensilsCrossed",
                queryAr = "طاولة طعام",
                queryEn = "dining table",
                children = listOf(
                    IkeaCategoryNode("dining_tables", "طاولات طعام", "Dining Tables", "Utensils", "طاولة طعام", "dining table"),
                    IkeaCategoryNode("dining_chairs", "كراسي طعام", "Dining Chairs", "Armchair", "كرسي طعام", "dining chair"),
                    IkeaCategoryNode("kitchen_storage", "تنظيم المطبخ", "Kitchen Organizers", "CookingPot", "مطبخ", "kitchen storage"),
                ),
            ),
            IkeaCategoryNode(
                id = "lighting",
                nameAr = "الإضاءة",
                nameEn = "Lighting",
                icon = "Lamp",
                queryAr = "مصباح",
                queryEn = "lamp",
                children = listOf(
                    IkeaCategoryNode("lamps", "مصابيح أرضية وطاولة", "Table & Floor Lamps", "LampFloor", "مصباح", "lamp"),
                    IkeaCategoryNode("ceiling_lights", "إضاءة سقف", "Ceiling Lights", "Lightbulb", "إضاءة", "ceiling light"),
                ),
            ),
            IkeaCategoryNode(
                id = "storage_decor",
                nameAr = "التخزين والديكور",
                nameEn = "Storage & Decor",
                icon = "Package",
                queryAr = "وحدة تخزين",
                queryEn = "storage",
                children = listOf(
                    IkeaCategoryNode("cabinets", "وحدات تخزين", "Storage Cabinets", "Archive", "تخزين", "storage unit"),
                    IkeaCategoryNode("rugs", "سجاد", "Rugs", "Layers", "سجادة", "rug"),
                    IkeaCategoryNode("mirrors", "مرايا", "Mirrors", "Sparkles", "مرآة", "mirror"),
                ),
            ),
        )

        private fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()

        fun isIkeaStore(item: CatalogItem): Boolean {
            if (item.posProvider.equals("ikea_rapidapi", ignoreCase = true)) return true
            if (item.posEndpointUrl.contains("ikea", ignoreCase = true)) return true
            val combined = "${item.name} ${item.nameAr} ${item.category}".lowercase()
            return combined.contains("ikea") || combined.contains("ايكيا") || combined.contains("إيكيا")
        }

        fun looksLikeIkeaQuery(query: String): Boolean {
            val q = query.lowercase()
            if (q.contains("ikea") || q.contains("ايكيا") || q.contains("إيكيا")) return true
            val furnitureHints = listOf(
                "كنبة", "كنب", "صوفا", "أريكة", "سرير", "أسرّة", "اسرة", "مرتبة", "مراتب",
                "خزانة", "خزانه", "دولاب", "طاولة", "طاولات", "ترابيزة", "سفرة",
                "مكتب", "مكاتب", "كرسي", "كراسي", "هزاز", "هزّاز", "مقعد", "مقاعد",
                "مصباح", "إضاءة", "اضاءة", "رفوف", "مكتبة", "سجاد", "سجادة", "مرآة", "مرايا",
                "تخزين", "تلفزيون", "بوف", "وسادة", "مخدة", "مفرش", "ستارة", "ستائر",
                "كومود", "انتريه", "صالون",
                "sofa", "couch", "sectional", "armchair", "chair", "rocking", "wardrobe",
                "mattress", "bookcase", "tv bench", "coffee table", "dining table", "lamp", "mirror", "rug", "desk",
            )
            return furnitureHints.any { q.contains(it) }
        }

        fun isBrowseOnlyQuery(rawQuery: String): Boolean {
            val q = rawQuery.trim()
            val lower = q.lowercase()
            return q.isEmpty() ||
                lower == "ikea" ||
                q == "ايكيا" ||
                q == "إيكيا" ||
                q.contains("تسوق من إيكيا") ||
                q.contains("تسوق من ايكيا") ||
                lower.contains("shop ikea")
        }

        fun findCategoryNode(
            id: String,
            tree: List<IkeaCategoryNode> = DEFAULT_IKEA_CATEGORIES,
        ): IkeaCategoryNode? {
            if (id.isBlank()) return null
            for (node in tree) {
                if (node.id == id || node.categoryId == id) return node
                val childMatch = findCategoryNode(id, node.children)
                if (childMatch != null) return childMatch
            }
            return null
        }

        fun toChatCategoryCards(
            nodes: List<IkeaCategoryNode>,
            storeId: String,
            storeName: String,
            parentId: String = "",
        ): List<ChatCategoryCard> = nodes.map { node ->
            ChatCategoryCard(
                id = node.id,
                name = node.nameEn,
                nameAr = node.nameAr,
                storeId = storeId,
                storeName = storeName,
                parentId = parentId,
                childCount = node.children.size,
                icon = node.icon,
                queryAr = node.queryAr,
                queryEn = node.queryEn,
            )
        }

        fun toAsciiDigits(str: String): String = buildString(str.length) {
            for (ch in str) {
                when (ch) {
                    in '\u0660'..'\u0669' -> append(('0'.code + (ch.code - 0x0660)).toChar())
                    in '\u06F0'..'\u06F9' -> append(('0'.code + (ch.code - 0x06F0)).toChar())
                    '٫' -> append('.')
                    '٬' -> append(',')
                    else -> append(ch)
                }
            }
        }

        fun parseNumericPrice(raw: Any?, depth: Int = 0): Double? {
            if (depth > 5 || raw == null) return null
            if (raw is Number) {
                val d = raw.toDouble()
                return if (d.isFinite() && d > 0.0) d else null
            }
            if (raw is String) {
                val ascii = toAsciiDigits(raw).trim()
                val match = Regex("""\d+(?:,\d{3})*(?:\.\d+)?""").find(ascii)
                if (match != null) {
                    val num = match.value.replace(",", "").toDoubleOrNull()
                    if (num != null && num.isFinite() && num > 0.0) return num
                }
                return null
            }
            if (raw is Map<*, *>) {
                // Handle IKEA structured { wholeNumber, decimals } format
                val wholeRaw = raw["wholeNumber"]
                if (wholeRaw != null) {
                    val whole = toAsciiDigits(wholeRaw.toString()).replace(Regex("""[^\d]"""), "")
                    val decRaw = raw["decimals"]
                    val dec = if (decRaw != null) {
                        toAsciiDigits(decRaw.toString()).replace(Regex("""[^\d]"""), "")
                    } else {
                        ""
                    }
                    if (whole.isNotEmpty()) {
                        val combined = if (dec.isNotEmpty()) "$whole.$dec".toDoubleOrNull() else whole.toDoubleOrNull()
                        if (combined != null && combined.isFinite() && combined > 0.0) return combined
                    }
                }

                val priorityKeys = listOf(
                    "numeral", "priceNumeral", "price_numeral",
                    "currentPrice", "current_price",
                    "salesPrice", "sales_price",
                    "current", "value", "amount", "price", "main",
                    "regular", "regularPrice", "discounted", "min",
                    "formatted", "display", "text",
                )
                for (key in priorityKeys) {
                    val v = raw[key]
                    if (v != null) {
                        val parsed = parseNumericPrice(v, depth + 1)
                        if (parsed != null && parsed > 0.0) return parsed
                    }
                }

                val skipRegex = Regex("currency|code|unit|id|sku|url|image|prefix|suffix", RegexOption.IGNORE_CASE)
                for ((k, v) in raw) {
                    val keyName = k?.toString().orEmpty()
                    if (skipRegex.containsMatchIn(keyName)) continue
                    val parsed = parseNumericPrice(v, depth + 1)
                    if (parsed != null && parsed > 0.0) return parsed
                }
            }
            return null
        }

        fun normalizeIkeaKeyword(rawQuery: String, lang: String): String {
            val q = rawQuery.trim()
            if (isBrowseOnlyQuery(q)) {
                return if (lang == "ar") "كنبة" else "sofa"
            }
            var cleaned = q
                .replace(Regex("[🛋️🔍✨?!؟.,]+"), " ")
                .replace(Regex("إيكيا|ايكيا"), " ")
                .replace(Regex("\\bikea\\b", RegexOption.IGNORE_CASE), " ")
                .replace(
                    Regex("(?:^|\\s)(?:عايز|عاوز|محتاج|بدي|أبي|ابي|ابغي|ابغى|أريد|اريد|ممكن|عندكم|ابحث لي عن|ابحث عن|دور على|وريني|عطني|شوف لي)(?=\\s|$)"),
                    " ",
                )
                .replace(
                    Regex("\\b(?:i want|want|need|looking for|search for|find me|find|show me)\\b", RegexOption.IGNORE_CASE),
                    " ",
                )
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.isEmpty()) {
                cleaned = q.replace(Regex("إيكيا|ايكيا"), "")
                    .replace(Regex("ikea", RegexOption.IGNORE_CASE), "")
                    .trim()
            }
            return cleaned.ifEmpty { if (lang == "ar") "كنبة" else "sofa" }
        }

        @Suppress("UNCHECKED_CAST")
        fun extractItemsArray(payload: Any?): List<Map<String, Any?>> {
            fun asMapList(candidate: Any?): List<Map<String, Any?>> =
                (candidate as? List<*>)?.mapNotNull { it as? Map<String, Any?> }.orEmpty()

            if (payload == null) return emptyList()
            if (payload is List<*>) return asMapList(payload)
            if (payload !is Map<*, *>) return emptyList()

            val directKeys = listOf("results", "products", "items")
            for (k in directKeys) {
                val arr = asMapList(payload[k])
                if (arr.isNotEmpty()) return arr
            }

            val dataObj = payload["data"]
            if (dataObj is List<*>) return asMapList(dataObj)
            if (dataObj is Map<*, *>) {
                for (k in directKeys) {
                    val arr = asMapList(dataObj[k])
                    if (arr.isNotEmpty()) return arr
                }
            }

            val srp = (((payload["searchResultPage"] as? Map<*, *>)
                ?.get("products") as? Map<*, *>)
                ?.get("main") as? Map<*, *>)
                ?.get("items")
            val srpList = asMapList(srp)
            if (srpList.isNotEmpty()) return srpList

            val resultObj = payload["result"] as? Map<*, *>
            if (resultObj != null) {
                asMapList(resultObj["products"]).takeIf { it.isNotEmpty() }?.let { return it }
                asMapList(resultObj["items"]).takeIf { it.isNotEmpty() }?.let { return it }
            }
            return emptyList()
        }

        fun parseSearchPayload(
            payload: Any?,
            countryCode: String,
            lang: String,
            limit: Int = 10,
            usedEndpoint: String? = null,
        ): IkeaSearchResponse = buildResponseFromRawArray(
            rawArray = extractItemsArray(payload),
            countryCode = countryCode,
            lang = lang,
            limit = limit,
            usedEndpoint = usedEndpoint,
        )

        private fun buildResponseFromRawArray(
            rawArray: List<Map<String, Any?>>,
            countryCode: String,
            lang: String,
            limit: Int,
            usedEndpoint: String?,
        ): IkeaSearchResponse {
            val country = countryCode.trim().ifBlank { "kw" }.lowercase()
            val language = if (lang.equals("ar", ignoreCase = true)) "ar" else "en"

            val items = rawArray
                .take(limit)
                .mapIndexedNotNull { idx, entry ->
                    @Suppress("UNCHECKED_CAST")
                    val prod = (entry["product"] as? Map<String, Any?>) ?: entry
                    val rawSku = firstString(
                        prod,
                        "id", "productId", "product_id", "itemNo", "item_no",
                        "itemNoGlobal", "articleNumber", "article_number", "sku", "code",
                    ) ?: "item_$idx"
                    val sku = rawSku.replace(".", "")

                    val title = firstString(
                        prod,
                        "name", "title", "productName", "displayName",
                    ) ?: "IKEA $sku"

                    val subDesc = firstString(
                        prod,
                        "typeName", "type_name", "itemMeasureReferenceText",
                        "subTitle", "subtitle", "description", "category",
                    ).orEmpty()

                    val variantsFirst = ((prod["variants"] as? List<*>)?.firstOrNull() as? Map<*, *>)
                    val variantMap = prod["variant"] as? Map<*, *>
                    val parsedPrice = parseNumericPrice(prod["salesPrice"])
                        ?: parseNumericPrice(prod["sales_price"])
                        ?: parseNumericPrice(prod["price"])
                        ?: parseNumericPrice(prod["currentPrice"])
                        ?: parseNumericPrice(prod["current_price"])
                        ?: parseNumericPrice(prod["priceNumeral"])
                        ?: parseNumericPrice(prod["price_numeral"])
                        ?: parseNumericPrice(prod["regularPrice"])
                        ?: parseNumericPrice(prod["formattedPrice"])
                        ?: parseNumericPrice(prod["priceText"])
                        ?: parseNumericPrice(prod["priceUnit"])
                        ?: parseNumericPrice(prod["unitPrice"])
                        ?: parseNumericPrice(variantMap?.get("price"))
                        ?: parseNumericPrice(variantsFirst?.get("price"))
                        ?: parseNumericPrice(entry["salesPrice"])
                        ?: parseNumericPrice(entry["price"])
                        ?: 0.0

                    val salesPriceMap = prod["salesPrice"] as? Map<*, *>
                    val priceMap = prod["price"] as? Map<*, *>
                    val apiCurrency = (salesPriceMap?.get("currencyCode") as? String)
                        ?: (priceMap?.get("currency") as? String)
                        ?: (priceMap?.get("currencyCode") as? String)
                        ?: (prod["currency"] as? String)

                    val imageUrl = extractImageUrl(prod)
                    val productUrl = firstString(
                        prod,
                        "pipUrl", "pip_url", "url", "productUrl", "product_url", "link",
                    ) ?: "https://www.ikea.com/$country/$language/p/-$sku/"

                    val explicitStock = extractStockBoolean(prod)
                    val fullTitle = if (subDesc.isNotEmpty()) "$title ($subDesc)" else title

                    if (parsedPrice <= 0.0 && title.isEmpty()) {
                        null
                    } else {
                        IkeaLiveItem(
                            itemId = "ikea_${country.uppercase()}_$sku",
                            externalSku = sku,
                            nameAr = fullTitle,
                            nameEn = fullTitle,
                            descAr = subDesc.ifEmpty { "منتج إيكيا الأصلي · رقم الصنف $sku" },
                            descEn = subDesc.ifEmpty { "Original IKEA product · Article #$sku" },
                            price = parsedPrice,
                            apiCurrency = apiCurrency?.takeIf { it.isNotBlank() },
                            imageUrl = imageUrl,
                            productUrl = productUrl,
                            inStock = explicitStock,
                            stockLabelAr = if (explicitStock) "متوفر للطلب" else "غير متوفر حالياً",
                            stockLabelEn = if (explicitStock) "Available" else "Out of stock",
                        )
                    }
                }

            return IkeaSearchResponse(
                ok = true,
                configured = true,
                items = items,
                endpointUsed = usedEndpoint,
            )
        }

        private fun extractImageUrl(prod: Map<String, Any?>): String? {
            val direct = firstString(
                prod,
                "mainImageUrl", "main_image_url", "image", "imageUrl",
                "image_url", "contextualImageUrl", "thumbnail", "thumbnailUrl", "img", "imgUrl",
            )
            if (!direct.isNullOrBlank()) return direct

            val mainImageUrl = (prod["mainImage"] as? Map<*, *>)?.get("url")?.toString()?.trim()
            if (!mainImageUrl.isNullOrBlank() && mainImageUrl != "null") return mainImageUrl

            val mediaImg = (prod["media"] as? Map<*, *>)?.get("image")?.toString()?.trim()
            if (!mediaImg.isNullOrBlank() && mediaImg != "null") return mediaImg

            val images = prod["images"] as? List<*> ?: return null
            val first = images.firstOrNull() ?: return null
            return when (first) {
                is String -> first.trim().takeIf { it.isNotBlank() }
                is Map<*, *> -> first["url"]?.toString()?.trim()?.takeIf { it.isNotBlank() }
                else -> null
            }
        }

        private fun extractStockBoolean(prod: Map<String, Any?>): Boolean {
            listOf("available", "inStock", "in_stock", "onlineSellable").forEach { key ->
                val v = prod[key]
                if (v is Boolean) return v
            }
            val stockStatus = prod["stockStatus"] as? String
            if (stockStatus != null) {
                return !Regex("out|unavailable|غير متوفر", RegexOption.IGNORE_CASE)
                    .containsMatchIn(stockStatus)
            }
            return true
        }

        private fun firstString(map: Map<String, Any?>, vararg keys: String): String? {
            for (k in keys) {
                val raw = map[k] ?: continue
                if (raw is String) {
                    val trimmed = raw.trim()
                    if (trimmed.isNotEmpty() && trimmed != "null") return trimmed
                } else if (raw is Number) {
                    val str = if (raw is Double && raw % 1.0 == 0.0) {
                        raw.toLong().toString()
                    } else {
                        raw.toString()
                    }
                    return str
                }
            }
            return null
        }

        internal fun inferCategoryLucideIcon(label: String): String {
            val l = label.lowercase()
            return when {
                Regex("sofa|couch|كنب|صوفا|living|معيشة").containsMatchIn(l) -> "Sofa"
                Regex("armchair|chair|كرسي").containsMatchIn(l) -> "Armchair"
                Regex("bed|نوم|سرير").containsMatchIn(l) -> "BedDouble"
                Regex("mattress|مرتب").containsMatchIn(l) -> "BedSingle"
                Regex("wardrobe|closet|خزانة|دولاب").containsMatchIn(l) -> "DoorClosed"
                Regex("desk|office|workspace|مكتب|دراسة").containsMatchIn(l) -> "Laptop"
                Regex("table|طاولة").containsMatchIn(l) -> "Table2"
                Regex("book|shelf|shelves|رفوف|مكتبة").containsMatchIn(l) -> "BookOpen"
                Regex("kitchen|dining|طعام|مطبخ").containsMatchIn(l) -> "UtensilsCrossed"
                Regex("cook|pot|أواني|طبخ").containsMatchIn(l) -> "CookingPot"
                Regex("lamp|light|إضاءة|مصباح").containsMatchIn(l) -> "Lamp"
                Regex("tv|media|تلفزيون").containsMatchIn(l) -> "Tv"
                Regex("coffee|قهوة").containsMatchIn(l) -> "Coffee"
                Regex("rug|carpet|سجاد").containsMatchIn(l) -> "Layers"
                Regex("mirror|decor|مرآة|ديكور").containsMatchIn(l) -> "Sparkles"
                Regex("storage|cabinet|تخزين").containsMatchIn(l) -> "Archive"
                else -> "Package"
            }
        }

        private fun normalizeRemoteCategories(rawList: List<Any?>, depth: Int = 0): List<IkeaCategoryNode> {
            if (depth > 2) return emptyList()
            val out = mutableListOf<IkeaCategoryNode>()
            rawList.forEachIndexed { idx, raw ->
                val entry = raw as? Map<*, *> ?: return@forEachIndexed
                val id = (entry["id"] ?: entry["categoryId"] ?: entry["slug"] ?: "cat_${depth}_$idx")
                    .toString()
                    .trim()
                val title = listOf(
                    entry["name"],
                    entry["title"],
                    entry["label"],
                    entry["name_en"],
                    entry["name_ar"],
                ).firstOrNull { it != null && it.toString().isNotBlank() }?.toString()?.trim().orEmpty()
                if (title.isEmpty()) return@forEachIndexed

                val rawChildren = (entry["children"] as? List<*>)
                    ?: (entry["subcategories"] as? List<*>)
                    ?: (entry["subCategories"] as? List<*>)
                    ?: emptyList<Any?>()
                val children = normalizeRemoteCategories(rawChildren, depth + 1)

                val iconVal = (entry["icon"] as? String)?.takeIf { it.isNotBlank() }
                    ?: inferCategoryLucideIcon(title)
                out.add(
                    IkeaCategoryNode(
                        id = id,
                        nameAr = entry["name_ar"]?.toString()?.takeIf { it.isNotBlank() } ?: title,
                        nameEn = entry["name_en"]?.toString()?.takeIf { it.isNotBlank() } ?: title,
                        icon = iconVal,
                        queryAr = entry["query_ar"]?.toString()?.takeIf { it.isNotBlank() } ?: title,
                        queryEn = entry["query_en"]?.toString()?.takeIf { it.isNotBlank() } ?: title,
                        categoryId = id,
                        children = children,
                    ),
                )
            }
            return out
        }

        internal data class RapidApiTarget(val host: String, val baseUrl: String)

        internal fun resolveRapidApiTarget(
            endpointUrl: String?,
            host: String?,
            defaultPath: String,
        ): RapidApiTarget {
            val defaultHost = host?.trim()?.takeIf { it.isNotEmpty() } ?: "ikea10.p.rapidapi.com"
            val rawEndpoint = endpointUrl?.trim()
            if (!rawEndpoint.isNullOrEmpty() && Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(rawEndpoint)) {
                val parsed = rawEndpoint.toHttpUrlOrNull()
                if (parsed != null) {
                    val resolvedHost = host?.trim()?.takeIf { it.isNotEmpty() } ?: parsed.host
                    return RapidApiTarget(host = resolvedHost, baseUrl = parsed.toString())
                }
            }
            val cleanPath = if (!rawEndpoint.isNullOrEmpty() && rawEndpoint != "/search") {
                if (rawEndpoint.startsWith("/")) rawEndpoint else "/$rawEndpoint"
            } else {
                defaultPath
            }
            return RapidApiTarget(
                host = defaultHost,
                baseUrl = "https://$defaultHost$cleanPath",
            )
        }
    }
}
