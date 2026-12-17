package com.example.data.repository

import android.net.Uri
import com.example.data.catalog.BedrockCatalogData
import com.example.data.installer.BedrockPackageEngine
import com.example.data.installer.LaunchResult
import com.example.data.installer.MinecraftInstallerLauncher
import com.example.data.local.AddonDao
import com.example.data.local.DownloadedAddonEntity
import com.example.data.local.FavoriteAddonEntity
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.AddonItem
import com.example.data.model.PackageFormat
import com.example.data.model.PackageInspection
import com.example.data.remote.CommunityAddon
import com.example.data.remote.StagedLocalPackage
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.util.UUID

class AddonRepository(
    private val dao: AddonDao,
    private val packageEngine: BedrockPackageEngine,
    private val launcher: MinecraftInstallerLauncher,
    private val preferencesRepository: UserPreferencesRepository
) {
    val catalogItems: List<AddonItem> = BedrockCatalogData.items

    val downloadedAddons: Flow<List<DownloadedAddonEntity>> = dao.observeDownloadedAddons()
    val favoriteIds: Flow<List<String>> = dao.observeFavoriteIds()
    val userPreferences: Flow<UserPreferences> = preferencesRepository.preferencesFlow

    fun isMinecraftInstalled(): Boolean = launcher.isMinecraftBedrockInstalled()

    fun getStorageUsedBytes(): Long = packageEngine.calculateStorageUsedBytes()

    suspend fun toggleFavorite(catalogId: String, currentlyFavorite: Boolean) {
        if (currentlyFavorite) {
            dao.removeFavorite(catalogId)
        } else {
            dao.addFavorite(FavoriteAddonEntity(catalogId = catalogId))
        }
    }

    suspend fun downloadAndSaveCatalogAddon(
        addon: AddonItem,
        onProgress: (String, Float) -> Unit
    ): DownloadedAddonEntity {
        val file = packageEngine.buildCatalogPackage(addon, onProgress)
        val existing = dao.findByCatalogId(addon.id)
        val entity = DownloadedAddonEntity(
            id = existing?.id ?: "cat_${addon.id}",
            catalogId = addon.id,
            title = addon.title,
            creator = addon.creator,
            formatExtension = addon.format.extension,
            fileName = file.name,
            filePath = file.absolutePath,
            fileSizeBytes = file.length(),
            bedrockVersion = addon.bedrockVersion,
            sourceType = "catalog",
            downloadedAt = System.currentTimeMillis(),
            lastImportedAt = existing?.lastImportedAt
        )
        dao.upsertDownload(entity)
        return entity
    }

    suspend fun downloadFromDirectUrl(
        url: String,
        onProgress: (String, Float) -> Unit
    ): DownloadedAddonEntity {
        val (file, format) = packageEngine.downloadFromDirectUrl(url, onProgress)
        val title = file.nameWithoutExtension
            .replace('_', ' ')
            .replace('-', ' ')
            .replaceFirstChar { it.uppercase() }
        val entity = DownloadedAddonEntity(
            id = "url_${UUID.randomUUID()}",
            catalogId = null,
            title = title,
            creator = "Enlace directo",
            formatExtension = format.extension,
            fileName = file.name,
            filePath = file.absolutePath,
            fileSizeBytes = file.length(),
            bedrockVersion = "Bedrock",
            sourceType = "url",
            downloadedAt = System.currentTimeMillis(),
            lastImportedAt = null
        )
        dao.upsertDownload(entity)
        return entity
    }

    suspend fun importLocalUri(
        uri: Uri,
        onProgress: (String, Float) -> Unit
    ): DownloadedAddonEntity {
        val (file, format, title) = packageEngine.importLocalUri(uri, onProgress)
        val entity = DownloadedAddonEntity(
            id = "local_${UUID.randomUUID()}",
            catalogId = null,
            title = title,
            creator = "Archivo local",
            formatExtension = format.extension,
            fileName = file.name,
            filePath = file.absolutePath,
            fileSizeBytes = file.length(),
            bedrockVersion = "Bedrock",
            sourceType = "local",
            downloadedAt = System.currentTimeMillis(),
            lastImportedAt = null
        )
        dao.upsertDownload(entity)
        return entity
    }

    suspend fun stageLocalPackageForUpload(uri: Uri): StagedLocalPackage =
        packageEngine.stageLocalPackageForUpload(uri)

    suspend fun downloadAndSaveCommunityAddon(
        addon: CommunityAddon,
        fetchChunks: suspend (addonId: String, expectedCount: Int, onProgress: (String, Float) -> Unit) -> List<String>,
        onProgress: (String, Float) -> Unit
    ): DownloadedAddonEntity {
        val format = addon.resolvedFormat()
        val targetFileName = addon.fileName.ifBlank { "community_${addon.id}${format.extension}" }
        val file = when {
            addon.storageMode == CommunityAddon.STORAGE_MODE_EMBEDDED && !addon.packageBase64.isNullOrBlank() -> {
                packageEngine.writeBase64PackageToDisk(
                    fileName = targetFileName,
                    format = format,
                    packageBase64 = addon.packageBase64,
                    onProgress = onProgress
                )
            }

            addon.storageMode == CommunityAddon.STORAGE_MODE_CHUNKED -> {
                val chunks = fetchChunks(addon.id, addon.chunkCount, onProgress)
                packageEngine.writeChunksToDisk(
                    fileName = targetFileName,
                    format = format,
                    chunksBase64 = chunks,
                    onProgress = onProgress
                )
            }

            else -> {
                val url = addon.downloadUrl?.trim()
                    ?: error("Este addon no tiene un enlace de descarga disponible.")
                val (downloadedFile, _) = packageEngine.downloadFromDirectUrl(url, onProgress)
                downloadedFile
            }
        }

        val existing = dao.findByCatalogId("comm_${addon.id}")
        val entity = DownloadedAddonEntity(
            id = existing?.id ?: "comm_${addon.id}",
            catalogId = "comm_${addon.id}",
            title = addon.title,
            creator = addon.authorName,
            formatExtension = format.extension,
            fileName = file.name,
            filePath = file.absolutePath,
            fileSizeBytes = file.length(),
            bedrockVersion = addon.bedrockVersion,
            sourceType = "community",
            downloadedAt = System.currentTimeMillis(),
            lastImportedAt = existing?.lastImportedAt
        )
        dao.upsertDownload(entity)
        return entity
    }

    suspend fun launchInMinecraft(entity: DownloadedAddonEntity): LaunchResult {
        val result = launcher.launchDirectImportIntoMinecraft(entity.filePath)
        if (result == LaunchResult.LAUNCHED_MINECRAFT) {
            dao.markImported(entity.id, System.currentTimeMillis())
        }
        return result
    }

    fun openWithChooser(filePath: String): Boolean = launcher.openWithSystemChooser(filePath)

    fun sharePackage(filePath: String, title: String): Boolean = launcher.sharePackageFile(filePath, title)

    fun openMinecraftPlayStore(): Boolean = launcher.openMinecraftInPlayStore()

    fun openExternalHttpsUrl(url: String): Boolean = launcher.openExternalHttpsUrl(url)

    fun shareDownloadLink(url: String): Boolean = launcher.shareDownloadLink(url)

    suspend fun exportPackageToUri(filePath: String, destinationUri: Uri): Boolean =
        packageEngine.exportToUri(filePath, destinationUri)

    suspend fun inspectPackage(filePath: String): PackageInspection =
        packageEngine.inspectPackage(File(filePath))

    suspend fun deleteDownload(entity: DownloadedAddonEntity) {
        packageEngine.deleteFileSafely(entity.filePath)
        dao.deleteDownloadById(entity.id)
    }

    suspend fun clearAllDownloads() {
        packageEngine.clearAllAddonFiles()
        dao.clearAllDownloads()
    }

    suspend fun setAutoLaunch(enabled: Boolean) = preferencesRepository.setAutoLaunchMinecraft(enabled)

    suspend fun setThemeMode(mode: ThemeMode) = preferencesRepository.setThemeMode(mode)

    suspend fun setPreferredBedrockVersion(version: String) =
        preferencesRepository.setPreferredBedrockVersion(version)

    suspend fun setGoogleApkUrl(url: String) =
        preferencesRepository.setGoogleApkUrl(url)
}
