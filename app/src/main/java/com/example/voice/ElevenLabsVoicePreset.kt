package com.example.voice

/**
 * Curated ultra-realistic female voice presets for ElevenLabs AI and Google Natural TTS.
 */
data class RealisticVoiceProfile(
    val id: String,
    val name: String,
    val description: String,
    val voiceId: String,
    val sampleTextHindi: String,
    val sampleTextNepali: String = "",
    val recommendedPitch: Float = 1.10f,
    val recommendedRate: Float = 0.98f
)

object VoicePresetsRepository {

    val femalePresets = listOf(
        RealisticVoiceProfile(
            id = "bella_sweet",
            name = "🌸 Bella (Sweet & Friendly Girl)",
            description = "Sweet, warm and natural female voice (Young & Friendly)",
            voiceId = "EXAVITQu4vr4xnSDxMaL",
            sampleTextHindi = "नमस्ते Boss! मैं प्रिया हूँ, बताइए मैं आपकी क्या मदद कर सकती हूँ?",
            sampleTextNepali = "नमस्ते Boss! म प्रिया, हजुरको लागि म के गर्न सक्छु भन्नुहोस् न?",
            recommendedPitch = 1.15f,
            recommendedRate = 0.98f
        ),
        RealisticVoiceProfile(
            id = "rachel_warm",
            name = "💖 Rachel (Warm & Calm Female)",
            description = "Calm, intimate, high-clarity voice (Warm AI Companion)",
            voiceId = "21m00Tcm4TlvDq8ikWAM",
            sampleTextHindi = "हेलो Boss! आपकी पर्सनल असिस्टेंट प्रिया, आपकी सेवा में हमेशा तैयार हूँ।",
            sampleTextNepali = "शुभदिन Boss! म हजुरको व्यक्तिगत सहायक प्रिया, हजुरको सेवामा हाजिर छु।",
            recommendedPitch = 1.08f,
            recommendedRate = 0.96f
        ),
        RealisticVoiceProfile(
            id = "freya_lively",
            name = "✨ Freya (Lively & Expressive)",
            description = "Energetic, clear and quick response companion",
            voiceId = "jsCqWAovK2LkecY7zXl4",
            sampleTextHindi = "हेलो Boss! नए काम के लिए मैं पूरी तरह तैयार हूँ, बताइए क्या करना है?",
            sampleTextNepali = "हेल्लो Boss! नयाँ कार्यको लागि म पूर्ण तयार छु, सुरु गरौँ?",
            recommendedPitch = 1.12f,
            recommendedRate = 1.02f
        ),
        RealisticVoiceProfile(
            id = "ananya_desi",
            name = "🌺 Ananya (South Asian Natural Accent)",
            description = "Natural Hindi and multilingual South Asian clear accent",
            voiceId = "9BWtsMINqrJLrRacOk9x",
            sampleTextHindi = "हाँ Boss, बोलिए! मैं आपकी बात सुन रही हूँ, आज क्या टास्क पूरा करना है?",
            sampleTextNepali = "हजुर भन्नुहोस्, म सुन्दै छु। आज के-के काम गर्ने त?",
            recommendedPitch = 1.14f,
            recommendedRate = 0.97f
        )
    )
}
