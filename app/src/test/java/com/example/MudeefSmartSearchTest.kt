package com.example

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.data.model.CartItem
import com.example.ui.components.ArabicKeyboardHelper
import com.example.data.model.CatalogItem
import com.example.data.model.CatalogType
import com.example.data.model.CountryCurrencyMeta
import com.example.data.model.MudeefMoshi
import com.example.data.model.SavedAddress
import com.example.data.model.UserSession
import com.example.data.remote.AuthConfig
import com.example.data.remote.GeminiApiService
import com.example.data.remote.GeminiCandidate
import com.example.data.remote.GeminiContent
import com.example.data.remote.GeminiCredentials
import com.example.data.remote.GeminiFunctionCall
import com.example.data.remote.GeminiGenerateRequest
import com.example.data.remote.GeminiGenerateResponse
import com.example.data.remote.GeminiPart
import com.example.data.remote.GoogleAuthConfig
import com.example.data.remote.IkeaRapidApiClient
import com.example.data.remote.IkeaRapidApiCredentials
import com.example.data.remote.SupabaseAuthParser
import com.example.data.remote.SupabaseCredentials
import com.example.data.remote.SupabaseRecordMapper
import com.example.data.repository.CartAddResult
import com.example.data.repository.GeminiSmartChatRepository
import com.example.data.repository.MudeefPromptAndTools
import com.example.data.repository.MudeefSessionContext
import com.example.data.repository.MudeefToolExecutor
import com.example.data.repository.PlaceholderSmartChatRepository
import com.example.ui.util.MudeefVoiceSpeaker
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
        assertEquals(1.0, mappedStore.deliveryFee!!, 0.001)
        assertEquals(35, mappedStore.avgEtaMins)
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
    fun `smart chat fallback repository filters restaurants stores and meals in Arabic and English`() = runBlocking {
        val offlineHttp = okhttp3.OkHttpClient.Builder()
            .addInterceptor { throw java.io.IOException("Offline unit test") }
            .build()
        val ai = PlaceholderSmartChatRepository(
            ikeaClient = IkeaRapidApiClient(
                credentialsProvider = { IkeaRapidApiCredentials("") },
                httpClient = offlineHttp,
            ),
        )
        val creds = SupabaseCredentials(url = "https://demo.supabase.co", anonKey = "public-anon-key")
        val catalog = sampleCatalog()

        val restaurantReply = ai.generateCatalogReply(
            userQuery = "مطاعم متاحة في السالمية",
            catalog = catalog,
            categories = emptyList(),
            credentials = creds,
            sessionContext = MudeefSessionContext(sessionKey = "s1", lang = "ar"),
        )
        assertEquals(1, restaurantReply.matchedItems.size)
        assertEquals("store:1", restaurantReply.matchedItems.first().id)

        val storeReply = ai.generateCatalogReply(
            userQuery = "IKEA store",
            catalog = catalog,
            categories = emptyList(),
            credentials = creds,
            sessionContext = MudeefSessionContext(sessionKey = "s1", lang = "en"),
        )
        assertEquals(1, storeReply.matchedItems.size)
        assertEquals("store:2", storeReply.matchedItems.first().id)
    }

    @Test
    fun `gemini function calling agent executes search and add_to_cart tools across rounds`() = runBlocking {
        val catalog = sampleCatalog()
        val supabaseCreds = SupabaseCredentials("https://demo.supabase.co", "public-anon-key")
        var callCount = 0

        val fakeToolApi = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest,
            ): Response<GeminiGenerateResponse> {
                callCount++
                return when (callCount) {
                    1 -> Response.success(
                        GeminiGenerateResponse(
                            candidates = listOf(
                                GeminiCandidate(
                                    content = GeminiContent(
                                        role = "model",
                                        parts = listOf(
                                            GeminiPart(
                                                functionCall = GeminiFunctionCall(
                                                    name = "search_catalog_and_promos",
                                                    args = mapOf("query" to "بيتزا", "lang" to "ar"),
                                                ),
                                            ),
                                            GeminiPart(
                                                functionCall = GeminiFunctionCall(
                                                    name = "add_to_cart",
                                                    args = mapOf("session_key" to "s1", "item_id" to "item:3", "qty" to 2),
                                                ),
                                            ),
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    )
                    else -> Response.success(
                        GeminiGenerateResponse(
                            candidates = listOf(
                                GeminiCandidate(
                                    content = GeminiContent(
                                        role = "model",
                                        parts = listOf(
                                            GeminiPart(
                                                text = "هلا والله! ضفنا 2 بيتزا مارغريتا للسلة ✅\nhttps://example.com/pizza.jpg",
                                            ),
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    )
                }
            }
        }

        val addedItems = mutableListOf<String>()
        val fakeExecutor = object : MudeefToolExecutor {
            override suspend fun addToCart(item: CatalogItem, qty: Int): CartAddResult {
                addedItems.add("${item.id}x$qty")
                val cartItem = CartItem(
                    itemId = item.id,
                    storeId = item.storeId,
                    storeName = item.parentName,
                    name = item.name,
                    nameAr = item.nameAr,
                    price = item.price ?: 0.0,
                    currency = item.currency,
                    qty = qty,
                )
                return CartAddResult(cartItem, cartItem.lineTotal, qty, replacedPreviousStore = false)
            }

            override suspend fun clearCart() {}
            override suspend fun archiveCurrentCart(): Boolean = true
            override suspend fun submitOrder(
                area: String,
                address: String,
                paymentMethod: String,
                deliveryFee: Double,
            ): String? = "saved_local"
        }

        val repo = GeminiSmartChatRepository(
            geminiCredentialsProvider = { GeminiCredentials("AIzaTestKey12345") },
            geminiService = fakeToolApi,
        )

        val reply = repo.generateCatalogReply(
            userQuery = "أبي ٢ بيتزا مارغريتا",
            catalog = catalog,
            categories = emptyList(),
            credentials = supabaseCreds,
            sessionContext = MudeefSessionContext(sessionKey = "s1", lang = "ar"),
            toolExecutor = fakeExecutor,
        )

        assertFalse(reply.isPlaceholderResponse)
        assertEquals(listOf("item:3x2"), addedItems)
        assertEquals(1, reply.matchedItems.size)
        assertEquals("item:3", reply.matchedItems.first().id)
        // Raw image URL stripped because visual cards render beneath message
        assertFalse(reply.text.contains("https://example.com/pizza.jpg"))
        assertTrue(reply.quickReplies.contains("🛒 فتح السلة والأرشيف"))
    }

    @Test
    fun `country currency metadata and stripRawImageLinks match chatEngine rules`() {
        val kw = CountryCurrencyMeta.forCountry("KW")
        assertEquals("KWD", kw.currencyCode)
        assertEquals(3, kw.currencyDecimals)
        assertTrue(kw.paymentMethods.contains("knet"))

        val eg = CountryCurrencyMeta.forCountry("EG")
        assertEquals("EGP", eg.currencyCode)
        assertEquals(2, eg.currencyDecimals)
        assertFalse(eg.paymentMethods.contains("knet"))

        val cleaned = MudeefPromptAndTools.stripRawImageLinks(
            "Check this out ![img](https://cdn.example.com/a.png) and https://cdn.example.com/b.jpg",
        )
        assertEquals("Check this out  and", cleaned)
    }

    @Test
    fun `cart item uses discounted price and credentials reject placeholders`() {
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
        assertFalse(IkeaRapidApiCredentials("MY_RAPIDAPI_KEY").isConfigured)
        assertTrue(IkeaRapidApiCredentials("rapid_live_key_123").isConfigured)
    }

    @Test
    fun `ikea rapidapi adapter parses Arabic digits, structured prices, categories, and product payloads`() {
        assertEquals(45.5, IkeaRapidApiClient.parseNumericPrice("KD 45.500")!!, 0.001)
        assertEquals(125.75, IkeaRapidApiClient.parseNumericPrice("١٢٥٫٧٥ د.ك")!!, 0.001)
        assertEquals(
            29.95,
            IkeaRapidApiClient.parseNumericPrice(
                mapOf("wholeNumber" to "٢٩", "decimals" to "٩٥"),
            )!!,
            0.001,
        )
        assertEquals(
            89.0,
            IkeaRapidApiClient.parseNumericPrice(
                mapOf("salesPrice" to mapOf("numeral" to 89.0, "currencyCode" to "KWD")),
            )!!,
            0.001,
        )

        assertEquals("كنبة", IkeaRapidApiClient.normalizeIkeaKeyword("تسوق من إيكيا", "ar"))
        assertEquals("sofa", IkeaRapidApiClient.normalizeIkeaKeyword("IKEA", "en"))
        assertEquals("طاولة قهوة", IkeaRapidApiClient.normalizeIkeaKeyword("ايكيا طاولة قهوة", "ar"))
        assertEquals("كرسي هزاز", IkeaRapidApiClient.normalizeIkeaKeyword("عايز كرسي هزاز", "ar"))
        assertTrue(IkeaRapidApiClient.looksLikeIkeaQuery("عايز كرسي هزاز"))

        assertEquals(6, IkeaRapidApiClient.DEFAULT_IKEA_CATEGORIES.size)
        val livingRoom = IkeaRapidApiClient.findCategoryNode("living_room")
        assertNotNull(livingRoom)
        assertEquals(4, livingRoom!!.children.size)

        val sofas = IkeaRapidApiClient.findCategoryNode("sofas")
        assertNotNull(sofas)
        assertEquals("كنبة", sofas!!.queryAr)

        val rawJson = """
            {
              "results": [
                {
                  "id": "104.575.04",
                  "name": "KIVIK",
                  "typeName": "3-seat sofa",
                  "salesPrice": { "numeral": 149.0, "currencyCode": "KWD" },
                  "mainImageUrl": "https://www.ikea.com/kw/ar/images/products/kivik.jpg",
                  "pipUrl": "https://www.ikea.com/kw/ar/p/kivik-10457504/",
                  "onlineSellable": true
                }
              ]
            }
        """.trimIndent()
        val parsedAny = MudeefMoshi.instance.adapter(Any::class.java).fromJson(rawJson)
        val response = IkeaRapidApiClient.parseSearchPayload(
            payload = parsedAny,
            countryCode = "KW",
            lang = "ar",
        )
        assertTrue(response.ok)
        assertEquals(1, response.items.size)
        val first = response.items.first()
        assertEquals("ikea_KW_10457504", first.itemId)
        assertEquals("10457504", first.externalSku)
        assertEquals(149.0, first.price, 0.001)
        assertEquals("KWD", first.apiCurrency)
        assertEquals("متوفر للطلب", first.stockLabelAr)

        val catalogItem = first.toCatalogItem(
            storeId = "store-ikea-kw",
            storeNameAr = "ايكيا الأفنيوز",
            storeNameEn = "IKEA The Avenues",
            countryCode = "KW",
            preferArabic = true,
        )
        assertEquals(CatalogType.STORE, catalogItem.type)
        assertEquals("ikea_rapidapi", catalogItem.posProvider)
        assertEquals("ايكيا الأفنيوز", catalogItem.parentName)
    }

    @Test
    fun `supabase auth parser handles PKCE challenge, OAuth callbacks, saved addresses, and error mapping`() {
        val verifier = SupabaseAuthParser.generateCodeVerifier()
        assertTrue(verifier.length >= 43)
        val challenge = SupabaseAuthParser.computeS256Challenge(verifier)
        assertTrue(challenge.isNotBlank())
        assertFalse(challenge.contains("="))

        val creds = SupabaseCredentials("https://demo.supabase.co", "public-anon-key")
        val oauthUrl = SupabaseAuthParser.buildGoogleOAuthUrl(
            credentials = creds,
            redirectTo = AuthConfig.OAUTH_REDIRECT_URI,
            codeChallenge = challenge,
        )
        assertNotNull(oauthUrl)
        assertTrue(oauthUrl!!.contains("provider=google"))
        assertTrue(oauthUrl.contains("code_challenge_method=s256"))
        assertTrue(oauthUrl.contains("auth-callback"))

        val pkceCallback = SupabaseAuthParser.extractCallbackParams(
            "com.aistudio.mudeef.kxzqvm://auth-callback?code=abc-123-code",
        )
        assertEquals("abc-123-code", pkceCallback.code)

        val fragmentCallback = SupabaseAuthParser.extractCallbackParams(
            "com.aistudio.mudeef.kxzqvm://auth-callback#access_token=jwt_tok&refresh_token=ref_tok&expires_in=3600",
        )
        assertEquals("jwt_tok", fragmentCallback.accessToken)
        assertEquals("ref_tok", fragmentCallback.refreshToken)
        assertEquals(3600L, fragmentCallback.expiresInSec)

        val rawAddresses = SupabaseAuthParser.serializeAddressesForMetadata(
            listOf(
                SavedAddress(
                    id = "addr_1",
                    label = "المنزل",
                    area = "السالمية",
                    block = "3",
                    street = "12",
                    house = "5",
                    phone = "+96550001111",
                    isDefault = true,
                ),
            ),
        )
        val payload = mapOf<String, Any?>(
            "access_token" to "access_abc",
            "refresh_token" to "refresh_xyz",
            "expires_in" to 3600,
            "user" to mapOf(
                "id" to "user-uuid-1",
                "email" to "noura@example.com",
                "app_metadata" to mapOf("provider" to "google"),
                "user_metadata" to mapOf(
                    "full_name" to "نورة السالم",
                    "phone" to "+96550001111",
                    "saved_addresses" to rawAddresses,
                ),
            ),
        )
        val parsed = SupabaseAuthParser.parseAuthPayload(payload)
        assertFalse(parsed.needsEmailConfirmation)
        val session = requireNotNull(parsed.session)
        assertEquals("user-uuid-1", session.userId)
        assertEquals("نورة السالم", session.displayName)
        assertEquals("google", session.provider)
        assertEquals(1, parsed.addresses.size)
        assertEquals("السالمية", parsed.addresses.first().area)
        assertTrue(parsed.addresses.first().isDefault)

        val pendingConfirm = SupabaseAuthParser.parseAuthPayload(
            mapOf(
                "user" to mapOf("id" to "user-uuid-2", "email" to "new@example.com"),
            ),
        )
        assertTrue(pendingConfirm.needsEmailConfirmation)
        assertEquals(null, pendingConfirm.session)

        assertTrue(
            SupabaseAuthParser.parseErrorMessage("""{"msg":"Invalid login credentials"}""", preferArabic = true)
                .contains("غير صحيحة"),
        )
        assertTrue(
            SupabaseAuthParser.parseErrorMessage("""{"error":"Email not confirmed"}""", preferArabic = false)
                .contains("confirm"),
        )
        assertTrue(
            SupabaseAuthParser.parseErrorMessage("""{"error":"invalid flow_state"}""", preferArabic = true)
                .contains("جلسة التحقق"),
        )
        assertTrue(
            SupabaseAuthParser.parseErrorMessage("""{"msg":"Unacceptable audience in id_token"}""", preferArabic = false)
                .contains("Google Web Client ID"),
        )

        assertFalse(GoogleAuthConfig("MY_GOOGLE_WEB_CLIENT_ID").isConfigured)
        assertFalse(GoogleAuthConfig("").isConfigured)
        assertTrue(GoogleAuthConfig("12345-abc.apps.googleusercontent.com").isConfigured)
    }

    @Test
    fun `complete_order_checkout gates guests for sign in and submits for signed in users with saved address`() = runBlocking {
        val catalog = sampleCatalog()
        val supabaseCreds = SupabaseCredentials("https://demo.supabase.co", "public-anon-key")
        val cart = listOf(
            CartItem(
                itemId = "item:3",
                storeId = "1",
                storeName = "مطعم نابولي",
                name = "Margherita Pizza",
                nameAr = "بيتزا مارغريتا",
                price = 4.5,
                currency = "KWD",
                qty = 1,
            ),
        )

        var recordedCartCheckoutOpened = false
        var guestCallRound = 0
        val guestToolApi = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest,
            ): Response<GeminiGenerateResponse> {
                guestCallRound++
                return if (guestCallRound == 1) {
                    Response.success(
                        GeminiGenerateResponse(
                            candidates = listOf(
                                GeminiCandidate(
                                    content = GeminiContent(
                                        role = "model",
                                        parts = listOf(
                                            GeminiPart(
                                                functionCall = GeminiFunctionCall(
                                                    name = "complete_order_checkout",
                                                    args = mapOf("session_key" to "s1", "payment_method" to "cash"),
                                                ),
                                            ),
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    )
                } else {
                    val toolResp = request.contents.lastOrNull()?.parts?.firstOrNull()?.functionResponse?.response
                    recordedCartCheckoutOpened = toolResp?.get("cart_checkout_opened") == true &&
                        toolResp["is_guest"] == true
                    Response.success(
                        GeminiGenerateResponse(
                            candidates = listOf(
                                GeminiCandidate(
                                    content = GeminiContent(
                                        role = "model",
                                        parts = listOf(GeminiPart(text = "يرجى تسجيل الدخول لإتمام الطلب.")),
                                    ),
                                ),
                            ),
                        ),
                    )
                }
            }
        }

        val submittedOrders = mutableListOf<Pair<String, String>>()
        val fakeExecutor = object : MudeefToolExecutor {
            override suspend fun addToCart(item: CatalogItem, qty: Int): CartAddResult =
                error("Unused")
            override suspend fun clearCart() {}
            override suspend fun archiveCurrentCart(): Boolean = true
            override suspend fun submitOrder(
                area: String,
                address: String,
                paymentMethod: String,
                deliveryFee: Double,
            ): String {
                submittedOrders.add(area to address)
                return "order-101"
            }
        }

        val guestRepo = GeminiSmartChatRepository(
            geminiCredentialsProvider = { GeminiCredentials("AIzaTestKey12345") },
            geminiService = guestToolApi,
        )
        val guestReply = guestRepo.generateCatalogReply(
            userQuery = "أكد الطلب كاش",
            catalog = catalog,
            categories = emptyList(),
            credentials = supabaseCreds,
            sessionContext = MudeefSessionContext(
                sessionKey = "s1",
                lang = "ar",
                cartItems = cart,
                currentUser = null,
            ),
            toolExecutor = fakeExecutor,
        )
        assertTrue(recordedCartCheckoutOpened)
        assertTrue(guestReply.openCartRequested)
        assertFalse(guestReply.openAuthRequested)
        assertTrue(submittedOrders.isEmpty())

        var authedCallRound = 0
        val authedToolApi = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest,
            ): Response<GeminiGenerateResponse> {
                authedCallRound++
                return if (authedCallRound == 1) {
                    Response.success(
                        GeminiGenerateResponse(
                            candidates = listOf(
                                GeminiCandidate(
                                    content = GeminiContent(
                                        role = "model",
                                        parts = listOf(
                                            GeminiPart(
                                                functionCall = GeminiFunctionCall(
                                                    name = "complete_order_checkout",
                                                    args = mapOf("session_key" to "s1", "payment_method" to "knet"),
                                                ),
                                            ),
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    )
                } else {
                    Response.success(
                        GeminiGenerateResponse(
                            candidates = listOf(
                                GeminiCandidate(
                                    content = GeminiContent(
                                        role = "model",
                                        parts = listOf(GeminiPart(text = "تم إرسال طلبك بنجاح على عنوانك المسجل!")),
                                    ),
                                ),
                            ),
                        ),
                    )
                }
            }
        }
        val authedRepo = GeminiSmartChatRepository(
            geminiCredentialsProvider = { GeminiCredentials("AIzaTestKey12345") },
            geminiService = authedToolApi,
        )
        val signedInUser = UserSession(
            userId = "user-1",
            email = "ali@example.com",
            fullName = "علي محمد",
            phone = "+96551112222",
            accessToken = "tok-123",
        )
        val savedAddr = SavedAddress(
            id = "addr-1",
            userId = "user-1",
            label = "البيت",
            area = "حولي",
            block = "ق 5",
            street = "ش 10",
            house = "منزل 3",
            isDefault = true,
        )
        val authedReply = authedRepo.generateCatalogReply(
            userQuery = "أكد الطلب كي نت",
            catalog = catalog,
            categories = emptyList(),
            credentials = supabaseCreds,
            sessionContext = MudeefSessionContext(
                sessionKey = "s1",
                lang = "ar",
                cartItems = cart,
                currentUser = signedInUser,
                savedAddresses = listOf(savedAddr),
            ),
            toolExecutor = fakeExecutor,
        )
        assertFalse(authedReply.openAuthRequested)
        assertEquals(1, submittedOrders.size)
        assertEquals("حولي", submittedOrders.first().first)
        assertTrue(submittedOrders.first().second.contains("منزل 3"))
    }

    @Test
    fun `arabic keyboard helper inserts and backspaces Arabic characters at cursor selection`() {
        var value = TextFieldValue("")
        value = ArabicKeyboardHelper.insertAtSelection(value, "ب")
        value = ArabicKeyboardHelper.insertAtSelection(value, "ي")
        value = ArabicKeyboardHelper.insertAtSelection(value, "ت")
        value = ArabicKeyboardHelper.insertAtSelection(value, "زا")
        assertEquals("بيتزا", value.text)
        assertEquals(TextRange(5), value.selection)

        // Backspace removes single codepoint at cursor
        value = ArabicKeyboardHelper.backspaceAtSelection(value)
        assertEquals("بيتز", value.text)
        assertEquals(TextRange(4), value.selection)

        // Insert space and Arabic word in middle of cursor
        val middleInsert = ArabicKeyboardHelper.insertAtSelection(
            TextFieldValue("أبي بيتزا", selection = TextRange(4)),
            "٢ ",
        )
        assertEquals("أبي ٢ بيتزا", middleInsert.text)
        assertEquals(TextRange(6), middleInsert.selection)
    }

    @Test
    fun `google identity avatar and fallback profile address are parsed and speech text cleaned`() {
        val payload = mapOf<String, Any?>(
            "access_token" to "tok-google",
            "refresh_token" to "ref-google",
            "expires_in" to 3600,
            "user" to mapOf(
                "id" to "google-user-99",
                "email" to "sara@gmail.com",
                "app_metadata" to mapOf("provider" to "google"),
                "user_metadata" to mapOf(
                    "address" to "السالمية, قطعة 4 شارع 2",
                    "phone" to "+96599887766",
                ),
                "identities" to listOf(
                    mapOf(
                        "provider" to "google",
                        "identity_data" to mapOf(
                            "full_name" to "سارة علي",
                            "picture" to "https://lh3.googleusercontent.com/a/avatar.jpg",
                        ),
                    ),
                ),
            ),
        )
        val parsed = SupabaseAuthParser.parseAuthPayload(payload)
        val session = requireNotNull(parsed.session)
        assertEquals("سارة علي", session.displayName)
        assertEquals("https://lh3.googleusercontent.com/a/avatar.jpg", session.avatarUrl)
        assertEquals(1, parsed.addresses.size)
        assertEquals("السالمية", parsed.addresses.first().area)
        assertTrue(parsed.addresses.first().isDefault)
        assertTrue(parsed.addresses.first().summary().contains("قطعة 4"))

        val cleaned = MudeefVoiceSpeaker.cleanTextForSpeech("هلا والله! **كرسي هزاز** 🛋️ https://ikea.com/p/1")
        assertEquals("هلا والله! كرسي هزاز", cleaned)
    }

    private fun sampleCatalog(): List<CatalogItem> = listOf(
        CatalogItem(
            id = "store:1",
            type = CatalogType.RESTAURANT,
            name = "Napoli Restaurant",
            nameAr = "مطعم نابولي",
            category = "restaurant",
            location = "السالمية",
            deliveryFee = 1.0,
            avgEtaMins = 35,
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
            deliveryFee = 3.0,
            avgEtaMins = 120,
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
