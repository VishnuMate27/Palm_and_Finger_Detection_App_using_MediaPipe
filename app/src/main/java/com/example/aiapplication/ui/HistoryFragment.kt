package com.example.aiapplication.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.aiapplication.R
import com.example.aiapplication.data.SessionWithCaptures
import com.example.aiapplication.databinding.FragmentHistoryBinding
import com.example.aiapplication.databinding.ItemHistorySessionBinding
import com.example.aiapplication.viewmodel.CameraViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HistoryFragment : Fragment() {

    private var _binding: FragmentHistoryBinding? = null
    private val binding get() = _binding!!
    private val viewModel: CameraViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.rvHistory.layoutManager = LinearLayoutManager(requireContext())

        binding.btnBack.setOnClickListener {
            findNavController().popBackStack()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.scanHistory.collectLatest { sessions ->
                if (sessions.isEmpty()) {
                    binding.tvEmpty.visibility = View.VISIBLE
                    binding.rvHistory.visibility = View.GONE
                } else {
                    binding.tvEmpty.visibility = View.GONE
                    binding.rvHistory.visibility = View.VISIBLE
                    binding.rvHistory.adapter = HistoryAdapter(sessions)
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    inner class HistoryAdapter(
        private val sessions: List<SessionWithCaptures>
    ) : RecyclerView.Adapter<HistoryAdapter.ViewHolder>() {

        private val dateFormat = SimpleDateFormat("MMM dd, yyyy  HH:mm", Locale.getDefault())

        inner class ViewHolder(val binding: ItemHistorySessionBinding) :
            RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val b = ItemHistorySessionBinding.inflate(
                LayoutInflater.from(parent.context), parent, false
            )
            return ViewHolder(b)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = sessions[position]
            val session = item.session
            val captures = item.captures

            holder.binding.tvHandType.text = session.handType.replace("_", " ")
                .replaceFirstChar { it.uppercase() } + " Hand"
            holder.binding.tvTimestamp.text = dateFormat.format(Date(session.timestamp))
            holder.binding.tvCaptureCount.text = "Captures: ${captures.size}"

            val avgBlur = if (captures.isNotEmpty()) {
                captures.map { it.blurScore }.average()
            } else 0.0
            holder.binding.tvAvgBlur.text = "Avg Blur: %.1f".format(avgBlur)

            holder.itemView.setOnClickListener {
                val bundle = bundleOf("sessionId" to session.id)
                findNavController().navigate(R.id.action_history_to_detail, bundle)
            }
        }

        override fun getItemCount() = sessions.size
    }
}