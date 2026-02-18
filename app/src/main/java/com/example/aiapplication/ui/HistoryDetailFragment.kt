package com.example.aiapplication.ui

import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.aiapplication.data.ScanCaptureEntity
import com.example.aiapplication.databinding.FragmentHistoryDetailBinding
import com.example.aiapplication.databinding.ItemCaptureDetailBinding
import com.example.aiapplication.viewmodel.CameraViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HistoryDetailFragment : Fragment() {

    private var _binding: FragmentHistoryDetailBinding? = null
    private val binding get() = _binding!!
    private val viewModel: CameraViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHistoryDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.rvCaptures.layoutManager = LinearLayoutManager(requireContext())

        binding.btnBack.setOnClickListener {
            findNavController().popBackStack()
        }

        val sessionId = arguments?.getLong("sessionId", -1L) ?: -1L
        if (sessionId != -1L) {
            viewModel.loadSession(sessionId)
        }

        viewModel.selectedSession.observe(viewLifecycleOwner) { data ->
            if (data == null) return@observe
            val session = data.session
            val captures = data.captures
            val dateFormat = SimpleDateFormat("MMM dd, yyyy  HH:mm:ss", Locale.getDefault())

            // Session info
            binding.tvHandType.text = "Hand: ${session.handType.replace("_", " ")
                .replaceFirstChar { it.uppercase() }}"
            binding.tvTimestamp.text = "Date: ${dateFormat.format(Date(session.timestamp))}"
            binding.tvTotalCaptures.text = "Total Captures: ${captures.size}"

            if (captures.isNotEmpty()) {
                // Average scores
                val avgBlur = captures.map { it.blurScore }.average()
                val avgBrightness = captures.map { it.brightnessScore }.average()
                binding.tvAvgBlur.text = "Avg Blur Score: %.2f".format(avgBlur)
                binding.tvAvgBrightness.text = "Avg Brightness: %.2f".format(avgBrightness)

                val first = captures.first()
                binding.tvFocalLength.text = "Focal Length: %.2f mm".format(first.focalLength)
                binding.tvAperture.text = "Aperture: f/%.1f".format(first.apertureScore)
                binding.tvLightCondition.text = "Light: ${first.lightCondition.replace("_", " ")
                    .replaceFirstChar { it.uppercase() }}"

                // Captures list
                binding.rvCaptures.adapter = CaptureAdapter(captures)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    inner class CaptureAdapter(
        private val captures: List<ScanCaptureEntity>
    ) : RecyclerView.Adapter<CaptureAdapter.ViewHolder>() {

        inner class ViewHolder(val binding: ItemCaptureDetailBinding) :
            RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val b = ItemCaptureDetailBinding.inflate(
                LayoutInflater.from(parent.context), parent, false
            )
            return ViewHolder(b)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val capture = captures[position]
            holder.binding.tvIndex.text = "#${position + 1}"
            holder.binding.tvCaptureType.text = capture.captureType.replace("_", " ")
                .replaceFirstChar { it.uppercase() }
            holder.binding.tvBlur.text = "Blur: %.1f".format(capture.blurScore)
            holder.binding.tvBrightness.text = "Bright: %.1f".format(capture.brightnessScore)
            holder.binding.tvLight.text = capture.lightCondition.replace("_", " ")
                .replaceFirstChar { it.uppercase() }

            // Load captured image
            loadCaptureImage(holder, capture.imagePath)
        }

        private fun loadCaptureImage(holder: ViewHolder, imagePath: String) {
            if (imagePath.isEmpty()) {
                holder.binding.cardImage.visibility = View.GONE
                return
            }

            try {
                val context = holder.itemView.context
                val options = BitmapFactory.Options().apply { inSampleSize = 4 }

                val bitmap = if (imagePath.startsWith("content://")) {
                    val uri = Uri.parse(imagePath)
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, options)
                    }
                } else {
                    val file = File(imagePath)
                    if (file.exists()) BitmapFactory.decodeFile(file.absolutePath, options) else null
                }

                if (bitmap != null) {
                    holder.binding.ivCapture.setImageBitmap(bitmap)
                    holder.binding.cardImage.visibility = View.VISIBLE
                } else {
                    holder.binding.cardImage.visibility = View.GONE
                }
            } catch (_: Exception) {
                holder.binding.cardImage.visibility = View.GONE
            }
        }

        override fun getItemCount() = captures.size
    }
}