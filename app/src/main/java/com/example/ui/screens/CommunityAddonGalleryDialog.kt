package com.example.ui.screens

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.installer.BedrockPackageEngine
import com.example.data.media.rememberBase64ImageBitmap
import com.example.data.remote.CommunityAddon
import com.example.data.remote.CreatorProfile
import com.example.ui.components.FormatBadge
import com.example.ui.theme.MonoBadgeTextStyle
import kotlinx.coroutines.launch

sealed interface GalleryMediaSlide {
    val label: String

    data class CustomPhoto(
        val base64: String,
        override val label: String
    ) : GalleryMediaSlide

    data class PresetCover(
        @DrawableRes val resId: Int,
        override val label: String
    ) : GalleryMediaSlide
}

fun buildAddonGallerySlides(addon: CommunityAddon): List<GalleryMediaSlide> = buildList {
    if (!addon.coverImageBase64.isNullOrBlank()) {
        add(GalleryMediaSlide.CustomPhoto(addon.coverImageBase64, "Portada"))
    } else {
        add(GalleryMediaSlide.PresetCover(addon.resolvedCoverResId(), "Portada"))
    }
    addon.screenshotBase64List
        .filter { it.isNotBlank() }
        .forEachIndexed { idx, shot ->
            add(GalleryMediaSlide.CustomPhoto(shot, "Foto ${idx + 1}"))
        }
}

@Composable
fun CommunityAddonCoverImage(
    addon: CommunityAddon,
    modifier: Modifier = Modifier
) {
    val customCover by rememberBase64ImageBitmap(addon.coverImageBase64)
    if (customCover != null) {
        Image(
            bitmap = customCover!!,
            contentDescription = addon.title,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Image(
            painter = painterResource(id = addon.resolvedCoverResId()),
            contentDescription = addon.title,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    }
}

@Composable
private fun GallerySlideImage(
    slide: GalleryMediaSlide,
    contentDescription: String,
    contentScale: ContentScale,
    modifier: Modifier = Modifier
) {
    when (slide) {
        is GalleryMediaSlide.CustomPhoto -> {
            val bitmap by rememberBase64ImageBitmap(slide.base64)
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = modifier
                )
            } else {
                Box(
                    modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                )
            }
        }

        is GalleryMediaSlide.PresetCover -> {
            Image(
                painter = painterResource(id = slide.resId),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = modifier
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityAddonDetailBottomSheet(
    addon: CommunityAddon,
    creatorProfile: CreatorProfile?,
    isAuthor: Boolean,
    isLiked: Boolean,
    isFollowingCreator: Boolean,
    creatorFollowerCount: Int,
    isDownloaded: Boolean,
    isInstalling: Boolean,
    installProgress: Float,
    onCreatorClick: () -> Unit,
    onToggleFollowCreator: () -> Unit,
    onToggleLike: () -> Unit,
    onEditPhotosClick: () -> Unit,
    onOpenPhotoLightbox: (slides: List<GalleryMediaSlide>, startIndex: Int) -> Unit,
    onInstallClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val format = addon.resolvedFormat()
    val category = addon.resolvedCategory()

    val slides = remember(addon.id, addon.coverKey, addon.coverImageBase64, addon.screenshotBase64List) {
        buildAddonGallerySlides(addon)
    }
    val pagerState = rememberPagerState(pageCount = { slides.size.coerceAtLeast(1) })
    val resolvedAuthorName = creatorProfile?.displayName?.takeIf { it.isNotBlank() } ?: addon.authorName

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
                .testTag("community_addon_detail_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Interactive Swipeable Gallery Carousel (Cover + all creator photos)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9.5f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("detail_gallery_pager")
                ) { page ->
                    val slide = slides[page]
                    GallerySlideImage(
                        slide = slide,
                        contentDescription = "${slide.label} de ${addon.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { onOpenPhotoLightbox(slides, page) }
                    )
                }

                FormatBadge(
                    format = format,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                )

                // Fullscreen expand button (48dp touch target)
                IconButton(
                    onClick = { onOpenPhotoLightbox(slides, pagerState.currentPage) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .testTag("detail_expand_gallery_btn")
                ) {
                    Surface(color = Color(0xCC120B21), shape = CircleShape) {
                        Icon(
                            imageVector = Icons.Filled.Fullscreen,
                            contentDescription = "Ver fotos en pantalla completa",
                            tint = Color.White,
                            modifier = Modifier
                                .padding(7.dp)
                                .size(20.dp)
                        )
                    }
                }

                // Bottom slide indicator bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color(0xCC120B21),
                        contentColor = Color.White,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = slides.getOrNull(pagerState.currentPage)?.label ?: "Portada",
                            style = MonoBadgeTextStyle,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    if (slides.size > 1) {
                        Surface(
                            color = Color(0xCC5B21B6),
                            contentColor = Color.White,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${pagerState.currentPage + 1} / ${slides.size} · Desliza",
                                style = MonoBadgeTextStyle,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Thumbnail strip to quickly jump between cover & all creator photos
            if (slides.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Galería del creador (${slides.size} fotos)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Toca para ampliar",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        itemsIndexed(slides) { idx, slide ->
                            val isSelected = pagerState.currentPage == idx
                            Surface(
                                modifier = Modifier
                                    .width(124.dp)
                                    .height(78.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (isSelected) {
                                            onOpenPhotoLightbox(slides, idx)
                                        } else {
                                            scope.launch { pagerState.animateScrollToPage(idx) }
                                        }
                                    }
                                    .testTag("detail_comm_screenshot_$idx"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    GallerySlideImage(
                                        slide = slide,
                                        contentDescription = "${slide.label} de ${addon.title}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Surface(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(5.dp),
                                        color = Color(0xBB120B21),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = slide.label,
                                            style = MonoBadgeTextStyle,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isAuthor) {
                FilledTonalButton(
                    onClick = onEditPhotosClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("detail_edit_photos_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Cambiar portada y fotos del addon")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = addon.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${category.label} · Minecraft Bedrock v${addon.bedrockVersion}",
                    style = MonoBadgeTextStyle,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Clickable Creator Bar + Avatar + Follow Toggle (supports self-follow too)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onCreatorClick)
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                            .testTag("detail_creator_profile_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CreatorAvatarCircle(
                            displayName = resolvedAuthorName,
                            avatarBase64 = creatorProfile?.avatarBase64,
                            size = 40.dp
                        )
                        Column {
                            Text(
                                text = if (isAuthor) "$resolvedAuthorName (Tú)" else resolvedAuthorName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$creatorFollowerCount seguidores · Ver perfil",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    if (isFollowingCreator) {
                        OutlinedButton(
                            onClick = onToggleFollowCreator,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("detail_follow_creator_btn"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Siguiendo")
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onToggleFollowCreator,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("detail_follow_creator_btn"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PersonAdd,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isAuthor) "Seguirme" else "Seguir")
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = addon.tagline,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = addon.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val sizeText = if (addon.fileSizeBytes > 0L) {
                " · ${BedrockPackageEngine.formatBytes(addon.fileSizeBytes)}"
            } else {
                ""
            }
            Text(
                text = "${addon.downloadCount} descargas · ${addon.likeCount} likes$sizeText · ${addon.fileName}",
                style = MonoBadgeTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onToggleLike,
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("detail_comm_like_btn"),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isLiked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (isLiked) "Quitar like" else "Dar like",
                        tint = if (isLiked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${addon.likeCount}",
                        color = if (isLiked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                    )
                }

                Button(
                    onClick = onInstallClick,
                    enabled = !isInstalling,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("detail_comm_install_btn"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        imageVector = if (isDownloaded) Icons.Filled.OpenInNew else Icons.Filled.Download,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            isInstalling -> "Instalando ${(installProgress * 100).toInt()}%…"
                            isDownloaded -> "Abrir (${format.extension})"
                            else -> "Instalar (${format.extension})"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun CommunityPhotoLightboxDialog(
    slides: List<GalleryMediaSlide>,
    initialIndex: Int,
    onDismiss: () -> Unit
) {
    if (slides.isEmpty()) return
    val safeStart = initialIndex.coerceIn(0, slides.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = safeStart,
        pageCount = { slides.size }
    )
    val scope = rememberCoroutineScope()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF5120B21))
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("photo_lightbox_dialog")
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val slide = slides[page]
                GallerySlideImage(
                    slide = slide,
                    contentDescription = "${slide.label} (${page + 1} de ${slides.size})",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 84.dp)
                )
            }

            // Top bar: slide label + counter + close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color(0xCC241742),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    val currentLabel = slides.getOrNull(pagerState.currentPage)?.label ?: "Foto"
                    Text(
                        text = "$currentLabel · ${pagerState.currentPage + 1} / ${slides.size}",
                        style = MonoBadgeTextStyle,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_lightbox_btn")
                ) {
                    Surface(color = Color(0xCC241742), shape = CircleShape) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Cerrar visor de fotos",
                            tint = Color.White,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }

            // Bottom thumbnail strip + prev/next controls
            if (slides.size > 1) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                    ) {
                        itemsIndexed(slides) { idx, slide ->
                            val selected = pagerState.currentPage == idx
                            Surface(
                                modifier = Modifier
                                    .width(68.dp)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        scope.launch { pagerState.animateScrollToPage(idx) }
                                    },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) Color(0xFFC084FC) else Color(0x66FFFFFF)
                                )
                            ) {
                                GallerySlideImage(
                                    slide = slide,
                                    contentDescription = slide.label,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                val prev = if (pagerState.currentPage > 0) pagerState.currentPage - 1 else slides.lastIndex
                                scope.launch { pagerState.animateScrollToPage(prev) }
                            },
                            modifier = Modifier.testTag("lightbox_prev_btn")
                        ) {
                            Surface(color = Color(0xCC5B21B6), shape = CircleShape) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Foto anterior",
                                    tint = Color.White,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                val next = if (pagerState.currentPage < slides.lastIndex) pagerState.currentPage + 1 else 0
                                scope.launch { pagerState.animateScrollToPage(next) }
                            },
                            modifier = Modifier.testTag("lightbox_next_btn")
                        ) {
                            Surface(color = Color(0xCC5B21B6), shape = CircleShape) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Foto siguiente",
                                    tint = Color.White,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
