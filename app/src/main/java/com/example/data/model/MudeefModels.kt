package com.example.data.model

import com.example.data.local.ArchivedOrderEntity
import com.example.data.local.CartItemEntity
import com.example.data.local.CatalogItemEntity
import com.example.data.local.ChatMessageEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

enum class CatalogType(val code: String) {
    RESTAURANT("restaurant"),
    STORE("store"),
    MEAL("meal"),
    SERVICE("service"),
    ;

    companion object {
        fun fromCode(code: String): CatalogType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: SERVICE
    }
}

enum class CatalogFilter {
    ALL,
    RESTAURANTS,
    MEALS,
    SERVICES,
}

enum class RealtimeStatus {
    SETUP_REQUIRED,
    CONNECTING,
    SYNCING,
    LIVE,
    ERROR,
}

data class CatalogItem(
    val id: String,
    val type: CatalogType,
    val name: String,
    val nameAr: String = "",
    val category: String = "",
    val description: String = "",
    val price: Double? = null,
    val discountedPrice: Double? = null,
    val currency: String = "KWD",
    val rating: Double? = null,
    val imageUrl: String? = null,
    val location: String = "",
    val parentName: String = "",
    val storeId: String = "",
    val externalSku: String = "",
    val calories: Int? = null,
    val stockLabel: String = "",
    val isAvailable: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val effectivePrice: Double?
        get() = discountedPrice ?: price

    fun displayName(preferArabic: Boolean): String =
        if (preferArabic && nameAr.isNotBlank()) nameAr else name.ifBlank { nameAr }
}

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val matchedItems: List<CatalogItem> = emptyList(),
    val quickReplies: List<String> = emptyList(),
    val isAiPlaceholder: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

data class CartItem(
    val itemId: String,
    val storeId: String = "",
    val storeName: String = "",
    val name: String,
    val nameAr: String = "",
    val externalSku: String = "",
    val price: Double = 0.0,
    val discountedPrice: Double? = null,
    val currency: String = "KWD",
    val imageUrl: String? = null,
    val qty: Int = 1,
    val addedAt: Long = System.currentTimeMillis(),
) {
    val unitPrice: Double
        get() = discountedPrice ?: price

    val lineTotal: Double
        get() = unitPrice * qty

    fun displayName(preferArabic: Boolean): String =
        if (preferArabic && nameAr.isNotBlank()) nameAr else name.ifBlank { nameAr }
}

data class ArchivedOrder(
    val id: String,
    val storeId: String = "",
    val storeName: String = "",
    val items: List<CartItem> = emptyList(),
    val totalAmount: Double = 0.0,
    val currency: String = "KWD",
    val customerArea: String = "",
    val customerAddress: String = "",
    val status: String = "archived",
    val createdAt: Long = System.currentTimeMillis(),
)

data class SyncOverview(
    val status: RealtimeStatus = RealtimeStatus.SETUP_REQUIRED,
    val storeCount: Int = 0,
    val itemCount: Int = 0,
    val categoryCount: Int = 0,
    val lastSyncedAt: Long? = null,
    val statusMessage: String? = null,
)

internal object MudeefMoshi {
    val instance: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val stringListAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, String::class.java)
        instance.adapter<List<String>>(type)
    }

    private val cartListAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, CartItem::class.java)
        instance.adapter<List<CartItem>>(type)
    }

    fun encodeStrings(items: List<String>): String =
        if (items.isEmpty()) "" else stringListAdapter.toJson(items)

    fun decodeStrings(raw: String): List<String> =
        if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching { stringListAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
        }

    fun encodeCartItems(items: List<CartItem>): String = cartListAdapter.toJson(items)

    fun decodeCartItems(raw: String): List<CartItem> =
        if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching { cartListAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
        }
}

fun CatalogItemEntity.toDomain(): CatalogItem = CatalogItem(
    id = id,
    type = CatalogType.fromCode(type),
    name = name,
    nameAr = nameAr,
    category = category,
    description = description,
    price = price,
    discountedPrice = discountedPrice,
    currency = currency,
    rating = rating,
    imageUrl = imageUrl,
    location = location,
    parentName = parentName,
    storeId = storeId,
    externalSku = externalSku,
    calories = calories,
    stockLabel = stockLabel,
    isAvailable = isAvailable,
    updatedAt = updatedAt,
)

fun CatalogItem.toEntity(): CatalogItemEntity = CatalogItemEntity(
    id = id,
    type = type.code,
    name = name,
    nameAr = nameAr,
    category = category,
    description = description,
    price = price,
    discountedPrice = discountedPrice,
    currency = currency,
    rating = rating,
    imageUrl = imageUrl,
    location = location,
    parentName = parentName,
    storeId = storeId,
    externalSku = externalSku,
    calories = calories,
    stockLabel = stockLabel,
    isAvailable = isAvailable,
    updatedAt = updatedAt,
)

fun ChatMessageEntity.toDomain(catalogById: Map<String, CatalogItem>): ChatMessage {
    val items = matchedItemIds
        .split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { catalogById[it] }
    return ChatMessage(
        id = id,
        isUser = isUser,
        text = text,
        matchedItems = items,
        quickReplies = MudeefMoshi.decodeStrings(quickRepliesSerialized),
        isAiPlaceholder = isAiPlaceholder,
        createdAt = createdAt,
    )
}

fun CartItemEntity.toDomain(): CartItem = CartItem(
    itemId = itemId,
    storeId = storeId,
    storeName = storeName,
    name = name,
    nameAr = nameAr,
    externalSku = externalSku,
    price = price,
    discountedPrice = discountedPrice,
    currency = currency,
    imageUrl = imageUrl,
    qty = qty,
    addedAt = addedAt,
)

fun CartItem.toEntity(): CartItemEntity = CartItemEntity(
    itemId = itemId,
    storeId = storeId,
    storeName = storeName,
    name = name,
    nameAr = nameAr,
    externalSku = externalSku,
    price = price,
    discountedPrice = discountedPrice,
    currency = currency,
    imageUrl = imageUrl,
    qty = qty,
    addedAt = addedAt,
)

fun ArchivedOrderEntity.toDomain(): ArchivedOrder = ArchivedOrder(
    id = id,
    storeId = storeId,
    storeName = storeName,
    items = MudeefMoshi.decodeCartItems(itemsJson),
    totalAmount = totalAmount,
    currency = currency,
    customerArea = customerArea,
    customerAddress = customerAddress,
    status = status,
    createdAt = createdAt,
)
