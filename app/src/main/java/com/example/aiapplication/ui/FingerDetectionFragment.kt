package com.example.aiapplication.ui

import android.hardware.camera2.CameraCharacteristics
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import com.example.aiapplication.R
import com.example.aiapplication.databinding.FragmentFingerDetectionBinding
import com.example.aiapplication.model.DetectionState
import com.example.aiapplication.model.LightCondition
import com.example.aiapplication.utils.ImageUtils
import com.example.aiapplication.viewmodel.CameraViewModel
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class FingerDetectionFragment : Fragment() {

    private var _binding: FragmentFingerDetectionBinding? = null
    private val binding get() = _binding!!

    private val viewModel: CameraViewModel by activityViewModels()
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private lateinit var cameraExecutor: ExecutorService
    private var isCapturing = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFingerDetectionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        cameraExecutor = Executors.newSingleThreadExecutor()

        startCamera()
        setupObservers()
        setupClickListeners()
        updateFingerUI()
    }

    @ExperimentalCamera2Interop
    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(requireContext())

        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder()
                .build()
                .also { it.surfaceProvider = binding.previewView.surfaceProvider }

            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .build()

            // Real-time finger detection analyzer
            val fingerAnalyzer = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                .build()

            fingerAnalyzer.setAnalyzer(cameraExecutor) { imageProxy ->
                processImageProxy(imageProxy)
            }

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                cameraProvider.unbindAll()
                camera = cameraProvider.bindToLifecycle(
                    viewLifecycleOwner, cameraSelector, preview, imageCapture, fingerAnalyzer
                )
                setupAutoFocus()
                extractCameraMetadata()
            } catch (exc: Exception) {
                Log.e("FingerDetection", "Camera binding failed", exc)
            }
        }, ContextCompat.getMainExecutor(requireContext()))
    }

    private fun processImageProxy(imageProxy: ImageProxy) {
        val bitmap = ImageUtils.imageProxyToBitmap(imageProxy)
        imageProxy.close()

        if (bitmap != null) {
            val brightness = ImageUtils.calculateBrightness(bitmap)
            val condition = when {
                brightness < 50f -> LightCondition.LOW_LIGHT
                brightness > 200f -> LightCondition.BRIGHT_LIGHT
                else -> LightCondition.NORMAL
            }

            activity?.runOnUiThread {
                viewModel.updateLuminosity(brightness, condition)
                updateLightIndicator(condition)
                adjustCameraExposure(condition)
            }

            // Run real-time finger detection on this frame
            viewModel.processRealtimeFingerFrame(bitmap)
        }
    }

    private fun setupAutoFocus() {
        binding.previewView.setOnTouchListener { _, event ->
            val factory = binding.previewView.meteringPointFactory
            val point = factory.createPoint(event.x, event.y)
            val action = androidx.camera.core.FocusMeteringAction.Builder(point)
                .setAutoCancelDuration(3, java.util.concurrent.TimeUnit.SECONDS)
                .build()
            camera?.cameraControl?.startFocusAndMetering(action)
            true
        }
    }

    @ExperimentalCamera2Interop
    private fun extractCameraMetadata() {
        val cam = camera ?: return
        try {
            val camera2Info = Camera2CameraInfo.from(cam.cameraInfo)
            val focalLengths = camera2Info.getCameraCharacteristic(
                CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS
            )
            val apertures = camera2Info.getCameraCharacteristic(
                CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES
            )
            viewModel.updateCameraMetadata(
                focalLength = focalLengths?.firstOrNull() ?: 0f,
                aperture = apertures?.firstOrNull() ?: 0f,
                focusDistance = 0f,
                cameraType = "rear"
            )
        } catch (e: Exception) {
            Log.e("FingerDetection", "Metadata extraction failed", e)
        }
    }

    private fun updateLightIndicator(condition: LightCondition) {
        if (_binding == null) return
        binding.tvLightStatus.text = condition.displayName
        binding.tvLightStatus.setTextColor(
            when (condition) {
                LightCondition.LOW_LIGHT -> ContextCompat.getColor(requireContext(), R.color.warning_red)
                LightCondition.BRIGHT_LIGHT -> ContextCompat.getColor(requireContext(), R.color.warning_yellow)
                LightCondition.NORMAL -> ContextCompat.getColor(requireContext(), R.color.success_green)
            }
        )
    }

    private fun adjustCameraExposure(condition: LightCondition) {
        val cam = camera ?: return
        when (condition) {
            LightCondition.LOW_LIGHT -> cam.cameraControl.setExposureCompensationIndex(2)
            LightCondition.BRIGHT_LIGHT -> cam.cameraControl.setExposureCompensationIndex(-2)
            LightCondition.NORMAL -> cam.cameraControl.setExposureCompensationIndex(0)
        }
    }

    private fun updateFingerUI() {
        if (_binding == null) return
        binding.fingerOverlay.setProgress(viewModel.getFingerProgress())
        binding.fingerOverlay.setFingerLabel(viewModel.getCurrentFingerLabel())
        binding.tvFingerProgress.text = viewModel.getFingerProgress()
        binding.tvCurrentFinger.text = viewModel.getCurrentFingerLabel()
    }

    private fun setupObservers() {
        viewModel.handData.observe(viewLifecycleOwner) { handData ->
            if (_binding == null) return@observe
            if (handData != null) {
                binding.fingerOverlay.updateLandmarks(
                    handData.landmarks, true,
                    handData.imageWidth, handData.imageHeight
                )
                binding.btnCaptureFinger.isEnabled = !handData.isDorsal
            } else {
                binding.fingerOverlay.updateLandmarks(emptyList(), false)
                binding.btnCaptureFinger.isEnabled = false
            }
        }

        viewModel.realtimeStatus.observe(viewLifecycleOwner) { status ->
            if (_binding == null) return@observe
            binding.fingerOverlay.setStatusText(status)
        }

        viewModel.identifiedFinger.observe(viewLifecycleOwner) { finger ->
            if (_binding == null) return@observe
            if (finger != null) {
                binding.tvCurrentFinger.text = "${finger.displayName} Finger Detected"
            }
        }

        viewModel.extendedFingers.observe(viewLifecycleOwner) { fingers ->
            if (_binding == null || fingers.isEmpty()) return@observe
            val names = fingers.joinToString(", ") { it.displayName }
            binding.tvFingerProgress.text = "Detected: $names"
        }

        viewModel.detectionState.observe(viewLifecycleOwner) { state ->
            if (_binding == null) return@observe
            when (state) {
                is DetectionState.FingerDetecting -> {
                    updateFingerUI()
                }
                is DetectionState.DorsalDetected -> {
                    if (!state.isPalm) {
                        binding.tvErrorMessage.visibility = View.VISIBLE
                        binding.tvErrorMessage.text = state.message
                        binding.btnCaptureFinger.isEnabled = false
                    }
                }
                is DetectionState.BlurDetected -> {
                    Toast.makeText(requireContext(), state.message, Toast.LENGTH_SHORT).show()
                }
                is DetectionState.Complete -> {
                    findNavController().navigate(R.id.action_finger_to_result)
                }
                else -> {
                    binding.tvErrorMessage.visibility = View.GONE
                }
            }
        }

        viewModel.errorMessage.observe(viewLifecycleOwner) { message ->
            if (_binding == null) return@observe
            if (message != null) {
                binding.tvErrorMessage.visibility = View.VISIBLE
                binding.tvErrorMessage.text = message
                viewModel.clearError()
            }
        }

        viewModel.toastMessage.observe(viewLifecycleOwner) { message ->
            if (message != null) {
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
                viewModel.clearToast()
            }
        }
    }

    private fun setupClickListeners() {
        binding.btnCaptureFinger.setOnClickListener {
            captureFingerImage()
        }

        binding.btnBack.setOnClickListener {
            findNavController().popBackStack()
        }
    }

    private fun captureFingerImage() {
        if (isCapturing) return
        isCapturing = true
        binding.btnCaptureFinger.isEnabled = false

        imageCapture?.takePicture(cameraExecutor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val bitmap = ImageUtils.imageProxyToBitmap(image)
                image.close()

                if (bitmap != null) {
                    viewModel.captureFinger(bitmap)
                } else {
                    activity?.runOnUiThread {
                        Toast.makeText(requireContext(), "Failed to capture", Toast.LENGTH_SHORT).show()
                    }
                }
                isCapturing = false
            }

            override fun onError(exception: ImageCaptureException) {
                Log.e("FingerDetection", "Capture failed", exception)
                activity?.runOnUiThread {
                    Toast.makeText(requireContext(), "Capture failed", Toast.LENGTH_SHORT).show()
                    binding.btnCaptureFinger.isEnabled = true
                }
                isCapturing = false
            }
        })
    }

    override fun onDestroyView() {
        super.onDestroyView()
        cameraExecutor.shutdown()
        _binding = null
    }
}