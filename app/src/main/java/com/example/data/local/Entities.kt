package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "catalog_items",
    indices = [
        Index(value = ["type"]),
        Index(value = ["isAvailable"]),
    ],
)
data class CatalogItemEntity(
    @PrimaryKey val id: String,
    val type: String,
    val name: String,
    val nameAr: String = "",
    val category: String = "",
    val categoryId: String = "",
    val description: String = "",
    val price: Double? = null,
    val discountedPrice: Double? = null,
    val deliveryFee: Double? = null,
    val minOrderAmount: Double? = null,
    val avgEtaMins: Int? = null,
    val countryCode: String = "KW",
    val currency: String = "KWD",
    val rating: Double? = null,
    val imageUrl: String? = null,
    val location: String = "",
    val parentName: String = "",
    val storeId: String = "",
    val externalSku: String = "",
    val calories: Int? = null,
    val stockLabel: String = "",
    val posProvider: String = "",
    val posEndpointUrl: String = "",
    val productUrl: String? = null,
    val isAvailable: Boolean = true,
    val updatedAt: Long,
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val isUser: Boolean,
    val text: String,
    val matchedItemIds: String = "",
    val categoriesSerialized: String = "",
    val quickRepliesSerialized: String = "",
    val isAiPlaceholder: Boolean = false,
    val createdAt: Long,
)

@Entity(tableName = "cart_items")
data class CartItemEntity(
    @PrimaryKey val itemId: String,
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
)

@Entity(tableName = "archived_orders")
data class ArchivedOrderEntity(
    @PrimaryKey val id: String,
    val storeId: String = "",
    val storeName: String = "",
    val itemsJson: String,
    val totalAmount: Double,
    val currency: String = "KWD",
    val customerArea: String = "",
    val customerAddress: String = "",
    val status: String = "archived",
    val trackingNumber: String = "",
    val subtotal: Double = 0.0,
    val deliveryFee: Double = 0.0,
    val paymentMethod: String = "cash",
    val customerName: String = "",
    val customerPhone: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)
