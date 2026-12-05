package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.SubscriptionLocalStore
import com.example.data.model.ArchivedOrder
import com.example.data.model.BillingCycle
import com.example.data.model.CartItem
import com.example.data.model.CatalogFilter
import com.example.data.model.CatalogImportCandidate
import com.example.data.model.CatalogImportParseResult
import com.example.data.model.CatalogItem
import com.example.data.model.CatalogType
import com.example.data.model.ChatCategoryCard
import com.example.data.model.ChatMessage
import com.example.data.model.CountryResolution
import com.example.data.model.CountrySetting
import com.example.data.model.DeliveryAddress
import com.example.data.model.DuplicateResolution
import com.example.data.model.FinancialDocType
import com.example.data.model.FinancialDocumentDraft
import com.example.data.model.FinancialDocumentRow
import com.example.data.model.FinancialLineItem
import com.example.data.model.InstallmentCheckStatus
import com.example.data.model.InstallmentVerificationResult
import com.example.data.model.PaymentMethodOption
import com.example.data.model.PlanTierId
import com.example.data.model.PosConnectionTestResult
import com.example.data.model.ProviderBillingState
import com.example.data.model.SavedAddress
import com.example.data.model.SubscriptionCalculator
import com.example.data.model.SubscriptionPaymentMethod
import com.example.data.model.SyncOverview
import com.example.data.model.TenantComplaintReturn
import com.example.data.model.TenantOnboardingPayload
import com.example.data.model.TenantOrderRow
import com.example.data.model.TenantProductDraft
import com.example.data.model.TenantRecord
import com.example.data.model.TenantSubscriptionRow
import com.example.data.model.UserSession
import com.example.data.model.formatCurrencyAmount
import com.example.data.remote.AuthConfig
import com.example.data.remote.GeminiConfig
import com.example.data.remote.GoogleCredentialCancelledException
import com.example.data.remote.GoogleCredentialUnavailableException
import com.example.data.remote.GoogleSignInHelper
import com.example.data.remote.SupabaseConfig
import com.example.data.repository.AiRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.CartAddResult
import com.example.data.repository.MudeefRepository
import com.example.data.repository.MudeefSessionContext
import com.example.data.repository.MudeefToolExecutor
import com.example.data.repository.SmartChatReply
import com.example.data.repository.SubscriptionRepository
import com.example.data.repository.TenantDashboardRepository
import com.example.data.repository.TenantOnboardingRepository
import com.example.data.util.CatalogImportParser
import com.example.ui.util.CountryLocationHelper
import com.example.ui.util.VisualSearchHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.UUID

enum class MudeefTab {
    CHAT,
    EXPLORE,
}

enum class CartSheetTab {
    CART,
    ARCHIVE,
}

data class TenantOnboardingUiState(
    val existingTenant: TenantRecord? = null,
    val linkedTenants: List<TenantRecord> = emptyList(),
    val isLoadingTenant: Boolean = false,
    val isSavingTenant: Boolean = false,
    val isConfirmingSubscriptionPayment: Boolean = false,
    val isTestingPos: Boolean = false,
    val isInspectingPosCatalog: Boolean = false,
    val posTestResult: PosConnectionTestResult? = null,
    val posCatalogPreview: CatalogImportParseResult? = null,
    val pendingSubscriptionCheckout: TenantSubscriptionRow? = null,
    val saveError: String? = null,
    val saveSuccess: String? = null,
)

data class ProviderDashboardUiState(
    val isLoading: Boolean = false,
    val isSyncingCatalog: Boolean = false,
    val isInspectingPosCatalog: Boolean = false,
    val isPublishingCatalogBatch: Boolean = false,
    val isSavingItem: Boolean = false,
    val isSavingDoc: Boolean = false,
    val isSavingTenantSetup: Boolean = false,
    val isSubmittingSubscription: Boolean = false,
    val financialDocs: List<FinancialDocumentRow> = emptyList(),
    val financialsIsDemo: Boolean = false,
    val orders: List<TenantOrderRow> = emptyList(),
    val complaints: List<TenantComplaintReturn> = emptyList(),
    val complaintsIsDemo: Boolean = false,
    val localProducts: List<CatalogItem> = emptyList(),
    val groupDescriptions: Map<String, String> = emptyMap(),
    val livePosCatalogPreview: CatalogImportParseResult? = null,
    val lastCreatedDoc: FinancialDocumentRow? = null,
    val billingState: ProviderBillingState = ProviderBillingState(),
    val subscriptionNotice: Pair<Boolean, String>? = null,
    val actionMessage: String? = null,
)

internal enum class GoogleCredentialFallbackAction {
    SHOW_ERROR,
    LAUNCH_BROWSER,
}

internal fun resolveGoogleCredentialFailure(err: Throwable?): GoogleCredentialFallbackAction = when (err) {
    is GoogleCredentialUnavailableException -> if (err.noAccountsOnDevice) {
        GoogleCredentialFallbackAction.LAUNCH_BROWSER
    } else {
        GoogleCredentialFallbackAction.SHOW_ERROR
    }
    else -> GoogleCredentialFallbackAction.SHOW_ERROR
}

data class MudeefUiState(
    val selectedTab: MudeefTab = MudeefTab.CHAT,
    val catalog: List<CatalogItem> = emptyList(),
    val filteredCatalog: List<CatalogItem> = emptyList(),
    val chatMessages: List<ChatMessage> = emptyList(),
    val cartItems: List<CartItem> = emptyList(),
    val archivedOrders: List<ArchivedOrder> = emptyList(),
    val lastCompletedOrder: ArchivedOrder? = null,
    val syncOverview: SyncOverview = SyncOverview(),
    val activeFilter: CatalogFilter = CatalogFilter.ALL,
    val availableOnly: Boolean = false,
    val searchQuery: String = "",
    val isSending: Boolean = false,
    val isArabic: Boolean = Locale.getDefault().language == "ar",
    val isSpeechMuted: Boolean = false,
    val guestArea: String = "",
    val isCartSheetOpen: Boolean = false,
    val cartSheetTab: CartSheetTab = CartSheetTab.CART,
    val currentUser: UserSession? = null,
    val savedAddresses: List<SavedAddress> = emptyList(),
    val isAuthScreenOpen: Boolean = false,
    val isAccountSheetOpen: Boolean = false,
    val isVisualSearchSheetOpen: Boolean = false,
    val pendingCheckoutAfterAuth: Boolean = false,
    val authIsLoading: Boolean = false,
    val authError: String? = null,
    val authNotice: String? = null,
    val availableCountries: List<CountrySetting> = emptyList(),
    val countryResolution: CountryResolution = CountryResolution(),
    val isCountrySheetOpen: Boolean = false,
    val isDetectingCountry: Boolean = false,
    val isSupabaseConfigured: Boolean = SupabaseConfig.current().isConfigured,
    val isGeminiConfigured: Boolean = GeminiConfig.current().isConfigured,
    val cartDeliveryFee: Double = 0.0,
    val cartEtaMins: Int = 35,
    val installmentVerification: InstallmentVerificationResult = InstallmentVerificationResult(),
    val tenantOnboarding: TenantOnboardingUiState = TenantOnboardingUiState(),
    val providerDashboard: ProviderDashboardUiState = ProviderDashboardUiState(),
    val customerWalletBalance: Double = 0.0,
) {
    val activeCountry: CountrySetting get() = countryResolution.activeCountry
    val cartCount: Int get() = cartItems.sumOf { it.qty }
    val cartSubtotal: Double get() = cartItems.sumOf { it.lineTotal }
    val cartTotal: Double get() = cartSubtotal + cartDeliveryFee
    val cartCurrency: String get() = cartItems.firstOrNull()?.currency ?: activeCountry.currencyCode
}

class MudeefViewModel(
    private val repository: MudeefRepository,
    private val aiRepository: AiRepository,
    private val authRepository: AuthRepository,
    private val tenantRepository: TenantOnboardingRepository = TenantOnboardingRepository(),
    private val dashboardRepository: TenantDashboardRepository = TenantDashboardRepository(),
    private val subscriptionRepository: SubscriptionRepository = SubscriptionRepository(),
) : ViewModel() {

    private val sessionKey = "s_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
    private val selectedTab = MutableStateFlow(MudeefTab.CHAT)
    private val activeFilter = MutableStateFlow(CatalogFilter.ALL)
    private val availableOnly = MutableStateFlow(false)
    private val searchQuery = MutableStateFlow("")
    private val isSending = MutableStateFlow(false)
    private val isArabic = MutableStateFlow(Locale.getDefault().language == "ar")
    private val isSpeechMuted = MutableStateFlow(false)
    private val guestArea = MutableStateFlow("")
    private val deliveryAddress = MutableStateFlow<DeliveryAddress?>(null)
    private val isCartSheetOpen = MutableStateFlow(false)
    private val cartSheetTab = MutableStateFlow(CartSheetTab.CART)
    private val lastCompletedOrder = MutableStateFlow<ArchivedOrder?>(null)

    private val isAuthScreenOpen = MutableStateFlow(false)
    private val isAccountSheetOpen = MutableStateFlow(false)
    private val isVisualSearchSheetOpen = MutableStateFlow(false)
    private val pendingCheckoutAfterAuth = MutableStateFlow(false)
    private val detectedLocationInfo = MutableStateFlow<Triple<String?, String?, String>>(Triple(null, null, "default"))
    private val manualCountryCode = MutableStateFlow<String?>(null)
    private val isCountrySheetOpen = MutableStateFlow(false)
    private val isDetectingCountry = MutableStateFlow(false)
    private val installmentVerification = MutableStateFlow(InstallmentVerificationResult())
    private val tenantOnboardingState = MutableStateFlow(TenantOnboardingUiState())
    private val providerDashboardState = MutableStateFlow(ProviderDashboardUiState())
    private val customerWalletBalance = MutableStateFlow(0.0)
    private var lastHandledOAuthUri: String? = null
    private val catalogSyncMutex = Mutex()
    private var lastAutoSyncedTenantStamp: String? = null
    private var lastAutoSyncedAtMs: Long = 0L

    private val toolExecutor = object : MudeefToolExecutor {
        override suspend fun addToCart(item: CatalogItem, qty: Int): CartAddResult =
            repository.addToCart(item, qty).also {
                lastCompletedOrder.value = null
                installmentVerification.value = InstallmentVerificationResult()
            }

        override suspend fun clearCart() {
            repository.clearCart()
        }

        override suspend fun archiveCurrentCart(): Boolean =
            repository.archiveCurrentCart() != null

        override suspend fun submitOrder(
            area: String,
            address: String,
            paymentMethod: String,
            deliveryFee: Double,
        ): String? {
            val user = authRepository.currentUser.value ?: return null
            val saved = repository.submitOrSaveOrder(
                customerArea = area,
                customerAddress = address,
                paymentMethod = paymentMethod,
                deliveryFee = deliveryFee,
                customerName = user.displayName,
                customerPhone = user.phone,
                customerEmail = user.email,
                userId = user.userId,
                userAccessToken = user.accessToken,
            )
            if (saved != null) {
                lastCompletedOrder.value = saved
            }
            return saved?.status
        }

        override suspend fun cacheExternalItems(items: List<CatalogItem>) {
            repository.upsertExternalCatalogItems(items)
        }
    }

    init {
        repository.startRealtimeIfConfigured()
        viewModelScope.launch {
            var lastLoadedKey: String? = null
            authRepository.currentUser.collect { user ->
                if (user == null) {
                    lastLoadedKey = null
                    customerWalletBalance.value = 0.0
                    tenantOnboardingState.value = TenantOnboardingUiState()
                    providerDashboardState.value = ProviderDashboardUiState()
                } else {
                    customerWalletBalance.value = user.walletBalance
                    val key = "${user.userId}:${user.effectiveProfileId}:${user.role}:${user.email}"
                    if (key != lastLoadedKey) {
                        lastLoadedKey = key
                        loadExistingTenant()
                    }
                }
            }
        }
    }

    private data class ExploreParams(
        val tab: MudeefTab,
        val filter: CatalogFilter,
        val availableOnly: Boolean,
        val query: String,
    )

    private data class ChatSessionParams(
        val sending: Boolean,
        val arabic: Boolean,
        val speechMuted: Boolean,
        val area: String,
        val cartOpen: Boolean,
        val cartTab: CartSheetTab,
        val completedOrder: ArchivedOrder?,
        val installmentVerification: InstallmentVerificationResult,
    )

    private data class DataBundle(
        val catalog: List<CatalogItem>,
        val messages: List<ChatMessage>,
        val cart: List<CartItem>,
        val archived: List<ArchivedOrder>,
        val overview: SyncOverview,
    )

    private data class AuthUiFlags(
        val authOpen: Boolean,
        val accountOpen: Boolean,
        val visualSearchOpen: Boolean,
        val pendingCheckout: Boolean,
        val countryBundle: CountryBundle,
    )

    private data class CountryBundle(
        val tableRows: List<CountrySetting>,
        val resolution: CountryResolution,
        val sheetOpen: Boolean,
        val detecting: Boolean,
    )

    private data class AuthBundle(
        val user: UserSession?,
        val addresses: List<SavedAddress>,
        val loading: Boolean,
        val error: String?,
        val notice: String?,
        val tenantState: TenantOnboardingUiState,
        val dashboardState: ProviderDashboardUiState,
        val walletBalance: Double,
    )

    private val exploreParamsFlow = combine(
        selectedTab,
        activeFilter,
        availableOnly,
        searchQuery,
    ) { tab, filter, avail, query ->
        ExploreParams(tab, filter, avail, query)
    }

    private val chatSessionParamsFlow = combine(
        isSending,
        combine(isArabic, isSpeechMuted) { arabic, muted -> arabic to muted },
        combine(guestArea, installmentVerification) { area, inst -> area to inst },
        isCartSheetOpen,
        combine(cartSheetTab, lastCompletedOrder) { tab, completed -> tab to completed },
    ) { sending, langAndMute, areaAndInst, cartOpen, cartTabAndCompleted ->
        ChatSessionParams(
            sending = sending,
            arabic = langAndMute.first,
            speechMuted = langAndMute.second,
            area = areaAndInst.first,
            cartOpen = cartOpen,
            cartTab = cartTabAndCompleted.first,
            completedOrder = cartTabAndCompleted.second,
            installmentVerification = areaAndInst.second,
        )
    }

    private val dataBundleFlow = combine(
        repository.catalogFlow,
        repository.chatMessagesFlow,
        repository.cartItemsFlow,
        repository.archivedOrdersFlow,
        repository.syncOverview,
    ) { catalog, messages, cart, archived, overview ->
        DataBundle(catalog, messages, cart, archived, overview)
    }

    private val countryBundleFlow = combine(
        repository.countrySettingsFlow,
        detectedLocationInfo,
        manualCountryCode,
        isCountrySheetOpen,
        isDetectingCountry,
    ) { rows, detected, manualCode, sheetOpen, detecting ->
        val (detectedCode, detectedName, source) = detected
        val effectiveTarget = manualCode ?: detectedCode
        val effectiveSource = if (manualCode != null) "manual" else source
        val resolution = CountrySetting.resolveForCountry(
            detectedCountryCode = effectiveTarget,
            availableCountries = rows,
            detectedCountryName = if (manualCode != null) null else detectedName,
            locationSource = effectiveSource,
        )
        val selectable = buildList {
            val activeRows = rows.filter { it.isActive }
            if (activeRows.none { it.countryCode.equals("KW", ignoreCase = true) }) {
                add(CountrySetting.kuwaitDefault())
            }
            addAll(activeRows)
        }
        CountryBundle(
            tableRows = selectable,
            resolution = resolution,
            sheetOpen = sheetOpen,
            detecting = detecting,
        )
    }

    private val authUiFlagsFlow = combine(
        isAuthScreenOpen,
        isAccountSheetOpen,
        isVisualSearchSheetOpen,
        pendingCheckoutAfterAuth,
        countryBundleFlow,
    ) { authOpen, accountOpen, visualSearchOpen, pendingCheckout, countryBundle ->
        AuthUiFlags(authOpen, accountOpen, visualSearchOpen, pendingCheckout, countryBundle)
    }

    private val authBundleFlow = combine(
        combine(
            authRepository.currentUser,
            tenantOnboardingState,
            providerDashboardState,
            customerWalletBalance,
        ) { user, tenant, dashboard, walletBal ->
            Pair(Triple(user, tenant, dashboard), walletBal)
        },
        authRepository.savedAddresses,
        authRepository.isLoading,
        authRepository.authError,
        authRepository.authNotice,
    ) { userTenantDashWallet, addresses, loading, error, notice ->
        val (userTenantDash, walletBal) = userTenantDashWallet
        AuthBundle(
            userTenantDash.first,
            addresses,
            loading,
            error,
            notice,
            userTenantDash.second,
            userTenantDash.third,
            walletBal,
        )
    }

    val uiState: StateFlow<MudeefUiState> = combine(
        dataBundleFlow,
        exploreParamsFlow,
        chatSessionParamsFlow,
        authUiFlagsFlow,
        authBundleFlow,
    ) { data, params, session, authFlags, auth ->
        val q = params.query.trim().lowercase()
        val filtered = data.catalog.filter { item ->
            val matchesType = when (params.filter) {
                CatalogFilter.ALL -> true
                CatalogFilter.RESTAURANTS -> item.type == CatalogType.RESTAURANT
                CatalogFilter.MEALS -> item.type == CatalogType.MEAL
                CatalogFilter.SERVICES -> item.type == CatalogType.SERVICE || item.type == CatalogType.STORE || item.type == CatalogType.PRODUCT
            }
            val matchesAvail = item.isAvailable && (!params.availableOnly || item.isAvailable)
            val matchesQuery = if (q.isEmpty()) {
                true
            } else {
                item.name.lowercase().contains(q) ||
                    item.nameAr.lowercase().contains(q) ||
                    item.category.lowercase().contains(q) ||
                    item.description.lowercase().contains(q) ||
                    item.location.lowercase().contains(q) ||
                    item.parentName.lowercase().contains(q)
            }
            matchesType && matchesAvail && matchesQuery
        }

        val cartStoreId = data.cart.firstOrNull()?.storeId.orEmpty()
        val matchingStore = if (cartStoreId.isNotBlank()) {
            data.catalog.firstOrNull {
                it.id == "store:$cartStoreId" || it.storeId == cartStoreId
            }
        } else {
            null
        }
        val country = authFlags.countryBundle.resolution.activeCountry
        val resolvedDeliveryFee = if (data.cart.isEmpty()) {
            0.0
        } else {
            matchingStore?.deliveryFee ?: country.defaultDeliveryFee ?: 0.0
        }
        val resolvedEtaMins = matchingStore?.avgEtaMins ?: 35

        MudeefUiState(
            selectedTab = params.tab,
            catalog = data.catalog,
            filteredCatalog = filtered,
            chatMessages = data.messages,
            cartItems = data.cart,
            archivedOrders = data.archived,
            lastCompletedOrder = session.completedOrder,
            syncOverview = data.overview,
            activeFilter = params.filter,
            availableOnly = params.availableOnly,
            searchQuery = params.query,
            isSending = session.sending,
            isArabic = session.arabic,
            isSpeechMuted = session.speechMuted,
            guestArea = session.area,
            isCartSheetOpen = session.cartOpen,
            cartSheetTab = session.cartTab,
            currentUser = auth.user,
            savedAddresses = auth.addresses,
            isAuthScreenOpen = authFlags.authOpen,
            isAccountSheetOpen = authFlags.accountOpen,
            isVisualSearchSheetOpen = authFlags.visualSearchOpen,
            pendingCheckoutAfterAuth = authFlags.pendingCheckout,
            authIsLoading = auth.loading,
            authError = auth.error,
            authNotice = auth.notice,
            availableCountries = authFlags.countryBundle.tableRows,
            countryResolution = authFlags.countryBundle.resolution,
            isCountrySheetOpen = authFlags.countryBundle.sheetOpen,
            isDetectingCountry = authFlags.countryBundle.detecting,
            isSupabaseConfigured = SupabaseConfig.current().isConfigured,
            isGeminiConfigured = GeminiConfig.current().isConfigured,
            cartDeliveryFee = resolvedDeliveryFee,
            cartEtaMins = resolvedEtaMins,
            installmentVerification = session.installmentVerification,
            tenantOnboarding = auth.tenantState,
            providerDashboard = auth.dashboardState,
            customerWalletBalance = maxOf(auth.user?.walletBalance ?: 0.0, auth.walletBalance),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MudeefUiState(),
    )

    fun selectTab(tab: MudeefTab) {
        selectedTab.value = tab
    }

    fun openCatalogGroup(filter: CatalogFilter = CatalogFilter.ALL) {
        activeFilter.value = filter
        selectedTab.value = MudeefTab.EXPLORE
    }

    fun setFilter(filter: CatalogFilter) {
        activeFilter.value = filter
    }

    fun toggleAvailableOnly() {
        availableOnly.value = !availableOnly.value
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun toggleLanguage() {
        isArabic.value = !isArabic.value
    }

    fun toggleSpeechMute() {
        isSpeechMuted.value = !isSpeechMuted.value
    }

    fun openCartSheet(tab: CartSheetTab = CartSheetTab.CART) {
        cartSheetTab.value = tab
        isCartSheetOpen.value = true
    }

    fun closeCartSheet() {
        isCartSheetOpen.value = false
        lastCompletedOrder.value = null
        installmentVerification.value = InstallmentVerificationResult()
    }

    fun switchCartSheetTab(tab: CartSheetTab) {
        cartSheetTab.value = tab
    }

    fun dismissCompletedOrder() {
        lastCompletedOrder.value = null
    }

    fun openAccountOrAuth() {
        if (authRepository.currentUser.value != null) {
            isAccountSheetOpen.value = true
            loadExistingTenant()
        } else {
            pendingCheckoutAfterAuth.value = false
            authRepository.clearMessages()
            isAuthScreenOpen.value = true
        }
    }

    fun openAuthForCheckout() {
        isCartSheetOpen.value = false
        pendingCheckoutAfterAuth.value = true
        authRepository.clearMessages()
        isAuthScreenOpen.value = true
    }

    fun closeAuthScreen() {
        isAuthScreenOpen.value = false
        pendingCheckoutAfterAuth.value = false
        authRepository.clearMessages()
    }

    fun closeAccountSheet() {
        isAccountSheetOpen.value = false
    }

    fun openVisualSearchSheet() {
        isVisualSearchSheetOpen.value = true
    }

    fun closeVisualSearchSheet() {
        isVisualSearchSheetOpen.value = false
    }

    fun openCountrySheet() {
        isCountrySheetOpen.value = true
        viewModelScope.launch {
            repository.syncCountrySettings()
        }
    }

    fun closeCountrySheet() {
        isCountrySheetOpen.value = false
    }

    fun selectCountry(countryCode: String) {
        manualCountryCode.value = countryCode.trim().uppercase()
        installmentVerification.value = InstallmentVerificationResult()
    }

    fun detectCurrentCountry(context: Context, forceClearManualOverride: Boolean = false) {
        if (forceClearManualOverride) {
            manualCountryCode.value = null
        }
        installmentVerification.value = InstallmentVerificationResult()
        viewModelScope.launch {
            isDetectingCountry.value = true
            try {
                if (repository.countrySettingsFlow.value.isEmpty()) {
                    repository.syncCountrySettings()
                }
                val detected = CountryLocationHelper.detectCurrentCountry(context)
                detectedLocationInfo.value = Triple(
                    detected.countryCode,
                    detected.countryName,
                    detected.source,
                )
            } finally {
                isDetectingCountry.value = false
            }
        }
    }

    fun startNewChat() {
        selectedTab.value = MudeefTab.CHAT
        clearChat()
    }

    fun clearAuthMessages() {
        authRepository.clearMessages()
    }

    fun signInWithEmail(email: String, password: String) {
        val arabic = isArabic.value
        viewModelScope.launch {
            val ok = authRepository.signInWithEmail(email, password, arabic)
            if (ok) onAuthSucceeded()
        }
    }

    fun signUpWithEmail(fullName: String, phone: String, email: String, password: String) {
        val arabic = isArabic.value
        viewModelScope.launch {
            val ok = authRepository.signUpWithEmail(fullName, phone, email, password, arabic)
            if (ok) onAuthSucceeded()
        }
    }

    fun signInWithGoogle(activityContext: Context, forceBrowserFallback: Boolean = false) {
        val arabic = isArabic.value
        viewModelScope.launch {
            authRepository.clearMessages()
            lastHandledOAuthUri = null

            val googleConfig = AuthConfig.googleConfig()
            if (!forceBrowserFallback && googleConfig.isConfigured) {
                authRepository.setLoading(true)
                val credResult = GoogleSignInHelper.requestGoogleIdToken(
                    activityContext = activityContext,
                    webClientId = googleConfig.webClientId,
                )
                authRepository.setLoading(false)

                if (credResult.isSuccess) {
                    val res = credResult.getOrNull() ?: return@launch
                    val ok = authRepository.signInWithGoogleIdToken(
                        idToken = res.idToken,
                        rawNonce = res.rawNonce,
                        fallbackName = res.displayName,
                        preferArabic = arabic,
                    )
                    if (ok) onAuthSucceeded()
                    return@launch
                }

                val failure = credResult.exceptionOrNull()
                when (resolveGoogleCredentialFailure(failure)) {
                    GoogleCredentialFallbackAction.SHOW_ERROR -> {
                        val rawDetail = (failure as? GoogleCredentialCancelledException)?.detail
                            ?.takeIf { it.isNotBlank() }
                            ?: failure?.message?.takeIf { it.isNotBlank() && it != "Cancelled" }
                        val msg = if (arabic) {
                            buildString {
                                append("لم يكتمل الدخول المباشر بحساب جوجل بعد اختيار الحساب. تأكد من ربط SHA-1 للتطبيق في Google Cloud أو أكمل الدخول عبر المتصفح.")
                                if (!rawDetail.isNullOrBlank()) append("\n($rawDetail)")
                            }
                        } else {
                            buildString {
                                append("Direct Google Sign-In did not complete after selecting an account. Verify Android SHA-1 in Google Cloud or continue via Browser below.")
                                if (!rawDetail.isNullOrBlank()) append("\n($rawDetail)")
                            }
                        }
                        authRepository.reportError(msg)
                        return@launch
                    }
                    GoogleCredentialFallbackAction.LAUNCH_BROWSER -> {
                        // Only auto-fallback when the device has no native Google credentials / provider.
                    }
                }
            }

            authRepository.setLoading(true)
            val authUrl = authRepository.prepareGoogleOAuthUrl(arabic)
            authRepository.setLoading(false)
            if (authUrl == null) return@launch

            GoogleSignInHelper.launchOAuthBrowser(activityContext, authUrl)
                .onSuccess {
                    authRepository.reportNotice(
                        if (arabic) {
                            "تم فتح تسجيل الدخول بحساب جوجل في المتصفح — أكمل الدخول للعودة تلقائياً."
                        } else {
                            "Opened Google Sign-In in your browser — complete sign-in to return automatically."
                        },
                    )
                }
                .onFailure {
                    authRepository.reportError(
                        if (arabic) {
                            "تعذر فتح المتصفح لإتمام الدخول بحساب جوجل. تأكد من توفر متصفح على الجهاز أو سجل بالبريد الإلكتروني."
                        } else {
                            "Could not open a browser for Google Sign-In. Ensure a browser app is installed or use Email sign-in."
                        },
                    )
                }
        }
    }

    fun handleOAuthCallback(uriString: String) {
        if (!uriString.startsWith(AuthConfig.OAUTH_REDIRECT_URI)) return
        if (uriString == lastHandledOAuthUri) return
        lastHandledOAuthUri = uriString

        val arabic = isArabic.value
        viewModelScope.launch {
            val ok = authRepository.handleOAuthCallbackUri(uriString, arabic)
            if (ok) {
                onAuthSucceeded()
            } else {
                isAuthScreenOpen.value = true
            }
        }
    }

    private fun onAuthSucceeded() {
        isAuthScreenOpen.value = false
        if (pendingCheckoutAfterAuth.value) {
            pendingCheckoutAfterAuth.value = false
            cartSheetTab.value = CartSheetTab.CART
            isCartSheetOpen.value = true
        } else {
            isAccountSheetOpen.value = true
        }
        loadExistingTenant()
    }

    private fun mergeTenantIntoList(existingList: List<TenantRecord>, updated: TenantRecord): List<TenantRecord> {
        val updatedKey = updated.id.ifBlank { updated.posStoreId.ifBlank { updated.businessName.lowercase() } }
        var replaced = false
        val next = existingList.map { item ->
            val itemKey = item.id.ifBlank { item.posStoreId.ifBlank { item.businessName.lowercase() } }
            if (itemKey == updatedKey && updatedKey.isNotBlank()) {
                replaced = true
                updated
            } else {
                item
            }
        }
        return if (replaced) next else listOf(updated) + next
    }

    fun selectLinkedTenant(tenant: TenantRecord) {
        tenantOnboardingState.value = tenantOnboardingState.value.copy(existingTenant = tenant)
        loadProviderDashboard(tenant)
    }

    fun openOrderArchiveFromAccount() {
        isAccountSheetOpen.value = false
        lastCompletedOrder.value = null
        cartSheetTab.value = CartSheetTab.ARCHIVE
        isCartSheetOpen.value = true
    }

    fun loadExistingTenant() {
        val user = authRepository.currentUser.value ?: run {
            tenantOnboardingState.value = TenantOnboardingUiState()
            providerDashboardState.value = ProviderDashboardUiState()
            return
        }
        val arabic = isArabic.value
        viewModelScope.launch {
            tenantOnboardingState.value = tenantOnboardingState.value.copy(
                isLoadingTenant = true,
                saveError = null,
            )
            val linkedList = tenantRepository.fetchLinkedTenants(
                userId = user.userId,
                userAccessToken = user.accessToken,
                ownerProfileId = user.effectiveProfileId,
                userEmail = user.email,
                preferArabic = arabic,
            )
            val currentSelectedId = tenantOnboardingState.value.existingTenant?.let {
                it.id.ifBlank { it.posStoreId }
            }.orEmpty()
            val selectedTenant = linkedList.firstOrNull {
                currentSelectedId.isNotBlank() && (it.id == currentSelectedId || it.posStoreId == currentSelectedId)
            } ?: linkedList.firstOrNull()

            tenantOnboardingState.value = tenantOnboardingState.value.copy(
                existingTenant = selectedTenant,
                linkedTenants = linkedList,
                isLoadingTenant = false,
            )
            if (selectedTenant != null) {
                loadProviderDashboard(selectedTenant)
            } else {
                providerDashboardState.value = ProviderDashboardUiState()
            }
        }
        viewModelScope.launch {
            repository.syncUserOrderHistory(
                userId = user.userId,
                profileId = user.effectiveProfileId,
                userEmail = user.email,
                userAccessToken = user.accessToken,
                preferArabic = arabic,
            )
            if (user.walletBalance > 0.0) {
                customerWalletBalance.value = user.walletBalance
            } else {
                val remoteBal = repository.fetchCustomerWalletBalance(
                    userId = user.userId,
                    profileId = user.effectiveProfileId,
                    phone = user.phone,
                    userAccessToken = user.accessToken,
                )
                if (remoteBal != null) {
                    customerWalletBalance.value = remoteBal
                }
            }
        }
    }

    private var lastLoadedDashboardTenantKey: String? = null

    private fun shouldPullPosUrl(tenant: TenantRecord?): Boolean {
        val endpointUrl = tenant?.posEndpointUrl?.trim().orEmpty()
        if (endpointUrl.isBlank()) return false
        val isDefaultPlaceholderUrl = endpointUrl.contains("your-pos.com", ignoreCase = true) ||
            endpointUrl.contains("your-store.com", ignoreCase = true) ||
            endpointUrl.contains("api.foodics.dev", ignoreCase = true) ||
            endpointUrl.contains("connect.squareup.com", ignoreCase = true) ||
            endpointUrl.contains("api.lightspeedapp.com", ignoreCase = true) ||
            endpointUrl.contains("api.odoo.com", ignoreCase = true) ||
            endpointUrl.contains("shopify.com/admin", ignoreCase = true)
        return (endpointUrl.startsWith("http://", ignoreCase = true) ||
            endpointUrl.startsWith("https://", ignoreCase = true)) &&
            !isDefaultPlaceholderUrl
    }

    fun loadProviderDashboard(
        tenantOverride: TenantRecord? = null,
        autoSyncCatalog: Boolean = true,
    ) {
        val tenant = tenantOverride ?: tenantOnboardingState.value.existingTenant ?: return
        val user = authRepository.currentUser.value
        val activeCountry = uiState.value.availableCountries.firstOrNull {
            it.countryCode.equals(tenant.countryCode, ignoreCase = true)
        } ?: uiState.value.activeCountry
        val currency = activeCountry.currencyCode
        val ownerId = tenant.userId.ifBlank { user?.effectiveProfileId ?: user?.userId.orEmpty() }
        val tenantKey = tenant.id.ifBlank { tenant.posStoreId.ifBlank { tenant.businessName.lowercase() } }
        val switchedStore = lastLoadedDashboardTenantKey != null && lastLoadedDashboardTenantKey != tenantKey
        lastLoadedDashboardTenantKey = tenantKey

        if (switchedStore) {
            lastAutoSyncedTenantStamp = null
            lastAutoSyncedAtMs = 0L
            tenantOnboardingState.value = tenantOnboardingState.value.copy(
                posTestResult = null,
                posCatalogPreview = null,
            )
            providerDashboardState.value = providerDashboardState.value.copy(
                localProducts = emptyList(),
                groupDescriptions = emptyMap(),
                livePosCatalogPreview = null,
            )
        }

        viewModelScope.launch {
            providerDashboardState.value = providerDashboardState.value.copy(isLoading = true)
            val snap = dashboardRepository.loadDashboardSnapshot(tenant, user, currency)
            val billing = subscriptionRepository.loadProviderBillingState(
                ownerId = ownerId,
                tenantId = tenant.id,
                country = activeCountry,
                userAccessToken = user?.accessToken,
            )
            val remoteCatalog = dashboardRepository.fetchMerchantCatalogItems(tenant, user)
            if (remoteCatalog.items.isNotEmpty()) {
                repository.upsertExternalCatalogItems(remoteCatalog.items)
            }
            val mergedLocalProducts = if (remoteCatalog.items.isNotEmpty()) {
                CatalogImportParser.deduplicateCatalogItems(
                    remoteCatalog.items + providerDashboardState.value.localProducts,
                )
            } else {
                CatalogImportParser.deduplicateCatalogItems(providerDashboardState.value.localProducts)
            }

            val syncedTenant = tenant.copy(
                planTier = billing.activeSub?.planTier ?: tenant.planTier,
                walletBalance = billing.walletBalance.takeIf { it > 0.0 } ?: tenant.walletBalance,
                isActive = if (billing.activeSub != null) true else tenant.isActive,
            )
            if (syncedTenant != tenantOnboardingState.value.existingTenant) {
                tenantOnboardingState.value = tenantOnboardingState.value.copy(
                    existingTenant = syncedTenant,
                    linkedTenants = mergeTenantIntoList(tenantOnboardingState.value.linkedTenants, syncedTenant),
                )
            }
            providerDashboardState.value = providerDashboardState.value.copy(
                isLoading = false,
                financialDocs = snap.financialDocs,
                financialsIsDemo = snap.financialsIsDemo,
                orders = snap.orders,
                complaints = snap.complaints,
                complaintsIsDemo = snap.complaintsIsDemo,
                localProducts = mergedLocalProducts,
                groupDescriptions = (providerDashboardState.value.groupDescriptions + remoteCatalog.groupDescriptions),
                billingState = billing,
            )

            val syncStamp = "$tenantKey|${syncedTenant.posEndpointUrl.trim()}|${syncedTenant.posStoreId.trim()}"
            val recentlySynced = syncStamp == lastAutoSyncedTenantStamp &&
                (System.currentTimeMillis() - lastAutoSyncedAtMs) < 10_000L
            if (autoSyncCatalog && shouldPullPosUrl(syncedTenant) && !recentlySynced && !catalogSyncMutex.isLocked) {
                performProviderCatalogSync(
                    tenant = syncedTenant,
                    showActionMessage = false,
                )
            }
        }
    }

    fun refreshProviderBilling() {
        val tenant = tenantOnboardingState.value.existingTenant ?: return
        val user = authRepository.currentUser.value
        val activeCountry = uiState.value.availableCountries.firstOrNull {
            it.countryCode.equals(tenant.countryCode, ignoreCase = true)
        } ?: uiState.value.activeCountry
        val ownerId = tenant.userId.ifBlank { user?.effectiveProfileId ?: user?.userId.orEmpty() }
        viewModelScope.launch {
            val billing = subscriptionRepository.loadProviderBillingState(
                ownerId = ownerId,
                tenantId = tenant.id,
                country = activeCountry,
                userAccessToken = user?.accessToken,
            )
            providerDashboardState.value = providerDashboardState.value.copy(billingState = billing)
        }
    }

    fun syncProviderCatalog() {
        val tenant = tenantOnboardingState.value.existingTenant
        viewModelScope.launch {
            performProviderCatalogSync(
                tenant = tenant,
                showActionMessage = true,
            )
        }
    }

    private suspend fun performProviderCatalogSync(
        tenant: TenantRecord?,
        showActionMessage: Boolean,
    ) = catalogSyncMutex.withLock {
        val arabic = isArabic.value
        val user = authRepository.currentUser.value
        providerDashboardState.value = providerDashboardState.value.copy(
            isSyncingCatalog = true,
            actionMessage = if (showActionMessage) null else providerDashboardState.value.actionMessage,
        )
        try {
            val res = repository.syncFromSupabase()
            if (tenant != null) {
                val remoteCatalog = dashboardRepository.fetchMerchantCatalogItems(tenant, user)
                if (remoteCatalog.items.isNotEmpty()) {
                    repository.upsertExternalCatalogItems(remoteCatalog.items)
                    providerDashboardState.value = providerDashboardState.value.copy(
                        localProducts = CatalogImportParser.deduplicateCatalogItems(
                            remoteCatalog.items + providerDashboardState.value.localProducts,
                        ),
                        groupDescriptions = providerDashboardState.value.groupDescriptions + remoteCatalog.groupDescriptions,
                    )
                }
            }

            val endpointUrl = tenant?.posEndpointUrl?.trim().orEmpty()
            val shouldPull = shouldPullPosUrl(tenant)

            var finalActionMessage: String? = null
            if (shouldPull && tenant != null) {
                val existingItems = currentMerchantCatalogItems(tenant)
                val (testRes, parseRes) = tenantRepository.inspectPosLibraryCatalog(
                    provider = tenant.posProvider,
                    baseUrl = endpointUrl,
                    branchId = tenant.posStoreId,
                    apiKey = null,
                    existingItems = existingItems,
                    duplicateResolution = DuplicateResolution.UPDATE_EXISTING,
                    preferArabic = arabic,
                )
                tenantOnboardingState.value = tenantOnboardingState.value.copy(
                    posTestResult = testRes,
                    posCatalogPreview = parseRes,
                )
                if (parseRes.candidates.isNotEmpty()) {
                    val publishCandidates = parseRes.candidates.map { cand ->
                        if (cand.duplicateWithinBatch) cand else cand.copy(selected = true)
                    }
                    val batchSummary = dashboardRepository.upsertMerchantItemsBatch(
                        tenant = tenant,
                        candidates = publishCandidates,
                        duplicateResolution = DuplicateResolution.UPDATE_EXISTING,
                        user = user,
                        existingItems = existingItems,
                        preferArabic = arabic,
                    )
                    val deduplicatedPublished = CatalogImportParser.deduplicateCatalogItems(batchSummary.publishedItems)
                    if (deduplicatedPublished.isNotEmpty()) {
                        repository.upsertExternalCatalogItems(deduplicatedPublished)
                    }
                    val nextLocal = CatalogImportParser.deduplicateCatalogItems(
                        deduplicatedPublished + providerDashboardState.value.localProducts,
                    )
                    val syncedOffers = deduplicatedPublished.count { it.hasDiscount }
                    val syncedCategories = maxOf(
                        deduplicatedPublished.mapNotNull {
                            it.category.trim().takeIf { c -> c.isNotBlank() }?.lowercase()
                        }.distinct().size,
                        parseRes.groupDescriptions.size,
                    )
                    providerDashboardState.value = providerDashboardState.value.copy(
                        localProducts = nextLocal,
                        groupDescriptions = providerDashboardState.value.groupDescriptions + parseRes.groupDescriptions,
                        livePosCatalogPreview = parseRes,
                    )
                    finalActionMessage = if (arabic) {
                        "تمت مزامنة رابط المكتبة ✓ · ${deduplicatedPublished.size} صنف ($syncedOffers عرض، $syncedCategories تصنيف)"
                    } else {
                        "Library URL synced ✓ · ${deduplicatedPublished.size} items ($syncedOffers offers, $syncedCategories categories)"
                    }
                } else {
                    providerDashboardState.value = providerDashboardState.value.copy(
                        groupDescriptions = providerDashboardState.value.groupDescriptions + parseRes.groupDescriptions,
                        livePosCatalogPreview = parseRes,
                    )
                    finalActionMessage = testRes.message
                }
            }

            if (tenant != null) {
                val tKey = tenant.id.ifBlank { tenant.posStoreId.ifBlank { tenant.businessName.lowercase() } }
                lastAutoSyncedTenantStamp = "$tKey|${tenant.posEndpointUrl.trim()}|${tenant.posStoreId.trim()}"
                lastAutoSyncedAtMs = System.currentTimeMillis()
            }

            if (finalActionMessage == null) {
                finalActionMessage = if (res.isSuccess) {
                    val currentItems = currentMerchantCatalogItems(tenant)
                    val currentCount = currentItems.size
                    val offerCount = currentItems.count { it.hasDiscount }
                    if (arabic) {
                        "تمت مزامنة المنتجات والعروض والبيانات الحية ✓ ($currentCount صنف · $offerCount عرض)"
                    } else {
                        "Products, offers & catalog synced ✓ ($currentCount items · $offerCount offers)"
                    }
                } else {
                    if (arabic) "تعذر إتمام المزامنة حالياً" else "Unable to complete sync right now"
                }
            }

            providerDashboardState.value = providerDashboardState.value.copy(
                isSyncingCatalog = false,
                actionMessage = if (showActionMessage) finalActionMessage else providerDashboardState.value.actionMessage,
            )
        } finally {
            if (providerDashboardState.value.isSyncingCatalog) {
                providerDashboardState.value = providerDashboardState.value.copy(isSyncingCatalog = false)
            }
        }
    }

    fun createFinancialDocument(draft: FinancialDocumentDraft, autoPrintPrompt: Boolean) {
        val user = authRepository.currentUser.value
        val tenant = tenantOnboardingState.value.existingTenant
        val ownerId = user?.userId?.ifBlank { tenant?.userId.orEmpty() } ?: tenant?.userId.orEmpty()
        viewModelScope.launch {
            providerDashboardState.value = providerDashboardState.value.copy(isSavingDoc = true)
            val currentDocs = providerDashboardState.value.financialDocs
            val created = dashboardRepository.createFinancialDocument(
                ownerId = ownerId.ifBlank { "local-owner" },
                draft = draft,
                existingCount = currentDocs.size,
                userAccessToken = user?.accessToken,
            )
            providerDashboardState.value = providerDashboardState.value.copy(
                isSavingDoc = false,
                financialDocs = listOf(created) + currentDocs,
                lastCreatedDoc = if (autoPrintPrompt) created else null,
            )
        }
    }

    fun clearLastCreatedFinancialDoc() {
        if (providerDashboardState.value.lastCreatedDoc != null) {
            providerDashboardState.value = providerDashboardState.value.copy(lastCreatedDoc = null)
        }
    }

    fun createInvoiceFromOrder(order: TenantOrderRow, autoPrintPrompt: Boolean) {
        val tenant = tenantOnboardingState.value.existingTenant ?: return
        val arabic = isArabic.value
        val draft = FinancialDocumentDraft(
            docType = FinancialDocType.INVOICE,
            relatedDocNumber = order.trackingNumber,
            countryCode = tenant.countryCode,
            currencyCode = order.currencyCode.ifBlank { uiState.value.activeCountry.currencyCode },
            customerName = order.customerName,
            customerEmail = order.customerEmail,
            customerPhone = order.customerPhone,
            paymentMethod = order.paymentMethod,
            items = listOf(
                FinancialLineItem(
                    name = order.itemsSummary.ifBlank {
                        if (arabic) "طلب #${order.trackingNumber}" else "Order #${order.trackingNumber}"
                    },
                    qty = 1,
                    unitPrice = order.totalAmount,
                    total = order.totalAmount,
                ),
            ),
            reason = if (arabic) "فاتورة من لوحة المبيعات #${order.trackingNumber}" else "Invoice from Sales #${order.trackingNumber}",
        )
        createFinancialDocument(draft, autoPrintPrompt)
    }

    fun updateTenantOrderStatus(orderId: String, newStatus: String) {
        val user = authRepository.currentUser.value
        val arabic = isArabic.value
        viewModelScope.launch {
            providerDashboardState.value = providerDashboardState.value.copy(
                orders = providerDashboardState.value.orders.map { o ->
                    if (o.id == orderId) o.copy(status = newStatus) else o
                },
            )
            val ok = dashboardRepository.updateOrderStatus(orderId, newStatus, user)
            providerDashboardState.value = providerDashboardState.value.copy(
                actionMessage = if (ok) {
                    if (arabic) "تم تحديث حالة الطلب إلى $newStatus ✓" else "Order status updated to $newStatus ✓"
                } else {
                    if (arabic) "تم التحديث محلياً" else "Updated in active session"
                },
            )
        }
    }

    private fun currentMerchantCatalogItems(tenant: TenantRecord?): List<CatalogItem> {
        val localItems = providerDashboardState.value.localProducts
        val localIds = localItems.map { it.id }.toSet()
        val merged = (localItems + uiState.value.catalog).distinctBy { it.id }
        val filtered = if (tenant == null) {
            merged.filter { it.type != CatalogType.RESTAURANT && it.type != CatalogType.STORE }
        } else {
            val storeScope = tenant.posStoreId.ifBlank { tenant.id }
            merged.filter { item ->
                item.type != CatalogType.RESTAURANT &&
                    item.type != CatalogType.STORE &&
                    (
                        item.id in localIds ||
                            (storeScope.isNotBlank() && item.storeId == storeScope) ||
                            (tenant.businessName.isNotBlank() && item.parentName.contains(tenant.businessName, ignoreCase = true))
                        )
            }
        }
        return CatalogImportParser.deduplicateCatalogItems(filtered)
    }

    fun addMerchantProductOrOffer(draft: TenantProductDraft) {
        val tenant = tenantOnboardingState.value.existingTenant ?: return
        val user = authRepository.currentUser.value
        val arabic = isArabic.value
        val existingItems = currentMerchantCatalogItems(tenant)
        viewModelScope.launch {
            providerDashboardState.value = providerDashboardState.value.copy(isSavingItem = true)
            val res = dashboardRepository.upsertMerchantItem(
                tenant = tenant,
                draft = draft,
                user = user,
                existingItems = existingItems,
                preferArabic = arabic,
            )
            res.onSuccess { savedItem ->
                val wasExisting = existingItems.any { it.id == savedItem.id }
                repository.upsertExternalCatalogItems(listOf(savedItem))
                val nextLocal = CatalogImportParser.deduplicateCatalogItems(
                    listOf(savedItem) + providerDashboardState.value.localProducts,
                )
                providerDashboardState.value = providerDashboardState.value.copy(
                    isSavingItem = false,
                    localProducts = nextLocal,
                    actionMessage = when {
                        !savedItem.isAvailable -> if (arabic) {
                            "تم حفظ (${savedItem.displayName(true)}) بحالة موقوف/نفد المخزون (مخفي عن العملاء) ✓"
                        } else {
                            "Saved (${savedItem.displayName(false)}) as Paused / Out of stock ✓"
                        }
                        wasExisting -> if (arabic) {
                            "تم تحديث الصنف الموجود (${savedItem.displayName(true)}) بدون تكرار ✓"
                        } else {
                            "Updated existing item (${savedItem.displayName(false)}) without duplication ✓"
                        }
                        else -> if (arabic) {
                            "تمت إضافة (${savedItem.displayName(true)}) إلى المنتجات والعروض ✓"
                        } else {
                            "Added (${savedItem.displayName(false)}) to products & offers ✓"
                        }
                    },
                )
            }.onFailure {
                providerDashboardState.value = providerDashboardState.value.copy(isSavingItem = false)
            }
        }
    }

    fun publishImportedCatalogItems(
        candidates: List<CatalogImportCandidate>,
        duplicateResolution: DuplicateResolution,
    ) {
        val tenant = tenantOnboardingState.value.existingTenant ?: return
        val user = authRepository.currentUser.value
        val arabic = isArabic.value
        val existingItems = currentMerchantCatalogItems(tenant)
        viewModelScope.launch {
            providerDashboardState.value = providerDashboardState.value.copy(isPublishingCatalogBatch = true)
            val summary = dashboardRepository.upsertMerchantItemsBatch(
                tenant = tenant,
                candidates = candidates,
                duplicateResolution = duplicateResolution,
                user = user,
                existingItems = existingItems,
                preferArabic = arabic,
            )
            if (summary.publishedItems.isNotEmpty()) {
                repository.upsertExternalCatalogItems(summary.publishedItems)
            }
            val nextLocal = CatalogImportParser.deduplicateCatalogItems(
                summary.publishedItems + providerDashboardState.value.localProducts,
            )
            val disabledNote = if (summary.disabledOutOfStockCount > 0) {
                if (arabic) " · إيقاف ${summary.disabledOutOfStockCount} لنفاد المخزون" else " · ${summary.disabledOutOfStockCount} paused (0 stock)"
            } else {
                ""
            }
            providerDashboardState.value = providerDashboardState.value.copy(
                isPublishingCatalogBatch = false,
                localProducts = nextLocal,
                livePosCatalogPreview = null,
                actionMessage = if (arabic) {
                    "تم استيراد الكتالوج ✓ · جديد: ${summary.addedCount} · محدّث: ${summary.updatedCount} · متخطى (مكرر): ${summary.skippedDuplicateCount}$disabledNote"
                } else {
                    "Catalog imported ✓ · Added: ${summary.addedCount} · Updated: ${summary.updatedCount} · Skipped: ${summary.skippedDuplicateCount}$disabledNote"
                },
            )
        }
    }

    fun toggleMerchantProductAvailability(item: CatalogItem, isAvailable: Boolean) {
        val user = authRepository.currentUser.value
        val arabic = isArabic.value
        viewModelScope.launch {
            val remoteOk = dashboardRepository.toggleMerchantItemAvailability(item, isAvailable, user)
            val updated = item.copy(
                isAvailable = isAvailable,
                stockLabel = if (!isAvailable && item.stockLabel.isBlank()) {
                    if (arabic) "موقوف" else "Paused"
                } else {
                    item.stockLabel
                },
                updatedAt = System.currentTimeMillis(),
            )
            repository.upsertExternalCatalogItems(listOf(updated))
            val nextLocal = listOf(updated) + providerDashboardState.value.localProducts.filterNot { it.id == item.id }
            providerDashboardState.value = providerDashboardState.value.copy(
                localProducts = nextLocal,
                actionMessage = if (isAvailable) {
                    if (arabic) "تم تفعيل «${item.displayName(true)}» وإتاحته للعملاء ✓" else "Enabled \"${item.displayName(false)}\" for customers ✓"
                } else {
                    val syncSuffix = if (!remoteOk && user != null) {
                        if (arabic) " (محلياً)" else " (local)"
                    } else ""
                    if (arabic) {
                        "تم إيقاف «${item.displayName(true)}» وإخفاؤه عن العملاء ✓$syncSuffix"
                    } else {
                        "Paused \"${item.displayName(false)}\" and hidden from customers ✓$syncSuffix"
                    }
                },
            )
        }
    }

    fun saveComplaintReturn(
        ticket: TenantComplaintReturn,
        alsoIssueCreditNote: Boolean,
        autoPrintPrompt: Boolean,
    ) {
        val user = authRepository.currentUser.value
        val tenant = tenantOnboardingState.value.existingTenant
        val ownerId = user?.userId?.ifBlank { tenant?.userId.orEmpty() } ?: tenant?.userId.orEmpty()
        val arabic = isArabic.value
        viewModelScope.launch {
            val saved = dashboardRepository.upsertComplaintReturn(
                ownerId = ownerId.ifBlank { "local-owner" },
                ticket = ticket,
                userAccessToken = user?.accessToken,
            )
            val existingList = providerDashboardState.value.complaints
            val updatedList = if (existingList.any { it.id == saved.id || it.ticketNumber == saved.ticketNumber }) {
                existingList.map { if (it.id == saved.id || it.ticketNumber == saved.ticketNumber) saved else it }
            } else {
                listOf(saved) + existingList
            }
            providerDashboardState.value = providerDashboardState.value.copy(
                complaints = updatedList,
                actionMessage = if (arabic) {
                    "تم حفظ التذكرة (${saved.ticketNumber}) بنجاح ✓"
                } else {
                    "Ticket (${saved.ticketNumber}) updated ✓"
                },
            )
            if (alsoIssueCreditNote && saved.refundAmount > 0.0) {
                val draft = FinancialDocumentDraft(
                    docType = FinancialDocType.CREDIT_NOTE,
                    relatedDocNumber = saved.relatedDocNumber.ifBlank { saved.ticketNumber },
                    countryCode = tenant?.countryCode ?: uiState.value.activeCountry.countryCode,
                    currencyCode = saved.currencyCode.ifBlank { uiState.value.activeCountry.currencyCode },
                    customerName = saved.customerName.ifBlank { if (arabic) "عميل مسترجع" else "Refund Customer" },
                    customerEmail = saved.customerEmail,
                    customerPhone = saved.customerPhone,
                    paymentMethod = if ((tenant?.countryCode ?: "").equals("EG", true)) "InstaPay" else "KNET",
                    items = listOf(
                        FinancialLineItem(
                            name = saved.reason.ifBlank {
                                if (arabic) "استرجاع تذكرة ${saved.ticketNumber}" else "Refund ${saved.ticketNumber}"
                            },
                            qty = 1,
                            unitPrice = saved.refundAmount,
                            total = saved.refundAmount,
                        ),
                    ),
                    reason = saved.reason.ifBlank { saved.resolutionNotes },
                )
                createFinancialDocument(draft, autoPrintPrompt)
            }
        }
    }

    fun clearProviderDashboardMessage() {
        if (providerDashboardState.value.actionMessage != null) {
            providerDashboardState.value = providerDashboardState.value.copy(actionMessage = null)
        }
    }

    fun testPosConnection(
        provider: String,
        endpointUrl: String,
        branchId: String,
        apiKey: String,
    ) {
        val arabic = isArabic.value
        tenantOnboardingState.value = tenantOnboardingState.value.copy(
            isTestingPos = true,
            posTestResult = null,
        )
        viewModelScope.launch {
            val res = tenantRepository.testPosConnection(
                provider = provider,
                baseUrl = endpointUrl,
                branchId = branchId,
                apiKey = apiKey.takeIf { it.isNotBlank() },
                preferArabic = arabic,
            )
            tenantOnboardingState.value = tenantOnboardingState.value.copy(
                isTestingPos = false,
                posTestResult = res,
            )
        }
    }

    fun inspectPosLibraryCatalog(
        provider: String,
        endpointUrl: String,
        branchId: String,
        apiKey: String,
        duplicateResolution: DuplicateResolution = DuplicateResolution.SKIP,
    ) {
        val arabic = isArabic.value
        val existingItems = currentMerchantCatalogItems(tenantOnboardingState.value.existingTenant)
        tenantOnboardingState.value = tenantOnboardingState.value.copy(
            isTestingPos = true,
            isInspectingPosCatalog = true,
            posTestResult = null,
            posCatalogPreview = null,
        )
        providerDashboardState.value = providerDashboardState.value.copy(
            isInspectingPosCatalog = true,
            livePosCatalogPreview = null,
        )
        viewModelScope.launch {
            val (testRes, parsedPreview) = tenantRepository.inspectPosLibraryCatalog(
                provider = provider,
                baseUrl = endpointUrl,
                branchId = branchId,
                apiKey = apiKey.takeIf { it.isNotBlank() },
                existingItems = existingItems,
                duplicateResolution = duplicateResolution,
                preferArabic = arabic,
            )
            tenantOnboardingState.value = tenantOnboardingState.value.copy(
                isTestingPos = false,
                isInspectingPosCatalog = false,
                posTestResult = testRes,
                posCatalogPreview = parsedPreview,
            )
            providerDashboardState.value = providerDashboardState.value.copy(
                isInspectingPosCatalog = false,
                livePosCatalogPreview = parsedPreview,
            )
        }
    }

    fun clearPosTestResult() {
        if (tenantOnboardingState.value.posTestResult != null ||
            tenantOnboardingState.value.posCatalogPreview != null ||
            providerDashboardState.value.livePosCatalogPreview != null
        ) {
            tenantOnboardingState.value = tenantOnboardingState.value.copy(
                posTestResult = null,
                posCatalogPreview = null,
            )
            providerDashboardState.value = providerDashboardState.value.copy(
                livePosCatalogPreview = null,
            )
        }
    }

    fun submitTenantOnboarding(payload: TenantOnboardingPayload) {
        val user = authRepository.currentUser.value
        val arabic = isArabic.value
        val existing = tenantOnboardingState.value.existingTenant
        val selectedCountry = uiState.value.availableCountries.firstOrNull {
            it.countryCode.equals(payload.countryCode, ignoreCase = true)
        } ?: uiState.value.activeCountry
        val quote = SubscriptionCalculator.computeBillingCycleQuote(
            country = selectedCountry,
            planTier = payload.planTier,
            cycle = payload.billingCycle,
        )
        val isEditingAlreadyActive = existing != null &&
            existing.isActive &&
            existing.planTier == payload.planTier
        val isFreeImmediate = quote.totalWithVat <= 0.0 || isEditingAlreadyActive

        tenantOnboardingState.value = tenantOnboardingState.value.copy(
            isSavingTenant = true,
            saveError = null,
            saveSuccess = null,
        )
        viewModelScope.launch {
            val result = tenantRepository.submitTenantOnboarding(
                payload = payload.copy(activateImmediately = isFreeImmediate),
                user = user,
                preferArabic = arabic,
            )
            result.onSuccess { saved ->
                if (isEditingAlreadyActive) {
                    tenantOnboardingState.value = tenantOnboardingState.value.copy(
                        existingTenant = saved,
                        linkedTenants = mergeTenantIntoList(tenantOnboardingState.value.linkedTenants, saved),
                        isSavingTenant = false,
                        pendingSubscriptionCheckout = null,
                        saveError = null,
                        saveSuccess = if (arabic) {
                            "تم تحديث ملف المنشأة (${saved.businessName}) والانتقال إلى لوحة التحكم ✓"
                        } else {
                            "Establishment (${saved.businessName}) updated — dashboard ready ✓"
                        },
                    )
                    loadProviderDashboard(saved)
                } else {
                    val ownerId = saved.userId.ifBlank { user?.effectiveProfileId ?: user?.userId.orEmpty() }
                    val subRes = subscriptionRepository.createSubscriptionRequest(
                        ownerId = ownerId,
                        tenantId = saved.id,
                        businessName = saved.businessName,
                        planTier = payload.planTier,
                        billingCycle = payload.billingCycle,
                        paymentMethod = payload.paymentMethod,
                        paymentReference = payload.paymentReference,
                        amountDue = quote.totalWithVat,
                        vatAmount = quote.vatAmount,
                        country = selectedCountry,
                        actionType = "initial",
                        userAccessToken = user?.accessToken,
                    )
                    val createdSub = subRes.getOrNull()
                    if (isFreeImmediate) {
                        val activatedSaved = saved.copy(isActive = true, status = "active", paymentVerified = true)
                        tenantOnboardingState.value = tenantOnboardingState.value.copy(
                            existingTenant = activatedSaved,
                            linkedTenants = mergeTenantIntoList(tenantOnboardingState.value.linkedTenants, activatedSaved),
                            isSavingTenant = false,
                            pendingSubscriptionCheckout = null,
                            saveError = null,
                            saveSuccess = if (arabic) {
                                "تم حفظ وتفعيل منشأة (${saved.businessName}) بالباقة المجانية والانتقال إلى لوحة التحكم ✓"
                            } else {
                                "Establishment (${saved.businessName}) activated — dashboard ready ✓"
                            },
                        )
                        loadProviderDashboard(activatedSaved)
                    } else {
                        val pendingSaved = saved.copy(isActive = false, status = "pending_payment", paymentVerified = false)
                        tenantOnboardingState.value = tenantOnboardingState.value.copy(
                            existingTenant = pendingSaved,
                            linkedTenants = mergeTenantIntoList(tenantOnboardingState.value.linkedTenants, pendingSaved),
                            isSavingTenant = false,
                            pendingSubscriptionCheckout = createdSub,
                            saveError = null,
                            saveSuccess = null,
                        )
                        loadProviderDashboard(pendingSaved)
                    }
                }
            }.onFailure { err ->
                tenantOnboardingState.value = tenantOnboardingState.value.copy(
                    isSavingTenant = false,
                    saveError = err.message ?: if (arabic) {
                        "تعذر حفظ بيانات المنشأة."
                    } else {
                        "Unable to save tenant setup."
                    },
                )
            }
        }
    }

    fun confirmPendingSubscriptionPayment(
        paymentMethod: SubscriptionPaymentMethod? = null,
        paymentReference: String = "",
        settledNoteIds: List<String> = emptyList(),
        walletDeductionAmount: Double = 0.0,
        openDashboardOnComplete: Boolean = true,
    ) {
        val user = authRepository.currentUser.value
        val arabic = isArabic.value
        val tenant = tenantOnboardingState.value.existingTenant
        val pendingSub = tenantOnboardingState.value.pendingSubscriptionCheckout
            ?: providerDashboardState.value.billingState.pendingSub
            ?: return
        val country = uiState.value.availableCountries.firstOrNull {
            it.countryCode.equals(pendingSub.countryCode, ignoreCase = true)
        } ?: uiState.value.activeCountry
        val ownerId = tenant?.userId?.ifBlank { user?.effectiveProfileId.orEmpty() }
            ?: user?.effectiveProfileId.orEmpty()
        val resolvedMethod = paymentMethod ?: SubscriptionPaymentMethod.fromCode(pendingSub.paymentMethod)

        tenantOnboardingState.value = tenantOnboardingState.value.copy(
            isConfirmingSubscriptionPayment = true,
            saveError = null,
        )
        providerDashboardState.value = providerDashboardState.value.copy(isSubmittingSubscription = true)

        viewModelScope.launch {
            val res = subscriptionRepository.recognizeSubscriptionRevenue(
                sub = pendingSub,
                ownerId = ownerId,
                tenantId = tenant?.id.orEmpty(),
                businessName = tenant?.businessName.orEmpty(),
                country = country,
                paymentMethod = resolvedMethod,
                paymentReference = paymentReference.ifBlank { "MF-${System.currentTimeMillis().toString().takeLast(6)}" },
                settledNoteIds = settledNoteIds,
                walletDeductionAmount = walletDeductionAmount,
                userAccessToken = user?.accessToken,
            )
            res.onSuccess { activated ->
                val updatedTenant = tenant?.copy(
                    planTier = activated.planTier,
                    isActive = true,
                    status = "active",
                    paymentVerified = true,
                )
                tenantOnboardingState.value = tenantOnboardingState.value.copy(
                    existingTenant = updatedTenant,
                    linkedTenants = if (updatedTenant != null) {
                        mergeTenantIntoList(tenantOnboardingState.value.linkedTenants, updatedTenant)
                    } else {
                        tenantOnboardingState.value.linkedTenants
                    },
                    isConfirmingSubscriptionPayment = false,
                    pendingSubscriptionCheckout = null,
                    saveSuccess = if (openDashboardOnComplete) {
                        if (arabic) {
                            "تم تأكيد السداد وتفعيل باقة (${activated.planTier.labelAr}) وإصدار الفاتورة ✓"
                        } else {
                            "Payment verified — (${activated.planTier.labelEn}) activated ✓"
                        }
                    } else {
                        null
                    },
                )
                providerDashboardState.value = providerDashboardState.value.copy(
                    isSubmittingSubscription = false,
                    subscriptionNotice = true to if (arabic) {
                        "تم سداد الاشتراك وتفعيل الباقة (${activated.planTier.labelAr}) وإثبات الفاتورة ✓"
                    } else {
                        "Payment recognized and ${activated.planTier.labelEn} activated ✓"
                    },
                )
                if (updatedTenant != null) loadProviderDashboard(updatedTenant)
            }.onFailure { err ->
                val msg = err.message ?: if (arabic) "تعذر إثبات السداد حالياً." else "Unable to verify payment."
                tenantOnboardingState.value = tenantOnboardingState.value.copy(
                    isConfirmingSubscriptionPayment = false,
                    saveError = msg,
                )
                providerDashboardState.value = providerDashboardState.value.copy(
                    isSubmittingSubscription = false,
                    subscriptionNotice = false to msg,
                )
            }
        }
    }

    fun saveDashboardTenantSetup(payload: TenantOnboardingPayload) {
        val user = authRepository.currentUser.value
        val arabic = isArabic.value
        val existing = tenantOnboardingState.value.existingTenant
        providerDashboardState.value = providerDashboardState.value.copy(isSavingTenantSetup = true)
        viewModelScope.launch {
            val res = tenantRepository.submitTenantOnboarding(
                payload = payload.copy(
                    planTier = existing?.planTier ?: payload.planTier,
                    activateImmediately = existing?.isActive ?: true,
                ),
                user = user,
                preferArabic = arabic,
            )
            res.onSuccess { saved ->
                tenantOnboardingState.value = tenantOnboardingState.value.copy(
                    existingTenant = saved,
                    linkedTenants = mergeTenantIntoList(tenantOnboardingState.value.linkedTenants, saved),
                )
                providerDashboardState.value = providerDashboardState.value.copy(
                    isSavingTenantSetup = false,
                    actionMessage = if (arabic) {
                        "تم حفظ إعدادات المنشأة والربط بنجاح ✓"
                    } else {
                        "Establishment, POS & AI settings saved ✓"
                    },
                )
                loadProviderDashboard(saved, autoSyncCatalog = true)
            }.onFailure { err ->
                providerDashboardState.value = providerDashboardState.value.copy(
                    isSavingTenantSetup = false,
                    actionMessage = err.message ?: if (arabic) "تعذر حفظ الإعدادات." else "Unable to save settings.",
                )
            }
        }
    }

    fun submitSubscriptionUpgrade(
        targetPlan: PlanTierId,
        billingCycle: BillingCycle,
        paymentMethod: SubscriptionPaymentMethod,
        paymentReference: String,
        applyWalletBalance: Boolean,
    ) {
        val user = authRepository.currentUser.value
        val tenant = tenantOnboardingState.value.existingTenant ?: return
        val arabic = isArabic.value
        val billing = providerDashboardState.value.billingState
        val country = uiState.value.availableCountries.firstOrNull {
            it.countryCode.equals(tenant.countryCode, ignoreCase = true)
        } ?: uiState.value.activeCountry
        val ownerId = tenant.userId.ifBlank { user?.effectiveProfileId ?: user?.userId.orEmpty() }
        val quote = SubscriptionCalculator.computeUpgradeQuote(
            country = country,
            targetPlan = targetPlan,
            billingCycle = billingCycle,
            activeSub = billing.activeSub,
            openPlatformNotes = billing.openPlatformNotes,
        )
        val walletApplied = if (applyWalletBalance && billing.walletBalance > 0.0) {
            SubscriptionCalculator.roundDecimals(
                minOf(billing.walletBalance, quote.netPayable),
                quote.decimals,
            )
        } else {
            0.0
        }
        val finalAmount = SubscriptionCalculator.roundDecimals(
            maxOf(0.0, quote.netPayable - walletApplied),
            quote.decimals,
        )

        providerDashboardState.value = providerDashboardState.value.copy(
            isSubmittingSubscription = true,
            subscriptionNotice = null,
        )
        viewModelScope.launch {
            val reqRes = subscriptionRepository.createSubscriptionRequest(
                ownerId = ownerId,
                tenantId = tenant.id,
                businessName = tenant.businessName,
                planTier = targetPlan,
                billingCycle = billingCycle,
                paymentMethod = paymentMethod,
                paymentReference = paymentReference.trim(),
                amountDue = finalAmount + walletApplied,
                vatAmount = quote.vatAmount,
                country = country,
                actionType = "upgrade",
                notes = "Upgrade from ${tenant.planTier.code} to ${targetPlan.code}",
                userAccessToken = user?.accessToken,
            )
            reqRes.onSuccess { createdSub ->
                val canInstantActivate = finalAmount <= 0.0 || paymentMethod.isInstantOnline
                if (canInstantActivate) {
                    subscriptionRepository.recognizeSubscriptionRevenue(
                        sub = createdSub,
                        ownerId = ownerId,
                        tenantId = tenant.id,
                        businessName = tenant.businessName,
                        country = country,
                        paymentMethod = paymentMethod,
                        paymentReference = paymentReference.ifBlank { "MF-UPG-${System.currentTimeMillis().toString().takeLast(6)}" },
                        settledNoteIds = quote.settledNoteIds,
                        walletDeductionAmount = walletApplied,
                        userAccessToken = user?.accessToken,
                    )
                    val updatedTenant = tenant.copy(
                        planTier = targetPlan,
                        isActive = true,
                        status = "active",
                        walletBalance = maxOf(0.0, billing.walletBalance - walletApplied),
                        paymentVerified = true,
                    )
                    tenantOnboardingState.value = tenantOnboardingState.value.copy(
                        existingTenant = updatedTenant,
                        linkedTenants = mergeTenantIntoList(tenantOnboardingState.value.linkedTenants, updatedTenant),
                    )
                    providerDashboardState.value = providerDashboardState.value.copy(
                        isSubmittingSubscription = false,
                        subscriptionNotice = true to if (arabic) {
                            "تمت الترقية إلى (${targetPlan.labelAr}) وتسوية المتبقي وإصدار الفاتورة بنجاح ✓"
                        } else {
                            "Upgraded to ${targetPlan.labelEn} and posted settlement invoice ✓"
                        },
                    )
                    loadProviderDashboard(updatedTenant)
                } else {
                    providerDashboardState.value = providerDashboardState.value.copy(
                        isSubmittingSubscription = false,
                        subscriptionNotice = true to if (arabic) {
                            "تم تسجيل طلب الترقية بانتظار تأكيد الإيراد من الإدارة (تحويل بنكي / كاش)."
                        } else {
                            "Upgrade request logged as Pending Payment awaiting verification."
                        },
                    )
                    refreshProviderBilling()
                }
            }.onFailure { err ->
                providerDashboardState.value = providerDashboardState.value.copy(
                    isSubmittingSubscription = false,
                    subscriptionNotice = false to (err.message ?: if (arabic) "تعذر تنفيذ الترقية." else "Upgrade failed."),
                )
            }
        }
    }

    fun submitSubscriptionDowngrade(
        targetPlan: PlanTierId,
        billingCycle: BillingCycle,
    ) {
        val user = authRepository.currentUser.value
        val tenant = tenantOnboardingState.value.existingTenant ?: return
        val activeSub = providerDashboardState.value.billingState.activeSub ?: return
        val arabic = isArabic.value
        val country = uiState.value.availableCountries.firstOrNull {
            it.countryCode.equals(tenant.countryCode, ignoreCase = true)
        } ?: uiState.value.activeCountry
        val ownerId = tenant.userId.ifBlank { user?.effectiveProfileId ?: user?.userId.orEmpty() }

        providerDashboardState.value = providerDashboardState.value.copy(
            isSubmittingSubscription = true,
            subscriptionNotice = null,
        )
        viewModelScope.launch {
            val res = subscriptionRepository.executePlanDowngradeWithDebitNote(
                activeSub = activeSub,
                targetPlan = targetPlan,
                billingCycle = billingCycle,
                ownerId = ownerId,
                tenantId = tenant.id,
                businessName = tenant.businessName,
                country = country,
                userAccessToken = user?.accessToken,
            )
            res.onSuccess { outcome ->
                val updatedTenant = if (outcome.quote.netPayable <= 0.0) {
                    tenant.copy(planTier = targetPlan, isActive = true)
                } else {
                    tenant
                }
                tenantOnboardingState.value = tenantOnboardingState.value.copy(
                    existingTenant = updatedTenant,
                    linkedTenants = mergeTenantIntoList(tenantOnboardingState.value.linkedTenants, updatedTenant),
                )
                val formattedCredit = formatCurrencyAmount(
                    outcome.quote.walletCreditAfterSettlement,
                    outcome.quote.decimals,
                    outcome.quote.currencyCode,
                )
                providerDashboardState.value = providerDashboardState.value.copy(
                    isSubmittingSubscription = false,
                    subscriptionNotice = true to if (outcome.quote.walletCreditAfterSettlement > 0.0) {
                        if (arabic) {
                            "تم تخفيض الباقة إلى (${targetPlan.labelAr}) وإصدار إشعار مدين بقيمة $formattedCredit، وسيُحوّل الرصيد لمحفظة المنشأة بعد اعتماد التسوية."
                        } else {
                            "Downgraded to ${targetPlan.labelEn} with Debit Note for $formattedCredit pending wallet settlement."
                        }
                    } else {
                        if (arabic) {
                            "تم تخفيض الباقة إلى (${targetPlan.labelAr}) وتسوية الفترة المتبقية بنجاح ✓"
                        } else {
                            "Downgraded to ${targetPlan.labelEn} and settled remaining period ✓"
                        }
                    },
                )
                loadProviderDashboard(updatedTenant)
            }.onFailure { err ->
                providerDashboardState.value = providerDashboardState.value.copy(
                    isSubmittingSubscription = false,
                    subscriptionNotice = false to (err.message ?: if (arabic) "فشل تنفيذ تخفيض الباقة." else "Downgrade failed."),
                )
            }
        }
    }

    fun clearSubscriptionNotice() {
        if (providerDashboardState.value.subscriptionNotice != null) {
            providerDashboardState.value = providerDashboardState.value.copy(subscriptionNotice = null)
        }
    }

    fun dismissPendingCheckoutToDashboard() {
        tenantOnboardingState.value = tenantOnboardingState.value.copy(pendingSubscriptionCheckout = null)
    }

    fun clearTenantMessages() {
        tenantOnboardingState.value = tenantOnboardingState.value.copy(
            saveError = null,
            saveSuccess = null,
            posTestResult = null,
        )
    }

    fun openAuthForEstablishment() {
        isAccountSheetOpen.value = false
        pendingCheckoutAfterAuth.value = false
        authRepository.clearMessages()
        isAuthScreenOpen.value = true
    }

    fun updateContactInfo(
        fullName: String,
        phone: String,
        walletPhone: String? = null,
    ) {
        viewModelScope.launch {
            authRepository.updateContactInfo(fullName, phone, walletPhone)
        }
    }

    fun addSavedAddress(
        label: String,
        area: String,
        block: String,
        street: String,
        house: String,
        phone: String,
    ) {
        viewModelScope.launch {
            authRepository.addSavedAddress(label, area, block, street, house, phone, makeDefault = true)
        }
    }

    fun selectSavedAddress(addressId: String) {
        viewModelScope.launch {
            authRepository.selectDefaultAddress(addressId)
        }
    }

    fun deleteSavedAddress(addressId: String) {
        viewModelScope.launch {
            authRepository.deleteSavedAddress(addressId)
        }
    }

    fun signOut(context: Context) {
        viewModelScope.launch {
            isAccountSheetOpen.value = false
            tenantOnboardingState.value = TenantOnboardingUiState()
            providerDashboardState.value = ProviderDashboardUiState()
            authRepository.signOut()
            GoogleSignInHelper.clearCredentials(context)
        }
    }

    fun refreshCatalog() {
        viewModelScope.launch {
            repository.syncFromSupabase()
        }
    }

    fun browseCategory(category: ChatCategoryCard) {
        val arabic = isArabic.value
        val catLabel = category.displayName(arabic)
        val searchHint = if (arabic) category.queryAr else category.queryEn
        val query = if (category.childCount == 0 && searchHint.isNotBlank()) {
            if (arabic) {
                "ابحث لي عن منتجات \"$catLabel\" ($searchHint) (category_id: ${category.id}, store_id: ${category.storeId})"
            } else {
                "Search \"$catLabel\" items ($searchHint) (category_id: ${category.id}, store_id: ${category.storeId})"
            }
        } else {
            if (arabic) {
                "اعرض لي أقسام أو منتجات تصنيف \"$catLabel\" (category_id: ${category.id}, store_id: ${category.storeId})"
            } else {
                "Browse subcategories or items in \"$catLabel\" (category_id: ${category.id}, store_id: ${category.storeId})"
            }
        }
        sendChatMessage(query)
    }

    fun sendChatMessage(rawQuery: String) {
        val cleanQuery = rawQuery.trim()
        if (cleanQuery.isEmpty() || isSending.value) return

        when (cleanQuery) {
            "🛒 فتح السلة والأرشيف", "🛒 Open Cart & Archive", "🛒 مراجعة السلة", "🛒 Review Cart" -> {
                openCartSheet(CartSheetTab.CART)
                return
            }
            "📦 عرض الأرشيف", "📦 Order Archive" -> {
                openCartSheet(CartSheetTab.ARCHIVE)
                return
            }
            "🗑️ مسح السلة", "🗑️ Clear cart" -> {
                clearCart(postChatNotice = true)
                return
            }
        }

        val hasArabic = cleanQuery.any { it in '\u0600'..'\u06FF' }
        val arabicMode = if (uiState.value.chatMessages.isEmpty()) {
            hasArabic.also { isArabic.value = it }
        } else {
            hasArabic || isArabic.value
        }

        viewModelScope.launch {
            isSending.value = true
            try {
                val previousHistory = repository.getChatHistorySnapshot()
                repository.saveUserMessage(cleanQuery)

                val creds = SupabaseConfig.current()
                var liveCatalog = repository.getCatalogSnapshot()
                if (creds.isConfigured && liveCatalog.isEmpty()) {
                    repository.syncFromSupabase()
                    liveCatalog = repository.getCatalogSnapshot()
                }
                val liveCategories = repository.getCategoriesSnapshot()
                val sessionContext = buildSessionContext(
                    liveCatalog = liveCatalog,
                    arabicMode = arabicMode,
                )

                val reply = aiRepository.generateCatalogReply(
                    userQuery = cleanQuery,
                    catalog = liveCatalog,
                    categories = liveCategories,
                    credentials = creds,
                    sessionContext = sessionContext,
                    history = previousHistory,
                    toolExecutor = toolExecutor,
                    lastSyncError = repository.syncOverview.value.statusMessage,
                )
                handleReplyOutcome(reply)
            } finally {
                isSending.value = false
            }
        }
    }

    fun searchByImageUri(context: Context, uri: Uri) {
        if (isSending.value) return
        val arabicMode = isArabic.value
        selectedTab.value = MudeefTab.CHAT
        viewModelScope.launch {
            isSending.value = true
            try {
                val previousHistory = repository.getChatHistorySnapshot()
                repository.saveUserMessage(
                    if (arabicMode) "📷 بحث بالصورة / باركود / QR" else "📷 Barcode / QR / Image search",
                )
                val jpegBytes = VisualSearchHelper.compressUriToJpeg(context, uri)
                if (jpegBytes == null || jpegBytes.isEmpty()) {
                    repository.saveAssistantMessage(
                        text = if (arabicMode) {
                            "تعذر قراءة الصورة المختارة. جرّب صورة أخرى."
                        } else {
                            "Could not read the selected image. Please try another photo."
                        },
                        matchedItems = emptyList(),
                        isAiPlaceholder = true,
                    )
                    return@launch
                }

                val creds = SupabaseConfig.current()
                var liveCatalog = repository.getCatalogSnapshot()
                if (creds.isConfigured && liveCatalog.isEmpty()) {
                    repository.syncFromSupabase()
                    liveCatalog = repository.getCatalogSnapshot()
                }
                val liveCategories = repository.getCategoriesSnapshot()
                val sessionContext = buildSessionContext(
                    liveCatalog = liveCatalog,
                    arabicMode = arabicMode,
                )

                val reply = aiRepository.searchByImage(
                    imageBytes = jpegBytes,
                    mimeType = "image/jpeg",
                    catalog = liveCatalog,
                    categories = liveCategories,
                    credentials = creds,
                    sessionContext = sessionContext,
                    history = previousHistory,
                    toolExecutor = toolExecutor,
                )
                handleReplyOutcome(reply)
            } finally {
                isSending.value = false
            }
        }
    }

    private suspend fun buildSessionContext(
        liveCatalog: List<CatalogItem>,
        arabicMode: Boolean,
    ): MudeefSessionContext {
        val currentCart = repository.getCartSnapshot()
        val archivedOrders = uiState.value.archivedOrders
        val activeCountry = uiState.value.activeCountry
        return MudeefSessionContext(
            sessionKey = sessionKey,
            countryCode = activeCountry.countryCode,
            countrySetting = activeCountry,
            lang = if (arabicMode) "ar" else "en",
            guestArea = guestArea.value.takeIf { it.isNotBlank() },
            deliveryAddress = deliveryAddress.value,
            checkoutStep = if (currentCart.isEmpty()) "browsing" else "cart_ready",
            cartItems = currentCart,
            archivedOrders = archivedOrders,
            currentUser = authRepository.currentUser.value,
            savedAddresses = authRepository.savedAddresses.value,
        )
    }

    private suspend fun handleReplyOutcome(reply: SmartChatReply) {
        reply.updatedLang?.let { isArabic.value = (it == "ar") }
        reply.updatedGuestArea?.let { guestArea.value = it }
        reply.updatedAddress?.let { deliveryAddress.value = it }

        repository.saveAssistantMessage(
            text = reply.text,
            matchedItems = reply.matchedItems,
            categories = reply.categories,
            quickReplies = reply.quickReplies,
            isAiPlaceholder = reply.isPlaceholderResponse,
        )
        if (reply.openAuthRequested && authRepository.currentUser.value == null) {
            openAuthForCheckout()
        } else if (reply.openCartRequested) {
            openCartSheet(CartSheetTab.CART)
        }
    }

    fun selectItemToCart(item: CatalogItem, openCartImmediately: Boolean = true) {
        if (isSending.value) return
        val arabic = isArabic.value
        val decimals = uiState.value.activeCountry.currencyDecimals
        viewModelScope.launch {
            lastCompletedOrder.value = null
            val result = repository.addToCart(item)
            val displayName = item.displayName(arabic)
            val skuText = item.externalSku.takeIf { it.isNotBlank() }?.let {
                if (arabic) " (رقم الصنف: $it)" else " (SKU: $it)"
            }.orEmpty()
            val currency = result.addedItem.currency
            val priceFormatted = formatCurrencyAmount(result.addedItem.unitPrice, decimals, currency)
            val subtotalFormatted = formatCurrencyAmount(result.subtotal, decimals, currency)

            repository.saveUserMessage(
                if (arabic) "اخترت: $displayName$skuText" else "Selected: $displayName$skuText",
            )
            val replacedNote = if (result.replacedPreviousStore) {
                if (arabic) {
                    "\n(ملاحظة: تم تفريغ أصناف المتجر السابق لتبدأ طلباً جديداً من هذا المتجر.)"
                } else {
                    "\n(Note: Previous store items were cleared for this new order.)"
                }
            } else {
                ""
            }
            val agentText = if (arabic) {
                "تمت إضافة \"$displayName\"$skuText بسعر $priceFormatted إلى السلة بنجاح! 🛒$replacedNote\n\nمجموع السلة الحالي: $subtotalFormatted (${result.itemCount} صنف)."
            } else {
                "Added \"$displayName\"$skuText for $priceFormatted to your cart! 🛒$replacedNote\n\nCurrent subtotal: $subtotalFormatted (${result.itemCount} items)."
            }
            val replies = if (arabic) {
                listOf("🛒 فتح السلة والأرشيف", "📦 عرض الأرشيف", "🗑️ مسح السلة")
            } else {
                listOf("🛒 Open Cart & Archive", "📦 Order Archive", "🗑️ Clear cart")
            }
            repository.saveAssistantMessage(
                text = agentText,
                matchedItems = emptyList(),
                quickReplies = replies,
                isAiPlaceholder = false,
            )
            if (openCartImmediately) {
                cartSheetTab.value = CartSheetTab.CART
                isCartSheetOpen.value = true
            }
        }
    }

    fun updateCartQuantity(itemId: String, delta: Int) {
        viewModelScope.launch {
            installmentVerification.value = InstallmentVerificationResult()
            repository.updateCartQuantity(itemId, delta)
        }
    }

    fun removeCartItem(itemId: String) {
        viewModelScope.launch {
            installmentVerification.value = InstallmentVerificationResult()
            repository.removeCartItem(itemId)
        }
    }

    fun clearCart(postChatNotice: Boolean = false) {
        val arabic = isArabic.value
        viewModelScope.launch {
            lastCompletedOrder.value = null
            installmentVerification.value = InstallmentVerificationResult()
            repository.clearCart()
            if (postChatNotice) {
                repository.saveAssistantMessage(
                    text = if (arabic) {
                        "تم مسح السلة بنجاح. يمكنك البدء بطلب جديد الآن! 🛒"
                    } else {
                        "Cart cleared. You can start a new order now! 🛒"
                    },
                    matchedItems = emptyList(),
                    quickReplies = if (arabic) {
                        listOf("📦 عرض الأرشيف", "🍕 أبي أطلب وجبة")
                    } else {
                        listOf("📦 Order Archive", "🍕 Order food")
                    },
                    isAiPlaceholder = false,
                )
            }
        }
    }

    fun archiveCurrentCart() {
        val arabic = isArabic.value
        viewModelScope.launch {
            lastCompletedOrder.value = null
            installmentVerification.value = InstallmentVerificationResult()
            val archived = repository.archiveCurrentCart()
            if (archived != null) {
                cartSheetTab.value = CartSheetTab.ARCHIVE
                repository.saveAssistantMessage(
                    text = if (arabic) {
                        "تم نقل السلة الحالية إلى الأرشيف وتفريغ السلة لطلب جديد. 📦"
                    } else {
                        "Current cart archived and cleared for a new order. 📦"
                    },
                    matchedItems = emptyList(),
                    quickReplies = if (arabic) {
                        listOf("📦 عرض الأرشيف", "🍕 أبي أطلب وجبة")
                    } else {
                        listOf("📦 Order Archive", "🍕 Order food")
                    },
                    isAiPlaceholder = false,
                )
            }
        }
    }

    fun verifyInstallmentAccount(phone: String, providerId: String) {
        val snapshot = uiState.value
        val normalizedProvider = PaymentMethodOption.normalizeCode(providerId)
        val orderTotal = snapshot.cartTotal
        val currency = snapshot.cartCurrency

        installmentVerification.value = InstallmentVerificationResult(
            status = InstallmentCheckStatus.CHECKING,
            providerId = normalizedProvider,
            phone = phone.trim(),
            orderTotal = orderTotal,
            currency = currency,
        )

        viewModelScope.launch {
            val result = repository.verifyInstallmentEligibility(
                rawPhone = phone,
                providerId = normalizedProvider,
                countrySetting = snapshot.activeCountry,
                orderTotal = orderTotal,
                currency = currency,
                userAccessToken = authRepository.currentUser.value?.accessToken,
                preferArabic = snapshot.isArabic,
            )
            installmentVerification.value = result
        }
    }

    fun resetInstallmentVerification() {
        if (installmentVerification.value.status != InstallmentCheckStatus.IDLE) {
            installmentVerification.value = InstallmentVerificationResult()
        }
    }

    fun submitOrder(
        customerArea: String,
        customerAddress: String,
        contactPhone: String = "",
        customerName: String = "",
        customerEmail: String = "",
        paymentMethod: String = "cash",
    ) {
        val user = authRepository.currentUser.value
        val arabic = isArabic.value
        val currentSnapshot = uiState.value
        val decimals = currentSnapshot.activeCountry.currencyDecimals
        val deliveryFee = currentSnapshot.cartDeliveryFee
        val resolvedName = customerName.trim().ifBlank {
            user?.displayName ?: if (arabic) "عميل زائر" else "Guest Customer"
        }
        val resolvedPhone = contactPhone.trim().ifBlank { user?.phone.orEmpty() }
        val resolvedEmail = customerEmail.trim().ifBlank { user?.email.orEmpty() }

        if (customerArea.isNotBlank()) {
            guestArea.value = customerArea.trim()
            deliveryAddress.value = DeliveryAddress(
                area = customerArea.trim(),
                house = customerAddress.trim(),
            )
        }

        viewModelScope.launch {
            val saved = repository.submitOrSaveOrder(
                customerArea = customerArea,
                customerAddress = customerAddress,
                paymentMethod = paymentMethod,
                deliveryFee = deliveryFee,
                customerName = resolvedName,
                customerPhone = resolvedPhone,
                customerEmail = resolvedEmail,
                userId = user?.userId.orEmpty(),
                userAccessToken = user?.accessToken,
            )
            if (saved != null) {
                lastCompletedOrder.value = saved
                installmentVerification.value = InstallmentVerificationResult()
                cartSheetTab.value = CartSheetTab.CART
                val totalFormatted = formatCurrencyAmount(saved.totalAmount, decimals, saved.currency)
                val trackingPart = saved.trackingNumber.takeIf { it.isNotBlank() }?.let {
                    if (arabic) " (رقم التتبع: #$it)" else " (Tracking: #$it)"
                }.orEmpty()
                val syncedText = if (saved.status == "submitted_supabase") {
                    if (arabic) "وتم إرساله وحفظه في الأرشيف بنجاح" else "and submitted to your Order Archive"
                } else {
                    if (arabic) "وحُفظ في أرشيف الطلبات لتكراره أو إدارته" else "and saved to your Order Archive"
                }
                repository.saveAssistantMessage(
                    text = if (arabic) {
                        "تم تأكيد الطلب$trackingPart بقيمة $totalFormatted $syncedText! 📦\nالعنوان: $customerAddress"
                    } else {
                        "Order confirmed$trackingPart for $totalFormatted $syncedText! 📦\nAddress: $customerAddress"
                    },
                    matchedItems = emptyList(),
                    quickReplies = if (arabic) {
                        listOf("📦 عرض الأرشيف")
                    } else {
                        listOf("📦 Order Archive")
                    },
                    isAiPlaceholder = false,
                )
            }
        }
    }

    fun restoreArchivedOrder(order: ArchivedOrder) {
        viewModelScope.launch {
            lastCompletedOrder.value = null
            installmentVerification.value = InstallmentVerificationResult()
            repository.restoreArchivedOrder(order)
            cartSheetTab.value = CartSheetTab.CART
        }
    }

    fun deleteArchivedOrder(orderId: String) {
        viewModelScope.launch {
            repository.deleteArchivedOrder(orderId)
        }
    }

    fun clearAllArchivedOrders() {
        viewModelScope.launch {
            repository.clearAllArchivedOrders()
        }
    }

    fun clearChat() {
        viewModelScope.launch {
            repository.clearChat()
        }
    }

    override fun onCleared() {
        super.onCleared()
        repository.stopRealtime()
    }

    companion object {
        fun factory(
            repository: MudeefRepository,
            aiRepository: AiRepository,
            authRepository: AuthRepository,
            appContext: Context? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MudeefViewModel(
                    repository = repository,
                    aiRepository = aiRepository,
                    authRepository = authRepository,
                    subscriptionRepository = SubscriptionRepository(
                        localStore = SubscriptionLocalStore(appContext),
                    ),
                ) as T
            }
        }
    }
}
