package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.data.model.CatalogFilter
import com.example.data.model.CountrySetting
import com.example.data.model.LegalDocumentType
import com.example.data.model.TenantRecord
import com.example.data.model.UserSession
import com.example.data.remote.SupabaseRecordMapper
import com.example.ui.MudeefTab
import com.example.ui.TenantOnboardingUiState
import com.example.ui.components.AccountSheet
import com.example.ui.components.AuthScreen
import com.example.ui.components.ChatScreen
import com.example.ui.components.CountrySettingsSheet
import com.example.ui.components.JoinEstablishmentFlow
import com.example.ui.components.MudeefAnimatedSplashOverlay
import com.example.ui.components.MudeefFabMenu
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.MudeefTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MudeefFabMenuTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `theme background is pure white with emerald primary and fab uses 3 dots icon`() {
        var capturedBg: Color? = null
        var capturedPrimary: Color? = null
        var selectedFilter: CatalogFilter? = null
        var selectedTab: MudeefTab? = null

        composeRule.setContent {
            MudeefTheme {
                capturedBg = MaterialTheme.colorScheme.background
                capturedPrimary = MaterialTheme.colorScheme.primary
                MudeefFabMenu(
                    currentUser = null,
                    selectedTab = MudeefTab.CHAT,
                    activeFilter = CatalogFilter.ALL,
                    isArabic = true,
                    defaultHorizontal = false,
                    maxMenuWidth = 390.dp,
                    maxMenuHeight = 450.dp,
                    onSelectTab = { selectedTab = it },
                    onSelectGroup = {
                        selectedFilter = it
                        selectedTab = MudeefTab.EXPLORE
                    },
                    onOpenProfile = {},
                    onNewChat = {},
                    onOpenImageSearch = {},
                )
            }
        }

        assertEquals(Color.White, capturedBg)
        assertEquals(EmeraldPrimary, capturedPrimary)

        composeRule.onNodeWithTag("fab_more_dots_icon", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_chat").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_tab_explore").assertDoesNotExist()

        composeRule.onNodeWithTag("fab_menu_toggle").performClick()

        composeRule.onNodeWithTag("language_toggle_pill").assertDoesNotExist()
        composeRule.onNodeWithTag("fab_action_groups").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_group_restaurants").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_group_meals").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_group_services").assertIsDisplayed()

        composeRule.onNodeWithTag("fab_group_restaurants").performClick()
        assertEquals(CatalogFilter.RESTAURANTS, selectedFilter)
        assertEquals(MudeefTab.EXPLORE, selectedTab)
    }

    @Test
    fun `chat composer omits keyboard button next to visual search button`() {
        composeRule.setContent {
            MudeefTheme {
                ChatScreen(
                    messages = emptyList(),
                    isSending = false,
                    isArabic = true,
                    isSpeechMuted = false,
                    isSupabaseConfigured = true,
                    onSendMessage = {},
                    onItemClick = {},
                    onSelectToCart = {},
                )
            }
        }

        composeRule.onNodeWithTag("welcome_mudeef_logo").assertIsDisplayed()
        composeRule.onNodeWithTag("visual_search_button").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_arabic_keyboard_button").assertDoesNotExist()
        composeRule.onNodeWithTag("supabase_setup_banner").assertDoesNotExist()
        assertEquals(0, composeRule.onAllNodesWithText("سوبابيز", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("إيكيا", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Supabase", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("IKEA", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
    }

    @Test
    fun `chat screen when unconfigured hides technical setup banner and strings omit backend names`() {
        composeRule.setContent {
            MudeefTheme {
                ChatScreen(
                    messages = emptyList(),
                    isSending = false,
                    isArabic = false,
                    isSpeechMuted = false,
                    isSupabaseConfigured = false,
                    onSendMessage = {},
                    onItemClick = {},
                    onSelectToCart = {},
                )
            }
        }

        composeRule.onNodeWithTag("supabase_setup_banner").assertDoesNotExist()
        composeRule.onNodeWithTag("quick_prompt_0").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Supabase", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("IKEA", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Secrets", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
    }

    @Test
    fun `country_setting resolves listed country and defaults to kuwait when unlisted`() {
        val kwRow = SupabaseRecordMapper.mapCountrySettingRow(
            mapOf(
                "country_code" to "KW",
                "name_en" to "Kuwait",
                "name_ar" to "الكويت",
                "currency_code" to "KWD",
                "currency_symbol_ar" to "د.ك",
                "currency_decimals" to 3,
                "dial_code" to "+965",
                "delivery_fee" to 1.25,
                "is_active" to true,
            ),
        )
        val saRow = SupabaseRecordMapper.mapCountrySettingRow(
            mapOf(
                "country_code" to "SA",
                "name_en" to "Saudi Arabia",
                "name_ar" to "السعودية",
                "flag_emoji" to "🇸🇦",
                "currency_code" to "SAR",
                "currency_symbol_ar" to "ر.س",
                "currency_decimals" to 2,
                "dial_code" to "+966",
                "payment_methods" to listOf("cash", "mada", "apple_pay"),
                "is_active" to true,
            ),
        )

        assertNotNull(kwRow)
        assertNotNull(saRow)
        assertEquals("🇰🇼", kwRow!!.flagEmoji)
        assertEquals("🇸🇦", saRow!!.flagEmoji)

        val rows = listOf(kwRow, saRow)

        val matchedSa = CountrySetting.resolveForCountry("SA", rows, detectedCountryName = "Saudi Arabia", locationSource = "gps")
        assertTrue(matchedSa.matchedInTable)
        assertEquals("SA", matchedSa.activeCountry.countryCode)
        assertEquals("SAR", matchedSa.activeCountry.currencyCode)
        assertEquals("🇸🇦", matchedSa.activeCountry.flagEmoji)

        val unlistedFallback = CountrySetting.resolveForCountry("US", rows, detectedCountryName = "United States", locationSource = "ip")
        assertFalse(unlistedFallback.matchedInTable)
        assertEquals("KW", unlistedFallback.activeCountry.countryCode)
        assertEquals("🇰🇼", unlistedFallback.activeCountry.flagEmoji)
        assertEquals(1.25, unlistedFallback.activeCountry.defaultDeliveryFee!!, 0.001)
    }

    @Test
    fun `country settings sheet displays flag and resolution details`() {
        val resolution = CountrySetting.resolveForCountry(
            detectedCountryCode = "US",
            availableCountries = listOf(CountrySetting.kuwaitDefault()),
            detectedCountryName = "United States",
            locationSource = "ip",
        )
        composeRule.setContent {
            MudeefTheme {
                CountrySettingsSheet(
                    resolution = resolution,
                    availableCountries = listOf(CountrySetting.kuwaitDefault()),
                    preferArabic = false,
                    isDetecting = false,
                    onDetectLocation = {},
                    onSelectCountry = {},
                    onToggleLanguage = {},
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithTag("country_settings_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("country_sheet_flag").assertTextContains("🇰🇼")
        composeRule.onNodeWithTag("country_settings_details_card").assertIsDisplayed()
        composeRule.onNodeWithTag("country_detect_location_button").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("country_setting", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
    }

    @Test
    fun `splash overlay displays attached backdrop split, herb logo, and brand title`() {
        composeRule.setContent {
            MudeefTheme {
                MudeefAnimatedSplashOverlay(
                    visible = true,
                    isArabic = true,
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithTag("mudeef_splash_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("splash_backdrop_split", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("splash_herb_logo", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("splash_brand_title", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `country_setting maps custom policy urls and falls back to mudeef me`() {
        val customSa = SupabaseRecordMapper.mapCountrySettingRow(
            mapOf(
                "country_code" to "SA",
                "name_ar" to "السعودية",
                "terms_url" to "https://mudeef.me/terms?country=SA",
                "refund_url" to "https://mudeef.me/terms?country=SA#refund",
                "privacy_url" to "https://mudeef.me/privacy?country=SA",
                "governing_law" to "أنظمة المملكة العربية السعودية",
            ),
        )!!
        assertEquals("https://mudeef.me/terms?country=SA", customSa.resolvePolicyUrl(LegalDocumentType.TERMS))
        assertEquals("https://mudeef.me/terms?country=SA#refund", customSa.resolvePolicyUrl(LegalDocumentType.REFUND))
        assertEquals("https://mudeef.me/privacy?country=SA", customSa.resolvePolicyUrl(LegalDocumentType.PRIVACY))
        assertFalse(customSa.extraSettings.containsKey("terms_url"))

        val defaultKw = CountrySetting.kuwaitDefault()
        assertEquals("https://mudeef.me/terms", defaultKw.resolvePolicyUrl(LegalDocumentType.TERMS))
        assertEquals("https://mudeef.me/terms", defaultKw.resolvePolicyUrl(LegalDocumentType.REFUND))
        assertEquals("https://mudeef.me/privacy", defaultKw.resolvePolicyUrl(LegalDocumentType.PRIVACY))
    }

    @Test
    fun `auth screen attaches terms refund and privacy links at bottom of card`() {
        val saCountry = SupabaseRecordMapper.mapCountrySettingRow(
            mapOf(
                "country_code" to "SA",
                "name_en" to "Saudi Arabia",
                "name_ar" to "السعودية",
                "currency_code" to "SAR",
                "terms_ar" to "شروط مخصصة للسعودية",
            ),
        )!!

        composeRule.setContent {
            MudeefTheme {
                AuthScreen(
                    preferArabic = true,
                    isLoading = false,
                    pendingCheckout = false,
                    errorMessage = null,
                    noticeMessage = null,
                    onBack = {},
                    onSignInEmail = { _, _ -> },
                    onSignUpEmail = { _, _, _, _ -> },
                    onGoogleSignIn = {},
                    onClearMessages = {},
                    activeCountry = saCountry,
                )
            }
        }

        composeRule.onNodeWithTag("auth_legal_footer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("auth_legal_country_note").assertTextContains("السعودية", substring = true)
        composeRule.onNodeWithTag("auth_link_terms").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("auth_link_refund").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("auth_link_privacy").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("auth_link_terms").performScrollTo().performClick()
        composeRule.onNodeWithTag("legal_policy_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("legal_sheet_country_subtitle").assertTextContains("السعودية", substring = true)
    }

    @Test
    fun `account sheet displays charcoal text legal links and opens policy sheet`() {
        val kwCountry = CountrySetting.kuwaitDefault()
        val user = UserSession(
            userId = "u1",
            email = "test@mudeef.me",
            fullName = "أحمد",
            accessToken = "tok",
        )
        composeRule.setContent {
            MudeefTheme {
                AccountSheet(
                    user = user,
                    savedAddresses = emptyList(),
                    preferArabic = true,
                    onDismiss = {},
                    onUpdateContact = { _, _ -> },
                    onAddAddress = { _, _, _, _, _, _ -> },
                    onSelectAddress = {},
                    onDeleteAddress = {},
                    onSignOut = {},
                    activeCountry = kwCountry,
                )
            }
        }

        composeRule.onNodeWithTag("account_legal_footer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("account_link_terms").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("account_link_refund").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("account_link_privacy").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("account_link_privacy").performScrollTo().performClick()
        composeRule.onNodeWithTag("legal_policy_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("legal_sheet_country_subtitle").assertTextContains("الكويت", substring = true)
    }

    @Test
    fun `join establishment opens onboarding on mobile with top website enhancement hint`() {
        composeRule.setContent {
            MudeefTheme {
                AuthScreen(
                    preferArabic = true,
                    isLoading = false,
                    pendingCheckout = false,
                    errorMessage = null,
                    noticeMessage = null,
                    onBack = {},
                    onSignInEmail = { _, _ -> },
                    onSignUpEmail = { _, _, _, _ -> },
                    onGoogleSignIn = {},
                    onClearMessages = {},
                    activeCountry = CountrySetting.kuwaitDefault(),
                    isTabletOverride = false,
                )
            }
        }

        composeRule.onNodeWithTag("auth_link_join_establishment").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("auth_link_join_establishment").performScrollTo().performClick()
        composeRule.onNodeWithTag("establishment_tablet_page_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("provider_mobile_website_hint_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("provider_mobile_website_hint_text").assertTextContains("الموقع", substring = true)
        composeRule.onNodeWithTag("provider_mobile_website_open_button").assertIsDisplayed()
        composeRule.onNodeWithTag("provider_business_name_input").assertExists()
    }

    @Test
    fun `join establishment opens registration page directly on tablet without mobile website hint`() {
        val user = UserSession(
            userId = "u1",
            email = "test@mudeef.me",
            fullName = "أحمد",
            accessToken = "tok",
        )
        composeRule.setContent {
            MudeefTheme {
                AccountSheet(
                    user = user,
                    savedAddresses = emptyList(),
                    preferArabic = true,
                    onDismiss = {},
                    onUpdateContact = { _, _ -> },
                    onAddAddress = { _, _, _, _, _, _ -> },
                    onSelectAddress = {},
                    onDeleteAddress = {},
                    onSignOut = {},
                    activeCountry = CountrySetting.kuwaitDefault(),
                    isTabletOverride = true,
                )
            }
        }

        composeRule.onNodeWithTag("account_link_join_establishment").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("account_link_join_establishment").performScrollTo().performClick()
        composeRule.onNodeWithTag("establishment_tablet_page_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("provider_mobile_website_hint_banner").assertDoesNotExist()
    }

    @Test
    fun `active establishment opens provider dashboard on mobile with top website hint`() {
        val activeTenant = TenantRecord(
            id = "t-active",
            userId = "u1",
            countryCode = "KW",
            businessName = "مطعم دار مضيف",
            posProvider = "Foodics",
            posEndpointUrl = "https://api.foodics.com/v5",
            status = "active",
        )
        composeRule.setContent {
            MudeefTheme {
                JoinEstablishmentFlow(
                    isOpen = true,
                    isTablet = false,
                    activeCountry = CountrySetting.kuwaitDefault(),
                    preferArabic = true,
                    tenantState = TenantOnboardingUiState(existingTenant = activeTenant),
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithTag("provider_dashboard_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("provider_mobile_website_hint_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("provider_mobile_website_open_button").assertIsDisplayed()
        composeRule.onNodeWithTag("provider_overview_section").assertIsDisplayed()
    }
}
