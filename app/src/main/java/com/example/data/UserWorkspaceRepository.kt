package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.model.BackendContracts
import com.example.domain.model.ChatMessage
import com.example.domain.model.Conversation
import com.example.domain.model.KnowledgeCategory
import com.example.domain.model.KnowledgeEntry
import com.example.domain.model.KnowledgeLanguage
import com.example.domain.model.LanguageMode
import com.example.domain.model.MessageRole
import com.example.domain.model.SpecialistModuleRegistry
import com.example.domain.model.TaskItem
import com.example.domain.model.TaskPriority
import com.example.domain.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class UserWorkspaceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireOwnerUid(expectedUserId: String): String {
        val current = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access cloud data.")
        check(current == expectedUserId) { "Active account changed; refusing cross-user operation." }
        return current
    }

    private fun conversationsCol(uid: String) =
        db.collection("users").document(uid).collection("conversations")

    private fun messagesCol(uid: String, conversationId: String) =
        conversationsCol(uid).document(conversationId).collection("messages")

    private fun knowledgeCol(uid: String) =
        db.collection("users").document(uid).collection("knowledge")

    private fun tasksCol(uid: String) =
        db.collection("users").document(uid).collection("tasks")

    // --- Profile ---

    suspend fun ensureUserProfile(
        userId: String,
        displayName: String,
        preferredLanguage: LanguageMode,
    ): Result<Unit> {
        val path = BackendContracts.userProfilePath(userId)
        return try {
            val uid = requireOwnerUid(userId)
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            val safeName = displayName.trim().ifEmpty { "MR CYBER User" }
                .take(BackendContracts.MAX_DISPLAY_NAME_LENGTH)
            if (!snapshot.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "preferredLanguage" to preferredLanguage.name,
                    "activeClient" to BackendContracts.CLIENT_PLATFORM_ANDROID,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "activeClient" to BackendContracts.CLIENT_PLATFORM_ANDROID,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePreferredLanguage(userId: String, mode: LanguageMode): Result<Unit> {
        val path = BackendContracts.userProfilePath(userId)
        return try {
            val uid = requireOwnerUid(userId)
            db.collection("users").document(uid).update(
                mapOf(
                    "preferredLanguage" to mode.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireOwnerUid(userId)
        val path = BackendContracts.userProfilePath(uid)
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    // --- Conversations ---

    fun observeConversations(userId: String): Flow<List<Conversation>> = flow {
        val uid = requireOwnerUid(userId)
        val path = BackendContracts.conversationsPath(uid)
        emitAll(
            conversationsCol(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createConversation(
        userId: String,
        title: String = "New Chat",
        languageMode: LanguageMode = LanguageMode.AUTO,
        moduleId: String = SpecialistModuleRegistry.PERSONAL_ASSISTANT_ID,
    ): Result<String> {
        var path = BackendContracts.conversationsPath(userId)
        return try {
            val uid = requireOwnerUid(userId)
            val docRef = conversationsCol(uid).document()
            path = docRef.path
            val safeTitle = title.trim().ifEmpty { "New Chat" }
                .take(BackendContracts.MAX_TITLE_LENGTH)
            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "moduleId" to moduleId.take(40),
                "languageMode" to languageMode.name,
                "lastMessagePreview" to "",
                "messageCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun renameConversation(
        userId: String,
        conversationId: String,
        newTitle: String,
    ): Result<Unit> {
        val path = "${BackendContracts.conversationsPath(userId)}/$conversationId"
        return try {
            val uid = requireOwnerUid(userId)
            val safeTitle = newTitle.trim()
            require(safeTitle.isNotEmpty()) { "Title cannot be empty." }
            conversationsCol(uid).document(conversationId).update(
                mapOf(
                    "title" to safeTitle.take(BackendContracts.MAX_TITLE_LENGTH),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateConversationLanguage(
        userId: String,
        conversationId: String,
        mode: LanguageMode,
    ): Result<Unit> {
        val path = "${BackendContracts.conversationsPath(userId)}/$conversationId"
        return try {
            val uid = requireOwnerUid(userId)
            conversationsCol(uid).document(conversationId).update(
                mapOf(
                    "languageMode" to mode.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(userId: String, conversationId: String): Result<Unit> {
        val path = "${BackendContracts.conversationsPath(userId)}/$conversationId"
        return try {
            val uid = requireOwnerUid(userId)
            val msgDocs = messagesCol(uid, conversationId).get().await().documents
            // Delete messages in safe chunks (Firestore batch max is 500 ops)
            msgDocs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            conversationsCol(uid).document(conversationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Messages ---

    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireOwnerUid(userId)
        val path = BackendContracts.messagesPath(uid, conversationId)
        emitAll(
            messagesCol(uid, conversationId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun appendMessage(
        userId: String,
        conversationId: String,
        role: MessageRole,
        content: String,
        modelName: String? = null,
        languageHint: String? = null,
        autoTitleIfDefault: String? = null,
    ): Result<String> {
        var path = BackendContracts.messagesPath(userId, conversationId)
        return try {
            val uid = requireOwnerUid(userId)
            val safeContent = content.trim().take(BackendContracts.MAX_MESSAGE_LENGTH)
            require(safeContent.isNotEmpty()) { "Message content cannot be empty." }

            val msgRef = messagesCol(uid, conversationId).document()
            path = msgRef.path
            val msgPayload = buildMap<String, Any> {
                put("userId", uid)
                put("conversationId", conversationId)
                put("role", role.name)
                put("content", safeContent)
                if (!modelName.isNullOrBlank()) {
                    put("modelName", modelName.take(64))
                }
                if (!languageHint.isNullOrBlank()) {
                    put("languageHint", languageHint.take(20))
                }
                put("createdAt", FieldValue.serverTimestamp())
            }
            msgRef.set(msgPayload).await()

            val preview = safeContent.replace(Regex("\\s+"), " ")
                .take(BackendContracts.MAX_PREVIEW_LENGTH)
            val convUpdates = buildMap<String, Any> {
                put("lastMessagePreview", preview)
                put("messageCount", FieldValue.increment(1L))
                put("updatedAt", FieldValue.serverTimestamp())
                if (!autoTitleIfDefault.isNullOrBlank()) {
                    put("title", autoTitleIfDefault.trim().take(BackendContracts.MAX_TITLE_LENGTH))
                }
            }
            conversationsCol(uid).document(conversationId).update(convUpdates).await()
            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Knowledge Library ---

    fun observeKnowledge(userId: String): Flow<List<KnowledgeEntry>> = flow {
        val uid = requireOwnerUid(userId)
        val path = BackendContracts.knowledgePath(uid)
        emitAll(
            knowledgeCol(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(KnowledgeEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveKnowledgeEntry(
        userId: String,
        entryId: String?,
        title: String,
        content: String,
        category: KnowledgeCategory,
        language: KnowledgeLanguage,
        tags: List<String>,
    ): Result<Unit> {
        var path = BackendContracts.knowledgePath(userId)
        return try {
            val uid = requireOwnerUid(userId)
            val safeTitle = title.trim().take(BackendContracts.MAX_TITLE_LENGTH)
            val safeContent = content.trim().take(BackendContracts.MAX_KNOWLEDGE_CONTENT_LENGTH)
            require(safeTitle.isNotEmpty()) { "Title cannot be empty." }
            require(safeContent.isNotEmpty()) { "Content cannot be empty." }
            val safeTags = tags.map { it.trim().take(BackendContracts.MAX_TAG_LENGTH) }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(BackendContracts.MAX_KNOWLEDGE_TAGS)

            if (entryId.isNullOrBlank()) {
                val docRef = knowledgeCol(uid).document()
                path = docRef.path
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to safeTitle,
                        "content" to safeContent,
                        "category" to category.name,
                        "language" to language.name,
                        "tags" to safeTags,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val docRef = knowledgeCol(uid).document(entryId)
                path = docRef.path
                docRef.update(
                    mapOf(
                        "title" to safeTitle,
                        "content" to safeContent,
                        "category" to category.name,
                        "language" to language.name,
                        "tags" to safeTags,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (entryId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteKnowledgeEntry(userId: String, entryId: String): Result<Unit> {
        val path = "${BackendContracts.knowledgePath(userId)}/$entryId"
        return try {
            val uid = requireOwnerUid(userId)
            knowledgeCol(uid).document(entryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Tasks ---

    fun observeTasks(userId: String): Flow<List<TaskItem>> = flow {
        val uid = requireOwnerUid(userId)
        val path = BackendContracts.tasksPath(uid)
        emitAll(
            tasksCol(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TaskItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveTask(
        userId: String,
        taskId: String?,
        title: String,
        notes: String,
        completed: Boolean,
        priority: TaskPriority,
    ): Result<Unit> {
        var path = BackendContracts.tasksPath(userId)
        return try {
            val uid = requireOwnerUid(userId)
            val safeTitle = title.trim().take(BackendContracts.MAX_TASK_TITLE_LENGTH)
            val safeNotes = notes.trim().take(BackendContracts.MAX_TASK_NOTES_LENGTH)
            require(safeTitle.isNotEmpty()) { "Task title cannot be empty." }

            if (taskId.isNullOrBlank()) {
                val docRef = tasksCol(uid).document()
                path = docRef.path
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to safeTitle,
                        "notes" to safeNotes,
                        "completed" to completed,
                        "priority" to priority.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val docRef = tasksCol(uid).document(taskId)
                path = docRef.path
                docRef.update(
                    mapOf(
                        "title" to safeTitle,
                        "notes" to safeNotes,
                        "completed" to completed,
                        "priority" to priority.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (taskId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskCompleted(
        userId: String,
        taskId: String,
        completed: Boolean,
    ): Result<Unit> {
        val path = "${BackendContracts.tasksPath(userId)}/$taskId"
        return try {
            val uid = requireOwnerUid(userId)
            tasksCol(uid).document(taskId).update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(userId: String, taskId: String): Result<Unit> {
        val path = "${BackendContracts.tasksPath(userId)}/$taskId"
        return try {
            val uid = requireOwnerUid(userId)
            tasksCol(uid).document(taskId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
