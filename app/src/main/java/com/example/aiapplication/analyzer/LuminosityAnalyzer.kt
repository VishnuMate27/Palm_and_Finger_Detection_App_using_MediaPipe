package com.example.aiapplication.analyzer

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.aiapplication.model.LightCondition
import java.nio.ByteBuffer

class LuminosityAnalyzer(
    private val onLuminosityChanged: (Float, LightCondition) -> Unit
) : ImageAnalysis.Analyzer {

    companion object {
        private const val LOW_LIGHT_THRESHOLD = 50f
        private const val BRIGHT_LIGHT_THRESHOLD = 200f
    }

    private var lastAnalyzedTimestamp = 0L

    override fun analyze(image: ImageProxy) {
        val currentTimestamp = System.currentTimeMillis()
        if (currentTimestamp - lastAnalyzedTimestamp < 500) {
            image.close()
            return
        }
        lastAnalyzedTimestamp = currentTimestamp

        val buffer = image.planes[0].buffer
        val brightness = calculateAverageLuminosity(buffer)

        val condition = when {
            brightness < LOW_LIGHT_THRESHOLD -> LightCondition.LOW_LIGHT
            brightness > BRIGHT_LIGHT_THRESHOLD -> LightCondition.BRIGHT_LIGHT
            else -> LightCondition.NORMAL
        }

        onLuminosityChanged(brightness, condition)
        image.close()
    }

    private fun calculateAverageLuminosity(buffer: ByteBuffer): Float {
        val data = ByteArray(buffer.remaining())
        buffer.rewind()
        buffer.get(data)

        var sum = 0L
        for (byte in data) {
            sum += byte.toInt() and 0xFF
        }
        return sum.toFloat() / data.size
    }
}