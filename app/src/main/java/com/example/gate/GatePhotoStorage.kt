package com.example.gate

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.UUID

/** Copies user-selected images into app-private storage; no public gallery path is retained. */
fun copyGatePhotoToPrivateStorage(context: Context, uri: Uri): String? {
    return try {
        val directory = File(context.filesDir, "gate/photos").apply { mkdirs() }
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
            "gate/photos/${target.name}"
        }
    } catch (_: Exception) {
        null
    }
}
