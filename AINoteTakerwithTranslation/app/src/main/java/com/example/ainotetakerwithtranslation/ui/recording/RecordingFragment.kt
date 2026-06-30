package com.example.ainotetakerwithtranslation.ui.recording

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.example.ainotetakerwithtranslation.AINoteTakerApp
import com.example.ainotetakerwithtranslation.R
import com.example.ainotetakerwithtranslation.ui.common.LanguagePickerBottomSheet
import com.example.ainotetakerwithtranslation.databinding.FragmentRecordingBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.min

class RecordingFragment : Fragment() {
    private var _binding: FragmentRecordingBinding? = null
    private val binding get() = _binding!!

    private lateinit var viewModel: RecordingViewModel
    private var selectedAudioLanguage = "en"

    private var audioRecord: AudioRecord? = null
    private var recordingThread: Thread? = null
    @Volatile
    private var isRecording = false
    private var timerJob: Job? = null
    private var outputFile: File? = null
    @Volatile private var lastUiAmplitude = 0f

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            toggleRecording()
        } else {
            Toast.makeText(requireContext(), getString(R.string.microphone_permission_required), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentRecordingBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val app = requireActivity().application as AINoteTakerApp
        viewModel = ViewModelProvider(this, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return RecordingViewModel(app.repository) as T
            }
        })[RecordingViewModel::class.java]

        binding.btnBack.setOnClickListener {
            if (isRecording) stopRecording()
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        binding.btnRecord.setOnClickListener {
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED
            ) {
                toggleRecording()
            } else {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }

        observeSavedRecording()
    }

    private fun observeSavedRecording() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.savedRecordingId.collect { id ->
                    if (id > 0) {
                        val bundle = Bundle().apply {
                            putLong("recordingId", id)
                            putString("audioLanguage", selectedAudioLanguage)
                        }
                        findNavController().navigate(R.id.action_recording_to_progress, bundle)
                    }
                }
            }
        }
    }

    private fun toggleRecording() {
        if (isRecording) {
            stopRecording()
        } else {
            startRecording()
        }
    }

    @Suppress("MissingPermission")
    private fun startRecording() {
        val dir = File(requireContext().filesDir, "recordings")
        dir.mkdirs()
        outputFile = File(dir, "recording_${System.currentTimeMillis()}.wav")

        val sampleRate = 16000
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val bufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)

        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            channelConfig,
            audioFormat,
            bufferSize * 2
        )

        if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
            Toast.makeText(requireContext(), getString(R.string.failed_to_initialize_recorder), Toast.LENGTH_SHORT).show()
            audioRecord?.release()
            audioRecord = null
            return
        }

        isRecording = true
        viewModel.onRecordingStarted()

        binding.tvStatus.text = getString(R.string.record_status_recording)
        binding.btnRecord.setImageResource(android.R.drawable.ic_media_pause)
        binding.pulseRing.visibility = View.VISIBLE
        binding.waveformView.start()
        // Pulse ring is driven by live audio amplitude (see writeWavFile()).
        startTimer()

        audioRecord?.startRecording()
        val file = outputFile!!
        val recorder = audioRecord!!
        val bufSize = bufferSize
        recordingThread = Thread {
            writeWavFile(file, recorder, bufSize)
        }
        recordingThread?.start()
    }

    private fun stopRecording() {
        isRecording = false
        audioRecord?.stop()
        recordingThread?.join(2000)
        audioRecord?.release()
        audioRecord = null

        binding.btnRecord.setImageResource(android.R.drawable.ic_btn_speak_now)
        binding.pulseRing.visibility = View.INVISIBLE
        timerJob?.cancel()
        binding.waveformView.stop()
        binding.tvStatus.text = getString(R.string.record_status_processing)
        binding.btnRecord.isEnabled = false

        val duration = viewModel.recordingDuration.value
        val filePath = outputFile?.absolutePath ?: return
        val title = "Recording ${SimpleDateFormat("MMM dd HH:mm", Locale.getDefault()).format(Date())}"

        LanguagePickerBottomSheet.newInstance { language ->
            selectedAudioLanguage = language
            viewModel.saveRecording(title, filePath, duration)
        }.show(parentFragmentManager, LanguagePickerBottomSheet.TAG)
    }

    private fun writeWavFile(file: File, recorder: AudioRecord, bufferSize: Int) {
        val buffer = ShortArray(bufferSize / 2)
        val outputStream = FileOutputStream(file)

        // 44-byte placeholder WAV header; overwritten on stop with real sizes
        outputStream.write(ByteArray(44))

        var totalBytes = 0L
        while (isRecording) {
            val read = recorder.read(buffer, 0, buffer.size)
            if (read > 0) {
                val byteBuffer = ByteArray(read * 2)
                var maxAmplitude = 0
                for (i in 0 until read) {
                    val s = buffer[i].toInt()
                    byteBuffer[i * 2] = (s and 0xFF).toByte()
                    byteBuffer[i * 2 + 1] = (s shr 8 and 0xFF).toByte()
                    val a = abs(s)
                    if (a > maxAmplitude) maxAmplitude = a
                }
                outputStream.write(byteBuffer)
                totalBytes += byteBuffer.size

                // Drive the waveform view with real amplitude (0..1) using a dB-based mapping.
                // This makes normal speech visibly animate (linear maxAmplitude can look "flat").
                val a = maxAmplitude.coerceAtLeast(1)
                val db = 20f * log10(a / 32767f) // ~[-90..0]
                val gatedDb = db.coerceIn(-55f, 0f)
                val norm = ((gatedDb + 55f) / 55f).coerceIn(0f, 1f)

                // Simple envelope follower for smoother UI (fast attack, slower decay).
                val prev = lastUiAmplitude
                val attack = 0.65f
                val decay = 0.18f
                val env = if (norm > prev) (prev + (norm - prev) * attack) else (prev + (norm - prev) * decay)
                lastUiAmplitude = env

                binding.waveformView.post {
                    val b = _binding ?: return@post
                    b.waveformView.pushAmplitude(env)
                    // Subtle "breathing" ring that reacts to voice level.
                    val scale = 1f + env * 0.22f
                    b.pulseRing.scaleX = scale
                    b.pulseRing.scaleY = scale
                    b.pulseRing.alpha = (0.25f + env * 0.55f).coerceIn(0f, 1f)
                }
            }
        }
        outputStream.close()

        updateWavHeader(file, totalBytes)
    }

    private fun updateWavHeader(file: File, dataSize: Long) {
        val sampleRate = 16000
        val channels: Short = 1
        val bitsPerSample: Short = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8

        val raf = RandomAccessFile(file, "rw")
        raf.seek(0)

        raf.writeBytes("RIFF")
        raf.writeInt(Integer.reverseBytes((36 + dataSize).toInt()))
        raf.writeBytes("WAVE")

        raf.writeBytes("fmt ")
        raf.writeInt(Integer.reverseBytes(16))
        raf.writeShort(java.lang.Short.reverseBytes(1).toInt())
        raf.writeShort(java.lang.Short.reverseBytes(channels).toInt())
        raf.writeInt(Integer.reverseBytes(sampleRate))
        raf.writeInt(Integer.reverseBytes(byteRate))
        raf.writeShort(java.lang.Short.reverseBytes((channels * bitsPerSample / 8).toShort()).toInt())
        raf.writeShort(java.lang.Short.reverseBytes(bitsPerSample).toInt())

        raf.writeBytes("data")
        raf.writeInt(Integer.reverseBytes(dataSize.toInt()))

        raf.close()
    }

    private fun startTimer() {
        timerJob = viewLifecycleOwner.lifecycleScope.launch {
            var seconds = 0L
            while (isRecording) {
                val mins = seconds / 60
                val secs = seconds % 60
                binding.tvTimer.text = String.format("%02d:%02d", mins, secs)
                viewModel.updateDuration(seconds * 1000)
                delay(1000)
                seconds++
            }
        }
    }

    override fun onDestroyView() {
        if (isRecording) {
            isRecording = false
            audioRecord?.stop()
            recordingThread?.join(2000)
            audioRecord?.release()
            audioRecord = null
        }
        timerJob?.cancel()
        binding.waveformView.stop()
        super.onDestroyView()
        _binding = null
    }
}
