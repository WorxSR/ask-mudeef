package com.example

import com.example.data.local.ArchivedOrderEntity
import com.example.data.local.CartItemEntity
import com.example.data.local.CatalogItemEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.MudeefDao
import com.example.data.model.CartItem
import com.example.data.model.CountrySetting
import com.example.data.model.InstallmentCheckStatus
import com.example.data.model.MudeefMoshi
import com.example.data.model.PaymentMethodOption
import com.example.data.model.SavedAddress
import com.example.data.model.UserSession
import com.example.data.model.formatCurrencyAmount
import com.example.data.model.toDomain
import com.example.data.remote.SupabaseApiService
import com.example.data.remote.SupabaseCredentials
import com.example.data.remote.SupabaseRecordMapper
import com.example.data.repository.MudeefPromptAndTools
import com.example.data.repository.MudeefRepository
import com.example.data.repository.MudeefSessionContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class MudeefCheckoutFlowTest {

    @Test
    fun `country payment methods filter properly per region`() {
        val kw = CountrySetting.kuwaitDefault()
        val kwMethods = PaymentMethodOption.forCountry(kw)
        assertTrue(kwMethods.any { it.id == "knet" })
        assertTrue(kwMethods.any { it.id == "cash" })
        assertFalse(kwMethods.any { it.id == "instapay" })
        assertFalse(kwMethods.any { it.isInstallment })

        val eg = CountrySetting(
            id = "eg",
            countryCode = "EG",
            currencyCode = "EGP",
            currencyDecimals = 2,
            dialCode = "+20",
            paymentMethods = listOf("cash", "instapay", "paymob"),
            installmentProviders = listOf("valu", "souhoola"),
            installmentsEnabled = true,
        )
        val egMethods = PaymentMethodOption.forCountry(eg)
        assertEquals(listOf("cash", "instapay", "paymob", "valu", "souhoola"), egMethods.map { it.id })
        assertEquals("إنستاباي (InstaPay)", egMethods[1].label(preferArabic = true))
        assertTrue(egMethods.first { it.id == "valu" }.isInstallment)
        assertTrue(egMethods.first { it.id == "souhoola" }.isInstallment)
        assertFalse(egMethods.first { it.id == "paymob" }.isInstallment)

        val joDisabledInstallments = CountrySetting(
            id = "jo",
            countryCode = "JO",
            currencyCode = "JOD",
            currencyDecimals = 3,
            dialCode = "+962",
            paymentMethods = listOf("cash", "card", "valu", "souhoola"),
            installmentProviders = listOf("valu"),
            installmentsEnabled = false,
        )
        val joMethods = PaymentMethodOption.forCountry(joDisabledInstallments)
        assertEquals(listOf("cash", "card"), joMethods.map { it.id })
    }

    @Test
    fun `country setting row mapper parses installment providers and enabled flags`() {
        val row = mapOf<String, Any?>(
            "country_code" to "jo",
            "currency_code" to "JOD",
            "dial_code" to "+962",
            "payment_methods" to listOf("cash", "card"),
            "installment_providers" to listOf("valU", "سهولة"),
            "installments_enabled" to true,
        )
        val mapped = SupabaseRecordMapper.mapCountrySettingRow(row)!!
        assertEquals("JO", mapped.countryCode)
        assertEquals(listOf("valu", "souhoola"), mapped.installmentProviders)
        assertEquals(listOf("cash", "card", "valu", "souhoola"), mapped.paymentMethods)

        val disabledRow = row + mapOf("installments_enabled" to false)
        val disabledMapped = SupabaseRecordMapper.mapCountrySettingRow(disabledRow)!!
        assertEquals(listOf("cash", "card"), disabledMapped.paymentMethods)
    }

    @Test
    fun `phone candidates normalize arabic numerals and local dial prefix`() {
        val egyptCandidates = MudeefRepository.normalizePhoneCandidates("٠١٠١٢٣٤٥٦٧٨", "+20")
        assertTrue(egyptCandidates.contains("01012345678"))
        assertTrue(egyptCandidates.contains("+201012345678"))

        val jordanCandidates = MudeefRepository.normalizePhoneCandidates("+962 79-123-4567", "+962")
        assertTrue(jordanCandidates.contains("+962791234567"))
        assertTrue(jordanCandidates.contains("0791234567"))
    }

    @Test
    fun `verifyInstallmentEligibility approves covered balance and suggests fallback when insufficient or missing`() = runBlocking {
        val egypt = CountrySetting(
            id = "eg",
            countryCode = "EG",
            nameEn = "Egypt",
            nameAr = "مصر",
            currencyCode = "EGP",
            currencyDecimals = 2,
            dialCode = "+20",
            paymentMethods = listOf("cash", "instapay", "paymob", "valu", "souhoola"),
            installmentProviders = listOf("valu", "souhoola"),
            installmentsEnabled = true,
        )
        val creds = SupabaseCredentials(url = "https://example.supabase.co", anonKey = "test-anon-key")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

        // 1. Sufficient limit returned from RPC -> ELIGIBLE
        val eligibleRepo = MudeefRepository(
            dao = FakeDao(),
            scope = scope,
            credentialsProvider = { creds },
            apiServiceFactory = {
                FakeSupabaseApi(
                    rpcResponse = Response.success(
                        mapOf("eligible" to true, "available_limit" to 5000.0),
                    ),
                )
            },
        )
        val approved = eligibleRepo.verifyInstallmentEligibility(
            rawPhone = "01012345678",
            providerId = "valu",
            countrySetting = egypt,
            orderTotal = 1200.0,
            currency = "EGP",
            preferArabic = true,
        )
        assertEquals(InstallmentCheckStatus.ELIGIBLE, approved.status)
        assertTrue(approved.isApproved)
        assertFalse(approved.shouldSuggestFallback)

        // 2. Insufficient limit returned from installment_accounts table -> INSUFFICIENT_BALANCE + fallback
        val lowBalanceRepo = MudeefRepository(
            dao = FakeDao(),
            scope = scope,
            credentialsProvider = { creds },
            apiServiceFactory = {
                FakeSupabaseApi(
                    rpcResponse = Response.error(404, "{}".toResponseBody("application/json".toMediaType())),
                    tableRowsByTable = mapOf(
                        "installment_accounts" to listOf(
                            mapOf(
                                "phone" to "+201012345678",
                                "provider" to "souhoola",
                                "available_limit" to 450.0,
                            ),
                        ),
                    ),
                )
            },
        )
        val insufficient = lowBalanceRepo.verifyInstallmentEligibility(
            rawPhone = "01012345678",
            providerId = "souhoola",
            countrySetting = egypt,
            orderTotal = 1200.0,
            currency = "EGP",
            preferArabic = true,
        )
        assertEquals(InstallmentCheckStatus.INSUFFICIENT_BALANCE, insufficient.status)
        assertFalse(insufficient.isApproved)
        assertTrue(insufficient.shouldSuggestFallback)
        assertEquals(450.0, insufficient.availableLimit ?: 0.0, 0.001)

        // 3. No matching account -> ACCOUNT_NOT_FOUND + fallback (never faked)
        val notFoundRepo = MudeefRepository(
            dao = FakeDao(),
            scope = scope,
            credentialsProvider = { creds },
            apiServiceFactory = {
                FakeSupabaseApi(
                    rpcResponse = Response.error(404, "{}".toResponseBody("application/json".toMediaType())),
                    tableRowsByTable = mapOf("installment_accounts" to emptyList()),
                )
            },
        )
        val missing = notFoundRepo.verifyInstallmentEligibility(
            rawPhone = "01099998888",
            providerId = "valu",
            countrySetting = egypt,
            orderTotal = 1200.0,
            currency = "EGP",
            preferArabic = false,
        )
        assertEquals(InstallmentCheckStatus.ACCOUNT_NOT_FOUND, missing.status)
        assertFalse(missing.isApproved)
        assertTrue(missing.shouldSuggestFallback)
    }

    @Test
    fun `currency formatting respects country decimal precision`() {
        assertEquals("4.500 KWD", formatCurrencyAmount(4.5, decimals = 3, currency = "KWD"))
        assertEquals("125.50 SAR", formatCurrencyAmount(125.5, decimals = 2, currency = "SAR"))
        assertEquals("120 EGP", formatCurrencyAmount(120.0, decimals = 0, currency = "EGP"))
    }

    @Test
    fun `archived order entity preserves tracking payment breakdown and draft flag`() {
        val items = listOf(
            CartItem(
                itemId = "item:1",
                storeId = "1",
                storeName = "مطعم نابولي",
                name = "Margherita Pizza",
                nameAr = "بيتزا مارغريتا",
                price = 4.5,
                currency = "KWD",
                qty = 2,
            ),
        )
        val confirmedEntity = ArchivedOrderEntity(
            id = "ord-1",
            storeId = "1",
            storeName = "مطعم نابولي",
            itemsJson = MudeefMoshi.encodeCartItems(items),
            totalAmount = 10.0,
            currency = "KWD",
            customerArea = "السالمية",
            customerAddress = "السالمية، ق 4",
            status = "submitted_supabase",
            trackingNumber = "MDF-A1B2C3",
            subtotal = 9.0,
            deliveryFee = 1.0,
            paymentMethod = "knet",
            customerName = "علي محمد",
            customerPhone = "+96599887766",
            createdAt = 1_700_000_000_000L,
        )
        val domainOrder = confirmedEntity.toDomain()
        assertFalse(domainOrder.isDraft)
        assertEquals("MDF-A1B2C3", domainOrder.trackingNumber)
        assertEquals(9.0, domainOrder.subtotal, 0.001)
        assertEquals(1.0, domainOrder.deliveryFee, 0.001)
        assertEquals(10.0, domainOrder.totalAmount, 0.001)
        assertEquals("knet", domainOrder.paymentMethod)
        assertEquals(1, domainOrder.items.size)

        val draftDomain = confirmedEntity.copy(id = "ord-2", status = "archived", trackingNumber = "").toDomain()
        assertTrue(draftDomain.isDraft)
    }

    @Test
    fun `system prompt distinguishes guest and registered verification in cart flow`() {
        val guestPrompt = MudeefPromptAndTools.buildSystemPrompt(
            MudeefSessionContext(
                sessionKey = "s_guest",
                countryCode = "KW",
                lang = "ar",
                currentUser = null,
            ),
        )
        assertTrue(guestPrompt.contains("status: guest"))
        assertTrue(guestPrompt.contains("show Cart first"))

        val authedPrompt = MudeefPromptAndTools.buildSystemPrompt(
            MudeefSessionContext(
                sessionKey = "s_user",
                countryCode = "KW",
                lang = "ar",
                currentUser = UserSession(
                    userId = "u1",
                    email = "nora@mudeef.me",
                    fullName = "نورة السالم",
                    phone = "+96550001111",
                    accessToken = "tok",
                ),
                savedAddresses = listOf(
                    SavedAddress(
                        id = "a1",
                        label = "البيت",
                        area = "قرطبة",
                        block = "3",
                        street = "1",
                        house = "12",
                        isDefault = true,
                    ),
                ),
            ),
        )
        assertTrue(authedPrompt.contains("status: authenticated"))
        assertTrue(authedPrompt.contains("قرطبة"))
    }

    private class FakeSupabaseApi(
        private val rpcResponse: Response<Any?> = Response.error(
            404,
            "{}".toResponseBody("application/json".toMediaType()),
        ),
        private val tableRowsByTable: Map<String, List<Map<String, Any?>>> = emptyMap(),
    ) : SupabaseApiService {
        override suspend fun fetchTable(
            tableName: String,
            select: String,
            limit: Int,
        ): Response<List<Map<String, Any?>>> = Response.success(tableRowsByTable[tableName].orEmpty())

        override suspend fun callRpc(
            functionName: String,
            payload: Map<String, Any?>,
            authorization: String?,
        ): Response<Any?> = rpcResponse

        override suspend fun queryTable(
            tableName: String,
            select: String,
            limit: Int,
            filters: Map<String, String>,
            authorization: String?,
        ): Response<List<Map<String, Any?>>> {
            val rows = tableRowsByTable[tableName]
                ?: return Response.error(404, "{}".toResponseBody("application/json".toMediaType()))
            return Response.success(rows)
        }

        override suspend fun createOrder(
            payload: Map<String, Any?>,
            authorization: String?,
        ): Response<List<Map<String, Any?>>> = Response.success(emptyList())

        override suspend fun upsertRow(
            tableName: String,
            payload: Map<String, Any?>,
            authorization: String?,
            onConflict: String?,
        ): Response<List<Map<String, Any?>>> = Response.success(listOf(payload))
    }

    private class FakeDao : MudeefDao {
        override fun observeCatalog(): Flow<List<CatalogItemEntity>> = flowOf(emptyList())
        override suspend fun getCatalogOnce(): List<CatalogItemEntity> = emptyList()
        override suspend fun upsertCatalogItems(items: List<CatalogItemEntity>) = Unit
        override suspend fun deleteByType(type: String) = Unit
        override fun observeChatMessages(): Flow<List<ChatMessageEntity>> = flowOf(emptyList())
        override suspend fun getChatMessagesOnce(): List<ChatMessageEntity> = emptyList()
        override suspend fun insertMessage(message: ChatMessageEntity) = Unit
        override suspend fun clearChatMessages() = Unit
        override fun observeCartItems(): Flow<List<CartItemEntity>> = flowOf(emptyList())
        override suspend fun getCartItemsOnce(): List<CartItemEntity> = emptyList()
        override suspend fun upsertCartItem(item: CartItemEntity) = Unit
        override suspend fun upsertCartItems(items: List<CartItemEntity>) = Unit
        override suspend fun deleteCartItem(itemId: String) = Unit
        override suspend fun clearCart() = Unit
        override fun observeArchivedOrders(): Flow<List<ArchivedOrderEntity>> = flowOf(emptyList())
        override suspend fun getArchivedOrdersOnce(): List<ArchivedOrderEntity> = emptyList()
        override suspend fun insertArchivedOrder(order: ArchivedOrderEntity) = Unit
        override suspend fun deleteArchivedOrder(orderId: String) = Unit
        override suspend fun clearAllArchivedOrders() = Unit
    }
}
