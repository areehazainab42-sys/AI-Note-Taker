package com.example.ainotetakerwithtranslation.domain.ai

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class GeminiTranscriptionService {

    private val model = Firebase.ai(backend = GenerativeBackend.vertexAI())
        .generativeModel("gemini-2.5-flash")

    suspend fun transcribeAudio(
        audioFilePath: String,
        languageCode: String
    ): TranscriptionService.TranscriptionResult = withContext(Dispatchers.IO) {
        val file = File(audioFilePath)
        require(file.exists() && file.length() > 0) { "Audio file is empty or missing" }

        val bytes = file.readBytes()
        val mimeType = guessMime(file.name)
        val languageName = LANGUAGE_NAMES[languageCode] ?: languageCode

        val prompt = content {
            inlineData(bytes, mimeType)
            text(
                "Transcribe this audio recording. The speaker is speaking in $languageName. " +
                "Return only the transcribed text in the original language and script. " +
                "Do not translate. Do not add any explanation or formatting."
            )
        }

        val response = model.generateContent(prompt)
        val transcript = response.text?.trim().orEmpty().ifEmpty { "No speech detected in audio" }

        TranscriptionService.TranscriptionResult(
            transcript = transcript,
            detectedLanguageCode = languageCode,
            languageProbability = null
        )
    }

    private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "wav"       -> "audio/wav"
        "mp3"       -> "audio/mpeg"
        "m4a", "mp4" -> "audio/mp4"
        "aac"       -> "audio/aac"
        "ogg"       -> "audio/ogg"
        "flac"      -> "audio/flac"
        else        -> "audio/wav"
    }

    companion object {
        val LANGUAGE_NAMES = mapOf(
            "en" to "English",
            "ur" to "Urdu (اردو)",
            "ar" to "Arabic (العربية)",
            "hi" to "Hindi (हिंदी)",
            "fr" to "French",
            "es" to "Spanish",
            "de" to "German",
            "tr" to "Turkish",
            "zh" to "Chinese (中文)"
        )
    }
}
