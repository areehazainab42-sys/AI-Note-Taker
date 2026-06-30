package com.example.ainotetakerwithtranslation.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val timestamp: Long,
    val durationMs: Long,
    val audioFilePath: String,
    val sourceType: String = "recording", // "recording", "audio_upload", "video_upload"
    val languageCode: String = "und", // ISO 639-1 code for Whisper transcription
    val languageConfidence: Double? = null,
    val transcript: String? = null,
    val summary: String? = null,
    val translation: String? = null,
    val lastTranslationLanguage: String? = null,
    val translationsJson: String? = null
)
