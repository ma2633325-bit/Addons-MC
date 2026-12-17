package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AddonDao {
    @Query("SELECT * FROM downloaded_addons ORDER BY downloadedAt DESC")
    fun observeDownloadedAddons(): Flow<List<DownloadedAddonEntity>>

    @Query("SELECT * FROM downloaded_addons WHERE catalogId = :catalogId LIMIT 1")
    suspend fun findByCatalogId(catalogId: String): DownloadedAddonEntity?

    @Query("SELECT * FROM downloaded_addons WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): DownloadedAddonEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(entity: DownloadedAddonEntity)

    @Query("UPDATE downloaded_addons SET lastImportedAt = :timestamp WHERE id = :id")
    suspend fun markImported(id: String, timestamp: Long)

    @Query("DELETE FROM downloaded_addons WHERE id = :id")
    suspend fun deleteDownloadById(id: String)

    @Query("DELETE FROM downloaded_addons")
    suspend fun clearAllDownloads()

    @Query("SELECT catalogId FROM favorite_addons ORDER BY addedAt DESC")
    fun observeFavoriteIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(entity: FavoriteAddonEntity)

    @Query("DELETE FROM favorite_addons WHERE catalogId = :catalogId")
    suspend fun removeFavorite(catalogId: String)
}
