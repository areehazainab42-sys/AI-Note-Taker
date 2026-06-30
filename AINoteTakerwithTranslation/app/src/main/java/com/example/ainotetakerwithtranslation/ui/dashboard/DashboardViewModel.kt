package com.example.ainotetakerwithtranslation.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ainotetakerwithtranslation.data.local.RecordingEntity
import com.example.ainotetakerwithtranslation.data.repository.RecordingRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class DashboardViewModel(private val repository: RecordingRepository) : ViewModel() {

    val recordings: StateFlow<List<RecordingEntity>> = repository.getAllRecordings()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    suspend fun insertRecording(recording: RecordingEntity): Long {
        return repository.insertRecording(recording)
    }
}
