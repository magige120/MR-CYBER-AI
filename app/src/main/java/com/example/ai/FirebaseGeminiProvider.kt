package com.example.ai

import android.util.Log
import com.example.domain.model.ChatMessage
import com.example.domain.model.LanguageMode
import com.example.domain.model.MessageRole
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "FirebaseGeminiProvider"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_HISTORY_TURNS = 24

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class FirebaseGeminiProvider : AiProvider {

    override val metadata: AiModelMetadata = AiModelMetadata(
        providerName = "Firebase AI Logic (Gemini)",
        primaryModel = PRIMARY_MODEL,
        fallbackModel = FALLBACK_MODEL,
        securityModel = "App Check attested (no client API key)",
    )

    private fun buildSystemInstruction(languageMode: LanguageMode, moduleId: String): Content =
        content {
            text(
                """
                You are MR CYBER AI, a calm, precise, futuristic-professional personal AI assistant running Phase 1 on Android (designed for future multi-device continuity).

                Language rules:
                - ${languageMode.instruction}
                - Preserve the user's language accurately, including natural English/Kiswahili code-switching when the user mixes languages.

                Honesty & scope rules:
                - Active module context: $moduleId. Only general Personal Assistant chat is active in Phase 1.
                - Never pretend you have live Forex market feeds, automated background agents, wake-word listening, Android accessibility control, notification access, or end-to-end encryption.
                - Provide clear, structured, concise answers without filler. Use short paragraphs or simple bullet points when helpful.
                """.trimIndent()
            )
        }

    private fun createModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        systemInstruction: Content,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                this.thinkingLevel = thinkingLevel
            }
        },
        systemInstruction = systemInstruction,
    )

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun buildHistoryContent(history: List<ChatMessage>): List<Content> =
        history.takeLast(MAX_HISTORY_TURNS).mapNotNull { msg ->
            val trimmed = msg.content.trim()
            if (trimmed.isEmpty()) return@mapNotNull null
            val role = when (msg.resolvedRole()) {
                MessageRole.USER -> "user"
                MessageRole.MODEL -> "model"
            }
            content(role = role) { text(trimmed) }
        }

    override fun streamChatReply(
        history: List<ChatMessage>,
        userPrompt: String,
        languageMode: LanguageMode,
        moduleId: String,
    ): Flow<AiStreamChunk> = flow {
        val systemInstruction = buildSystemInstruction(languageMode, moduleId)
        val formattedHistory = buildHistoryContent(history)

        // Ensure history strictly alternates starting with user when required by chat API
        val cleanHistory = formattedHistory.dropWhile { it.role != "user" }

        val primaryAttempt = attemptStream(
            modelName = PRIMARY_MODEL,
            thinkingLevel = ThinkingLevel.LOW,
            timeoutMs = PRIMARY_TIMEOUT_MS,
            systemInstruction = systemInstruction,
            history = cleanHistory,
            userPrompt = userPrompt,
            emitDelta = { acc, modelName -> emit(AiStreamChunk.Delta(acc, modelName)) },
        )

        if (primaryAttempt is AttemptResult.Success) {
            emit(AiStreamChunk.Completed(primaryAttempt.text, PRIMARY_MODEL))
            return@flow
        }

        val failure = (primaryAttempt as AttemptResult.RetryableFailure).error
        currentCoroutineContext().ensureActive()
        Log.w(TAG, "Primary model $PRIMARY_MODEL failed transiently; switching to $FALLBACK_MODEL", failure)

        val fallbackText = withTimeout(FALLBACK_TIMEOUT_MS) {
            val model = createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemInstruction)
            val chat = model.startChat(history = cleanHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(AiStreamChunk.Delta(accumulated.toString(), FALLBACK_MODEL))
                }
            }
            accumulated.toString()
        }

        if (fallbackText.isBlank()) {
            throw IllegalStateException("The AI service returned an empty response. Please try again.")
        }
        emit(AiStreamChunk.Completed(fallbackText, FALLBACK_MODEL))
    }

    private sealed interface AttemptResult {
        data class Success(val text: String) : AttemptResult
        data class RetryableFailure(val error: Exception) : AttemptResult
    }

    private suspend fun attemptStream(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        timeoutMs: Long,
        systemInstruction: Content,
        history: List<Content>,
        userPrompt: String,
        emitDelta: suspend (String, String) -> Unit,
    ): AttemptResult {
        val accumulated = StringBuilder()
        return try {
            withTimeout(timeoutMs) {
                val model = createModel(modelName, thinkingLevel, systemInstruction)
                val chat = model.startChat(history = history)
                chat.sendMessageStream(userPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emitDelta(accumulated.toString(), modelName)
                    }
                }
            }
            val result = accumulated.toString()
            if (result.isBlank()) {
                AttemptResult.RetryableFailure(IllegalStateException("Primary model returned an empty response."))
            } else {
                AttemptResult.Success(result)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (accumulated.isNotEmpty()) {
                throw e
            }
            AttemptResult.RetryableFailure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (accumulated.isEmpty() && isTransientFailure(e)) {
                AttemptResult.RetryableFailure(e)
            } else {
                throw e
            }
        }
    }
}
