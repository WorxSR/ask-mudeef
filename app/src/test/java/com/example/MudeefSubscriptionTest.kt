package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.local.SubscriptionLocalStore
import com.example.data.model.BillingCycle
import com.example.data.model.BusinessType
import com.example.data.model.CountrySetting
import com.example.data.model.FinancialDocType
import com.example.data.model.FinancialDocumentRow
import com.example.data.model.PlanTierId
import com.example.data.model.ProviderBillingState
import com.example.data.model.SubscriptionCalculator
import com.example.data.model.SubscriptionPaymentMethod
import com.example.data.model.TenantRecord
import com.example.data.model.TenantSubscriptionRow
import com.example.data.model.TenantWalletTransaction
import com.example.data.model.UserSession
import com.example.data.remote.SupabaseApiService
import com.example.data.remote.SupabaseCredentials
import com.example.data.repository.SubscriptionRepository
import com.example.ui.ProviderDashboardUiState
import com.example.ui.TenantOnboardingUiState
import com.example.ui.components.ProviderDashboardDialog
import com.example.ui.components.ProviderOnboardingDialog
import com.example.ui.theme.MudeefTheme
import com.example.ui.util.ThermalReceiptUtils
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MudeefSubscriptionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `billing cycle quotes compute cycle discounts, VAT, and decimals accurately`() {
        val sa = CountrySetting(
            countryCode = "SA",
            currencyCode = "SAR",
            currencyDecimals = 2,
            vatPercent = 15.0,
            planBronzePrice = 0.0,
            planSilverPrice = 100.0,
            planGoldPrice = 200.0,
            planPlatinumPrice = 300.0,
        )

        val monthly = SubscriptionCalculator.computeBillingCycleQuote(sa, PlanTierId.SILVER, BillingCycle.MONTHLY)
        assertEquals(100.00, monthly.grossSubtotal, 0.001)
        assertEquals(0.00, monthly.cycleDiscountAmount, 0.001)
        assertEquals(15.00, monthly.vatAmount, 0.001)
        assertEquals(115.00, monthly.totalWithVat, 0.001)

        val threeMo = SubscriptionCalculator.computeBillingCycleQuote(sa, PlanTierId.SILVER, BillingCycle.THREE_MONTHS)
        assertEquals(300.00, threeMo.grossSubtotal, 0.001)
        assertEquals(15.00, threeMo.cycleDiscountAmount, 0.001)
        assertEquals(285.00, threeMo.discountedSubtotal, 0.001)
        assertEquals(42.75, threeMo.vatAmount, 0.001)
        assertEquals(327.75, threeMo.totalWithVat, 0.001)

        val sixMo = SubscriptionCalculator.computeBillingCycleQuote(sa, PlanTierId.GOLD, BillingCycle.SIX_MONTHS)
        assertEquals(1200.00, sixMo.grossSubtotal, 0.001)
        assertEquals(120.00, sixMo.cycleDiscountAmount, 0.001)
        assertEquals(1080.00, sixMo.discountedSubtotal, 0.001)
        assertEquals(162.00, sixMo.vatAmount, 0.001)
        assertEquals(1242.00, sixMo.totalWithVat, 0.001)

        val yearly = SubscriptionCalculator.computeBillingCycleQuote(sa, PlanTierId.PLATINUM, BillingCycle.YEARLY)
        assertEquals(3600.00, yearly.grossSubtotal, 0.001)
        assertEquals(540.00, yearly.cycleDiscountAmount, 0.001)
        assertEquals(3060.00, yearly.discountedSubtotal, 0.001)
        assertEquals(459.00, yearly.vatAmount, 0.001)
        assertEquals(3519.00, yearly.totalWithVat, 0.001)
    }

    @Test
    fun `payment methods include KNET only for KW with MyFatoorah`() {
        val kw = CountrySetting.kuwaitDefault().copy(paymentGateway = "myfatoorah")
        val kwMethods = SubscriptionCalculator.getSubscriptionPaymentMethodsForCountry(kw)
        assertTrue(kwMethods.any { it.id == SubscriptionPaymentMethod.KNET })

        val eg = CountrySetting(countryCode = "EG", currencyCode = "EGP", paymentGateway = "instapay")
        val egMethods = SubscriptionCalculator.getSubscriptionPaymentMethodsForCountry(eg)
        assertFalse(egMethods.any { it.id == SubscriptionPaymentMethod.KNET })

        val sa = CountrySetting(countryCode = "SA", currencyCode = "SAR", paymentGateway = "tap")
        val saMethods = SubscriptionCalculator.getSubscriptionPaymentMethodsForCountry(sa)
        assertFalse(saMethods.any { it.id == SubscriptionPaymentMethod.KNET })
    }

    @Test
    fun `upgrade and downgrade prorated settlement quotes compute accurately`() {
        val kw = CountrySetting.kuwaitDefault().copy(
            vatPercent = 0.0,
            planBronzePrice = 0.0,
            planSilverPrice = 10.0,
            planGoldPrice = 20.0,
            planPlatinumPrice = 30.0,
        )
        val nowMs = 1_750_000_000_000L
        val activeSub = TenantSubscriptionRow(
            id = "sub-1",
            tenantId = "t-1",
            ownerId = "u-1",
            planTier = PlanTierId.GOLD,
            status = "active",
            billingCycle = BillingCycle.MONTHLY,
            countryCode = "KW",
            currencyCode = "KWD",
            amount = 20.000,
            recognizedRevenue = 20.000,
            startsAtMs = nowMs - 15L * TenantSubscriptionRow.DAY_MS,
            endsAtMs = nowMs + 15L * TenantSubscriptionRow.DAY_MS,
        )

        val progress = SubscriptionCalculator.computeSubscriptionProgress(activeSub, decimals = 3, nowMs = nowMs)
        assertEquals(50, progress.percentRemaining)
        assertEquals(15, progress.daysRemaining)
        assertEquals(10.000, progress.remainingProratedValue, 0.001)

        val openCreditNote = FinancialDocumentRow(
            id = "cn-1",
            ownerId = "u-1",
            docNumber = "PLT-CN-2026-1001",
            docType = FinancialDocType.CREDIT_NOTE,
            amount = 2.500,
            accountScope = "platform_admin",
            status = "posted",
        )
        val upgradeQuote = SubscriptionCalculator.computeUpgradeQuote(
            country = kw,
            targetPlan = PlanTierId.PLATINUM,
            billingCycle = BillingCycle.MONTHLY,
            activeSub = activeSub,
            openPlatformNotes = listOf(openCreditNote),
            nowMs = nowMs,
        )
        assertEquals(30.000, upgradeQuote.grossWithVat, 0.001)
        assertEquals(10.000, upgradeQuote.proratedCurrentCredit, 0.001)
        assertEquals(2.500, upgradeQuote.ledgerNoteDeduction, 0.001)
        assertEquals(17.500, upgradeQuote.netPayable, 0.001)
        assertEquals(listOf("cn-1"), upgradeQuote.settledNoteIds)

        val downgradeToBronze = SubscriptionCalculator.computeDowngradeSettlementQuote(
            country = kw,
            activeSub = activeSub,
            targetPlan = PlanTierId.BRONZE,
            billingCycle = BillingCycle.YEARLY,
            nowMs = nowMs,
        )!!
        assertEquals(10.000, downgradeToBronze.remainingCurrentCredit, 0.001)
        assertEquals(0.000, downgradeToBronze.targetPlanCost, 0.001)
        assertEquals(10.000, downgradeToBronze.walletCreditAfterSettlement, 0.001)
        assertEquals(0.000, downgradeToBronze.netPayable, 0.001)
    }

    @Test
    fun `subscription repository creates request, recognizes revenue, and posts downgrade settlement`() = runBlocking {
        val upsertedTables = mutableListOf<String>()
        val upsertedPayloads = mutableListOf<Pair<String, Map<String, Any?>>>()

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
            ) = Response.success(emptyList<Map<String, Any?>>())

            override suspend fun createOrder(payload: Map<String, Any?>, authorization: String?) =
                Response.success(emptyList<Map<String, Any?>>())

            override suspend fun upsertRow(
                tableName: String,
                payload: Map<String, Any?>,
                authorization: String?,
                onConflict: String?,
            ): Response<List<Map<String, Any?>>> {
                upsertedTables += tableName
                upsertedPayloads += tableName to payload
                return Response.success(listOf(payload))
            }
        }

        val store = SubscriptionLocalStore()
        store.setWalletBalance("t-1", "owner-1", 5.000)

        val repo = SubscriptionRepository(
            credentialsProvider = { SupabaseCredentials("https://demo.supabase.co", "anon-key") },
            apiServiceFactory = { fakeApi },
            localStore = store,
        )
        val kw = CountrySetting.kuwaitDefault().copy(planGoldPrice = 20.0, planSilverPrice = 10.0)

        val reqRes = repo.createSubscriptionRequest(
            ownerId = "owner-1",
            tenantId = "t-1",
            businessName = "Mudeef Cafe",
            planTier = PlanTierId.GOLD,
            billingCycle = BillingCycle.MONTHLY,
            paymentMethod = SubscriptionPaymentMethod.KNET,
            paymentReference = "",
            amountDue = 20.0,
            vatAmount = 0.0,
            country = kw,
            userAccessToken = "jwt",
        )
        assertTrue(reqRes.isSuccess)
        val pendingSub = reqRes.getOrNull()!!
        assertEquals("pending_payment", pendingSub.status)
        assertEquals(0.0, pendingSub.recognizedRevenue, 0.001)
        assertTrue(pendingSub.paymentLinkUrl.contains("mudeef.me/pay/"))

        val recRes = repo.recognizeSubscriptionRevenue(
            sub = pendingSub,
            ownerId = "owner-1",
            tenantId = "t-1",
            businessName = "Mudeef Cafe",
            country = kw,
            paymentMethod = SubscriptionPaymentMethod.KNET,
            paymentReference = "KNET-8821",
            settledNoteIds = emptyList(),
            walletDeductionAmount = 5.0,
            userAccessToken = "jwt",
        )
        assertTrue(recRes.isSuccess)
        val activeSub = recRes.getOrNull()!!
        assertEquals("active", activeSub.status)
        assertEquals(15.0, activeSub.recognizedRevenue, 0.001)
        assertEquals(0.0, store.getWalletBalance("t-1", "owner-1"), 0.001)
        assertTrue(upsertedTables.containsAll(listOf("tenant_subscriptions", "tenant_settlements", "tenant_wallet_transactions", "tenants", "user_profiles", "tenant_financial_documents")))

        val downRes = repo.executePlanDowngradeWithDebitNote(
            activeSub = activeSub,
            targetPlan = PlanTierId.BRONZE,
            billingCycle = BillingCycle.YEARLY,
            ownerId = "owner-1",
            tenantId = "t-1",
            businessName = "Mudeef Cafe",
            country = kw,
            userAccessToken = "jwt",
        )
        assertTrue(downRes.isSuccess)
        val outcome = downRes.getOrNull()!!
        assertEquals(FinancialDocType.DEBIT_NOTE, outcome.debitNote.docType)
        assertNotNull(outcome.walletTransaction)
        assertEquals("pending_settlement", outcome.walletTransaction!!.status)
        assertTrue(outcome.quote.walletCreditAfterSettlement > 0.0)

        val billing = repo.loadProviderBillingState("owner-1", "t-1", kw, "jwt")
        assertTrue(billing.pendingWalletCredit > 0.0)
        assertTrue(billing.platformDocs.any { it.docType == FinancialDocType.DEBIT_NOTE })
    }

    @Test
    fun `onboarding renders two-section org and subscription flow and pending payment screen`() {
        val kw = CountrySetting.kuwaitDefault().copy(paymentGateway = "myfatoorah", planSilverPrice = 10.0)
        composeRule.setContent {
            MudeefTheme {
                ProviderOnboardingDialog(
                    activeCountry = kw,
                    availableCountries = listOf(kw),
                    preferArabic = false,
                    currentUser = UserSession(userId = "u1", email = "m@mudeef.kw", fullName = "Ali", accessToken = "tok"),
                    tenantState = TenantOnboardingUiState(),
                    onToggleLanguage = {},
                    onOpenInBrowser = {},
                    onSubmitOnboarding = {},
                    onRequireAuth = {},
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithTag("provider_section_entity").assertIsDisplayed()
        composeRule.onNodeWithTag("provider_section_subscription").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("provider_plan_card_silver").performScrollTo().performClick()
        composeRule.onNodeWithTag("provider_pay_method_knet").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("provider_submit_button").performScrollTo().assertTextContains("Register & Proceed to Payment", substring = true)
    }

    @Test
    fun `dashboard subscriptions tab displays countdown ring, wallet, modals, and setup editor`() {
        val kw = CountrySetting.kuwaitDefault().copy(planSilverPrice = 10.0, planGoldPrice = 20.0)
        val tenant = TenantRecord(
            id = "t-1",
            userId = "u-1",
            countryCode = "KW",
            businessType = BusinessType.RESTAURANT,
            businessName = "Mudeef Grill",
            planTier = PlanTierId.GOLD,
            isActive = false,
            status = "pending_payment",
        )
        val activeSub = TenantSubscriptionRow(
            id = "sub-active",
            tenantId = "t-1",
            ownerId = "u-1",
            planTier = PlanTierId.GOLD,
            status = "active",
            billingCycle = BillingCycle.MONTHLY,
            countryCode = "KW",
            currencyCode = "KWD",
            amount = 20.0,
            recognizedRevenue = 20.0,
            contractRef = "SUB-GRILL-101",
            startsAtMs = System.currentTimeMillis() - 10L * TenantSubscriptionRow.DAY_MS,
            endsAtMs = System.currentTimeMillis() + 20L * TenantSubscriptionRow.DAY_MS,
        )
        val pendingSub = TenantSubscriptionRow(
            id = "sub-pending",
            tenantId = "t-1",
            ownerId = "u-1",
            planTier = PlanTierId.PLATINUM,
            status = "pending_payment",
            billingCycle = BillingCycle.MONTHLY,
            countryCode = "KW",
            currencyCode = "KWD",
            amount = 30.0,
            contractRef = "SUB-GRILL-202",
        )
        val billingState = ProviderBillingState(
            subscriptions = listOf(pendingSub, activeSub),
            activeSub = activeSub,
            pendingSub = pendingSub,
            progress = SubscriptionCalculator.computeSubscriptionProgress(activeSub, 3),
            walletBalance = 12.500,
            pendingWalletCredit = 3.000,
            walletTransactions = listOf(
                TenantWalletTransaction(
                    id = "w-1",
                    ownerId = "u-1",
                    txType = "downgrade_settlement_credit",
                    amount = 3.000,
                    currencyCode = "KWD",
                    referenceNo = "PLT-DN-2026-1001",
                    notes = "Pending settlement",
                    status = "pending_settlement",
                ),
            ),
        )

        composeRule.setContent {
            MudeefTheme {
                ProviderDashboardDialog(
                    tenant = tenant,
                    activeCountry = kw,
                    preferArabic = false,
                    currentUser = UserSession(userId = "u-1", email = "m@mudeef.kw", accessToken = "tok"),
                    catalog = emptyList(),
                    tenantState = TenantOnboardingUiState(existingTenant = tenant),
                    dashboardState = ProviderDashboardUiState(billingState = billingState),
                    availableCountries = listOf(kw),
                    onToggleLanguage = {},
                    onOpenInBrowser = {},
                    onRefreshDashboard = {},
                    onTestPosConnection = { _, _, _, _ -> },
                    onSyncCatalog = {},
                    onAddProductOrOffer = {},
                    onToggleProductAvailability = { _, _ -> },
                    onUpdateOrderStatus = { _, _ -> },
                    onIssueInvoiceFromOrder = { _, _ -> },
                    onCreateFinancialDocument = { _, _ -> },
                    onClearLastCreatedDoc = {},
                    onSaveComplaintReturn = { _, _, _ -> },
                    onClearDashboardMessage = {},
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithTag("dashboard_status_badge").assertTextContains("Paused", substring = true)

        // Open Subscriptions tab
        composeRule.onNodeWithTag("dashboard_tab_subscriptions").performScrollTo().performClick()
        composeRule.onNodeWithTag("subscription_pending_alert_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("subscription_pay_pending_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("subscription_countdown_ring").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("subscription_wallet_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("wallet_ledger_toggle").performScrollTo().performClick()

        // Open History & Export modal and verify CSV / Print actions
        composeRule.onNodeWithTag("subscription_open_history_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("subscription_history_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("history_export_csv_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("history_print_pdf_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("history_filter_1m").performScrollTo().performClick()

        val csv = ThermalReceiptUtils.buildSubscriptionsCsvContent(billingState.subscriptions, kw, preferArabic = false)
        assertTrue(csv.contains("SUB-GRILL-101"))
        val html = ThermalReceiptUtils.buildSubscriptionsReportHtml(tenant, billingState.subscriptions, kw, preferArabic = false)
        assertTrue(html.contains("Mudeef Grill"))
    }
}
