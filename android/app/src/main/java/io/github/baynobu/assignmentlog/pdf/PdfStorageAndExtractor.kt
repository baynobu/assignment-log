package io.github.baynobu.assignmentlog.pdf

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

data class ImportedPdfResult(
    val displayTitle: String,
    val localFilePath: String,
    val extractedMarkdown: String,
    val pageCount: Int,
    val hasExtractedText: Boolean,
)

object PdfStorageAndExtractor {
    private const val MATERIALS_DIR = "materials"
    private const val MAX_PDF_BYTES = 50L * 1024L * 1024L // 50 MB cap
    private const val DEFAULT_MAX_CHARS = 80_000
    private val pdfBoxInitialized = AtomicBoolean(false)

    suspend fun importFromUri(
        context: Context,
        uri: Uri,
        maxChars: Int = DEFAULT_MAX_CHARS,
    ): Result<ImportedPdfResult> = withContext(Dispatchers.IO) {
        runCatching {
            val appContext = context.applicationContext
            val rawName = queryDisplayName(appContext, uri) ?: "materi.pdf"
            val sanitizedName = sanitizeFileName(rawName)
            val displayTitle = rawName.removeSuffix(".pdf").removeSuffix(".PDF").trim()
                .ifEmpty { "Dokumen PDF" }

            val targetDir = File(appContext.filesDir, MATERIALS_DIR).apply { mkdirs() }
            val targetFile = File(targetDir, "${System.currentTimeMillis()}_$sanitizedName")

            copyUriToFile(appContext, uri, targetFile)

            val (rawText, pageCount) = extractTextSafely(appContext, targetFile)
            val cleanedText = normalizeExtractedPdfText(rawText, maxChars)
            val hasText = cleanedText.count { !it.isWhitespace() } >= 20

            val markdown = if (hasText) {
                buildString {
                    append("# ")
                    append(displayTitle)
                    if (pageCount > 0) {
                        append("\n\n*Sumber: PDF lokal ($pageCount halaman)*\n\n")
                    } else {
                        append("\n\n*Sumber: PDF lokal*\n\n")
                    }
                    append(cleanedText)
                }
            } else {
                buildString {
                    append("# ")
                    append(displayTitle)
                    append("\n\n*PDF tersimpan offline")
                    if (pageCount > 0) append(" ($pageCount halaman)")
                    append(".*\n\n")
                    append(
                        "> Teks otomatis tidak terdeteksi (kemungkinan PDF hasil scan/gambar atau terproteksi). " +
                            "Gunakan tombol **Buka PDF** untuk membaca file offline, atau edit/tempel ringkasan teks manual di sini."
                    )
                }
            }

            ImportedPdfResult(
                displayTitle = displayTitle,
                localFilePath = targetFile.absolutePath,
                extractedMarkdown = markdown,
                pageCount = pageCount,
                hasExtractedText = hasText,
            )
        }
    }

    fun createOpenPdfIntent(context: Context, localFilePath: String): Intent? {
        val file = File(localFilePath)
        if (!file.exists()) return null
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun deleteLocalPdfIfExists(localFilePath: String?) {
        if (localFilePath.isNullOrBlank()) return
        runCatching {
            val file = File(localFilePath)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    internal fun sanitizeFileName(rawName: String): String {
        val base = rawName.trim().ifEmpty { "materi.pdf" }
        val safe = base.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80)
        return if (safe.lowercase().endsWith(".pdf")) safe else "$safe.pdf"
    }

    internal fun normalizeExtractedPdfText(raw: String, maxChars: Int = DEFAULT_MAX_CHARS): String {
        val cleaned = raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lines()
            .map { it.trimEnd() }
            .joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
        return if (cleaned.length <= maxChars) {
            cleaned
        } else {
            cleaned.take(maxChars - 64).substringBeforeLast('\n', cleaned.take(maxChars - 64)) +
                "\n\n*(Teks PDF dipotong pada batas karakter)*"
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else {
                        null
                    }
                }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun copyUriToFile(context: Context, uri: Uri, targetFile: File) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Tidak dapat membuka file PDF dari sumber")
        input.use { stream ->
            targetFile.outputStream().use { out ->
                val buf = ByteArray(16 * 1024)
                var copied = 0L
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    copied += read
                    if (copied > MAX_PDF_BYTES) {
                        targetFile.delete()
                        throw IOException("Ukuran file PDF melebihi batas 50 MB")
                    }
                    out.write(buf, 0, read)
                }
            }
        }
    }

    private fun extractTextSafely(context: Context, file: File): Pair<String, Int> {
        return runCatching {
            if (pdfBoxInitialized.compareAndSet(false, true)) {
                PDFBoxResourceLoader.init(context.applicationContext)
            }
            PDDocument.load(file).use { document ->
                val pages = document.numberOfPages
                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                }
                val text = stripper.getText(document).orEmpty()
                text to pages
            }
        }.getOrDefault("" to 0)
    }
}
