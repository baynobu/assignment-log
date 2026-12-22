package io.github.baynobu.assignmentlog.network

import io.github.baynobu.assignmentlog.pdf.PdfStorageAndExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebModuleAndPdfHelpersTest {

    @Test
    fun extractsHttpsUrlFromWhatsAppMessageAndStripsTrailingPunctuation() {
        val waText = "Teman-teman baca modul minggu 3 di (https://gitbook.kampus.ac.id/mobile/room-db.) ya!"
        val extracted = WebModuleFetcher.extractFirstHttpUrl(waText)
        assertEquals("https://gitbook.kampus.ac.id/mobile/room-db", extracted)
    }

    @Test
    fun rejectsCleartextHttpUrlForSecurity() {
        val result = WebModuleFetcher.normalizeAndValidateUrl("http://insecure.example.com/modul")
        assertTrue(result.isFailure)
    }

    @Test
    fun normalizesBareDomainToHttps() {
        val result = WebModuleFetcher.normalizeAndValidateUrl("docs.kampus.ac.id/pbl/minggu-2")
        assertTrue(result.isSuccess)
        assertEquals("https://docs.kampus.ac.id/pbl/minggu-2", result.getOrThrow())
    }

    @Test
    fun returnsNullWhenMessageHasNoUrl() {
        assertNull(WebModuleFetcher.extractFirstHttpUrl("Deadline tugas resume hari Jumat"))
    }

    @Test
    fun sanitizesPdfFileNameAndNormalizesExtractedText() {
        assertEquals("Jobsheet_03__Mobile_.pdf", PdfStorageAndExtractor.sanitizeFileName("Jobsheet 03 (Mobile).pdf"))
        val normalized = PdfStorageAndExtractor.normalizeExtractedPdfText("Bab 1\r\n\r\n\r\n\r\nIsi   ")
        assertEquals("Bab 1\n\nIsi", normalized)
    }
}
