package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint

object OcrImageEnhancer {
    fun enhanceForOcr(bitmap: Bitmap): Bitmap = enhanceBitmapForOcr(bitmap)

    /**
     * Enhances grayscale contrast and scales down huge photos safely while preserving crisp barcode/AWB strokes for ML Kit OCR.
     */
    fun enhanceBitmapForOcr(bitmap: Bitmap): Bitmap {
        val maxDim = 2200
        val w = bitmap.width
        val h = bitmap.height
        val scale = if (maxOf(w, h) > maxDim) {
            maxDim.toFloat() / maxOf(w, h).toFloat()
        } else {
            1f
        }
        val targetW = (w * scale).toInt().coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)

        val output = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // Desaturate and boost contrast slightly for thermal shipping labels
        val gray = ColorMatrix().apply { setSaturation(0f) }
        val contrast = 1.32f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        gray.postConcat(contrastMatrix)
        paint.colorFilter = ColorMatrixColorFilter(gray)

        val src = if (scale != 1f) Bitmap.createScaledBitmap(bitmap, targetW, targetH, true) else bitmap
        canvas.drawBitmap(src, 0f, 0f, paint)
        if (src !== bitmap) {
            src.recycle()
        }
        return output
    }
}
