package com.example.data.security

import java.util.Locale

/**
 * Intelligent helper to extract and format calling names and respectful Boss salutations
 * from Google account details (e.g. abishekofical3@gmail.com -> "Abishek", "Abishek Boss", "अभिषेक बॉस").
 */
object UserNameHelper {

    /**
     * Extracts a natural, human-friendly calling name from Google Display Name or Email.
     * Examples:
     * - "abishekofical3@gmail.com" -> "Abishek"
     * - "rebatibhusal3@gmail.com" -> "Rebati"
     * - "Abishek Bhusal" -> "Abishek"
     * - "Abhishek Official" -> "Abhishek"
     */
    fun extractCallingName(displayName: String?, email: String?): String {
        // 1. Try display name if it contains a meaningful human name
        if (!displayName.isNullOrBlank()) {
            val trimmed = displayName.trim()
            val lower = trimmed.lowercase(Locale.ROOT)
            val isGeneric = lower == "boss" || lower == "google user" || lower == "user" ||
                    lower == "priya commander" || lower == "priya user"
            if (!isGeneric) {
                val firstWord = trimmed.split(Regex("[\\s._-]+")).firstOrNull { it.isNotBlank() }
                if (!firstWord.isNullOrBlank() && firstWord.length >= 2) {
                    return capitalize(firstWord)
                }
            }
        }

        // 2. Extract from Google Account email prefix
        if (!email.isNullOrBlank() && email.contains("@")) {
            val prefix = email.substringBefore("@").lowercase(Locale.ROOT).trim()

            // First strip trailing numbers: e.g. "abishekofical3" -> "abishekofical", "rebatibhusal3" -> "rebatibhusal"
            var cleaned = prefix.replace(Regex("[0-9]+$"), "")

            // Remove common suffix words like ofical, official, bhusal, etc.
            cleaned = cleaned.replace(
                Regex("(ofical|official|bhusal|tech|dev|studio|gaming|gamer|yt|channel)$", RegexOption.IGNORE_CASE),
                ""
            )

            // Remove any remaining trailing numbers if any
            cleaned = cleaned.replace(Regex("[0-9]+$"), "")

            val candidate = cleaned
                .split(Regex("[^a-zA-Z]+"))
                .firstOrNull { it.isNotBlank() }

            if (!candidate.isNullOrBlank() && candidate.length >= 2) {
                return capitalize(candidate)
            }

            // Fallback: take leading alphabetical characters
            val alphaPrefix = prefix.takeWhile { it.isLetter() }
            if (alphaPrefix.length >= 2) {
                return capitalize(alphaPrefix)
            }
        }

        return "Abishek" // Default friendly Boss name
    }

    private fun capitalize(str: String): String {
        return str.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
    }

    /**
     * Generates the full respectful salutation (e.g. "Abishek Boss").
     */
    fun getFullSalutation(name: String, title: String = "Boss"): String {
        val cleanName = name.trim().ifBlank { "Abishek" }
        val cleanTitle = title.trim().ifBlank { "Boss" }
        return if (cleanName.equals(cleanTitle, ignoreCase = true)) {
            cleanTitle
        } else {
            "$cleanName $cleanTitle"
        }
    }

    /**
     * Translates the salutation to natural Hindi / Devanagari script for high quality TTS.
     * Examples:
     * - "Abishek Boss" -> "अभिषेक बॉस"
     * - "Rebati Boss" -> "रेबती बॉस"
     */
    fun toHindiSalutation(callingName: String, title: String = "बॉस"): String {
        val lower = callingName.lowercase(Locale.ROOT).trim()
        val hindiName = when {
            lower.contains("abishek") || lower.contains("abhishek") -> "अभिषेक"
            lower.contains("rebati") -> "रेबती"
            lower.contains("aarav") -> "आरव"
            lower.contains("aayush") || lower.contains("ayush") -> "आयुष"
            lower.contains("rohit") -> "रोहित"
            lower.contains("rahul") -> "राहुल"
            lower.contains("amit") -> "अमित"
            lower.contains("ankit") -> "अंकित"
            lower.contains("suman") -> "सुमन"
            lower.contains("sagar") -> "सागर"
            lower.contains("karan") -> "करण"
            lower.contains("bikash") || lower.contains("vikash") -> "बिकाश"
            lower.contains("dipen") || lower.contains("dipendra") -> "दिपेन्द्र"
            lower.contains("kiran") -> "किरण"
            lower.contains("pooja") || lower.contains("puja") -> "पूजा"
            lower.contains("kritika") -> "कृतिका"
            lower.contains("priya") -> "प्रिया"
            lower.contains("boss") -> "बॉस"
            else -> callingName
        }
        val hindiTitle = when {
            title.equals("Boss", ignoreCase = true) || title == "बॉस" -> "बॉस"
            title.equals("Sir", ignoreCase = true) || title == "सर" -> "सर"
            title.equals("Bhai", ignoreCase = true) || title == "भाई" -> "भाई"
            title.equals("Master", ignoreCase = true) -> "मालिक"
            title.isBlank() -> "बॉस"
            else -> title
        }
        return if (hindiName == hindiTitle) {
            hindiTitle
        } else {
            "$hindiName $hindiTitle"
        }
    }

    /**
     * Returns an expressive, respectful Hindi greeting addressing the user.
     */
    fun getHindiGreeting(callingName: String, title: String = "बॉस"): String {
        val hindiSalutation = toHindiSalutation(callingName, title)
        return "नमस्ते $hindiSalutation! मैं प्रिया हूँ, आपकी पर्सनल एआई असिस्टेंट। कहिए, आज मैं आपकी क्या सेवा करूँ?"
    }

    /**
     * Returns a confirmation voice line in sweet Hindi.
     */
    fun getHindiAffirmation(callingName: String, title: String = "बॉस"): String {
        val hindiSalutation = toHindiSalutation(callingName, title)
        return "जी $hindiSalutation, बिल्कुल!"
    }
}
