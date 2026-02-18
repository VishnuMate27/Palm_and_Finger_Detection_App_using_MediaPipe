package com.example.aiapplication.viewmodel

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.aiapplication.model.CaptureResult
import com.example.aiapplication.model.DetectionState
import com.example.aiapplication.model.FingerType
import com.example.aiapplication.model.HandData
import com.example.aiapplication.model.HandType
import com.example.aiapplication.model.LightCondition
import com.example.aiapplication.model.LuminosityData
import com.example.aiapplication.data.SessionWithCaptures
import com.example.aiapplication.repository.DetectionRepository
import com.example.aiapplication.utils.DeviceUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DetectionRepository(application.applicationContext)

    private val _detectionState = MutableLiveData<DetectionState>(DetectionState.Idle)
    val detectionState: LiveData<DetectionState> = _detectionState

    private val _luminosityData = MutableLiveData<LuminosityData>()
    val luminosityData: LiveData<LuminosityData> = _luminosityData

    private val _handData = MutableLiveData<HandData?>()
    val handData: LiveData<HandData?> = _handData

    private val _currentBrightness = MutableLiveData<Float>()
    val currentBrightness: LiveData<Float> = _currentBrightness

    private val _lightCondition = MutableLiveData<LightCondition>()
    val lightCondition: LiveData<LightCondition> = _lightCondition

    private val _captureResults = MutableLiveData<List<CaptureResult>>()
    val captureResults: LiveData<List<CaptureResult>> = _captureResults

    private val _fingerCount = MutableLiveData(0)
    val fingerCount: LiveData<Int> = _fingerCount

    private val _extendedFingers = MutableLiveData<List<FingerType>>(emptyList())
    val extendedFingers: LiveData<List<FingerType>> = _extendedFingers

    private val _identifiedFinger = MutableLiveData<FingerType?>()
    val identifiedFinger: LiveData<FingerType?> = _identifiedFinger

    private val _errorMessage = MutableLiveData<String?>()
    val errorMessage: LiveData<String?> = _errorMessage

    private val _toastMessage = MutableLiveData<String?>()
    val toastMessage: LiveData<String?> = _toastMessage

    private val _realtimeStatus = MutableLiveData<String>("")
    val realtimeStatus: LiveData<String> = _realtimeStatus

    private var currentFingerIndex = 0
    private val fingerOrder = listOf(
        FingerType.THUMB, FingerType.INDEX, FingerType.MIDDLE,
        FingerType.RING, FingerType.LITTLE
    )

    @Volatile
    private var isProcessingFrame = false

    val scanHistory: Flow<List<SessionWithCaptures>> = repository.getAllSessionsFlow()

    private val _selectedSession = MutableLiveData<SessionWithCaptures?>()
    val selectedSession: LiveData<SessionWithCaptures?> = _selectedSession

    fun loadSession(sessionId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val session = repository.getSessionById(sessionId)
            _selectedSession.postValue(session)
        }
    }

    fun initialize(): Boolean {
        return repository.initialize()
    }

    fun updateLuminosity(brightness: Float, condition: LightCondition) {
        _currentBrightness.postValue(brightness)
        _lightCondition.postValue(condition)
    }

    fun updateCameraMetadata(
        focalLength: Float,
        aperture: Float,
        focusDistance: Float,
        cameraType: String
    ) {
        val deviceId = DeviceUtils.getDeviceId(getApplication())
        val data = LuminosityData(
            brightnessScore = _currentBrightness.value ?: 0f,
            lightCondition = _lightCondition.value ?: LightCondition.NORMAL,
            cameraType = cameraType,
            focalLength = focalLength,
            apertureScore = aperture,
            focusDistance = focusDistance,
            deviceId = deviceId
        )
        repository.updateLuminosityData(data)
        _luminosityData.postValue(data)
    }

    // ---- REAL-TIME PALM DETECTION ----

    fun processRealtimePalmFrame(bitmap: Bitmap) {
        if (isProcessingFrame) return
        isProcessingFrame = true

        viewModelScope.launch(Dispatchers.Default) {
            val result = repository.detectHand(bitmap)
            withContext(Dispatchers.Main) {
                isProcessingFrame = false
                _handData.value = result

                if (result != null) {
                    if (result.isDorsal) {
                        _realtimeStatus.value = "Palm dorsal side detected, minutiae points won't be extracted."
                        _detectionState.value = DetectionState.DorsalDetected(
                            isPalm = true,
                            message = "Palm dorsal side detected, minutiae points won't be extracted."
                        )
                    } else {
                        val extended = repository.getExtendedFingers(result)
                        val fingerNames = extended.joinToString(", ") { it.displayName }
                        _extendedFingers.value = extended
                        _fingerCount.value = extended.size
                        _realtimeStatus.value = "${result.realHandType.displayName} | Fingers: ${extended.size} ($fingerNames)"
                        _detectionState.value = DetectionState.PalmDetected(result)
                    }
                } else {
                    _realtimeStatus.value = "No hand detected - show your palm"
                    _extendedFingers.value = emptyList()
                    _fingerCount.value = 0
                }
            }
        }
    }

    // ---- REAL-TIME FINGER DETECTION ----

    fun processRealtimeFingerFrame(bitmap: Bitmap) {
        if (isProcessingFrame) return
        isProcessingFrame = true

        viewModelScope.launch(Dispatchers.Default) {
            val result = repository.detectHand(bitmap)
            withContext(Dispatchers.Main) {
                isProcessingFrame = false
                _handData.value = result

                if (result == null) {
                    _realtimeStatus.value = "No finger detected - show your finger"
                    _identifiedFinger.value = null
                    return@withContext
                }

                if (result.isDorsal) {
                    _realtimeStatus.value = "Finger dorsal side detected, please show palm side finger"
                    _detectionState.value = DetectionState.DorsalDetected(
                        isPalm = false,
                        message = "Finger dorsal side detected, please show palm side finger which contains finger record or minutiae points"
                    )
                    return@withContext
                }

                // Identify which finger(s) are shown
                val extended = repository.getExtendedFingers(result)
                val identified = repository.identifyShownFinger(result)
                _extendedFingers.value = extended
                _identifiedFinger.value = identified

                if (identified != null) {
                    // Validate against stored palm
                    val matchResult = repository.matchFinger(bitmap, result)
                    if (matchResult.isMatch) {
                        _realtimeStatus.value = "${identified.displayName} Finger detected - ${matchResult.message}"
                    } else {
                        _realtimeStatus.value = matchResult.message
                        _errorMessage.value = matchResult.message
                    }
                } else if (extended.isNotEmpty()) {
                    val names = extended.joinToString(", ") { it.displayName }
                    _realtimeStatus.value = "Fingers detected: $names"
                } else {
                    _realtimeStatus.value = "Show one finger at a time"
                }
            }
        }
    }

    fun capturePalm(bitmap: Bitmap) {
        viewModelScope.launch(Dispatchers.Default) {
            val handResult = repository.detectHand(bitmap)
            withContext(Dispatchers.Main) {
                if (handResult == null) {
                    _errorMessage.value = "No hand detected. Please show your palm clearly."
                    return@withContext
                }

                if (handResult.isDorsal) {
                    _detectionState.value = DetectionState.DorsalDetected(
                        isPalm = true,
                        message = "Palm dorsal side detected, minutiae points won't be extracted."
                    )
                    return@withContext
                }

                if (repository.isBlurry(bitmap)) {
                    _detectionState.value = DetectionState.BlurDetected(
                        "Image is blurry. Please hold steady and recapture."
                    )
                    return@withContext
                }

                repository.storePalmData(handResult)
                repository.savePalmImage(bitmap, handResult.realHandType)
                _toastMessage.value = "${handResult.realHandType.displayName} detected and saved"
                currentFingerIndex = 0
                _detectionState.value = DetectionState.FingerDetecting(
                    currentFingerIndex = 0,
                    totalFingers = 5,
                    handData = handResult
                )
            }
        }
    }

    fun captureFinger(bitmap: Bitmap) {
        viewModelScope.launch(Dispatchers.Default) {
            val handResult = repository.detectHand(bitmap)
            withContext(Dispatchers.Main) {
                if (handResult == null) {
                    _errorMessage.value = "No finger detected. Please show your finger clearly."
                    return@withContext
                }

                if (handResult.isDorsal) {
                    _detectionState.value = DetectionState.DorsalDetected(
                        isPalm = false,
                        message = "Finger dorsal side detected, please show palm side finger which contains finger record or minutiae points"
                    )
                    return@withContext
                }

                if (repository.isBlurry(bitmap)) {
                    _detectionState.value = DetectionState.BlurDetected(
                        "Image is blurry. Please hold steady and recapture."
                    )
                    return@withContext
                }

                // Validate against stored palm
                val matchResult = repository.matchFinger(bitmap, handResult)
                if (!matchResult.isMatch) {
                    _errorMessage.value = matchResult.message
                    return@withContext
                }

                val storedHand = repository.getStoredHandData() ?: return@withContext
                val fingerType = fingerOrder[currentFingerIndex]

                repository.saveFingerImage(bitmap, storedHand.realHandType, fingerType)

                currentFingerIndex++
                val capturedCount = repository.getCapturedFingerCount()

                if (capturedCount >= 5) {
                    _captureResults.value = repository.getAllCaptureResults()
                    _detectionState.value = DetectionState.Complete(repository.getAllCaptureResults())
                    viewModelScope.launch(Dispatchers.IO) {
                        repository.saveSessionToDatabase()
                    }
                } else {
                    _toastMessage.value = "${fingerType.displayName} Finger captured (${capturedCount}/5)"
                    _detectionState.value = DetectionState.FingerDetecting(
                        currentFingerIndex = currentFingerIndex,
                        totalFingers = 5,
                        handData = storedHand
                    )
                }
            }
        }
    }

    fun getCurrentFingerLabel(): String {
        val storedHand = repository.getStoredHandData()
        val handName = storedHand?.realHandType?.displayName ?: "Unknown"
        val fingerName = if (currentFingerIndex < fingerOrder.size) {
            fingerOrder[currentFingerIndex].displayName
        } else "Complete"
        return "$handName - $fingerName Finger"
    }

    fun getFingerProgress(): String {
        val captured = repository.getCapturedFingerCount()
        return "${captured + 1}/5"
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun reset() {
        _detectionState.value = DetectionState.Idle
        _handData.value = null
        _errorMessage.value = null
        _toastMessage.value = null
        _realtimeStatus.value = ""
        _identifiedFinger.value = null
        _extendedFingers.value = emptyList()
        currentFingerIndex = 0
    }

    override fun onCleared() {
        super.onCleared()
        repository.release()
    }
}