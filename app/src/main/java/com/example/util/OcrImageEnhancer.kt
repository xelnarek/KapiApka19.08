package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint

object OcrImageEnhancer {

    /**
     * Enhances a warehouse package image for OCR under difficult lighting conditions.
     * Applies contrast boosting, brightness adjustment, and grayscale conversion to sharpen text edges.
     */
    fun enhanceBitmapForOcr(source: Bitmap): Bitmap {
        return try {
            val width = source.width
            val height = source.height
            val resultBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(resultBitmap)
            val paint = Paint()

            // Color matrix for contrast boost (1.35x contrast) and subtle brightness elevation for dim warehouse lighting
            val contrast = 1.35f
            val brightness = 15f
            val colorMatrix = ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, brightness,
                    0f, contrast, 0f, 0f, brightness,
                    0f, 0f, contrast, 0f, brightness,
                    0f, 0f, 0f, 1f, 0f
                )
            )

            // Convert to grayscale for cleaner OCR edge detection, combined with contrast matrix
            val grayMatrix = ColorMatrix().apply { setSaturation(0f) }
            grayMatrix.postConcat(colorMatrix)

            paint.colorFilter = ColorMatrixColorFilter(grayMatrix)
            canvas.drawBitmap(source, 0f, 0f, paint)

            resultBitmap
        } catch (e: Exception) {
            e.printStackTrace()
            source
        }
    }
}
