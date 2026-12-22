package io.github.baynobu.assignmentlog.ai

import io.github.baynobu.assignmentlog.network.WebModuleFetcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class GeminiProvider(
    private val apiKey: String,
    private val model: String = DEFAULT_GEMINI_MODEL,
    private val client: OkHttpClient = defaultAiClient,
) : AiProvider {

    override val id: AiProviderId = AiProviderId.GEMINI
    override val displayName: String = "Gemini (${cleanModelName(model)})"
    override val maxContextChars: Int = 28_000

    override suspend fun generate(systemPrompt: String, userPrompt: String): Result<String> =
        withContext(Dispatchers.IO) {
            executeGenerate(
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                maxOutputTokens = 2048,
            )
        }

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        executeGenerate(
            systemPrompt = "Balas hanya JSON valid {\"status\":\"ok\"}.",
            userPrompt = "Ping koneksi.",
            maxOutputTokens = 32,
        ).map {
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            "Koneksi Gemini berhasil (${cleanModelName(model)} · ${elapsed} ms)."
        }
    }

    private fun executeGenerate(
        systemPrompt: String,
        userPrompt: String,
        maxOutputTokens: Int,
    ): Result<String> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return Result.failure(
                AiProviderException(
                    userMessage = "API key Gemini belum diisi. Masukkan API key di Pengaturan → AI Provider (BYOK).",
                    isConfigIssue = true,
                )
            )
        }

        val resolvedModel = cleanModelName(model)
        val encodedModel = URLEncoder.encode(resolvedModel, Charsets.UTF_8.name())
        val endpoint = "$GEMINI_API_BASE/models/$encodedModel:generateContent"

        val payload = buildRequestBody(
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            maxOutputTokens = maxOutputTokens,
        )

        val request = Request.Builder()
            .url(endpoint)
            .header("x-goog-api-key", cleanKey)
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return runCatching {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw mapHttpError(response.code, rawBody, resolvedModel)
                }
                extractResponseText(rawBody)
            }
        }.recoverCatching { err ->
            throw mapNetworkFailure("Gemini API", err)
        }
    }

    companion object {
        private const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val json = Json { ignoreUnknownKeys = true }

        private val defaultAiClient: OkHttpClient by lazy {
            WebModuleFetcher.httpClient.newBuilder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .build()
        }

        internal fun cleanModelName(raw: String): String {
            val trimmed = raw.trim().removePrefix("models/")
            return trimmed.ifEmpty { DEFAULT_GEMINI_MODEL }
        }

        internal fun buildRequestBody(
            systemPrompt: String,
            userPrompt: String,
            maxOutputTokens: Int = 2048,
        ): String {
            val obj = buildJsonObject {
                put(
                    "system_instruction",
                    buildJsonObject {
                        put(
                            "parts",
                            buildJsonArray {
                                add(buildJsonObject { put("text", systemPrompt) })
                            },
                        )
                    },
                )
                put(
                    "contents",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", "user")
                                put(
                                    "parts",
                                    buildJsonArray {
                                        add(buildJsonObject { put("text", userPrompt) })
                                    },
                                )
                            },
                        )
                    },
                )
                put(
                    "generationConfig",
                    buildJsonObject {
                        put("temperature", 0.2)
                        put("maxOutputTokens", maxOutputTokens)
                        put("responseMimeType", "application/json")
                    },
                )
            }
            return obj.toString()
        }

        internal fun extractResponseText(rawBody: String): String {
            if (rawBody.isBlank()) {
                throw AiProviderException("Respons Gemini kosong.")
            }
            val root = runCatching { json.parseToJsonElement(rawBody).jsonObject }
                .getOrElse {
                    throw AiProviderException("Format respons Gemini tidak dapat dibaca.")
                }

            val candidates = root["candidates"] as? JsonArray
            val firstCandidate = candidates?.firstOrNull() as? JsonObject
            val content = firstCandidate?.get("content") as? JsonObject
            val parts = content?.get("parts") as? JsonArray

            val combined = parts
                ?.mapNotNull { elem ->
                    (elem as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull
                }
                ?.joinToString("\n")
                ?.trim()
                .orEmpty()

            if (combined.isNotEmpty()) {
                return combined
            }

            val blockReason = (root["promptFeedback"] as? JsonObject)
                ?.get("blockReason")
                ?.jsonPrimitive
                ?.contentOrNull
            if (!blockReason.isNullOrBlank()) {
                throw AiProviderException("Permintaan diblokir oleh filter keamanan Gemini ($blockReason).")
            }

            val finishReason = firstCandidate?.get("finishReason")?.jsonPrimitive?.contentOrNull
            if (!finishReason.isNullOrBlank() && finishReason != "STOP") {
                throw AiProviderException("Gemini menghentikan respons sebelum selesai ($finishReason).")
            }

            throw AiProviderException("Gemini tidak mengembalikan teks hasil.")
        }

        internal fun mapHttpError(code: Int, rawBody: String, model: String): AiProviderException {
            val apiMessage = runCatching {
                val root = json.parseToJsonElement(rawBody).jsonObject
                (root["error"] as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull
            }.getOrNull()

            return when (code) {
                400 -> AiProviderException(
                    userMessage = if (apiMessage?.contains("API key", ignoreCase = true) == true) {
                        "API key Gemini tidak valid. Periksa kembali API key di Pengaturan."
                    } else {
                        "Permintaan ditolak Gemini (HTTP 400). Periksa nama model \"$model\" atau kurangi panjang materi."
                    },
                    isConfigIssue = apiMessage?.contains("API key", ignoreCase = true) == true,
                )
                401, 403 -> AiProviderException(
                    userMessage = "API key Gemini ditolak (HTTP $code). Pastikan key dari Google AI Studio aktif dan benar.",
                    isConfigIssue = true,
                )
                404 -> AiProviderException(
                    userMessage = "Model Gemini \"$model\" tidak ditemukan (HTTP 404). Pilih model lain di Pengaturan.",
                    isConfigIssue = true,
                )
                429 -> AiProviderException(
                    userMessage = "Batas kuota / rate limit Free Tier Gemini tercapai (HTTP 429). Tunggu sebentar lalu coba lagi.",
                )
                in 500..599 -> AiProviderException(
                    userMessage = "Layanan Gemini sedang gangguan sementara (HTTP $code). Coba beberapa saat lagi.",
                )
                else -> AiProviderException(
                    userMessage = "Gemini mengembalikan HTTP $code${apiMessage?.let { ": ${it.take(120)}" } ?: ""}.",
                )
            }
        }
    }
}
