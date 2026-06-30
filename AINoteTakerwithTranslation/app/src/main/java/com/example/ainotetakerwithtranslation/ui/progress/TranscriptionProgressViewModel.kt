package com.example.ainotetakerwithtranslation.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ainotetakerwithtranslation.data.local.RecordingEntity
import com.example.ainotetakerwithtranslation.data.repository.RecordingRepository
import com.example.ainotetakerwithtranslation.domain.ai.GeminiTranscriptionService
import com.example.ainotetakerwithtranslation.domain.ai.TranscriptionService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class TranscriptionProgressViewModel(
    private val repository: RecordingRepository,
    private val transcriptionService: TranscriptionService,
    private val geminiTranscriptionService: GeminiTranscriptionService
) : ViewModel() {

    sealed class State {
        data object Idle : State()
        data class Working(val progress: Float, val chunkIdx: Int, val totalChunks: Int) : State()
        data class Done(val recordingId: Long) : State()
        data class Failed(val message: String) : State()
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state = _state.asStateFlow()

    private val _recording = MutableStateFlow<RecordingEntity?>(null)
    val recording = _recording.asStateFlow()

    private var progressJob: Job? = null
    private var workJob: Job? = null

    fun start(recordingId: Long, audioLanguage: String = "en") {
        if (workJob?.isActive == true) return

        workJob = viewModelScope.launch {
            val entity = repository.getRecordingById(recordingId).first()
            if (entity == null) {
                _state.value = State.Failed("Recording not found")
                return@launch
            }
            _recording.value = entity

            // Already transcribed? Skip straight to done.
            if (!entity.transcript.isNullOrBlank()) {
                _state.value = State.Done(recordingId)
                return@launch
            }

            _state.value = State.Working(0f, 0, 1)

            try {
                val result = if (audioLanguage == "ur") {
                    // Urdu: Whisper is not well-trained, use Gemini AI transcription
                    _state.value = State.Working(0.3f, 0, 1)
                    geminiTranscriptionService.transcribeAudio(entity.audioFilePath, audioLanguage)
                } else {
                    // All other languages: use Whisper API with live progress
                    progressJob = launch {
                        transcriptionService.progress.collect { p ->
                            val currentChunk = if (p >= 1f) 1 else 0
                            _state.value = State.Working(p, currentChunk, 1)
                        }
                    }
                    transcriptionService.transcribeAudio(entity.audioFilePath)
                }

                val updated = entity.copy(
                    transcript = result.transcript,
                    languageCode = result.detectedLanguageCode,
                    languageConfidence = result.languageProbability
                )
                repository.updateRecording(updated)

                progressJob?.cancel()
                _state.value = State.Done(recordingId)
            } catch (e: Exception) {
                progressJob?.cancel()
                val updated = entity.copy(transcript = "Transcription failed: ${e.message}")
                repository.updateRecording(updated)
                _state.value = State.Failed(e.message ?: "Unknown error")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        // Jobs are cancelled automatically via viewModelScope
    }
}
