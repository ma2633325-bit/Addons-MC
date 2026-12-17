package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Universal image decoder & Firestore-safe JPEG optimizer.
 * Accepts ANY image format (JPEG, PNG with/without alpha, WebP, HEIC/HEIF, AVIF, GIF first frame, BMP)
 * at any resolution or aspect ratio from both the Android Photo Picker and SAF Files/Downloads.
 */
object AddonImageProcessor {

    const val MAX_COVER_BASE64_CHARS = 100_000
    const val MAX_SCREENSHOT_BASE64_CHARS = 78_000
    const val MAX_AVATAR_BASE64_CHARS = 60_000
    const val MAX_SCREENSHOT_COUNT = 6
    private const val MAX_RAW_IMAGE_STREAM_BYTES = 35 * 1024 * 1024 // 35 MB safety cap

    private val bitmapCache = LruCache<String, ImageBitmap>(64)

    private fun cacheKey(base64: String): String =
        "${base64.length}_${base64.hashCode()}_${base64.take(24)}"

    fun getCachedBitmap(base64: String?): ImageBitmap? {
        if (base64.isNullOrBlank()) return null
        return bitmapCache.get(cacheKey(base64))
    }

    suspend fun decodeBase64ToImageBitmap(base64: String?): ImageBitmap? {
        if (base64.isNullOrBlank()) return null
        val key = cacheKey(base64)
        bitmapCache.get(key)?.let { return it }

        return withContext(Dispatchers.Default) {
            runCatching {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
                val imageBitmap = bmp.asImageBitmap()
                bitmapCache.put(key, imageBitmap)
                imageBitmap
            }.getOrNull()
        }
    }

    suspend fun encodeCoverPhoto(context: Context, uri: Uri): String =
        encodeUriToBase64Jpeg(
            context = context,
            uri = uri,
            maxWidth = 768,
            maxHeight = 460,
            maxBase64Chars = MAX_COVER_BASE64_CHARS
        )

    suspend fun encodeScreenshotPhoto(context: Context, uri: Uri): String =
        encodeUriToBase64Jpeg(
            context = context,
            uri = uri,
            maxWidth = 680,
            maxHeight = 420,
            maxBase64Chars = MAX_SCREENSHOT_BASE64_CHARS
        )

    suspend fun encodeAvatarPhoto(context: Context, uri: Uri): String =
        encodeUriToBase64Jpeg(
            context = context,
            uri = uri,
            maxWidth = 320,
            maxHeight = 320,
            maxBase64Chars = MAX_AVATAR_BASE64_CHARS
        )

    /**
     * Automatically shrinks an existing Base64 image to fit a tighter character budget
     * (for example, when adding multiple photos to an embedded compact addon document)
     * so saving never fails due to combined document size.
     */
    suspend fun recompressBase64ToFit(base64: String, targetMaxChars: Int): String {
        val safeTarget = targetMaxChars.coerceAtLeast(3_000)
        if (base64.length <= safeTarget) return base64

        return withContext(Dispatchers.Default) {
            val rawBytes = Base64.decode(base64, Base64.DEFAULT)
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                ?: return@withContext base64
            val flattened = flattenAlphaAndScale(decoded, 640, 420)
            if (flattened !== decoded) {
                decoded.recycle()
            }
            compressBitmapToFit(flattened, safeTarget)
        }
    }

    private suspend fun encodeUriToBase64Jpeg(
        context: Context,
        uri: Uri,
        maxWidth: Int,
        maxHeight: Int,
        maxBase64Chars: Int
    ): String = withContext(Dispatchers.IO) {
        val decoded = decodeAnyImageUri(
            context = context.applicationContext,
            uri = uri,
            maxWidth = maxWidth,
            maxHeight = maxHeight
        ) ?: throw IllegalArgumentException(
            "No se pudo leer este archivo como imagen. Comprueba que no esté dañado."
        )

        val working = flattenAlphaAndScale(decoded, maxWidth, maxHeight)
        if (working !== decoded) {
            decoded.recycle()
        }

        compressBitmapToFit(working, maxBase64Chars)
    }

    /**
     * Multi-strategy universal image decoder:
     * 1. Android ImageDecoder from ContentResolver (API 28+): handles HEIC, HEIF, AVIF, WebP,
     *    animated GIF first frame, PNG (8/16-bit), JPEG, BMP + automatic EXIF rotation & safe downsampling.
     * 2. Buffered byte-stream fallback (supports single-use remote streams from Drive/Downloads/Telegram)
     *    via ImageDecoder.createSource(ByteBuffer) and BitmapFactory.decodeByteArray.
     */
    private fun decodeAnyImageUri(
        context: Context,
        uri: Uri,
        maxWidth: Int,
        maxHeight: Int
    ): Bitmap? {
        val resolver = context.contentResolver

        // Strategy 1: Direct ImageDecoder on API 28+ (best format coverage + EXIF auto-rotation)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val direct = runCatching {
                val source = ImageDecoder.createSource(resolver, uri)
                decodeWithImageDecoder(source, maxWidth, maxHeight)
            }.getOrNull()
            if (direct != null) return direct
        }

        // Strategy 2: Read single-use stream once into memory (for cloud/provider URIs without seekable FD)
        val rawBytes = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_RAW_IMAGE_STREAM_BYTES) {
                        throw IllegalArgumentException("La imagen seleccionada supera 35 MB.")
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
        }.getOrNull()

        if (rawBytes != null && rawBytes.isNotEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val fromBuffer = runCatching {
                    val source = ImageDecoder.createSource(ByteBuffer.wrap(rawBytes))
                    decodeWithImageDecoder(source, maxWidth, maxHeight)
                }.getOrNull()
                if (fromBuffer != null) return fromBuffer
            }

            val fromFactory = runCatching {
                decodeBytesWithBitmapFactory(rawBytes, maxWidth, maxHeight)
            }.getOrNull()
            if (fromFactory != null) return fromFactory
        }

        // Strategy 3: Two-pass BitmapFactory stream fallback (lowest memory footprint on API < 28)
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return@runCatching null

            var sampleSize = 1
            while ((srcW / sampleSize) > maxWidth * 2 || (srcH / sampleSize) > maxHeight * 2) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }.getOrNull()
    }

    private fun decodeWithImageDecoder(
        source: ImageDecoder.Source,
        maxWidth: Int,
        maxHeight: Int
    ): Bitmap {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            throw UnsupportedOperationException("ImageDecoder requires API 28+")
        }
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val srcW = info.size.width
            val srcH = info.size.height
            val capW = maxWidth * 2
            val capH = maxHeight * 2
            if (srcW > capW || srcH > capH) {
                val ratio = max(srcW.toFloat() / capW.toFloat(), srcH.toFloat() / capH.toFloat())
                val targetW = (srcW / ratio).roundToInt().coerceAtLeast(1)
                val targetH = (srcH / ratio).roundToInt().coerceAtLeast(1)
                decoder.setTargetSize(targetW, targetH)
            }
        }
    }

    private fun decodeBytesWithBitmapFactory(
        bytes: ByteArray,
        maxWidth: Int,
        maxHeight: Int
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        var sampleSize = 1
        while ((srcW / sampleSize) > maxWidth * 2 || (srcH / sampleSize) > maxHeight * 2) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun compressBitmapToFit(initialBitmap: Bitmap, maxBase64Chars: Int): String {
        var working = initialBitmap
        try {
            val qualities = listOf(82, 70, 58, 46, 36, 26, 18)
            for (scaleAttempt in 0..5) {
                for (quality in qualities) {
                    val baos = ByteArrayOutputStream()
                    working.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                    val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    if (encoded.length in 16..maxBase64Chars) {
                        return encoded
                    }
                }
                if (scaleAttempt < 5) {
                    val nextW = (working.width * 0.72f).roundToInt().coerceAtLeast(96)
                    val nextH = (working.height * 0.72f).roundToInt().coerceAtLeast(72)
                    val smaller = scaleDownIfNeeded(working, nextW, nextH)
                    if (smaller !== working) {
                        working.recycle()
                        working = smaller
                    }
                }
            }

            // Ultra-compact guaranteed fallback so any valid image succeeds even under tight budgets
            val ultraCompact = scaleDownIfNeeded(working, 128, 96)
            if (ultraCompact !== working) {
                working.recycle()
                working = ultraCompact
            }
            val fallbackOut = ByteArrayOutputStream()
            working.compress(Bitmap.CompressFormat.JPEG, 14, fallbackOut)
            val fallbackEncoded = Base64.encodeToString(fallbackOut.toByteArray(), Base64.NO_WRAP)
            if (fallbackEncoded.length in 16..maxBase64Chars) {
                return fallbackEncoded
            }

            val tinyFallback = scaleDownIfNeeded(working, 64, 48)
            if (tinyFallback !== working) {
                working.recycle()
                working = tinyFallback
            }
            val tinyOut = ByteArrayOutputStream()
            working.compress(Bitmap.CompressFormat.JPEG, 12, tinyOut)
            val tinyEncoded = Base64.encodeToString(tinyOut.toByteArray(), Base64.NO_WRAP)
            if (tinyEncoded.length in 16..maxBase64Chars) {
                return tinyEncoded
            }
            throw IllegalArgumentException("No se pudo optimizar la imagen seleccionada. Intenta con otra foto.")
        } finally {
            if (!working.isRecycled) {
                working.recycle()
            }
        }
    }

    private fun flattenAlphaAndScale(bitmap: Bitmap, maxWidth: Int, maxHeight: Int): Bitmap {
        val scaled = scaleDownIfNeeded(bitmap, maxWidth, maxHeight)
        val needsCopy = scaled.hasAlpha() ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && scaled.config == Bitmap.Config.HARDWARE) ||
            scaled.config != Bitmap.Config.ARGB_8888
        if (!needsCopy) return scaled

        val opaque = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(opaque)
        canvas.drawColor(Color.parseColor("#120B21"))
        canvas.drawBitmap(scaled, Matrix(), null)
        if (scaled !== bitmap) {
            scaled.recycle()
        }
        return opaque
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxWidth: Int, maxHeight: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxWidth && height <= maxHeight) return bitmap

        val ratio = max(width.toFloat() / maxWidth.toFloat(), height.toFloat() / maxHeight.toFloat())
        val targetW = (width / ratio).roundToInt().coerceAtLeast(1)
        val targetH = (height / ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}

@Composable
fun rememberBase64ImageBitmap(base64: String?): State<ImageBitmap?> {
    val cached = AddonImageProcessor.getCachedBitmap(base64)
    return produceState(initialValue = cached, key1 = base64) {
        if (base64.isNullOrBlank()) {
            value = null
        } else if (value == null) {
            value = AddonImageProcessor.decodeBase64ToImageBitmap(base64)
        }
    }
}
