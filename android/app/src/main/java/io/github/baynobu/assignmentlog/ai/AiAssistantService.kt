package io.github.baynobu.assignmentlog.ai

import io.github.baynobu.assignmentlog.core.BuildAiPromptRequestDto
import io.github.baynobu.assignmentlog.core.RustCoreBridge
import io.github.baynobu.assignmentlog.core.ValidateAiResponseRequestDto
import io.github.baynobu.assignmentlog.core.ValidateAiResponseResultDto
import io.github.baynobu.assignmentlog.data.prefs.SemesterConfig

data class AiActionOutcome(
    val result: ValidateAiResponseResultDto,
    val truncated: Boolean,
    val providerLabel: String,
)

class AiAssistantService(
    private val geminiApiKeyProvider: () -> String?,
    private val providerFactory: (SemesterConfig, String?) -> Result<AiProvider> = ::defaultProviderFactory,
) {
    suspend fun runAction(
        config: SemesterConfig,
        request: BuildAiPromptRequestDto,
    ): Result<AiActionOutcome> {
        val provider = providerFactory(config, geminiApiKeyProvider()).getOrElse { err ->
            return Result.failure(err)
        }

        val promptRequest = request.copy(
            maxContextChars = minOf(request.maxContextChars, provider.maxContextChars),
        )
        val prompt = RustCoreBridge.buildAiPrompt(promptRequest).getOrElse { err ->
            return Result.failure(
                AiProviderException(
                    userMessage = err.message ?: "Gagal menyusun prompt AI.",
                    cause = err,
                )
            )
        }

        val rawModelOutput = provider.generate(
            systemPrompt = prompt.systemPrompt,
            userPrompt = prompt.userPrompt,
        ).getOrElse { err ->
            return Result.failure(err)
        }

        val validated = RustCoreBridge.validateAiResponse(
            ValidateAiResponseRequestDto(
                action = request.action,
                rawModelOutput = rawModelOutput,
            )
        ).getOrElse { err ->
            return Result.failure(
                AiProviderException(
                    userMessage = "Output AI tidak sesuai skema (${err.message ?: "format rusak"}). Coba jalankan ulang.",
                    cause = err,
                )
            )
        }

        return Result.success(
            AiActionOutcome(
                result = validated,
                truncated = prompt.truncated,
                providerLabel = provider.displayName,
            )
        )
    }

    suspend fun testConnection(config: SemesterConfig): Result<String> {
        val provider = providerFactory(config, geminiApiKeyProvider()).getOrElse { err ->
            return Result.failure(err)
        }
        return provider.testConnection()
    }

    companion object {
        fun defaultProviderFactory(
            config: SemesterConfig,
            geminiApiKey: String?,
        ): Result<AiProvider> = when (config.aiProvider) {
            AiProviderId.NONE -> Result.failure(
                AiProviderException(
                    userMessage = "AI Provider belum diaktifkan (mode Offline Penuh). Aktifkan Gemini API atau Ollama Lokal di Pengaturan.",
                    isConfigIssue = true,
                )
            )

            AiProviderId.GEMINI -> {
                val key = geminiApiKey?.trim().orEmpty()
                if (key.isEmpty()) {
                    Result.failure(
                        AiProviderException(
                            userMessage = "API key Gemini belum tersimpan. Isi API key pribadi kamu di Pengaturan → AI Provider (BYOK).",
                            isConfigIssue = true,
                        )
                    )
                } else {
                    Result.success(
                        GeminiProvider(
                            apiKey = key,
                            model = config.geminiModel,
                        )
                    )
                }
            }

            AiProviderId.OLLAMA -> {
                val validated = OllamaProvider.normalizeAndValidateBaseUrl(config.ollamaBaseUrl)
                if (validated.isFailure) {
                    Result.failure(
                        validated.exceptionOrNull() ?: AiProviderException(
                            userMessage = "Konfigurasi Ollama belum valid.",
                            isConfigIssue = true,
                        )
                    )
                } else {
                    Result.success(
                        OllamaProvider(
                            baseUrl = validated.getOrThrow(),
                            model = config.ollamaModel,
                        )
                    )
                }
            }
        }
    }
}
