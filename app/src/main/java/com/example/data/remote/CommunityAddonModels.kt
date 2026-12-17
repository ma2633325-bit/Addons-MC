package com.example.data.remote

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.example.R
import com.example.data.model.AddonCategory
import com.example.data.model.PackageFormat
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CreatorProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val bio: String = "",
    val gamertag: String = "",
    val avatarBase64: String? = null,
    val visibility: String = CommunityAddon.VISIBILITY_PUBLIC,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommunityAddon(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val title: String = "",
    val tagline: String = "",
    val description: String = "",
    val category: String = AddonCategory.SURVIVAL.name,
    val formatExtension: String = PackageFormat.MCPACK.extension,
    val bedrockVersion: String = "1.21.0+",
    val fileName: String = "",
    val fileSizeBytes: Long = 0L,
    val coverKey: String = CoverArtOption.TECH.key,
    val coverImageBase64: String? = null,
    val screenshotBase64List: List<String> = emptyList(),
    val storageMode: String = STORAGE_MODE_EMBEDDED,
    val chunkCount: Int = 0,
    val downloadUrl: String? = null,
    val packageBase64: String? = null,
    val manifestUuid: String? = null,
    val downloadCount: Long = 0L,
    val likeCount: Long = 0L,
    val visibility: String = VISIBILITY_PUBLIC,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedCategory(): AddonCategory =
        AddonCategory.entries.firstOrNull { it.name == category && it != AddonCategory.ALL }
            ?: AddonCategory.SURVIVAL

    fun resolvedFormat(): PackageFormat = PackageFormat.fromExtension(formatExtension)

    @DrawableRes
    fun resolvedCoverResId(): Int = CoverArtOption.fromKey(coverKey).drawableResId

    fun isDirectCloudPackage(): Boolean =
        storageMode == STORAGE_MODE_EMBEDDED || storageMode == STORAGE_MODE_CHUNKED

    companion object {
        const val STORAGE_MODE_EMBEDDED = "embedded"
        const val STORAGE_MODE_CHUNKED = "chunked"
        const val STORAGE_MODE_URL = "url"
        const val VISIBILITY_PUBLIC = "public"
    }
}

@Keep
@IgnoreExtraProperties
data class AddonLike(
    @DocumentId val id: String = "",
    val userId: String = "",
    val addonId: String = "",
    val visibility: String = CommunityAddon.VISIBILITY_PUBLIC,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CreatorFollow(
    @DocumentId val id: String = "",
    val followerId: String = "",
    val creatorId: String = "",
    val creatorName: String = "",
    val visibility: String = CommunityAddon.VISIBILITY_PUBLIC,
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class CoverArtOption(
    val key: String,
    val label: String,
    @DrawableRes val drawableResId: Int
) {
    HERO_WORLD("hero_world", "Islas", R.drawable.img_hero_world_1797493367921),
    BIOMES("biomes", "Biomas", R.drawable.img_addon_biomes_1797493368937),
    CREATURES("creatures", "Dragón", R.drawable.img_addon_creatures_1797493369580),
    TECH("tech", "Taller", R.drawable.img_addon_tech_1797493368874);

    companion object {
        fun fromKey(key: String?): CoverArtOption =
            entries.firstOrNull { it.key == key } ?: TECH
    }
}

sealed interface CommunityFeedState {
    data object Loading : CommunityFeedState
    data class Success(val addons: List<CommunityAddon>) : CommunityFeedState
    data class Error(val message: String) : CommunityFeedState
}

data class StagedLocalPackage(
    val fileName: String,
    val format: PackageFormat,
    val fileSizeBytes: Long,
    val manifestName: String?,
    val manifestDescription: String?,
    val manifestUuid: String?,
    val minEngineVersion: String?,
    val stagedFilePath: String?,
    val base64Content: String?,
    val requiresExternalUrl: Boolean
)
