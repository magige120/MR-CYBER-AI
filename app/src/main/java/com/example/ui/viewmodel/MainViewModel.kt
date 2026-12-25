package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiModelMetadata
import com.example.ai.AiProvider
import com.example.ai.AiStreamChunk
import com.example.core.NetworkMonitor
import com.example.core.UiState
import com.example.core.userFriendlyFirestoreMessage
import com.example.data.PreferencesRepository
import com.example.data.UserWorkspaceRepository
import com.example.domain.model.ChatMessage
import com.example.domain.model.Conversation
import com.example.domain.model.KnowledgeCategory
import com.example.domain.model.KnowledgeEntry
import com.example.domain.model.KnowledgeLanguage
import com.example.domain.model.LanguageMode
import com.example.domain.model.MessageRole
import com.example.domain.model.TaskItem
import com.example.domain.model.TaskPriority
import com.example.domain.model.UserProfile
import com.example.ui.theme.ThemeMode
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "MainViewModel"
private const val STOP_TIMEOUT_MS = 5_000L

sealed interface GenerationState {
    data object Idle : GenerationState
    data object WaitingForFirstToken : GenerationState
    data class Streaming(val partialText: String, val modelUsed: String) : GenerationState
    data class Error(val message: String, val failedPrompt: String) : GenerationState
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val currentUserId: String,
    private val currentUserDisplayName: String,
    private val repository: UserWorkspaceRepository,
    private val aiProvider: AiProvider,
    private val preferencesRepository: PreferencesRepository,
    private val networkMonitor: NetworkMonitor,
) : ViewModel() {

    val aiMetadata: AiModelMetadata = aiProvider.metadata

    private val _selectedConversationId = MutableStateFlow<String?>(null)
    val selectedConversationId: StateFlow<String?> = _selectedConversationId.asStateFlow()

    private val _generationState = MutableStateFlow<GenerationState>(GenerationState.Idle)
    val generationState: StateFlow<GenerationState> = _generationState.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private var activeGenerationJob: Job? = null

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = networkMonitor.isCurrentlyOnline(),
        )

    val themeMode: StateFlow<ThemeMode> = preferencesRepository.themeMode
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = ThemeMode.DARK,
        )

    val defaultLanguageMode: StateFlow<LanguageMode> = preferencesRepository.defaultLanguageMode
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = LanguageMode.AUTO,
        )

    val userProfile: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error(userFriendlyFirestoreMessage(error, "Unable to load profile.")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    val conversations: StateFlow<UiState<List<Conversation>>> = repository.observeConversations(currentUserId)
        .map<List<Conversation>, UiState<List<Conversation>>> { list ->
            val currentSelected = _selectedConversationId.value
            if (currentSelected != null && list.none { it.id == currentSelected }) {
                _selectedConversationId.value = list.firstOrNull()?.id
            } else if (currentSelected == null && list.isNotEmpty()) {
                _selectedConversationId.value = list.first().id
            }
            UiState.Success(list)
        }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing conversations", fsError ?: error)
            emit(UiState.Error(userFriendlyFirestoreMessage(error, "Failed to load conversations.")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    val messages: StateFlow<UiState<List<ChatMessage>>> = _selectedConversationId
        .flatMapLatest { convId ->
            if (convId.isNullOrBlank()) {
                flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(currentUserId, convId)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (fsError == null && error is CancellationException) throw error
                        Log.w(TAG, "Error observing messages", fsError ?: error)
                        emit(UiState.Error(userFriendlyFirestoreMessage(error, "Failed to load messages.")))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Success(emptyList()),
        )

    val knowledgeEntries: StateFlow<UiState<List<KnowledgeEntry>>> = repository.observeKnowledge(currentUserId)
        .map<List<KnowledgeEntry>, UiState<List<KnowledgeEntry>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing knowledge", fsError ?: error)
            emit(UiState.Error(userFriendlyFirestoreMessage(error, "Failed to load library.")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    val tasks: StateFlow<UiState<List<TaskItem>>> = repository.observeTasks(currentUserId)
        .map<List<TaskItem>, UiState<List<TaskItem>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing tasks", fsError ?: error)
            emit(UiState.Error(userFriendlyFirestoreMessage(error, "Failed to load tasks.")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    init {
        viewModelScope.launch {
            val lang = preferencesRepository.defaultLanguageMode.first()
            repository.ensureUserProfile(currentUserId, currentUserDisplayName, lang)
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun selectConversation(conversationId: String) {
        if (_selectedConversationId.value != conversationId) {
            stopGeneration()
            _selectedConversationId.value = conversationId
            _generationState.value = GenerationState.Idle
        }
    }

    fun createNewConversation() {
        viewModelScope.launch {
            stopGeneration()
            _generationState.value = GenerationState.Idle
            val lang = defaultLanguageMode.value
            val result = repository.createConversation(
                userId = currentUserId,
                title = "New Chat",
                languageMode = lang,
            )
            result.onSuccess { newId ->
                _selectedConversationId.value = newId
            }.onFailure { err ->
                _feedbackMessage.value = userFriendlyFirestoreMessage(err, "Could not create conversation.")
            }
        }
    }

    fun renameConversation(conversationId: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameConversation(currentUserId, conversationId, newTitle)
                .onFailure { err ->
                    _feedbackMessage.value = userFriendlyFirestoreMessage(err, "Could not rename conversation.")
                }
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            if (_selectedConversationId.value == conversationId) {
                stopGeneration()
                _generationState.value = GenerationState.Idle
            }
            repository.deleteConversation(currentUserId, conversationId)
                .onFailure { err ->
                    _feedbackMessage.value = userFriendlyFirestoreMessage(err, "Could not delete conversation.")
                }
        }
    }

    fun setConversationLanguage(mode: LanguageMode) {
        val convId = _selectedConversationId.value
        viewModelScope.launch {
            preferencesRepository.setDefaultLanguageMode(mode)
            repository.updatePreferredLanguage(currentUserId, mode)
            if (!convId.isNullOrBlank()) {
                repository.updateConversationLanguage(currentUserId, convId, mode)
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        if (_generationState.value is GenerationState.WaitingForFirstToken ||
            _generationState.value is GenerationState.Streaming
        ) {
            _generationState.value = GenerationState.Idle
        }
    }

    fun sendMessage(rawPrompt: String, isRetry: Boolean = false) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty()) return
        if (!networkMonitor.isCurrentlyOnline()) {
            _generationState.value = GenerationState.Error(
                message = "You appear to be offline. Connect to the internet to chat with Gemini.",
                failedPrompt = prompt,
            )
            return
        }

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            _generationState.value = GenerationState.WaitingForFirstToken

            try {
                // Ensure active conversation exists
                val currentConvList = (conversations.value as? UiState.Success)?.data.orEmpty()
                val existingConvId = _selectedConversationId.value
                val targetConvId = if (existingConvId.isNullOrBlank()) {
                    val created = repository.createConversation(
                        userId = currentUserId,
                        title = buildAutoTitle(prompt),
                        languageMode = defaultLanguageMode.value,
                    )
                    created.getOrElse { err ->
                        _generationState.value = GenerationState.Error(
                            message = userFriendlyFirestoreMessage(err, "Could not start conversation."),
                            failedPrompt = prompt,
                        )
                        return@launch
                    }.also { newId -> _selectedConversationId.value = newId }
                } else {
                    existingConvId
                }

                val conversation = currentConvList.firstOrNull { it.id == targetConvId }
                val languageMode = conversation?.resolvedLanguageMode() ?: defaultLanguageMode.value
                val currentMessages = (messages.value as? UiState.Success)?.data.orEmpty()
                val historySnapshot = currentMessages.filter {
                    !(isRetry && it.resolvedRole() == MessageRole.USER && it.content == prompt && it == currentMessages.lastOrNull())
                }

                if (!isRetry) {
                    val shouldAutoTitle = conversation != null &&
                        (conversation.title == "New Chat" || conversation.messageCount == 0L)
                    repository.appendMessage(
                        userId = currentUserId,
                        conversationId = targetConvId,
                        role = MessageRole.USER,
                        content = prompt,
                        autoTitleIfDefault = if (shouldAutoTitle) buildAutoTitle(prompt) else null,
                    ).onFailure { err ->
                        _feedbackMessage.value = userFriendlyFirestoreMessage(err, "Message could not be saved to cloud.")
                    }
                }

                var finalReply = ""
                var modelUsed = aiMetadata.primaryModel

                aiProvider.streamChatReply(
                    history = historySnapshot,
                    userPrompt = prompt,
                    languageMode = languageMode,
                    moduleId = conversation?.moduleId ?: "personal_assistant",
                ).collect { chunk ->
                    when (chunk) {
                        is AiStreamChunk.Delta -> {
                            modelUsed = chunk.modelUsed
                            _generationState.value = GenerationState.Streaming(chunk.accumulatedText, chunk.modelUsed)
                        }
                        is AiStreamChunk.Completed -> {
                            modelUsed = chunk.modelUsed
                            finalReply = chunk.fullText
                        }
                    }
                }

                if (finalReply.isBlank()) {
                    _generationState.value = GenerationState.Error(
                        message = "The AI service returned an empty response. Please retry.",
                        failedPrompt = prompt,
                    )
                    return@launch
                }

                repository.appendMessage(
                    userId = currentUserId,
                    conversationId = targetConvId,
                    role = MessageRole.MODEL,
                    content = finalReply,
                    modelName = modelUsed,
                    languageHint = languageMode.name,
                ).onFailure { err ->
                    _feedbackMessage.value = userFriendlyFirestoreMessage(err, "Reply received, but failed to sync to cloud.")
                }

                _generationState.value = GenerationState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini streaming timed out", e)
                _generationState.value = GenerationState.Error(
                    message = "Response timed out. Check your connection and retry.",
                    failedPrompt = prompt,
                )
            } catch (e: CancellationException) {
                _generationState.value = GenerationState.Idle
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini request failed", e)
                _generationState.value = GenerationState.Error(
                    message = e.localizedMessage ?: "AI service request failed.",
                    failedPrompt = prompt,
                )
            }
        }
    }

    fun dismissGenerationError() {
        if (_generationState.value is GenerationState.Error) {
            _generationState.value = GenerationState.Idle
        }
    }

    // --- Knowledge Library ---

    fun saveKnowledgeEntry(
        entryId: String?,
        title: String,
        content: String,
        category: KnowledgeCategory,
        language: KnowledgeLanguage,
        tagsRaw: String,
    ) {
        val parsedTags = tagsRaw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        viewModelScope.launch {
            repository.saveKnowledgeEntry(
                userId = currentUserId,
                entryId = entryId,
                title = title,
                content = content,
                category = category,
                language = language,
                tags = parsedTags,
            ).onSuccess {
                _feedbackMessage.value = if (entryId == null) "Saved to Knowledge Library." else "Entry updated."
            }.onFailure { err ->
                _feedbackMessage.value = userFriendlyFirestoreMessage(err, "Could not save entry.")
            }
        }
    }

    fun deleteKnowledgeEntry(entryId: String) {
        viewModelScope.launch {
            repository.deleteKnowledgeEntry(currentUserId, entryId)
                .onFailure { err ->
                    _feedbackMessage.value = userFriendlyFirestoreMessage(err, "Could not delete entry.")
                }
        }
    }

    // --- Tasks ---

    fun saveTask(
        taskId: String?,
        title: String,
        notes: String,
        completed: Boolean,
        priority: TaskPriority,
    ) {
        viewModelScope.launch {
            repository.saveTask(
                userId = currentUserId,
                taskId = taskId,
                title = title,
                notes = notes,
                completed = completed,
                priority = priority,
            ).onSuccess {
                _feedbackMessage.value = if (taskId == null) "Task added." else "Task updated."
            }.onFailure { err ->
                _feedbackMessage.value = userFriendlyFirestoreMessage(err, "Could not save task.")
            }
        }
    }

    fun toggleTaskCompleted(task: TaskItem) {
        viewModelScope.launch {
            repository.toggleTaskCompleted(currentUserId, task.id, !task.completed)
                .onFailure { err ->
                    _feedbackMessage.value = userFriendlyFirestoreMessage(err, "Could not update task.")
                }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            repository.deleteTask(currentUserId, taskId)
                .onFailure { err ->
                    _feedbackMessage.value = userFriendlyFirestoreMessage(err, "Could not delete task.")
                }
        }
    }

    private fun buildAutoTitle(prompt: String): String {
        val cleaned = prompt.replace(Regex("\\s+"), " ").trim()
        return if (cleaned.length <= 44) cleaned else cleaned.take(41).trimEnd() + "…"
    }
}
