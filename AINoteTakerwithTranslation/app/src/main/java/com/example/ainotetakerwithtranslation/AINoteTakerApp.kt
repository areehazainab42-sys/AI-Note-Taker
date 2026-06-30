package com.example.ainotetakerwithtranslation

import android.app.Application
import com.example.ainotetakerwithtranslation.data.local.AppDatabase
import com.example.ainotetakerwithtranslation.data.repository.RecordingRepository
import com.example.ainotetakerwithtranslation.domain.ai.GeminiAiService
import com.example.ainotetakerwithtranslation.domain.ai.GeminiTranscriptionService
import com.example.ainotetakerwithtranslation.domain.ai.TranscriptionService
import kotlin.getValue

class AINoteTakerApp : Application() {

    val database by lazy { AppDatabase.getDatabase(this) }
    val repository by lazy { RecordingRepository(database.recordingDao()) }
    val transcriptionService by lazy { TranscriptionService() }
    val geminiTranscriptionService by lazy { GeminiTranscriptionService() }
    val geminiService by lazy { GeminiAiService() }
}
