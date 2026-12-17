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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.media.AddonImageProcessor
import com.example.data.media.rememberBase64ImageBitmap
import com.example.data.remote.CommunityAddon
import com.example.data.remote.CoverArtOption
import com.example.data.remote.CreatorProfile
import com.example.ui.components.FormatBadge
import com.example.ui.theme.MonoBadgeTextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorProfileBottomSheet(
    creatorId: String,
    creatorName: String,
    creatorProfile: CreatorProfile?,
    isCurrentUser: Boolean,
    isFollowing: Boolean,
    followerCount: Int,
    followingCount: Int,
    creatorAddons: List<CommunityAddon>,
    likedAddonIds: Set<String>,
    downloadedKeys: Set<String>,
    activeDownloadKey: String?,
    activeDownloadProgress: Float,
    onEditMyProfile: () -> Unit,
    onToggleFollow: () -> Unit,
    onToggleLike: (CommunityAddon) -> Unit,
    onOpenAddonDetail: (CommunityAddon) -> Unit,
    onEditAddonPhotos: (CommunityAddon) -> Unit,
    onInstallAddon: (CommunityAddon) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val totalLikes = creatorAddons.sumOf { it.likeCount }
    val totalDownloads = creatorAddons.sumOf { it.downloadCount }
    val resolvedName = creatorProfile?.displayName?.takeIf { it.isNotBlank() } ?: creatorName
    val bio = creatorProfile?.bio?.trim().orEmpty()
    val gamertag = creatorProfile?.gamertag?.trim().orEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("creator_profile_sheet"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Creator Header Banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CreatorAvatarCircle(
                            displayName = resolvedName,
                            avatarBase64 = creatorProfile?.avatarBase64,
                            size = 62.dp
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isCurrentUser) "$resolvedName (Tú)" else resolvedName,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (gamertag.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SportsEsports,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = gamertag,
                                        style = MonoBadgeTextStyle,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else {
                                Text(
                                    text = if (isCurrentUser) {
                                        "Tu perfil de creador Bedrock"
                                    } else {
                                        "Creador de addons y mods Bedrock"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_creator_profile_btn")
                        ) {
                            Icon(imageVector = Icons.Filled.Close, contentDescription = "Cerrar perfil")
                        }
                    }

                    if (bio.isNotEmpty()) {
                        Text(
                            text = bio,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Metrics row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CreatorMetricPill(
                            value = followerCount.toString(),
                            label = "Seguidores",
                            modifier = Modifier.weight(1f)
                        )
                        CreatorMetricPill(
                            value = followingCount.toString(),
                            label = "Siguiendo",
                            modifier = Modifier.weight(1f)
                        )
                        CreatorMetricPill(
                            value = creatorAddons.size.toString(),
                            label = "Addons",
                            modifier = Modifier.weight(1f)
                        )
                        CreatorMetricPill(
                            value = totalLikes.toString(),
                            label = "Likes",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Edit Profile button when viewing your own profile
                    if (isCurrentUser) {
                        FilledTonalButton(
                            onClick = onEditMyProfile,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("creator_profile_edit_me_btn"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Editar mi perfil")
                        }
                    }

                    // Follow / Unfollow button (explicitly supports self-follow too)
                    if (isFollowing) {
                        OutlinedButton(
                            onClick = onToggleFollow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("creator_profile_follow_btn"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isCurrentUser) "Te sigues a ti mismo" else "Siguiendo")
                        }
                    } else {
                        Button(
                            onClick = onToggleFollow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("creator_profile_follow_btn"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PersonAdd,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isCurrentUser) "Seguirme a mí mismo" else "Seguir creador")
                        }
                    }

                    if (totalDownloads > 0L) {
                        Text(
                            text = "$totalDownloads descargas totales en la comunidad",
                            style = MonoBadgeTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Creator's published addons list
            Text(
                text = "Addons publicados (${creatorAddons.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (creatorAddons.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Text(
                        text = "Este creador todavía no tiene addons visibles.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    creatorAddons.forEach { addon ->
                        val downloadKey = "comm_${addon.id}"
                        val isLiked = likedAddonIds.contains(addon.id)
                        val isDownloaded = downloadedKeys.contains(downloadKey)
                        val isInstalling = activeDownloadKey == downloadKey

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onOpenAddonDetail(addon) }
                                .testTag("creator_addon_row_${addon.id}"),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(96.dp)
                                            .height(64.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    ) {
                                        CommunityAddonCoverImage(
                                            addon = addon,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = addon.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            FormatBadge(format = addon.resolvedFormat())
                                            Text(
                                                text = "v${addon.bedrockVersion}",
                                                style = MonoBadgeTextStyle,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = { onToggleLike(addon) },
                                            modifier = Modifier.testTag("creator_row_like_${addon.id}")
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

                                        if (isCurrentUser) {
                                            IconButton(
                                                onClick = { onEditAddonPhotos(addon) },
                                                modifier = Modifier.testTag("creator_row_edit_photos_${addon.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Edit,
                                                    contentDescription = "Cambiar portada y fotos",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }

                                    FilledTonalButton(
                                        onClick = { onInstallAddon(addon) },
                                        enabled = !isInstalling,
                                        modifier = Modifier.height(48.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isDownloaded) Icons.Filled.OpenInNew else Icons.Filled.Download,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = when {
                                                isInstalling -> "${(activeDownloadProgress * 100).toInt()}%"
                                                isDownloaded -> "Abrir"
                                                else -> "Instalar"
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatorMetricPill(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditAddonPhotosBottomSheet(
    addon: CommunityAddon,
    selectedCoverKey: String,
    coverPhotoBase64: String?,
    screenshotsBase64: List<String>,
    isProcessingPhotos: Boolean,
    isSaving: Boolean,
    errorMessage: String?,
    onSelectCoverKey: (String) -> Unit,
    onPickCoverPhoto: () -> Unit,
    onPickCoverFromFiles: () -> Unit,
    onClearCoverPhoto: () -> Unit,
    onPickScreenshots: () -> Unit,
    onPickScreenshotsFromFiles: () -> Unit,
    onRemoveScreenshot: (Int) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val customCoverBitmap by rememberBase64ImageBitmap(coverPhotoBase64)
    val selectedPreset = CoverArtOption.fromKey(selectedCoverKey)

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("edit_addon_photos_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Editar portada y fotos",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = addon.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { if (!isSaving) onDismiss() },
                    modifier = Modifier.testTag("close_edit_photos_btn")
                ) {
                    Icon(imageVector = Icons.Filled.Close, contentDescription = "Cerrar editor de fotos")
                }
            }

            if (errorMessage != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            // Cover Photo Editor
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Portada del addon",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Sube cualquier imagen (JPG, PNG, WEBP, GIF, HEIC) desde galería o archivos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(14.dp))
                    ) {
                        if (customCoverBitmap != null) {
                            Image(
                                bitmap = customCoverBitmap!!,
                                contentDescription = "Portada personalizada",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            IconButton(
                                onClick = onClearCoverPhoto,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .testTag("edit_clear_cover_btn")
                            ) {
                                Surface(color = Color(0xBB120B21), shape = CircleShape) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Quitar portada personalizada",
                                        tint = Color.White,
                                        modifier = Modifier
                                            .padding(6.dp)
                                            .size(18.dp)
                                    )
                                }
                            }
                        } else {
                            Image(
                                painter = painterResource(id = selectedPreset.drawableResId),
                                contentDescription = "Portada predeterminada ${selectedPreset.label}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onPickCoverPhoto,
                            enabled = !isProcessingPhotos && !isSaving,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("edit_pick_cover_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = if (customCoverBitmap != null) Icons.Filled.Image else Icons.Filled.AddPhotoAlternate,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Galería")
                        }
                        OutlinedButton(
                            onClick = onPickCoverFromFiles,
                            enabled = !isProcessingPhotos && !isSaving,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("edit_pick_cover_files_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(imageVector = Icons.Filled.FolderOpen, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Archivos")
                        }
                    }

                    if (customCoverBitmap == null) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(CoverArtOption.entries) { cover ->
                                val isSelected = selectedPreset == cover
                                Surface(
                                    modifier = Modifier
                                        .width(96.dp)
                                        .height(64.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onSelectCoverKey(cover.key) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    )
                                ) {
                                    Image(
                                        painter = painterResource(id = cover.drawableResId),
                                        contentDescription = cover.label,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Addon Gallery Photos Editor
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Fotos del addon",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Sube cualquier imagen desde galería o archivos (máx. ${AddonImageProcessor.MAX_SCREENSHOT_COUNT})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${screenshotsBase64.size}/${AddonImageProcessor.MAX_SCREENSHOT_COUNT}",
                            style = MonoBadgeTextStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (screenshotsBase64.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            itemsIndexed(screenshotsBase64) { index, shotBase64 ->
                                val shotBitmap by rememberBase64ImageBitmap(shotBase64)
                                Box(
                                    modifier = Modifier
                                        .width(136.dp)
                                        .height(86.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                ) {
                                    if (shotBitmap != null) {
                                        Image(
                                            bitmap = shotBitmap!!,
                                            contentDescription = "Foto ${index + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveScreenshot(index) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .testTag("edit_remove_shot_$index")
                                    ) {
                                        Surface(color = Color(0xBB120B21), shape = CircleShape) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Quitar foto ${index + 1}",
                                                tint = Color.White,
                                                modifier = Modifier
                                                    .padding(4.dp)
                                                    .size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val canAddMoreEditShots = screenshotsBase64.size < AddonImageProcessor.MAX_SCREENSHOT_COUNT &&
                        !isProcessingPhotos && !isSaving
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onPickScreenshots,
                            enabled = canAddMoreEditShots,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("edit_pick_screenshots_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(imageVector = Icons.Filled.PhotoLibrary, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (canAddMoreEditShots) "Galería" else "Lleno (${AddonImageProcessor.MAX_SCREENSHOT_COUNT})"
                            )
                        }
                        OutlinedButton(
                            onClick = onPickScreenshotsFromFiles,
                            enabled = canAddMoreEditShots,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("edit_pick_screenshots_files_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(imageVector = Icons.Filled.FolderOpen, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Archivos")
                        }
                    }

                    if (isProcessingPhotos) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }

            Button(
                onClick = onSave,
                enabled = !isProcessingPhotos && !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_edited_photos_btn"),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Guardando portada y fotos…")
                } else {
                    Icon(imageVector = Icons.Filled.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Guardar cambios")
                }
            }
        }
    }
}
