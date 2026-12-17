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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.data.installer.BedrockPackageEngine
import com.example.data.media.AddonImageProcessor
import com.example.data.media.rememberBase64ImageBitmap
import com.example.data.model.AddonCategory
import com.example.data.model.PackageFormat
import com.example.data.remote.CoverArtOption
import com.example.data.remote.StagedLocalPackage
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.viewmodel.AddonAiDraftUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadAddonBottomSheet(
    stagedPackage: StagedLocalPackage?,
    stagedCoverPhotoBase64: String?,
    stagedScreenshotsBase64: List<String>,
    isStagingFile: Boolean,
    isProcessingPhotos: Boolean,
    isPublishing: Boolean,
    uploadProgressStage: String?,
    uploadProgress: Float,
    uploadErrorMessage: String?,
    onClearUploadError: () -> Unit,
    onPickPackageFile: () -> Unit,
    onClearStagedFile: () -> Unit,
    onPickCoverPhoto: () -> Unit,
    onPickCoverFromFiles: () -> Unit,
    onClearCoverPhoto: () -> Unit,
    onPickScreenshots: () -> Unit,
    onPickScreenshotsFromFiles: () -> Unit,
    onRemoveScreenshot: (Int) -> Unit,
    aiDraftState: AddonAiDraftUiState,
    onGenerateAiListing: (
        seedTitle: String,
        fileName: String?,
        currentDescription: String,
        category: AddonCategory,
        format: PackageFormat,
        bedrockVersion: String
    ) -> Unit,
    onConsumeAiDraft: () -> Unit,
    onDismiss: () -> Unit,
    onPublish: (
        title: String,
        tagline: String,
        description: String,
        category: AddonCategory,
        format: PackageFormat,
        bedrockVersion: String,
        coverKey: String,
        directUrl: String
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var title by rememberSaveable { mutableStateOf("") }
    var tagline by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf(AddonCategory.SURVIVAL) }
    var selectedFormat by rememberSaveable { mutableStateOf(PackageFormat.MCADDON) }
    var bedrockVersion by rememberSaveable { mutableStateOf("1.21.50+") }
    var selectedCover by rememberSaveable { mutableStateOf(CoverArtOption.TECH) }
    var directUrl by rememberSaveable { mutableStateOf("") }

    // Auto-fill form fields smoothly whenever the user selects a Bedrock package
    LaunchedEffect(stagedPackage) {
        if (stagedPackage != null) {
            selectedFormat = stagedPackage.format
            if (title.isBlank() && !stagedPackage.manifestName.isNullOrBlank()) {
                title = stagedPackage.manifestName.take(80)
            }
            if (tagline.isBlank() && !stagedPackage.manifestDescription.isNullOrBlank()) {
                tagline = stagedPackage.manifestDescription.take(140)
            }
            if (description.isBlank() && !stagedPackage.manifestDescription.isNullOrBlank()) {
                description = stagedPackage.manifestDescription.take(1500)
            }
            if (!stagedPackage.minEngineVersion.isNullOrBlank()) {
                bedrockVersion = "${stagedPackage.minEngineVersion}+"
            }
        }
    }

    // Apply Gemini-generated structured addon metadata when ready
    LaunchedEffect(aiDraftState) {
        if (aiDraftState is AddonAiDraftUiState.Success) {
            val draft = aiDraftState.draft
            if (draft.title.isNotBlank()) title = draft.title
            if (draft.tagline.isNotBlank()) tagline = draft.tagline
            if (draft.description.isNotBlank()) description = draft.description
            if (draft.recommendedVersion.isNotBlank()) bedrockVersion = draft.recommendedVersion
            onConsumeAiDraft()
        }
    }

    val hasDirectPackage = stagedPackage != null && !stagedPackage.requiresExternalUrl &&
        (!stagedPackage.stagedFilePath.isNullOrBlank() || !stagedPackage.base64Content.isNullOrBlank())
    val urlValid = directUrl.trim().startsWith("https://") && directUrl.trim().length >= 12
    val hasPackageSource = hasDirectPackage || urlValid
    val effectiveTagline = tagline.trim().ifBlank { description.trim().take(140) }.ifBlank { title.trim() }

    val missingHints = buildList {
        if (!hasPackageSource) add("archivo Bedrock (.mcpack/.mcaddon/.mcworld/.zip) o enlace HTTPS")
        if (title.trim().length < 2) add("título")
        if (description.trim().length < 3) add("descripción")
        if (bedrockVersion.trim().length < 2) add("versión de Bedrock")
    }

    val isFormValid = missingHints.isEmpty() &&
        !isStagingFile &&
        !isProcessingPhotos &&
        !isPublishing

    val publishableCategories = AddonCategory.entries.filter { it != AddonCategory.ALL }
    val customCoverBitmap by rememberBase64ImageBitmap(stagedCoverPhotoBase64)

    ModalBottomSheet(
        onDismissRequest = { if (!isPublishing) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Publicar addon Bedrock",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Sube .mcpack, .mcaddon, .mcworld o .zip (hasta 20 MB directo)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { if (!isPublishing) onDismiss() },
                    modifier = Modifier.testTag("close_upload_sheet_btn")
                ) {
                    Icon(imageVector = Icons.Filled.Close, contentDescription = "Cerrar")
                }
            }

            // Visible inline error banner (never hidden behind ModalBottomSheet)
            if (uploadErrorMessage != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upload_inline_error_banner"),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = uploadErrorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearUploadError) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Ocultar error",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Step 1: Pick local Bedrock package (.mcpack / .mcaddon / .mcworld / .zip up to 20 MB)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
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
                        Text(
                            text = "1. Archivo del addon Bedrock",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Directo ≤ 20 MB",
                            style = MonoBadgeTextStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (isStagingFile) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "Leyendo y verificando paquete Bedrock…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else if (stagedPackage != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = stagedPackage.fileName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (hasDirectPackage) {
                                            "${BedrockPackageEngine.formatBytes(stagedPackage.fileSizeBytes)} · Listo para subir a la nube"
                                        } else {
                                            "${BedrockPackageEngine.formatBytes(stagedPackage.fileSizeBytes)} · > 20 MB (usa enlace HTTPS abajo)"
                                        },
                                        style = MonoBadgeTextStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = onClearStagedFile,
                                enabled = !isPublishing,
                                modifier = Modifier.testTag("clear_staged_file_btn")
                            ) {
                                Icon(imageVector = Icons.Filled.Close, contentDescription = "Quitar archivo")
                            }
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onPickPackageFile,
                            enabled = !isPublishing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("upload_pick_file_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(imageVector = Icons.Filled.FolderOpen, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Elegir .mcpack / .mcaddon / .mcworld / .zip")
                        }
                    }

                    if (!hasDirectPackage) {
                        OutlinedTextField(
                            value = directUrl,
                            onValueChange = { directUrl = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("upload_direct_url_input"),
                            label = { Text("O pega un enlace directo HTTPS (para > 20 MB)") },
                            placeholder = { Text("https://ejemplo.com/mi-addon.mcaddon") },
                            leadingIcon = { Icon(imageVector = Icons.Filled.Link, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            }

            // Bedrock Format selector (always visible so users can confirm .mcpack / .mcaddon / .mcworld)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Formato de Minecraft Bedrock",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PackageFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = selectedFormat == fmt,
                            onClick = { selectedFormat = fmt },
                            label = { Text(fmt.badgeLabel, style = MonoBadgeTextStyle) },
                            modifier = Modifier.testTag("upload_fmt_${fmt.name.lowercase()}")
                        )
                    }
                }
            }

            // Step 2: Custom Cover Photo ("Foto de portada")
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
                                text = "2. Foto de portada",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Acepta cualquier imagen (JPG, PNG, WEBP, GIF, HEIC) de galería o archivos",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (stagedCoverPhotoBase64 != null) {
                            Text(
                                text = "Personalizada",
                                style = MonoBadgeTextStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (customCoverBitmap != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(14.dp))
                        ) {
                            Image(
                                bitmap = customCoverBitmap!!,
                                contentDescription = "Vista previa de portada",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            IconButton(
                                onClick = onClearCoverPhoto,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .testTag("clear_cover_photo_btn")
                            ) {
                                Surface(
                                    color = Color(0xBB120B21),
                                    shape = CircleShape
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Quitar foto de portada",
                                        tint = Color.White,
                                        modifier = Modifier
                                            .padding(6.dp)
                                            .size(18.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onPickCoverPhoto,
                                enabled = !isProcessingPhotos && !isPublishing,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("change_cover_photo_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(imageVector = Icons.Filled.Image, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Galería")
                            }
                            OutlinedButton(
                                onClick = onPickCoverFromFiles,
                                enabled = !isProcessingPhotos && !isPublishing,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("change_cover_files_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(imageVector = Icons.Filled.FolderOpen, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Archivos")
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = onPickCoverPhoto,
                                enabled = !isProcessingPhotos && !isPublishing,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("pick_cover_photo_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(imageVector = Icons.Filled.AddPhotoAlternate, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Galería")
                            }
                            OutlinedButton(
                                onClick = onPickCoverFromFiles,
                                enabled = !isProcessingPhotos && !isPublishing,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("pick_cover_files_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(imageVector = Icons.Filled.FolderOpen, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Archivos")
                            }
                        }

                        Text(
                            text = "O usa una portada voxel predeterminada:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(CoverArtOption.entries) { cover ->
                                val isSelected = selectedCover == cover
                                Surface(
                                    modifier = Modifier
                                        .width(98.dp)
                                        .height(66.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { selectedCover = cover }
                                        .testTag("upload_cover_${cover.key}"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    )
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        Image(
                                            painter = painterResource(id = cover.drawableResId),
                                            contentDescription = cover.label,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Surface(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(5.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = cover.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Step 3: Addon Gameplay Screenshots ("Fotos de cómo se ven los addons")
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
                                text = "3. Fotos de cómo se ve el addon",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Sube cualquier imagen desde tu galería o archivos (hasta ${AddonImageProcessor.MAX_SCREENSHOT_COUNT})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${stagedScreenshotsBase64.size}/${AddonImageProcessor.MAX_SCREENSHOT_COUNT}",
                            style = MonoBadgeTextStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (stagedScreenshotsBase64.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            itemsIndexed(stagedScreenshotsBase64) { index, shotBase64 ->
                                val shotBitmap by rememberBase64ImageBitmap(shotBase64)
                                Box(
                                    modifier = Modifier
                                        .width(142.dp)
                                        .height(90.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .testTag("staged_screenshot_$index")
                                ) {
                                    if (shotBitmap != null) {
                                        Image(
                                            bitmap = shotBitmap!!,
                                            contentDescription = "Captura ${index + 1} del addon",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(6.dp),
                                        color = Color(0xBB120B21),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "Foto ${index + 1}",
                                            style = MonoBadgeTextStyle,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveScreenshot(index) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .testTag("remove_screenshot_$index")
                                    ) {
                                        Surface(
                                            color = Color(0xBB120B21),
                                            shape = CircleShape
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Quitar captura ${index + 1}",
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

                    val canAddMoreShots = stagedScreenshotsBase64.size < AddonImageProcessor.MAX_SCREENSHOT_COUNT &&
                        !isProcessingPhotos && !isPublishing
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onPickScreenshots,
                            enabled = canAddMoreShots,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pick_screenshots_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(imageVector = Icons.Filled.PhotoLibrary, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (canAddMoreShots) "Galería" else "Lleno (${AddonImageProcessor.MAX_SCREENSHOT_COUNT})"
                            )
                        }
                        OutlinedButton(
                            onClick = onPickScreenshotsFromFiles,
                            enabled = canAddMoreShots,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pick_screenshots_files_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(imageVector = Icons.Filled.FolderOpen, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Archivos")
                        }
                    }

                    if (isProcessingPhotos) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Optimizando imágenes para la nube…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            }

            // Gemini AI Listing Helper Card
            val isGeneratingAi = aiDraftState is AddonAiDraftUiState.Loading
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Redactor IA con Gemini",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Genera título, resumen y pasos de instalación automáticamente",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (aiDraftState is AddonAiDraftUiState.Error) {
                        Text(
                            text = aiDraftState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    FilledTonalButton(
                        onClick = {
                            onGenerateAiListing(
                                title,
                                stagedPackage?.fileName,
                                description,
                                selectedCategory,
                                selectedFormat,
                                bedrockVersion
                            )
                        },
                        enabled = !isGeneratingAi && !isPublishing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("upload_generate_ai_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isGeneratingAi) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Generando ficha con Gemini…")
                        } else {
                            Icon(imageVector = Icons.Filled.AutoAwesome, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Mejorar título y descripción con IA")
                        }
                    }
                }
            }

            // Title, Description, Optional Tagline, Version
            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 80) title = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("upload_title_input"),
                label = { Text("Título del addon *") },
                placeholder = { Text("Ej: Dragones Elementales Bedrock") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )

            OutlinedTextField(
                value = description,
                onValueChange = { if (it.length <= 1500) description = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("upload_description_input"),
                label = { Text("Descripción y cómo activarlo *") },
                placeholder = { Text("Explica qué añade tu addon y si requiere funciones experimentales…") },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(14.dp)
            )

            OutlinedTextField(
                value = tagline,
                onValueChange = { if (it.length <= 140) tagline = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("upload_tagline_input"),
                label = { Text("Resumen corto (opcional)") },
                placeholder = { Text("Si lo dejas vacío se genera automáticamente") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )

            OutlinedTextField(
                value = bedrockVersion,
                onValueChange = { if (it.length <= 24) bedrockVersion = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("upload_version_input"),
                label = { Text("Versión de Minecraft Bedrock *") },
                placeholder = { Text("1.21.50+") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )

            // Category chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Categoría",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(publishableCategories) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label) },
                            modifier = Modifier.testTag("upload_cat_${cat.name.lowercase()}")
                        )
                    }
                }
            }

            // Live upload progress bar while publishing chunks
            if (isPublishing) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = uploadProgressStage ?: "Publicando…",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${(uploadProgress * 100).toInt()}%",
                                style = MonoBadgeTextStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { uploadProgress.coerceIn(0.05f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            } else if (missingHints.isNotEmpty()) {
                // Crystal-clear helper telling the user exactly what's needed before Publish unlocks
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Falta: ${missingHints.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = {
                    onPublish(
                        title,
                        effectiveTagline,
                        description,
                        selectedCategory,
                        selectedFormat,
                        bedrockVersion,
                        selectedCover.key,
                        directUrl
                    )
                },
                enabled = isFormValid,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("publish_community_addon_btn"),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (isPublishing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Subiendo addon…")
                } else {
                    Icon(imageVector = Icons.Filled.CloudUpload, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Publicar para la comunidad")
                }
            }
        }
    }
}
