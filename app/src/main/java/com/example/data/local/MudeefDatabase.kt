package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CatalogItemEntity::class,
        ChatMessageEntity::class,
        CartItemEntity::class,
        ArchivedOrderEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class MudeefDatabase : RoomDatabase() {
    abstract fun mudeefDao(): MudeefDao

    companion object {
        @Volatile
        private var instance: MudeefDatabase? = null

        fun getInstance(context: Context): MudeefDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MudeefDatabase::class.java,
                    "mudeef_supabase.db",
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
