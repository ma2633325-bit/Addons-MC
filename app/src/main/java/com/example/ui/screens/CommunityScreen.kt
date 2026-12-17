package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.installer.BedrockPackageEngine
import com.example.data.media.rememberBase64ImageBitmap
import com.example.data.remote.CommunityAddon
import com.example.data.remote.CommunityFeedState
import com.example.data.remote.CreatorProfile
import com.example.ui.components.FormatBadge
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.viewmodel.BedrockUiState

@Composable
fun CommunityScreen(
    uiState: BedrockUiState,
    onOpenUploadSheet: () -> Unit,
    onEditMyProfile: () -> Unit,
    onInstallCommunityAddon: (CommunityAddon) -> Unit,
    onToggleLikeAddon: (CommunityAddon) -> Unit,
    onToggleFollowCreator: (creatorId: String, creatorName: String) -> Unit,
    onEditAddonPhotos: (CommunityAddon) -> Unit,
    onDeleteCommunityAddon: (CommunityAddon) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var pendingDeleteAddon by remember { mutableStateOf<CommunityAddon?>(null) }
    var detailAddonId by remember { mutableStateOf<String?>(null) }
    var selectedCreator by remember { mutableStateOf<Pair<String, String>?>(null) }
    var lightboxState by remember { mutableStateOf<Pair<List<GalleryMediaSlide>, Int>?>(null) }

    val allAddons = (uiState.communityFeed as? CommunityFeedState.Success)?.addons.orEmpty()
    val detailAddon = detailAddonId?.let { id -> allAddons.firstOrNull { it.id == id } }

    if (pendingDeleteAddon != null) {
        val target = pendingDeleteAddon!!
        AlertDialog(
            onDismissRequest = { pendingDeleteAddon = null },
            title = { Text("¿Eliminar publicación?") },
            text = {
                Text("Se retirará \"${target.title}\" del catálogo comunitario. Los jugadores que ya lo descargaron conservarán su copia.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteAddon = null
                        onDeleteCommunityAddon(target)
                    },
                    modifier = Modifier.testTag("confirm_delete_community_addon")
                ) {
                    Text("Eliminar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteAddon = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (detailAddon != null) {
        val selected = detailAddon
        val downloadKey = "comm_${selected.id}"
        val isInstalling = uiState.activeDownload?.key == downloadKey
        val isDownloaded = uiState.downloadedByCatalogId.containsKey(downloadKey)
        val isAuthor = selected.authorId == uiState.currentUserId
        val isLiked = uiState.likedAddonIds.contains(selected.id)
        val isFollowingCreator = uiState.followedCreatorIds.contains(selected.authorId)
        val creatorFollowerCount = uiState.followerCountByCreatorId[selected.authorId] ?: 0

        val creatorProfile = uiState.creatorProfilesById[selected.authorId]
        val resolvedCreatorName = creatorProfile?.displayName?.takeIf { it.isNotBlank() } ?: selected.authorName

        CommunityAddonDetailBottomSheet(
            addon = selected,
            creatorProfile = creatorProfile,
            isAuthor = isAuthor,
            isLiked = isLiked,
            isFollowingCreator = isFollowingCreator,
            creatorFollowerCount = creatorFollowerCount,
            isDownloaded = isDownloaded,
            isInstalling = isInstalling,
            installProgress = if (isInstalling) uiState.activeDownload?.progress ?: 0f else 0f,
            onCreatorClick = {
                detailAddonId = null
                selectedCreator = selected.authorId to resolvedCreatorName
            },
            onToggleFollowCreator = {
                onToggleFollowCreator(selected.authorId, resolvedCreatorName)
            },
            onToggleLike = { onToggleLikeAddon(selected) },
            onEditPhotosClick = {
                detailAddonId = null
                onEditAddonPhotos(selected)
            },
            onOpenPhotoLightbox = { slides, index ->
                lightboxState = slides to index
            },
            onInstallClick = { onInstallCommunityAddon(selected) },
            onDismiss = { detailAddonId = null }
        )
    }

    if (selectedCreator != null) {
        val (creatorId, creatorName) = selectedCreator!!
        val creatorProfile = uiState.creatorProfilesById[creatorId]
        val resolvedCreatorName = creatorProfile?.displayName?.takeIf { it.isNotBlank() } ?: creatorName
        val creatorAddons = allAddons.filter { it.authorId == creatorId }
        val isCurrentUser = creatorId == uiState.currentUserId
        val isFollowing = uiState.followedCreatorIds.contains(creatorId)
        val followerCount = uiState.followerCountByCreatorId[creatorId] ?: 0
        val followingCount = uiState.followingCountByCreatorId[creatorId] ?: 0

        CreatorProfileBottomSheet(
            creatorId = creatorId,
            creatorName = resolvedCreatorName,
            creatorProfile = creatorProfile,
            isCurrentUser = isCurrentUser,
            isFollowing = isFollowing,
            followerCount = followerCount,
            followingCount = followingCount,
            creatorAddons = creatorAddons,
            likedAddonIds = uiState.likedAddonIds,
            downloadedKeys = uiState.downloadedByCatalogId.keys,
            activeDownloadKey = uiState.activeDownload?.key,
            activeDownloadProgress = uiState.activeDownload?.progress ?: 0f,
            onEditMyProfile = {
                selectedCreator = null
                onEditMyProfile()
            },
            onToggleFollow = { onToggleFollowCreator(creatorId, resolvedCreatorName) },
            onToggleLike = onToggleLikeAddon,
            onOpenAddonDetail = { addon ->
                selectedCreator = null
                detailAddonId = addon.id
            },
            onEditAddonPhotos = { addon ->
                selectedCreator = null
                onEditAddonPhotos(addon)
            },
            onInstallAddon = onInstallCommunityAddon,
            onDismiss = { selectedCreator = null }
        )
    }

    if (lightboxState != null) {
        CommunityPhotoLightboxDialog(
            slides = lightboxState!!.first,
            initialIndex = lightboxState!!.second,
            onDismiss = { lightboxState = null }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("community_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + My Profile + Publish CTA
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Comunidad",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Addons y mods para Minecraft Bedrock",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                selectedCreator = uiState.currentUserId to uiState.currentUserDisplayName
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("open_my_creator_profile_btn"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Person,
                                contentDescription = "Mi perfil de creador",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Perfil")
                        }

                        Button(
                            onClick = onOpenUploadSheet,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("open_upload_addon_btn"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Subir")
                        }
                    }
                }

                val totalCount = allAddons.size
                val myCount = allAddons.count { it.authorId == uiState.currentUserId }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("community_tab_all")
                    ) {
                        Text("Explorar ($totalCount)")
                    }
                    SegmentedButton(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("community_tab_mine")
                    ) {
                        Text("Mis subidas ($myCount)")
                    }
                }
            }
        }

        when (val feed = uiState.communityFeed) {
            is CommunityFeedState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "Cargando addons de la comunidad…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            is CommunityFeedState.Error -> {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = feed.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            is CommunityFeedState.Success -> {
                val displayed = if (selectedTab == 0) {
                    feed.addons
                } else {
                    feed.addons.filter { it.authorId == uiState.currentUserId }
                }

                if (displayed.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Public,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(46.dp)
                                )
                                Text(
                                    text = if (selectedTab == 0) {
                                        "Sé el primero en publicar un addon"
                                    } else {
                                        "Todavía no has subido addons"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Comparte tu archivo .mcpack, .mcaddon o .mcworld con cualquier portada y fotos de tu galería para que otros jugadores lo instalen y te sigan.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Button(
                                    onClick = onOpenUploadSheet,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("empty_upload_addon_btn")
                                ) {
                                    Icon(imageVector = Icons.Filled.CloudUpload, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Subir mi primer addon")
                                }
                            }
                        }
                    }
                } else {
                    items(displayed, key = { it.id }) { addon ->
                        val downloadKey = "comm_${addon.id}"
                        val isInstalling = uiState.activeDownload?.key == downloadKey
                        val isDownloaded = uiState.downloadedByCatalogId.containsKey(downloadKey)
                        val isAuthor = addon.authorId == uiState.currentUserId
                        val isLiked = uiState.likedAddonIds.contains(addon.id)
                        val isFollowingCreator = uiState.followedCreatorIds.contains(addon.authorId)
                        val creatorFollowers = uiState.followerCountByCreatorId[addon.authorId] ?: 0

                        val creatorProfile = uiState.creatorProfilesById[addon.authorId]
                        val resolvedAuthorName = creatorProfile?.displayName?.takeIf { it.isNotBlank() } ?: addon.authorName

                        CommunityAddonCard(
                            addon = addon,
                            creatorProfile = creatorProfile,
                            resolvedAuthorName = resolvedAuthorName,
                            isAuthor = isAuthor,
                            isLiked = isLiked,
                            isFollowingCreator = isFollowingCreator,
                            creatorFollowerCount = creatorFollowers,
                            isDownloaded = isDownloaded,
                            isInstalling = isInstalling,
                            installProgress = if (isInstalling) uiState.activeDownload?.progress ?: 0f else 0f,
                            onCardClick = { detailAddonId = addon.id },
                            onCreatorClick = { selectedCreator = addon.authorId to resolvedAuthorName },
                            onToggleFollowCreator = {
                                onToggleFollowCreator(addon.authorId, resolvedAuthorName)
                            },
                            onToggleLike = { onToggleLikeAddon(addon) },
                            onEditPhotosClick = { onEditAddonPhotos(addon) },
                            onScreenshotClick = { index ->
                                val slides = buildAddonGallerySlides(addon)
                                // Index 0 is Cover, so screenshot index maps to index + 1
                                lightboxState = slides to (index + 1).coerceIn(0, slides.lastIndex)
                            },
                            onInstallClick = { onInstallCommunityAddon(addon) },
                            onDeleteClick = { pendingDeleteAddon = addon }
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(84.dp)) }
    }
}

@Composable
private fun CommunityAddonCard(
    addon: CommunityAddon,
    creatorProfile: CreatorProfile?,
    resolvedAuthorName: String,
    isAuthor: Boolean,
    isLiked: Boolean,
    isFollowingCreator: Boolean,
    creatorFollowerCount: Int,
    isDownloaded: Boolean,
    isInstalling: Boolean,
    installProgress: Float,
    onCardClick: () -> Unit,
    onCreatorClick: () -> Unit,
    onToggleFollowCreator: () -> Unit,
    onToggleLike: () -> Unit,
    onEditPhotosClick: () -> Unit,
    onScreenshotClick: (Int) -> Unit,
    onInstallClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val format = addon.resolvedFormat()
    val category = addon.resolvedCategory()
    val isDirectCloud = addon.isDirectCloudPackage()
    val totalPhotosCount = 1 + addon.screenshotBase64List.count { it.isNotBlank() }

    Card(
        onClick = onCardClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("community_card_${addon.id}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 8.5f)
            ) {
                CommunityAddonCoverImage(
                    addon = addon,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0x55120B21), Color.Transparent, Color(0xCC120B21))
                            )
                        )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp)
                        .align(Alignment.TopStart),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FormatBadge(format = format)
                    Surface(
                        color = Color(0xBB120B21),
                        contentColor = Color.White,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (isDirectCloud) Icons.Filled.CloudDone else Icons.Filled.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (isDirectCloud) "Nube directa" else "Enlace HTTPS",
                                style = MonoBadgeTextStyle
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isAuthor) {
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onEditPhotosClick)
                                .testTag("card_cover_edit_pill_${addon.id}"),
                            color = Color(0xCC5B21B6),
                            contentColor = Color.White,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AddPhotoAlternate,
                                    contentDescription = "Cambiar portada",
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Cambiar portada",
                                    style = MonoBadgeTextStyle
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onCardClick)
                            .testTag("card_open_gallery_pill_${addon.id}"),
                        color = Color(0xCC120B21),
                        contentColor = Color.White,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoLibrary,
                                contentDescription = "Ver todas las fotos del addon",
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (totalPhotosCount > 1) "Ver $totalPhotosCount fotos" else "Ver detalles",
                                style = MonoBadgeTextStyle
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Clickable Creator Bar + Avatar + Follow Pill (allows self-follow too)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onCreatorClick)
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                            .testTag("card_creator_btn_${addon.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CreatorAvatarCircle(
                            displayName = resolvedAuthorName,
                            avatarBase64 = creatorProfile?.avatarBase64,
                            size = 32.dp
                        )
                        Column {
                            Text(
                                text = if (isAuthor) "$resolvedAuthorName (Tú)" else resolvedAuthorName,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$creatorFollowerCount seguidores · Ver creador",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    TextButton(
                        onClick = onToggleFollowCreator,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("card_follow_btn_${addon.id}")
                    ) {
                        Icon(
                            imageVector = if (isFollowingCreator) Icons.Filled.Check else Icons.Filled.PersonAdd,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = when {
                                isFollowingCreator -> "Siguiendo"
                                isAuthor -> "Seguirme"
                                else -> "Seguir"
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = addon.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${category.label} · v${addon.bedrockVersion}",
                            style = MonoBadgeTextStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (isAuthor) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onEditPhotosClick,
                                modifier = Modifier.testTag("edit_comm_photos_btn_${addon.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AddPhotoAlternate,
                                    contentDescription = "Editar portada y fotos",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = onDeleteClick,
                                modifier = Modifier.testTag("delete_comm_btn_${addon.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Eliminar publicación",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                Text(
                    text = addon.tagline,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                // Addon photos strip
                if (addon.screenshotBase64List.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        itemsIndexed(addon.screenshotBase64List) { idx, shotBase64 ->
                            val shotBitmap by rememberBase64ImageBitmap(shotBase64)
                            Surface(
                                modifier = Modifier
                                    .width(120.dp)
                                    .height(74.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onScreenshotClick(idx) }
                                    .testTag("comm_card_shot_${addon.id}_$idx"),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                if (shotBitmap != null) {
                                    Image(
                                        bitmap = shotBitmap!!,
                                        contentDescription = "Foto ${idx + 1} de ${addon.title}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = onToggleLike,
                            modifier = Modifier.testTag("like_comm_btn_${addon.id}")
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = if (isLiked) "Quitar like" else "Dar like",
                                tint = if (isLiked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${addon.likeCount}",
                            style = MonoBadgeTextStyle,
                            color = if (isLiked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val sizeText = if (addon.fileSizeBytes > 0L) {
                            " · ${BedrockPackageEngine.formatBytes(addon.fileSizeBytes)}"
                        } else {
                            ""
                        }
                        Text(
                            text = "${addon.downloadCount} desc.$sizeText",
                            style = MonoBadgeTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    FilledTonalButton(
                        onClick = onInstallClick,
                        enabled = !isInstalling,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("install_comm_btn_${addon.id}"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = if (isDownloaded) Icons.Filled.OpenInNew else Icons.Filled.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                isInstalling -> "${(installProgress * 100).toInt()}%"
                                isDownloaded -> "Abrir"
                                else -> "Instalar"
                            }
                        )
                    }
                }

                if (isInstalling) {
                    LinearProgressIndicator(
                        progress = { installProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }
    }
}
