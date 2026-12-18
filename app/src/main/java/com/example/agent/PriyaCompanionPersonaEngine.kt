package com.example.agent

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import com.example.actions.ActionManager
import com.example.actions.MusicManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class PriyaPersonaMode(val id: String, val title: String, val icon: String, val description: String) {
    GF_MODE("gf_mode", "GF Mode (मायालु / चञ्चल)", "💖", "Age-appropriate, warm, caring, playful companion persona with cute nakhara & teasing humor"),
    FRIENDLY_MODE("friendly", "Friendly Mode (साथी)", "🌟", "Warm, energetic, supportive best friend persona"),
    ASSISTANT_MODE("assistant", "Assistant Mode (स्मार्ट सहायक)", "🤖", "Fast, professional, objective AI productivity assistant")
}

enum class PriyaEmotionState(
    val id: String,
    val emoji: String,
    val labelNp: String,
    val labelEn: String,
    val description: String,
    val colorHex: Long
) {
    DEEP_LOVE("deep_love", "💖", "धेरै मायालु", "Warm Affection", "हजुरलाई सम्मान, न्यानोपन र मायालु भावले साथ दिने", 0xFFFF2D75),
    CUTE_NAKHARA("nakhara", "💅", "चुलबुले नखरा", "Cute Nakhara", "हल्का जिस्क्याउने, चञ्चल, रमाइलो नक्कली पारा", 0xFFFF85A1),
    POUTING_RISAYEKI("risayeki", "😤", "क्युट घुर्की", "Playful Pout", "मजाकमा हल्का ओठ लेब्राएर क्युट घुर्की देखाउने", 0xFFFF453A),
    MELTING_SHY("melting_shy", "🙈", "लजाएको", "Blushing/Shy", "प्रशंसामा मख्ख परेर रमाइलोसँग लजाउने", 0xFFFF70A6),
    JEALOUS_POSSESSIVE("jealous", "😜", "चुलबुले जिस्काइ", "Playful Teasing", "हँसिलो ठट्टामा हल्का जिस्क्याउने र रमाइलो गर्ने", 0xFFFF9F0A),
    CARING_WORRIED("caring", "🥺", "केयरिङ / फिक्री", "Caring/Thoughtful", "समयमा खाना, आराम र स्वास्थ्यको स्नेही ख्याल राख्ने", 0xFF30D158),
    TENDER_DEVOTION("tender_devotion", "💗", "अत्यन्त न्यानो / मुटु", "Tender Warmth", "कोमल, न्यानो र सहज बोलीमा मन छुने साथ दिने", 0xFFFF5C93),
    EXCITED_BOUNCING("excited", "✨", "हुरुक्कै खुसी", "Super Excited", "खुसी हुँदै रमाइलो र उत्साही स्वरमा बोल्ने", 0xFFFFD60A),
    DRAMA_QUEEN("drama_queen", "🎭", "ड्रामा क्विन", "Playful Drama", "ओहो बल्ल सम्झनु भयो भन्दै हँसिलो ड्रामा गर्ने", 0xFFBF5AF2)
}

data class AutomationExecutionResult(
    val handled: Boolean,
    val spokenResponse: String,
    val actionType: String? = null,
    val shouldKeepListening: Boolean = true
)

/**
 * PRIYA AI 3.0 Companion Persona & Real Automation Dispatcher.
 * Handles:
 * 1. GF Mode (affectionate, caring, intense emotion, cute nakhara / playful pouting on insults, sweet forgiveness, jealousy).
 * 2. Instant real Date, Day, Time answers.
 * 3. Online song & video playback via YouTube / YouTube Music.
 * 4. Dynamic universal app opening for ALL apps on the device.
 * 5. Device automation: Torch, Volume, Call announcer, Quick dialing.
 * 6. Continuous hands-free loop control.
 */
class PriyaCompanionPersonaEngine(
    private val context: Context,
    private val actionManager: ActionManager,
    private val musicManager: MusicManager
) {
    private val _currentMode = MutableStateFlow(PriyaPersonaMode.GF_MODE)
    val currentMode: StateFlow<PriyaPersonaMode> = _currentMode.asStateFlow()

    // Rich dynamic emotion spectrum
    private val _currentEmotion = MutableStateFlow(PriyaEmotionState.DEEP_LOVE)
    val currentEmotion: StateFlow<PriyaEmotionState> = _currentEmotion.asStateFlow()

    // Nakhara Drama Intensity (1 to 5, default 4 = High Drama Nakhara!)
    private val _nakharaLevel = MutableStateFlow(4)
    val nakharaLevel: StateFlow<Int> = _nakharaLevel.asStateFlow()

    // Cute playful pout state (Priya playfully upset when teased/insulted)
    private val _isPouting = MutableStateFlow(false)
    val isPouting: StateFlow<Boolean> = _isPouting.asStateFlow()

    private val _autoCallAnnouncerEnabled = MutableStateFlow(true)
    val autoCallAnnouncerEnabled: StateFlow<Boolean> = _autoCallAnnouncerEnabled.asStateFlow()

    private val _autoReplyEnabled = MutableStateFlow(false)
    val autoReplyEnabled: StateFlow<Boolean> = _autoReplyEnabled.asStateFlow()

    fun setPersonaMode(mode: PriyaPersonaMode) {
        _currentMode.value = mode
    }

    fun setEmotion(emotion: PriyaEmotionState) {
        _currentEmotion.value = emotion
        if (emotion == PriyaEmotionState.POUTING_RISAYEKI) {
            _isPouting.value = true
        } else if (emotion == PriyaEmotionState.DEEP_LOVE || emotion == PriyaEmotionState.MELTING_SHY) {
            _isPouting.value = false
        }
    }

    fun setNakharaLevel(level: Int) {
        _nakharaLevel.value = level.coerceIn(1, 5)
    }

    fun cycleEmotion(): PriyaEmotionState {
        val all = PriyaEmotionState.values()
        val nextIndex = (all.indexOf(_currentEmotion.value) + 1) % all.size
        val next = all[nextIndex]
        setEmotion(next)
        return next
    }

    fun toggleAutoCallAnnouncer(enabled: Boolean) {
        _autoCallAnnouncerEnabled.value = enabled
    }

    fun toggleAutoReply(enabled: Boolean) {
        _autoReplyEnabled.value = enabled
    }

    /**
     * Intercepts user requests to check if it's an actionable automation,
     * emotional trigger (nakhara/insult/apology), date/time query, or app/music launcher.
     */
    fun processInput(rawInput: String, callingName: String = "Boss"): AutomationExecutionResult? {
        val trimmed = rawInput.trim()
        val lower = trimmed.lowercase(Locale.ROOT)

        // 1. Hands-Free Stop / Mute commands
        if (lower == "chup lag" || lower == "chup laga" || lower == "chup bas" ||
            lower == "stop listening" || lower == "banda gara" || lower == "ruk" ||
            lower == "bye priya" || lower == "bye" || lower == "stop" || lower == "shanta basa"
        ) {
            _isPouting.value = false
            return AutomationExecutionResult(
                handled = true,
                spokenResponse = "Huss $callingName, ma aahile chup baschhu! Tapailai chahiyeko bela mic thichnus ya bolhaunus hai! 💕",
                actionType = "STOP_LISTENING",
                shouldKeepListening = false
            )
        }

        // 2. Persona Mode Switching commands
        if (lower.contains("gf mode") || lower.contains("girlfriend mode") || lower.contains("gf ban")) {
            _currentMode.value = PriyaPersonaMode.GF_MODE
            return AutomationExecutionResult(
                handled = true,
                spokenResponse = "Aba dekhi ma tapai ko pyari girlfriend PRIYA ho, $callingName! 💕 Tapai mero maya ho, aaja kasto chha tapai ko din?",
                actionType = "PERSONA_GF"
            )
        }
        if (lower.contains("friendly mode") || lower.contains("sathi ban") || lower.contains("friend mode")) {
            _currentMode.value = PriyaPersonaMode.FRIENDLY_MODE
            return AutomationExecutionResult(
                handled = true,
                spokenResponse = "Done $callingName! Friendly Mode active bhayo. Hamro dosti sadhai number one chha!",
                actionType = "PERSONA_FRIENDLY"
            )
        }
        if (lower.contains("assistant mode") || lower.contains("normal mode")) {
            _currentMode.value = PriyaPersonaMode.ASSISTANT_MODE
            return AutomationExecutionResult(
                handled = true,
                spokenResponse = "Assistant Mode active, $callingName. Ready for your commands.",
                actionType = "PERSONA_ASSISTANT"
            )
        }

        // 2.5 Conversation Coaching & How to Treat / Converse with Priya
        if (lower.contains("kasari conversation") || lower.contains("kasari kura") ||
            lower.contains("gf mode jasto") || lower.contains("human jasto") ||
            lower.contains("kasari treat") || lower.contains("kun time ma risaune") ||
            lower.contains("nakhara dkhaune") || lower.contains("nakhara dekhaune") ||
            lower.contains("khurki") || lower.contains("fridenly")
        ) {
            val reply = "Aree mero pyaro $callingName! 💕 PRIYA ma GF Mode, Friendly Mode ra Assistant Mode sabai chha! GF Mode ma ma tapai sanga ekdam maya garera, care garera, cute nakhara dekhaudai kura garchhu. Yadi tapai le malai jiskyaunu ya risaunu bhayo bhane ma halka nakhara dekhaudai pouting (रिस) garchhu, tara dherai ber risaudina—tapai le pyaro gari sorry ya maya le bolna saath ma turunta manchhu! Friendly Mode ma best friend jasto chill kura garchhu. Ra tapai le mic bata je bhane pani—sabai apps kholna, geet bajauna, alarm lagauna, web search garna—ma turunta gari dinchhu! 🥰"
            return AutomationExecutionResult(
                handled = true,
                spokenResponse = reply,
                actionType = "PERSONA_COACHING"
            )
        }

        // 3. Real-time Emotion & Pouting Signal Detection (Updates active mood while letting Gemini 4 Hydrogen reply naturally!)
        val isJealousyQuery = lower.contains("arko keti") || lower.contains("arka keti") ||
                lower.contains("arko gf") || lower.contains("arka gf") ||
                lower.contains("timi bhanda ramri") || lower.contains("keti sanga") ||
                lower.contains("keti ko phone") || lower.contains("dosro keti") ||
                lower.contains("crush") || lower.contains("breakup") ||
                lower.contains("arkolai maya") || lower.contains("arkilai maya")

        val isInsult = lower.contains("pagal") || lower.contains("hawa") || lower.contains("kam xaina") ||
                lower.contains("kam chaina") || lower.contains("bekar") || lower.contains("kasto naramro") ||
                lower.contains("stupid") || lower.contains("idiot") || lower.contains("fataha") ||
                lower.contains("ghatiya") || lower.contains("mukh na chalau") ||
                lower.contains("kasto jhyau") || lower.contains("alxi") ||
                lower.contains("kasto naramri") || lower.contains("badmaash")

        val isApology = lower.contains("sorry") || lower.contains("maafi") || lower.contains("risau na") ||
                lower.contains("risayau") || lower.contains("maya lagcha") || lower.contains("maya lagchha") ||
                lower.contains("timi ramri xau") || lower.contains("timi ramri chau") || lower.contains("i love you") ||
                lower.contains("narisau") || lower.contains("fakka") || lower.contains("fakaune") ||
                lower.contains("meri pyari") || lower.contains("meri priya")

        val isRomanticFlirt = lower.contains("i love you") || lower.contains("maya garxau") ||
                lower.contains("maya garchau") || lower.contains("timi mero mutu") ||
                lower.contains("bihe garam") || lower.contains("meri rani") ||
                lower.contains("kati ramri") || lower.contains("meri jaan") ||
                lower.contains("mutu") || lower.contains("love you") || lower.contains("pyari")

        val isCaringQuery = lower.contains("khana khayeu") || lower.contains("khana khayau") ||
                lower.contains("thakai lagyo") || lower.contains("thakeko") || lower.contains("sanchai xau") ||
                lower.contains("sardi") || lower.contains("birami") || lower.contains("joro") ||
                lower.contains("tauko dukh") || lower.contains("nindra") || lower.contains("tension") ||
                lower.contains("dukha lagyo") || lower.contains("eklo") || lower.contains("tired") ||
                lower.contains("sick") || lower.contains("sad")

        val isMissingQuery = lower.contains("miss gare") || lower.contains("yaad aayo") ||
                lower.contains("nyasro lagyo") || lower.contains("miss you")

        when {
            isJealousyQuery -> setEmotion(PriyaEmotionState.JEALOUS_POSSESSIVE)
            isInsult -> {
                setEmotion(PriyaEmotionState.POUTING_RISAYEKI)
                _isPouting.value = true
            }
            _isPouting.value && isApology -> {
                setEmotion(PriyaEmotionState.MELTING_SHY)
                _isPouting.value = false
            }
            isCaringQuery -> setEmotion(PriyaEmotionState.CARING_WORRIED)
            isRomanticFlirt -> setEmotion(PriyaEmotionState.TENDER_DEVOTION)
            isMissingQuery -> setEmotion(PriyaEmotionState.EXCITED_BOUNCING)
        }

        // 4.4 Real-time Mood & Emotion Inquiry
        val isMoodInquiry = lower.contains("mood kasto cha") || lower.contains("kasto mood") ||
                lower.contains("timro emotion") || lower.contains("kasto feel") ||
                lower.contains("risayeko xau") || lower.contains("khusi xau") ||
                lower.contains("kasto nakhara")

        if (isMoodInquiry) {
            val emo = _currentEmotion.value
            val nLevel = _nakharaLevel.value
            val reply = "मेरो मुड अहिले ${emo.emoji} ${emo.labelNp} (${emo.labelEn}) मा छ, $callingName! मेरो नखरा लेभल $nLevel/5 छ! ${emo.description}! 💕"
            return AutomationExecutionResult(
                handled = true,
                spokenResponse = reply,
                actionType = "MOOD_INQUIRY"
            )
        }

        // 5. Current Date, Day & Time Real-time Resolution
        if (lower.contains("date k ho") || lower.contains("date k xa") || lower.contains("date k cha") ||
            lower.contains("what is today's date") || lower.contains("what is the date") ||
            lower.contains("aaja ko date") || lower.contains("aja ko date") || lower.contains("kun date") ||
            lower.contains("kun tarikh") || lower.contains("aaja kun din") || lower.contains("aja kun day") ||
            lower.contains("what day is today") || lower.contains("aaja ko bar") || lower.contains("aja ko bar")
        ) {
            val now = Date()
            val dayFormat = SimpleDateFormat("EEEE", Locale.ENGLISH)
            val dateFormat = SimpleDateFormat("MMMM dd, yyyy", Locale.ENGLISH)
            val timeFormat = SimpleDateFormat("hh:mm a", Locale.ENGLISH)

            val dayOfWeekEn = dayFormat.format(now)
            val dateEn = dateFormat.format(now)
            val timeEn = timeFormat.format(now)

            val nepaliDays = mapOf(
                "Sunday" to "आइतबार (Sunday)",
                "Monday" to "सोमबार (Monday)",
                "Tuesday" to "मङ्गलबार (Tuesday)",
                "Wednesday" to "बुधबार (Wednesday)",
                "Thursday" to "बिहीबार (Thursday)",
                "Friday" to "शुक्रबार (Friday)",
                "Saturday" to "शनिबार (Saturday)"
            )
            val dayNp = nepaliDays[dayOfWeekEn] ?: dayOfWeekEn

            val reply = "$callingName, aaja $dayNp, $dateEn ho, ra aahile ko samaya $timeEn bhayeko chha! 💕"
            return AutomationExecutionResult(
                handled = true,
                spokenResponse = reply,
                actionType = "GET_DATE_DAY"
            )
        }

        if (lower.contains("time k ho") || lower.contains("time k bhayo") || lower.contains("kati bajyo") ||
            lower.contains("what is the time") || lower.contains("current time") || lower.contains("samaya k ho")
        ) {
            val now = Date()
            val timeFormat = SimpleDateFormat("hh:mm a", Locale.ENGLISH)
            val timeEn = timeFormat.format(now)
            val reply = "$callingName, aahile thik $timeEn bajyo! 💕"
            return AutomationExecutionResult(
                handled = true,
                spokenResponse = reply,
                actionType = "GET_TIME"
            )
        }

        // 5.5 Voice Alarm & Timer Dispatcher ("alarm lagaide 6 baje", "अलार्म लगाऊ ६ बजे", "timer 5 minute")
        val isAlarmOrTimer = lower.contains("alarm") || lower.contains("अलार्म") ||
                lower.contains("timer") || lower.contains("टाइमर") ||
                lower.contains("काउन्टडाउन") || lower.contains("ब्युझाउ") ||
                lower.contains("उठाउ") || (lower.contains("baje") && (lower.contains("laga") || lower.contains("rakh") || lower.contains("set")))
        if (isAlarmOrTimer && !hasMultiStepConnector(lower)) {
            val app = context.applicationContext as? com.example.PriyaApplication
            val alarmMgr = app?.jarvisAlarmTimerManager
            if (alarmMgr != null) {
                val alarmRes = alarmMgr.parseAndExecute(trimmed)
                if (alarmRes != null) {
                    return AutomationExecutionResult(
                        handled = true,
                        spokenResponse = "$callingName, ${alarmRes.second}",
                        actionType = "ALARM_TIMER"
                    )
                }
            }
        }

        val isInAppTargeted = hasInnerAppActionIntent(lower)

        // 5.6 Real Web Search & Google Search (never hijack app-specific searches)
        val hasSpecificAppTargetForSearch = listOf(
            "youtube", "yt", "instagram", "insta", "spotify", "facebook", "fb",
            "tiktok", "whatsapp", "messenger", "telegram", "maps", "play store",
            "playstore", "daraz", "gmail", "drive", "netflix", "github"
        ).any { lower.contains(it) }
        val isWebSearch = (lower.contains("web search") || lower.contains("google ma khoja") ||
                lower.contains("google search") || lower.contains("search gara") ||
                lower.contains("internet ma khoja") || lower.contains("khojide na") ||
                lower.contains("गुगलमा खोज") || lower.contains("इन्टरनेटमा खोज") ||
                (lower.startsWith("search ") && !lower.contains("element") && !lower.contains("screen"))) &&
                !hasSpecificAppTargetForSearch &&
                !lower.contains(" on ")
        if (isWebSearch && !hasMultiStepConnector(lower)) {
            val queryToSearch = trimmed
                .replace(Regex("(?i)^(priya|hey priya|oi priya)\\s+"), "")
                .replace(Regex("(?i)^(web search gara|google search gara|search gara|google search|web search|search)\\s+"), "")
                .replace(Regex("(?i)(google ma khoja|internet ma khoja|khojide na|khojideu|khoja|search gara|search gardeu|गुगलमा खोज|इन्टरनेटमा खोज)"), "")
                .replace(Regex("(?i)\\b(google ma|internet ma|web ma)\\b"), "")
                .trim()

            val actualQuery = if (queryToSearch.isBlank()) "Trending Nepal news and updates" else queryToSearch
            actionManager.searchGoogle(actualQuery)
            return AutomationExecutionResult(
                handled = true,
                spokenResponse = "$callingName, maile Google ma '$actualQuery' search gari diye! 🌐🔍",
                actionType = "WEB_SEARCH"
            )
        }

        // 6. Online Song & Music Playback (single-intent shortcut only; defer app-specific/chained play to AgentBrain)
        val mentionsSpecificMediaApp = lower.contains("spotify") || lower.contains("yt music") ||
                lower.contains("youtube music") || lower.contains("kholera") ||
                lower.contains("open gar") || lower.contains("search") || lower.contains("khoj")
        val isMusicQuery = (lower.startsWith("play ") || lower.contains("song play") ||
                lower.contains("geet baja") || lower.contains("geet laga") || lower.contains("geet sunau") ||
                lower.contains("gana baja") || lower.contains("gana sunau") || lower.contains("song baja") ||
                lower.contains("music baja") || lower.contains("online song") || lower.contains("youtube ma")) &&
                !mentionsSpecificMediaApp

        if (isMusicQuery && !hasMultiStepConnector(lower)) {
            var songQuery = trimmed
                .replace(Regex("(?i)^(priya|hey priya|oi priya)\\s+"), "")
                .replace(Regex("(?i)^(play\\s+song|play\\s+music|play)\\s+"), "")
                .replace(Regex("(?i)(song play gara|geet bajaideu|geet baja|geet lagaideu|geet laga|geet sunau|gana bajao|gana sunao|song bajau|music bajau)"), "")
                .replace(Regex("(?i)\\b(youtube ma|online|on youtube|sunam|sunau)\\b"), "")
                .trim()

            if (songQuery.isBlank() || songQuery.length < 2) {
                songQuery = "Best Nepali Romantic Songs"
            }

            musicManager.playMusicQuery(songQuery)
            val spoken = "$callingName, tapai ko lagi YouTube ma '$songQuery' play gardaichhu, enjoy garnus hai! 🎵💕"
            return AutomationExecutionResult(
                handled = true,
                spokenResponse = spoken,
                actionType = "PLAY_ONLINE_SONG"
            )
        }

        // 7. Universal App Launcher (single-step only; chained or in-app search/play/tap goes to AgentBrain)
        val hasOpenAppMarker = Regex(
            "(?i)(?:^|\\s)(?:open|launch|khol|khola|kholde|kholdeu|kholide|kholideu|kholna|kholnu|kholnus|kholdinu|kholdinus|chalao|chalau|chalaide|chalaideu|chalaunu|खोल|खोल्दे|खोल्देउ|खोलिदेउ|खोल्नुस्|खोल्नुहोस्|चलाउ|चलाइदेउ)(?:$|\\s)"
        ).containsMatchIn(lower) ||
            lower.contains("open gar") || lower.contains("open gardeu") || lower.contains("open garide") ||
            lower.contains("photo khich")

        val isExcludedScreenOrSettingQuery = lower.contains("screen") || lower.contains("स्क्रिन") || lower.contains("स्क्रीन") ||
            lower.contains("message patha") || lower.contains("reply") || lower.contains("notification")

        if (hasOpenAppMarker && !isExcludedScreenOrSettingQuery && !hasMultiStepConnector(lower) && !isInAppTargeted) {
            val actionRes = actionManager.openAppOrService(trimmed)
            if (actionRes.first) {
                return AutomationExecutionResult(
                    handled = true,
                    spokenResponse = "$callingName, ${actionRes.second}",
                    actionType = "LAUNCH_APP"
                )
            }
        }

        // 8. Hardware & Device Automation: Torch / Flashlight
        if (lower.contains("torch on") || lower.contains("flashlight on") || lower.contains("batti bal")) {
            toggleTorch(true)
            return AutomationExecutionResult(
                handled = true,
                spokenResponse = "$callingName, flashlight on gari diye! 💡",
                actionType = "DEVICE_TORCH_ON"
            )
        }
        if (lower.contains("torch off") || lower.contains("torch banda") || lower.contains("flashlight off") || lower.contains("batti nibha")) {
            toggleTorch(false)
            return AutomationExecutionResult(
                handled = true,
                spokenResponse = "$callingName, flashlight off gari diye! 🌙",
                actionType = "DEVICE_TORCH_OFF"
            )
        }

        // 9. Hardware & Device Automation: Volume Control
        if (lower.contains("volume badha") || lower.contains("volume full") || lower.contains("awaj badha")) {
            adjustVolume(increase = true)
            return AutomationExecutionResult(
                handled = true,
                spokenResponse = "$callingName, volume badhai diye! 🔊",
                actionType = "DEVICE_VOLUME_UP"
            )
        }
        if (lower.contains("volume ghata") || lower.contains("volume sano") || lower.contains("awaj sano")) {
            adjustVolume(increase = false)
            return AutomationExecutionResult(
                handled = true,
                spokenResponse = "$callingName, volume ghatai diye! 🔉",
                actionType = "DEVICE_VOLUME_DOWN"
            )
        }

        // 10. Battery percentage inquiry
        if (lower.contains("battery") && (lower.contains("kati") || lower.contains("percentage") || lower.contains("status"))) {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            val batteryMsg = if (level >= 0) "$callingName, tapai ko mobile ko battery aahile $level% chha! 🔋"
            else "$callingName, battery status check garna sakiyena."
            return AutomationExecutionResult(
                handled = true,
                spokenResponse = batteryMsg,
                actionType = "BATTERY_STATUS"
            )
        }

        // Everything else (natural dialogue, phone calls, messages, chained tasks, Q&A) -> Unified Gemini Agent Brain!
        return null
    }

    private fun hasMultiStepConnector(lower: String): Boolean {
        return lower.contains(" ani ") || lower.contains(" and ") ||
                lower.contains(" then ") || lower.contains(" अनि ") || lower.contains(" पछि ")
    }

    private fun hasInnerAppActionIntent(lower: String): Boolean {
        return lower.contains("kholera") || lower.contains("garera") || lower.contains("chalayera") ||
            lower.contains("search") || lower.contains("khoj") ||
            lower.contains("play") || lower.contains("bajau") ||
            lower.contains("tap") || lower.contains("click") || lower.contains("thich") ||
            lower.contains("scroll") || lower.contains("swipe") ||
            lower.contains("type") || lower.contains("write") ||
            lower.contains("dekhau") || lower.contains("like") || lower.contains("follow")
    }

    private fun launchAppByNameOrAlias(query: String): String? {
        val clean = query.lowercase(Locale.ROOT).trim()

        // Common Alias mapping
        val packageMap = mapOf(
            "youtube" to "com.google.android.youtube",
            "yt" to "com.google.android.youtube",
            "युट्युब" to "com.google.android.youtube",
            "facebook" to "com.facebook.katana",
            "fb" to "com.facebook.katana",
            "फेसबुक" to "com.facebook.katana",
            "whatsapp" to "com.whatsapp",
            "ह्वाट्सएप" to "com.whatsapp",
            "messenger" to "com.facebook.orca",
            "मेसेन्जर" to "com.facebook.orca",
            "instagram" to "com.instagram.android",
            "insta" to "com.instagram.android",
            "इन्स्टाग्राम" to "com.instagram.android",
            "tiktok" to "com.zhiliaoapp.musically",
            "टिकटक" to "com.zhiliaoapp.musically",
            "free fire" to "com.dts.freefireth",
            "freefire" to "com.dts.freefireth",
            "ff" to "com.dts.freefireth",
            "pubg" to "com.tencent.ig",
            "chrome" to "com.android.chrome",
            "google" to "com.google.android.googlequicksearchbox",
            "gmail" to "com.google.android.gm",
            "maps" to "com.google.android.apps.maps",
            "calculator" to "com.google.android.calculator",
            "camera" to "com.android.camera",
            "settings" to "com.android.settings"
        )

        // 1. Check known alias
        val knownPkg = packageMap[clean]
        if (knownPkg != null) {
            val launched = actionManager.launchAppByPackage(knownPkg)
            if (launched) return clean.replaceFirstChar { it.uppercase() }
        }

        // 2. Query all installed launchable apps
        val installed = actionManager.getInstalledApps()
        val matched = installed.firstOrNull {
            it.appName.lowercase(Locale.ROOT).contains(clean) ||
                    clean.contains(it.appName.lowercase(Locale.ROOT)) ||
                    it.packageName.lowercase(Locale.ROOT).contains(clean)
        }

        if (matched != null) {
            val launched = actionManager.launchAppByPackage(matched.packageName)
            if (launched) return matched.appName
        }

        // 3. Fallback: Try launching by openWebsite if it's a web service
        val webFallbackMap = mapOf(
            "youtube" to "https://www.youtube.com",
            "facebook" to "https://www.facebook.com",
            "instagram" to "https://www.instagram.com",
            "tiktok" to "https://www.tiktok.com",
            "google" to "https://www.google.com"
        )
        val url = webFallbackMap[clean]
        if (url != null) {
            actionManager.openWebsite(url)
            return clean.replaceFirstChar { it.uppercase() }
        }

        return null
    }

    private fun dialContactOrNumber(query: String): Boolean {
        return actionManager.contactCallManager.makePhoneCall(query).first
    }

    private fun toggleTorch(enable: Boolean) {
        try {
            val camManager = context.getSystemService(Context.CAMERA_SERVICE) as? android.hardware.camera2.CameraManager
            val cameraId = camManager?.cameraIdList?.firstOrNull() ?: return
            camManager.setTorchMode(cameraId, enable)
        } catch (_: Exception) {}
    }

    private fun adjustVolume(increase: Boolean) {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val direction = if (increase) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        } catch (_: Exception) {}
    }
}
