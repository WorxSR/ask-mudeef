package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AuthSessionStore
import com.example.data.model.BusinessType
import com.example.data.model.CountrySetting
import com.example.data.model.TenantRecord
import com.example.data.model.UserSession
import com.example.data.remote.SupabaseApiService
import com.example.data.remote.SupabaseAuthService
import com.example.data.remote.SupabaseCredentials
import com.example.data.repository.AuthRepository
import com.example.data.repository.TenantOnboardingRepository
import com.example.ui.TenantOnboardingUiState
import com.example.ui.components.AccountSheet
import com.example.ui.theme.MudeefTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MudeefProviderProfileFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `user session detects provider roles vs customer roles accurately`() {
        assertTrue(UserSession.isProviderRole("provider"))
        assertTrue(UserSession.isProviderRole("service_provider"))
        assertTrue(UserSession.isProviderRole("مزود خدمة"))
        assertTrue(UserSession.isProviderRole("Merchant"))
        assertFalse(UserSession.isProviderRole("customer"))
        assertFalse(UserSession.isProviderRole("client"))
        assertFalse(UserSession.isProviderRole("عميل"))
        assertFalse(UserSession.isProviderRole(""))
    }

    @Test
    fun `email sign in resolves role and profile id from user_profiles and fetches linked store by owner_id`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = AuthSessionStore(context)
        store.clearSession()

        val fakeAuthApi = object : SupabaseAuthService {
            override suspend fun signUp(payload: Map<String, Any?>) =
                Response.success(emptyMap<String, Any?>())

            override suspend fun token(grantType: String, payload: Map<String, Any?>): Response<Map<String, Any?>> =
                Response.success(
                    mapOf(
                        "access_token" to "jwt-provider-123",
                        "refresh_token" to "refresh-123",
                        "expires_in" to 3600,
                        "user" to mapOf(
                            "id" to "auth-uid-99",
                            "email" to "owner@dar-mudeef.kw",
                            "role" to "authenticated",
                            "app_metadata" to mapOf("provider" to "email"),
                            "user_metadata" to mapOf("full_name" to "سالم العتيبي"),
                        ),
                    ),
                )

            override suspend fun getUser(authorization: String) =
                Response.success(emptyMap<String, Any?>())

            override suspend fun updateUser(authorization: String, payload: Map<String, Any?>) =
                Response.success(emptyMap<String, Any?>())

            override suspend fun logout(authorization: String) =
                Response.success(Unit)

            override suspend fun fetchUserProfile(
                authorization: String,
                idFilter: String,
                select: String,
            ): Response<List<Map<String, Any?>>> = Response.success(
                listOf(
                    mapOf(
                        "id" to "profile-owner-77",
                        "email" to "owner@dar-mudeef.kw",
                        "full_name" to "سالم العتيبي",
                        "phone" to "+96550001122",
                        "role" to "provider",
                    ),
                ),
            )

            override suspend fun queryUserProfiles(
                authorization: String,
                filters: Map<String, String>,
                select: String,
                limit: Int,
            ): Response<List<Map<String, Any?>>> = Response.success(emptyList())

            override suspend fun upsertUserProfile(authorization: String, payload: Map<String, Any?>) =
                Response.success(emptyList<Map<String, Any?>>())
        }

        val authRepo = AuthRepository(
            store = store,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            credentialsProvider = { SupabaseCredentials("https://demo.supabase.co", "anon-key") },
            authServiceFactory = { fakeAuthApi },
        )

        val ok = authRepo.signInWithEmail("owner@dar-mudeef.kw", "secret123", preferArabic = true)
        assertTrue(ok)
        val user = authRepo.currentUser.value
        assertNotNull(user)
        assertTrue(user!!.isServiceProvider)
        assertEquals("profile-owner-77", user.effectiveProfileId)
        assertEquals("مزود خدمة", user.roleLabel(preferArabic = true))

        var capturedStoreOwnerFilter: String? = null
        val fakeSupabaseApi = object : SupabaseApiService {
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
            ): Response<List<Map<String, Any?>>> {
                if (tableName == "stores") {
                    capturedStoreOwnerFilter = filters["owner_id"]
                    if (filters["owner_id"] == "eq.profile-owner-77") {
                        return Response.success(
                            listOf(
                                mapOf(
                                    "id" to "store-501",
                                    "owner_id" to "profile-owner-77",
                                    "name_ar" to "مقهى دار مضيف",
                                    "name_en" to "Dar Mudeef Cafe",
                                    "type" to "cafe",
                                    "area_ar" to "السالمية",
                                    "country_code" to "KW",
                                    "status" to "active",
                                ),
                            ),
                        )
                    }
                }
                return Response.success(emptyList())
            }

            override suspend fun createOrder(payload: Map<String, Any?>, authorization: String?) =
                Response.success(emptyList<Map<String, Any?>>())

            override suspend fun upsertRow(
                tableName: String,
                payload: Map<String, Any?>,
                authorization: String?,
                onConflict: String?,
            ) = Response.success(emptyList<Map<String, Any?>>())
        }

        val tenantRepo = TenantOnboardingRepository(
            credentialsProvider = { SupabaseCredentials("https://demo.supabase.co", "anon-key") },
            apiServiceFactory = { fakeSupabaseApi },
        )

        val linkedStore = tenantRepo.fetchExistingTenant(
            userId = user.userId,
            userAccessToken = user.accessToken,
            ownerProfileId = user.effectiveProfileId,
            preferArabic = true,
        )
        assertEquals("eq.profile-owner-77", capturedStoreOwnerFilter)
        assertNotNull(linkedStore)
        assertEquals("مقهى دار مضيف", linkedStore!!.businessName)
        assertEquals("store-501", linkedStore.posStoreId)
        assertEquals(BusinessType.CAFE, linkedStore.businessType)
        assertTrue(linkedStore.isStoreLinked)

        val missingStore = tenantRepo.fetchExistingTenant(
            userId = "other-user",
            userAccessToken = user.accessToken,
            ownerProfileId = "profile-without-store",
            preferArabic = true,
        )
        assertNull(missingStore)
    }

    @Test
    fun `provider profile displays linked store card and opens store dashboard on click`() {
        val providerUser = UserSession(
            userId = "auth-1",
            profileId = "prof-1",
            email = "merchant@mudeef.kw",
            fullName = "فهد المطيري",
            role = "provider",
            accessToken = "tok",
        )
        val linkedStore = TenantRecord(
            id = "store-9",
            userId = "prof-1",
            countryCode = "KW",
            businessType = BusinessType.RESTAURANT,
            businessName = "مطبخ النخبة",
            posStoreId = "store-9",
            status = "active",
            storeArea = "حولي",
            isStoreLinked = true,
        )

        composeRule.setContent {
            MudeefTheme {
                AccountSheet(
                    user = providerUser,
                    savedAddresses = emptyList(),
                    preferArabic = true,
                    activeCountry = CountrySetting.kuwaitDefault(),
                    tenantState = TenantOnboardingUiState(existingTenant = linkedStore),
                    onDismiss = {},
                    onUpdateContact = { _, _ -> },
                    onAddAddress = { _, _, _, _, _, _ -> },
                    onSelectAddress = {},
                    onDeleteAddress = {},
                    onSignOut = {},
                )
            }
        }

        composeRule.onNodeWithTag("account_role_badge").assertTextContains("مزود خدمة", substring = true)
        composeRule.onNodeWithTag("provider_linked_store_card").assertIsDisplayed()
        composeRule.onNodeWithTag("provider_linked_store_name", useUnmergedTree = true)
            .assertTextContains("مطبخ النخبة", substring = true)
        composeRule.onNodeWithTag("provider_create_establishment_button").assertDoesNotExist()

        composeRule.onNodeWithTag("provider_linked_store_card").performClick()
        composeRule.onNodeWithTag("provider_dashboard_dialog").assertIsDisplayed()
    }

    @Test
    fun `provider profile without linked store displays create establishment button and opens onboarding`() {
        val providerUser = UserSession(
            userId = "auth-2",
            profileId = "prof-2",
            email = "newprovider@mudeef.kw",
            fullName = "نورة السبيعي",
            role = "مزود خدمة",
            accessToken = "tok",
        )

        composeRule.setContent {
            MudeefTheme {
                AccountSheet(
                    user = providerUser,
                    savedAddresses = emptyList(),
                    preferArabic = true,
                    activeCountry = CountrySetting.kuwaitDefault(),
                    tenantState = TenantOnboardingUiState(existingTenant = null),
                    onDismiss = {},
                    onUpdateContact = { _, _ -> },
                    onAddAddress = { _, _, _, _, _, _ -> },
                    onSelectAddress = {},
                    onDeleteAddress = {},
                    onSignOut = {},
                )
            }
        }

        composeRule.onNodeWithTag("account_role_badge").assertTextContains("مزود خدمة", substring = true)
        composeRule.onNodeWithTag("provider_linked_store_card").assertDoesNotExist()
        composeRule.onNodeWithTag("provider_create_establishment_button").assertIsDisplayed()

        composeRule.onNodeWithTag("provider_create_establishment_button").performClick()
        composeRule.onNodeWithTag("establishment_tablet_page_dialog").assertIsDisplayed()
    }

    @Test
    fun `customer profile displays customer badge and hides provider store section`() {
        val customerUser = UserSession(
            userId = "auth-3",
            profileId = "prof-3",
            email = "client@mudeef.kw",
            fullName = "خالد",
            role = "customer",
            accessToken = "tok",
        )

        composeRule.setContent {
            MudeefTheme {
                AccountSheet(
                    user = customerUser,
                    savedAddresses = emptyList(),
                    preferArabic = true,
                    activeCountry = CountrySetting.kuwaitDefault(),
                    tenantState = TenantOnboardingUiState(existingTenant = null),
                    onDismiss = {},
                    onUpdateContact = { _, _ -> },
                    onAddAddress = { _, _, _, _, _, _ -> },
                    onSelectAddress = {},
                    onDeleteAddress = {},
                    onSignOut = {},
                )
            }
        }

        composeRule.onNodeWithTag("account_role_badge").assertTextContains("عميل", substring = true)
        composeRule.onNodeWithTag("provider_profile_section").assertDoesNotExist()
    }

    @Test
    fun `google sign in resolves profile by auth_id or case-insensitive email and fetches multiple linked stores`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = AuthSessionStore(context)
        store.clearSession()

        val fakeAuthApi = object : SupabaseAuthService {
            override suspend fun signUp(payload: Map<String, Any?>) =
                Response.success(emptyMap<String, Any?>())

            override suspend fun token(grantType: String, payload: Map<String, Any?>): Response<Map<String, Any?>> =
                Response.success(
                    mapOf(
                        "access_token" to "jwt-google-777",
                        "refresh_token" to "refresh-777",
                        "expires_in" to 3600,
                        "user" to mapOf(
                            "id" to "google-auth-uid-777",
                            "email" to "Worx.SW@gmail.com",
                            "role" to "authenticated",
                            "app_metadata" to mapOf("provider" to "google"),
                            "user_metadata" to mapOf("full_name" to "Worx Merchant"),
                        ),
                    ),
                )

            override suspend fun getUser(authorization: String) =
                Response.success(emptyMap<String, Any?>())

            override suspend fun updateUser(authorization: String, payload: Map<String, Any?>) =
                Response.success(emptyMap<String, Any?>())

            override suspend fun logout(authorization: String) =
                Response.success(Unit)

            override suspend fun fetchUserProfile(
                authorization: String,
                idFilter: String,
                select: String,
            ): Response<List<Map<String, Any?>>> = Response.success(emptyList())

            override suspend fun queryUserProfiles(
                authorization: String,
                filters: Map<String, String>,
                select: String,
                limit: Int,
            ): Response<List<Map<String, Any?>>> {
                if (filters["email"]?.equals("ilike.worx.sw@gmail.com", ignoreCase = true) == true ||
                    filters["auth_id"] == "eq.google-auth-uid-777"
                ) {
                    return Response.success(
                        listOf(
                            mapOf(
                                "id" to "profile-google-88",
                                "email" to "worx.sw@gmail.com",
                                "full_name" to "Worx Owner",
                                "phone" to "+201001234567",
                                "wallet_phone" to "+201099887766",
                                "wallet_balance" to 245.50,
                                "role" to "customer",
                            ),
                        ),
                    )
                }
                return Response.success(emptyList())
            }

            override suspend fun upsertUserProfile(authorization: String, payload: Map<String, Any?>) =
                Response.success(emptyList<Map<String, Any?>>())
        }

        val authRepo = AuthRepository(
            store = store,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            credentialsProvider = { SupabaseCredentials("https://demo.supabase.co", "anon-key") },
            authServiceFactory = { fakeAuthApi },
        )

        val signedIn = authRepo.signInWithGoogleIdToken(
            idToken = "google-id-tok",
            rawNonce = "nonce-123",
            fallbackName = "Worx Merchant",
            preferArabic = true,
        )
        assertTrue(signedIn)
        val user = authRepo.currentUser.value
        assertNotNull(user)
        assertEquals("google", user!!.provider)
        assertEquals("profile-google-88", user.effectiveProfileId)
        assertEquals(245.50, user.walletBalance, 0.01)
        assertEquals("+201099887766", user.walletPhone)

        val fakeSupabaseApi = object : SupabaseApiService {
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
            ): Response<List<Map<String, Any?>>> {
                if (tableName == "stores") {
                    if (filters["owner_id"] == "eq.profile-google-88") {
                        return Response.success(
                            listOf(
                                mapOf(
                                    "id" to "store-eg-1",
                                    "owner_id" to "profile-google-88",
                                    "name_ar" to "مطعم النيل",
                                    "name_en" to "Nile Kitchen",
                                    "type" to "restaurant",
                                    "area_ar" to "المعادي",
                                    "country_code" to "EG",
                                    "status" to "active",
                                ),
                            ),
                        )
                    }
                    if (filters["email"]?.equals("ilike.worx.sw@gmail.com", ignoreCase = true) == true) {
                        return Response.success(
                            listOf(
                                mapOf(
                                    "id" to "store-eg-2",
                                    "owner_id" to "legacy-owner",
                                    "email" to "worx.sw@gmail.com",
                                    "name_ar" to "كافيه الزمالك",
                                    "name_en" to "Zamalek Roasters",
                                    "type" to "cafe",
                                    "area_ar" to "الزمالك",
                                    "country_code" to "EG",
                                    "status" to "active",
                                ),
                            ),
                        )
                    }
                }
                return Response.success(emptyList())
            }

            override suspend fun createOrder(payload: Map<String, Any?>, authorization: String?) =
                Response.success(emptyList<Map<String, Any?>>())

            override suspend fun upsertRow(
                tableName: String,
                payload: Map<String, Any?>,
                authorization: String?,
                onConflict: String?,
            ) = Response.success(emptyList<Map<String, Any?>>())
        }

        val tenantRepo = TenantOnboardingRepository(
            credentialsProvider = { SupabaseCredentials("https://demo.supabase.co", "anon-key") },
            apiServiceFactory = { fakeSupabaseApi },
        )

        val linkedStores = tenantRepo.fetchLinkedTenants(
            userId = user.userId,
            userAccessToken = user.accessToken,
            ownerProfileId = user.effectiveProfileId,
            userEmail = user.email,
            preferArabic = true,
        )
        assertEquals(2, linkedStores.size)
        assertTrue(linkedStores.any { it.id == "store-eg-1" && it.businessName == "مطعم النيل" })
        assertTrue(linkedStores.any { it.id == "store-eg-2" && it.businessName == "كافيه الزمالك" })
    }

    @Test
    fun `google profile renders multiple linked stores, wallet, archive, addresses, and Egypt mobile wallet field`() {
        val egyptCountry = CountrySetting(
            id = "eg",
            countryCode = "EG",
            nameAr = "مصر",
            nameEn = "Egypt",
            flagEmoji = "🇪🇬",
            currencyCode = "EGP",
            currencySymbolAr = "ج.م",
            currencySymbolEn = "EGP",
            currencyDecimals = 2,
            vatPercent = 14.0,
            dialCode = "+20",
            paymentGateway = "paymob",
            paymentMethods = listOf("instapay", "vodafone_cash", "card", "cash"),
        )
        val googleUser = UserSession(
            userId = "google-u-1",
            profileId = "prof-eg-1",
            email = "worx.sw@gmail.com",
            fullName = "أحمد منصور",
            phone = "+201001112233",
            walletBalance = 350.0,
            walletPhone = "+201099887766",
            role = "customer",
            provider = "google",
            accessToken = "tok",
        )
        val storeOne = TenantRecord(
            id = "store-eg-1",
            userId = "prof-eg-1",
            countryCode = "EG",
            businessType = BusinessType.RESTAURANT,
            businessName = "مطعم النيل",
            posStoreId = "store-eg-1",
            status = "active",
            storeArea = "المعادي",
            isStoreLinked = true,
        )
        val storeTwo = TenantRecord(
            id = "store-eg-2",
            userId = "prof-eg-1",
            countryCode = "EG",
            businessType = BusinessType.CAFE,
            businessName = "كافيه الزمالك",
            posStoreId = "store-eg-2",
            status = "active",
            storeArea = "الزمالك",
            isStoreLinked = true,
        )

        var selectedStore: TenantRecord? = null
        var openedArchive = false
        composeRule.setContent {
            MudeefTheme {
                AccountSheet(
                    user = googleUser,
                    savedAddresses = emptyList(),
                    preferArabic = true,
                    activeCountry = egyptCountry,
                    tenantState = TenantOnboardingUiState(
                        existingTenant = storeOne,
                        linkedTenants = listOf(storeOne, storeTwo),
                    ),
                    customerWalletBalance = 350.0,
                    archivedOrdersCount = 3,
                    onDismiss = {},
                    onUpdateContact = { _, _ -> },
                    onAddAddress = { _, _, _, _, _, _ -> },
                    onSelectAddress = {},
                    onDeleteAddress = {},
                    onSignOut = {},
                    onOpenOrderArchive = { openedArchive = true },
                    onSelectLinkedTenant = { selectedStore = it },
                )
            }
        }

        // Google account with linked stores promotes effective role badge and displays all stores
        composeRule.onNodeWithTag("account_role_badge").assertTextContains("مزود خدمة", substring = true)
        composeRule.onNodeWithTag("provider_linked_store_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("provider_linked_store_card_1").performScrollTo().assertIsDisplayed()

        // Wallet, order archive link, and manage addresses link are displayed
        composeRule.onNodeWithTag("account_wallet_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("account_wallet_balance", useUnmergedTree = true)
            .assertTextContains("350", substring = true)
        composeRule.onNodeWithTag("account_open_archive_link").performScrollTo().performClick()
        assertTrue(openedArchive)

        // Egypt country displays bank/mobile wallet phone input
        composeRule.onNodeWithTag("account_wallet_phone_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("account_manage_addresses_link").performScrollTo().assertIsDisplayed()

        // Clicking second establishment selects it and opens its dashboard
        composeRule.onNodeWithTag("provider_linked_store_card_1").performScrollTo().performClick()
        assertEquals("store-eg-2", selectedStore?.id)
        composeRule.onNodeWithTag("provider_dashboard_dialog").assertIsDisplayed()
    }

    @Test
    fun `kuwait country hides mobile wallet phone field while egypt and explicit flag show it`() {
        val egypt = CountrySetting(
            id = "eg",
            countryCode = "EG",
            nameAr = "مصر",
            nameEn = "Egypt",
            flagEmoji = "🇪🇬",
            currencyCode = "EGP",
            currencySymbolAr = "ج.م",
            currencySymbolEn = "EGP",
            currencyDecimals = 2,
            vatPercent = 14.0,
            dialCode = "+20",
        )
        val kuwait = CountrySetting.kuwaitDefault()
        assertTrue(egypt.supportsMobileWallet())
        assertFalse(kuwait.supportsMobileWallet())
        assertTrue(
            kuwait.copy(extraSettings = mapOf("mobile_wallet_enabled" to "true")).supportsMobileWallet(),
        )

        val user = UserSession(
            userId = "kw-u-1",
            profileId = "prof-kw-1",
            email = "client@mudeef.kw",
            fullName = "فهد",
            role = "customer",
            accessToken = "tok",
        )
        composeRule.setContent {
            MudeefTheme {
                AccountSheet(
                    user = user,
                    savedAddresses = emptyList(),
                    preferArabic = true,
                    activeCountry = kuwait,
                    onDismiss = {},
                    onUpdateContact = { _, _ -> },
                    onAddAddress = { _, _, _, _, _, _ -> },
                    onSelectAddress = {},
                    onDeleteAddress = {},
                    onSignOut = {},
                )
            }
        }
        composeRule.onNodeWithTag("account_wallet_phone_input").assertDoesNotExist()
    }
}
