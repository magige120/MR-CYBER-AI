package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val preferredLanguage: String = LanguageMode.AUTO.name,
    val activeClient: String = "android",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun languageMode(): LanguageMode = LanguageMode.fromRaw(preferredLanguage)
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Chat",
    val moduleId: String = "personal_assistant",
    val languageMode: String = LanguageMode.AUTO.name,
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedLanguageMode(): LanguageMode = LanguageMode.fromRaw(languageMode)
}

enum class MessageRole {
    USER,
    MODEL;

    companion object {
        fun fromRaw(raw: String?): MessageRole =
            entries.firstOrNull { it.name == raw } ?: USER
    }
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = MessageRole.USER.name,
    val content: String = "",
    val modelName: String? = null,
    val languageHint: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    fun resolvedRole(): MessageRole = MessageRole.fromRaw(role)
}

enum class KnowledgeCategory(val label: String) {
    GENERAL("General"),
    FOREX("Forex"),
    CYBERSECURITY("Cybersecurity"),
    RADIOLOGY("Radiology"),
    RESEARCH("Research"),
    VISION("Vision");

    companion object {
        fun fromRaw(raw: String?): KnowledgeCategory =
            entries.firstOrNull { it.name == raw } ?: GENERAL
    }
}

enum class KnowledgeLanguage(val label: String) {
    EN("English"),
    SW("Kiswahili"),
    BILINGUAL("EN / SW");

    companion object {
        fun fromRaw(raw: String?): KnowledgeLanguage =
            entries.firstOrNull { it.name == raw } ?: EN
    }
}

@Keep
@IgnoreExtraProperties
data class KnowledgeEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = KnowledgeCategory.GENERAL.name,
    val language: String = KnowledgeLanguage.EN.name,
    val tags: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedCategory(): KnowledgeCategory = KnowledgeCategory.fromRaw(category)
    fun resolvedLanguage(): KnowledgeLanguage = KnowledgeLanguage.fromRaw(language)
}

enum class TaskPriority(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High");

    companion object {
        fun fromRaw(raw: String?): TaskPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

@Keep
@IgnoreExtraProperties
data class TaskItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val notes: String = "",
    val completed: Boolean = false,
    val priority: String = TaskPriority.MEDIUM.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedPriority(): TaskPriority = TaskPriority.fromRaw(priority)
}
