package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.installer.LaunchResult
import com.example.data.local.DownloadedAddonEntity
import com.example.data.local.UserPreferences
import com.example.data.media.AddonImageProcessor
import com.example.data.model.ActiveDownloadState
import com.example.data.model.AddonCategory
import com.example.data.model.AddonItem
import com.example.data.model.InstallFeedbackEvent
import com.example.data.model.PackageFormat
import com.example.data.model.PackageInspection
import com.example.data.remote.CommunityAddon
import com.example.data.remote.CommunityAddonRepository
import com.example.data.remote.CommunityFeedState
import com.example.data.remote.CreatorFollow
import com.example.data.remote.CreatorProfile
import com.example.data.remote.StagedLocalPackage
import com.example.data.repository.AddonRepository
import com.example.ui.theme.ThemeMode
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BedrockUiState(
    val currentUserId: String = "",
    val currentUserDisplayName: String = "",
    val currentUserEmail: String? = null,
    val catalog: List<AddonItem> = emptyList(),
    val filteredCatalog: List<AddonItem> = emptyList(),
    val featuredAddon: AddonItem? = null,
    val trendingAddons: List<AddonItem> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: AddonCategory = AddonCategory.ALL,
    val selectedFormat: PackageFormat? = null,
    val downloadedAddons: List<DownloadedAddonEntity> = emptyList(),
    val downloadedByCatalogId: Map<String, DownloadedAddonEntity> = emptyMap(),
    val favoriteIds: Set<String> = emptySet(),
    val activeDownload: ActiveDownloadState? = null,
    val minecraftInstalled: Boolean = false,
    val storageUsedBytes: Long = 0L,
    val preferences: UserPreferences = UserPreferences(),
    val inspectedPackage: PackageInspection? = null,
    val pendingInstallDialog: InstallFeedbackEvent.ReadyForManualOpen? = null,
    val communityFeed: CommunityFeedState = CommunityFeedState.Loading,
    val stagedUploadPackage: StagedLocalPackage? = null,
    val stagedCoverPhotoBase64: String? = null,
    val stagedScreenshotsBase64: List<String> = emptyList(),
    val isStagingUploadFile: Boolean = false,
    val isProcessingUploadPhotos: Boolean = false,
    val isPublishingAddon: Boolean = false,
    val uploadProgressStage: String? = null,
    val uploadProgress: Float = 0f,
    val uploadErrorMessage: String? = null,
    val likedAddonIds: Set<String> = emptySet(),
    val followedCreatorIds: Set<String> = emptySet(),
    val followerCountByCreatorId: Map<String, Int> = emptyMap(),
    val followingCountByCreatorId: Map<String, Int> = emptyMap(),
    val editingAddonPhotosTarget: CommunityAddon? = null,
    val editingCoverKey: String = "",
    val editingCoverPhotoBase64: String? = null,
    val editingScreenshotsBase64: List<String> = emptyList(),
    val isProcessingEditPhotos: Boolean = false,
    val isSavingEditedPhotos: Boolean = false,
    val editPhotosErrorMessage: String? = null,
    val creatorProfilesById: Map<String, CreatorProfile> = emptyMap(),
    val isEditingProfile: Boolean = false,
    val editingProfileAvatarBase64: String? = null,
    val isProcessingProfileAvatar: Boolean = false,
    val isSavingProfile: Boolean = false,
    val editProfileErrorMessage: String? = null
) {
    val currentUserProfile: CreatorProfile?
        get() = creatorProfilesById[currentUserId]
}

class BedrockViewModel(
    private val repository: AddonRepository,
    private val communityRepository: CommunityAddonRepository,
    private val currentUserId: String,
    private val currentUserDisplayName: String,
    private val currentUserEmail: String?
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _selectedCategory = MutableStateFlow(AddonCategory.ALL)
    private val _selectedFormat = MutableStateFlow<PackageFormat?>(null)
    private val _activeDownload = MutableStateFlow<ActiveDownloadState?>(null)
    private val _minecraftInstalled = MutableStateFlow(false)
    private val _storageUsedBytes = MutableStateFlow(0L)
    private val _inspectedPackage = MutableStateFlow<PackageInspection?>(null)
    private val _pendingInstallDialog = MutableStateFlow<InstallFeedbackEvent.ReadyForManualOpen?>(null)
    private val _stagedUploadPackage = MutableStateFlow<StagedLocalPackage?>(null)
    private val _stagedCoverPhotoBase64 = MutableStateFlow<String?>(null)
    private val _stagedScreenshotsBase64 = MutableStateFlow<List<String>>(emptyList())
    private val _isStagingUploadFile = MutableStateFlow(false)
    private val _isProcessingUploadPhotos = MutableStateFlow(false)
    private val _isPublishingAddon = MutableStateFlow(false)
    private val _uploadProgressStage = MutableStateFlow<String?>(null)
    private val _uploadProgress = MutableStateFlow(0f)
    private val _uploadErrorMessage = MutableStateFlow<String?>(null)
    private val _editPhotosState = MutableStateFlow(EditPhotosState())
    private val _editProfileState = MutableStateFlow(EditProfileState())

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    // Two-Tier Flow Error Unwrapping for real-time community addons stream
    private val communityFeedState: StateFlow<CommunityFeedState> =
        communityRepository.observePublicCommunityAddons()
            .map<List<CommunityAddon>, CommunityFeedState> { CommunityFeedState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing community addons", rootError)
                emit(CommunityFeedState.Error(rootError.message ?: "No se pudo cargar la comunidad."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = CommunityFeedState.Loading
            )

    private val likedAddonIdsState: StateFlow<Set<String>> =
        communityRepository.observeUserLikedAddonIds()
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing liked addons", firestoreError ?: error)
                emit(emptySet())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptySet()
            )

    private val creatorFollowsState: StateFlow<List<CreatorFollow>> =
        communityRepository.observeAllCreatorFollows()
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing creator follows", firestoreError ?: error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList())

    private val creatorProfilesState: StateFlow<Map<String, CreatorProfile>> =
        communityRepository.observePublicCreatorProfiles()
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing creator profiles", firestoreError ?: error)
                emit(emptyMap())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyMap()
            )

    init {
        refreshDeviceStatus()
        viewModelScope.launch {
            communityRepository.syncUserProfile(
                displayName = currentUserDisplayName,
                email = currentUserEmail
            )
        }
    }

    private data class FilterState(
        val query: String,
        val category: AddonCategory,
        val format: PackageFormat?
    )

    private data class LocalDataState(
        val downloads: List<DownloadedAddonEntity>,
        val favorites: List<String>,
        val preferences: UserPreferences
    )

    private data class DeviceAndModalState(
        val activeDownload: ActiveDownloadState?,
        val minecraftInstalled: Boolean,
        val storageBytes: Long,
        val inspected: PackageInspection?,
        val pendingDialog: InstallFeedbackEvent.ReadyForManualOpen?
    )

    private data class UploadStatusState(
        val isStagingFile: Boolean,
        val isProcessingPhotos: Boolean,
        val isPublishing: Boolean,
        val progressStage: String?,
        val progress: Float,
        val errorMessage: String?
    )

    private data class EditPhotosState(
        val target: CommunityAddon? = null,
        val coverKey: String = "",
        val coverPhotoBase64: String? = null,
        val screenshotsBase64: List<String> = emptyList(),
        val isProcessing: Boolean = false,
        val isSaving: Boolean = false,
        val errorMessage: String? = null
    )

    private data class EditProfileState(
        val isOpen: Boolean = false,
        val avatarBase64: String? = null,
        val isProcessingAvatar: Boolean = false,
        val isSaving: Boolean = false,
        val errorMessage: String? = null
    )

    private data class SocialAndEditState(
        val likedAddonIds: Set<String>,
        val creatorFollows: List<CreatorFollow>,
        val creatorProfiles: Map<String, CreatorProfile>,
        val editPhotos: EditPhotosState,
        val editProfile: EditProfileState
    )

    private data class CommunityOverlayState(
        val feed: CommunityFeedState,
        val staged: StagedLocalPackage?,
        val coverPhotoBase64: String?,
        val screenshotsBase64: List<String>,
        val status: UploadStatusState
    )

    private val filterFlow = combine(_searchQuery, _selectedCategory, _selectedFormat) { q, c, f ->
        FilterState(q, c, f)
    }

    private val localDataFlow = combine(
        repository.downloadedAddons,
        repository.favoriteIds,
        repository.userPreferences
    ) { downloads, favs, prefs ->
        LocalDataState(downloads, favs, prefs)
    }

    private val deviceModalFlow = combine(
        _activeDownload,
        _minecraftInstalled,
        _storageUsedBytes,
        _inspectedPackage,
        _pendingInstallDialog
    ) { active, installed, storage, inspected, dialog ->
        DeviceAndModalState(active, installed, storage, inspected, dialog)
    }

    private val uploadFlagsFlow = combine(
        _isStagingUploadFile,
        _isProcessingUploadPhotos,
        _isPublishingAddon
    ) { staging, photos, publishing ->
        Triple(staging, photos, publishing)
    }

    private val uploadProgressFlow = combine(
        _uploadProgressStage,
        _uploadProgress,
        _uploadErrorMessage
    ) { stage, progress, err ->
        Triple(stage, progress, err)
    }

    private val uploadStatusFlow = combine(uploadFlagsFlow, uploadProgressFlow) { flags, prog ->
        UploadStatusState(
            isStagingFile = flags.first,
            isProcessingPhotos = flags.second,
            isPublishing = flags.third,
            progressStage = prog.first,
            progress = prog.second,
            errorMessage = prog.third
        )
    }

    private val communityFlow = combine(
        communityFeedState,
        _stagedUploadPackage,
        _stagedCoverPhotoBase64,
        _stagedScreenshotsBase64,
        uploadStatusFlow
    ) { feed, staged, cover, shots, status ->
        CommunityOverlayState(
            feed = feed,
            staged = staged,
            coverPhotoBase64 = cover,
            screenshotsBase64 = shots,
            status = status
        )
    }

    private val socialAndEditFlow = combine(
        likedAddonIdsState,
        creatorFollowsState,
        creatorProfilesState,
        _editPhotosState,
        _editProfileState
    ) { likes, follows, profiles, editPhotos, editProfile ->
        SocialAndEditState(likes, follows, profiles, editPhotos, editProfile)
    }

    val uiState: StateFlow<BedrockUiState> = combine(
        filterFlow,
        localDataFlow,
        deviceModalFlow,
        communityFlow,
        socialAndEditFlow
    ) { filter, local, device, community, social ->
        val allItems = repository.catalogItems
        val filtered = allItems.filter { item ->
            val matchesCategory = filter.category == AddonCategory.ALL || item.category == filter.category
            val matchesFormat = filter.format == null || item.format == filter.format
            val q = filter.query.trim()
            val matchesQuery = q.isEmpty() ||
                item.title.contains(q, ignoreCase = true) ||
                item.tagline.contains(q, ignoreCase = true) ||
                item.creator.contains(q, ignoreCase = true) ||
                item.category.label.contains(q, ignoreCase = true) ||
                item.format.extension.contains(q, ignoreCase = true)
            matchesCategory && matchesFormat && matchesQuery
        }

        val byCatalogId = local.downloads
            .filter { it.catalogId != null }
            .associateBy { it.catalogId!! }

        val followedByMe = social.creatorFollows
            .filter { it.followerId == currentUserId }
            .map { it.creatorId }
            .toSet()
        val followersMap = social.creatorFollows.groupingBy { it.creatorId }.eachCount()
        val followingMap = social.creatorFollows.groupingBy { it.followerId }.eachCount()
        val effectiveDisplayName = social.creatorProfiles[currentUserId]
            ?.displayName
            ?.takeIf { it.isNotBlank() }
            ?: currentUserDisplayName

        BedrockUiState(
            currentUserId = currentUserId,
            currentUserDisplayName = effectiveDisplayName,
            currentUserEmail = currentUserEmail,
            catalog = allItems,
            filteredCatalog = filtered,
            featuredAddon = allItems.firstOrNull { it.isFeatured } ?: allItems.firstOrNull(),
            trendingAddons = allItems.filter { it.isTrending },
            searchQuery = filter.query,
            selectedCategory = filter.category,
            selectedFormat = filter.format,
            downloadedAddons = local.downloads,
            downloadedByCatalogId = byCatalogId,
            favoriteIds = local.favorites.toSet(),
            activeDownload = device.activeDownload,
            minecraftInstalled = device.minecraftInstalled,
            storageUsedBytes = device.storageBytes,
            preferences = local.preferences,
            inspectedPackage = device.inspected,
            pendingInstallDialog = device.pendingDialog,
            communityFeed = community.feed,
            stagedUploadPackage = community.staged,
            stagedCoverPhotoBase64 = community.coverPhotoBase64,
            stagedScreenshotsBase64 = community.screenshotsBase64,
            isStagingUploadFile = community.status.isStagingFile,
            isProcessingUploadPhotos = community.status.isProcessingPhotos,
            isPublishingAddon = community.status.isPublishing,
            uploadProgressStage = community.status.progressStage,
            uploadProgress = community.status.progress,
            uploadErrorMessage = community.status.errorMessage,
            likedAddonIds = social.likedAddonIds,
            followedCreatorIds = followedByMe,
            followerCountByCreatorId = followersMap,
            followingCountByCreatorId = followingMap,
            editingAddonPhotosTarget = social.editPhotos.target,
            editingCoverKey = social.editPhotos.coverKey,
            editingCoverPhotoBase64 = social.editPhotos.coverPhotoBase64,
            editingScreenshotsBase64 = social.editPhotos.screenshotsBase64,
            isProcessingEditPhotos = social.editPhotos.isProcessing,
            isSavingEditedPhotos = social.editPhotos.isSaving,
            editPhotosErrorMessage = social.editPhotos.errorMessage,
            creatorProfilesById = social.creatorProfiles,
            isEditingProfile = social.editProfile.isOpen,
            editingProfileAvatarBase64 = social.editProfile.avatarBase64,
            isProcessingProfileAvatar = social.editProfile.isProcessingAvatar,
            isSavingProfile = social.editProfile.isSaving,
            editProfileErrorMessage = social.editProfile.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = BedrockUiState(
            currentUserId = currentUserId,
            currentUserDisplayName = currentUserDisplayName,
            currentUserEmail = currentUserEmail,
            catalog = repository.catalogItems,
            filteredCatalog = repository.catalogItems,
            featuredAddon = repository.catalogItems.firstOrNull { it.isFeatured },
            trendingAddons = repository.catalogItems.filter { it.isTrending }
        )
    )

    fun refreshDeviceStatus() {
        _minecraftInstalled.value = repository.isMinecraftInstalled()
        _storageUsedBytes.value = repository.getStorageUsedBytes()
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun onCategorySelected(category: AddonCategory) {
        _selectedCategory.value = category
    }

    fun onFormatSelected(format: PackageFormat?) {
        _selectedFormat.value = if (_selectedFormat.value == format) null else format
    }

    fun clearAllFilters() {
        _searchQuery.value = ""
        _selectedCategory.value = AddonCategory.ALL
        _selectedFormat.value = null
    }

    fun onUrlInputChanged(value: String) {
        _urlInput.value = value
    }

    fun toggleFavorite(addonId: String) {
        viewModelScope.launch {
            val isCurrentlyFav = uiState.value.favoriteIds.contains(addonId)
            repository.toggleFavorite(addonId, isCurrentlyFav)
        }
    }

    fun clearUploadError() {
        _uploadErrorMessage.value = null
    }

    fun stagePackageForUpload(uri: Uri) {
        viewModelScope.launch {
            _isStagingUploadFile.value = true
            _uploadErrorMessage.value = null
            try {
                val staged = repository.stageLocalPackageForUpload(uri)
                _stagedUploadPackage.value = staged
                if (staged.requiresExternalUrl) {
                    _uploadErrorMessage.value = "El archivo (${staged.fileName}) supera 20 MB. Pega un enlace directo HTTPS abajo para publicarlo."
                } else {
                    _snackbarMessages.tryEmit("Paquete Bedrock listo para subir: ${staged.fileName}")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message ?: "No se pudo leer el archivo seleccionado."
                _uploadErrorMessage.value = msg
                _snackbarMessages.tryEmit(msg)
            } finally {
                _isStagingUploadFile.value = false
            }
        }
    }

    fun clearStagedUploadPackage() {
        _stagedUploadPackage.value = null
        _uploadErrorMessage.value = null
    }

    fun stageCoverPhoto(context: Context, uri: Uri) {
        viewModelScope.launch {
            _isProcessingUploadPhotos.value = true
            _uploadErrorMessage.value = null
            try {
                val encoded = AddonImageProcessor.encodeCoverPhoto(context, uri)
                _stagedCoverPhotoBase64.value = encoded
                _snackbarMessages.tryEmit("Foto de portada optimizada y lista.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message ?: "No se pudo procesar la foto de portada."
                _uploadErrorMessage.value = msg
                _snackbarMessages.tryEmit(msg)
            } finally {
                _isProcessingUploadPhotos.value = false
            }
        }
    }

    fun clearStagedCoverPhoto() {
        _stagedCoverPhotoBase64.value = null
    }

    fun addStagedScreenshots(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        val current = _stagedScreenshotsBase64.value
        val remaining = (AddonImageProcessor.MAX_SCREENSHOT_COUNT - current.size).coerceAtLeast(0)
        if (remaining == 0) {
            _uploadErrorMessage.value = "Ya alcanzaste el máximo de ${AddonImageProcessor.MAX_SCREENSHOT_COUNT} capturas."
            return
        }

        viewModelScope.launch {
            _isProcessingUploadPhotos.value = true
            _uploadErrorMessage.value = null
            try {
                val added = mutableListOf<String>()
                var failedCount = 0
                for (uri in uris.take(remaining)) {
                    try {
                        added += AddonImageProcessor.encodeScreenshotPhoto(context, uri)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failedCount++
                    }
                }
                if (added.isNotEmpty()) {
                    _stagedScreenshotsBase64.value = (_stagedScreenshotsBase64.value + added)
                        .take(AddonImageProcessor.MAX_SCREENSHOT_COUNT)
                    val plural = if (added.size == 1) "captura añadida" else "capturas añadidas"
                    _snackbarMessages.tryEmit("${added.size} $plural a la vista previa.")
                } else if (failedCount > 0) {
                    _uploadErrorMessage.value = "No se pudieron procesar las imágenes seleccionadas."
                }
            } finally {
                _isProcessingUploadPhotos.value = false
            }
        }
    }

    fun removeStagedScreenshot(index: Int) {
        val list = _stagedScreenshotsBase64.value
        if (index in list.indices) {
            _stagedScreenshotsBase64.value = list.filterIndexed { i, _ -> i != index }
        }
    }

    fun publishCommunityAddon(
        title: String,
        tagline: String,
        description: String,
        category: AddonCategory,
        format: PackageFormat,
        bedrockVersion: String,
        coverKey: String,
        directUrl: String,
        onSuccess: () -> Unit
    ) {
        if (_isPublishingAddon.value || _isProcessingUploadPhotos.value || _isStagingUploadFile.value) return

        viewModelScope.launch {
            _isPublishingAddon.value = true
            _uploadErrorMessage.value = null
            _uploadProgressStage.value = "Preparando publicación…"
            _uploadProgress.value = 0.08f
            try {
                val staged = _stagedUploadPackage.value
                val useDirectFile = staged != null && !staged.requiresExternalUrl &&
                    (!staged.stagedFilePath.isNullOrBlank() || !staged.base64Content.isNullOrBlank())

                val fileName = staged?.fileName
                    ?: "${title.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "addon" }}${format.extension}"

                val fileSizeBytes = staged?.fileSizeBytes ?: 0L

                val result = communityRepository.publishCommunityAddon(
                    authorName = uiState.value.currentUserDisplayName,
                    title = title,
                    tagline = tagline,
                    description = description,
                    category = category,
                    format = format,
                    bedrockVersion = bedrockVersion,
                    fileName = fileName,
                    fileSizeBytes = fileSizeBytes,
                    coverKey = coverKey,
                    coverImageBase64 = _stagedCoverPhotoBase64.value,
                    screenshotBase64List = _stagedScreenshotsBase64.value,
                    stagedFilePath = if (useDirectFile) staged?.stagedFilePath else null,
                    packageBase64 = if (useDirectFile) staged?.base64Content else null,
                    downloadUrl = if (useDirectFile) null else directUrl,
                    manifestUuid = staged?.manifestUuid,
                    onProgress = { stage, pct ->
                        _uploadProgressStage.value = stage
                        _uploadProgress.value = pct
                    }
                )

                result.fold(
                    onSuccess = {
                        _stagedUploadPackage.value = null
                        _stagedCoverPhotoBase64.value = null
                        _stagedScreenshotsBase64.value = emptyList()
                        _uploadErrorMessage.value = null
                        _snackbarMessages.tryEmit("¡Addon de Bedrock publicado en la comunidad!")
                        onSuccess()
                    },
                    onFailure = { err ->
                        val msg = err.message ?: "No se pudo publicar el addon."
                        _uploadErrorMessage.value = msg
                        _snackbarMessages.tryEmit(msg)
                    }
                )
            } finally {
                _isPublishingAddon.value = false
                _uploadProgressStage.value = null
                _uploadProgress.value = 0f
            }
        }
    }

    fun deleteCommunityAddon(addon: CommunityAddon) {
        viewModelScope.launch {
            val result = communityRepository.deleteCommunityAddon(addon.id)
            result.fold(
                onSuccess = { _snackbarMessages.tryEmit("Publicación eliminada: ${addon.title}") },
                onFailure = { err -> _snackbarMessages.tryEmit(err.message ?: "No se pudo eliminar la publicación.") }
            )
        }
    }

    fun toggleCommunityAddonLike(addon: CommunityAddon) {
        viewModelScope.launch {
            val result = communityRepository.toggleAddonLike(addon.id)
            result.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "No se pudo actualizar tu like.")
            }
        }
    }

    fun toggleCreatorFollow(creatorId: String, creatorName: String) {
        viewModelScope.launch {
            val isFollowing = uiState.value.followedCreatorIds.contains(creatorId)
            val result = communityRepository.toggleCreatorFollow(
                creatorId = creatorId,
                creatorName = creatorName,
                currentlyFollowing = isFollowing
            )
            result.fold(
                onSuccess = { nowFollowing ->
                    val label = if (creatorId == currentUserId) {
                        if (nowFollowing) "Ahora te sigues a ti mismo" else "Dejaste de seguirte"
                    } else {
                        if (nowFollowing) "Ahora sigues a $creatorName" else "Dejaste de seguir a $creatorName"
                    }
                    _snackbarMessages.tryEmit(label)
                },
                onFailure = { err ->
                    _snackbarMessages.tryEmit(err.message ?: "No se pudo actualizar el seguimiento.")
                }
            )
        }
    }

    fun startEditingAddonPhotos(addon: CommunityAddon) {
        _editPhotosState.value = EditPhotosState(
            target = addon,
            coverKey = addon.coverKey,
            coverPhotoBase64 = addon.coverImageBase64,
            screenshotsBase64 = addon.screenshotBase64List,
            isProcessing = false,
            isSaving = false,
            errorMessage = null
        )
    }

    fun selectEditCoverKey(coverKey: String) {
        _editPhotosState.value = _editPhotosState.value.copy(
            coverKey = coverKey,
            errorMessage = null
        )
    }

    fun stageEditCoverPhoto(context: Context, uri: Uri) {
        viewModelScope.launch {
            _editPhotosState.value = _editPhotosState.value.copy(isProcessing = true, errorMessage = null)
            try {
                val encoded = AddonImageProcessor.encodeCoverPhoto(context, uri)
                _editPhotosState.value = _editPhotosState.value.copy(
                    coverPhotoBase64 = encoded,
                    isProcessing = false,
                    errorMessage = null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _editPhotosState.value = _editPhotosState.value.copy(
                    isProcessing = false,
                    errorMessage = e.message ?: "No se pudo procesar la portada elegida."
                )
            }
        }
    }

    fun clearEditCoverPhoto() {
        _editPhotosState.value = _editPhotosState.value.copy(
            coverPhotoBase64 = null,
            errorMessage = null
        )
    }

    fun addEditScreenshots(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        val current = _editPhotosState.value.screenshotsBase64
        val remaining = (AddonImageProcessor.MAX_SCREENSHOT_COUNT - current.size).coerceAtLeast(0)
        if (remaining == 0) {
            _editPhotosState.value = _editPhotosState.value.copy(
                errorMessage = "Ya alcanzaste el máximo de ${AddonImageProcessor.MAX_SCREENSHOT_COUNT} fotos."
            )
            return
        }

        viewModelScope.launch {
            _editPhotosState.value = _editPhotosState.value.copy(isProcessing = true, errorMessage = null)
            try {
                val added = mutableListOf<String>()
                var failedCount = 0
                for (uri in uris.take(remaining)) {
                    try {
                        added += AddonImageProcessor.encodeScreenshotPhoto(context, uri)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failedCount++
                    }
                }
                val updatedList = (_editPhotosState.value.screenshotsBase64 + added)
                    .take(AddonImageProcessor.MAX_SCREENSHOT_COUNT)
                _editPhotosState.value = _editPhotosState.value.copy(
                    screenshotsBase64 = updatedList,
                    isProcessing = false,
                    errorMessage = if (added.isEmpty() && failedCount > 0) {
                        "No se pudieron procesar las fotos seleccionadas."
                    } else {
                        null
                    }
                )
            } finally {
                _editPhotosState.value = _editPhotosState.value.copy(isProcessing = false)
            }
        }
    }

    fun removeEditScreenshot(index: Int) {
        val list = _editPhotosState.value.screenshotsBase64
        if (index in list.indices) {
            _editPhotosState.value = _editPhotosState.value.copy(
                screenshotsBase64 = list.filterIndexed { i, _ -> i != index },
                errorMessage = null
            )
        }
    }

    fun saveEditedAddonPhotos() {
        val state = _editPhotosState.value
        val target = state.target ?: return
        if (state.isSaving || state.isProcessing) return

        viewModelScope.launch {
            _editPhotosState.value = state.copy(isSaving = true, errorMessage = null)
            val result = communityRepository.updateCommunityAddonPhotos(
                addon = target,
                coverKey = state.coverKey,
                coverImageBase64 = state.coverPhotoBase64,
                screenshotBase64List = state.screenshotsBase64
            )
            result.fold(
                onSuccess = {
                    _editPhotosState.value = EditPhotosState()
                    _snackbarMessages.tryEmit("Portada y fotos actualizadas para \"${target.title}\"")
                },
                onFailure = { err ->
                    _editPhotosState.value = _editPhotosState.value.copy(
                        isSaving = false,
                        errorMessage = err.message ?: "No se pudieron guardar los cambios."
                    )
                }
            )
        }
    }

    fun cancelEditingAddonPhotos() {
        _editPhotosState.value = EditPhotosState()
    }

    fun openEditProfile() {
        val currentProfile = uiState.value.currentUserProfile
        _editProfileState.value = EditProfileState(
            isOpen = true,
            avatarBase64 = currentProfile?.avatarBase64,
            isProcessingAvatar = false,
            isSaving = false,
            errorMessage = null
        )
    }

    fun stageProfileAvatar(context: Context, uri: Uri) {
        viewModelScope.launch {
            _editProfileState.value = _editProfileState.value.copy(
                isProcessingAvatar = true,
                errorMessage = null
            )
            try {
                val encoded = AddonImageProcessor.encodeAvatarPhoto(context, uri)
                _editProfileState.value = _editProfileState.value.copy(
                    avatarBase64 = encoded,
                    isProcessingAvatar = false,
                    errorMessage = null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _editProfileState.value = _editProfileState.value.copy(
                    isProcessingAvatar = false,
                    errorMessage = e.message ?: "No se pudo procesar la foto de perfil."
                )
            }
        }
    }

    fun clearProfileAvatar() {
        _editProfileState.value = _editProfileState.value.copy(
            avatarBase64 = null,
            errorMessage = null
        )
    }

    fun saveProfileEdits(displayName: String, bio: String, gamertag: String) {
        val state = _editProfileState.value
        if (state.isSaving || state.isProcessingAvatar) return

        viewModelScope.launch {
            _editProfileState.value = state.copy(isSaving = true, errorMessage = null)
            val result = communityRepository.saveCreatorProfile(
                displayName = displayName,
                bio = bio,
                gamertag = gamertag,
                avatarBase64 = state.avatarBase64
            )
            result.fold(
                onSuccess = {
                    _editProfileState.value = EditProfileState()
                    _snackbarMessages.tryEmit("¡Tu perfil de creador se actualizó correctamente!")
                },
                onFailure = { err ->
                    _editProfileState.value = _editProfileState.value.copy(
                        isSaving = false,
                        errorMessage = err.message ?: "No se pudo guardar tu perfil."
                    )
                }
            )
        }
    }

    fun cancelEditProfile() {
        _editProfileState.value = EditProfileState()
    }

    fun oneTapInstallCommunityAddon(addon: CommunityAddon) {
        if (_activeDownload.value != null) return

        viewModelScope.launch {
            try {
                val key = "comm_${addon.id}"
                _activeDownload.value = ActiveDownloadState(
                    key = key,
                    title = addon.title,
                    stageLabel = "Preparando paquete Bedrock…",
                    progress = 0.08f
                )
                val entity = repository.downloadAndSaveCommunityAddon(
                    addon = addon,
                    fetchChunks = { addonId, expectedCount, onChunkProgress ->
                        communityRepository.fetchAddonChunks(addonId, expectedCount, onChunkProgress)
                    },
                    onProgress = { stage, progress ->
                        _activeDownload.value = ActiveDownloadState(
                            key = key,
                            title = addon.title,
                            stageLabel = stage,
                            progress = progress
                        )
                    }
                )
                // Increment community download counter in Firestore (best-effort)
                communityRepository.incrementDownloadCount(addon.id)
                refreshDeviceStatus()
                handlePostDownloadAutoImport(entity)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarMessages.tryEmit(e.message ?: "Error al descargar el addon de la comunidad.")
            } finally {
                _activeDownload.value = null
            }
        }
    }

    fun oneTapInstallCatalogAddon(addon: AddonItem) {
        if (_activeDownload.value != null) return

        viewModelScope.launch {
            try {
                _activeDownload.value = ActiveDownloadState(
                    key = addon.id,
                    title = addon.title,
                    stageLabel = "Iniciando descarga…",
                    progress = 0.05f
                )

                val entity = repository.downloadAndSaveCatalogAddon(addon) { stage, progress ->
                    _activeDownload.value = ActiveDownloadState(
                        key = addon.id,
                        title = addon.title,
                        stageLabel = stage,
                        progress = progress
                    )
                }

                refreshDeviceStatus()
                handlePostDownloadAutoImport(entity)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarMessages.tryEmit(e.message ?: "Error al descargar el addon.")
            } finally {
                _activeDownload.value = null
            }
        }
    }

    fun installFromDirectUrl(rawUrl: String) {
        if (_activeDownload.value != null) return
        val cleaned = rawUrl.trim()
        if (cleaned.isBlank()) {
            _snackbarMessages.tryEmit("Pega una URL directa a un archivo .mcpack, .mcaddon o .mcworld")
            return
        }

        viewModelScope.launch {
            try {
                _activeDownload.value = ActiveDownloadState(
                    key = "direct_url",
                    title = "Descarga desde URL",
                    stageLabel = "Conectando…",
                    progress = 0.08f
                )
                val entity = repository.downloadFromDirectUrl(cleaned) { stage, progress ->
                    _activeDownload.value = ActiveDownloadState(
                        key = "direct_url",
                        title = "Descarga desde URL",
                        stageLabel = stage,
                        progress = progress
                    )
                }
                _urlInput.value = ""
                refreshDeviceStatus()
                handlePostDownloadAutoImport(entity)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarMessages.tryEmit(e.message ?: "No se pudo descargar desde esa URL.")
            } finally {
                _activeDownload.value = null
            }
        }
    }

    fun importLocalPackageUri(uri: Uri) {
        if (_activeDownload.value != null) return

        viewModelScope.launch {
            try {
                _activeDownload.value = ActiveDownloadState(
                    key = "local_import",
                    title = "Importando archivo local",
                    stageLabel = "Leyendo paquete…",
                    progress = 0.15f
                )
                val entity = repository.importLocalUri(uri) { stage, progress ->
                    _activeDownload.value = ActiveDownloadState(
                        key = "local_import",
                        title = "Importando archivo local",
                        stageLabel = stage,
                        progress = progress
                    )
                }
                refreshDeviceStatus()
                handlePostDownloadAutoImport(entity)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarMessages.tryEmit(e.message ?: "Error al importar el archivo local.")
            } finally {
                _activeDownload.value = null
            }
        }
    }

    fun openDownloadedInMinecraft(entity: DownloadedAddonEntity) {
        viewModelScope.launch {
            refreshDeviceStatus()
            val result = repository.launchInMinecraft(entity)
            when (result) {
                LaunchResult.LAUNCHED_MINECRAFT -> {
                    _snackbarMessages.tryEmit("Importando ${entity.fileName} en Minecraft Bedrock…")
                }
                LaunchResult.MINECRAFT_NOT_INSTALLED -> {
                    _pendingInstallDialog.value = InstallFeedbackEvent.ReadyForManualOpen(
                        title = entity.title,
                        fileName = entity.fileName,
                        filePath = entity.filePath,
                        format = PackageFormat.fromExtension(entity.formatExtension),
                        minecraftInstalled = false,
                        autoLaunchEnabled = uiState.value.preferences.autoLaunchMinecraft
                    )
                }
                LaunchResult.FILE_MISSING -> {
                    _snackbarMessages.tryEmit("El archivo local ya no existe. Vuelve a descargarlo.")
                }
                LaunchResult.FAILED -> {
                    _snackbarMessages.tryEmit("No se pudo abrir Minecraft automáticamente. Prueba con 'Abrir con'.")
                }
            }
        }
    }

    private suspend fun handlePostDownloadAutoImport(entity: DownloadedAddonEntity) {
        val autoLaunch = uiState.value.preferences.autoLaunchMinecraft
        val installed = repository.isMinecraftInstalled()
        _minecraftInstalled.value = installed

        if (autoLaunch && installed) {
            val result = repository.launchInMinecraft(entity)
            if (result == LaunchResult.LAUNCHED_MINECRAFT) {
                _snackbarMessages.tryEmit("Abriendo ${entity.fileName} en Minecraft Bedrock…")
                return
            }
        }

        _pendingInstallDialog.value = InstallFeedbackEvent.ReadyForManualOpen(
            title = entity.title,
            fileName = entity.fileName,
            filePath = entity.filePath,
            format = PackageFormat.fromExtension(entity.formatExtension),
            minecraftInstalled = installed,
            autoLaunchEnabled = autoLaunch
        )
    }

    fun dismissPendingInstallDialog() {
        _pendingInstallDialog.value = null
    }

    fun openWithSystemChooser(filePath: String) {
        val opened = repository.openWithChooser(filePath)
        if (!opened) {
            _snackbarMessages.tryEmit("No se encontró ninguna app compatible para abrir este paquete.")
        }
    }

    fun sharePackage(filePath: String, title: String) {
        val shared = repository.sharePackage(filePath, title)
        if (!shared) {
            _snackbarMessages.tryEmit("No se pudo compartir el archivo.")
        }
    }

    fun exportPackage(filePath: String, destinationUri: Uri) {
        viewModelScope.launch {
            val ok = repository.exportPackageToUri(filePath, destinationUri)
            _snackbarMessages.tryEmit(
                if (ok) "Copia guardada correctamente." else "No se pudo guardar la copia."
            )
        }
    }

    fun openMinecraftInPlayStore() {
        val opened = repository.openMinecraftPlayStore()
        if (!opened) {
            _snackbarMessages.tryEmit("No se pudo abrir Google Play.")
        }
    }

    fun inspectPackage(filePath: String) {
        viewModelScope.launch {
            _inspectedPackage.value = repository.inspectPackage(filePath)
        }
    }

    fun dismissPackageInspector() {
        _inspectedPackage.value = null
    }

    fun deleteDownload(entity: DownloadedAddonEntity) {
        viewModelScope.launch {
            repository.deleteDownload(entity)
            refreshDeviceStatus()
            _snackbarMessages.tryEmit("Paquete eliminado: ${entity.fileName}")
        }
    }

    fun clearAllDownloads() {
        viewModelScope.launch {
            repository.clearAllDownloads()
            refreshDeviceStatus()
            _snackbarMessages.tryEmit("Todas las descargas fueron eliminadas.")
        }
    }

    fun setAutoLaunch(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoLaunch(enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun setPreferredBedrockVersion(version: String) {
        viewModelScope.launch { repository.setPreferredBedrockVersion(version) }
    }

    fun openGoogleApkDownloadLink() {
        val url = uiState.value.preferences.googleApkUrl
        val opened = repository.openExternalHttpsUrl(url)
        if (!opened) {
            _snackbarMessages.tryEmit("No se pudo abrir el enlace en el navegador. Verifica que empiece con https://")
        }
    }

    fun openAppInGooglePlay() {
        val opened = repository.openExternalHttpsUrl(
            "https://play.google.com/store/apps/details?id=com.aistudio.bedrockhub.vxmktq"
        )
        if (!opened) {
            _snackbarMessages.tryEmit("No se pudo abrir Google Play en este dispositivo.")
        }
    }

    fun shareGoogleApkLink() {
        val url = uiState.value.preferences.googleApkUrl
        val shared = repository.shareDownloadLink(url)
        if (!shared) {
            _snackbarMessages.tryEmit("No se pudo compartir el enlace de descarga.")
        }
    }

    fun saveGoogleApkUrl(rawUrl: String) {
        val cleaned = rawUrl.trim()
        if (cleaned.isNotEmpty() && !cleaned.startsWith("https://")) {
            _snackbarMessages.tryEmit("El enlace de Google debe empezar por https://")
            return
        }
        viewModelScope.launch {
            repository.setGoogleApkUrl(cleaned)
            _snackbarMessages.tryEmit(
                if (cleaned.isEmpty()) "Enlace de descarga restablecido." else "Enlace de Google APK guardado."
            )
        }
    }

    private companion object {
        const val TAG = "BedrockViewModel"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
