package com.example.ainotetakerwithtranslation.domain.ai

import android.util.Log
import com.example.ainotetakerwithtranslation.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Transcribes audio by uploading it to the Modal-hosted Whisper endpoint.
 * Response shape: { "transcript": String, "language": String, ... }
 */
class TranscriptionService {

    data class TranscriptionResult(
        val transcript: String,
        val detectedLanguageCode: String,
        val languageProbability: Double?
    )

    companion object {
        private const val TAG = "TranscriptionService"
        private const val CONNECT_TIMEOUT_MS = 30_000
        private const val READ_TIMEOUT_MS = 5 * 60_000 // long audio can take minutes
        private const val UPLOAD_BUFFER = 16 * 1024
    }

    private val _progress = MutableStateFlow(0f)
    val progress = _progress.asStateFlow()

    /**
     * Uploads the audio file and returns the transcript text.
     * Throws on network / HTTP / parse failure so callers can surface the error.
     */
    suspend fun transcribeAudio(audioFilePath: String): TranscriptionResult = withContext(Dispatchers.IO) {
        val file = File(audioFilePath)
        require(file.exists() && file.length() > 0) { "Audio file is empty or missing" }

        _progress.value = 0f

        val endpoint = BuildConfig.TRANSCRIPTION_ENDPOINT
        require(endpoint.isNotBlank()) { "Transcription endpoint is not configured" }

        val boundary = "----AINoteTaker${UUID.randomUUID()}"
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            doInput = true
            useCaches = false
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            if (BuildConfig.TRANSCRIPTION_API_KEY.isNotBlank()) {
                setRequestProperty("x-api-key", BuildConfig.TRANSCRIPTION_API_KEY)
            }
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            // Stream upload so we don't buffer the whole file in memory.
            setFixedLengthStreamingMode(multipartLength(file, boundary))
        }

        try {
            DataOutputStream(connection.outputStream).use { out ->
                writeMultipartBody(out, file, boundary)
            }

            val code = connection.responseCode
            val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use(BufferedReader::readText)
                ?: ""

            if (code !in 200..299) {
                Log.e(TAG, "HTTP $code: $body")
                throw IllegalStateException("Transcription API error ($code): ${body.take(300)}")
            }

            val json = JSONObject(body)
            val transcript = json.optString("transcript", "").trim().ifEmpty { "No speech detected in audio" }
            val language = json.optString("language", "und").trim().ifEmpty { "und" }
            val probability = json.optDouble("language_probability", Double.NaN)
                .let { if (it.isNaN()) null else it }
            _progress.value = 1f
            TranscriptionResult(
                transcript = transcript,
                detectedLanguageCode = language,
                languageProbability = probability
            )
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Exact content length for the multipart body so we can stream with
     * setFixedLengthStreamingMode (avoids chunked-encoding, which some servers reject).
     */
    private fun multipartLength(file: File, boundary: String): Long {
        val header = buildString {
            append("--").append(boundary).append("\r\n")
            append("Content-Disposition: form-data; name=\"file\"; filename=\"")
                .append(file.name).append("\"\r\n")
            append("Content-Type: ").append(guessMime(file.name)).append("\r\n\r\n")
        }.toByteArray(Charsets.UTF_8)
        val footer = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        return header.size.toLong() + file.length() + footer.size.toLong()
    }

    private fun writeMultipartBody(out: DataOutputStream, file: File, boundary: String) {
        val header = buildString {
            append("--").append(boundary).append("\r\n")
            append("Content-Disposition: form-data; name=\"file\"; filename=\"")
                .append(file.name).append("\"\r\n")
            append("Content-Type: ").append(guessMime(file.name)).append("\r\n\r\n")
        }.toByteArray(Charsets.UTF_8)
        val footer = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)

        out.write(header)

        val total = file.length().coerceAtLeast(1L)
        var uploaded = 0L
        FileInputStream(file).use { input ->
            val buf = ByteArray(UPLOAD_BUFFER)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
                uploaded += n
                // Upload consumes 0.0 .. 0.9 of the progress bar; the rest is server work.
                _progress.value = (uploaded.toDouble() / total * 0.9).toFloat()
            }
        }

        out.write(footer)
        out.flush()
        // Upload done, waiting on server response.
        _progress.value = 0.9f
    }

    private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "wav" -> "audio/wav"
        "mp3" -> "audio/mpeg"
        "m4a", "mp4" -> "audio/mp4"
        "aac" -> "audio/aac"
        "ogg" -> "audio/ogg"
        "flac" -> "audio/flac"
        else -> "application/octet-stream"
    }
}
