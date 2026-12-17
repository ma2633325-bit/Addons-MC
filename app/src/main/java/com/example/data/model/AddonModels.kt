package com.example.data.model

import androidx.annotation.DrawableRes

enum class PackageFormat(
    val extension: String,
    val badgeLabel: String,
    val description: String
) {
    MCPACK(".mcpack", ".mcpack", "Pack de recursos o comportamiento"),
    MCWORLD(".mcworld", ".mcworld", "Mundo completo listo para jugar"),
    MCADDON(".mcaddon", ".mcaddon", "Addon completo (Behavior + Resource)");

    companion object {
        fun fromExtension(ext: String): PackageFormat {
            val normalized = ext.lowercase().trim()
            return when {
                normalized.endsWith(".mcworld") || normalized == "mcworld" -> MCWORLD
                normalized.endsWith(".mcaddon") || normalized == "mcaddon" -> MCADDON
                else -> MCPACK
            }
        }
    }
}

enum class AddonCategory(val label: String) {
    ALL("Todos"),
    WORLDS("Mundos"),
    SHADERS("Shaders"),
    CREATURES("Criaturas"),
    SURVIVAL("Supervivencia"),
    FURNITURE("Muebles"),
    TEXTURES("Texturas")
}

enum class BedrockPackKind {
    RESOURCE_PACK,
    BEHAVIOR_PACK,
    COMBINED_ADDON,
    WORLD_TEMPLATE
}

data class AddonItem(
    val id: String,
    val slug: String,
    val title: String,
    val creator: String,
    val tagline: String,
    val description: String,
    val category: AddonCategory,
    val format: PackageFormat,
    val packKind: BedrockPackKind,
    val bedrockVersion: String,
    val minEngineVersion: List<Int>,
    val fileSizeLabel: String,
    val rating: Double,
    val downloadsLabel: String,
    @DrawableRes val imageResId: Int,
    val features: List<String>,
    val requirements: List<String>,
    val changelog: String,
    val isFeatured: Boolean = false,
    val isTrending: Boolean = false
)

data class PackageInspection(
    val fileName: String,
    val filePath: String,
    val fileSizeBytes: Long,
    val format: PackageFormat,
    val manifestName: String?,
    val manifestDescription: String?,
    val headerUuid: String?,
    val moduleType: String?,
    val minEngineVersion: String?,
    val entries: List<String>,
    val isValidStructure: Boolean
)

data class ActiveDownloadState(
    val key: String,
    val title: String,
    val stageLabel: String,
    val progress: Float
)

sealed interface InstallFeedbackEvent {
    data class LaunchedIntoMinecraft(
        val title: String,
        val fileName: String,
        val format: PackageFormat
    ) : InstallFeedbackEvent

    data class ReadyForManualOpen(
        val title: String,
        val fileName: String,
        val filePath: String,
        val format: PackageFormat,
        val minecraftInstalled: Boolean,
        val autoLaunchEnabled: Boolean
    ) : InstallFeedbackEvent

    data class Error(val message: String) : InstallFeedbackEvent
}
