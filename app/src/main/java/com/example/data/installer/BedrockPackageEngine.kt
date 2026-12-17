package com.example.data.installer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.data.model.AddonItem
import com.example.data.model.BedrockPackKind
import com.example.data.model.PackageFormat
import com.example.data.model.PackageInspection
import com.example.data.remote.StagedLocalPackage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class BedrockPackageEngine(private val context: Context) {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun getAddonsDirectory(): File {
        val dir = File(context.filesDir, "addons")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun calculateStorageUsedBytes(): Long {
        val dir = getAddonsDirectory()
        return dir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
    }

    fun deleteFileSafely(filePath: String) {
        runCatching {
            val file = File(filePath)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    fun clearAllAddonFiles() {
        getAddonsDirectory().listFiles()?.forEach { file ->
            runCatching { file.delete() }
        }
    }

    /**
     * Packages a genuine, structurally valid Minecraft Bedrock .mcpack, .mcaddon, or .mcworld
     * ZIP archive into private app storage ready for 1-tap FileProvider import.
     */
    suspend fun buildCatalogPackage(
        addon: AddonItem,
        onProgress: (stage: String, progress: Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        onProgress("Preparando paquete ${addon.format.extension}…", 0.15f)
        delay(180)

        val fileName = "${addon.slug}${addon.format.extension}"
        val targetFile = File(getAddonsDirectory(), fileName)

        onProgress("Generando manifest.json y recursos Bedrock…", 0.50f)
        delay(220)

        val iconBytes = generatePackIconPngBytes(addon.format)

        ZipOutputStream(FileOutputStream(targetFile)).use { zos ->
            when (addon.format) {
                PackageFormat.MCPACK -> writeSinglePackEntries(
                    zos = zos,
                    prefix = "",
                    addon = addon,
                    moduleType = if (addon.packKind == BedrockPackKind.RESOURCE_PACK) "resources" else "data",
                    iconBytes = iconBytes
                )
                PackageFormat.MCADDON -> {
                    writeSinglePackEntries(
                        zos = zos,
                        prefix = "${addon.slug}_BP/",
                        addon = addon,
                        moduleType = "data",
                        iconBytes = iconBytes
                    )
                    writeSinglePackEntries(
                        zos = zos,
                        prefix = "${addon.slug}_RP/",
                        addon = addon,
                        moduleType = "resources",
                        iconBytes = iconBytes
                    )
                }
                PackageFormat.MCWORLD -> writeWorldEntries(
                    zos = zos,
                    addon = addon,
                    iconBytes = iconBytes
                )
            }
        }

        onProgress("Verificando integridad del paquete…", 0.88f)
        delay(160)

        val inspection = inspectPackage(targetFile)
        if (!inspection.isValidStructure) {
            targetFile.delete()
            error("El archivo generado no superó la verificación de estructura Bedrock.")
        }

        onProgress("Listo para importar en Minecraft", 1.0f)
        targetFile
    }

    /**
     * Downloads a remote .mcpack, .mcaddon, or .mcworld file via OkHttp with live progress.
     */
    suspend fun downloadFromDirectUrl(
        rawUrl: String,
        onProgress: (stage: String, progress: Float) -> Unit
    ): Pair<File, PackageFormat> = withContext(Dispatchers.IO) {
        val trimmed = rawUrl.trim()
        require(trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
            "Introduce una URL válida que comience por https://"
        }

        onProgress("Conectando con el servidor…", 0.1f)
        val request = Request.Builder()
            .url(trimmed)
            .header("User-Agent", "BedrockHub-Android/1.0")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("No se pudo descargar el archivo (HTTP ${response.code}).")
            }
            val body = response.body ?: error("La respuesta del servidor está vacía.")
            val totalBytes = body.contentLength()
            if (totalBytes > MAX_REMOTE_FILE_BYTES) {
                error("El archivo supera el límite de 150 MB.")
            }

            val guessedName = extractFileNameFromUrl(trimmed, response.header("Content-Disposition"))
            val format = detectSupportedFormat(guessedName)
                ?: error("El enlace debe apuntar a un archivo .mcpack, .mcaddon o .mcworld.")

            val safeFileName = sanitizeFileName(guessedName, format)
            val tempFile = File(getAddonsDirectory(), "$safeFileName.tmp")
            val finalFile = File(getAddonsDirectory(), safeFileName)

            try {
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(8 * 1024)
                        var bytesCopied = 0L
                        var read = input.read(buffer)
                        while (read >= 0) {
                            output.write(buffer, 0, read)
                            bytesCopied += read
                            if (bytesCopied > MAX_REMOTE_FILE_BYTES) {
                                error("El archivo descargado excede 150 MB.")
                            }
                            val pct = if (totalBytes > 0L) {
                                (0.15f + (bytesCopied.toFloat() / totalBytes.toFloat()) * 0.70f).coerceIn(0.15f, 0.85f)
                            } else {
                                0.55f
                            }
                            onProgress("Descargando ${formatBytes(bytesCopied)}…", pct)
                            read = input.read(buffer)
                        }
                    }
                }

                onProgress("Validando paquete ZIP Bedrock…", 0.90f)
                if (!isValidZipSignature(tempFile)) {
                    error("El archivo descargado no es un paquete ZIP Bedrock válido (.mcpack / .mcworld).")
                }

                if (finalFile.exists()) finalFile.delete()
                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                }
                onProgress("Descarga completada", 1.0f)
                finalFile to format
            } catch (e: Exception) {
                tempFile.delete()
                throw e
            }
        }
    }

    /**
     * Imports a user-selected local .mcpack, .mcaddon, .mcworld, or Bedrock .zip file via SAF.
     */
    suspend fun importLocalUri(
        uri: Uri,
        onProgress: (stage: String, progress: Float) -> Unit
    ): Triple<File, PackageFormat, String> = withContext(Dispatchers.IO) {
        onProgress("Leyendo archivo seleccionado…", 0.25f)
        val displayName = resolveDisplayName(uri) ?: "addon_importado.mcpack"
        val tempFile = File(context.cacheDir, "import_${System.currentTimeMillis()}.tmp")

        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read = input.read(buffer)
                    while (read >= 0) {
                        output.write(buffer, 0, read)
                        read = input.read(buffer)
                    }
                }
            } ?: error("No se pudo leer el archivo seleccionado.")

            onProgress("Verificando estructura Bedrock…", 0.72f)
            if (!isValidZipSignature(tempFile)) {
                error("El archivo seleccionado está dañado o no es un paquete ZIP Bedrock válido (.mcpack, .mcaddon o .mcworld).")
            }

            val format = detectSupportedFormat(displayName)
                ?: detectFormatFromZipContents(tempFile)
                ?: error("Selecciona un archivo compatible de Minecraft Bedrock: .mcpack, .mcaddon, .mcworld o .zip")

            val safeName = sanitizeFileName(displayName, format)
            val destination = File(getAddonsDirectory(), safeName)
            if (destination.exists()) destination.delete()
            if (!tempFile.renameTo(destination)) {
                tempFile.copyTo(destination, overwrite = true)
            }

            val cleanTitle = cleanBaseDisplayName(displayName)
            onProgress("Listo para importar en Minecraft", 1.0f)
            Triple(destination, format, cleanTitle)
        } finally {
            runCatching { if (tempFile.exists()) tempFile.delete() }
        }
    }

    /**
     * Stages a user-selected local .mcpack, .mcaddon, .mcworld, or Bedrock .zip file via SAF
     * for community publishing. Supports direct cloud uploads up to 20 MB (inline or chunked).
     */
    suspend fun stageLocalPackageForUpload(uri: Uri): StagedLocalPackage = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(uri) ?: "mi_addon.mcaddon"
        val stagedDir = File(context.cacheDir, "staged_uploads").apply {
            if (!exists()) mkdirs()
            // Clean previous staged files to keep app cache lean
            listFiles()?.forEach { runCatching { it.delete() } }
        }
        val tempFile = File(stagedDir, "stage_${System.currentTimeMillis()}.tmp")

        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var totalCopied = 0L
                    var read = input.read(buffer)
                    while (read >= 0) {
                        output.write(buffer, 0, read)
                        totalCopied += read
                        if (totalCopied > MAX_REMOTE_FILE_BYTES) {
                            error("El archivo supera el límite máximo de 150 MB.")
                        }
                        read = input.read(buffer)
                    }
                }
            } ?: error("No se pudo leer el archivo seleccionado.")

            if (!isValidZipSignature(tempFile)) {
                error("El archivo no es un paquete Bedrock válido (.mcpack, .mcaddon, .mcworld o .zip).")
            }

            val format = detectSupportedFormat(displayName)
                ?: detectFormatFromZipContents(tempFile)
                ?: PackageFormat.MCADDON

            val safeName = sanitizeFileName(displayName, format)
            val finalStagedFile = File(stagedDir, safeName)
            if (finalStagedFile.exists()) finalStagedFile.delete()
            if (!tempFile.renameTo(finalStagedFile)) {
                tempFile.copyTo(finalStagedFile, overwrite = true)
                tempFile.delete()
            }

            val inspection = inspectPackage(finalStagedFile)
            val sizeBytes = finalStagedFile.length()
            val fitsDirectCloud = sizeBytes <= MAX_DIRECT_CLOUD_UPLOAD_BYTES
            val fitsInline = sizeBytes <= MAX_EMBEDDED_UPLOAD_BYTES
            val base64 = if (fitsInline) {
                Base64.encodeToString(finalStagedFile.readBytes(), Base64.NO_WRAP)
            } else {
                null
            }

            if (!fitsDirectCloud) {
                runCatching { finalStagedFile.delete() }
            }

            val cleanedManifestName = cleanManifestText(inspection.manifestName)
                ?.takeUnless { it.equals("pack.name", ignoreCase = true) }
                ?: cleanBaseDisplayName(displayName)
            val cleanedManifestDesc = cleanManifestText(inspection.manifestDescription)
                ?.takeUnless { it.equals("pack.description", ignoreCase = true) }

            StagedLocalPackage(
                fileName = safeName,
                format = format,
                fileSizeBytes = sizeBytes,
                manifestName = cleanedManifestName,
                manifestDescription = cleanedManifestDesc,
                manifestUuid = inspection.headerUuid,
                minEngineVersion = inspection.minEngineVersion,
                stagedFilePath = if (fitsDirectCloud) finalStagedFile.absolutePath else null,
                base64Content = base64,
                requiresExternalUrl = !fitsDirectCloud
            )
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            throw e
        }
    }

    /**
     * Decodes a community addon's embedded Base64 ZIP package to private storage for 1-tap Minecraft import.
     */
    suspend fun writeBase64PackageToDisk(
        fileName: String,
        format: PackageFormat,
        packageBase64: String,
        onProgress: (stage: String, progress: Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        onProgress("Descargando paquete de la comunidad…", 0.30f)
        val decodedBytes = Base64.decode(packageBase64, Base64.DEFAULT)
        val safeName = sanitizeFileName(fileName, format)
        val targetFile = File(getAddonsDirectory(), safeName)

        onProgress("Guardando $safeName…", 0.70f)
        targetFile.writeBytes(decodedBytes)

        onProgress("Verificando integridad Bedrock…", 0.90f)
        if (!isValidZipSignature(targetFile)) {
            targetFile.delete()
            error("El paquete comunitario no tiene una firma ZIP válida.")
        }
        onProgress("Listo para importar en Minecraft", 1.0f)
        targetFile
    }

    /**
     * Streams ordered Base64 chunks directly to disk as a .mcpack, .mcaddon, or .mcworld file
     * for 1-tap Minecraft Bedrock import.
     */
    suspend fun writeChunksToDisk(
        fileName: String,
        format: PackageFormat,
        chunksBase64: List<String>,
        onProgress: (stage: String, progress: Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        require(chunksBase64.isNotEmpty()) { "El paquete comunitario no contiene partes descargables." }
        val safeName = sanitizeFileName(fileName, format)
        val tempFile = File(getAddonsDirectory(), "$safeName.part")
        val targetFile = File(getAddonsDirectory(), safeName)

        try {
            FileOutputStream(tempFile).use { output ->
                chunksBase64.forEachIndexed { index, chunkB64 ->
                    val decoded = Base64.decode(chunkB64, Base64.DEFAULT)
                    output.write(decoded)
                    val pct = 0.65f + ((index + 1).toFloat() / chunksBase64.size.toFloat()) * 0.25f
                    onProgress("Ensamblando paquete (${index + 1}/${chunksBase64.size})…", pct)
                }
            }

            onProgress("Verificando integridad Bedrock…", 0.94f)
            if (!isValidZipSignature(tempFile)) {
                error("El paquete comunitario ensamblado no es un archivo ZIP Bedrock válido.")
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            onProgress("Listo para importar en Minecraft", 1.0f)
            targetFile
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            throw e
        }
    }

    suspend fun exportToUri(sourcePath: String, destinationUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val sourceFile = File(sourcePath)
        if (!sourceFile.exists()) return@withContext false
        runCatching {
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            }
            true
        }.getOrDefault(false)
    }

    suspend fun inspectPackage(file: File): PackageInspection = withContext(Dispatchers.IO) {
        val format = PackageFormat.fromExtension(file.name)
        if (!file.exists() || !isValidZipSignature(file)) {
            return@withContext PackageInspection(
                fileName = file.name,
                filePath = file.absolutePath,
                fileSizeBytes = if (file.exists()) file.length() else 0L,
                format = format,
                manifestName = null,
                manifestDescription = null,
                headerUuid = null,
                moduleType = null,
                minEngineVersion = null,
                entries = emptyList(),
                isValidStructure = false
            )
        }

        val entries = mutableListOf<String>()
        var manifestName: String? = null
        var manifestDesc: String? = null
        var headerUuid: String? = null
        var moduleType: String? = null
        var minEngine: String? = null
        var hasManifestOrLevel = false

        runCatching {
            ZipFile(file).use { zip ->
                val enumEntries = zip.entries()
                while (enumEntries.hasMoreElements()) {
                    val entry = enumEntries.nextElement()
                    entries.add(entry.name)

                    if (entry.name.endsWith("manifest.json", ignoreCase = true) && manifestName == null) {
                        hasManifestOrLevel = true
                        val text = zip.getInputStream(entry).bufferedReader().use { it.readText() }
                        val json = JSONObject(text)
                        val header = json.optJSONObject("header")
                        if (header != null) {
                            manifestName = header.optString("name").takeIf { it.isNotBlank() }
                            manifestDesc = header.optString("description").takeIf { it.isNotBlank() }
                            headerUuid = header.optString("uuid").takeIf { it.isNotBlank() }
                            val engineArr = header.optJSONArray("min_engine_version")
                            if (engineArr != null && engineArr.length() >= 3) {
                                minEngine = "${engineArr.optInt(0)}.${engineArr.optInt(1)}.${engineArr.optInt(2)}"
                            }
                        }
                        val modules = json.optJSONArray("modules")
                        if (modules != null && modules.length() > 0) {
                            moduleType = modules.optJSONObject(0)?.optString("type")
                        }
                    } else if (entry.name.equals("levelname.txt", ignoreCase = true)) {
                        hasManifestOrLevel = true
                        if (manifestName == null) {
                            manifestName = zip.getInputStream(entry).bufferedReader().use { it.readText() }.trim()
                        }
                    }
                }
            }
        }

        PackageInspection(
            fileName = file.name,
            filePath = file.absolutePath,
            fileSizeBytes = file.length(),
            format = format,
            manifestName = manifestName,
            manifestDescription = manifestDesc,
            headerUuid = headerUuid,
            moduleType = moduleType ?: if (format == PackageFormat.MCWORLD) "world_template" else null,
            minEngineVersion = minEngine,
            entries = entries.sorted().take(24),
            isValidStructure = entries.isNotEmpty() && hasManifestOrLevel
        )
    }

    private fun writeSinglePackEntries(
        zos: ZipOutputStream,
        prefix: String,
        addon: AddonItem,
        moduleType: String,
        iconBytes: ByteArray
    ) {
        val headerUuid = deterministicUuid("${addon.id}-$moduleType-header")
        val moduleUuid = deterministicUuid("${addon.id}-$moduleType-module")

        val manifestJson = JSONObject().apply {
            put("format_version", 2)
            put("header", JSONObject().apply {
                put("name", addon.title)
                put("description", addon.tagline)
                put("uuid", headerUuid)
                put("version", JSONArray(listOf(1, 0, 0)))
                put("min_engine_version", JSONArray(addon.minEngineVersion))
            })
            put("modules", JSONArray().apply {
                put(JSONObject().apply {
                    put("description", addon.description)
                    put("type", moduleType)
                    put("uuid", moduleUuid)
                    put("version", JSONArray(listOf(1, 0, 0)))
                })
            })
            put("metadata", JSONObject().apply {
                put("authors", JSONArray(listOf(addon.creator)))
                put("generated_with", JSONObject().apply {
                    put("bedrockhub", JSONArray(listOf("1.0.0")))
                })
            })
        }

        writeTextEntry(zos, "${prefix}manifest.json", manifestJson.toString(2))
        writeBinaryEntry(zos, "${prefix}pack_icon.png", iconBytes)

        if (moduleType == "data") {
            val fnContent = buildString {
                appendLine("# ${addon.title} - Setup function")
                appendLine("say [BedrockHub] ${addon.title} activado correctamente.")
                appendLine("playsound random.levelup @a")
            }
            writeTextEntry(zos, "${prefix}functions/setup.mcfunction", fnContent)
            writeTextEntry(
                zos,
                "${prefix}functions/tick.json",
                JSONObject().put("values", JSONArray()).toString(2)
            )
        } else {
            val langContent = buildString {
                appendLine("pack.name=${addon.title}")
                appendLine("pack.description=${addon.tagline}")
            }
            writeTextEntry(zos, "${prefix}texts/es_ES.lang", langContent)
            writeTextEntry(zos, "${prefix}texts/en_US.lang", langContent)
            writeTextEntry(
                zos,
                "${prefix}texts/languages.json",
                JSONArray(listOf("es_ES", "en_US")).toString(2)
            )
        }
    }

    private fun writeWorldEntries(
        zos: ZipOutputStream,
        addon: AddonItem,
        iconBytes: ByteArray
    ) {
        val headerUuid = deterministicUuid("${addon.id}-world-header")
        val bpUuid = deterministicUuid("${addon.id}-world-bp")
        val bpModuleUuid = deterministicUuid("${addon.id}-world-bp-mod")

        writeTextEntry(zos, "levelname.txt", addon.title)
        writeBinaryEntry(zos, "world_icon.png", iconBytes)

        val manifestJson = JSONObject().apply {
            put("format_version", 2)
            put("header", JSONObject().apply {
                put("name", addon.title)
                put("description", addon.tagline)
                put("uuid", headerUuid)
                put("version", JSONArray(listOf(1, 0, 0)))
                put("base_game_version", JSONArray(addon.minEngineVersion))
                put("min_engine_version", JSONArray(addon.minEngineVersion))
                put("lock_template_options", false)
            })
            put("modules", JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "world_template")
                    put("uuid", deterministicUuid("${addon.id}-world-module"))
                    put("version", JSONArray(listOf(1, 0, 0)))
                })
            })
        }
        writeTextEntry(zos, "manifest.json", manifestJson.toString(2))

        val worldBehaviorPacks = JSONArray().apply {
            put(JSONObject().apply {
                put("pack_id", bpUuid)
                put("version", JSONArray(listOf(1, 0, 0)))
            })
        }
        writeTextEntry(zos, "world_behavior_packs.json", worldBehaviorPacks.toString(2))

        val embeddedBpManifest = JSONObject().apply {
            put("format_version", 2)
            put("header", JSONObject().apply {
                put("name", "${addon.title} Core")
                put("description", addon.tagline)
                put("uuid", bpUuid)
                put("version", JSONArray(listOf(1, 0, 0)))
                put("min_engine_version", JSONArray(addon.minEngineVersion))
            })
            put("modules", JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "data")
                    put("uuid", bpModuleUuid)
                    put("version", JSONArray(listOf(1, 0, 0)))
                })
            })
        }
        writeTextEntry(zos, "behavior_packs/${addon.slug}_bp/manifest.json", embeddedBpManifest.toString(2))
        writeTextEntry(
            zos,
            "behavior_packs/${addon.slug}_bp/functions/welcome.mcfunction",
            "title @a title ${addon.title}\ntitle @a subtitle BedrockHub"
        )
    }

    private fun writeTextEntry(zos: ZipOutputStream, path: String, content: String) {
        val bytes = content.toByteArray(StandardCharsets.UTF_8)
        writeBinaryEntry(zos, path, bytes)
    }

    private fun writeBinaryEntry(zos: ZipOutputStream, path: String, bytes: ByteArray) {
        zos.putNextEntry(ZipEntry(path))
        zos.write(bytes)
        zos.closeEntry()
    }

    private fun generatePackIconPngBytes(format: PackageFormat): ByteArray {
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bgColor = when (format) {
            PackageFormat.MCPACK -> 0xFF0B5236.toInt()
            PackageFormat.MCWORLD -> 0xFF0C4A6E.toInt()
            PackageFormat.MCADDON -> 0xFF4C1D95.toInt()
        }
        val accentColor = when (format) {
            PackageFormat.MCPACK -> 0xFFC084FC.toInt()
            PackageFormat.MCWORLD -> 0xFF38BDF8.toInt()
            PackageFormat.MCADDON -> 0xFFC084FC.toInt()
        }
        canvas.drawColor(bgColor)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
        canvas.drawRect(14f, 14f, 50f, 50f, paint)
        val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0F1714.toInt() }
        canvas.drawRect(24f, 24f, 40f, 40f, innerPaint)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        return out.toByteArray()
    }

    private fun deterministicUuid(seed: String): String =
        UUID.nameUUIDFromBytes(seed.toByteArray(StandardCharsets.UTF_8)).toString()

    private fun resolveDisplayName(uri: Uri): String? {
        var result: String? = null
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) result = cursor.getString(idx)
                    }
                }
            }
        }
        return result ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun extractFileNameFromUrl(url: String, contentDisposition: String?): String {
        if (!contentDisposition.isNullOrBlank()) {
            val regex = Regex("filename=\"?([^\";]+)\"?", RegexOption.IGNORE_CASE)
            val match = regex.find(contentDisposition)
            if (match != null) return match.groupValues[1]
        }
        val cleanPath = url.substringBefore('?').substringBefore('#')
        return cleanPath.substringAfterLast('/').ifBlank { "addon_descargado.mcpack" }
    }

    private fun detectSupportedFormat(fileName: String): PackageFormat? {
        val lower = fileName.lowercase().trim()
        return when {
            lower.endsWith(".mcworld") || lower.endsWith(".mcworld.zip") -> PackageFormat.MCWORLD
            lower.endsWith(".mcaddon") || lower.endsWith(".mcaddon.zip") -> PackageFormat.MCADDON
            lower.endsWith(".mcpack") || lower.endsWith(".mcpack.zip") -> PackageFormat.MCPACK
            else -> null
        }
    }

    private fun detectFormatFromZipContents(file: File): PackageFormat? {
        return runCatching {
            ZipFile(file).use { zip ->
                var manifestCount = 0
                var hasNestedMcpack = false
                var hasWorldMarkers = false
                val enumEntries = zip.entries()
                while (enumEntries.hasMoreElements()) {
                    val name = enumEntries.nextElement().name.lowercase()
                    if (name == "levelname.txt" || name.endsWith("/levelname.txt") || name == "level.dat" || name.endsWith("/level.dat")) {
                        hasWorldMarkers = true
                    }
                    if (name.endsWith(".mcpack")) {
                        hasNestedMcpack = true
                    }
                    if (name == "manifest.json" || name.endsWith("/manifest.json")) {
                        manifestCount++
                    }
                }
                when {
                    hasWorldMarkers -> PackageFormat.MCWORLD
                    hasNestedMcpack || manifestCount >= 2 -> PackageFormat.MCADDON
                    manifestCount == 1 -> PackageFormat.MCPACK
                    else -> PackageFormat.MCADDON
                }
            }
        }.getOrNull()
    }

    private fun cleanManifestText(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val stripped = raw
            .replace(Regex("§[0-9a-fA-Fk-oK-OrR]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return stripped.takeIf { it.isNotBlank() }
    }

    private fun cleanBaseDisplayName(displayName: String): String {
        val stripped = displayName
            .replace(Regex("\\.(mcworld|mcaddon|mcpack)\\.zip$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\.(mcworld|mcaddon|mcpack|zip)$", RegexOption.IGNORE_CASE), "")
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        return stripped.replaceFirstChar { it.uppercase() }.ifBlank { "Mi Addon Bedrock" }
    }

    private fun sanitizeFileName(rawName: String, format: PackageFormat): String {
        val withoutExt = rawName
            .replace(Regex("\\.(mcworld|mcaddon|mcpack)\\.zip$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\.(mcworld|mcaddon|mcpack|zip)$", RegexOption.IGNORE_CASE), "")
        val base = withoutExt
            .lowercase()
            .replace(Regex("[^a-z0-9_-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(80)
            .ifBlank { "bedrock_pack_${System.currentTimeMillis()}" }
        return "$base${format.extension}"
    }

    private fun isValidZipSignature(file: File): Boolean {
        if (!file.exists() || file.length() < 4) return false
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(4)
                val count = input.read(header)
                count == 4 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
            }
        }.getOrDefault(false)
    }

    companion object {
        private const val MAX_REMOTE_FILE_BYTES = 150L * 1024L * 1024L
        const val MAX_EMBEDDED_UPLOAD_BYTES = 350L * 1024L
        const val MAX_DIRECT_CLOUD_UPLOAD_BYTES = 20L * 1024L * 1024L

        fun formatBytes(bytes: Long): String {
            return when {
                bytes < 1024L -> "$bytes B"
                bytes < 1024L * 1024L -> String.format("%.1f KB", bytes / 1024.0)
                else -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
            }
        }
    }
}
