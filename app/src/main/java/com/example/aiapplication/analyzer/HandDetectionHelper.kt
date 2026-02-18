package com.example.aiapplication.analyzer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.Rect
import com.example.aiapplication.model.FingerMinutiae
import com.example.aiapplication.model.FingerType
import com.example.aiapplication.model.HandData
import com.example.aiapplication.model.HandType
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult

class HandDetectionHelper(private val context: Context) {

    companion object {
        private const val MODEL_ASSET = "hand_landmarker.task"
        private const val MIN_DETECTION_CONFIDENCE = 0.5f
        private const val MIN_TRACKING_CONFIDENCE = 0.5f
        private const val MIN_PRESENCE_CONFIDENCE = 0.5f

        // MediaPipe hand landmark indices
        const val WRIST = 0
        const val THUMB_CMC = 1
        const val THUMB_MCP = 2
        const val THUMB_IP = 3
        const val THUMB_TIP = 4
        const val INDEX_MCP = 5
        const val INDEX_PIP = 6
        const val INDEX_DIP = 7
        const val INDEX_TIP = 8
        const val MIDDLE_MCP = 9
        const val MIDDLE_PIP = 10
        const val MIDDLE_DIP = 11
        const val MIDDLE_TIP = 12
        const val RING_MCP = 13
        const val RING_PIP = 14
        const val RING_DIP = 15
        const val RING_TIP = 16
        const val PINKY_MCP = 17
        const val PINKY_PIP = 18
        const val PINKY_DIP = 19
        const val PINKY_TIP = 20

        val FINGER_LANDMARKS = mapOf(
            FingerType.THUMB to intArrayOf(THUMB_CMC, THUMB_MCP, THUMB_IP, THUMB_TIP),
            FingerType.INDEX to intArrayOf(INDEX_MCP, INDEX_PIP, INDEX_DIP, INDEX_TIP),
            FingerType.MIDDLE to intArrayOf(MIDDLE_MCP, MIDDLE_PIP, MIDDLE_DIP, MIDDLE_TIP),
            FingerType.RING to intArrayOf(RING_MCP, RING_PIP, RING_DIP, RING_TIP),
            FingerType.LITTLE to intArrayOf(PINKY_MCP, PINKY_PIP, PINKY_DIP, PINKY_TIP)
        )
    }

    private var handLandmarker: HandLandmarker? = null

    fun initialize(): Boolean {
        return try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(MODEL_ASSET)
                .build()

            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setMinHandDetectionConfidence(MIN_DETECTION_CONFIDENCE)
                .setMinTrackingConfidence(MIN_TRACKING_CONFIDENCE)
                .setMinHandPresenceConfidence(MIN_PRESENCE_CONFIDENCE)
                .setNumHands(1)
                .build()

            handLandmarker = HandLandmarker.createFromOptions(context, options)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        } catch (e: UnsatisfiedLinkError) {
            e.printStackTrace()
            false
        }
    }

    fun detectHand(bitmap: Bitmap): HandData? {
        val landmarker = handLandmarker ?: return null

        return try {
            val mpImage = BitmapImageBuilder(bitmap).build()
            val result = landmarker.detect(mpImage)

            if (result.landmarks().isEmpty()) return null

            processResult(result, bitmap)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun processResult(result: HandLandmarkerResult, bitmap: Bitmap): HandData {
        val landmarks = result.landmarks()[0]
        @Suppress("DEPRECATION")
        val handedness = result.handednesses()[0][0]

        val realHandType = when (handedness.categoryName().lowercase()) {
            "left" -> HandType.LEFT
            "right" -> HandType.RIGHT
            else -> HandType.UNKNOWN
        }

        val pointList = landmarks.map { landmark ->
            PointF(landmark.x() * bitmap.width, landmark.y() * bitmap.height)
        }

        val isDorsal = detectDorsalSide(landmarks.map {
            Triple(it.x(), it.y(), it.z())
        }, if(realHandType == HandType.LEFT) HandType.RIGHT else if(realHandType == HandType.RIGHT) HandType.LEFT else HandType.UNKNOWN)

        val fingerMinutiae = if (!isDorsal) {
            extractFingerMinutiae(pointList, bitmap)
        } else {
            emptyMap()
        }

        return HandData(
            realHandType = realHandType,
            landmarks = pointList,
            fingerMinutiae = fingerMinutiae,
            palmBitmap = bitmap,
            isDorsal = isDorsal,
            imageWidth = bitmap.width,
            imageHeight = bitmap.height
        )
    }

    fun detectDorsalSide(
        landmarks: List<Triple<Float, Float, Float>>,
        handType: HandType
    ): Boolean {
        if (landmarks.size < 21) return false

        val wristZ = landmarks[WRIST].third
        val middleTipZ = landmarks[MIDDLE_TIP].third
        val thumbX = landmarks[THUMB_TIP].first
        val pinkyX = landmarks[PINKY_TIP].first

        val zDiff = middleTipZ - wristZ

        val thumbOnExpectedSide = when (handType) {
            HandType.LEFT -> thumbX > pinkyX
            HandType.RIGHT -> thumbX < pinkyX
            HandType.UNKNOWN -> true
        }

        return zDiff > 0.01f && !thumbOnExpectedSide
    }

    private fun extractFingerMinutiae(
        landmarks: List<PointF>,
        bitmap: Bitmap
    ): Map<FingerType, FingerMinutiae> {
        val minutiaeMap = mutableMapOf<FingerType, FingerMinutiae>()

        for ((fingerType, indices) in FINGER_LANDMARKS) {
            val fingerLandmarks = indices.map { landmarks[it] }
            val fingerBitmap = cropFingerRegion(bitmap, fingerLandmarks)
            val featureVector = extractFeatureVector(fingerBitmap, fingerLandmarks)

            minutiaeMap[fingerType] = FingerMinutiae(
                fingerType = fingerType,
                landmarks = fingerLandmarks,
                featureVector = featureVector,
                bitmap = fingerBitmap
            )
        }

        return minutiaeMap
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

    fun extractFeatureVector(bitmap: Bitmap, landmarks: List<PointF>): FloatArray {
        val features = mutableListOf<Float>()

        if (landmarks.size >= 2) {
            val baseX = landmarks[0].x
            val baseY = landmarks[0].y

            for (i in 1 until landmarks.size) {
                features.add(landmarks[i].x - baseX)
                features.add(landmarks[i].y - baseY)
            }

            for (i in 0 until landmarks.size - 1) {
                val dx = landmarks[i + 1].x - landmarks[i].x
                val dy = landmarks[i + 1].y - landmarks[i].y
                features.add(kotlin.math.sqrt(dx * dx + dy * dy))
            }
        }

        val scaled = Bitmap.createScaledBitmap(bitmap, 32, 32, true)
        val histogram = IntArray(16)
        for (y in 0 until scaled.height) {
            for (x in 0 until scaled.width) {
                val pixel = scaled.getPixel(x, y)
                val gray = (0.299 * ((pixel shr 16) and 0xFF) +
                        0.587 * ((pixel shr 8) and 0xFF) +
                        0.114 * (pixel and 0xFF)).toInt()
                histogram[gray * 15 / 255]++
            }
        }
        scaled.recycle()

        val totalPixels = 32 * 32
        for (bin in histogram) {
            features.add(bin.toFloat() / totalPixels)
        }

        return features.toFloatArray()
    }

    fun countExtendedFingers(landmarks: List<PointF>): Int {
        if (landmarks.size < 21) return 0
        return getExtendedFingers(landmarks).size
    }

    // Returns a list of which fingers are currently extended/raised.
    fun getExtendedFingers(landmarks: List<PointF>): List<FingerType> {
        if (landmarks.size < 21) return emptyList()

        val extended = mutableListOf<FingerType>()

        // Thumb: tip is farther from wrist than IP joint
        val thumbTip = landmarks[THUMB_TIP]
        val thumbIp = landmarks[THUMB_IP]
        val thumbMcp = landmarks[THUMB_MCP]
        if (distance(thumbTip, thumbMcp) > distance(thumbIp, thumbMcp) * 1.2f) {
            extended.add(FingerType.THUMB)
        }

        // Index finger
        if (landmarks[INDEX_TIP].y < landmarks[INDEX_PIP].y) {
            extended.add(FingerType.INDEX)
        }

        // Middle finger
        if (landmarks[MIDDLE_TIP].y < landmarks[MIDDLE_PIP].y) {
            extended.add(FingerType.MIDDLE)
        }

        // Ring finger
        if (landmarks[RING_TIP].y < landmarks[RING_PIP].y) {
            extended.add(FingerType.RING)
        }

        // Little finger
        if (landmarks[PINKY_TIP].y < landmarks[PINKY_PIP].y) {
            extended.add(FingerType.LITTLE)
        }

        return extended
    }

    // Identifies which single finger the user is showing.
    // Returns the most prominent extended finger, or null if no clear single finger.
    fun identifyShownFinger(landmarks: List<PointF>): FingerType? {
        val extended = getExtendedFingers(landmarks)

        // If exactly one finger is extended, that's the one
        if (extended.size == 1) return extended[0]

        // If multiple fingers, find the one that's most extended (tip highest relative to MCP)
        if (extended.isEmpty()) return null

        // Return the finger whose tip is highest (lowest y) relative to its MCP
        var bestFinger: FingerType? = null
        var bestExtension = 0f

        for (finger in extended) {
            val (tipIdx, mcpIdx) = when (finger) {
                FingerType.THUMB -> Pair(THUMB_TIP, THUMB_MCP)
                FingerType.INDEX -> Pair(INDEX_TIP, INDEX_MCP)
                FingerType.MIDDLE -> Pair(MIDDLE_TIP, MIDDLE_MCP)
                FingerType.RING -> Pair(RING_TIP, RING_MCP)
                FingerType.LITTLE -> Pair(PINKY_TIP, PINKY_MCP)
            }
            val extension = landmarks[mcpIdx].y - landmarks[tipIdx].y
            if (extension > bestExtension) {
                bestExtension = extension
                bestFinger = finger
            }
        }

        return bestFinger
    }

    private fun distance(a: PointF, b: PointF): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    fun release() {
        handLandmarker?.close()
        handLandmarker = null
    }
}