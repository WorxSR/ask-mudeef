package com.example

import com.example.data.model.CartItem
import com.example.data.model.CatalogItem
import com.example.data.model.CatalogType
import com.example.data.remote.GeminiApiService
import com.example.data.remote.GeminiCandidate
import com.example.data.remote.GeminiContent
import com.example.data.remote.GeminiCredentials
import com.example.data.remote.GeminiGenerateRequest
import com.example.data.remote.GeminiGenerateResponse
import com.example.data.remote.GeminiPart
import com.example.data.remote.SupabaseCredentials
import com.example.data.remote.SupabaseRecordMapper
import com.example.data.repository.GeminiResponseParser
import com.example.data.repository.GeminiSmartChatRepository
import com.example.data.repository.PlaceholderSmartChatRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class MudeefSmartSearchTest {

    @Test
    fun `supabase record mapper parses live stores and promo items schema`() {
        val storeRow = mapOf<String, Any?>(
            "id" to "02813a52-0c97-481b-97cf-8f027cc411ff",
            "name_ar" to "مطعم نابولي",
            "name_en" to "Napoli Restaurant",
            "type" to "restaurant",
            "status" to "active",
            "area_ar" to "السالمية",
            "area_en" to "Salmiya",
            "delivery_fee" to 1.0,
            "min_order_amount" to 1.0,
            "avg_eta_mins" to 35,
            "country_code" to "KW",
            "fulfillment_mode" to "direct_merchant",
        )
        val mappedStore = SupabaseRecordMapper.mapStoreRow(storeRow, preferArabic = true)
        assertNotNull(mappedStore)
        assertEquals("store:02813a52-0c97-481b-97cf-8f027cc411ff", mappedStore!!.id)
        assertEquals(CatalogType.RESTAURANT, mappedStore.type)
        assertEquals("مطعم نابولي", mappedStore.displayName(preferArabic = true))
        assertEquals("Napoli Restaurant", mappedStore.displayName(preferArabic = false))
        assertEquals("KWD", mappedStore.currency)
        assertEquals("السالمية", mappedStore.location)
        assertTrue(mappedStore.isAvailable)

        val itemRow = mapOf<String, Any?>(
            "id" to "meal-99",
            "store_id" to "02813a52-0c97-481b-97cf-8f027cc411ff",
            "name_ar" to "بيتزا نابولي",
            "name_en" to "Napoli Pizza",
            "price" to 4.5,
            "discounted_price" to 3.25,
            "external_sku" to "NAP-01",
            "calories" to 680,
            "in_stock" to true,
            "stock_label" to "متوفر",
        )
        val mappedItem = SupabaseRecordMapper.mapItemRow(
            row = itemRow,
            storeNameById = mapOf("02813a52-0c97-481b-97cf-8f027cc411ff" to "مطعم نابولي"),
        )
        assertNotNull(mappedItem)
        assertEquals("item:meal-99", mappedItem!!.id)
        assertEquals(3.25, mappedItem.effectivePrice!!, 0.001)
        assertEquals("NAP-01", mappedItem.externalSku)
        assertEquals(680, mappedItem.calories)
        assertEquals("مطعم نابولي", mappedItem.parentName)
    }

    @Test
    fun `smart chat repository filters restaurants stores and meals in Arabic and English`() = runBlocking {
        val ai = PlaceholderSmartChatRepository()
        val creds = SupabaseCredentials(url = "https://demo.supabase.co", anonKey = "public-anon-key")
        val catalog = sampleCatalog()

        val restaurantReply = ai.generateCatalogReply(
            userQuery = "مطاعم متاحة في السالمية",
            catalog = catalog,
            credentials = creds,
            isArabicLocale = true,
        )
        assertEquals(1, restaurantReply.matchedItems.size)
        assertEquals("store:1", restaurantReply.matchedItems.first().id)

        val storeReply = ai.generateCatalogReply(
            userQuery = "IKEA store",
            catalog = catalog,
            credentials = creds,
            isArabicLocale = false,
        )
        assertEquals(1, storeReply.matchedItems.size)
        assertEquals("store:2", storeReply.matchedItems.first().id)

        val gulfGreetingReply = ai.generateCatalogReply(
            userQuery = "مرحبا شنو عندكم متاح؟",
            catalog = catalog,
            credentials = creds,
            isArabicLocale = true,
        )
        assertEquals(3, gulfGreetingReply.matchedItems.size)
    }

    @Test
    fun `gemini response parser extracts markdown fenced json and maps catalog items`() {
        val catalog = sampleCatalog()
        val raw = """
            ```json
            {
              "reply": "هلا والله! مطعم نابولي متاح الحين وعندهم بيتزا مارغريتا.",
              "matchedIds": ["store:1", "3"],
              "quickReplies": ["🍕 أبي أطلب وجبة", "🛒 فتح السلة والأرشيف"],
              "openCart": false
            }
            ```
        """.trimIndent()

        val parsed = GeminiResponseParser.parseStructuredResponse(raw, catalog)
        assertFalse(parsed.isPlaceholderResponse)
        assertEquals("هلا والله! مطعم نابولي متاح الحين وعندهم بيتزا مارغريتا.", parsed.text)
        assertEquals(2, parsed.matchedItems.size)
        assertEquals("store:1", parsed.matchedItems[0].id)
        assertEquals("item:3", parsed.matchedItems[1].id)
        assertEquals(2, parsed.quickReplies.size)
        assertFalse(parsed.openCartRequested)
    }

    @Test
    fun `gemini repository uses api when configured and falls back cleanly when unconfigured`() = runBlocking {
        val catalog = sampleCatalog()
        val supabaseCreds = SupabaseCredentials("https://demo.supabase.co", "public-anon-key")

        val fakeApi = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest,
            ): Response<GeminiGenerateResponse> {
                val jsonPayload = """
                    {
                      "reply": "Available now: Napoli Restaurant in Salmiya.",
                      "matchedIds": ["store:1"],
                      "quickReplies": ["Order Pizza", "View Stores"],
                      "openCart": false
                    }
                """.trimIndent()
                return Response.success(
                    GeminiGenerateResponse(
                        candidates = listOf(
                            GeminiCandidate(
                                content = GeminiContent(
                                    role = "model",
                                    parts = listOf(GeminiPart(text = jsonPayload)),
                                ),
                            ),
                        ),
                    ),
                )
            }
        }

        val liveGeminiRepo = GeminiSmartChatRepository(
            geminiCredentialsProvider = { GeminiCredentials("AIzaTestKey12345") },
            geminiService = fakeApi,
        )
        val liveReply = liveGeminiRepo.generateCatalogReply(
            userQuery = "What restaurants are open?",
            catalog = catalog,
            credentials = supabaseCreds,
            isArabicLocale = false,
        )
        assertFalse(liveReply.isPlaceholderResponse)
        assertEquals("Available now: Napoli Restaurant in Salmiya.", liveReply.text)
        assertEquals(1, liveReply.matchedItems.size)

        val unconfiguredRepo = GeminiSmartChatRepository(
            geminiCredentialsProvider = { GeminiCredentials("MY_GEMINI_API_KEY") },
            geminiService = fakeApi,
        )
        val fallbackReply = unconfiguredRepo.generateCatalogReply(
            userQuery = "Napoli",
            catalog = catalog,
            credentials = supabaseCreds,
            isArabicLocale = false,
        )
        assertTrue(fallbackReply.isPlaceholderResponse)
        assertTrue(fallbackReply.matchedItems.isNotEmpty())
    }

    @Test
    fun `cart item uses discounted price for line totals and credentials reject placeholders`() {
        val cartItem = CartItem(
            itemId = "item:3",
            name = "Margherita Pizza",
            price = 4.5,
            discountedPrice = 3.5,
            qty = 2,
        )
        assertEquals(7.0, cartItem.lineTotal, 0.001)

        assertFalse(SupabaseCredentials("YOUR_SUPABASE_URL", "YOUR_SUPABASE_ANON_KEY").isConfigured)
        assertTrue(SupabaseCredentials("https://abc.supabase.co", "eyJhbGciOi").isConfigured)
        assertFalse(GeminiCredentials("MY_GEMINI_API_KEY").isConfigured)
        assertTrue(GeminiCredentials("AIzaSySample123").isConfigured)
    }

    private fun sampleCatalog(): List<CatalogItem> = listOf(
        CatalogItem(
            id = "store:1",
            type = CatalogType.RESTAURANT,
            name = "Napoli Restaurant",
            nameAr = "مطعم نابولي",
            category = "restaurant",
            location = "السالمية",
            storeId = "1",
            isAvailable = true,
        ),
        CatalogItem(
            id = "store:2",
            type = CatalogType.STORE,
            name = "IKEA The Avenues",
            nameAr = "ايكيا الأفنيوز",
            category = "store",
            location = "الأفنيوز - الري",
            storeId = "2",
            isAvailable = true,
        ),
        CatalogItem(
            id = "item:3",
            type = CatalogType.MEAL,
            name = "Margherita Pizza",
            nameAr = "بيتزا مارغريتا",
            parentName = "مطعم نابولي",
            storeId = "1",
            price = 4.5,
            currency = "KWD",
            isAvailable = true,
        ),
    )
}
