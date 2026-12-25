package com.example

import com.example.domain.model.BackendContracts
import com.example.domain.model.KnowledgeCategory
import com.example.domain.model.KnowledgeLanguage
import com.example.domain.model.LanguageMode
import com.example.domain.model.MessageRole
import com.example.domain.model.ModuleStatus
import com.example.domain.model.SpecialistModuleRegistry
import com.example.domain.model.TaskPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainContractsTest {

    @Test
    fun onlyPersonalAssistantModuleIsActiveInPhaseOne() {
        val active = SpecialistModuleRegistry.modules.filter { it.status == ModuleStatus.ACTIVE }
        assertEquals(1, active.size)
        assertEquals(SpecialistModuleRegistry.PERSONAL_ASSISTANT_ID, active.first().id)

        val expectedIds = setOf(
            "personal_assistant",
            "forex_intelligence",
            "cybersecurity",
            "radiology",
            "academic_research",
            "vision_intelligence",
        )
        assertEquals(expectedIds, SpecialistModuleRegistry.modules.map { it.id }.toSet())
    }

    @Test
    fun backendContractPathsStayUserScoped() {
        val uid = "user_abc_123"
        val convId = "conv_xyz"
        assertEquals("users/$uid", BackendContracts.userProfilePath(uid))
        assertEquals("users/$uid/conversations", BackendContracts.conversationsPath(uid))
        assertEquals("users/$uid/conversations/$convId/messages", BackendContracts.messagesPath(uid, convId))
        assertEquals("users/$uid/knowledge", BackendContracts.knowledgePath(uid))
        assertEquals("users/$uid/tasks", BackendContracts.tasksPath(uid))
    }

    @Test
    fun safeEnumDeserializationHandlesUnknownValues() {
        assertEquals(LanguageMode.AUTO, LanguageMode.fromRaw("UNKNOWN_LANG"))
        assertEquals(LanguageMode.SW, LanguageMode.fromRaw("SW"))
        assertEquals(MessageRole.USER, MessageRole.fromRaw("INVALID"))
        assertEquals(KnowledgeCategory.GENERAL, KnowledgeCategory.fromRaw(null))
        assertEquals(KnowledgeLanguage.EN, KnowledgeLanguage.fromRaw("FR"))
        assertEquals(TaskPriority.MEDIUM, TaskPriority.fromRaw("URGENT"))
        assertTrue(LanguageMode.SW.instruction.contains("Kiswahili"))
    }
}
