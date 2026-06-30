package com.example.ainotetakerwithtranslation.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ainotetakerwithtranslation.data.local.RecordingEntity
import com.example.ainotetakerwithtranslation.data.repository.RecordingRepository
import com.example.ainotetakerwithtranslation.domain.ai.GeminiAiService
import com.example.ainotetakerwithtranslation.domain.ai.TranscriptionService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

class DetailViewModel(
    private val repository: RecordingRepository,
    private val geminiService: GeminiAiService
) : ViewModel() {
    companion object {
        private const val SECTION_TRANSCRIPT = "transcript"
        private const val SECTION_SUMMARY = "summary"
        private const val LAST_TRANSCRIPT_KEY = "__last_transcript_lang"
        private const val LAST_SUMMARY_KEY = "__last_summary_lang"
    }

    private val _recording = MutableStateFlow<RecordingEntity?>(null)
    val recording = _recording.asStateFlow()

    private val _chatHistory = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val chatHistory = _chatHistory.asStateFlow()

    private val _isSummaryLoading = MutableStateFlow(false)
    val isSummaryLoading = _isSummaryLoading.asStateFlow()

    private val _isTranscriptTranslateLoading = MutableStateFlow(false)
    val isTranscriptTranslateLoading = _isTranscriptTranslateLoading.asStateFlow()

    private val _isSummaryTranslateLoading = MutableStateFlow(false)
    val isSummaryTranslateLoading = _isSummaryTranslateLoading.asStateFlow()

    private val _transcriptTranslation = MutableStateFlow<String?>(null)
    val transcriptTranslation = _transcriptTranslation.asStateFlow()

    private val _summaryTranslation = MutableStateFlow<String?>(null)
    val summaryTranslation = _summaryTranslation.asStateFlow()

    private val _transcriptTranslationLanguage = MutableStateFlow<String?>(null)
    val transcriptTranslationLanguage = _transcriptTranslationLanguage.asStateFlow()

    private val _summaryTranslationLanguage = MutableStateFlow<String?>(null)
    val summaryTranslationLanguage = _summaryTranslationLanguage.asStateFlow()

    private val _isTranscribing = MutableStateFlow(false)
    val isTranscribing = _isTranscribing.asStateFlow()

    private val _transcribeProgress = MutableStateFlow(0f)
    val transcribeProgress = _transcribeProgress.asStateFlow()

    private var hasAttemptedTranscription = false

    fun loadRecording(id: Long) {
        viewModelScope.launch {
            repository.getRecordingById(id).collect {
                _recording.value = it
                syncTranslationsFromRecording(it)
            }
        }
    }

    fun transcribeIfNeeded(transcriptionService: TranscriptionService) {
        val current = _recording.value ?: return
        if (!current.transcript.isNullOrEmpty()) return
        if (_isTranscribing.value || hasAttemptedTranscription) return

        hasAttemptedTranscription = true
        _isTranscribing.value = true
        viewModelScope.launch {
            val progressJob = launch {
                transcriptionService.progress.collect { _transcribeProgress.value = it }
            }
            try {
                val result = transcriptionService.transcribeAudio(current.audioFilePath)
                val updated = current.copy(
                    transcript = result.transcript,
                    languageCode = result.detectedLanguageCode,
                    languageConfidence = result.languageProbability
                )
                repository.updateRecording(updated)
            } catch (e: Exception) {
                val updated = current.copy(transcript = "Transcription failed: ${e.message}")
                repository.updateRecording(updated)
            }
            progressJob.cancel()
            _isTranscribing.value = false
            _transcribeProgress.value = 0f
        }
    }

    fun generateSummary() {
        val current = _recording.value ?: return
        if (!current.summary.isNullOrEmpty()) return

        _isSummaryLoading.value = true
        viewModelScope.launch {
            val summaryResult = geminiService.summarize(current.transcript ?: "No transcript available")
            val updated = current.copy(summary = summaryResult)
            repository.updateRecording(updated)
            _isSummaryLoading.value = false
        }
    }

    fun translateTranscript(targetLanguage: String) {
        translateContent(SECTION_TRANSCRIPT, targetLanguage)
    }

    fun translateSummary(targetLanguage: String) {
        translateContent(SECTION_SUMMARY, targetLanguage)
    }

    private fun translateContent(section: String, targetLanguage: String) {
        val current = _recording.value ?: return
        val sourceText = when (section) {
            SECTION_TRANSCRIPT -> current.transcript?.trim().orEmpty()
            SECTION_SUMMARY -> current.summary?.trim().orEmpty()
            else -> ""
        }
        if (sourceText.isEmpty()) return

        val normalizedTarget = targetLanguage.trim()
        if (normalizedTarget.isEmpty()) return

        val translations = parseTranslations(current.translationsJson).toMutableMap()
        val sectionKey = buildTranslationKey(section, normalizedTarget)
        translations[sectionKey]?.let { cached ->
            viewModelScope.launch {
                val updatedMap = translations.toMutableMap().apply {
                    put(getLastLanguageKey(section), normalizedTarget)
                }
                repository.updateRecording(
                    when (section) {
                        SECTION_TRANSCRIPT -> current.copy(
                            translation = cached,
                            lastTranslationLanguage = normalizedTarget,
                            translationsJson = serializeTranslations(updatedMap)
                        )
                        SECTION_SUMMARY -> current.copy(
                            translationsJson = serializeTranslations(updatedMap)
                        )
                        else -> current
                    }
                )
            }
            return
        }

        when (section) {
            SECTION_TRANSCRIPT -> _isTranscriptTranslateLoading.value = true
            SECTION_SUMMARY -> _isSummaryTranslateLoading.value = true
        }

        viewModelScope.launch {
            try {
                val translationResult = geminiService.translate(
                    sourceText,
                    normalizedTarget
                )
                translations[sectionKey] = translationResult
                translations[getLastLanguageKey(section)] = normalizedTarget

                val updated = when (section) {
                    SECTION_TRANSCRIPT -> current.copy(
                        translation = translationResult,
                        lastTranslationLanguage = normalizedTarget,
                        translationsJson = serializeTranslations(translations)
                    )
                    SECTION_SUMMARY -> current.copy(
                        translationsJson = serializeTranslations(translations)
                    )
                    else -> current
                }
                repository.updateRecording(updated)
            } finally {
                when (section) {
                    SECTION_TRANSCRIPT -> _isTranscriptTranslateLoading.value = false
                    SECTION_SUMMARY -> _isSummaryTranslateLoading.value = false
                }
            }
        }
    }

    fun askQuestion(question: String) {
        val current = _recording.value ?: return
        val transcript = current.transcript?.trim().orEmpty()
        if (transcript.isEmpty()) return

        viewModelScope.launch {
            val currentChat = _chatHistory.value.toMutableList()
            currentChat.add(Pair("User", question))
            _chatHistory.value = currentChat

            val conversationContext = currentChat
                .takeLast(8)
                .map { (role, content) -> "$role: $content" }
                .joinToString("\n")
            val response = geminiService.chat(
                transcript = transcript,
                question = question,
                conversationHistory = conversationContext
            )

            val updatedChat = _chatHistory.value.toMutableList()
            updatedChat.add(Pair("AI", response))
            _chatHistory.value = updatedChat
        }
    }

    private fun parseTranslations(json: String?): Map<String, String> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val obj = JSONObject(json)
            obj.keys().asSequence().associateWith { key -> obj.optString(key, "") }
                .filterValues { it.isNotBlank() }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun serializeTranslations(map: Map<String, String>): String {
        val obj = JSONObject()
        map.forEach { (language, translation) -> obj.put(language, translation) }
        return obj.toString()
    }

    private fun syncTranslationsFromRecording(recording: RecordingEntity?) {
        if (recording == null) {
            _transcriptTranslation.value = null
            _summaryTranslation.value = null
            _transcriptTranslationLanguage.value = null
            _summaryTranslationLanguage.value = null
            return
        }

        val translations = parseTranslations(recording.translationsJson)

        val transcriptLanguage = translations[LAST_TRANSCRIPT_KEY]
            ?: recording.lastTranslationLanguage
        _transcriptTranslationLanguage.value = transcriptLanguage
        _transcriptTranslation.value = transcriptLanguage?.let { lang ->
            translations[buildTranslationKey(SECTION_TRANSCRIPT, lang)] ?: recording.translation
        }

        val summaryLanguage = translations[LAST_SUMMARY_KEY]
        _summaryTranslationLanguage.value = summaryLanguage
        _summaryTranslation.value = summaryLanguage?.let { lang ->
            translations[buildTranslationKey(SECTION_SUMMARY, lang)]
        }
    }

    private fun buildTranslationKey(section: String, language: String): String {
        return "$section::$language"
    }

    private fun getLastLanguageKey(section: String): String {
        return when (section) {
            SECTION_TRANSCRIPT -> LAST_TRANSCRIPT_KEY
            SECTION_SUMMARY -> LAST_SUMMARY_KEY
            else -> LAST_TRANSCRIPT_KEY
        }
    }
}
