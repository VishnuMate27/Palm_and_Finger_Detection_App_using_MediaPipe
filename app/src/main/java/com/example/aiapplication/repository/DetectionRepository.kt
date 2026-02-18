package com.example.aiapplication.repository

import android.content.Context
import android.graphics.Bitmap
import com.example.aiapplication.analyzer.BlurDetector
import com.example.aiapplication.analyzer.HandDetectionHelper
import com.example.aiapplication.analyzer.MinutiaeExtractor
import com.example.aiapplication.data.AppDatabase
import com.example.aiapplication.data.ScanCaptureEntity
import com.example.aiapplication.data.ScanSessionEntity
import com.example.aiapplication.data.SessionWithCaptures
import com.example.aiapplication.model.CaptureResult
import com.example.aiapplication.model.FingerMatchResult
import com.example.aiapplication.model.FingerType
import com.example.aiapplication.model.HandData
import com.example.aiapplication.model.HandType
import com.example.aiapplication.model.LightCondition
import com.example.aiapplication.model.LuminosityData
import com.example.aiapplication.utils.DeviceUtils
import com.example.aiapplication.utils.FileUtils
import com.example.aiapplication.utils.ImageUtils
import kotlinx.coroutines.flow.Flow

class DetectionRepository(private val context: Context) {

    private val handDetectionHelper = HandDetectionHelper(context)
    private val scanDao = AppDatabase.getInstance(context).scanDao()
    private var storedHandData: HandData? = null
    private val capturedFingers = mutableMapOf<FingerType, CaptureResult>()
    private var currentLuminosityData = LuminosityData()
    private val captureResults = mutableListOf<CaptureResult>()

    fun initialize(): Boolean {
        return handDetectionHelper.initialize()
    }

    fun detectHand(bitmap: Bitmap): HandData? {
        return handDetectionHelper.detectHand(bitmap)
    }

    fun storePalmData(handData: HandData) {
        storedHandData = handData
        capturedFingers.clear()
        captureResults.clear()
    }

    fun getStoredHandData(): HandData? = storedHandData

    fun savePalmImage(bitmap: Bitmap, handType: HandType): CaptureResult {
        val fileName = FileUtils.getPalmFileName(handType)
        val path = FileUtils.saveBitmapToExternalStorage(context, bitmap, fileName)
        val brightness = ImageUtils.calculateBrightness(bitmap)
        val blurScore = BlurDetector.calculateBlurScore(bitmap)

        val result = CaptureResult(
            blurScore = blurScore,
            brightnessScore = brightness,
            focusDistance = currentLuminosityData.focusDistance,
            focalLength = currentLuminosityData.focalLength,
            apertureScore = currentLuminosityData.apertureScore,
            lightCondition = currentLuminosityData.lightCondition,
            imagePath = path ?: ""
        )
        captureResults.add(result)
        return result
    }

    fun saveFingerImage(
        bitmap: Bitmap,
        handType: HandType,
        fingerType: FingerType
    ): CaptureResult {
        val fileName = FileUtils.getFingerFileName(handType, fingerType)
        val path = FileUtils.saveBitmapToExternalStorage(context, bitmap, fileName)
        val brightness = ImageUtils.calculateBrightness(bitmap)
        val blurScore = BlurDetector.calculateBlurScore(bitmap)

        val result = CaptureResult(
            blurScore = blurScore,
            brightnessScore = brightness,
            focusDistance = currentLuminosityData.focusDistance,
            focalLength = currentLuminosityData.focalLength,
            apertureScore = currentLuminosityData.apertureScore,
            lightCondition = currentLuminosityData.lightCondition,
            imagePath = path ?: ""
        )
        capturedFingers[fingerType] = result
        captureResults.add(result)
        return result
    }

    fun matchFinger(bitmap: Bitmap, handData: HandData): FingerMatchResult {
        val storedData = storedHandData ?: return FingerMatchResult(
            isMatch = false,
            message = "No palm data stored. Please scan palm first."
        )

        if (handData.landmarks.isEmpty()) {
            return FingerMatchResult(
                isMatch = false,
                message = "No finger detected"
            )
        }

        // Check if the detected hand matches the stored palm's hand
        if (handData.realHandType != HandType.UNKNOWN &&
            storedData.realHandType != HandType.UNKNOWN &&
            handData.realHandType != storedData.realHandType
        ) {
            return FingerMatchResult(
                isMatch = false,
                message = "Incorrect Finger - This is a ${handData.realHandType.displayName} finger, but ${storedData.realHandType.displayName} was scanned"
            )
        }

        return MinutiaeExtractor.matchFingerToHand(
            fingerBitmap = bitmap,
            fingerLandmarks = handData.landmarks,
            storedHandData = storedData,
            handDetectionHelper = handDetectionHelper
        )
    }

    fun isBlurry(bitmap: Bitmap): Boolean {
        return BlurDetector.isBlurry(bitmap)
    }

    fun getBlurScore(bitmap: Bitmap): Float {
        return BlurDetector.calculateBlurScore(bitmap)
    }

    fun updateLuminosityData(data: LuminosityData) {
        currentLuminosityData = data
    }

    fun getLuminosityData(): LuminosityData = currentLuminosityData

    fun getCapturedFingerCount(): Int = capturedFingers.size

    fun getCapturedFingers(): Map<FingerType, CaptureResult> = capturedFingers.toMap()

    fun getAllCaptureResults(): List<CaptureResult> = captureResults.toList()

    fun countExtendedFingers(handData: HandData): Int {
        return handDetectionHelper.countExtendedFingers(handData.landmarks)
    }

    fun getExtendedFingers(handData: HandData): List<FingerType> {
        return handDetectionHelper.getExtendedFingers(handData.landmarks)
    }

    fun identifyShownFinger(handData: HandData): FingerType? {
        return handDetectionHelper.identifyShownFinger(handData.landmarks)
    }

    suspend fun saveSessionToDatabase() {
        val handData = storedHandData ?: return
        val allResults = captureResults.toList()
        if (allResults.isEmpty()) return

        val session = ScanSessionEntity(
            handType = handData.realHandType.name,
            timestamp = System.currentTimeMillis(),
            captureCount = allResults.size
        )
        val sessionId = scanDao.insertSession(session)

        val fingerTypes = listOf("THUMB", "INDEX", "MIDDLE", "RING", "LITTLE")
        val captures = allResults.mapIndexed { index, result ->
            val captureType = if (index == 0) "PALM" else {
                fingerTypes.getOrElse(index - 1) { "UNKNOWN" }
            }
            ScanCaptureEntity(
                sessionId = sessionId,
                captureType = captureType,
                blurScore = result.blurScore,
                brightnessScore = result.brightnessScore,
                focusDistance = result.focusDistance,
                focalLength = result.focalLength,
                apertureScore = result.apertureScore,
                lightCondition = result.lightCondition.name,
                imagePath = result.imagePath
            )
        }
        scanDao.insertCaptures(captures)
    }

    fun getAllSessionsFlow(): Flow<List<SessionWithCaptures>> {
        return scanDao.getAllSessionsWithCaptures()
    }

    suspend fun getSessionById(sessionId: Long): SessionWithCaptures? {
        return scanDao.getSessionWithCaptures(sessionId)
    }

    fun release() {
        handDetectionHelper.release()
    }
}