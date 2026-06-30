package com.example.ainotetakerwithtranslation.domain.ai

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class GeminiAiService {

    // Initialize the Gemini Developer API backend service
    private val model = Firebase.ai(backend = GenerativeBackend.vertexAI())
        .generativeModel("gemini-2.5-flash") // As requested by user
//        .generativeModel("gemini-3-flash-preview") // As requested by user

    suspend fun summarize(transcript: String): String {
        return withContext(Dispatchers.IO) {
            try {
                val prompt = """
                    You are an expert academic assistant. Convert the following lecture/class transcript into a professional student study note.
                    
                    Requirements:
                    1) TL;DR (max 3 lines)
                    2) Key Concepts (bullet points)
                    3) Definitions / Important Terms
                    4) Action Items / Homework / Deadlines (if present)
                    5) Potential Exam Questions (3-5)
                    
                    Rules:
                    - Keep language clear and concise.
                    - Do not invent facts not present in transcript.
                    - If a section has no information, write "Not mentioned in transcript."
                    
                    Transcript:
                    $transcript
                """.trimIndent()
                val response = model.generateContent(prompt)
                response.text ?: "Could not generate summary."
            } catch (e: Exception) {
                e.printStackTrace()
                "Error generating summary: ${e.message}"
            }
        }
    }

    suspend fun translate(transcript: String, targetLanguage: String): String {
        return withContext(Dispatchers.IO) {
            try {
                val prompt = """
                    Translate the following transcript into $targetLanguage.
                    
                    Rules:
                    - Preserve original meaning and educational context.
                    - Keep names, formulas, and numbers accurate.
                    - Use natural wording for native speakers.
                    - Return only the translated text.
                    
                    Transcript:
                    $transcript
                """.trimIndent()
                val response = model.generateContent(prompt)
                response.text ?: "Could not translate text."
            } catch (e: Exception) {
                e.printStackTrace()
                "Error during translation: ${e.message}"
            }
        }
    }

    suspend fun chat(transcript: String, question: String, conversationHistory: String): String {
        return withContext(Dispatchers.IO) {
            try {
                val prompt = """
                    You are an AI study assistant helping a student understand a class transcript.
                    
                    Conversation so far:
                    $conversationHistory
                    
                    Transcript:
                    $transcript
                    
                    Student question:
                    $question
                    
                    Rules:
                    - Answer using transcript evidence only.
                    - If answer is not present, say: "This is not clearly mentioned in the transcript."
                    - Be concise and structured.
                    - End with a short "Evidence:" line quoting or paraphrasing relevant transcript points.
                """.trimIndent()
                val response = model.generateContent(prompt)
                response.text ?: "Could not answer question."
            } catch (e: Exception) {
                e.printStackTrace()
                "Error processing question: ${e.message}"
            }
        }
    }
}
