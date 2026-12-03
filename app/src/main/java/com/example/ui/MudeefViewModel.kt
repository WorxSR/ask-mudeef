package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.ArchivedOrder
import com.example.data.model.CartItem
import com.example.data.model.CatalogFilter
import com.example.data.model.CatalogItem
import com.example.data.model.CatalogType
import com.example.data.model.ChatCategoryCard
import com.example.data.model.ChatMessage
import com.example.data.model.DeliveryAddress
import com.example.data.model.SavedAddress
import com.example.data.model.SyncOverview
import com.example.data.model.UserSession
import com.example.data.remote.AuthConfig
import com.example.data.remote.GeminiConfig
import com.example.data.remote.GoogleCredentialCancelledException
import com.example.data.remote.GoogleSignInHelper
import com.example.data.remote.SupabaseConfig
import com.example.data.repository.AiRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.CartAddResult
import com.example.data.repository.MudeefRepository
import com.example.data.repository.MudeefSessionContext
import com.example.data.repository.MudeefToolExecutor
import com.example.data.repository.SmartChatReply
import com.example.ui.util.VisualSearchHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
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

data class MudeefUiState(
    val selectedTab: MudeefTab = MudeefTab.CHAT,
    val catalog: List<CatalogItem> = emptyList(),
    val filteredCatalog: List<CatalogItem> = emptyList(),
    val chatMessages: List<ChatMessage> = emptyList(),
    val cartItems: List<CartItem> = emptyList(),
    val archivedOrders: List<ArchivedOrder> = emptyList(),
    val syncOverview: SyncOverview = SyncOverview(),
    val activeFilter: CatalogFilter = CatalogFilter.ALL,
    val availableOnly: Boolean = false,
    val searchQuery: String = "",
    val isSending: Boolean = false,
    val isArabic: Boolean = Locale.getDefault().language == "ar",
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
    val isSupabaseConfigured: Boolean = SupabaseConfig.current().isConfigured,
    val isGeminiConfigured: Boolean = GeminiConfig.current().isConfigured,
) {
    val cartCount: Int get() = cartItems.sumOf { it.qty }
    val cartSubtotal: Double get() = cartItems.sumOf { it.lineTotal }
    val cartCurrency: String get() = cartItems.firstOrNull()?.currency ?: "KWD"
}

class MudeefViewModel(
    private val repository: MudeefRepository,
    private val aiRepository: AiRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val sessionKey = "s_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
    private val selectedTab = MutableStateFlow(MudeefTab.CHAT)
    private val activeFilter = MutableStateFlow(CatalogFilter.ALL)
    private val availableOnly = MutableStateFlow(false)
    private val searchQuery = MutableStateFlow("")
    private val isSending = MutableStateFlow(false)
    private val isArabic = MutableStateFlow(Locale.getDefault().language == "ar")
    private val guestArea = MutableStateFlow("")
    private val deliveryAddress = MutableStateFlow<DeliveryAddress?>(null)
    private val isCartSheetOpen = MutableStateFlow(false)
    private val cartSheetTab = MutableStateFlow(CartSheetTab.CART)

    private val isAuthScreenOpen = MutableStateFlow(false)
    private val isAccountSheetOpen = MutableStateFlow(false)
    private val isVisualSearchSheetOpen = MutableStateFlow(false)
    private val pendingCheckoutAfterAuth = MutableStateFlow(false)
    private var lastHandledOAuthUri: String? = null

    private val toolExecutor = object : MudeefToolExecutor {
        override suspend fun addToCart(item: CatalogItem, qty: Int): CartAddResult =
            repository.addToCart(item, qty)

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
            return repository.submitOrSaveOrder(
                customerArea = area,
                customerAddress = address,
                paymentMethod = paymentMethod,
                deliveryFee = deliveryFee,
                customerName = user.displayName,
                customerPhone = user.phone,
                customerEmail = user.email,
                userId = user.userId,
                userAccessToken = user.accessToken,
            )?.status
        }

        override suspend fun cacheExternalItems(items: List<CatalogItem>) {
            repository.upsertExternalCatalogItems(items)
        }
    }

    init {
        repository.startRealtimeIfConfigured()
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
        val area: String,
        val cartOpen: Boolean,
        val cartTab: CartSheetTab,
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
    )

    private data class AuthBundle(
        val user: UserSession?,
        val addresses: List<SavedAddress>,
        val loading: Boolean,
        val error: String?,
        val notice: String?,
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
        isArabic,
        guestArea,
        isCartSheetOpen,
        cartSheetTab,
    ) { sending, arabic, area, cartOpen, cartTab ->
        ChatSessionParams(sending, arabic, area, cartOpen, cartTab)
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

    private val authUiFlagsFlow = combine(
        isAuthScreenOpen,
        isAccountSheetOpen,
        isVisualSearchSheetOpen,
        pendingCheckoutAfterAuth,
    ) { authOpen, accountOpen, visualSearchOpen, pendingCheckout ->
        AuthUiFlags(authOpen, accountOpen, visualSearchOpen, pendingCheckout)
    }

    private val authBundleFlow = combine(
        authRepository.currentUser,
        authRepository.savedAddresses,
        authRepository.isLoading,
        authRepository.authError,
        authRepository.authNotice,
    ) { user, addresses, loading, error, notice ->
        AuthBundle(user, addresses, loading, error, notice)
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
                CatalogFilter.SERVICES -> item.type == CatalogType.SERVICE || item.type == CatalogType.STORE
            }
            val matchesAvail = !params.availableOnly || item.isAvailable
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

        MudeefUiState(
            selectedTab = params.tab,
            catalog = data.catalog,
            filteredCatalog = filtered,
            chatMessages = data.messages,
            cartItems = data.cart,
            archivedOrders = data.archived,
            syncOverview = data.overview,
            activeFilter = params.filter,
            availableOnly = params.availableOnly,
            searchQuery = params.query,
            isSending = session.sending,
            isArabic = session.arabic,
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
            isSupabaseConfigured = SupabaseConfig.current().isConfigured,
            isGeminiConfigured = GeminiConfig.current().isConfigured,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MudeefUiState(),
    )

    fun selectTab(tab: MudeefTab) {
        selectedTab.value = tab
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

    fun openCartSheet(tab: CartSheetTab = CartSheetTab.CART) {
        cartSheetTab.value = tab
        isCartSheetOpen.value = true
    }

    fun closeCartSheet() {
        isCartSheetOpen.value = false
    }

    fun switchCartSheetTab(tab: CartSheetTab) {
        cartSheetTab.value = tab
    }

    fun openAccountOrAuth() {
        if (authRepository.currentUser.value != null) {
            isAccountSheetOpen.value = true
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

    fun signInWithGoogle(activityContext: Context) {
        val arabic = isArabic.value
        viewModelScope.launch {
            authRepository.clearMessages()
            lastHandledOAuthUri = null

            val googleConfig = AuthConfig.googleConfig()
            if (googleConfig.isConfigured) {
                authRepository.setLoading(true)
                val credResult = GoogleSignInHelper.requestGoogleIdToken(
                    activityContext = activityContext,
                    webClientId = googleConfig.webClientId,
                )
                authRepository.setLoading(false)

                var handled = false
                credResult.onSuccess { res ->
                    handled = true
                    val ok = authRepository.signInWithGoogleIdToken(
                        idToken = res.idToken,
                        rawNonce = res.rawNonce,
                        fallbackName = res.displayName,
                        preferArabic = arabic,
                    )
                    if (ok) onAuthSucceeded()
                }.onFailure { err ->
                    // Respect explicit user dismissal after dialog was shown; if Play Services aborted
                    // immediately (< 450ms) or is unavailable, fall through to Supabase OAuth browser.
                    if (err is GoogleCredentialCancelledException && err.elapsedMs >= 450L) {
                        handled = true
                    }
                }
                if (handled) return@launch
            }

            val authUrl = authRepository.prepareGoogleOAuthUrl(arabic) ?: return@launch
            GoogleSignInHelper.launchOAuthBrowser(activityContext, authUrl)
                .onFailure {
                    authRepository.reportError(
                        if (arabic) {
                            "تعذر فتح المتصفح لإتمام الدخول بحساب جوجل. تأكد من توفر متصفح على الجهاز."
                        } else {
                            "Could not open a browser for Google Sign-In. Ensure a browser app is installed."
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
        }
    }

    fun updateContactInfo(fullName: String, phone: String) {
        viewModelScope.launch {
            authRepository.updateContactInfo(fullName, phone)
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
        return MudeefSessionContext(
            sessionKey = sessionKey,
            countryCode = liveCatalog.firstOrNull()?.countryCode ?: "KW",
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

    fun selectItemToCart(item: CatalogItem) {
        if (isSending.value) return
        val arabic = isArabic.value
        viewModelScope.launch {
            val result = repository.addToCart(item)
            val displayName = item.displayName(arabic)
            val skuText = item.externalSku.takeIf { it.isNotBlank() }?.let {
                if (arabic) " (رقم الصنف: $it)" else " (SKU: $it)"
            }.orEmpty()
            val priceFormatted = String.format(Locale.US, "%.3f", result.addedItem.unitPrice)
            val subtotalFormatted = String.format(Locale.US, "%.3f", result.subtotal)
            val currency = result.addedItem.currency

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
                "تمت إضافة \"$displayName\"$skuText بسعر $priceFormatted $currency إلى السلة بنجاح! 🛒$replacedNote\n\nمجموع السلة الحالي: $subtotalFormatted $currency (${result.itemCount} صنف)."
            } else {
                "Added \"$displayName\"$skuText for $priceFormatted $currency to your cart! 🛒$replacedNote\n\nCurrent subtotal: $subtotalFormatted $currency (${result.itemCount} items)."
            }
            val replies = if (arabic) {
                listOf("🛒 فتح السلة والأرشيف", "🗑️ مسح السلة")
            } else {
                listOf("🛒 Open Cart & Archive", "🗑️ Clear cart")
            }
            repository.saveAssistantMessage(
                text = agentText,
                matchedItems = emptyList(),
                quickReplies = replies,
                isAiPlaceholder = false,
            )
        }
    }

    fun updateCartQuantity(itemId: String, delta: Int) {
        viewModelScope.launch {
            repository.updateCartQuantity(itemId, delta)
        }
    }

    fun removeCartItem(itemId: String) {
        viewModelScope.launch {
            repository.removeCartItem(itemId)
        }
    }

    fun clearCart(postChatNotice: Boolean = false) {
        val arabic = isArabic.value
        viewModelScope.launch {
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
            val archived = repository.archiveCurrentCart()
            if (archived != null) {
                isCartSheetOpen.value = false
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

    fun submitOrder(customerArea: String, customerAddress: String, contactPhone: String = "") {
        val user = authRepository.currentUser.value
        if (user == null) {
            openAuthForCheckout()
            return
        }
        val arabic = isArabic.value
        viewModelScope.launch {
            val saved = repository.submitOrSaveOrder(
                customerArea = customerArea,
                customerAddress = customerAddress,
                customerName = user.displayName,
                customerPhone = contactPhone.ifBlank { user.phone },
                customerEmail = user.email,
                userId = user.userId,
                userAccessToken = user.accessToken,
            )
            if (saved != null) {
                cartSheetTab.value = CartSheetTab.ARCHIVE
                val totalFormatted = String.format(Locale.US, "%.3f", saved.totalAmount)
                val syncedText = if (saved.status == "submitted_supabase") {
                    if (arabic) "وتم إرساله إلى سوبابيز" else "and synced to Supabase"
                } else {
                    if (arabic) "وحُفظ في أرشيف الطلبات" else "and saved to your Order Archive"
                }
                repository.saveAssistantMessage(
                    text = if (arabic) {
                        "تم تأكيد الطلب بقيمة $totalFormatted ${saved.currency} $syncedText! 📦\nالعنوان: $customerAddress"
                    } else {
                        "Order confirmed for $totalFormatted ${saved.currency} $syncedText! 📦\nAddress: $customerAddress"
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
            repository.restoreArchivedOrder(order)
            cartSheetTab.value = CartSheetTab.CART
        }
    }

    fun deleteArchivedOrder(orderId: String) {
        viewModelScope.launch {
            repository.deleteArchivedOrder(orderId)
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
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MudeefViewModel(repository, aiRepository, authRepository) as T
            }
        }
    }
}
