package com.example.aiapplication.model

import android.graphics.Bitmap
import android.graphics.PointF

data class HandData(
    val realHandType: HandType = HandType.UNKNOWN,
    val landmarks: List<PointF> = emptyList(),
    val fingerMinutiae: Map<FingerType, FingerMinutiae> = emptyMap(),
    val palmBitmap: Bitmap? = null,
    val isDorsal: Boolean = false,
    val imageWidth: Int = 1,
    val imageHeight: Int = 1
)

data class FingerMinutiae(
    val fingerType: FingerType,
    val landmarks: List<PointF> = emptyList(),
    val featureVector: FloatArray = FloatArray(0),
    val bitmap: Bitmap? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FingerMinutiae) return false
        return fingerType == other.fingerType && featureVector.contentEquals(other.featureVector)
    }

    override fun hashCode(): Int {
        return 31 * fingerType.hashCode() + featureVector.contentHashCode()
    }
}

enum class HandType(val displayName: String) {
    LEFT("Left Hand"),
    RIGHT("Right Hand"),
    UNKNOWN("Unknown")
}

enum class FingerType(val displayName: String, val index: Int) {
    THUMB("Thumb", 0),
    INDEX("Index", 1),
    MIDDLE("Middle", 2),
    RING("Ring", 3),
    LITTLE("Little", 4);

    companion object {
        fun fromIndex(index: Int): FingerType = entries.first { it.index == index }
    }
}

data class FingerMatchResult(
    val isMatch: Boolean,
    val matchedFinger: FingerType? = null,
    val matchedHand: HandType? = null,
    val confidence: Float = 0f,
    val message: String = ""
)