package com.example.aiapplication.analyzer

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

object BlurDetector {

    private const val BLUR_THRESHOLD = 100.0

    fun calculateBlurScore(bitmap: Bitmap): Float {
        val grayscale = toGrayscale(bitmap)
        return laplacianVariance(grayscale)
    }

    fun isBlurry(bitmap: Bitmap): Boolean {
        return calculateBlurScore(bitmap) < BLUR_THRESHOLD
    }

    private fun toGrayscale(bitmap: Bitmap): Array<IntArray> {
        val width = bitmap.width.coerceAtMost(200)
        val height = bitmap.height.coerceAtMost(200)
        val scaled = Bitmap.createScaledBitmap(bitmap, width, height, true)

        val grayscale = Array(height) { IntArray(width) }
        for (y in 0 until height) {
            for (x in 0 until width) {
                val pixel = scaled.getPixel(x, y)
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                grayscale[y][x] = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
            }
        }
        if (scaled != bitmap) scaled.recycle()
        return grayscale
    }

    private fun laplacianVariance(grayscale: Array<IntArray>): Float {
        val height = grayscale.size
        val width = if (height > 0) grayscale[0].size else 0

        if (height < 3 || width < 3) return 0f

        var sum = 0.0
        var sumSq = 0.0
        var count = 0

        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val laplacian = grayscale[y - 1][x] + grayscale[y + 1][x] +
                        grayscale[y][x - 1] + grayscale[y][x + 1] -
                        4 * grayscale[y][x]
                sum += laplacian
                sumSq += laplacian.toDouble() * laplacian
                count++
            }
        }

        if (count == 0) return 0f
        val mean = sum / count
        return ((sumSq / count) - (mean * mean)).toFloat()
    }
}