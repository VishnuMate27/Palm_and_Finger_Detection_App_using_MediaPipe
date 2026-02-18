package com.example.aiapplication.analyzer

import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.Rect
import com.example.aiapplication.model.FingerMatchResult
import com.example.aiapplication.model.FingerType
import com.example.aiapplication.model.HandData
import kotlin.math.sqrt

object MinutiaeExtractor {

    private const val MATCH_THRESHOLD = 0.45f

    fun matchFingerToHand(
        fingerBitmap: Bitmap,
        fingerLandmarks: List<PointF>,
        storedHandData: HandData,
        handDetectionHelper: HandDetectionHelper
    ): FingerMatchResult {
        if (storedHandData.fingerMinutiae.isEmpty()) {
            return FingerMatchResult(
                isMatch = false,
                message = "No minutiae data available for matching"
            )
        }

        if (fingerLandmarks.size < 21) {
            return FingerMatchResult(
                isMatch = false,
                message = "Insufficient landmarks for matching"
            )
        }

        var bestMatch: FingerType? = null
        var bestScore = 0f

        for ((fingerType, storedMinutiae) in storedHandData.fingerMinutiae) {
            // Extract the same per-finger landmarks that were used during palm storage
            val indices = HandDetectionHelper.FINGER_LANDMARKS[fingerType] ?: continue
            val perFingerLandmarks = indices.map { fingerLandmarks[it] }

            // Crop the same finger region from the current bitmap
            val croppedBitmap = cropFingerRegion(fingerBitmap, perFingerLandmarks)

            // Extract features using the same per-finger landmarks and cropped bitmap
            val currentFeatures = handDetectionHelper.extractFeatureVector(croppedBitmap, perFingerLandmarks)

            val score = compareFeatures(currentFeatures, storedMinutiae.featureVector)
            if (score > bestScore) {
                bestScore = score
                bestMatch = fingerType
            }

            if (croppedBitmap != fingerBitmap) croppedBitmap.recycle()
        }

        return if (bestScore >= MATCH_THRESHOLD && bestMatch != null) {
            FingerMatchResult(
                isMatch = true,
                matchedFinger = bestMatch,
                matchedHand = storedHandData.realHandType,
                confidence = bestScore,
                message = "${storedHandData.realHandType.displayName} - ${bestMatch.displayName} Finger detected"
            )
        } else {
            FingerMatchResult(
                isMatch = false,
                confidence = bestScore,
                message = "Finger does not match (score: ${"%.2f".format(bestScore)})"
            )
        }
    }

    private fun cropFingerRegion(bitmap: Bitmap, fingerLandmarks: List<PointF>): Bitmap {
        if (fingerLandmarks.isEmpty()) return bitmap

        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = Float.MIN_VALUE
        var maxY = Float.MIN_VALUE

        for (point in fingerLandmarks) {
            minX = minOf(minX, point.x)
            minY = minOf(minY, point.y)
            maxX = maxOf(maxX, point.x)
            maxY = maxOf(maxY, point.y)
        }

        val padding = 30
        val rect = Rect(
            (minX - padding).toInt().coerceAtLeast(0),
            (minY - padding).toInt().coerceAtLeast(0),
            (maxX + padding).toInt().coerceAtMost(bitmap.width),
            (maxY + padding).toInt().coerceAtMost(bitmap.height)
        )

        if (rect.width() <= 0 || rect.height() <= 0) return bitmap

        return Bitmap.createBitmap(bitmap, rect.left, rect.top, rect.width(), rect.height())
    }

    private fun compareFeatures(features1: FloatArray, features2: FloatArray): Float {
        if (features1.isEmpty() || features2.isEmpty()) return 0f

        val minLen = minOf(features1.size, features2.size)
        if (minLen == 0) return 0f

        // Cosine similarity
        var dotProduct = 0f
        var norm1 = 0f
        var norm2 = 0f

        for (i in 0 until minLen) {
            dotProduct += features1[i] * features2[i]
            norm1 += features1[i] * features1[i]
            norm2 += features2[i] * features2[i]
        }

        val denominator = sqrt(norm1) * sqrt(norm2)
        if (denominator == 0f) return 0f

        val cosineSim = dotProduct / denominator

        // Euclidean distance similarity
        var sumSqDiff = 0f
        for (i in 0 until minLen) {
            val diff = features1[i] - features2[i]
            sumSqDiff += diff * diff
        }
        val euclideanDist = sqrt(sumSqDiff)
        val euclideanSim = 1f / (1f + euclideanDist / minLen)

        // Weighted combination
        return 0.6f * cosineSim + 0.4f * euclideanSim
    }

    private fun computeHistogram(bitmap: Bitmap): FloatArray {
        val scaled = Bitmap.createScaledBitmap(bitmap, 64, 64, true)
        val histogram = FloatArray(256)
        val totalPixels = scaled.width * scaled.height

        for (y in 0 until scaled.height) {
            for (x in 0 until scaled.width) {
                val pixel = scaled.getPixel(x, y)
                val gray = (0.299 * ((pixel shr 16) and 0xFF) +
                        0.587 * ((pixel shr 8) and 0xFF) +
                        0.114 * (pixel and 0xFF)).toInt()
                histogram[gray.coerceIn(0, 255)]++
            }
        }
        scaled.recycle()

        for (i in histogram.indices) {
            histogram[i] /= totalPixels
        }
        return histogram
    }
}