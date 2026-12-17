package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.media.AddonImageProcessor
import com.example.ui.auth.signOutGoogle
import com.example.ui.components.ActiveDownloadBanner
import com.example.ui.components.InstallReadyBottomSheet
import com.example.ui.components.PackageInspectorBottomSheet
import com.example.ui.screens.AddonDetailScreen
import com.example.ui.screens.BedrockAiAssistantSheet
import com.example.ui.screens.CommunityScreen
import com.example.ui.screens.EditAddonPhotosBottomSheet
import com.example.ui.screens.EditProfileBottomSheet
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.QuickInstallerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.UploadAddonBottomSheet
import com.example.ui.viewmodel.BedrockAiViewModel
import com.example.ui.viewmodel.BedrockViewModel
import kotlinx.coroutines.flow.collectLatest

private enum class TopDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    EXPLORE("explore", R.string.nav_explore, Icons.Filled.Explore, Icons.Outlined.Explore),
    COMMUNITY("community", R.string.nav_community, Icons.Filled.Public, Icons.Outlined.Public),
    INSTALLER("installer", R.string.nav_installer, Icons.Filled.Bolt, Icons.Outlined.Bolt),
    LIBRARY("library", R.string.nav_library, Icons.Filled.DownloadDone, Icons.Outlined.DownloadDone),
    SETTINGS("settings", R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings)
}

@Composable
fun BedrockHubApp(
    viewModel: BedrockViewModel,
    aiViewModel: BedrockAiViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val aiChatState by aiViewModel.chatState.collectAsStateWithLifecycle()
    val aiDraftState by aiViewModel.listingDraftState.collectAsStateWithLifecycle()
    val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentTab by rememberSaveable { mutableStateOf(TopDestination.EXPLORE) }
    var selectedAddonId by rememberSaveable { mutableStateOf<String?>(null) }
    var showUploadSheet by rememberSaveable { mutableStateOf(false) }
    var showAiAssistantSheet by rememberSaveable { mutableStateOf(false) }
    var pendingExportFilePath by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Zero-permission SAF picker for immediate local 1-tap import
    val localPackagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importLocalPackageUri(uri)
        }
    }

    // Zero-permission SAF picker for staging a community addon upload
    val uploadStagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.stagePackageForUpload(uri)
        }
    }

    // Zero-permission Android Photo Picker for custom cover photo
    val coverPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.stageCoverPhoto(context, uri)
        }
    }

    // Zero-permission SAF image file picker (Downloads, Drive, Files) for cover photo
    val coverFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.stageCoverPhoto(context, uri)
        }
    }

    // Zero-permission Android Photo Picker for addon preview photos (up to 6)
    val screenshotsPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(
            maxItems = AddonImageProcessor.MAX_SCREENSHOT_COUNT
        )
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addStagedScreenshots(context, uris)
        }
    }

    // Zero-permission SAF multi-image picker (Downloads, Drive, Files) for addon photos
    val screenshotsFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addStagedScreenshots(context, uris)
        }
    }

    // Zero-permission Android Photo Picker for editing cover photo of an already published addon
    val editCoverPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.stageEditCoverPhoto(context, uri)
        }
    }

    // Zero-permission SAF image file picker for editing cover photo of an already published addon
    val editCoverFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.stageEditCoverPhoto(context, uri)
        }
    }

    // Zero-permission Android Photo Picker for editing photos of an already published addon
    val editScreenshotsPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(
            maxItems = AddonImageProcessor.MAX_SCREENSHOT_COUNT
        )
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addEditScreenshots(context, uris)
        }
    }

    // Zero-permission SAF multi-image picker for editing photos of an already published addon
    val editScreenshotsFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addEditScreenshots(context, uris)
        }
    }

    // Zero-permission Android Photo Picker for profile avatar photo
    val profileAvatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.stageProfileAvatar(context, uri)
        }
    }

    // Zero-permission SAF image file picker for profile avatar photo
    val profileAvatarFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.stageProfileAvatar(context, uri)
        }
    }

    // Zero-permission SAF exporter to save a copy of any downloaded package
    val exportPackageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { destUri ->
        val srcPath = pendingExportFilePath
        pendingExportFilePath = null
        if (destUri != null && srcPath != null) {
            viewModel.exportPackage(srcPath, destUri)
        }
    }

    // Return to Explore tab on system back when viewing another top-level tab
    if (selectedAddonId == null && currentTab != TopDestination.EXPLORE) {
        BackHandler {
            currentTab = TopDestination.EXPLORE
        }
    }

    val selectedAddon = selectedAddonId?.let { id ->
        uiState.catalog.firstOrNull { it.id == id }
    }

    if (selectedAddon != null) {
        AddonDetailScreen(
            addon = selectedAddon,
            downloadedEntity = uiState.downloadedByCatalogId[selectedAddon.id],
            isFavorite = uiState.favoriteIds.contains(selectedAddon.id),
            activeDownload = uiState.activeDownload,
            onBack = { selectedAddonId = null },
            onToggleFavorite = { viewModel.toggleFavorite(selectedAddon.id) },
            onInstallClick = { viewModel.oneTapInstallCatalogAddon(selectedAddon) },
            onOpenInMinecraft = { viewModel.openDownloadedInMinecraft(it) },
            onInspectPackage = { viewModel.inspectPackage(it) },
            onSharePackage = { path, title -> viewModel.sharePackage(path, title) }
        )
    } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavigationRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            TopDestination.entries.forEach { dest ->
                                val selected = currentTab == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = dest },
                                    modifier = Modifier.testTag("nav_${dest.route}"),
                                    icon = {
                                        NavDestinationIcon(
                                            destination = dest,
                                            selected = selected,
                                            downloadCount = uiState.downloadedAddons.size
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            TopDestination.entries.forEach { dest ->
                                val selected = currentTab == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = dest },
                                    modifier = Modifier.testTag("rail_${dest.route}"),
                                    icon = {
                                        NavDestinationIcon(
                                            destination = dest,
                                            selected = selected,
                                            downloadCount = uiState.downloadedAddons.size
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 980.dp)
                        ) {
                            when (currentTab) {
                                TopDestination.EXPLORE -> ExploreScreen(
                                    uiState = uiState,
                                    onSearchChanged = viewModel::onSearchQueryChanged,
                                    onCategorySelected = viewModel::onCategorySelected,
                                    onFormatSelected = viewModel::onFormatSelected,
                                    onClearFilters = viewModel::clearAllFilters,
                                    onAddonClick = { selectedAddonId = it.id },
                                    onInstallClick = { addon ->
                                        val existing = uiState.downloadedByCatalogId[addon.id]
                                        if (existing != null) {
                                            viewModel.openDownloadedInMinecraft(existing)
                                        } else {
                                            viewModel.oneTapInstallCatalogAddon(addon)
                                        }
                                    },
                                    onFavoriteClick = { viewModel.toggleFavorite(it.id) },
                                    onStatusClick = { currentTab = TopDestination.SETTINGS },
                                    onOpenAiAssistant = { showAiAssistantSheet = true }
                                )

                                TopDestination.COMMUNITY -> CommunityScreen(
                                    uiState = uiState,
                                    onOpenUploadSheet = { showUploadSheet = true },
                                    onEditMyProfile = viewModel::openEditProfile,
                                    onInstallCommunityAddon = { commAddon ->
                                        val existing = uiState.downloadedByCatalogId["comm_${commAddon.id}"]
                                        if (existing != null) {
                                            viewModel.openDownloadedInMinecraft(existing)
                                        } else {
                                            viewModel.oneTapInstallCommunityAddon(commAddon)
                                        }
                                    },
                                    onToggleLikeAddon = viewModel::toggleCommunityAddonLike,
                                    onToggleFollowCreator = viewModel::toggleCreatorFollow,
                                    onEditAddonPhotos = viewModel::startEditingAddonPhotos,
                                    onDeleteCommunityAddon = viewModel::deleteCommunityAddon
                                )

                                TopDestination.INSTALLER -> QuickInstallerScreen(
                                    urlInput = urlInput,
                                    minecraftInstalled = uiState.minecraftInstalled,
                                    autoLaunchEnabled = uiState.preferences.autoLaunchMinecraft,
                                    activeDownload = uiState.activeDownload,
                                    onUrlChanged = viewModel::onUrlInputChanged,
                                    onPickLocalFile = {
                                        localPackagePicker.launch(arrayOf("*/*"))
                                    },
                                    onInstallFromUrl = {
                                        viewModel.installFromDirectUrl(urlInput)
                                    }
                                )

                                TopDestination.LIBRARY -> LibraryScreen(
                                    uiState = uiState,
                                    onOpenInMinecraft = viewModel::openDownloadedInMinecraft,
                                    onInspectPackage = { viewModel.inspectPackage(it.filePath) },
                                    onExportPackage = { entity ->
                                        pendingExportFilePath = entity.filePath
                                        exportPackageLauncher.launch(entity.fileName)
                                    },
                                    onSharePackage = { entity ->
                                        viewModel.sharePackage(entity.filePath, entity.title)
                                    },
                                    onDeletePackage = viewModel::deleteDownload,
                                    onAddonClick = { selectedAddonId = it.id },
                                    onInstallCatalogAddon = { addon ->
                                        val existing = uiState.downloadedByCatalogId[addon.id]
                                        if (existing != null) {
                                            viewModel.openDownloadedInMinecraft(existing)
                                        } else {
                                            viewModel.oneTapInstallCatalogAddon(addon)
                                        }
                                    },
                                    onToggleFavorite = { viewModel.toggleFavorite(it.id) },
                                    onExploreClick = { currentTab = TopDestination.EXPLORE }
                                )

                                TopDestination.SETTINGS -> SettingsScreen(
                                    uiState = uiState,
                                    onEditMyProfile = viewModel::openEditProfile,
                                    onAutoLaunchChanged = viewModel::setAutoLaunch,
                                    onThemeModeSelected = viewModel::setThemeMode,
                                    onPreferredVersionSelected = viewModel::setPreferredBedrockVersion,
                                    onRefreshStatus = viewModel::refreshDeviceStatus,
                                    onOpenPlayStore = viewModel::openMinecraftInPlayStore,
                                    onOpenGoogleApkLink = viewModel::openGoogleApkDownloadLink,
                                    onOpenAppInGooglePlay = viewModel::openAppInGooglePlay,
                                    onShareGoogleApkLink = viewModel::shareGoogleApkLink,
                                    onSaveGoogleApkUrl = viewModel::saveGoogleApkUrl,
                                    onClearAllDownloads = viewModel::clearAllDownloads,
                                    onSignOut = {
                                        signOutGoogle(
                                            credentialManager = credentialManager,
                                            scope = scope
                                        )
                                    }
                                )
                            }

                            ActiveDownloadBanner(
                                activeDownload = uiState.activeDownload,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showUploadSheet) {
        UploadAddonBottomSheet(
            stagedPackage = uiState.stagedUploadPackage,
            stagedCoverPhotoBase64 = uiState.stagedCoverPhotoBase64,
            stagedScreenshotsBase64 = uiState.stagedScreenshotsBase64,
            isStagingFile = uiState.isStagingUploadFile,
            isProcessingPhotos = uiState.isProcessingUploadPhotos,
            isPublishing = uiState.isPublishingAddon,
            uploadProgressStage = uiState.uploadProgressStage,
            uploadProgress = uiState.uploadProgress,
            uploadErrorMessage = uiState.uploadErrorMessage,
            onClearUploadError = viewModel::clearUploadError,
            onPickPackageFile = { uploadStagePicker.launch(arrayOf("*/*")) },
            onClearStagedFile = viewModel::clearStagedUploadPackage,
            onPickCoverPhoto = {
                coverPhotoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onPickCoverFromFiles = {
                coverFilePicker.launch(arrayOf("image/*"))
            },
            onClearCoverPhoto = viewModel::clearStagedCoverPhoto,
            onPickScreenshots = {
                screenshotsPhotoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onPickScreenshotsFromFiles = {
                screenshotsFilePicker.launch(arrayOf("image/*"))
            },
            onRemoveScreenshot = viewModel::removeStagedScreenshot,
            aiDraftState = aiDraftState,
            onGenerateAiListing = aiViewModel::generateAddonListingDraft,
            onConsumeAiDraft = aiViewModel::consumeListingDraft,
            onDismiss = {
                viewModel.clearUploadError()
                aiViewModel.consumeListingDraft()
                showUploadSheet = false
            },
            onPublish = { title, tagline, description, category, format, version, coverKey, directUrl ->
                viewModel.publishCommunityAddon(
                    title = title,
                    tagline = tagline,
                    description = description,
                    category = category,
                    format = format,
                    bedrockVersion = version,
                    coverKey = coverKey,
                    directUrl = directUrl,
                    onSuccess = { showUploadSheet = false }
                )
            }
        )
    }

    if (showAiAssistantSheet) {
        val catalogSummary = remember(uiState.catalog) {
            uiState.catalog.take(12).joinToString("; ") {
                "${it.title} (${it.category.label}, ${it.format.extension})"
            }
        }
        BedrockAiAssistantSheet(
            chatState = aiChatState,
            onSendPrompt = { prompt -> aiViewModel.sendChatPrompt(prompt, catalogSummary) },
            onClearChat = aiViewModel::clearChatHistory,
            onDismissError = aiViewModel::dismissChatError,
            onDismiss = { showAiAssistantSheet = false }
        )
    }

    val editingTarget = uiState.editingAddonPhotosTarget
    if (editingTarget != null) {
        EditAddonPhotosBottomSheet(
            addon = editingTarget,
            selectedCoverKey = uiState.editingCoverKey,
            coverPhotoBase64 = uiState.editingCoverPhotoBase64,
            screenshotsBase64 = uiState.editingScreenshotsBase64,
            isProcessingPhotos = uiState.isProcessingEditPhotos,
            isSaving = uiState.isSavingEditedPhotos,
            errorMessage = uiState.editPhotosErrorMessage,
            onSelectCoverKey = viewModel::selectEditCoverKey,
            onPickCoverPhoto = {
                editCoverPhotoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onPickCoverFromFiles = {
                editCoverFilePicker.launch(arrayOf("image/*"))
            },
            onClearCoverPhoto = viewModel::clearEditCoverPhoto,
            onPickScreenshots = {
                editScreenshotsPhotoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onPickScreenshotsFromFiles = {
                editScreenshotsFilePicker.launch(arrayOf("image/*"))
            },
            onRemoveScreenshot = viewModel::removeEditScreenshot,
            onSave = viewModel::saveEditedAddonPhotos,
            onDismiss = viewModel::cancelEditingAddonPhotos
        )
    }

    if (uiState.isEditingProfile) {
        val currentProfile = uiState.currentUserProfile
        EditProfileBottomSheet(
            initialDisplayName = uiState.currentUserDisplayName,
            initialBio = currentProfile?.bio.orEmpty(),
            initialGamertag = currentProfile?.gamertag.orEmpty(),
            avatarBase64 = uiState.editingProfileAvatarBase64,
            isProcessingAvatar = uiState.isProcessingProfileAvatar,
            isSaving = uiState.isSavingProfile,
            errorMessage = uiState.editProfileErrorMessage,
            onPickAvatarPhoto = {
                profileAvatarPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onPickAvatarFromFiles = {
                profileAvatarFilePicker.launch(arrayOf("image/*"))
            },
            onClearAvatarPhoto = viewModel::clearProfileAvatar,
            onSave = { name, bio, gamertag ->
                viewModel.saveProfileEdits(name, bio, gamertag)
            },
            onDismiss = viewModel::cancelEditProfile
        )
    }

    val pendingDialog = uiState.pendingInstallDialog
    if (pendingDialog != null) {
        InstallReadyBottomSheet(
            event = pendingDialog,
            onDismiss = viewModel::dismissPendingInstallDialog,
            onOpenChooser = {
                viewModel.dismissPendingInstallDialog()
                viewModel.openWithSystemChooser(pendingDialog.filePath)
            },
            onInspect = {
                viewModel.dismissPendingInstallDialog()
                viewModel.inspectPackage(pendingDialog.filePath)
            },
            onExport = {
                viewModel.dismissPendingInstallDialog()
                pendingExportFilePath = pendingDialog.filePath
                exportPackageLauncher.launch(pendingDialog.fileName)
            },
            onShare = {
                viewModel.dismissPendingInstallDialog()
                viewModel.sharePackage(pendingDialog.filePath, pendingDialog.title)
            },
            onOpenPlayStore = {
                viewModel.dismissPendingInstallDialog()
                viewModel.openMinecraftInPlayStore()
            }
        )
    }

    val inspected = uiState.inspectedPackage
    if (inspected != null) {
        PackageInspectorBottomSheet(
            inspection = inspected,
            onDismiss = viewModel::dismissPackageInspector
        )
    }
}

@Composable
private fun NavDestinationIcon(
    destination: TopDestination,
    selected: Boolean,
    downloadCount: Int
) {
    val icon = if (selected) destination.selectedIcon else destination.unselectedIcon
    if (destination == TopDestination.LIBRARY && downloadCount > 0) {
        BadgedBox(
            badge = {
                Badge { Text(downloadCount.coerceAtMost(99).toString()) }
            }
        ) {
            Icon(imageVector = icon, contentDescription = null)
        }
    } else {
        Icon(imageVector = icon, contentDescription = null)
    }
}
