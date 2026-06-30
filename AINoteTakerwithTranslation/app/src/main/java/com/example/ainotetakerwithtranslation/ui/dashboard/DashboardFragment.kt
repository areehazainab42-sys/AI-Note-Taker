package com.example.ainotetakerwithtranslation.ui.dashboard

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.ainotetakerwithtranslation.AINoteTakerApp
import com.example.ainotetakerwithtranslation.R
import com.example.ainotetakerwithtranslation.ui.common.LanguagePickerBottomSheet
import com.example.ainotetakerwithtranslation.data.local.RecordingEntity
import com.example.ainotetakerwithtranslation.databinding.FragmentDashboardBinding
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

class DashboardFragment : Fragment() {
    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: RecordingsAdapter
    private lateinit var viewModel: DashboardViewModel

    private val pickAudioLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri -> handleFileUpload(uri, "audio_upload") }
        }
    }

    private val pickVideoLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri -> handleFileUpload(uri, "video_upload") }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val app = requireActivity().application as AINoteTakerApp
        viewModel = ViewModelProvider(this, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return DashboardViewModel(app.repository) as T
            }
        })[DashboardViewModel::class.java]

        setupRecyclerView()
        setupClickListeners()
        observeRecordings()
    }

    private fun setupRecyclerView() {
        adapter = RecordingsAdapter { recording ->
            val bundle = Bundle().apply { putLong("recordingId", recording.id) }
            findNavController().navigate(R.id.action_dashboard_to_detail, bundle)
        }
        binding.rvRecordings.layoutManager = LinearLayoutManager(requireContext())
        binding.rvRecordings.adapter = adapter
    }

    private fun setupClickListeners() {
        binding.cardRecordAudio.setOnClickListener {
            findNavController().navigate(R.id.action_dashboard_to_recording)
        }

        binding.cardUploadAudio.setOnClickListener {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "audio/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            pickAudioLauncher.launch(intent)
        }

        binding.cardUploadVideo.setOnClickListener {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "video/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            pickVideoLauncher.launch(intent)
        }
    }

    private fun observeRecordings() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.recordings.collect { recordings ->
                    adapter.submitList(recordings)
                    binding.emptyState.isVisible = recordings.isEmpty()
                    binding.rvRecordings.isVisible = recordings.isNotEmpty()
                }
            }
        }
    }

    private fun handleFileUpload(uri: Uri, sourceType: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            val fileName = getFileName(uri) ?: "upload_${System.currentTimeMillis()}"
            val destFile = File(requireContext().filesDir, "recordings/$fileName")
            destFile.parentFile?.mkdirs()

            requireContext().contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }

            val recording = RecordingEntity(
                title = fileName.substringBeforeLast("."),
                timestamp = System.currentTimeMillis(),
                durationMs = 0,
                audioFilePath = destFile.absolutePath,
                sourceType = sourceType
            )
            val id = viewModel.insertRecording(recording)

            LanguagePickerBottomSheet.newInstance { language ->
                val bundle = Bundle().apply {
                    putLong("recordingId", id)
                    putString("audioLanguage", language)
                }
                findNavController().navigate(R.id.action_dashboard_to_progress, bundle)
            }.show(parentFragmentManager, LanguagePickerBottomSheet.TAG)
        }
    }

    private fun getFileName(uri: Uri): String? {
        var name: String? = null
        requireContext().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && nameIndex >= 0) {
                name = cursor.getString(nameIndex)
            }
        }
        return name
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
