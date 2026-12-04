package com.example

import com.example.data.model.BusinessType
import com.example.data.model.CountrySetting
import com.example.data.model.NationalIdRules
import com.example.data.model.PosProviderCatalog
import com.example.data.model.TenantOnboardingPayload
import com.example.data.model.UserSession
import com.example.data.remote.SupabaseApiService
import com.example.data.remote.SupabaseCredentials
import com.example.data.remote.SupabaseRecordMapper
import com.example.data.repository.TenantOnboardingRepository
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class MudeefProviderOnboardingTest {

    @Test
    fun nationalIdValidationCoversAllSupportedCountriesAndArabicDigits() {
        val kw = CountrySetting.kuwaitDefault()
        assertTrue(NationalIdRules.validateNationalId("290010112345", kw))
        assertTrue(NationalIdRules.validateNationalId("٢٩٠٠١٠١١٢٣٤٥", kw))
        assertFalse(NationalIdRules.validateNationalId("12345", kw))

        val sa = CountrySetting(countryCode = "SA")
        assertTrue(NationalIdRules.validateNationalId("1087654321", sa))
        assertTrue(NationalIdRules.validateNationalId("2087654321", sa))
        assertFalse(NationalIdRules.validateNationalId("3087654321", sa))

        val ae = CountrySetting(countryCode = "AE")
        assertTrue(NationalIdRules.validateNationalId("784-1990-1234567-1", ae))
        assertFalse(NationalIdRules.validateNationalId("123-1990-1234567-1", ae))

        val bh = CountrySetting(countryCode = "BH")
        assertTrue(NationalIdRules.validateNationalId("900123456", bh))
        assertFalse(NationalIdRules.validateNationalId("90012", bh))

        val qa = CountrySetting(countryCode = "QA")
        assertTrue(NationalIdRules.validateNationalId("29063400123", qa))

        val om = CountrySetting(countryCode = "OM")
        assertTrue(NationalIdRules.validateNationalId("12345678", om))
        assertTrue(NationalIdRules.validateNationalId("123456789", om))

        val eg = CountrySetting(countryCode = "EG")
        assertTrue(NationalIdRules.validateNationalId("29501010101234", eg))
        assertTrue(NationalIdRules.validateNationalId("30101010101234", eg))
        assertFalse(NationalIdRules.validateNationalId("19501010101234", eg))

        val jo = CountrySetting(countryCode = "JO")
        assertTrue(NationalIdRules.validateNationalId("9951023456", jo))
    }

    @Test
    fun nationalIdRuleRespectsCountrySettingOverrides() {
        val customCountry = CountrySetting(
            countryCode = "XX",
            nationalIdLabelAr = "معرف مخصص",
            nationalIdLabelEn = "Custom ID",
            nationalIdRegex = "^AB\\d{6}$",
            nationalIdLength = 8,
            nationalIdHintAr = "حرفان ثم 6 أرقام",
            nationalIdHintEn = "AB followed by 6 digits",
        )
        val rule = NationalIdRules.getRuleForCountry(customCountry)
        assertEquals("Custom ID", rule.fieldLabel(preferArabic = false))
        assertEquals(8, rule.maxLength)
        assertTrue(NationalIdRules.validateNationalId("AB123456", customCountry))
        assertFalse(NationalIdRules.validateNationalId("CD123456", customCountry))
    }

    @Test
    fun mapCountrySettingRowParsesGatewayAndNationalIdOverrides() {
        val row = mapOf<String, Any?>(
            "country_code" to "EG",
            "country_name_en" to "Egypt",
            "country_name_ar" to "مصر",
            "currency_code" to "EGP",
            "payment_gateway" to "instapay",
            "payment_gateway_label_ar" to "إنستاباي / باي موب",
            "payment_gateway_label_en" to "InstaPay / Paymob",
            "national_id_label_ar" to "الرقم القومي",
            "national_id_label_en" to "National ID",
            "national_id_length" to 14,
            "national_id_regex" to "^[23]\\d{13}$",
        )
        val mapped = SupabaseRecordMapper.mapCountrySettingRow(row)
        assertNotNull(mapped)
        mapped!!
        assertEquals("instapay", mapped.resolvedPaymentGateway())
        assertEquals("InstaPay / Paymob", mapped.resolvedPaymentGatewayLabel(preferArabic = false))
        assertEquals("إنستاباي / باي موب", mapped.resolvedPaymentGatewayLabel(preferArabic = true))
        assertEquals(14, mapped.nationalIdLength)
        assertEquals("^[23]\\d{13}$", mapped.nationalIdRegex)
    }

    @Test
    fun posProviderCatalogResolvesProvidersAndDefaults() {
        val foodics = PosProviderCatalog.getMeta("foodics")
        assertEquals("Foodics", foodics.displayName)
        assertEquals("https://api.foodics.com/v5", foodics.defaultBaseUrl)

        val simphony = PosProviderCatalog.getMeta("Oracle Simphony")
        assertEquals("simphony", simphony.id)

        val shopify = PosProviderCatalog.getMeta("Shopify")
        assertEquals("X-Shopify-Access-Token", shopify.authHeaderHint)

        val custom = PosProviderCatalog.getMeta("custom")
        assertEquals("Custom REST API", custom.displayName)
    }

    @Test
    fun testPosConnectionHandlesValidationAndHttpResponses() = runBlocking {
        var capturedAuthKey: String? = null
        val repo = TenantOnboardingRepository(
            posHttpProbe = { _, _, _, apiKey ->
                capturedAuthKey = apiKey
                when (apiKey) {
                    "good-key" -> 200 to "OK"
                    "unauth-key" -> 401 to "Unauthorized"
                    else -> throw IllegalStateException("Timeout")
                }
            },
        )

        val invalidUrl = repo.testPosConnection("Foodics", "ftp://bad-host", "b1", "good-key", false)
        assertFalse(invalidUrl.ok)

        val success = repo.testPosConnection("Foodics", "https://api.foodics.com/v5", "b1", "good-key", false)
        assertTrue(success.ok)
        assertEquals("good-key", capturedAuthKey)
        assertTrue(success.message.contains("200"))

        val unauth = repo.testPosConnection("Foodics", "https://api.foodics.com/v5", "b1", "unauth-key", true)
        assertFalse(unauth.ok)
        assertTrue(unauth.message.contains("401"))

        val err = repo.testPosConnection("Foodics", "https://api.foodics.com/v5", "b1", "crash", false)
        assertFalse(err.ok)
        assertEquals("Timeout", err.message)
    }

    @Test
    fun submitTenantOnboardingRequiresAuthAndOmitsBlankSecretsOnUpsert() = runBlocking {
        var capturedTable: String? = null
        var capturedPayload: Map<String, Any?>? = null
        var capturedOnConflict: String? = null

        val fakeApi = object : SupabaseApiService {
            override suspend fun fetchTable(tableName: String, select: String, limit: Int): Response<List<Map<String, Any?>>> =
                Response.success(emptyList())

            override suspend fun callRpc(
                functionName: String,
                payload: Map<String, Any?>,
                authorization: String?,
            ): Response<Any?> = Response.success(null)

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
                capturedTable = tableName
                capturedPayload = payload
                capturedOnConflict = onConflict
                return Response.success(
                    listOf(
                        mapOf(
                            "id" to "tenant-01",
                            "user_id" to payload["user_id"],
                            "country_code" to payload["country_code"],
                            "business_type" to payload["business_type"],
                            "business_name" to payload["business_name"],
                            "manager_name" to payload["manager_name"],
                            "manager_civil_id" to "••••2345",
                            "commercial_registration" to payload["commercial_registration"],
                            "pos_provider" to payload["pos_provider"],
                            "pos_endpoint_url" to payload["pos_endpoint_url"],
                            "pos_store_id" to payload["pos_store_id"],
                            "pos_api_key_masked" to "••••9999",
                            "status" to "active",
                        ),
                    ),
                )
            }
        }

        val repo = TenantOnboardingRepository(
            credentialsProvider = { SupabaseCredentials("https://demo.supabase.co", "anon-key") },
            apiServiceFactory = { fakeApi },
        )

        val basePayload = TenantOnboardingPayload(
            countryCode = "KW",
            businessType = BusinessType.CAFE,
            businessName = "Roast & Brew",
            managerName = "Ahmad Al-Sabah",
            managerCivilId = "",
            commercialRegistration = "CR-10293",
            posProvider = "Foodics",
            posEndpointUrl = "https://api.foodics.com/v5",
            posStoreId = "branch_1",
            posApiKey = "",
            allowReadProducts = true,
            allowReadCategories = true,
            allowReadOffers = false,
            whatsappBusinessNumber = "+96550001111",
            notificationEmail = "orders@roast.kw",
            paymentMerchantId = "knet_99",
            agentApiToken = "tok_secret_1234",
            capReceiveOrders = true,
            capHandleReturns = true,
            capCollectPayments = false,
            capResolveComplaints = true,
            capNotifyCustomer = true,
        )

        val unauthResult = repo.submitTenantOnboarding(basePayload, user = null, preferArabic = false)
        assertTrue(unauthResult.isFailure)

        val user = UserSession(
            userId = "user-77",
            email = "ahmad@roast.kw",
            fullName = "Ahmad",
            accessToken = "jwt-token",
        )
        val okResult = repo.submitTenantOnboarding(basePayload, user = user, preferArabic = true)
        assertTrue(okResult.isSuccess)
        assertEquals("tenants", capturedTable)
        assertEquals("user_id", capturedOnConflict)
        assertNotNull(capturedPayload)
        // Blank managerCivilId & posApiKey should be omitted to avoid overwriting stored secrets
        assertNull(capturedPayload!!["manager_civil_id"])
        assertNull(capturedPayload!!["pos_api_key"])
        // Provided agentApiToken should include masked version
        assertEquals("••••1234", capturedPayload!!["agent_token_masked"])
        val record = okResult.getOrNull()!!
        assertEquals("tenant-01", record.id)
        assertEquals(BusinessType.CAFE, record.businessType)
        assertEquals("••••9999", record.posApiKeyMasked)
    }

    @Test
    fun submitTenantOnboardingSurfacesHttpErrorDetail() = runBlocking {
        val errorApi = object : SupabaseApiService {
            override suspend fun fetchTable(tableName: String, select: String, limit: Int) = Response.success(emptyList<Map<String, Any?>>())
            override suspend fun callRpc(functionName: String, payload: Map<String, Any?>, authorization: String?) = Response.success<Any?>(null)
            override suspend fun queryTable(tableName: String, select: String, limit: Int, filters: Map<String, String>, authorization: String?) = Response.success(emptyList<Map<String, Any?>>())
            override suspend fun createOrder(payload: Map<String, Any?>, authorization: String?) = Response.success(emptyList<Map<String, Any?>>())
            override suspend fun upsertRow(tableName: String, payload: Map<String, Any?>, authorization: String?, onConflict: String?): Response<List<Map<String, Any?>>> {
                return Response.error(
                    403,
                    "RLS policy blocked write".toResponseBody("text/plain".toMediaTypeOrNull()),
                )
            }
        }
        val repo = TenantOnboardingRepository(
            credentialsProvider = { SupabaseCredentials("https://demo.supabase.co", "anon-key") },
            apiServiceFactory = { errorApi },
        )
        val user = UserSession(userId = "u1", email = "a@b.c", accessToken = "jwt")
        val payload = TenantOnboardingPayload(
            countryCode = "KW",
            businessType = BusinessType.RESTAURANT,
            businessName = "Test",
            managerName = "Manager",
            managerCivilId = "290010112345",
            commercialRegistration = "CR-1",
            posProvider = "Foodics",
            posEndpointUrl = "https://api.foodics.com/v5",
            posStoreId = "",
            posApiKey = "",
            allowReadProducts = true,
            allowReadCategories = true,
            allowReadOffers = true,
            whatsappBusinessNumber = "+96550000000",
            notificationEmail = "o@t.kw",
            paymentMerchantId = "",
            agentApiToken = "",
            capReceiveOrders = true,
            capHandleReturns = true,
            capCollectPayments = true,
            capResolveComplaints = true,
            capNotifyCustomer = true,
        )
        val res = repo.submitTenantOnboarding(payload, user, preferArabic = false)
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull()?.message?.contains("RLS policy blocked write") == true)
    }
}
