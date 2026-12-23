package io.github.baynobu.assignmentlog.ai

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

enum class AiProviderId {
    NONE,
    GEMINI,
    OLLAMA;

    companion object {
        fun fromStored(raw: String?): AiProviderId =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash-lite"
val RECOMMENDED_GEMINI_MODELS = listOf(
    "gemini-2.5-flash-lite",
    "gemini-2.5-flash",
)
const val DEFAULT_OLLAMA_MODEL = "gemma3:1b"

interface AiProvider {
    val id: AiProviderId
    val displayName: String
    val maxContextChars: Int

    suspend fun generate(systemPrompt: String, userPrompt: String): Result<String>

    suspend fun testConnection(): Result<String>
}

class AiProviderException(
    val userMessage: String,
    val isConfigIssue: Boolean = false,
    cause: Throwable? = null,
) : Exception(userMessage, cause)

internal fun mapNetworkFailure(providerName: String, err: Throwable): AiProviderException {
    if (err is AiProviderException) return err
    val message = when (err) {
        is UnknownHostException ->
            "Tidak dapat menjangkau $providerName. Periksa koneksi internet atau alamat host."
        is SocketTimeoutException ->
            "Permintaan ke $providerName timeout. Coba lagi atau gunakan materi yang lebih ringkas."
        is ConnectException ->
            "Koneksi ke $providerName ditolak. Pastikan server aktif dan dapat diakses."
        is SSLException ->
            "Verifikasi TLS/HTTPS ke $providerName gagal. Pastikan sertifikat HTTPS valid."
        is IOException ->
            "Gagal terhubung ke $providerName: ${err.message ?: "kesalahan jaringan"}."
        else ->
            "Terjadi kendala pada $providerName: ${err.message ?: "kesalahan tidak diketahui"}."
    }
    return AiProviderException(userMessage = message, cause = err)
}
