package com.example.domain.model

enum class LanguageMode(val label: String, val shortLabel: String, val instruction: String) {
    AUTO(
        label = "Auto (match user)",
        shortLabel = "AUTO",
        instruction = "Always respond in the exact language the user writes in (English, Kiswahili, or natural code-switched English/Kiswahili if the user mixes them)."
    ),
    EN(
        label = "English",
        shortLabel = "EN",
        instruction = "Respond primarily in clear, professional English unless the user explicitly asks for Kiswahili."
    ),
    SW(
        label = "Kiswahili",
        shortLabel = "SW",
        instruction = "Jibu kwa Kiswahili fasaha na cha kitaalamu isipokuwa mtumiaji akiomba Kiingereza."
    ),
    BILINGUAL(
        label = "Bilingual (EN / SW)",
        shortLabel = "EN/SW",
        instruction = "You support both English and Kiswahili seamlessly. Match the user's primary language and naturally blend or summarize key terms in both languages when helpful."
    );

    companion object {
        fun fromRaw(raw: String?): LanguageMode =
            entries.firstOrNull { it.name == raw } ?: AUTO
    }
}
