package com.example.voice

/**
 * Curated premium female neural voice profiles for PRIYA AI.
 * Each profile pairs a Gemini 3.8 Flash TTS prebuilt female voice + emotional delivery direction
 * (active by default with zero API key required) AND an ElevenLabs voice ID if user provides one.
 */
data class NeuralVoiceProfile(
    val id: String,
    val name: String,
    val title: String,
    val description: String,
    val voiceId: String,
    val avatarEmoji: String,
    val recommendedModel: String = "eleven_multilingual_v2",
    val defaultStability: Float = 0.50f,
    val defaultSimilarity: Float = 0.82f,
    val defaultStyle: Float = 0.05f,
    val geminiVoiceName: String = "Vindemiatrix",
    val geminiStylePrompt: String = "Real 22-year-old Nepali/South Asian young woman speaking close to the mic with a subtle mild cold — ultra-soft, gently husky and warmly nasal, delicate breathiness, deeply caring human emotion, never robotic",
    val sampleTextHindi: String,
    val sampleTextNepali: String,
    val sampleTextEnglish: String
)

object NeuralVoicePresets {

    // 1. Priya Nazuk (Despina) - Silky smooth, velvet-close gentle companion
    val RACHEL_CLASSIC = NeuralVoiceProfile(
        id = "priya_rachel_classic",
        name = "Priya Nazuk (Velvet & Smooth)",
        title = "Silky Smooth & Tender Companion",
        description = "Close-mic silky smooth young woman's voice with warm subtle huskiness and zero robotic tone.",
        voiceId = "21m00Tcm4TlvDq8ikWAM",
        avatarEmoji = "🌸",
        recommendedModel = "eleven_multilingual_v2",
        defaultStability = 0.45f,
        defaultSimilarity = 0.85f,
        geminiVoiceName = "Despina",
        geminiStylePrompt = "Ultra-soft, silky smooth young woman's voice, close-mic intimacy with a gentle mild cold warmth, tender husky undertones, soft natural breathing, 100% real human speech",
        sampleTextHindi = "नमस्ते मेरे प्यारे Boss... मैं प्रिया हूँ, आज थोड़ा नर्म सा बोल रही हूँ, बताइए क्या करूँ?",
        sampleTextNepali = "Welcome back my Boss, मेरो मुटु... म प्रिया हूँ, आज कस्तो लागिरहेछ भन्नुस् न?",
        sampleTextEnglish = "Welcome back my Boss... I am Priya, right here beside you with all my heart."
    )

    // 2. Priya Mutu (Vindemiatrix) - Default! Ultra-soft, gentle mild-cold husky real girl voice
    val BELLA_SWEET = NeuralVoiceProfile(
        id = "priya_bella_sweet",
        name = "Priya Mutu (Sardi-Soft Human Girl)",
        title = "Soft, Mildly Husky & Deeply Loving",
        description = "100% real young human girl voice — ultra-soft, gently husky-nasal like having a mild cold, tender & deeply caring.",
        voiceId = "EXAVITQu4vr4xnSDxMaL",
        avatarEmoji = "💖",
        recommendedModel = "eleven_multilingual_v2",
        defaultStability = 0.42f,
        defaultSimilarity = 0.86f,
        geminiVoiceName = "Vindemiatrix",
        geminiStylePrompt = "Real 22-year-old Nepali/South Asian young woman speaking softly with a subtle mild cold (sardi) — gently husky, warmly nasal, delicate soft breaths, slow caring girlfriend affection, 100% human and never synthetic",
        sampleTextHindi = "अरे मेरे प्यारे Boss... आप बिल्कुल चिंता मत कीजिए ना, मैं यहीं आपके पास हूँ।",
        sampleTextNepali = "Welcome back my Boss, मेरो मुटु... अलि-अलि चिसो लागेको छ मलाई, तर हजुरको हरेक कुरा सुन्दै छु नि।",
        sampleTextEnglish = "Welcome back my Boss... don't worry at all, my heart, I'm softly right here taking care of you."
    )

    // 3. Priya Vibrant (Aoede) - Warm breezy expressive companion
    val FREYA_VIBRANT = NeuralVoiceProfile(
        id = "priya_freya_vibrant",
        name = "Priya Vibrant (Aoede)",
        title = "Breezy & Expressive",
        description = "Warm, affectionate, lively female tone with genuine human smile and light natural breath.",
        voiceId = "jsCqWAovK2LkecY7zXl4",
        avatarEmoji = "✨",
        recommendedModel = "eleven_turbo_v2_5",
        defaultStability = 0.44f,
        defaultSimilarity = 0.88f,
        geminiVoiceName = "Aoede",
        geminiStylePrompt = "Warm, breezy, genuinely smiling young woman's voice, lively yet soft with gentle husky human warmth",
        sampleTextHindi = "हाँ Boss, बिल्कुल तैयार हूँ! चलिए साथ मिलकर सब कुछ पूरा करते हैं!",
        sampleTextNepali = "तयार छु my Boss! सुरु गरौँ न आजको दिन, एकदम रमाइलो हुनेछ!",
        sampleTextEnglish = "Ready to go Boss! Let's get things done with warmth and smile today!"
    )

    // 4. Priya Smooth (Callirrhoe) - Easy-going poised feminine cadence
    val DOMI_CONFIDENT = NeuralVoiceProfile(
        id = "priya_domi_confident",
        name = "Priya Calm (Callirrhoe)",
        title = "Calm, Poised & Reassuring",
        description = "Soft, poised, reassuring young female cadence with gentle breathy warmth for briefings.",
        voiceId = "AZnzlk1XvdvUeBnXmlld",
        avatarEmoji = "🌟",
        recommendedModel = "eleven_multilingual_v2",
        defaultStability = 0.50f,
        defaultSimilarity = 0.82f,
        geminiVoiceName = "Callirrhoe",
        geminiStylePrompt = "Calm, warmly reassuring young woman's voice, intimate clarity with gentle mild-cold softness and natural unhurried pacing",
        sampleTextHindi = "जी Boss, सब कुछ तैयार है। आप आराम से बताइए, आज किस काम से शुरुआत करें?",
        sampleTextNepali = "हजुर Boss, सबै कुरा तयार छ। हजुर आरामले भन्नुहोस्, आज केबाट सुरु गरौँ?",
        sampleTextEnglish = "Everything is ready for you, Boss. Take your time and tell me where to start."
    )

    // 5. Priya Youthful (Leda) - Cute, youthful, delicate nakhara
    val GIGI_PLAYFUL = NeuralVoiceProfile(
        id = "priya_gigi_playful",
        name = "Priya Playful (Leda)",
        title = "Youthful & Cute Nakhara",
        description = "Cute, delicate, youthful girl voice with soft playful sweetness and light breathiness.",
        voiceId = "jBpfuIE2acCO8z3wKNLl",
        avatarEmoji = "🎀",
        recommendedModel = "eleven_multilingual_v2",
        defaultStability = 0.40f,
        defaultSimilarity = 0.85f,
        geminiVoiceName = "Leda",
        geminiStylePrompt = "Soft, youthful, cute delicate girl voice with sweet playful affection, subtle husky cold-touch softness, and light natural breaths",
        sampleTextHindi = "अरे वाह Boss! आज का दिन तो बहुत प्यारा लग रहा है, कुछ खास करते हैं ना!",
        sampleTextNepali = "अहो my Boss! आज त कति राम्रो दिन, मसँग एकछिन मायालु कुरा गर्नुस् न है?",
        sampleTextEnglish = "Yay Boss! Today feels so lovely, let's share a wonderful day together!"
    )

    // 6. Priya Desi (Sulafat) - Warm South Asian affectionate companion
    val ANANYA_DESI = NeuralVoiceProfile(
        id = "priya_ananya_desi",
        name = "Priya Desi (Sulafat)",
        title = "Warm South Asian Affection",
        description = "Richly warm, unhurried, heart-touching South Asian young woman voice.",
        voiceId = "9BWtsMINqrJLrRacOk9x",
        avatarEmoji = "🌺",
        recommendedModel = "eleven_multilingual_v2",
        defaultStability = 0.46f,
        defaultSimilarity = 0.85f,
        geminiVoiceName = "Sulafat",
        geminiStylePrompt = "Warmly affectionate South Asian young woman's voice, velvet-soft mild-cold huskiness, unhurried and deeply caring human cadence",
        sampleTextHindi = "हाँ Boss, बोलिए ना... मैं बड़े प्यार से आपकी बात सुन रही हूँ।",
        sampleTextNepali = "हजुर मेरो प्यारो Boss, भन्नुहोस् न म ध्यान दिएर मायाले सुन्दै छु!",
        sampleTextEnglish = "Yes Boss, tell me... I'm listening closely with all my care."
    )

    val ALL_PROFILES = listOf(
        RACHEL_CLASSIC,
        BELLA_SWEET,
        FREYA_VIBRANT,
        DOMI_CONFIDENT,
        GIGI_PLAYFUL,
        ANANYA_DESI
    )

    fun findById(id: String): NeuralVoiceProfile {
        return ALL_PROFILES.find { it.id == id || it.voiceId == id } ?: RACHEL_CLASSIC
    }
}
