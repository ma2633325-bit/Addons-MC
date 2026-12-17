package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [DownloadedAddonEntity::class, FavoriteAddonEntity::class],
    version = 1,
    exportSchema = false
)
abstract class BedrockDatabase : RoomDatabase() {
    abstract fun addonDao(): AddonDao

    companion object {
        @Volatile
        private var INSTANCE: BedrockDatabase? = null

        fun getInstance(context: Context): BedrockDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BedrockDatabase::class.java,
                    "bedrock_hub_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
