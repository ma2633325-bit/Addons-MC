package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "downloaded_addons")
data class DownloadedAddonEntity(
    @PrimaryKey val id: String,
    val catalogId: String?,
    val title: String,
    val creator: String,
    val formatExtension: String,
    val fileName: String,
    val filePath: String,
    val fileSizeBytes: Long,
    val bedrockVersion: String,
    val sourceType: String,
    val downloadedAt: Long,
    val lastImportedAt: Long?
)

@Entity(tableName = "favorite_addons")
data class FavoriteAddonEntity(
    @PrimaryKey val catalogId: String,
    val addedAt: Long = System.currentTimeMillis()
)
