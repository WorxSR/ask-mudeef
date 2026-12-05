package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.data.model.BusinessType
import com.example.data.model.CatalogImportCandidate
import com.example.data.model.CatalogImportSource
import com.example.data.model.CatalogItem
import com.example.data.model.CatalogType
import com.example.data.model.CountrySetting
import com.example.data.model.DuplicateResolution
import com.example.data.model.TenantRecord
import com.example.data.model.UserSession
import com.example.data.remote.GoogleCredentialCancelledException
import com.example.data.remote.GoogleCredentialUnavailableException
import com.example.data.remote.SupabaseApiService
import com.example.data.remote.SupabaseCredentials
import com.example.data.repository.PlaceholderSmartChatRepository
import com.example.data.repository.TenantDashboardRepository
import com.example.data.repository.TenantOnboardingRepository
import com.example.data.util.CatalogImportParser
import com.example.ui.GoogleCredentialFallbackAction
import com.example.ui.ProviderDashboardUiState
import com.example.ui.resolveGoogleCredentialFailure
import com.example.ui.components.AuthScreen
import com.example.ui.components.CatalogImportReviewDialog
import com.example.ui.components.ProviderOverviewSection
import com.example.ui.components.ProviderProductsOffersSection
import com.example.ui.theme.MudeefTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MudeefCatalogImportAndStockTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `json and arabic csv parsing handle stock out-of-stock auto-pause and row errors`() {
        val existing = listOf(
            CatalogItem(
                id = "item:100",
                type = CatalogType.MEAL,
                name = "Chicken Shawarma",
                nameAr = "شاورما دجاج",
                price = 2.500,
                externalSku = "SKU-101",
                isAvailable = true,
            ),
        )

        val csv = "\uFEFFالاسم عربي,الاسم انجليزي,التصنيف,السعر,سعر العرض,SKU,المخزون\n" +
            "\"شاورما دجاج, بالثوم\",Chicken Shawarma,مشويات,2.750,2.100,SKU-101,10\n" +
            "عصير مانجو طازج,Fresh Mango Juice,عصائر,1.250,,SKU-102,0\n" +
            "صنف ناقص السعر,Missing Price,عام,invalid_price,,SKU-103,5\n"

        val parsedCsv = CatalogImportParser.parseAutoText(
            rawText = csv,
            source = CatalogImportSource.PASTE_TEXT,
            existingItems = existing,
            duplicateResolution = DuplicateResolution.SKIP,
            preferArabic = true,
        )

        assertEquals("CSV", parsedCsv.detectedFormat)
        assertEquals(2, parsedCsv.candidates.size)
        assertTrue(parsedCsv.errors.isNotEmpty())

        val first = parsedCsv.candidates[0]
        assertTrue(first.isDuplicate) // Matched existing SKU-101
        assertFalse(first.selected) // SKIP deselects existing duplicates
        assertEquals(2.750, first.draft.price, 0.001)
        assertEquals(2.100, first.draft.discountedPrice ?: 0.0, 0.001)
        assertEquals("شاورما دجاج, بالثوم", first.draft.nameAr)

        val second = parsedCsv.candidates[1]
        assertFalse(second.isDuplicate)
        assertTrue(second.selected)
        assertEquals(0, second.draft.stockQty)
        assertFalse(second.draft.isAvailable) // stock = 0 auto-pauses

        // Switching resolution to UPDATE_EXISTING re-enables duplicate candidate
        val updatedCandidates = CatalogImportParser.applyDuplicateResolution(
            parsedCsv.candidates,
            DuplicateResolution.UPDATE_EXISTING,
        )
        assertTrue(updatedCandidates[0].selected)

        // JSON wrapper parsing + intra-batch duplicate detection
        val json = """
            {
              "data": {
                "products": [
                  {"name_ar": "لاتيه مثلج", "name_en": "Iced Latte", "category": "قهوة", "price": 1.85, "sku": "LAT-1", "stock": 14},
                  {"name_ar": "لاتيه مثلج مكرر", "name_en": "Iced Latte", "category": "قهوة", "price": 1.95, "sku": "LAT-1", "stock": 8}
                ]
              }
            }
        """.trimIndent()
        val parsedJson = CatalogImportParser.parseJson(jsonText = json, preferArabic = false)
        assertEquals(2, parsedJson.candidates.size)
        assertFalse(parsedJson.candidates[0].duplicateWithinBatch)
        assertTrue(parsedJson.candidates[0].selected)
        assertTrue(parsedJson.candidates[1].duplicateWithinBatch)
        assertFalse(parsedJson.candidates[1].selected)
    }

    @Test
    fun `xlsx binary zip workbook parses shared strings sparse columns and stock zero pause`() {
        val xlsxBytes = buildMinimalXlsx(
            sharedStrings = listOf(
                "name_ar", "name_en", "category", "price", "sku", "stock",
                "مجبوس دجاج", "Chicken Machboos", "أطباق رئيسية", "MACH-01",
                "لبن عيران", "Ayran Laban", "مشروبات", "AYR-02",
            ),
            rows = listOf(
                listOf("A1" to ("s" to "0"), "B1" to ("s" to "1"), "C1" to ("s" to "2"), "D1" to ("s" to "3"), "E1" to ("s" to "4"), "F1" to ("s" to "5")),
                listOf("A2" to ("s" to "6"), "B2" to ("s" to "7"), "C2" to ("s" to "8"), "D2" to ("n" to "3.500"), "E2" to ("s" to "9"), "F2" to ("n" to "20")),
                listOf("A3" to ("s" to "10"), "B3" to ("s" to "11"), "C3" to ("s" to "12"), "D3" to ("n" to "0.750"), "E3" to ("s" to "13"), "F3" to ("n" to "0")),
            ),
        )

        val parsed = CatalogImportParser.parseFromFileBytes(
            bytes = xlsxBytes,
            fileName = "menu_export.xlsx",
            preferArabic = true,
        )

        assertTrue(parsed.errors.isEmpty())
        assertEquals(2, parsed.candidates.size)
        assertEquals("مجبوس دجاج", parsed.candidates[0].draft.nameAr)
        assertEquals("MACH-01", parsed.candidates[0].draft.externalSku)
        assertEquals(20, parsed.candidates[0].draft.stockQty)
        assertTrue(parsed.candidates[0].draft.isAvailable)

        assertEquals("لبن عيران", parsed.candidates[1].draft.nameAr)
        assertEquals(0, parsed.candidates[1].draft.stockQty)
        assertFalse(parsed.candidates[1].draft.isAvailable)

        // Legacy binary OLE2 .xls header returns a helpful error
        val legacyXlsHeader = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(), 0x00)
        val legacyResult = CatalogImportParser.parseFromFileBytes(legacyXlsHeader, "old_menu.xls", preferArabic = false)
        assertTrue(legacyResult.candidates.isEmpty())
        assertTrue(legacyResult.errors.first().contains(".xlsx", ignoreCase = true))
    }

    @Test
    fun `live pos catalog inspection verifies counts sample and http errors before publish`() = runBlocking {
        val sampleJson = """
            {"items":[
              {"name_ar":"كباب مشوي","name_en":"Grilled Kebab","category":"مشويات","price":4.200,"sku":"KB-1","stock":8},
              {"name_ar":"حمص بالطحينة","name_en":"Hummus","category":"مقبلات","price":1.200,"sku":"HM-2","stock":0}
            ]}
        """.trimIndent()

        var requestedMode = "ok"
        val repo = TenantOnboardingRepository(
            credentialsProvider = { SupabaseCredentials("https://example.supabase.co", "anon") },
            posBodyFetcher = { _, _, _, _ ->
                when (requestedMode) {
                    "ok" -> Triple(200, "OK", sampleJson)
                    "empty" -> Triple(200, "OK", "   ")
                    else -> Triple(401, "HTTP 401", "")
                }
            },
        )

        val existing = listOf(
            CatalogItem(
                id = "item:1",
                type = CatalogType.MEAL,
                name = "Grilled Kebab",
                nameAr = "كباب مشوي",
                externalSku = "KB-1",
                isAvailable = true,
            ),
        )

        val (okTest, okPreview) = repo.inspectPosLibraryCatalog(
            provider = "Foodics",
            baseUrl = "https://pos.example.com/catalog",
            branchId = "BR-1",
            apiKey = "secret",
            existingItems = existing,
            preferArabic = false,
        )
        assertTrue(okTest.ok)
        assertEquals(200, okTest.httpCode)
        assertEquals(2, okTest.itemCount)
        assertEquals(1, okTest.availableCount)
        assertTrue(okTest.previewSummary.contains("Grilled Kebab"))
        assertEquals(2, okPreview.candidates.size)
        assertTrue(okPreview.candidates[0].isDuplicate)

        requestedMode = "empty"
        val (emptyTest, emptyPreview) = repo.inspectPosLibraryCatalog(
            provider = "Foodics",
            baseUrl = "https://pos.example.com/catalog",
            branchId = "BR-1",
            apiKey = null,
            preferArabic = false,
        )
        assertFalse(emptyTest.ok)
        assertNotNull(emptyPreview.httpError)

        requestedMode = "auth_fail"
        val (errTest, errPreview) = repo.inspectPosLibraryCatalog(
            provider = "Foodics",
            baseUrl = "https://pos.example.com/catalog",
            branchId = "BR-1",
            apiKey = "bad",
            preferArabic = false,
        )
        assertFalse(errTest.ok)
        assertEquals(401, errTest.httpCode)
        assertNull(errPreview.httpCode?.takeIf { it == 200 })
    }

    @Test
    fun `batch publish updates duplicate in place excludes paused stock and toggle stops item`() = runBlocking {
        val capturedUpserts = mutableListOf<Triple<String, String?, Map<String, Any?>>>()
        val fakeApi = object : SupabaseApiService {
            override suspend fun fetchTable(tableName: String, select: String, limit: Int) =
                Response.success(emptyList<Map<String, Any?>>())

            override suspend fun callRpc(functionName: String, payload: Map<String, Any?>, authorization: String?) =
                Response.success<Any?>(null)

            override suspend fun queryTable(
                tableName: String,
                select: String,
                limit: Int,
                filters: Map<String, String>,
                authorization: String?,
            ): Response<List<Map<String, Any?>>> = Response.success(emptyList())

            override suspend fun createOrder(
                payload: Map<String, Any?>,
                authorization: String?,
            ): Response<List<Map<String, Any?>>> = Response.success(emptyList())

            override suspend fun upsertRow(
                tableName: String,
                payload: Map<String, Any?>,
                authorization: String?,
                onConflict: String?,
            ): Response<List<Map<String, Any?>>> {
                capturedUpserts += Triple(tableName, onConflict, payload)
                val id = payload["id"] ?: "new-99"
                return Response.success(listOf(payload + ("id" to id)))
            }
        }

        val repo = TenantDashboardRepository(
            credentialsProvider = { SupabaseCredentials("https://example.supabase.co", "anon") },
            apiServiceFactory = { fakeApi },
        )
        val tenant = TenantRecord(id = "t-1", posStoreId = "store-1", countryCode = "KW", businessName = "Mudeef Grill")
        val user = UserSession(userId = "u-1", email = "owner@mudeef.kw", accessToken = "jwt")
        val existing = listOf(
            CatalogItem(
                id = "item:old-10",
                type = CatalogType.MEAL,
                name = "Classic Burger",
                nameAr = "برجر كلاسيك",
                price = 2.000,
                externalSku = "BRG-1",
                isAvailable = true,
            ),
        )

        val parsed = CatalogImportParser.parseAutoText(
            rawText = "name_ar,name_en,category,price,sku,stock\n" +
                "برجر كلاسيك,Classic Burger,برجر,2.400,BRG-1,12\n" +
                "بطاطس مقرمشة,Crispy Fries,مقبلات,0.900,FRS-2,0",
            existingItems = existing,
            duplicateResolution = DuplicateResolution.UPDATE_EXISTING,
        )

        val summary = repo.upsertMerchantItemsBatch(
            tenant = tenant,
            candidates = parsed.candidates,
            duplicateResolution = DuplicateResolution.UPDATE_EXISTING,
            user = user,
            existingItems = existing,
            preferArabic = false,
        )

        assertEquals(1, summary.updatedCount)
        assertEquals(1, summary.addedCount)
        assertEquals(0, summary.skippedDuplicateCount)
        assertEquals(1, summary.disabledOutOfStockCount)

        // First upsert reused existing ID "old-10" via onConflict="id"
        val firstUpsert = capturedUpserts[0]
        assertEquals("id", firstUpsert.second)
        assertEquals("old-10", firstUpsert.third["id"])
        assertEquals(true, firstUpsert.third["is_available"])

        // Second upsert forced is_available = false because stock = 0
        val secondUpsert = capturedUpserts[1]
        assertEquals(false, secondUpsert.third["is_available"])
        assertEquals("unavailable", secondUpsert.third["status"])

        // Customer AI search ranker hides paused/out-of-stock item
        val ranked = PlaceholderSmartChatRepository().rankMatches("burger fries", summary.publishedItems)
        assertEquals(1, ranked.size)
        assertEquals("item:old-10", ranked.first().id)

        // Explicit toggle stops active item
        val toggleOk = repo.toggleMerchantItemAvailability(summary.publishedItems.first(), false, user)
        assertTrue(toggleOk)
        assertEquals(false, capturedUpserts.last().third["is_available"])
        assertEquals("unavailable", capturedUpserts.last().third["status"])
    }

    @Test
    fun `bulk import dialog parses pauses candidate and emits reviewed batch`() {
        val tenant = TenantRecord(id = "t-1", posProvider = "Foodics", posEndpointUrl = "https://pos.example.com/items", countryCode = "KW")
        val existing = listOf(
            CatalogItem(
                id = "item:1",
                type = CatalogType.MEAL,
                name = "Chicken Shawarma",
                nameAr = "شاورما دجاج",
                price = 2.000,
                externalSku = "SKU-1",
                isAvailable = true,
            ),
        )

        var publishedCandidates: List<CatalogImportCandidate> = emptyList()
        var chosenResolution: DuplicateResolution? = null

        composeRule.setContent {
            MudeefTheme {
                CatalogImportReviewDialog(
                    tenant = tenant,
                    activeCountry = CountrySetting.kuwaitDefault(),
                    preferArabic = false,
                    existingItems = existing,
                    initialSource = CatalogImportSource.PASTE_TEXT,
                    onConfirmPublish = { list, res ->
                        publishedCandidates = list
                        chosenResolution = res
                    },
                    onDismiss = {},
                )
            }
        }

        val csv = "name_ar,name_en,category,price,sku,stock\n" +
            "شاورما دجاج,Chicken Shawarma,Grill,2.250,SKU-1,10\n" +
            "تبولة,Tabbouleh,Salad,1.500,SKU-2,5"
        composeRule.onNodeWithTag("import_paste_input").performScrollTo().performTextReplacement(csv)
        composeRule.onNodeWithTag("import_parse_text_button").performScrollTo().performClick()

        composeRule.onNodeWithTag("import_review_summary").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("import_review_summary").assertTextContains("2 items", substring = true)
        composeRule.onNodeWithTag("import_review_summary").assertTextContains("1 new", substring = true)
        composeRule.onNodeWithTag("import_review_summary").assertTextContains("1 duplicate", substring = true)

        // Switch deduplication mode to UPDATE_EXISTING so both rows are selectable/published
        composeRule.onNodeWithTag("import_dedupe_update_existing").performScrollTo().performClick()

        // Pause the 2nd item (Tabbouleh) before publishing
        composeRule.onNodeWithTag("import_candidate_avail_1").performScrollTo().performClick()

        composeRule.onNodeWithTag("import_confirm_publish_button").performClick()

        assertEquals(DuplicateResolution.UPDATE_EXISTING, chosenResolution)
        assertEquals(2, publishedCandidates.size)
        assertTrue(publishedCandidates.all { it.selected })
        assertTrue(publishedCandidates[0].draft.isAvailable)
        assertFalse(publishedCandidates[1].draft.isAvailable)
    }

    @Test
    fun `merchant products section filters paused items and toggles availability`() {
        val tenant = TenantRecord(id = "t-1", posStoreId = "s-1", countryCode = "KW", businessName = "Dar Mudeef")
        val items = listOf(
            CatalogItem(id = "item:a1", type = CatalogType.MEAL, name = "Active Dish", nameAr = "طبق نشط", price = 3.0, isAvailable = true),
            CatalogItem(id = "item:p2", type = CatalogType.MEAL, name = "Paused Dish", nameAr = "طبق موقوف", price = 4.0, isAvailable = false),
        )
        var toggledItemId: String? = null
        var toggledTarget: Boolean? = null

        composeRule.setContent {
            MudeefTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ProviderProductsOffersSection(
                        tenant = tenant,
                        activeCountry = CountrySetting.kuwaitDefault(),
                        preferArabic = false,
                        merchantItems = items,
                        isSavingItem = false,
                        onAddProductOrOffer = {},
                        onToggleAvailability = { item, avail ->
                            toggledItemId = item.id
                            toggledTarget = avail
                        },
                        onOpenBulkImport = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("dashboard_bulk_import_button").assertIsDisplayed()
        composeRule.onNodeWithTag("provider_filter_paused").performScrollTo().performClick()
        composeRule.onNodeWithText("Paused Dish").assertIsDisplayed()
        composeRule.onNodeWithText("Active Dish").assertDoesNotExist()

        composeRule.onNodeWithTag("merchant_item_avail_switch_item:p2").performScrollTo().performClick()
        assertEquals("item:p2", toggledItemId)
        assertEquals(true, toggledTarget)
    }

    @Test
    fun `grouped stationery json preserves group descriptions image urls offers and non-meal type`() = runBlocking {
        val libraryJson = """
            {
              "store": { "name_ar": "مكتبة المعرفة", "business_type": "store" },
              "groups": [
                {
                  "name_ar": "أدوات مكتبية",
                  "name_en": "Office Stationery",
                  "description": "مستلزمات المكتب والدراسة عالية الجودة",
                  "items": [
                    {
                      "sku": "STN-01",
                      "name_ar": "دفتر سلك فاخر A4",
                      "name_en": "A4 Spiral Notebook",
                      "price": 2.500,
                      "old_price": 3.250,
                      "image": { "url": "/images/notebook.png" },
                      "stock": 25
                    },
                    {
                      "sku": "STN-02",
                      "name_ar": "طقم أقلام حبر جاف",
                      "name_en": "Ballpoint Pen Set",
                      "price": 1.800,
                      "image_url": "https://cdn.library.example/pens.jpg",
                      "description": "عبوة 12 قلم أزرق",
                      "stock": 12
                    }
                  ]
                }
              ],
              "offers": [
                {
                  "sku": "OFF-01",
                  "name_ar": "حقيبة مدرسية كاملة",
                  "name_en": "School Backpack Bundle",
                  "category": "حقائب ومستلزمات",
                  "price": 12.000,
                  "discounted_price": 8.500,
                  "images": ["https://cdn.library.example/bag.jpg"],
                  "stock": 5
                }
              ]
            }
        """.trimIndent()

        val onboardingRepo = TenantOnboardingRepository(
            credentialsProvider = { SupabaseCredentials("https://example.supabase.co", "anon") },
            posBodyFetcher = { _, _, _, _ -> Triple(200, "OK", libraryJson) },
        )

        val (testResult, parseResult) = onboardingRepo.inspectPosLibraryCatalog(
            provider = "Custom REST API",
            baseUrl = "https://library.example.com/api/catalog.json",
            branchId = "main",
            apiKey = null,
            preferArabic = true,
        )

        assertTrue(testResult.ok)
        assertEquals(3, testResult.itemCount)
        assertEquals(2, testResult.offerCount)
        assertEquals(2, testResult.categoryCount)
        assertTrue(testResult.groupSummary.contains("مستلزمات المكتب والدراسة"))

        assertEquals(3, parseResult.candidates.size)
        val first = parseResult.candidates[0].draft
        assertEquals("أدوات مكتبية", first.category)
        assertEquals("مستلزمات المكتب والدراسة عالية الجودة", first.groupDescription)
        assertTrue(first.description.contains("مستلزمات المكتب والدراسة"))
        assertEquals("https://library.example.com/images/notebook.png", first.imageUrl)
        assertEquals(3.250, first.price, 0.001)
        assertEquals(2.500, first.discountedPrice ?: 0.0, 0.001)
        assertEquals(CatalogType.PRODUCT, first.itemType)
        assertFalse(first.isService)

        val second = parseResult.candidates[1].draft
        assertEquals("https://cdn.library.example/pens.jpg", second.imageUrl)
        assertTrue(second.description.contains("عبوة 12 قلم أزرق"))
        assertTrue(second.description.contains("مستلزمات المكتب والدراسة"))
        assertEquals(CatalogType.PRODUCT, second.itemType)

        val third = parseResult.candidates[2].draft
        assertEquals("https://cdn.library.example/bag.jpg", third.imageUrl)
        assertEquals(8.500, third.discountedPrice ?: 0.0, 0.001)
        assertEquals(CatalogType.PRODUCT, third.itemType)

        // Publish into TenantDashboardRepository and verify image_url and PRODUCT type persist
        val capturedPayloads = mutableListOf<Map<String, Any?>>()
        val fakeApi = object : SupabaseApiService {
            override suspend fun fetchTable(tableName: String, select: String, limit: Int) =
                Response.success(emptyList<Map<String, Any?>>())
            override suspend fun callRpc(functionName: String, payload: Map<String, Any?>, authorization: String?) =
                Response.success<Any?>(null)
            override suspend fun queryTable(tableName: String, select: String, limit: Int, filters: Map<String, String>, authorization: String?) =
                Response.success(emptyList<Map<String, Any?>>())
            override suspend fun createOrder(payload: Map<String, Any?>, authorization: String?) =
                Response.success(emptyList<Map<String, Any?>>())
            override suspend fun upsertRow(tableName: String, payload: Map<String, Any?>, authorization: String?, onConflict: String?): Response<List<Map<String, Any?>>> {
                capturedPayloads += payload
                return Response.success(listOf(payload + ("id" to "item-lib-${capturedPayloads.size}")))
            }
        }
        val dashRepo = TenantDashboardRepository(
            credentialsProvider = { SupabaseCredentials("https://example.supabase.co", "anon") },
            apiServiceFactory = { fakeApi },
        )
        val storeTenant = TenantRecord(
            id = "tenant-lib",
            posStoreId = "store-lib",
            businessType = BusinessType.STORE,
            businessName = "مكتبة المعرفة",
            countryCode = "KW",
        )
        val batch = dashRepo.upsertMerchantItemsBatch(
            tenant = storeTenant,
            candidates = parseResult.candidates,
            duplicateResolution = DuplicateResolution.UPDATE_EXISTING,
            user = UserSession(userId = "u-lib", email = "lib@mudeef.kw", accessToken = "jwt"),
            existingItems = emptyList(),
            preferArabic = true,
        )
        assertEquals(3, batch.publishedItems.size)
        assertTrue(batch.publishedItems.all { it.type == CatalogType.PRODUCT })
        assertEquals("https://library.example.com/images/notebook.png", batch.publishedItems[0].imageUrl)
        assertEquals("https://library.example.com/images/notebook.png", capturedPayloads[0]["image_url"])
        assertEquals("product", capturedPayloads[0]["type"])
    }

    @Test
    fun `stationery provider overview and products ui show summary images group description and product badge instead of meal`() {
        val tenant = TenantRecord(
            id = "t-lib",
            posStoreId = "s-lib",
            businessType = BusinessType.STORE,
            businessName = "مكتبة المعرفة",
            posEndpointUrl = "https://library.example.com/catalog.json",
            countryCode = "KW",
        )
        val items = listOf(
            CatalogItem(
                id = "item:stn-1",
                type = CatalogType.PRODUCT,
                name = "A4 Notebook",
                nameAr = "دفتر سلك A4",
                category = "أدوات مكتبية",
                description = "مستلزمات المكتب والدراسة",
                price = 3.000,
                discountedPrice = 2.250,
                currency = "KWD",
                imageUrl = "https://cdn.library.example/notebook.jpg",
                storeId = "s-lib",
                isAvailable = true,
            ),
        )

        composeRule.setContent {
            MudeefTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ProviderOverviewSection(
                        tenant = tenant,
                        activeCountry = CountrySetting.kuwaitDefault(),
                        preferArabic = true,
                        dashboardState = ProviderDashboardUiState(),
                        productCount = items.size,
                        offerCount = items.count { it.hasDiscount },
                        isTestingPos = false,
                        posTestResult = null,
                        onTestPosConnection = {},
                        onSyncCatalog = {},
                        onEditSetup = {},
                        merchantItems = items,
                        groupDescriptions = mapOf("أدوات مكتبية" to "مستلزمات المكتب والدراسة"),
                    )
                    ProviderProductsOffersSection(
                        tenant = tenant,
                        activeCountry = CountrySetting.kuwaitDefault(),
                        preferArabic = true,
                        merchantItems = items,
                        isSavingItem = false,
                        onAddProductOrOffer = {},
                        onToggleAvailability = { _, _ -> },
                        onOpenBulkImport = {},
                    )
                }
            }
        }

        // Single top KPI cards display items, offers, and groups without duplicate bottom card
        composeRule.onNodeWithTag("provider_overview_kpi_grid").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("overview_kpi_products").assertTextContains("1", substring = true)
        composeRule.onNodeWithTag("overview_kpi_offers").assertTextContains("1", substring = true)
        composeRule.onNodeWithTag("overview_kpi_groups").assertTextContains("1", substring = true)
        composeRule.onNodeWithTag("provider_catalog_sync_summary_card").assertDoesNotExist()

        composeRule.onNodeWithText("العروض الخاصة (1)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("merchant_item_image_item:stn-1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("منتج").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("مستلزمات المكتب والدراسة").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("وجبة").assertDoesNotExist()
    }

    @Test
    fun `google credential fallback policy only launches browser when device has no native credentials`() {
        assertEquals(
            GoogleCredentialFallbackAction.SHOW_ERROR,
            resolveGoogleCredentialFailure(GoogleCredentialCancelledException(1200L)),
        )
        assertEquals(
            GoogleCredentialFallbackAction.SHOW_ERROR,
            resolveGoogleCredentialFailure(
                GoogleCredentialUnavailableException("Token parse failed after selection", noAccountsOnDevice = false),
            ),
        )
        assertEquals(
            GoogleCredentialFallbackAction.SHOW_ERROR,
            resolveGoogleCredentialFailure(IllegalStateException("Unexpected error")),
        )
        assertEquals(
            GoogleCredentialFallbackAction.LAUNCH_BROWSER,
            resolveGoogleCredentialFailure(
                GoogleCredentialUnavailableException("No Google account on device", noAccountsOnDevice = true),
            ),
        )
    }

    @Test
    fun `auth screen shows inline browser fallback button when google error is displayed`() {
        var browserTriggered = false
        composeRule.setContent {
            MudeefTheme {
                AuthScreen(
                    preferArabic = true,
                    isLoading = false,
                    pendingCheckout = false,
                    errorMessage = "تعذّر إكمال تسجيل الدخول المباشر بحساب جوجل بعد اختيار الحساب.",
                    noticeMessage = null,
                    onBack = {},
                    onSignInEmail = { _, _ -> },
                    onSignUpEmail = { _, _, _, _ -> },
                    onGoogleSignIn = {},
                    onGoogleBrowserSignIn = { browserTriggered = true },
                    onClearMessages = {},
                )
            }
        }

        composeRule.onNodeWithTag("auth_error_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("auth_error_browser_fallback_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(browserTriggered)
    }

    @Test
    fun `fetchMerchantCatalogItems auto-loads store items offers and category group descriptions`() = runBlocking {
        val fakeApi = object : SupabaseApiService {
            override suspend fun fetchTable(tableName: String, select: String, limit: Int) =
                Response.success(emptyList<Map<String, Any?>>())
            override suspend fun callRpc(functionName: String, payload: Map<String, Any?>, authorization: String?) =
                Response.success<Any?>(null)
            override suspend fun createOrder(payload: Map<String, Any?>, authorization: String?) =
                Response.success(emptyList<Map<String, Any?>>())
            override suspend fun upsertRow(tableName: String, payload: Map<String, Any?>, authorization: String?, onConflict: String?) =
                Response.success(emptyList<Map<String, Any?>>())

            override suspend fun queryTable(
                tableName: String,
                select: String,
                limit: Int,
                filters: Map<String, String>,
                authorization: String?,
            ): Response<List<Map<String, Any?>>> = when (tableName) {
                "categories" -> Response.success(
                    listOf(
                        mapOf(
                            "id" to "cat-stationery",
                            "name_ar" to "أدوات مكتبية",
                            "description_ar" to "دفاتر وأقلام ومستلزمات مدرسية",
                        ),
                    ),
                )
                "items" -> Response.success(
                    listOf(
                        mapOf(
                            "id" to "itm-1",
                            "store_id" to "store-auto-1",
                            "category_id" to "cat-stationery",
                            "type" to "product",
                            "name_ar" to "حقيبة ظهر جامعية",
                            "price" to 12.0,
                            "discounted_price" to 9.5,
                            "image_url" to "https://cdn.example.com/bag.jpg",
                        ),
                        mapOf(
                            "id" to "itm-2",
                            "store_id" to "store-auto-1",
                            "category_id" to "cat-stationery",
                            "type" to "product",
                            "name_ar" to "دفتر ملاحظات",
                            "price" to 2.5,
                        ),
                    ),
                )
                else -> Response.success(emptyList())
            }
        }

        val repo = TenantDashboardRepository(
            credentialsProvider = { SupabaseCredentials("https://example.supabase.co", "anon") },
            apiServiceFactory = { fakeApi },
        )
        val tenant = TenantRecord(
            id = "tenant-auto-1",
            posStoreId = "store-auto-1",
            businessType = BusinessType.STORE,
            businessName = "مكتبة المستقبل",
            countryCode = "KW",
        )
        val result = repo.fetchMerchantCatalogItems(
            tenant = tenant,
            user = UserSession(userId = "u1", email = "owner@mudeef.kw", accessToken = "jwt"),
        )
        assertEquals(2, result.items.size)
        assertEquals(1, result.items.count { it.hasDiscount })
        assertTrue(result.items.all { it.type == CatalogType.PRODUCT })
        assertEquals("أدوات مكتبية", result.items[0].category)
        assertEquals("دفاتر وأقلام ومستلزمات مدرسية", result.groupDescriptions["أدوات مكتبية"])
    }

    @Test
    fun `mirrored json groups categories items products and offers extract 100 unique items instead of 400`() = runBlocking {
        val itemEntries = (1..100).joinToString(",") { idx ->
            """{"sku":"LIB-$idx","name_ar":"صنف مكتبي $idx","name_en":"Library Item $idx","price":${2.0 + (idx % 5)}}"""
        }
        val offerMirror = (1..100).joinToString(",") { idx ->
            """{"sku":"LIB-$idx","name_ar":"صنف مكتبي $idx","discounted_price":1.5}"""
        }
        val mirroredJson = """
            {
              "store": { "name_ar": "مكتبة الندى", "business_type": "store" },
              "groups": [
                { "name_ar": "أدوات مكتبية", "description": "قرطاسية ومستلزمات", "items": [$itemEntries] }
              ],
              "categories": [
                { "name_ar": "أدوات مكتبية", "items": [$itemEntries] }
              ],
              "items": [$itemEntries],
              "products": [$itemEntries],
              "offers": [$offerMirror]
            }
        """.trimIndent()

        val onboardingRepo = TenantOnboardingRepository(
            credentialsProvider = { SupabaseCredentials("https://example.supabase.co", "anon") },
            posBodyFetcher = { _, _, _, _ -> Triple(200, "OK", mirroredJson) },
        )

        val (testResult, parseResult) = onboardingRepo.inspectPosLibraryCatalog(
            provider = "Custom REST API",
            baseUrl = "https://library.example.com/catalog.json",
            branchId = "main",
            apiKey = null,
            preferArabic = true,
        )

        assertTrue(testResult.ok)
        assertEquals(100, parseResult.candidates.size)
        assertEquals(100, testResult.itemCount)
        assertEquals(100, parseResult.offerCount)
        assertEquals(1.5, parseResult.candidates.first().draft.discountedPrice ?: 0.0, 0.001)
        assertEquals("أدوات مكتبية", parseResult.candidates.first().draft.category)
    }

    @Test
    fun `fetchMerchantCatalogItems deduplicates 4x repeated remote rows into 100 unique store items`() = runBlocking {
        val repeatedRows = buildList {
            for (copy in 1..4) {
                for (idx in 1..100) {
                    add(
                        mapOf(
                            "id" to "uuid-$copy-$idx",
                            "store_id" to "store-dup-1",
                            "type" to "product",
                            "name_ar" to "دفتر رقم $idx",
                            "name_en" to "Notebook $idx",
                            "external_sku" to "NB-$idx",
                            "price" to 3.0,
                            "image_url" to if (copy == 4) "https://cdn.example.com/nb-$idx.jpg" else null,
                        ),
                    )
                }
            }
        }

        val fakeApi = object : SupabaseApiService {
            override suspend fun fetchTable(tableName: String, select: String, limit: Int) =
                Response.success(emptyList<Map<String, Any?>>())
            override suspend fun callRpc(functionName: String, payload: Map<String, Any?>, authorization: String?) =
                Response.success<Any?>(null)
            override suspend fun createOrder(payload: Map<String, Any?>, authorization: String?) =
                Response.success(emptyList<Map<String, Any?>>())
            override suspend fun upsertRow(tableName: String, payload: Map<String, Any?>, authorization: String?, onConflict: String?) =
                Response.success(emptyList<Map<String, Any?>>())
            override suspend fun queryTable(
                tableName: String,
                select: String,
                limit: Int,
                filters: Map<String, String>,
                authorization: String?,
            ): Response<List<Map<String, Any?>>> = when (tableName) {
                "items" -> Response.success(repeatedRows.take(limit))
                else -> Response.success(emptyList())
            }
        }

        val repo = TenantDashboardRepository(
            credentialsProvider = { SupabaseCredentials("https://example.supabase.co", "anon") },
            apiServiceFactory = { fakeApi },
        )
        val tenant = TenantRecord(
            id = "tenant-dup-1",
            posStoreId = "store-dup-1",
            businessType = BusinessType.STORE,
            businessName = "مكتبة الأمل",
            countryCode = "KW",
        )
        val result = repo.fetchMerchantCatalogItems(
            tenant = tenant,
            user = UserSession(userId = "u1", email = "owner@mudeef.kw", accessToken = "jwt"),
        )
        assertEquals(100, result.items.size)
        assertEquals("https://cdn.example.com/nb-1.jpg", result.items.first().imageUrl)
    }

    private fun buildMinimalXlsx(
        sharedStrings: List<String>,
        rows: List<List<Pair<String, Pair<String, String>>>>,
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun putText(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }

            putText(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="xml" ContentType="application/xml"/>
                </Types>""".trimIndent(),
            )
            val sstBody = sharedStrings.joinToString("") { "<si><t>$it</t></si>" }
            putText(
                "xl/sharedStrings.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
                <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${sharedStrings.size}" uniqueCount="${sharedStrings.size}">$sstBody</sst>""".trimIndent(),
            )
            val sheetBody = rows.mapIndexed { rIdx, cells ->
                val cellXml = cells.joinToString("") { (ref, typeVal) ->
                    val (t, v) = typeVal
                    if (t == "s") "<c r=\"$ref\" t=\"s\"><v>$v</v></c>" else "<c r=\"$ref\"><v>$v</v></c>"
                }
                "<row r=\"${rIdx + 1}\">$cellXml</row>"
            }.joinToString("")
            putText(
                "xl/worksheets/sheet1.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <sheetData>$sheetBody</sheetData>
                </worksheet>""".trimIndent(),
            )
        }
        return baos.toByteArray()
    }
}
