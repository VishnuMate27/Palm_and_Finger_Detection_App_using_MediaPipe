package com.example.aiapplication.model

data class LuminosityData(
    val brightnessScore: Float = 0f,
    val lightCondition: LightCondition = LightCondition.NORMAL,
    val cameraType: String = "rear",
    val focalLength: Float = 0f,
    val apertureScore: Float = 0f,
    val focusDistance: Float = 0f,
    val blurScore: Float = 0f,
    val deviceId: String = ""
)

enum class LightCondition(val displayName: String) {
    LOW_LIGHT("Low Light"),
    NORMAL("Normal Light"),
    BRIGHT_LIGHT("Bright Light")
}

data class CaptureResult(
    val blurScore: Float = 0f,
    val brightnessScore: Float = 0f,
    val focusDistance: Float = 0f,
    val focalLength: Float = 0f,
    val apertureScore: Float = 0f,
    val lightCondition: LightCondition = LightCondition.NORMAL,
    val imagePath: String = ""
)