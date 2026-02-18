package com.example.aiapplication.model

sealed class DetectionState {
    data object Idle : DetectionState()
    data object PalmDetecting : DetectionState()
    data class PalmDetected(val handData: HandData) : DetectionState()
    data class FingerDetecting(
        val currentFingerIndex: Int,
        val totalFingers: Int = 5,
        val handData: HandData
    ) : DetectionState()
    data class FingerCaptured(
        val fingerType: FingerType,
        val capturedCount: Int,
        val totalFingers: Int = 5
    ) : DetectionState()
    data class Error(val message: String) : DetectionState()
    data class DorsalDetected(val isPalm: Boolean, val message: String) : DetectionState()
    data class BlurDetected(val message: String) : DetectionState()
    data class Complete(val results: List<CaptureResult>) : DetectionState()
}