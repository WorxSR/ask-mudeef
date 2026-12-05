package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface MudeefDao {
    @Query("SELECT * FROM catalog_items ORDER BY isAvailable DESC, rating DESC, name ASC")
    fun observeCatalog(): Flow<List<CatalogItemEntity>>

    @Query("SELECT * FROM catalog_items ORDER BY isAvailable DESC, rating DESC, name ASC")
    suspend fun getCatalogOnce(): List<CatalogItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCatalogItems(items: List<CatalogItemEntity>)

    @Query("DELETE FROM catalog_items WHERE type = :type AND id NOT LIKE 'ikea_%'")
    suspend fun deleteByType(type: String)

    @Transaction
    suspend fun replaceCatalogByType(type: String, items: List<CatalogItemEntity>) {
        deleteByType(type)
        if (items.isNotEmpty()) {
            upsertCatalogItems(items)
        }
    }

    @Query("SELECT * FROM chat_messages ORDER BY createdAt ASC")
    fun observeChatMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY createdAt ASC")
    suspend fun getChatMessagesOnce(): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages")
    suspend fun clearChatMessages()

    // Cart
    @Query("SELECT * FROM cart_items ORDER BY addedAt ASC")
    fun observeCartItems(): Flow<List<CartItemEntity>>

    @Query("SELECT * FROM cart_items ORDER BY addedAt ASC")
    suspend fun getCartItemsOnce(): List<CartItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCartItem(item: CartItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCartItems(items: List<CartItemEntity>)

    @Query("DELETE FROM cart_items WHERE itemId = :itemId")
    suspend fun deleteCartItem(itemId: String)

    @Query("DELETE FROM cart_items")
    suspend fun clearCart()

    // Archived & Submitted Orders
    @Query("SELECT * FROM archived_orders ORDER BY createdAt DESC")
    fun observeArchivedOrders(): Flow<List<ArchivedOrderEntity>>

    @Query("SELECT * FROM archived_orders ORDER BY createdAt DESC")
    suspend fun getArchivedOrdersOnce(): List<ArchivedOrderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertArchivedOrder(order: ArchivedOrderEntity)

    @Query("DELETE FROM archived_orders WHERE id = :orderId")
    suspend fun deleteArchivedOrder(orderId: String)

    @Query("DELETE FROM archived_orders")
    suspend fun clearAllArchivedOrders()
}
