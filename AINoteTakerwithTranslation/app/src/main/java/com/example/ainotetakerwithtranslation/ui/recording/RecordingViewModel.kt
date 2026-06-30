package com.example.ainotetakerwithtranslation.ui.recording

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ainotetakerwithtranslation.data.local.RecordingEntity
import com.example.ainotetakerwithtranslation.data.repository.RecordingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class RecordingViewModel(
    private val repository: RecordingRepository
) : ViewModel() {

    private val _recordingDuration = MutableStateFlow(0L)
    val recordingDuration = _recordingDuration.asStateFlow()

    // -1 = idle, 0+ = recordingId available, navigate to progress screen
    private val _savedRecordingId = MutableStateFlow(-1L)
    val savedRecordingId = _savedRecordingId.asStateFlow()

    fun onRecordingStarted() {
        _recordingDuration.value = 0L
        _savedRecordingId.value = -1L
    }

    fun updateDuration(durationMs: Long) {
        _recordingDuration.value = durationMs
    }

    /**
     * Persists the finished recording and exposes its ID. Transcription
     * is started separately by the progress screen.
     */
    fun saveRecording(title: String, audioFilePath: String, durationMs: Long) {
        viewModelScope.launch {
            val entity = RecordingEntity(
                title = title,
                timestamp = System.currentTimeMillis(),
                durationMs = durationMs,
                audioFilePath = audioFilePath
            )
            val id = repository.insertRecording(entity)
            _savedRecordingId.value = id
        }
    }
}
