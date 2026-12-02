package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.ArchivedOrder
import com.example.data.model.CartItem
import com.example.data.model.CatalogFilter
import com.example.data.model.CatalogItem
import com.example.data.model.CatalogType
import com.example.data.model.ChatMessage
import com.example.data.model.SyncOverview
import com.example.data.remote.GeminiConfig
import com.example.data.remote.SupabaseConfig
import com.example.data.repository.AiRepository
import com.example.data.repository.MudeefRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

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
    val isCartSheetOpen: Boolean = false,
    val cartSheetTab: CartSheetTab = CartSheetTab.CART,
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
) : ViewModel() {

    private val selectedTab = MutableStateFlow(MudeefTab.CHAT)
    private val activeFilter = MutableStateFlow(CatalogFilter.ALL)
    private val availableOnly = MutableStateFlow(false)
    private val searchQuery = MutableStateFlow("")
    private val isSending = MutableStateFlow(false)
    private val isArabic = MutableStateFlow(Locale.getDefault().language == "ar")
    private val isCartSheetOpen = MutableStateFlow(false)
    private val cartSheetTab = MutableStateFlow(CartSheetTab.CART)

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
        val cartOpen: Boolean,
        val cartTab: CartSheetTab,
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
        isCartSheetOpen,
        cartSheetTab,
    ) { sending, arabic, cartOpen, cartTab ->
        ChatSessionParams(sending, arabic, cartOpen, cartTab)
    }

    private data class DataBundle(
        val catalog: List<CatalogItem>,
        val messages: List<ChatMessage>,
        val cart: List<CartItem>,
        val archived: List<ArchivedOrder>,
        val overview: SyncOverview,
    )

    private val dataBundleFlow = combine(
        repository.catalogFlow,
        repository.chatMessagesFlow,
        repository.cartItemsFlow,
        repository.archivedOrdersFlow,
        repository.syncOverview,
    ) { catalog, messages, cart, archived, overview ->
        DataBundle(catalog, messages, cart, archived, overview)
    }

    val uiState: StateFlow<MudeefUiState> = combine(
        dataBundleFlow,
        exploreParamsFlow,
        chatSessionParamsFlow,
    ) { data, params, session ->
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
            isCartSheetOpen = session.cartOpen,
            cartSheetTab = session.cartTab,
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

    fun refreshCatalog() {
        viewModelScope.launch {
            repository.syncFromSupabase()
        }
    }

    fun sendChatMessage(rawQuery: String) {
        val cleanQuery = rawQuery.trim()
        if (cleanQuery.isEmpty() || isSending.value) return

        // Handle quick-reply cart/archive actions converted from ChatWidget.tsx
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

        // Auto-detect language on user message (matching ChatWidget.tsx)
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
                val currentCart = repository.getCartSnapshot()
                repository.saveUserMessage(cleanQuery)

                val creds = SupabaseConfig.current()
                var liveCatalog = repository.getCatalogSnapshot()
                if (creds.isConfigured && liveCatalog.isEmpty()) {
                    repository.syncFromSupabase()
                    liveCatalog = repository.getCatalogSnapshot()
                }
                val reply = aiRepository.generateCatalogReply(
                    userQuery = cleanQuery,
                    catalog = liveCatalog,
                    credentials = creds,
                    isArabicLocale = arabicMode,
                    history = previousHistory,
                    cartItems = currentCart,
                    lastSyncError = repository.syncOverview.value.statusMessage,
                )
                repository.saveAssistantMessage(
                    text = reply.text,
                    matchedItems = reply.matchedItems,
                    quickReplies = reply.quickReplies,
                    isAiPlaceholder = reply.isPlaceholderResponse,
                )
                if (reply.openCartRequested) {
                    openCartSheet(CartSheetTab.CART)
                }
            } finally {
                isSending.value = false
            }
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

    fun submitOrder(customerArea: String, customerAddress: String) {
        val arabic = isArabic.value
        viewModelScope.launch {
            val saved = repository.submitOrSaveOrder(customerArea, customerAddress)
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
                        "تم تأكيد الطلب بقيمة $totalFormatted ${saved.currency} $syncedText! 📦"
                    } else {
                        "Order confirmed for $totalFormatted ${saved.currency} $syncedText! 📦"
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
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MudeefViewModel(repository, aiRepository) as T
            }
        }
    }
}
