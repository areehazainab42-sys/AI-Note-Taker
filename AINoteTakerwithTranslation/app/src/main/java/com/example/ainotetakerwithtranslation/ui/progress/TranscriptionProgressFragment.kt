package com.example.ainotetakerwithtranslation.ui.progress

import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.example.ainotetakerwithtranslation.AINoteTakerApp
import com.example.ainotetakerwithtranslation.R
import com.example.ainotetakerwithtranslation.databinding.FragmentTranscriptionProgressBinding
import kotlinx.coroutines.launch

class TranscriptionProgressFragment : Fragment() {

    private var _binding: FragmentTranscriptionProgressBinding? = null
    private val binding get() = _binding!!

    private lateinit var viewModel: TranscriptionProgressViewModel
    private var recordingId: Long = -1L
    private var audioLanguage: String = "en"

    private val runningAnimators = mutableListOf<Animator>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        recordingId = arguments?.getLong("recordingId", -1L) ?: -1L
        audioLanguage = arguments?.getString("audioLanguage", "en") ?: "en"
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTranscriptionProgressBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val app = requireActivity().application as AINoteTakerApp
        viewModel = ViewModelProvider(this, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return TranscriptionProgressViewModel(
                    app.repository,
                    app.transcriptionService,
                    app.geminiTranscriptionService
                ) as T
            }
        })[TranscriptionProgressViewModel::class.java]

        binding.btnCancel.setOnClickListener {
            // Let it keep running in background by navigating back to dashboard.
            // The transcription keeps processing; the recording will update when done.
            findNavController().popBackStack(R.id.dashboardFragment, false)
        }

        startDotsAnimation()
        startGlowPulse()

        observeState()

        if (recordingId != -1L) {
            viewModel.start(recordingId, audioLanguage)
        }
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.recording.collect { rec ->
                        if (rec != null) {
                            binding.tvDuration.text = formatDuration(rec.durationMs)
                        }
                    }
                }

                launch {
                    viewModel.state.collect { state ->
                        when (state) {
                            is TranscriptionProgressViewModel.State.Idle -> {
                                binding.tvChunkStatus.text = "Preparing…"
                                binding.progressRing.progress = 0
                                binding.tvPercent.text = "0%"
                            }

                            is TranscriptionProgressViewModel.State.Working -> {
                                val pct = (state.progress * 100).toInt()
                                animateProgress(pct)
                                binding.tvPercent.text = "$pct%"
                                binding.tvChunkStatus.text = if (state.totalChunks > 1) {
                                    "Chunk ${state.chunkIdx} of ${state.totalChunks} processed"
                                } else {
                                    "Processing audio…"
                                }
                            }

                            is TranscriptionProgressViewModel.State.Done -> {
                                animateProgress(100)
                                binding.tvPercent.text = "100%"
                                binding.tvChunkStatus.text = "All done!"
                                // Short celebration delay then navigate to detail
                                binding.root.postDelayed({
                                    if (_binding == null) return@postDelayed
                                    val bundle = Bundle().apply {
                                        putLong("recordingId", state.recordingId)
                                    }
                                    findNavController().navigate(
                                        R.id.action_progress_to_detail,
                                        bundle
                                    )
                                }, 600)
                            }

                            is TranscriptionProgressViewModel.State.Failed -> {
                                binding.tvChunkStatus.text = "Failed: ${state.message}"
                                binding.tvPercent.text = "!"
                                // Still navigate to detail so user can see the error in the transcript
                                binding.root.postDelayed({
                                    if (_binding == null) return@postDelayed
                                    val rec = viewModel.recording.value ?: return@postDelayed
                                    val bundle = Bundle().apply {
                                        putLong("recordingId", rec.id)
                                    }
                                    findNavController().navigate(
                                        R.id.action_progress_to_detail,
                                        bundle
                                    )
                                }, 1500)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun animateProgress(target: Int) {
        val current = binding.progressRing.progress
        val anim = ObjectAnimator.ofInt(binding.progressRing, "progress", current, target)
        anim.duration = 350
        anim.interpolator = AccelerateDecelerateInterpolator()
        anim.start()
        runningAnimators.add(anim)
    }

    private fun startDotsAnimation() {
        val dots = listOf(binding.dot1, binding.dot2, binding.dot3)
        dots.forEachIndexed { i, dot ->
            val anim = ValueAnimator.ofFloat(0.3f, 1f, 0.3f).apply {
                duration = 1200
                repeatCount = ValueAnimator.INFINITE
                startDelay = (i * 200L)
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener {
                    val v = it.animatedValue as Float
                    dot.alpha = v
                    dot.scaleX = 0.7f + v * 0.4f
                    dot.scaleY = 0.7f + v * 0.4f
                }
                start()
            }
            runningAnimators.add(anim)
        }
    }

    private fun startGlowPulse() {
        val pulseScale = ObjectAnimator.ofFloat(binding.glowView, View.SCALE_X, 0.9f, 1.1f).apply {
            duration = 2800
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
        val pulseScaleY = ObjectAnimator.ofFloat(binding.glowView, View.SCALE_Y, 0.9f, 1.1f).apply {
            duration = 2800
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
        val alphaPulse = ObjectAnimator.ofFloat(binding.glowView, View.ALPHA, 0.6f, 1f).apply {
            duration = 2800
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }

        val centerScale = ObjectAnimator.ofFloat(binding.centerContent, View.SCALE_X, 1f, 1.04f).apply {
            duration = 1400
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
        val centerScaleY = ObjectAnimator.ofFloat(binding.centerContent, View.SCALE_Y, 1f, 1.04f).apply {
            duration = 1400
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }

        val set = AnimatorSet().apply {
            playTogether(pulseScale, pulseScaleY, alphaPulse, centerScale, centerScaleY)
            start()
        }
        runningAnimators.add(set)
    }

    private fun formatDuration(ms: Long): String {
        if (ms <= 0) return "Unknown"
        val totalSec = ms / 1000
        val hours = totalSec / 3600
        val mins = (totalSec % 3600) / 60
        val secs = totalSec % 60
        return when {
            hours > 0 -> "${hours}h ${mins}m"
            mins > 0 -> "${mins}m ${secs}s"
            else -> "${secs}s"
        }
    }

    override fun onDestroyView() {
        runningAnimators.forEach { it.cancel() }
        runningAnimators.clear()
        super.onDestroyView()
        _binding = null
    }
}
