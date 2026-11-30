package com.example.gate

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private const val GATE_PHOTOS_SUBDIR = "gate/photos"
private const val GATE_CAMERA_CACHE_SUBDIR = "gate_camera"
private const val MAX_PHOTO_DIMENSION_PX = 1280
private const val PHOTO_JPEG_QUALITY = 82

/**
 * Copies and compresses a user-selected or camera-captured image into app-private
 * storage (`filesDir/gate/photos/`). No public gallery path is retained.
 */
fun copyGatePhotoToPrivateStorage(context: Context, uri: Uri): String? {
    return try {
        val directory = File(context.filesDir, GATE_PHOTOS_SUBDIR).apply { mkdirs() }
        val compressedBitmap = decodeSampledAndScaledBitmap(context, uri, MAX_PHOTO_DIMENSION_PX)
        if (compressedBitmap != null) {
            val target = File(directory, "${UUID.randomUUID()}.jpg")
            try {
                FileOutputStream(target).use { output ->
                    compressedBitmap.compress(Bitmap.CompressFormat.JPEG, PHOTO_JPEG_QUALITY, output)
                }
            } finally {
                compressedBitmap.recycle()
            }
            if (target.length() <= 0L) {
                target.delete()
                null
            } else {
                "$GATE_PHOTOS_SUBDIR/${target.name}"
            }
        } else {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val extension = when (mime.lowercase()) {
                "image/png" -> ".png"
                "image/webp" -> ".webp"
                "image/heic", "image/heif" -> ".heic"
                else -> ".jpg"
            }
            val target = File(directory, "${UUID.randomUUID()}$extension")
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (target.length() <= 0L) {
                target.delete()
                null
            } else {
                "$GATE_PHOTOS_SUBDIR/${target.name}"
            }
        }
    } catch (_: Exception) {
        null
    }
}

fun createGateCameraTempUri(context: Context): Pair<Uri, File>? {
    return try {
        val dir = File(context.cacheDir, GATE_CAMERA_CACHE_SUBDIR).apply { mkdirs() }
        val file = File(dir, "gate_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        uri to file
    } catch (_: Exception) {
        null
    }
}

fun resolveGatePhotoFile(context: Context, relativePath: String): File? {
    if (relativePath.isBlank()) return null
    val baseDir = File(context.filesDir, GATE_PHOTOS_SUBDIR).canonicalFile
    val candidate = File(context.filesDir, relativePath).canonicalFile
    if (!candidate.path.startsWith(baseDir.path)) return null
    return candidate.takeIf { it.exists() && it.isFile }
}

fun deleteGatePhotoFile(context: Context, relativePath: String): Boolean {
    val file = resolveGatePhotoFile(context, relativePath) ?: return false
    return runCatching { file.delete() }.getOrDefault(false)
}

private fun decodeSampledAndScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
    } ?: return null

    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while ((bounds.outWidth / sampleSize) > maxDim * 2 || (bounds.outHeight / sampleSize) > maxDim * 2) {
        sampleSize *= 2
    }

    val decodeOptions = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOptions)
    } ?: return null

    val maxActual = maxOf(decoded.width, decoded.height)
    if (maxActual <= maxDim) return decoded

    val scale = maxDim.toFloat() / maxActual.toFloat()
    val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
    val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
    if (scaled !== decoded) decoded.recycle()
    return scaled
}
