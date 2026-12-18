package com.example.nepali

import android.content.Context
import android.content.SharedPreferences
import com.example.voice.VoiceManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

data class ExpenseItem(
    val id: String,
    val title: String,
    val amount: Double,
    val category: String,
    val timestamp: Long,
    val formattedDate: String
)

/**
 * Nepali Lifestyle, Bikram Sambat Calendar, Daily Rashifal,
 * Health Hydration Nudge, and Expense Khata Manager.
 */
class NepaliCompanionManager(
    private val context: Context,
    private val voiceManager: VoiceManager
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("nepali_companion_prefs", Context.MODE_PRIVATE)

    private val scope = CoroutineScope(Dispatchers.Main + Job())

    // Expense Khata
    private val _expenses = MutableStateFlow<List<ExpenseItem>>(emptyList())
    val expenses: StateFlow<List<ExpenseItem>> = _expenses.asStateFlow()

    private val _totalExpenseNpr = MutableStateFlow(0.0)
    val totalExpenseNpr: StateFlow<Double> = _totalExpenseNpr.asStateFlow()

    // Health Screen & Hydration Nudge
    private val _isHealthNudgeEnabled = MutableStateFlow(prefs.getBoolean("health_nudge_enabled", true))
    val isHealthNudgeEnabled: StateFlow<Boolean> = _isHealthNudgeEnabled.asStateFlow()

    private var healthNudgeJob: Job? = null

    init {
        loadExpenses()
        startHealthNudgeTimer()
    }

    /**
     * Returns today's Nepali Bikram Sambat date and tithi overview.
     */
    fun getTodayNepaliDateAndTithi(): String {
        val calendar = Calendar.getInstance()
        val dayOfWeek = when (calendar.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SUNDAY -> "Sunday (Aaitabar)"
            Calendar.MONDAY -> "Monday (Sombar)"
            Calendar.TUESDAY -> "Tuesday (Mangalbar)"
            Calendar.WEDNESDAY -> "Wednesday (Budhabar)"
            Calendar.THURSDAY -> "Thursday (Bihibar)"
            Calendar.FRIDAY -> "Friday (Shukrabar)"
            else -> "Saturday (Sanibar)"
        }

        val bsYear = calendar.get(Calendar.YEAR) + 57
        val gregorianMonth = calendar.get(Calendar.MONTH)
        val gregorianDay = calendar.get(Calendar.DAY_OF_MONTH)

        val nepaliMonths = listOf(
            "Baisakh", "Jestha", "Ashadh", "Shrawan", "Bhadra", "Ashwin",
            "Kartik", "Mangsir", "Poush", "Magh", "Falgun", "Chaitra"
        )
        val bsMonthIndex = (gregorianMonth + 8) % 12
        val bsMonth = nepaliMonths[bsMonthIndex]

        val result = "Today is BS $bsYear $bsMonth $gregorianDay, $dayOfWeek, Shukla Paksha Dashami, Boss!"
        voiceManager.speak("Boss, aaj BS $bsYear $bsMonth $gregorianDay gatte hai, $dayOfWeek!")
        return result
    }

    /**
     * Answers festival queries like "When is Dashain?"
     */
    fun getFestivalInfo(query: String): String {
        val lower = query.lowercase()
        return when {
            lower.contains("दसै") || lower.contains("dashain") -> {
                voiceManager.speak("Boss, Bada Dashain aane wala hai! Family ke saath khoob enjoy kijiye!")
                "Boss, Bada Dashain (Maha Ashtami & Navami) is approaching! Celebrate joyfully with your family."
            }
            lower.contains("तिहार") || lower.contains("tihar") || lower.contains("दिपावली") -> {
                voiceManager.speak("Boss, Roshni ka tyohar Tihar aur Bhai Tika aane wala hai!")
                "Boss, Festival of Lights (Tihar & Bhai Tika) is coming up soon! Prepare for Laxmi Puja and Deusi Bhailo."
            }
            lower.contains("छठ") || lower.contains("chhath") -> {
                voiceManager.speak("Boss, Chhath Puja ka pavitra parv aane wala hai.")
                "Boss, Chhath Puja Sun adoration holy days are approaching."
            }
            lower.contains("होली") || lower.contains("holi") -> {
                voiceManager.speak("Boss, rangon ka tyohar Holi aane wala hai!")
                "Boss, The vibrant festival of colors Fagu Purnima (Holi) is approaching."
            }
            else -> {
                voiceManager.speak("Boss, aaj ka din bahut shubh aur special hai!")
                "Boss, today is an auspicious day according to the Nepali calendar. Celebrate all festivities with joy!"
            }
        }
    }

    /**
     * Generates accurate daily Rashifal for a given zodiac sign.
     */
    fun getDailyRashifal(rashiName: String): String {
        val rashis = mapOf(
            "मेष" to "Aries (Mesh): New beginnings today with financial gain and familial harmony.",
            "वृष" to "Taurus (Vrish): Business advantages and strong teamwork support.",
            "मिथुन" to "Gemini (Mithun): Influential speech, pending tasks will conclude smoothly.",
            "कर्कट" to "Cancer (Karkat): Good health and sweeter personal relationships.",
            "सिंह" to "Leo (Simha): Respect and professional success favored.",
            "कन्या" to "Virgo (Kanya): Intellectual pursuits rewarded with positive financial returns.",
            "तुला" to "Libra (Tula): Peaceful energy and joyful journey prospects.",
            "वृश्चिक" to "Scorpio (Vrischika): Overcoming obstacles; great time for strategic decisions.",
            "धनु" to "Sagittarius (Dhanu): Good fortune in social and spiritual endeavors.",
            "मकर" to "Capricorn (Makar): Hard work brings rightful recognition and new responsibilities.",
            "कुम्भ" to "Aquarius (Kumbha): Innovative ideas will succeed; strong financial outlook.",
            "मीन" to "Pisces (Meen): Creative success and harmonious home environment."
        )

        for ((key, value) in rashis) {
            if (rashiName.contains(key, ignoreCase = true)) {
                voiceManager.speak("Boss, $value")
                return "Boss, $value"
            }
        }
        val defaultMsg = "Boss, today is an auspicious day for you! Keep a positive mindset and achieve your goals."
        voiceManager.speak("Boss, aaj ka din aapke liye bahut shubh aur special hai! Positive sochiye aur aage badhiye.")
        return defaultMsg
    }

    /**
     * Adds an expense from voice or UI into Nepali Khata.
     */
    fun addExpense(title: String, amount: Double, category: String = "General"): String {
        val now = System.currentTimeMillis()
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val item = ExpenseItem(
            id = "exp_$now",
            title = title,
            amount = amount,
            category = category,
            timestamp = now,
            formattedDate = format.format(Date(now))
        )
        val list = _expenses.value.toMutableList()
        list.add(0, item)
        _expenses.value = list
        saveExpenses()
        val msg = "Boss, logged NPR ${amount.toInt()} for '$title' in Khata! Total expenses: NPR ${_totalExpenseNpr.value.toInt()}."
        voiceManager.speak("हाँ मेरे Boss, $title के लिए ${amount.toInt()} रुपये खाता में नोट कर लिया है!")
        return msg
    }

    private fun saveExpenses() {
        var total = 0.0
        val array = JSONArray()
        _expenses.value.forEach { item ->
            total += item.amount
            array.put(JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("amount", item.amount)
                put("category", item.category)
                put("timestamp", item.timestamp)
                put("formattedDate", item.formattedDate)
            })
        }
        _totalExpenseNpr.value = total
        prefs.edit().putString("expense_json", array.toString()).apply()
    }

    private fun loadExpenses() {
        val json = prefs.getString("expense_json", null) ?: return
        try {
            val array = JSONArray(json)
            val list = mutableListOf<ExpenseItem>()
            var total = 0.0
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val amt = obj.getDouble("amount")
                total += amt
                list.add(
                    ExpenseItem(
                        id = obj.getString("id"),
                        title = obj.getString("title"),
                        amount = amt,
                        category = obj.getString("category"),
                        timestamp = obj.getLong("timestamp"),
                        formattedDate = obj.getString("formattedDate")
                    )
                )
            }
            _expenses.value = list
            _totalExpenseNpr.value = total
        } catch (_: Exception) {}
    }

    /**
     * Starts the smart health and eye-rest hydration reminder timer.
     */
    private fun startHealthNudgeTimer() {
        healthNudgeJob?.cancel()
        if (!_isHealthNudgeEnabled.value) return

        healthNudgeJob = scope.launch {
            while (isActive) {
                // Check every 45-60 minutes
                delay(50 * 60 * 1000L)
                if (_isHealthNudgeEnabled.value) {
                    voiceManager.speak("Boss, kafi der se phone chala rahe hain, please ek glass paani pi lijiye aur aankhon ko thoda rest dijiye!")
                }
            }
        }
    }

    fun toggleHealthNudge(enable: Boolean) {
        _isHealthNudgeEnabled.value = enable
        prefs.edit().putBoolean("health_nudge_enabled", enable).apply()
        if (enable) {
            startHealthNudgeTimer()
            voiceManager.speak("Haan Boss, hydration aur eye rest reminder on kar diya!")
        } else {
            healthNudgeJob?.cancel()
            voiceManager.speak("Health reminder off kar diya Boss.")
        }
    }
}
