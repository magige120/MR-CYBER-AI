package com.example.domain.model

/**
 * Shared backend/client contracts so future Android tablet, Windows desktop,
 * and web browser clients can share the exact same Firestore paths, schema,
 * and module identifiers as Phase 1 Android.
 */
object BackendContracts {
    const val SCHEMA_VERSION = 1
    const val CLIENT_PLATFORM_ANDROID = "android"
    const val CLIENT_PLATFORM_TABLET = "android_tablet"
    const val CLIENT_PLATFORM_WINDOWS = "windows"
    const val CLIENT_PLATFORM_WEB = "web"

    // Firestore collection paths (identical across all clients and firestore.rules)
    fun userProfilePath(uid: String) = "users/$uid"
    fun conversationsPath(uid: String) = "users/$uid/conversations"
    fun messagesPath(uid: String, conversationId: String) = "users/$uid/conversations/$conversationId/messages"
    fun knowledgePath(uid: String) = "users/$uid/knowledge"
    fun tasksPath(uid: String) = "users/$uid/tasks"

    // Input validation bounds matching firestore.rules 1:1
    const val MAX_TITLE_LENGTH = 120
    const val MAX_TASK_TITLE_LENGTH = 140
    const val MAX_TASK_NOTES_LENGTH = 2000
    const val MAX_MESSAGE_LENGTH = 16000
    const val MAX_PREVIEW_LENGTH = 240
    const val MAX_KNOWLEDGE_CONTENT_LENGTH = 12000
    const val MAX_KNOWLEDGE_TAGS = 8
    const val MAX_TAG_LENGTH = 32
    const val MAX_DISPLAY_NAME_LENGTH = 80
}

/**
 * Modular extension point for future specialist AI agents.
 * Only PersonalAssistant is active via core Gemini chat in Phase 1.
 */
interface SpecialistAgentContract {
    val moduleId: String
    val status: ModuleStatus
    val schemaVersion: Int
}

enum class ModuleStatus(val badgeText: String) {
    ACTIVE("ACTIVE"),
    PLANNED("PLANNED"),
    COMING_SOON("COMING SOON"),
}

data class SpecialistModule(
    val id: String,
    val name: String,
    val shortSummary: String,
    val detailedPlan: String,
    val status: ModuleStatus,
    val targetPhase: String,
    val futureCapabilities: List<String>,
)

object SpecialistModuleRegistry {
    const val PERSONAL_ASSISTANT_ID = "personal_assistant"

    val modules: List<SpecialistModule> = listOf(
        SpecialistModule(
            id = PERSONAL_ASSISTANT_ID,
            name = "Personal Assistant",
            shortSummary = "Live Gemini conversation engine supporting English, Kiswahili, and mixed-language threads.",
            detailedPlan = "Connected to Firebase AI Logic with multi-turn context, streaming replies, and automatic cloud sync under your signed-in Google account.",
            status = ModuleStatus.ACTIVE,
            targetPhase = "Phase 1 (Active)",
            futureCapabilities = listOf(
                "Cross-device session continuity (tablet, Windows, web)",
                "Optional Knowledge Library grounding (RAG)",
                "Explicit voice input and spoken replies (opt-in)",
            ),
        ),
        SpecialistModule(
            id = "forex_intelligence",
            name = "Forex Intelligence",
            shortSummary = "Dedicated currency pair analysis, macroeconomic calendars, and disciplined risk-note workflows.",
            detailedPlan = "Not yet implemented in Phase 1. Planned as a modular agent backed by verified market data APIs and structured risk journals — no live market feeds or signals are simulated here.",
            status = ModuleStatus.PLANNED,
            targetPhase = "Phase 2",
            futureCapabilities = listOf(
                "Live FX quote provider integration",
                "Structured trade journal linked to Knowledge Library",
                "Risk/reward checklist helper (informational only)",
            ),
        ),
        SpecialistModule(
            id = "cybersecurity",
            name = "Cybersecurity",
            shortSummary = "Defensive security checklists, log triage guidance, and vulnerability research workspace.",
            detailedPlan = "Not yet implemented in Phase 1. Planned as a defensive-only specialist module with structured incident notes, CVE lookup integration, and local artifact review.",
            status = ModuleStatus.PLANNED,
            targetPhase = "Phase 2",
            futureCapabilities = listOf(
                "CVE / advisory feed lookups",
                "Hardening checklists and security log summaries",
                "Defensive posture documentation templates",
            ),
        ),
        SpecialistModule(
            id = "radiology",
            name = "Radiology",
            shortSummary = "Academic imaging study notes, terminology glossaries, and structured educational case templates.",
            detailedPlan = "Not yet implemented in Phase 1. Planned purely for education and research organization — never as a diagnostic or clinical decision replacement.",
            status = ModuleStatus.COMING_SOON,
            targetPhase = "Phase 3",
            futureCapabilities = listOf(
                "Structured reporting study templates",
                "English/Kiswahili medical glossary references",
                "De-identified educational case organization",
            ),
        ),
        SpecialistModule(
            id = "academic_research",
            name = "Academic Research",
            shortSummary = "Literature synthesis, citation tracking, and structured thesis or paper outlines.",
            detailedPlan = "Not yet implemented in Phase 1. Planned to connect with PDF ingestion, citation metadata, and Knowledge Library semantic indexing.",
            status = ModuleStatus.PLANNED,
            targetPhase = "Phase 2",
            futureCapabilities = listOf(
                "Document ingestion & citation extraction",
                "Structured literature review matrices",
                "Bilingual abstract drafting support",
            ),
        ),
        SpecialistModule(
            id = "vision_intelligence",
            name = "Vision Intelligence",
            shortSummary = "Opt-in multimodal image analysis using the zero-permission Android Photo Picker or camera.",
            detailedPlan = "Not yet implemented in Phase 1. Planned as an explicit user-triggered multimodal pipeline — no always-on camera, screen capture, or background overlays.",
            status = ModuleStatus.COMING_SOON,
            targetPhase = "Phase 3",
            futureCapabilities = listOf(
                "Photo Picker & explicit camera snapshot analysis",
                "Diagram and document text explanation",
                "Chart/screenshot visual Q&A inside chat",
            ),
        ),
    )

    fun byId(id: String): SpecialistModule =
        modules.firstOrNull { it.id == id } ?: modules.first()
}

data class RoadmapBoundary(
    val title: String,
    val status: String,
    val description: String,
)

object FuturePhaseBoundaries {
    val items: List<RoadmapBoundary> = listOf(
        RoadmapBoundary(
            title = "Wake-word & always-on listening",
            status = "NOT IMPLEMENTED",
            description = "No microphone access or background audio capture is requested in Phase 1.",
        ),
        RoadmapBoundary(
            title = "Floating overlays & accessibility control",
            status = "NOT IMPLEMENTED",
            description = "No SYSTEM_ALERT_WINDOW, AccessibilityService, or screen automation is included.",
        ),
        RoadmapBoundary(
            title = "Notification monitoring & background agents",
            status = "NOT IMPLEMENTED",
            description = "No NotificationListenerService or autonomous background workers run on device.",
        ),
        RoadmapBoundary(
            title = "Windows desktop & web browser clients",
            status = "PLANNED",
            description = "Backend Firestore paths and provider interfaces are prepared for future clients, but only Android ships in Phase 1.",
        ),
        RoadmapBoundary(
            title = "End-to-end encryption (E2EE)",
            status = "NOT IMPLEMENTED",
            description = "Data uses standard Google Cloud TLS in transit and encryption at rest, isolated per UID — not client-managed E2EE.",
        ),
    )
}
