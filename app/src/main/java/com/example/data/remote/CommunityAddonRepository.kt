package com.example.data.remote

import android.content.Context
import android.util.Base64
import com.example.R
import com.example.data.media.AddonImageProcessor
import com.example.data.model.AddonCategory
import com.example.data.model.PackageFormat
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import kotlin.math.ceil

class CommunityAddonRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Debes iniciar sesión con Google antes de acceder a la nube.")
    }

    suspend fun syncUserProfile(displayName: String, email: String?): Result<Unit> {
        var docPath = "users/unauthenticated"
        var opType = OperationType.GET
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val docRef = db.collection("users").document(uid)
            val safeName = displayName.trim().ifBlank { "Jugador Bedrock" }.take(60)
            val safeEmail = email?.trim()?.takeIf { it.isNotBlank() }?.take(120)

            opType = OperationType.GET
            val existing = docRef.get().await()
            if (existing.exists()) {
                opType = OperationType.UPDATE
                val updatePayload = mutableMapOf<String, Any>(
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeEmail != null) {
                    updatePayload["email"] = safeEmail
                }
                docRef.update(updatePayload).await()
            } else {
                opType = OperationType.CREATE
                val createPayload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(createPayload).await()
            }

            // Ensure a public creator profile exists (without overwriting user edits)
            docPath = "$COLLECTION_CREATOR_PROFILES/$uid"
            val creatorRef = db.collection(COLLECTION_CREATOR_PROFILES).document(uid)
            opType = OperationType.GET
            val existingCreator = creatorRef.get().await()
            if (!existingCreator.exists()) {
                opType = OperationType.CREATE
                creatorRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "visibility" to CommunityAddon.VISIBILITY_PUBLIC,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, opType, docPath)
            Result.failure(e)
        }
    }

    /**
     * Rules-aligned real-time stream of public editable creator profiles (avatar, name, bio, gamertag).
     */
    fun observePublicCreatorProfiles(): Flow<Map<String, CreatorProfile>> = flow {
        val uid = requireUserId()
        val path = COLLECTION_CREATOR_PROFILES
        emitAll(
            db.collection(COLLECTION_CREATOR_PROFILES)
                .whereEqualTo("visibility", CommunityAddon.VISIBILITY_PUBLIC)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CreatorProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).associateBy { it.userId.ifBlank { it.id } }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Saves edits to the signed-in user's public creator profile (name, bio, Bedrock gamertag, avatar)
     * and syncs displayName to their private profile document.
     */
    suspend fun saveCreatorProfile(
        displayName: String,
        bio: String,
        gamertag: String,
        avatarBase64: String?
    ): Result<Unit> {
        var docPath = COLLECTION_CREATOR_PROFILES
        var opType = OperationType.GET
        return try {
            val uid = requireUserId()
            docPath = "$COLLECTION_CREATOR_PROFILES/$uid"

            val cleanName = displayName.trim()
            val cleanBio = bio.trim().take(220)
            val cleanGamertag = gamertag.trim().take(32)
            val cleanAvatar = avatarBase64?.takeIf { it.isNotBlank() }

            require(cleanName.length in 1..60) { "Tu nombre de perfil debe tener entre 1 y 60 caracteres." }
            if (cleanAvatar != null) {
                require(cleanAvatar.length in 16..MAX_AVATAR_BASE64_LENGTH) {
                    "La foto de perfil supera el tamaño máximo permitido."
                }
            }

            val creatorRef = db.collection(COLLECTION_CREATOR_PROFILES).document(uid)
            opType = OperationType.GET
            val existingCreator = creatorRef.get().await()
            if (existingCreator.exists()) {
                opType = OperationType.UPDATE
                val updates = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanBio.isNotBlank()) {
                    updates["bio"] = cleanBio
                } else if (existingCreator.contains("bio")) {
                    updates["bio"] = FieldValue.delete()
                }
                if (cleanGamertag.isNotBlank()) {
                    updates["gamertag"] = cleanGamertag
                } else if (existingCreator.contains("gamertag")) {
                    updates["gamertag"] = FieldValue.delete()
                }
                if (cleanAvatar != null) {
                    updates["avatarBase64"] = cleanAvatar
                } else if (existingCreator.contains("avatarBase64")) {
                    updates["avatarBase64"] = FieldValue.delete()
                }
                creatorRef.update(updates).await()
            } else {
                opType = OperationType.CREATE
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "bio" to cleanBio.takeIf { it.isNotBlank() },
                    "gamertag" to cleanGamertag.takeIf { it.isNotBlank() },
                    "avatarBase64" to cleanAvatar,
                    "visibility" to CommunityAddon.VISIBILITY_PUBLIC,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                creatorRef.set(payload).await()
            }

            // Best-effort sync of displayName on private user profile too
            runCatching {
                val userRef = db.collection("users").document(uid)
                if (userRef.get().await().exists()) {
                    userRef.update(
                        mapOf(
                            "displayName" to cleanName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, opType, docPath)
            Result.failure(e)
        }
    }

    /**
     * Rules-aligned real-time stream of community-published Bedrock addons.
     * Matches `allow list: if isSignedIn() && (existing().visibility == 'public' || existing().authorId == request.auth.uid)`.
     */
    fun observePublicCommunityAddons(): Flow<List<CommunityAddon>> = flow {
        val uid = requireUserId()
        val path = COLLECTION_COMMUNITY_ADDONS
        emitAll(
            db.collection(COLLECTION_COMMUNITY_ADDONS)
                .whereEqualTo("visibility", CommunityAddon.VISIBILITY_PUBLIC)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CommunityAddon::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Publishes a Minecraft Bedrock addon (.mcpack, .mcaddon, .mcworld) to the community catalog.
     * Automatically picks inline embedded storage (tiny packs), multi-chunk cloud storage (up to 20 MB),
     * or direct HTTPS URL mode.
     */
    suspend fun publishCommunityAddon(
        authorName: String,
        title: String,
        tagline: String,
        description: String,
        category: AddonCategory,
        format: PackageFormat,
        bedrockVersion: String,
        fileName: String,
        fileSizeBytes: Long,
        coverKey: String,
        coverImageBase64: String?,
        screenshotBase64List: List<String>,
        stagedFilePath: String?,
        packageBase64: String?,
        downloadUrl: String?,
        manifestUuid: String?,
        onProgress: (stage: String, progress: Float) -> Unit = { _, _ -> }
    ): Result<String> {
        var docPath = COLLECTION_COMMUNITY_ADDONS
        return try {
            val uid = requireUserId()

            val cleanAuthor = authorName.trim().ifBlank { "Creador Bedrock" }.take(60)
            val cleanTitle = title.trim()
            val cleanDescription = description.trim()
            val cleanTagline = tagline.trim().ifBlank { cleanDescription.take(140) }.ifBlank { cleanTitle }
            val cleanVersion = bedrockVersion.trim().ifBlank { "1.21.50+" }.take(24)
            val cleanFileName = ensureExtensionFileName(fileName.trim(), format).take(120)
            val safeCategory = if (category == AddonCategory.ALL) AddonCategory.SURVIVAL else category
            val safeCover = CoverArtOption.fromKey(coverKey).key
            val rawCoverPhoto = coverImageBase64?.takeIf { it.isNotBlank() }
            val rawScreenshots = screenshotBase64List.filter { it.isNotBlank() }.take(MAX_SCREENSHOTS)

            require(cleanTitle.length in 2..80) { "El título debe tener entre 2 y 80 caracteres." }
            require(cleanTagline.length in 2..140) { "El resumen debe tener entre 2 y 140 caracteres." }
            require(cleanDescription.length in 3..1500) { "La descripción debe tener al menos 3 caracteres." }
            require(cleanVersion.length in 2..24) { "Indica la versión de Minecraft Bedrock (ej. 1.21.50+)." }
            require(cleanFileName.length in 5..120) { "Nombre de archivo inválido." }
            require(fileSizeBytes in 0L..200_000_000L) { "Tamaño de paquete fuera de rango permitido." }

            // Automatically fit every image into Firestore limits so no user image is ever rejected
            val (cleanCoverPhoto, cleanScreenshots) = fitMediaToBudget(
                coverPhoto = rawCoverPhoto,
                screenshots = rawScreenshots,
                maxTotalMediaChars = MAX_TOTAL_DOCUMENT_MEDIA_CHARS
            )

            val stagedFile = stagedFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
            val mediaSizeChars = (cleanCoverPhoto?.length ?: 0) + cleanScreenshots.sumOf { it.length }
            val cleanUrl = downloadUrl?.trim()?.takeIf { it.isNotBlank() }?.take(1000)

            val docRef = db.collection(COLLECTION_COMMUNITY_ADDONS).document()
            docPath = docRef.path

            val canFitInline = !packageBase64.isNullOrBlank() &&
                packageBase64.length in 16..MAX_EMBEDDED_BASE64_LENGTH &&
                (packageBase64.length + mediaSizeChars) <= MAX_TOTAL_DOCUMENT_MEDIA_CHARS

            val storageMode: String
            var chunkCount = 0
            var inlineBase64ToWrite: String? = null
            var urlToWrite: String? = null

            when {
                canFitInline -> {
                    storageMode = CommunityAddon.STORAGE_MODE_EMBEDDED
                    inlineBase64ToWrite = packageBase64
                    onProgress("Publicando paquete Bedrock…", 0.60f)
                }

                stagedFile != null -> {
                    require(stagedFile.length() <= MAX_CHUNKED_FILE_BYTES) {
                        "El archivo supera 20 MB para subida directa. Pega un enlace directo HTTPS."
                    }
                    storageMode = CommunityAddon.STORAGE_MODE_CHUNKED
                    val totalChunks = ceil(stagedFile.length().toDouble() / CHUNK_BINARY_SIZE_BYTES.toDouble())
                        .toInt()
                        .coerceAtLeast(1)
                    require(totalChunks <= MAX_CHUNK_COUNT) {
                        "El archivo requiere demasiadas partes (máx. 20 MB). Usa un enlace directo HTTPS."
                    }

                    // Upload all binary chunks FIRST so the addon appears atomically in the feed once complete
                    uploadFileChunks(
                        docRef = docRef,
                        uid = uid,
                        sourceFile = stagedFile,
                        totalChunks = totalChunks,
                        onProgress = onProgress
                    )
                    chunkCount = totalChunks
                }

                cleanUrl != null -> {
                    require(cleanUrl.length in 12..1000 && cleanUrl.startsWith("https://")) {
                        "Introduce una URL directa válida que comience por https://"
                    }
                    storageMode = CommunityAddon.STORAGE_MODE_URL
                    urlToWrite = cleanUrl
                    onProgress("Publicando enlace del addon…", 0.65f)
                }

                else -> {
                    throw IllegalArgumentException(
                        "Selecciona tu archivo Bedrock (.mcpack, .mcaddon, .mcworld o .zip) o pega un enlace directo HTTPS."
                    )
                }
            }

            onProgress("Guardando ficha y fotos en la comunidad…", 0.92f)
            val payload = mutableMapOf<String, Any?>(
                "authorId" to uid,
                "authorName" to cleanAuthor,
                "title" to cleanTitle,
                "tagline" to cleanTagline,
                "description" to cleanDescription,
                "category" to safeCategory.name,
                "formatExtension" to format.extension,
                "bedrockVersion" to cleanVersion,
                "fileName" to cleanFileName,
                "fileSizeBytes" to (stagedFile?.length() ?: fileSizeBytes),
                "coverKey" to safeCover,
                "coverImageBase64" to cleanCoverPhoto,
                "screenshotBase64List" to cleanScreenshots.takeIf { it.isNotEmpty() },
                "storageMode" to storageMode,
                "chunkCount" to chunkCount.takeIf { storageMode == CommunityAddon.STORAGE_MODE_CHUNKED },
                "downloadUrl" to urlToWrite,
                "packageBase64" to inlineBase64ToWrite,
                "manifestUuid" to manifestUuid?.trim()?.takeIf { it.isNotBlank() }?.take(64),
                "downloadCount" to 0L,
                "likeCount" to 0L,
                "visibility" to CommunityAddon.VISIBILITY_PUBLIC,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            onProgress("¡Publicado!", 1.0f)
            runCatching { stagedFile?.delete() }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun uploadFileChunks(
        docRef: com.google.firebase.firestore.DocumentReference,
        uid: String,
        sourceFile: File,
        totalChunks: Int,
        onProgress: (stage: String, progress: Float) -> Unit
    ) {
        val uploadedChunkIds = mutableListOf<String>()
        try {
            val chunksToUpload = withContext(Dispatchers.IO) {
                val list = mutableListOf<Pair<Int, String>>()
                FileInputStream(sourceFile).use { input ->
                    val buffer = ByteArray(CHUNK_BINARY_SIZE_BYTES)
                    var index = 0
                    while (true) {
                        var offset = 0
                        while (offset < buffer.size) {
                            val bytesRead = input.read(buffer, offset, buffer.size - offset)
                            if (bytesRead < 0) break
                            offset += bytesRead
                        }
                        if (offset <= 0) break
                        val slice = if (offset == buffer.size) buffer else buffer.copyOf(offset)
                        val b64 = Base64.encodeToString(slice, Base64.NO_WRAP)
                        list.add(index to b64)
                        index++
                    }
                }
                list
            }

            chunksToUpload.forEachIndexed { pos, (chunkIndex, b64) ->
                val chunkId = chunkIndex.toString()
                val pct = 0.10f + ((pos + 1).toFloat() / totalChunks.coerceAtLeast(1).toFloat()) * 0.78f
                onProgress("Subiendo paquete Bedrock (${pos + 1}/$totalChunks)…", pct)
                val chunkPayload = mapOf<String, Any>(
                    "authorId" to uid,
                    "visibility" to CommunityAddon.VISIBILITY_PUBLIC,
                    "chunkIndex" to chunkIndex,
                    "dataBase64" to b64,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.collection(SUBCOLLECTION_CHUNKS)
                    .document(chunkId)
                    .set(chunkPayload)
                    .await()
                uploadedChunkIds.add(chunkId)
            }
        } catch (e: Exception) {
            // Best-effort cleanup of orphaned chunks on partial upload failure
            uploadedChunkIds.forEach { id ->
                runCatching { docRef.collection(SUBCOLLECTION_CHUNKS).document(id).delete().await() }
            }
            throw e
        }
    }

    /**
     * Downloads all ordered Base64 chunks for a chunked community Bedrock addon.
     * Rules-aligned query using `whereEqualTo("visibility", "public")`.
     */
    suspend fun fetchAddonChunks(
        addonId: String,
        expectedChunkCount: Int,
        onProgress: (stage: String, progress: Float) -> Unit
    ): List<String> {
        val path = "$COLLECTION_COMMUNITY_ADDONS/$addonId/$SUBCOLLECTION_CHUNKS"
        return try {
            requireUserId()
            onProgress("Descargando paquete Bedrock desde la nube…", 0.25f)
            val snapshot = db.collection(COLLECTION_COMMUNITY_ADDONS)
                .document(addonId)
                .collection(SUBCOLLECTION_CHUNKS)
                .whereEqualTo("visibility", CommunityAddon.VISIBILITY_PUBLIC)
                .get()
                .await()

            val ordered = snapshot.documents
                .mapNotNull { doc ->
                    val index = (doc.get("chunkIndex") as? Number)?.toInt() ?: return@mapNotNull null
                    val data = doc.getString("dataBase64")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    index to data
                }
                .sortedBy { it.first }
                .map { it.second }

            require(ordered.isNotEmpty() && (expectedChunkCount <= 0 || ordered.size >= expectedChunkCount)) {
                "El paquete está incompleto en la nube (${ordered.size}/$expectedChunkCount partes)."
            }
            onProgress("Paquete recibido (${ordered.size} partes)…", 0.62f)
            ordered
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            throw e
        }
    }

    suspend fun incrementDownloadCount(addonId: String): Result<Unit> {
        val docPath = "$COLLECTION_COMMUNITY_ADDONS/$addonId"
        return try {
            requireUserId()
            require(addonId.isNotBlank()) { "ID de addon vacío." }
            db.collection(COLLECTION_COMMUNITY_ADDONS)
                .document(addonId)
                .update(
                    mapOf(
                        "downloadCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Rules-aligned real-time stream of addon IDs liked by the signed-in user.
     */
    fun observeUserLikedAddonIds(): Flow<Set<String>> = flow {
        val uid = requireUserId()
        val path = COLLECTION_ADDON_LIKES
        emitAll(
            db.collection(COLLECTION_ADDON_LIKES)
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { it.getString("addonId") }.toSet()
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Rules-aligned real-time stream of public creator follow links (supports self-follows).
     */
    fun observeAllCreatorFollows(): Flow<List<CreatorFollow>> = flow {
        val uid = requireUserId()
        val path = COLLECTION_CREATOR_FOLLOWS
        emitAll(
            db.collection(COLLECTION_CREATOR_FOLLOWS)
                .whereEqualTo("visibility", CommunityAddon.VISIBILITY_PUBLIC)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CreatorFollow::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Atomically toggles a like for a community addon and adjusts its likeCount by +1 or -1.
     */
    suspend fun toggleAddonLike(addonId: String): Result<Boolean> {
        val docPath = "$COLLECTION_COMMUNITY_ADDONS/$addonId"
        return try {
            val uid = requireUserId()
            require(addonId.isNotBlank()) { "ID de addon vacío." }
            val likeId = "${uid}__${addonId}"
            val addonRef = db.collection(COLLECTION_COMMUNITY_ADDONS).document(addonId)
            val likeRef = db.collection(COLLECTION_ADDON_LIKES).document(likeId)

            val nowLiked = db.runTransaction { tx ->
                val addonSnap = tx.get(addonRef)
                if (!addonSnap.exists()) {
                    throw IllegalStateException("Este addon ya no está disponible.")
                }
                val likeSnap = tx.get(likeRef)
                val currentLikes = (addonSnap.get("likeCount") as? Number)?.toLong() ?: 0L
                if (likeSnap.exists()) {
                    tx.delete(likeRef)
                    if (currentLikes > 0L) {
                        tx.update(
                            addonRef,
                            mapOf(
                                "likeCount" to (currentLikes - 1L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    false
                } else {
                    tx.set(
                        likeRef,
                        mapOf(
                            "userId" to uid,
                            "addonId" to addonId,
                            "visibility" to CommunityAddon.VISIBILITY_PUBLIC,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.update(
                        addonRef,
                        mapOf(
                            "likeCount" to (currentLikes + 1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    true
                }
            }.await()
            Result.success(nowLiked)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Toggles following a creator (intentionally allows self-follow: followerId == creatorId).
     */
    suspend fun toggleCreatorFollow(
        creatorId: String,
        creatorName: String,
        currentlyFollowing: Boolean
    ): Result<Boolean> {
        var docPath = COLLECTION_CREATOR_FOLLOWS
        return try {
            val uid = requireUserId()
            require(creatorId.isNotBlank()) { "ID de creador vacío." }
            val followId = "${uid}__${creatorId}"
            docPath = "$COLLECTION_CREATOR_FOLLOWS/$followId"
            val followRef = db.collection(COLLECTION_CREATOR_FOLLOWS).document(followId)

            if (currentlyFollowing) {
                followRef.delete().await()
                Result.success(false)
            } else {
                val safeName = creatorName.trim().ifBlank { "Creador Bedrock" }.take(60)
                followRef.set(
                    mapOf(
                        "followerId" to uid,
                        "creatorId" to creatorId,
                        "creatorName" to safeName,
                        "visibility" to CommunityAddon.VISIBILITY_PUBLIC,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Lets an addon's author change the cover photo (from gallery or preset) and gallery preview photos.
     */
    suspend fun updateCommunityAddonPhotos(
        addon: CommunityAddon,
        coverKey: String,
        coverImageBase64: String?,
        screenshotBase64List: List<String>
    ): Result<Unit> {
        val docPath = "$COLLECTION_COMMUNITY_ADDONS/${addon.id}"
        return try {
            val uid = requireUserId()
            require(addon.id.isNotBlank()) { "ID de addon vacío." }
            require(addon.authorId == uid) { "Solo el creador del addon puede cambiar su portada y fotos." }

            val safeCover = CoverArtOption.fromKey(coverKey).key
            val rawCoverPhoto = coverImageBase64?.takeIf { it.isNotBlank() }
            val rawScreenshots = screenshotBase64List.filter { it.isNotBlank() }.take(MAX_SCREENSHOTS)

            val availableMediaBudget = if (addon.storageMode == CommunityAddon.STORAGE_MODE_EMBEDDED) {
                val embeddedSize = addon.packageBase64?.length ?: 0
                (MAX_TOTAL_DOCUMENT_MEDIA_CHARS - embeddedSize).coerceAtLeast(16_000)
            } else {
                MAX_TOTAL_DOCUMENT_MEDIA_CHARS
            }

            val (cleanCoverPhoto, cleanScreenshots) = fitMediaToBudget(
                coverPhoto = rawCoverPhoto,
                screenshots = rawScreenshots,
                maxTotalMediaChars = availableMediaBudget
            )

            val updates = mutableMapOf<String, Any>(
                "coverKey" to safeCover,
                "coverImageBase64" to (cleanCoverPhoto ?: FieldValue.delete()),
                "screenshotBase64List" to (cleanScreenshots.takeIf { it.isNotEmpty() } ?: FieldValue.delete()),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            db.collection(COLLECTION_COMMUNITY_ADDONS)
                .document(addon.id)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCommunityAddon(addonId: String): Result<Unit> {
        val docPath = "$COLLECTION_COMMUNITY_ADDONS/$addonId"
        return try {
            val uid = requireUserId()
            require(addonId.isNotBlank()) { "ID de addon vacío." }
            val docRef = db.collection(COLLECTION_COMMUNITY_ADDONS).document(addonId)

            // Clean up any chunks owned by this author first
            runCatching {
                val chunks = docRef.collection(SUBCOLLECTION_CHUNKS)
                    .whereEqualTo("authorId", uid)
                    .get()
                    .await()
                chunks.documents.forEach { chunkDoc ->
                    runCatching { chunkDoc.reference.delete().await() }
                }
            }

            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Automatically fits cover photo and screenshots inside individual field limits and total
     * Firestore document media budget so any combination of user images always saves cleanly.
     */
    private suspend fun fitMediaToBudget(
        coverPhoto: String?,
        screenshots: List<String>,
        maxTotalMediaChars: Int
    ): Pair<String?, List<String>> {
        var fittedCover = coverPhoto?.let { img ->
            if (img.length <= MAX_COVER_IMAGE_BASE64_LENGTH) img
            else AddonImageProcessor.recompressBase64ToFit(img, MAX_COVER_IMAGE_BASE64_LENGTH - 2_000)
        }
        var fittedShots = screenshots.map { shot ->
            if (shot.length <= MAX_SCREENSHOT_BASE64_LENGTH) shot
            else AddonImageProcessor.recompressBase64ToFit(shot, MAX_SCREENSHOT_BASE64_LENGTH - 2_000)
        }

        val totalChars = (fittedCover?.length ?: 0) + fittedShots.sumOf { it.length }
        if (totalChars > maxTotalMediaChars) {
            val itemCount = (if (fittedCover != null) 1 else 0) + fittedShots.size
            if (itemCount > 0) {
                val perItemBudget = (maxTotalMediaChars / itemCount).coerceAtLeast(3_500)
                if (fittedCover != null) {
                    val coverBudget = (perItemBudget * 1.15f).toInt()
                        .coerceAtMost(MAX_COVER_IMAGE_BASE64_LENGTH - 2_000)
                    fittedCover = AddonImageProcessor.recompressBase64ToFit(fittedCover, coverBudget)
                }
                val remaining = (maxTotalMediaChars - (fittedCover?.length ?: 0)).coerceAtLeast(4_000)
                if (fittedShots.isNotEmpty()) {
                    val shotBudget = (remaining / fittedShots.size)
                        .coerceAtMost(MAX_SCREENSHOT_BASE64_LENGTH - 2_000)
                        .coerceAtLeast(3_000)
                    fittedShots = fittedShots.map { shot ->
                        AddonImageProcessor.recompressBase64ToFit(shot, shotBudget)
                    }
                }
            }
        }
        return fittedCover to fittedShots
    }

    private fun ensureExtensionFileName(raw: String, format: PackageFormat): String {
        val base = raw
            .replace(Regex("\\.(mcworld|mcaddon|mcpack|zip)$", RegexOption.IGNORE_CASE), "")
            .lowercase()
            .replace(Regex("[^a-z0-9_-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifBlank { "bedrock_addon" }
        return "$base${format.extension}"
    }

    companion object {
        const val COLLECTION_COMMUNITY_ADDONS = "community_addons"
        const val COLLECTION_CREATOR_PROFILES = "creator_profiles"
        const val COLLECTION_ADDON_LIKES = "addon_likes"
        const val COLLECTION_CREATOR_FOLLOWS = "creator_follows"
        const val SUBCOLLECTION_CHUNKS = "chunks"
        const val MAX_EMBEDDED_BASE64_LENGTH = 780_000
        const val MAX_COVER_IMAGE_BASE64_LENGTH = 110_000
        const val MAX_SCREENSHOT_BASE64_LENGTH = 90_000
        const val MAX_AVATAR_BASE64_LENGTH = 70_000
        const val MAX_SCREENSHOTS = 6
        const val MAX_TOTAL_DOCUMENT_MEDIA_CHARS = 860_000
        const val CHUNK_BINARY_SIZE_BYTES = 450 * 1024 // ~600 KB Base64 per Firestore chunk doc
        const val MAX_CHUNK_COUNT = 50
        const val MAX_CHUNKED_FILE_BYTES = 20L * 1024L * 1024L // 20 MB direct cloud upload
    }
}
