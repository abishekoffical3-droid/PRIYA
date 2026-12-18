package com.example.ai

enum class ProviderType {
    GEMINI,
    OPENAI,
    DEEPSEEK,
    CLAUDE,
    GROQ,
    CUSTOM_REST,
    LOCAL_OFFLINE,
    CLAUDE_COMPATIBLE
}

data class AIProviderConfig(
    val id: String,
    val type: ProviderType,
    val name: String,
    val apiKey: String = "",
    val baseUrl: String = "",
    val model: String = "",
    val isEnabled: Boolean = true,
    val isPrimary: Boolean = false,
    val isFallback: Boolean = false,
    val lastPingLatencyMs: Long = -1,
    val statusMessage: String = "Ready"
)

enum class PersonalityMode {
    FRIENDLY,
    PROFESSIONAL,
    FOCUSED,
    CREATIVE,
    MINIMAL,
    CUSTOM
}

data class PersonalityConfig(
    val mode: PersonalityMode = PersonalityMode.FRIENDLY,
    val responseLength: String = "Balanced", // Concise, Balanced, Detailed
    val formality: String = "Respectful", // Casual, Respectful, Strictly Formal
    val humor: Int = 3, // 1..5
    val emojiUsage: Boolean = true,
    val preferredLanguage: String = "English" // English, Nepali, Hindi, Auto
)

data class AIResponse(
    val text: String,
    val providerUsed: String,
    val latencyMs: Long,
    val isFallback: Boolean = false,
    val error: String? = null
)
