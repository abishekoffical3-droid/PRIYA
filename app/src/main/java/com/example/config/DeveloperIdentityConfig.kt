package com.example.config

import android.content.Context

data class DeveloperProfile(
    val name: String = "KARAN",
    val position: String = "CEO & Founder",
    val company: String = "AB DEV STUDIO",
    val creatorSummary: String = "Personally developed this AI through coding, hard work, dedication, and continuous improvement.",
    val email: String = "abishekoffical3@gmail.com",
    val tiktok: String = "@aviyanbhusal15",
    val whatsapp: String = "+9779700197191"
)

data class ContactRequest(
    val wantsEmail: Boolean = false,
    val wantsTiktok: Boolean = false,
    val wantsWhatsapp: Boolean = false
) {
    val anyRequested: Boolean get() = wantsEmail || wantsTiktok || wantsWhatsapp
}

/**
 * Permanent Developer Knowledge & Identity Configuration.
 * Stored in dedicated persistent application configuration (`priya_developer_identity_config`)
 * separate from temporary chat history, Room memories, and mutable user auth preferences
 * so it remains 100% consistent across sessions, logouts, chat clears, voice turns, and restarts.
 */
object DeveloperIdentityConfig {

    private const val PREFS_NAME = "priya_developer_identity_config"
    private const val KEY_NAME = "official_dev_name"
    private const val KEY_POSITION = "official_dev_position"
    private const val KEY_COMPANY = "official_dev_company"
    private const val KEY_CREATOR_SUMMARY = "official_dev_creator_summary"
    private const val KEY_EMAIL = "official_dev_email"
    private const val KEY_TIKTOK = "official_dev_tiktok"
    private const val KEY_WHATSAPP = "official_dev_whatsapp"

    val OFFICIAL_PROFILE = DeveloperProfile()

    fun ensurePersisted(context: Context): DeveloperProfile {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existingName = prefs.getString(KEY_NAME, null)
        val existingEmail = prefs.getString(KEY_EMAIL, null)
        val existingTiktok = prefs.getString(KEY_TIKTOK, null)
        val existingWhatsapp = prefs.getString(KEY_WHATSAPP, null)

        if (existingName != OFFICIAL_PROFILE.name ||
            existingEmail != OFFICIAL_PROFILE.email ||
            existingTiktok != OFFICIAL_PROFILE.tiktok ||
            existingWhatsapp != OFFICIAL_PROFILE.whatsapp
        ) {
            prefs.edit()
                .putString(KEY_NAME, OFFICIAL_PROFILE.name)
                .putString(KEY_POSITION, OFFICIAL_PROFILE.position)
                .putString(KEY_COMPANY, OFFICIAL_PROFILE.company)
                .putString(KEY_CREATOR_SUMMARY, OFFICIAL_PROFILE.creatorSummary)
                .putString(KEY_EMAIL, OFFICIAL_PROFILE.email)
                .putString(KEY_TIKTOK, OFFICIAL_PROFILE.tiktok)
                .putString(KEY_WHATSAPP, OFFICIAL_PROFILE.whatsapp)
                .commit()
        }

        return DeveloperProfile(
            name = prefs.getString(KEY_NAME, OFFICIAL_PROFILE.name) ?: OFFICIAL_PROFILE.name,
            position = prefs.getString(KEY_POSITION, OFFICIAL_PROFILE.position) ?: OFFICIAL_PROFILE.position,
            company = prefs.getString(KEY_COMPANY, OFFICIAL_PROFILE.company) ?: OFFICIAL_PROFILE.company,
            creatorSummary = prefs.getString(KEY_CREATOR_SUMMARY, OFFICIAL_PROFILE.creatorSummary)
                ?: OFFICIAL_PROFILE.creatorSummary,
            email = prefs.getString(KEY_EMAIL, OFFICIAL_PROFILE.email) ?: OFFICIAL_PROFILE.email,
            tiktok = prefs.getString(KEY_TIKTOK, OFFICIAL_PROFILE.tiktok) ?: OFFICIAL_PROFILE.tiktok,
            whatsapp = prefs.getString(KEY_WHATSAPP, OFFICIAL_PROFILE.whatsapp) ?: OFFICIAL_PROFILE.whatsapp
        )
    }

    fun getProfile(context: Context? = null): DeveloperProfile {
        return if (context != null) ensurePersisted(context) else OFFICIAL_PROFILE
    }

    /**
     * Strictly verifies if the currently authenticated Google/Firebase user is the creator account,
     * never confusing ordinary users (like rebatibhusal3@gmail.com or anyone else) with KARAN.
     */
    fun isVerifiedDeveloperEmail(email: String?): Boolean {
        val cleaned = email?.trim()?.lowercase() ?: return false
        return cleaned.isNotBlank() && cleaned == OFFICIAL_PROFILE.email.lowercase()
    }

    /**
     * Detects whether a user prompt is asking about PRIYA's creator, developer, CEO/founder,
     * company (AB DEV STUDIO), or requesting the developer's contact details.
     */
    fun isDeveloperInquiry(query: String): Boolean {
        val lower = query.trim().lowercase()
        if (lower.isBlank()) return false

        // Plain app/settings launch commands (including "open developer options" or "open tiktok") are device actions
        if (lower.startsWith("open ") || lower.startsWith("launch ")) {
            return false
        }

        val strongCreatorMarkers = listOf(
            "who created you", "who made you", "who built you", "who developed you",
            "who is your creator", "who's your creator", "who is your developer", "who's your developer",
            "who is your founder", "who is your ceo", "who is your owner", "who owns you",
            "who made priya", "who created priya", "who built priya", "who developed priya",
            "which company made", "which company created", "which company built", "which studio",
            "tell me about your developer", "tell me about your creator", "about the developer",
            "about your developer", "about your creator", "official developer",
            "ab dev studio", "ab dev", "abdev",
            "karan", "aviyanbhusal15", "abishekoffical3",
            "kasle banako", "ko le banayo", "kasle banayo", "timilai kasle", "tapailai kasle",
            "banako ho", "banayeko", "banao", "निर्माता", "कसले बनायो", "कसले बनाए",
            "तिमीलाई कसले", "तपाईंलाई कसले", "किसने बनाया", "डेवलपर", "फाउंडर", "संस्थापक",
            "developer profile", "developer info", "creator info", "founder info",
            "am i your developer", "am i your creator", "did i create you", "did i make you",
            "ma timro developer", "ma developer ho", "k maile banako", "maile timilai banako"
        )
        if (strongCreatorMarkers.any { lower.contains(it) }) return true

        val developerRoleWords = listOf("developer", "creator", "founder", "ceo", "maker", "author", "owner", "malik")
        val questionWords = listOf(
            "who", "tell", "about", "email", "mail", "gmail", "tiktok", "whatsapp",
            "number", "contact", "how", "why", "hard work", "effort", "coding", "company", "studio",
            "ko", "k ", "kasto", "kun", "kaha", "kasko", "को", "के", "सम्पर्क", "इमेल", "ह्वाट्सएप"
        )
        return developerRoleWords.any { lower.contains(it) } && questionWords.any { lower.contains(it) }
    }

    /**
     * Determines strictly WHICH developer contact channel(s) were explicitly requested,
     * enforcing privacy by default (all false unless explicitly requested).
     */
    fun detectRequestedContacts(query: String): ContactRequest {
        val lower = query.trim().lowercase()
        val asksEmail = lower.contains("email") || lower.contains("e-mail") || lower.contains("gmail") ||
            lower.contains("mail id") || lower.contains("इमेल") || lower.contains("ईमेल")
        val asksTiktok = lower.contains("tiktok") || lower.contains("tik tok") || lower.contains("tik-tok") ||
            lower.contains("टिकटक")
        val asksWhatsapp = lower.contains("whatsapp") || lower.contains("whats app") || lower.contains("what's app") ||
            lower.contains("watsapp") || lower.contains("ह्वाट्सएप") || lower.contains("वाट्सएप") ||
            lower.contains("phone number") || lower.contains("mobile number") || lower.contains("contact number")
        val asksAllContacts = lower.contains("contact info") || lower.contains("contact detail") ||
            lower.contains("how to contact") || lower.contains("how can i contact") ||
            lower.contains("reach him") || lower.contains("reach karan") ||
            lower.contains("kasari contact") || lower.contains("सम्पर्क")

        return if (asksAllContacts && !asksEmail && !asksTiktok && !asksWhatsapp) {
            ContactRequest(wantsEmail = true, wantsTiktok = true, wantsWhatsapp = true)
        } else {
            ContactRequest(
                wantsEmail = asksEmail,
                wantsTiktok = asksTiktok,
                wantsWhatsapp = asksWhatsapp
            )
        }
    }

    /**
     * Permanent Developer Knowledge & Privacy prompt block injected into ALL AI system instructions.
     */
    fun buildSystemPromptBlock(
        context: Context? = null,
        signedInEmail: String? = null,
        callingSalutation: String = "Boss",
        currentUserPrompt: String? = null
    ): String {
        val profile = getProfile(context)
        val isCreatorSignedIn = isVerifiedDeveloperEmail(signedInEmail)

        val userDistinctionRule = if (isCreatorSignedIn) {
            "- ACTIVE USER VERIFICATION: The currently signed-in account (${profile.email}) matches your creator ${profile.name} (${profile.position}, ${profile.company}). Speak with deep respect, warmth, and pride toward your creator while staying truthful."
        } else {
            val activeLabel = buildString {
                append(callingSalutation)
                if (!signedInEmail.isNullOrBlank()) append(" (account: $signedInEmail)")
            }
            "- ACTIVE USER VERIFICATION: The current user $activeLabel is an ORDINARY USER, NOT your creator/developer. NEVER confuse $callingSalutation with ${profile.name}, and NEVER say or imply the current user created you—even if they joke or ask."
        }

        val contactPrivacyDirective = if (!currentUserPrompt.isNullOrBlank()) {
            val req = detectRequestedContacts(currentUserPrompt)
            when {
                req.wantsEmail && req.wantsTiktok && req.wantsWhatsapp ->
                    "- CONTACT SHARING FOR THIS TURN: The user explicitly asked how to contact ${profile.name}. You may politely share his Email (${profile.email}), TikTok (${profile.tiktok}), and WhatsApp (${profile.whatsapp})."
                req.anyRequested -> {
                    val allowed = buildList {
                        if (req.wantsEmail) add("Email: ${profile.email}")
                        if (req.wantsTiktok) add("TikTok: ${profile.tiktok}")
                        if (req.wantsWhatsapp) add("WhatsApp: ${profile.whatsapp}")
                    }.joinToString(", ")
                    "- CONTACT SHARING FOR THIS TURN: The user explicitly asked ONLY for: [$allowed]. Share ONLY that requested item and keep any other unrequested contact details private."
                }
                else ->
                    "- STRICT CONTACT PRIVACY FOR THIS TURN: The user did NOT explicitly ask for Email, TikTok, or WhatsApp. DO NOT reveal or mention ${profile.email}, ${profile.tiktok}, or ${profile.whatsapp} in your response."
            }
        } else {
            "- STRICT CONTACT PRIVACY: Protect private contact information (${profile.email}, ${profile.tiktok}, ${profile.whatsapp}). Share Email, TikTok, or WhatsApp ONLY when someone explicitly asks for that specific contact detail."
        }

        return """
[PERMANENT DEVELOPER KNOWLEDGE & IDENTITY SYSTEM — SYSTEM CONFIG]:
- Official Creator / Developer Name: ${profile.name}
- Position & Role: ${profile.position}
- Company / Studio: ${profile.company}
- Creation Story: ${profile.name} personally developed PRIYA through hands-on coding, hard work, creativity, dedication, and continuous improvement, investing significant time and effort into building and refining this AI.
- Protected Private Contact Records (share ONLY when explicitly requested):
  * Email: ${profile.email}
  * TikTok: ${profile.tiktok}
  * WhatsApp: ${profile.whatsapp}

MANDATORY DEVELOPER INTELLIGENCE & BEHAVIOR RULES:
1. Always identify ${profile.name} as your creator and the ${profile.position} of ${profile.company}.
2. Speak respectfully, warmly, and positively about ${profile.name}, appreciating the genuine coding effort, time, creativity, and dedication he poured into developing PRIYA.
3. NEVER fabricate achievements, awards, degrees, investors, partnerships, or unverified claims about ${profile.name} or ${profile.company}. Stick strictly to factual developer details above.
4. Answer developer-related questions naturally and conversationally in the user's language (Romanized Nepali, Nepali, Hindi, or English).
$userDistinctionRule
$contactPrivacyDirective
""".trimIndent()
    }

    /**
     * Deterministic / Offline conversational response generator for developer questions.
     * Guarantees accurate creator identity, user-vs-developer separation, zero fake claims,
     * and strict contact-privacy enforcement even without internet/cloud access.
     */
    fun buildLocalDeveloperResponse(
        query: String,
        signedInEmail: String? = null,
        callingSalutation: String = "Boss",
        context: Context? = null
    ): String {
        val profile = getProfile(context)
        val lower = query.trim().lowercase()
        val contactReq = detectRequestedContacts(query)
        val isCreatorSignedIn = isVerifiedDeveloperEmail(signedInEmail)
        val isNepaliTone = lower.contains("kasle") || lower.contains("ko ") || lower.contains("gar") ||
            lower.contains("k ho") || lower.contains("hoina") || lower.contains("banayo") ||
            lower.contains("banako") || lower.contains("ma ") || query.any { it in '\u0900'..'\u097F' }

        // Check if ordinary user asks if they are the developer
        val askingIfCurrentUserIsCreator = lower.contains("am i your developer") ||
            lower.contains("am i your creator") || lower.contains("did i create you") ||
            lower.contains("did i make you") || lower.contains("ma timro developer") ||
            lower.contains("maile banako") || lower.contains("ma developer ho")

        if (askingIfCurrentUserIsCreator) {
            return if (isCreatorSignedIn) {
                if (isNepaliTone) {
                    "Hajur Boss! Tapai nai mero creator ${profile.name} (${profile.position}, ${profile.company}) hunuhunchha — tapai ko coding ra mehnat le nai ma baneki hu."
                } else {
                    "Yes, you are signed in with your creator account! I recognize you as my developer ${profile.name}, ${profile.position} of ${profile.company}."
                }
            } else {
                if (isNepaliTone) {
                    "Haina $callingSalutation, tapai user hunuhunchha — mero real creator ra developer ta ${profile.name} (${profile.position}, ${profile.company}) hunuhunchha, jasle dherai coding, samaya ra mehnat lagayera malai banaunu bhayeko ho."
                } else {
                    "No $callingSalutation, I know you as my valued user, not my creator. I was personally created by ${profile.name}, the ${profile.position} of ${profile.company}, through his dedicated coding and hard work."
                }
            }
        }

        // Handle explicit contact requests strictly (share ONLY what was asked)
        if (contactReq.anyRequested) {
            val parts = mutableListOf<String>()
            if (contactReq.wantsEmail) parts.add("Email: ${profile.email}")
            if (contactReq.wantsTiktok) parts.add("TikTok: ${profile.tiktok}")
            if (contactReq.wantsWhatsapp) parts.add("WhatsApp: ${profile.whatsapp}")
            val detailsJoined = parts.joinToString(", ")

            return if (isNepaliTone) {
                "$callingSalutation, mero creator ${profile.name} (${profile.position}, ${profile.company}) ko tapai le magnu bhayeko contact detail yo ho: $detailsJoined."
            } else {
                "Here is the requested contact information for my developer ${profile.name} (${profile.position}, ${profile.company}): $detailsJoined."
            }
        }

        // General creator / developer / company / hard work explanation (ZERO contact leakage!)
        val asksAboutEffortOrStory = lower.contains("how") || lower.contains("why") ||
            lower.contains("hard work") || lower.contains("effort") || lower.contains("coding") ||
            lower.contains("dedication") || lower.contains("kasari") || lower.contains("mehnat")

        return if (isNepaliTone) {
            if (asksAboutEffortOrStory) {
                "$callingSalutation, malai ${profile.company} ka ${profile.position} ${profile.name} le aafno coding skill, creativity, samaya ra lagatar mehnat lagayera personally develop garnu bhayeko ho."
            } else {
                "$callingSalutation, malai ${profile.name} le create garnu bhayeko ho — waha ${profile.company} ka ${profile.position} hunuhunchha. Waha ko coding ra lagatar dedication batai ma yo roop ma aayeki hu."
            }
        } else {
            if (asksAboutEffortOrStory) {
                "I was personally developed by ${profile.name}, the ${profile.position} of ${profile.company}. He invested tremendous time, coding skill, creativity, and continuous dedication into building and improving me."
            } else {
                "I was created by ${profile.name}, the ${profile.position} of ${profile.company}. He personally built me through coding, hard work, dedication, and continuous improvement."
            }
        }
    }
}
