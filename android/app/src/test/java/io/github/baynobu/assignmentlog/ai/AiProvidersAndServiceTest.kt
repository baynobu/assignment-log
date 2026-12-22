package io.github.baynobu.assignmentlog.ai

import io.github.baynobu.assignmentlog.core.AiAction
import io.github.baynobu.assignmentlog.core.AiTaskContextDto
import io.github.baynobu.assignmentlog.core.BuildAiPromptRequestDto
import io.github.baynobu.assignmentlog.data.prefs.SecureKeyStore
import io.github.baynobu.assignmentlog.data.prefs.SemesterConfig
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiProvidersAndServiceTest {

    @Test
    fun masksApiKeyWithoutLeakingMiddle() {
        assertEquals("AIza••••9876", SecureKeyStore.maskApiKey("AIzaSyFakeKeyExample1234569876"))
        assertEquals("••••••••", SecureKeyStore.maskApiKey("short"))
    }

    @Test
    fun geminiRequestAndResponseHelpersWorkSafely() {
        val body = GeminiProvider.buildRequestBody(
            systemPrompt = "Balas JSON",
            userPrompt = "Pecah tugas ini",
            maxOutputTokens = 512,
        )
        assertTrue(body.contains("\"responseMimeType\":\"application/json\""))
        assertTrue(body.contains("\"system_instruction\""))

        val rawResponse = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": "{\"summary\":\"Ok\",\"steps\":[\"Langkah 1\"]}" }
                    ]
                  },
                  "finishReason": "STOP"
                }
              ]
            }
        """.trimIndent()
        val extracted = GeminiProvider.extractResponseText(rawResponse)
        assertTrue(extracted.contains("Langkah 1"))

        val err403 = GeminiProvider.mapHttpError(403, "{}", "gemini-2.5-flash-lite")
        assertTrue(err403.isConfigIssue)
        val err429 = GeminiProvider.mapHttpError(429, "{}", "gemini-2.5-flash-lite")
        assertFalse(err429.isConfigIssue)
    }

    @Test
    fun ollamaUrlValidationEnforcesHttpsExceptLoopback() {
        assertTrue(OllamaProvider.normalizeAndValidateBaseUrl("https://ollama.tailnet.ts.net/").isSuccess)
        assertTrue(OllamaProvider.normalizeAndValidateBaseUrl("http://127.0.0.1:11434").isSuccess)
        assertTrue(OllamaProvider.normalizeAndValidateBaseUrl("http://localhost:11434").isSuccess)

        val lanHttp = OllamaProvider.normalizeAndValidateBaseUrl("http://192.168.1.10:11434")
        assertTrue(lanHttp.isFailure)
        val err = lanHttp.exceptionOrNull() as? AiProviderException
        assertTrue(err?.isConfigIssue == true)
        assertTrue(err?.userMessage?.contains("HTTPS") == true)

        val tagsJson = """{"models":[{"name":"gemma3:1b"},{"name":"qwen2.5:3b"}]}"""
        assertEquals(listOf("gemma3:1b", "qwen2.5:3b"), OllamaProvider.extractInstalledModelNames(tagsJson))
    }

    @Test
    fun assistantServiceDegradesGracefullyWhenDisabledOrMissingKey() = runTest {
        val service = AiAssistantService(geminiApiKeyProvider = { null })
        val req = BuildAiPromptRequestDto(
            action = AiAction.BREAKDOWN_STEPS,
            taskContext = AiTaskContextDto(title = "Kerjakan Jobsheet 5"),
        )

        val offlineRes = service.runAction(SemesterConfig(aiProvider = AiProviderId.NONE), req)
        assertTrue(offlineRes.isFailure)
        assertTrue((offlineRes.exceptionOrNull() as? AiProviderException)?.isConfigIssue == true)

        val noKeyRes = service.runAction(SemesterConfig(aiProvider = AiProviderId.GEMINI), req)
        assertTrue(noKeyRes.isFailure)
        assertTrue((noKeyRes.exceptionOrNull() as? AiProviderException)?.isConfigIssue == true)
    }

    @Test
    fun assistantServiceRunsEndToEndWithFakeProviderAndTruncatesForSmallContext() = runTest {
        val fakeProvider = object : AiProvider {
            override val id: AiProviderId = AiProviderId.OLLAMA
            override val displayName: String = "Fake Ollama"
            override val maxContextChars: Int = 1_500

            override suspend fun generate(systemPrompt: String, userPrompt: String): Result<String> =
                Result.success(
                    """```json
                    {"summary":"Mulai bertahap","steps":["Baca rubrik","Buat skema","Uji hasil"],"estimatedMinutes":45}
                    ```""".trimIndent()
                )

            override suspend fun testConnection(): Result<String> = Result.success("OK")
        }

        val service = AiAssistantService(
            geminiApiKeyProvider = { null },
            providerFactory = { _, _ -> Result.success(fakeProvider) },
        )

        val outcome = service.runAction(
            config = SemesterConfig(aiProvider = AiProviderId.OLLAMA),
            request = BuildAiPromptRequestDto(
                action = AiAction.BREAKDOWN_STEPS,
                taskContext = AiTaskContextDto(title = "Implementasi API"),
                materialMarkdown = "A".repeat(3_000),
            ),
        ).getOrThrow()

        assertTrue(outcome.truncated)
        assertEquals("Fake Ollama", outcome.providerLabel)
        assertEquals(3, outcome.result.breakdownDraft?.steps?.size)
    }
}
