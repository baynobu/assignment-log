package io.github.baynobu.assignmentlog.ai

import io.github.baynobu.assignmentlog.network.WebModuleFetcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.util.concurrent.TimeUnit

class OllamaProvider(
    private val baseUrl: String,
    private val model: String = DEFAULT_OLLAMA_MODEL,
    private val client: OkHttpClient = defaultOllamaClient,
) : AiProvider {

    override val id: AiProviderId = AiProviderId.OLLAMA
    override val displayName: String = "Ollama (${cleanModelName(model)})"
    override val maxContextChars: Int = 8_000

    override suspend fun generate(systemPrompt: String, userPrompt: String): Result<String> =
        withContext(Dispatchers.IO) {
            val validBase = normalizeAndValidateBaseUrl(baseUrl).getOrElse { err ->
                return@withContext Result.failure(err)
            }
            val resolvedModel = cleanModelName(model)
            val payload = buildChatRequestBody(
                model = resolvedModel,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
            )

            val request = Request.Builder()
                .url("$validBase/api/chat")
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            runCatching {
                client.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val serverErr = extractOllamaError(rawBody)
                        throw AiProviderException(
                            userMessage = when (response.code) {
                                404 -> "Model Ollama \"$resolvedModel\" tidak ditemukan. Jalankan `ollama pull $resolvedModel` di server lokal."
                                else -> "Ollama mengembalikan HTTP ${response.code}${serverErr?.let { ": $it" } ?: ""}."
                            },
                            isConfigIssue = response.code == 404,
                        )
                    }
                    extractChatContent(rawBody)
                }
            }.recoverCatching { err ->
                throw mapNetworkFailure("Ollama Lokal", err)
            }
        }

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        val validBase = normalizeAndValidateBaseUrl(baseUrl).getOrElse { err ->
            return@withContext Result.failure(err)
        }
        val resolvedModel = cleanModelName(model)
        val startMs = System.currentTimeMillis()
        val request = Request.Builder()
            .url("$validBase/api/tags")
            .get()
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw AiProviderException("Ollama mengembalikan HTTP ${response.code}.")
                }
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                val models = extractInstalledModelNames(rawBody)
                val hasTarget = models.any { installed ->
                    installed.equals(resolvedModel, ignoreCase = true) ||
                        installed.substringBefore(':').equals(resolvedModel, ignoreCase = true)
                }
                if (models.isEmpty()) {
                    "Terhubung ke Ollama (${elapsed} ms), tetapi belum ada model terpasang."
                } else if (hasTarget) {
                    "Koneksi Ollama berhasil · model \"$resolvedModel\" siap (${elapsed} ms)."
                } else {
                    "Terhubung ke Ollama (${elapsed} ms), tetapi model \"$resolvedModel\" tidak ditemukan. Tersedia: ${models.take(4).joinToString(", ")}."
                }
            }
        }.recoverCatching { err ->
            throw mapNetworkFailure("Ollama Lokal", err)
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val json = Json { ignoreUnknownKeys = true }
        private val LOOPBACK_HOSTS = setOf("localhost", "127.0.0.1", "10.0.2.2")

        private val defaultOllamaClient: OkHttpClient by lazy {
            WebModuleFetcher.httpClient.newBuilder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(90, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .build()
        }

        internal fun cleanModelName(raw: String): String =
            raw.trim().ifEmpty { DEFAULT_OLLAMA_MODEL }

        internal fun normalizeAndValidateBaseUrl(rawUrl: String): Result<String> {
            val trimmed = rawUrl.trim().trimEnd('/')
            if (trimmed.isEmpty()) {
                return Result.failure(
                    AiProviderException(
                        userMessage = "Base URL Ollama belum diisi. Masukkan URL HTTPS (Tailscale) atau http://127.0.0.1:11434 (adb reverse).",
                        isConfigIssue = true,
                    )
                )
            }
            val parsed = runCatching { URI(trimmed) }.getOrNull()
                ?: return Result.failure(
                    AiProviderException(
                        userMessage = "Format Base URL Ollama tidak valid.",
                        isConfigIssue = true,
                    )
                )

            val scheme = parsed.scheme?.lowercase()
            val host = parsed.host?.lowercase()
            if (host.isNullOrBlank()) {
                return Result.failure(
                    AiProviderException(
                        userMessage = "Base URL Ollama harus memuat host yang valid (mis. https://ollama.tailnet.ts.net).",
                        isConfigIssue = true,
                    )
                )
            }

            if (scheme == "https") {
                return Result.success(trimmed)
            }

            if (scheme == "http" && host in LOOPBACK_HOSTS) {
                return Result.success(trimmed)
            }

            if (scheme == "http") {
                return Result.failure(
                    AiProviderException(
                        userMessage = "HTTP tanpa enkripsi diblokir demi keamanan (usesCleartextTraffic=false). Gunakan HTTPS (mis. Tailscale Serve) atau http://127.0.0.1:11434 melalui `adb reverse tcp:11434 tcp:11434`.",
                        isConfigIssue = true,
                    )
                )
            }

            return Result.failure(
                AiProviderException(
                    userMessage = "Base URL Ollama harus diawali https:// (atau http://127.0.0.1:11434 untuk adb reverse).",
                    isConfigIssue = true,
                )
            )
        }

        internal fun buildChatRequestBody(
            model: String,
            systemPrompt: String,
            userPrompt: String,
        ): String {
            val obj = buildJsonObject {
                put("model", model)
                put("stream", false)
                put("format", "json")
                put(
                    "messages",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", "system")
                                put("content", systemPrompt)
                            },
                        )
                        add(
                            buildJsonObject {
                                put("role", "user")
                                put("content", userPrompt)
                            },
                        )
                    },
                )
            }
            return obj.toString()
        }

        internal fun extractChatContent(rawBody: String): String {
            if (rawBody.isBlank()) {
                throw AiProviderException("Respons Ollama kosong.")
            }
            val root = runCatching { json.parseToJsonElement(rawBody).jsonObject }
                .getOrElse { throw AiProviderException("Format respons Ollama tidak dapat dibaca.") }
            val content = (root["message"] as? JsonObject)
                ?.get("content")
                ?.jsonPrimitive
                ?.contentOrNull
                ?.trim()
                .orEmpty()
            if (content.isEmpty()) {
                val err = extractOllamaError(rawBody)
                throw AiProviderException(err ?: "Ollama tidak mengembalikan isi respons.")
            }
            return content
        }

        internal fun extractInstalledModelNames(rawBody: String): List<String> {
            val root = runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull()
                ?: return emptyList()
            val arr = root["models"] as? JsonArray ?: return emptyList()
            return arr.mapNotNull { elem ->
                (elem as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull?.trim()
            }.filter { it.isNotEmpty() }
        }

        private fun extractOllamaError(rawBody: String): String? = runCatching {
            val root = json.parseToJsonElement(rawBody).jsonObject
            root["error"]?.jsonPrimitive?.contentOrNull?.take(120)
        }.getOrNull()
    }
}
