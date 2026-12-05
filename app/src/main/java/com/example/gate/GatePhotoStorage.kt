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
private const val GATE_CAMERA_CACHE_SUBDIR = "gate_camera_cache"

private fun sanitizeSegment(raw: String): String =
    raw.trim().replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "item" }

fun buildGateStoragePath(deliveryId: String, photoId: String): String =
    "$GATE_PHOTOS_SUBDIR/${sanitizeSegment(deliveryId)}/${sanitizeSegment(photoId)}.jpg"

fun resolveGatePhotoFile(context: Context, relativePath: String): File? {
    val cleanRel = relativePath.trim().replace('\\', '/')
    if (cleanRel.isBlank() || cleanRel.startsWith("/") || cleanRel.contains("..")) return null
    return runCatching {
        val baseDir = File(context.filesDir, GATE_PHOTOS_SUBDIR).apply { mkdirs() }.canonicalFile
        val rootFiles = context.filesDir.canonicalFile
        val candidate = if (cleanRel.startsWith("$GATE_PHOTOS_SUBDIR/")) {
            File(rootFiles, cleanRel).canonicalFile
        } else {
            File(baseDir, cleanRel).canonicalFile
        }
        val basePrefix = baseDir.path.trimEnd(File.separatorChar) + File.separatorChar
        if (candidate.path.startsWith(basePrefix)) candidate else null
    }.getOrNull()
}

fun saveDownloadedGatePhotoBytes(context: Context, relativePath: String, bytes: ByteArray): File? {
    if (bytes.isEmpty()) return null
    val target = resolveGatePhotoFile(context, relativePath) ?: return null
    return runCatching {
        target.parentFile?.mkdirs()
        FileOutputStream(target).use { out ->
            out.write(bytes)
            out.flush()
        }
        target
    }.getOrNull()
}

fun deleteGatePhotoFile(context: Context, relativePath: String): Boolean {
    val target = resolveGatePhotoFile(context, relativePath) ?: return false
    return runCatching {
        if (target.exists()) target.delete() else true
    }.getOrDefault(false)
}

fun copyGatePhotoToPrivateStorage(context: Context, uri: Uri): String? {
    return runCatching {
        val photosDir = File(context.filesDir, GATE_PHOTOS_SUBDIR).apply { mkdirs() }
        val fileName = "gate_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg"
        val outFile = File(photosDir, fileName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            val decoded = BitmapFactory.decodeStream(input)
            if (decoded != null) {
                FileOutputStream(outFile).use { fos ->
                    decoded.compress(Bitmap.CompressFormat.JPEG, 85, fos)
                    fos.flush()
                }
                decoded.recycle()
            } else {
                context.contentResolver.openInputStream(uri)?.use { rawIn ->
                    FileOutputStream(outFile).use { fos ->
                        rawIn.copyTo(fos)
                        fos.flush()
                    }
                }
            }
        }
        if (outFile.exists() && outFile.length() > 0L) {
            "$GATE_PHOTOS_SUBDIR/$fileName"
        } else {
            null
        }
    }.getOrNull()
}

fun createGateCameraTempUri(context: Context): Pair<Uri, File>? {
    return runCatching {
        val cacheDir = File(context.cacheDir, GATE_CAMERA_CACHE_SUBDIR).apply { mkdirs() }
        val file = File(cacheDir, "cam_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        Pair(uri, file)
    }.getOrNull()
}
