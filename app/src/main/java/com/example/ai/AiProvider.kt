package com.example.ai

import com.example.domain.model.ChatMessage
import com.example.domain.model.LanguageMode
import kotlinx.coroutines.flow.Flow

data class AiModelMetadata(
    val providerName: String,
    val primaryModel: String,
    val fallbackModel: String,
    val securityModel: String,
)

sealed interface AiStreamChunk {
    data class Delta(val accumulatedText: String, val modelUsed: String) : AiStreamChunk
    data class Completed(val fullText: String, val modelUsed: String) : AiStreamChunk
}

/**
 * Provider abstraction layer so underlying AI models or backends can be swapped
 * later without changing UI, ViewModel, or domain code.
 */
interface AiProvider {
    val metadata: AiModelMetadata

    fun streamChatReply(
        history: List<ChatMessage>,
        userPrompt: String,
        languageMode: LanguageMode,
        moduleId: String,
    ): Flow<AiStreamChunk>
}
