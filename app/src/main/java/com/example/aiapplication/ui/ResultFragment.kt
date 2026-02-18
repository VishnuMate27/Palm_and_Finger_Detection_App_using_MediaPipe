package com.example.aiapplication.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.aiapplication.R
import com.example.aiapplication.databinding.FragmentResultBinding
import com.example.aiapplication.databinding.ItemResultBinding
import com.example.aiapplication.model.CaptureResult
import com.example.aiapplication.viewmodel.CameraViewModel

class ResultFragment : Fragment() {

    private var _binding: FragmentResultBinding? = null
    private val binding get() = _binding!!

    private val viewModel: CameraViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentResultBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupResults()
        setupClickListeners()
    }

    private fun setupResults() {
        viewModel.captureResults.observe(viewLifecycleOwner) { results ->
            if (results.isNullOrEmpty()) return@observe

            // Summary from last capture
            val lastResult = results.last()
            binding.tvBlurScore.text = "Blur Score: %.2f".format(lastResult.blurScore)
            binding.tvBrightnessScore.text = "Brightness: %.2f".format(lastResult.brightnessScore)
            binding.tvFocusDistance.text = "Focus Distance: %.4f".format(lastResult.focusDistance)
            binding.tvFocalLength.text = "Focal Length: %.2f mm".format(lastResult.focalLength)
            binding.tvAperture.text = "Aperture: f/%.1f".format(lastResult.apertureScore)
            binding.tvLightCondition.text = "Light: ${lastResult.lightCondition.displayName}"
            binding.tvTotalCaptures.text = "Total Captures: ${results.size}"

            // Setup recycler view
            binding.rvResults.layoutManager = LinearLayoutManager(requireContext())
            binding.rvResults.adapter = ResultAdapter(results)
        }

        // Also check luminosity data
        viewModel.luminosityData.observe(viewLifecycleOwner) { data ->
            if (data != null) {
                binding.tvDeviceId.text = "Device: ${data.deviceId.take(8)}..."
                binding.tvCameraType.text = "Camera: ${data.cameraType}"
            }
        }
    }

    private fun setupClickListeners() {
        binding.btnNewScan.setOnClickListener {
            viewModel.reset()
            findNavController().navigate(R.id.action_result_to_home)
        }

        binding.btnDone.setOnClickListener {
            requireActivity().finish()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    inner class ResultAdapter(
        private val results: List<CaptureResult>
    ) : RecyclerView.Adapter<ResultAdapter.ViewHolder>() {

        inner class ViewHolder(val binding: ItemResultBinding) : RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val binding = ItemResultBinding.inflate(
                LayoutInflater.from(parent.context), parent, false
            )
            return ViewHolder(binding)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val result = results[position]
            holder.binding.tvIndex.text = "#${position + 1}"
            holder.binding.tvPath.text = if (result.imagePath.isNotEmpty()) {
                result.imagePath.substringAfterLast("/")
            } else "N/A"
            holder.binding.tvBlur.text = "Blur: %.1f".format(result.blurScore)
            holder.binding.tvBrightness.text = "Bright: %.1f".format(result.brightnessScore)
        }

        override fun getItemCount() = results.size
    }
}