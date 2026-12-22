package io.github.baynobu.assignmentlog.network

import io.github.baynobu.assignmentlog.core.HtmlToMarkdownRequestDto
import io.github.baynobu.assignmentlog.core.RustCoreBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

data class WebModuleFetchResult(
    val title: String,
    val markdown: String,
    val charCount: Int,
    val looksLikeEmptyJsPage: Boolean,
    val sourceUrl: String,
)

object WebModuleFetcher {
    private const val MAX_BODY_BYTES = 2 * 1024 * 1024 // 2 MB cap for safety
    private const val DEFAULT_MAX_CHARS = 80_000

    private val urlRegex = Regex("""https?://[^\s<>"'`]+""", RegexOption.IGNORE_CASE)

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun extractFirstHttpUrl(rawText: String): String? {
        val match = urlRegex.find(rawText) ?: return null
        return match.value.trimEnd('.', ',', ';', ')', ']', '}', '!', '?')
    }

    fun normalizeAndValidateUrl(rawInput: String): Result<String> {
        val extracted = extractFirstHttpUrl(rawInput) ?: rawInput.trim()
        if (extracted.isBlank()) {
            return Result.failure(IllegalArgumentException("URL modul tidak boleh kosong"))
        }
        val lower = extracted.lowercase()
        if (lower.startsWith("http://")) {
            return Result.failure(
                IllegalArgumentException(
                    "URL HTTP tidak terenkripsi diblokir demi keamanan. Gunakan HTTPS atau tempel teks/Markdown manual."
                )
            )
        }
        val normalized = if (lower.startsWith("https://")) {
            extracted
        } else if (!extracted.contains("://") && extracted.contains('.')) {
            "https://$extracted"
        } else {
            return Result.failure(IllegalArgumentException("Format URL harus diawali https://"))
        }
        return Result.success(normalized)
    }

    suspend fun fetchAsMarkdown(
        rawUrl: String,
        maxChars: Int = DEFAULT_MAX_CHARS,
    ): Result<WebModuleFetchResult> = withContext(Dispatchers.IO) {
        val validatedUrl = normalizeAndValidateUrl(rawUrl).getOrElse { err ->
            return@withContext Result.failure(err)
        }

        val request = Request.Builder()
            .url(validatedUrl)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) assignment-log/0.1",
            )
            .header("Accept", "text/html,text/markdown,text/plain;q=0.9,*/*;q=0.5")
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Server mengembalikan status HTTP ${response.code}")
                }
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("application/pdf")) {
                    throw IOException(
                        "Tautan ini adalah file PDF langsung. Unduh PDF lalu impor lewat tombol Pilih PDF."
                    )
                }

                val body = response.body ?: throw IOException("Respons server kosong")
                val bytes = readCappedBytes(body.byteStream(), MAX_BODY_BYTES)
                val charset = body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
                val rawContent = String(bytes, charset)
                val finalUrl = response.request.url.toString()

                if (contentType.contains("text/markdown") || contentType.contains("text/plain")) {
                    val trimmed = rawContent.trim().take(maxChars)
                    val title = deriveTitleFromMarkdownOrUrl(trimmed, finalUrl)
                    return@runCatching WebModuleFetchResult(
                        title = title,
                        markdown = trimmed,
                        charCount = trimmed.length,
                        looksLikeEmptyJsPage = trimmed.length < 40,
                        sourceUrl = finalUrl,
                    )
                }

                val converted = RustCoreBridge.convertHtmlToMarkdown(
                    HtmlToMarkdownRequestDto(
                        html = rawContent,
                        sourceUrl = finalUrl,
                        maxChars = maxChars,
                    )
                ).getOrThrow()

                WebModuleFetchResult(
                    title = converted.title,
                    markdown = converted.markdown,
                    charCount = converted.charCount,
                    looksLikeEmptyJsPage = converted.looksLikeEmptyJsPage,
                    sourceUrl = finalUrl,
                )
            }
        }
    }

    private fun readCappedBytes(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val read = input.read(buffer, 0, minOf(buffer.size, maxBytes - total))
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun deriveTitleFromMarkdownOrUrl(markdown: String, url: String): String {
        val heading = markdown.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("# ") }
            ?.removePrefix("# ")
            ?.trim()
        if (!heading.isNullOrEmpty()) return heading

        val segment = url.substringBefore('?').substringBefore('#').trimEnd('/')
            .substringAfterLast('/')
            .removeSuffix(".md")
            .removeSuffix(".txt")
            .replace('-', ' ')
            .replace('_', ' ')
            .trim()
        return segment.ifEmpty { "Modul Web" }
    }
}
