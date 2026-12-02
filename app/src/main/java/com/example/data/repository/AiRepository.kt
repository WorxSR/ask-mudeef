package com.example.data.repository

import com.example.data.model.CartItem
import com.example.data.model.CatalogItem
import com.example.data.model.CatalogType
import com.example.data.model.ChatMessage
import com.example.data.model.MudeefMoshi
import com.example.data.remote.GeminiApiService
import com.example.data.remote.GeminiConfig
import com.example.data.remote.GeminiContent
import com.example.data.remote.GeminiCredentials
import com.example.data.remote.GeminiGenerateRequest
import com.example.data.remote.GeminiGenerationConfig
import com.example.data.remote.GeminiPart
import com.example.data.remote.GeminiServiceFactory
import com.example.data.remote.SupabaseCredentials
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class SmartChatReply(
    val text: String,
    val matchedItems: List<CatalogItem>,
    val quickReplies: List<String> = emptyList(),
    val isPlaceholderResponse: Boolean = false,
    val openCartRequested: Boolean = false,
    val diagnosticNote: String? = null,
)

interface AiRepository {
    suspend fun generateCatalogReply(
        userQuery: String,
        catalog: List<CatalogItem>,
        credentials: SupabaseCredentials,
        isArabicLocale: Boolean,
        history: List<ChatMessage> = emptyList(),
        cartItems: List<CartItem> = emptyList(),
        lastSyncError: String? = null,
    ): SmartChatReply
}

internal data class GeminiStructuredPayload(
    val reply: String? = null,
    val matchedIds: List<String>? = null,
    val quickReplies: List<String>? = null,
    val openCart: Boolean? = null,
)

internal data class GeminiCatalogPromptItem(
    val id: String,
    val type: String,
    val name_en: String,
    val name_ar: String,
    val store: String,
    val category: String,
    val price: Double?,
    val discounted_price: Double?,
    val currency: String,
    val location: String,
    val available: Boolean,
    val description: String,
)

object GeminiResponseParser {
    private val payloadAdapter by lazy {
        MudeefMoshi.instance.adapter(GeminiStructuredPayload::class.java)
    }

    fun parseStructuredResponse(
        rawText: String,
        catalog: List<CatalogItem>,
    ): SmartChatReply {
        val cleanedJson = extractJsonObject(rawText)
        val parsed = runCatching { payloadAdapter.fromJson(cleanedJson) }.getOrNull()

        if (parsed == null || parsed.reply.isNullOrBlank()) {
            val fallbackText = rawText
                .replace("```json", "")
                .replace("```", "")
                .trim()
            return SmartChatReply(
                text = fallbackText,
                matchedItems = emptyList(),
                quickReplies = emptyList(),
                isPlaceholderResponse = false,
            )
        }

        val catalogById = catalog.associateBy { it.id }
        val catalogByRawId = catalog.associateBy { it.id.substringAfter(":") }
        val matched = parsed.matchedIds.orEmpty()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .mapNotNull { id -> catalogById[id] ?: catalogByRawId[id] }
            .take(8)

        val quickReplies = parsed.quickReplies.orEmpty()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(5)

        return SmartChatReply(
            text = parsed.reply.trim(),
            matchedItems = matched,
            quickReplies = quickReplies,
            isPlaceholderResponse = false,
            openCartRequested = parsed.openCart == true,
        )
    }

    private fun extractJsonObject(raw: String): String {
        val stripped = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val firstBrace = stripped.indexOf('{')
        val lastBrace = stripped.lastIndexOf('}')
        return if (firstBrace >= 0 && lastBrace > firstBrace) {
            stripped.substring(firstBrace, lastBrace + 1)
        } else {
            stripped
        }
    }
}

/**
 * Gemini-powered bilingual (Gulf Arabic + English) Mudeef concierge grounded strictly
 * in the live Supabase catalog (`stores`, `items`, `categories`) and user cart state.
 * Falls back cleanly to [PlaceholderSmartChatRepository] when GEMINI_API_KEY is missing or offline.
 */
class GeminiSmartChatRepository(
    private val geminiCredentialsProvider: () -> GeminiCredentials = { GeminiConfig.current() },
    private val geminiService: GeminiApiService = GeminiServiceFactory.create(),
    private val localFallback: PlaceholderSmartChatRepository = PlaceholderSmartChatRepository(),
) : AiRepository {

    private val modelCandidates = listOf(
        "gemini-2.5-flash",
        "gemini-2.0-flash",
    )

    private val promptCatalogAdapter by lazy {
        val type = com.squareup.moshi.Types.newParameterizedType(
            List::class.java,
            GeminiCatalogPromptItem::class.java,
        )
        MudeefMoshi.instance.adapter<List<GeminiCatalogPromptItem>>(type)
    }

    override suspend fun generateCatalogReply(
        userQuery: String,
        catalog: List<CatalogItem>,
        credentials: SupabaseCredentials,
        isArabicLocale: Boolean,
        history: List<ChatMessage>,
        cartItems: List<CartItem>,
        lastSyncError: String?,
    ): SmartChatReply {
        val prefersArabic = isArabicLocale || containsArabic(userQuery)
        val geminiCreds = geminiCredentialsProvider()

        if (!geminiCreds.isConfigured) {
            val fallback = localFallback.generateCatalogReply(
                userQuery = userQuery,
                catalog = catalog,
                credentials = credentials,
                isArabicLocale = prefersArabic,
                history = history,
                cartItems = cartItems,
                lastSyncError = lastSyncError,
            )
            val missingKeyNotice = if (prefersArabic) {
                "مفتاح GEMINI_API_KEY غير مضبوط بعد في لوحة Secrets. تم عرض نتائج البحث المباشر من سوبابيز:"
            } else {
                "GEMINI_API_KEY is not configured in the Secrets panel yet. Showing live Supabase search results:"
            }
            return fallback.copy(
                text = if (catalog.isNotEmpty()) "$missingKeyNotice\n\n${fallback.text}" else fallback.text,
                isPlaceholderResponse = true,
            )
        }

        if (catalog.isEmpty() && !credentials.isConfigured) {
            return localFallback.generateCatalogReply(
                userQuery = userQuery,
                catalog = catalog,
                credentials = credentials,
                isArabicLocale = prefersArabic,
                history = history,
                cartItems = cartItems,
                lastSyncError = lastSyncError,
            )
        }

        val systemInstruction = buildSystemPrompt(
            prefersArabic = prefersArabic,
            catalog = catalog,
            cartItems = cartItems,
            supabaseConnected = credentials.isConfigured,
            lastSyncError = lastSyncError,
        )

        val conversationContents = buildList {
            history.takeLast(8).forEach { msg ->
                if (msg.text.isNotBlank()) {
                    add(
                        GeminiContent(
                            role = if (msg.isUser) "user" else "model",
                            parts = listOf(GeminiPart(text = msg.text)),
                        ),
                    )
                }
            }
            add(
                GeminiContent(
                    role = "user",
                    parts = listOf(GeminiPart(text = userQuery)),
                ),
            )
        }

        val request = GeminiGenerateRequest(
            systemInstruction = GeminiContent(
                role = "system",
                parts = listOf(GeminiPart(text = systemInstruction)),
            ),
            contents = conversationContents,
            generationConfig = GeminiGenerationConfig(
                temperature = 0.35,
                maxOutputTokens = 2048,
                responseMimeType = "application/json",
            ),
        )

        return withContext(Dispatchers.IO) {
            var lastError: String? = null
            for (model in modelCandidates) {
                try {
                    val response = geminiService.generateContent(
                        model = model,
                        apiKey = geminiCreds.apiKey,
                        request = request,
                    )
                    if (response.isSuccessful) {
                        val rawText = response.body()
                            ?.candidates
                            ?.firstOrNull()
                            ?.content
                            ?.parts
                            ?.mapNotNull { it.text }
                            ?.joinToString("\n")
                            .orEmpty()

                        if (rawText.isNotBlank()) {
                            val parsed = GeminiResponseParser.parseStructuredResponse(rawText, catalog)
                            if (parsed.text.isNotBlank()) {
                                return@withContext parsed
                            }
                        }
                        lastError = "Empty Gemini response from $model"
                    } else {
                        val errRaw = response.errorBody()?.string().orEmpty()
                        lastError = "Gemini HTTP ${response.code()} ($model): ${errRaw.take(160)}"
                        // Do not retry on auth/bad-key errors
                        if (response.code() in listOf(400, 401, 403)) break
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e.message ?: "Network error calling $model"
                }
            }

            val fallback = localFallback.generateCatalogReply(
                userQuery = userQuery,
                catalog = catalog,
                credentials = credentials,
                isArabicLocale = prefersArabic,
                history = history,
                cartItems = cartItems,
                lastSyncError = lastSyncError,
            )
            fallback.copy(
                isPlaceholderResponse = true,
                diagnosticNote = lastError,
            )
        }
    }

    private fun buildSystemPrompt(
        prefersArabic: Boolean,
        catalog: List<CatalogItem>,
        cartItems: List<CartItem>,
        supabaseConnected: Boolean,
        lastSyncError: String?,
    ): String {
        val compactCatalog = catalog.take(60).map { item ->
            GeminiCatalogPromptItem(
                id = item.id,
                type = item.type.code,
                name_en = item.name,
                name_ar = item.nameAr,
                store = item.parentName,
                category = item.category,
                price = item.price,
                discounted_price = item.discountedPrice,
                currency = item.currency,
                location = item.location,
                available = item.isAvailable,
                description = item.description,
            )
        }
        val catalogJson = promptCatalogAdapter.toJson(compactCatalog)
        val cartSummary = if (cartItems.isEmpty()) {
            "Cart is currently empty."
        } else {
            val total = cartItems.sumOf { it.lineTotal }
            val curr = cartItems.firstOrNull()?.currency ?: "KWD"
            cartItems.joinToString("; ") {
                "${it.nameAr.ifBlank { it.name }} x${it.qty} (${String.format(Locale.US, "%.3f", it.lineTotal)} $curr)"
            } + " | Subtotal: ${String.format(Locale.US, "%.3f", total)} $curr"
        }

        val responseLangRule = if (prefersArabic) {
            "Respond naturally in friendly Gulf Arabic (مُضيف concierge tone, warm and concise)."
        } else {
            "Respond naturally in friendly, concise English (Mudeef concierge tone)."
        }

        return """
            You are Mudeef (مُضيف), an AI shopping, restaurant, meal, and local services concierge connected directly to the live Supabase catalog.
            $responseLangRule
            
            STRICT DATA GROUNDING RULES:
            1. ONLY recommend or quote stores, restaurants, meals, products, areas, or prices that exist in the LIVE SUPABASE CATALOG JSON below.
            2. NEVER invent restaurants, menu items, prices, stock, or delivery fees that are not present in the catalog.
            3. If `items` are empty or a user asks for a category not currently populated in Supabase, clearly tell the user what IS currently in Supabase (e.g. active stores/restaurants) and invite them to explore those or ask another question.
            4. Reference matching records accurately using their exact `id` values in `matchedIds` (max 6 IDs) so the app displays interactive cards right under your message.
            5. Suggest 2 to 4 concise, helpful `quickReplies` strings in the user's language (no more than 4 words each).
            6. Set `openCart` to true ONLY if the user explicitly asks to open/review their cart or checkout.
            
            Supabase status: ${if (supabaseConnected) "connected" else "not configured"} ${lastSyncError?.let { "| sync note: $it" }.orEmpty()}
            Total live records: ${catalog.size}
            CURRENT USER CART: $cartSummary
            
            LIVE SUPABASE CATALOG JSON:
            $catalogJson
            
            Return ONLY a valid JSON object matching this exact schema:
            {
              "reply": "Conversational concierge answer in user's language",
              "matchedIds": ["store:...", "item:..."],
              "quickReplies": ["chip 1", "chip 2"],
              "openCart": false
            }
        """.trimIndent()
    }

    private fun containsArabic(text: String): Boolean =
        text.any { ch -> ch in '\u0600'..'\u06FF' }
}

/**
 * Local bilingual (Arabic + English) smart-search engine wired directly to the live
 * Supabase catalog (`stores`, `items`, `categories`). Used as offline/unconfigured fallback.
 */
class PlaceholderSmartChatRepository : AiRepository {

    override suspend fun generateCatalogReply(
        userQuery: String,
        catalog: List<CatalogItem>,
        credentials: SupabaseCredentials,
        isArabicLocale: Boolean,
        history: List<ChatMessage>,
        cartItems: List<CartItem>,
        lastSyncError: String?,
    ): SmartChatReply {
        val prefersArabic = isArabicLocale || containsArabic(userQuery)

        if (!credentials.isConfigured && catalog.isEmpty()) {
            val text = if (prefersArabic) {
                "قاعدة بيانات سوبابيز غير مرتبطة بعد. أضف SUPABASE_URL و SUPABASE_ANON_KEY في لوحة Secrets داخل AI Studio."
            } else {
                "Supabase is not connected yet. Add SUPABASE_URL and SUPABASE_ANON_KEY in the AI Studio Secrets panel."
            }
            return SmartChatReply(
                text = text,
                matchedItems = emptyList(),
                quickReplies = defaultQuickReplies(prefersArabic),
                isPlaceholderResponse = true,
            )
        }

        if (catalog.isEmpty()) {
            val text = if (prefersArabic) {
                if (!lastSyncError.isNullOrBlank()) {
                    "تعذر جلب البيانات من سوبابيز: $lastSyncError"
                } else {
                    "تم الاتصال بسوبابيز لكن الجداول (stores / items) فارغة حالياً."
                }
            } else {
                if (!lastSyncError.isNullOrBlank()) {
                    "Could not fetch data from Supabase: $lastSyncError"
                } else {
                    "Connected to Supabase, but stores and items tables currently have 0 rows."
                }
            }
            return SmartChatReply(
                text = text,
                matchedItems = emptyList(),
                quickReplies = defaultQuickReplies(prefersArabic),
                isPlaceholderResponse = true,
            )
        }

        val matches = rankMatches(userQuery, catalog).take(8)

        val replyText = if (matches.isEmpty()) {
            val fallbackActive = catalog.filter { it.isAvailable }.take(4)
            if (fallbackActive.isNotEmpty()) {
                if (prefersArabic) {
                    "لم أجد تطابقاً مباشراً لـ «$userQuery»، وهذه أبرز الخيارات المتاحة حالياً في سوبابيز:"
                } else {
                    "No exact match for \"$userQuery\", here are currently active options from Supabase:"
                }
            } else {
                if (prefersArabic) {
                    "لم أجد نتائج مطابقة لـ «$userQuery» في قاعدة البيانات الحالية."
                } else {
                    "No matching items were found for \"$userQuery\" in the current database."
                }
            }
        } else {
            val availableCount = matches.count { it.isAvailable }
            if (prefersArabic) {
                "هذه النتائج المتاحة من قاعدة بيانات سوبابيز ($availableCount نشط حالياً):"
            } else {
                "Found ${matches.size} live options from Supabase ($availableCount active):"
            }
        }

        val finalItems = if (matches.isNotEmpty()) matches else catalog.filter { it.isAvailable }.take(4)

        return SmartChatReply(
            text = replyText,
            matchedItems = finalItems,
            quickReplies = defaultQuickReplies(prefersArabic),
            isPlaceholderResponse = true,
        )
    }

    private fun defaultQuickReplies(prefersArabic: Boolean): List<String> =
        if (prefersArabic) {
            listOf("🍕 أبي أطلب وجبة", "🛋️ تسوق من إيكيا", "✨ المتاجر المتاحة")
        } else {
            listOf("🍕 Order food", "🛋️ Shop IKEA", "✨ Active stores")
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
            if (wantsAvailable && !item.isAvailable) return@mapNotNull null

            val typeMatches = !anyTypeFilter ||
                (wantsRestaurant && item.type == CatalogType.RESTAURANT) ||
                (wantsStore && (item.type == CatalogType.STORE || item.type == CatalogType.SERVICE)) ||
                (wantsMeal && item.type == CatalogType.MEAL) ||
                (wantsService && (item.type == CatalogType.SERVICE || item.type == CatalogType.STORE))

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
