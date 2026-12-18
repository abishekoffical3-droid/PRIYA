package com.example.actions

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import com.example.accessibility.PriyaAccessibilityService

data class InstalledApp(
    val appName: String,
    val packageName: String
)

data class QuickService(
    val id: String,
    val name: String,
    val packageName: String,
    val webFallbackUrl: String,
    val searchUrlTemplate: String? = null
)

class ActionManager(
    private val context: Context,
    val contactCallManager: ContactCallManager = ContactCallManager(context),
    val musicManager: MusicManager = MusicManager(context),
    val webGameManager: WebGameManager = WebGameManager(context)
) {

    val quickServices = listOf(
        QuickService("google", "Google", "com.google.android.googlequicksearchbox", "https://www.google.com", "https://www.google.com/search?q=%s"),
        QuickService("youtube", "YouTube", "com.google.android.youtube", "https://www.youtube.com", "https://www.youtube.com/results?search_query=%s"),
        QuickService("yt_music", "YouTube Music", "com.google.android.apps.youtube.music", "https://music.youtube.com"),
        QuickService("spotify", "Spotify", "com.spotify.music", "https://open.spotify.com"),
        QuickService("facebook", "Facebook", "com.facebook.katana", "https://www.facebook.com"),
        QuickService("messenger", "Messenger", "com.facebook.orca", "https://www.messenger.com"),
        QuickService("instagram", "Instagram", "com.instagram.android", "https://www.instagram.com"),
        QuickService("tiktok", "TikTok", "com.zhiliaoapp.musically", "https://www.tiktok.com"),
        QuickService("whatsapp", "WhatsApp", "com.whatsapp", "https://web.whatsapp.com"),
        QuickService("telegram", "Telegram", "org.telegram.messenger", "https://web.telegram.org"),
        QuickService("chrome", "Google Chrome", "com.android.chrome", "https://www.google.com"),
        QuickService("gmail", "Gmail", "com.google.android.gm", "https://mail.google.com"),
        QuickService("drive", "Google Drive", "com.google.android.apps.docs", "https://drive.google.com"),
        QuickService("maps", "Google Maps", "com.google.android.apps.maps", "https://maps.google.com", "https://maps.google.com/?q=%s"),
        QuickService("netflix", "Netflix", "com.netflix.mediaclient", "https://www.netflix.com"),
        QuickService("github", "GitHub", "com.github.android", "https://github.com"),
        QuickService("freefire", "Free Fire", "com.dts.freefireth", "https://play.google.com/store/apps/details?id=com.dts.freefireth")
    )

    fun getInstalledApps(): List<InstalledApp> {
        val pm = context.packageManager
        val map = mutableMapOf<String, InstalledApp>()
        try {
            // 1. Query launcher intents (accurate for launchable apps on Android 11+)
            val launcherIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val queryFlags = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                PackageManager.MATCH_ALL
            } else {
                0
            }
            val resolveInfos = pm.queryIntentActivities(launcherIntent, queryFlags)
            for (info in resolveInfos) {
                val pkg = info.activityInfo?.packageName ?: continue
                val label = info.loadLabel(pm).toString().trim()
                if (label.isNotBlank() && pkg != context.packageName) {
                    map[pkg] = InstalledApp(label, pkg)
                }
            }

            // 2. Also check package manager installed applications
            val installed = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            for (app in installed) {
                if (map.containsKey(app.packageName) || app.packageName == context.packageName) continue
                val launchIntent = pm.getLaunchIntentForPackage(app.packageName)
                if (launchIntent != null) {
                    val label = pm.getApplicationLabel(app).toString().trim()
                    if (label.isNotBlank()) {
                        map[app.packageName] = InstalledApp(label, app.packageName)
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return map.values.sortedBy { it.appName.lowercase() }
    }

    fun launchAppByPackage(packageName: String): Boolean {
        return try {
            val pm = context.packageManager
            var intent = pm.getLaunchIntentForPackage(packageName)
            if (intent == null) {
                val queryIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    setPackage(packageName)
                }
                val resolveList = pm.queryIntentActivities(queryIntent, 0)
                if (resolveList.isNotEmpty()) {
                    val actInfo = resolveList.first().activityInfo
                    intent = Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_LAUNCHER)
                        setClassName(actInfo.packageName, actInfo.name)
                    }
                }
            }
            if (intent == null) {
                val anyMainIntent = Intent(Intent.ACTION_MAIN).setPackage(packageName)
                val resolveList = pm.queryIntentActivities(anyMainIntent, 0)
                if (resolveList.isNotEmpty()) {
                    val actInfo = resolveList.first().activityInfo
                    intent = Intent(Intent.ACTION_MAIN).apply {
                        setClassName(actInfo.packageName, actInfo.name)
                    }
                }
            }
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                context.startActivity(intent)
                true
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    fun openWebsite(url: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun searchGoogle(query: String): Boolean {
        val encoded = Uri.encode(query)
        return openWebsite("https://www.google.com/search?q=$encoded")
    }

    fun searchYouTube(query: String): Boolean {
        val encoded = Uri.encode(query)
        // Try YouTube app search first, fallback to browser
        return try {
            val intent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra("query", query)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            openWebsite("https://www.youtube.com/results?search_query=$encoded")
        }
    }

    fun searchMaps(query: String): Boolean {
        val encoded = Uri.encode(query)
        return openWebsite("https://maps.google.com/?q=$encoded")
    }

    fun openSystemSetting(settingType: String): Boolean {
        val action = when (settingType.lowercase()) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return try {
            val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun launchQuickService(serviceId: String): Boolean {
        val service = quickServices.find { it.id == serviceId } ?: return false
        val launched = launchAppByPackage(service.packageName)
        return if (!launched) {
            openWebsite(service.webFallbackUrl)
        } else {
            true
        }
    }

    val appAliases = mapOf(
        "free fire max" to listOf("com.dts.freefiremax", "Free Fire MAX"),
        "ff max" to listOf("com.dts.freefiremax", "Free Fire MAX"),
        "ff" to listOf("com.dts.freefireth", "com.dts.freefiremax", "Free Fire"),
        "free fire" to listOf("com.dts.freefireth", "com.dts.freefiremax", "Free Fire"),
        "freefire" to listOf("com.dts.freefireth", "com.dts.freefiremax", "Free Fire"),
        "फ्री फायर" to listOf("com.dts.freefireth", "com.dts.freefiremax", "Free Fire"),
        "pubg" to listOf("com.tencent.ig", "com.pubg.imobile", "com.rekoo.pubgm", "PUBG"),
        "bgmi" to listOf("com.pubg.imobile", "BGMI"),
        "पब्जी" to listOf("com.tencent.ig", "com.pubg.imobile", "PUBG"),
        "facebook lite" to listOf("com.facebook.lite", "Facebook Lite"),
        "fb lite" to listOf("com.facebook.lite", "Facebook Lite"),
        "fb" to listOf("com.facebook.katana", "com.facebook.lite", "Facebook"),
        "facebook" to listOf("com.facebook.katana", "com.facebook.lite", "Facebook"),
        "फेसबुक" to listOf("com.facebook.katana", "com.facebook.lite", "Facebook"),
        "messenger lite" to listOf("com.facebook.mlite", "Messenger Lite"),
        "messenger" to listOf("com.facebook.orca", "com.facebook.mlite", "Messenger"),
        "मेसेन्जर" to listOf("com.facebook.orca", "com.facebook.mlite", "Messenger"),
        "instagram lite" to listOf("com.instagram.lite", "Instagram Lite"),
        "insta" to listOf("com.instagram.android", "com.instagram.lite", "Instagram"),
        "instagram" to listOf("com.instagram.android", "com.instagram.lite", "Instagram"),
        "इन्स्टाग्राम" to listOf("com.instagram.android", "com.instagram.lite", "Instagram"),
        "youtube music" to listOf("com.google.android.apps.youtube.music", "YouTube Music"),
        "yt music" to listOf("com.google.android.apps.youtube.music", "YouTube Music"),
        "yt" to listOf("com.google.android.youtube", "app.revanced.android.youtube", "YouTube"),
        "youtube" to listOf("com.google.android.youtube", "app.revanced.android.youtube", "YouTube"),
        "युट्युब" to listOf("com.google.android.youtube", "app.revanced.android.youtube", "YouTube"),
        "युटुब" to listOf("com.google.android.youtube", "app.revanced.android.youtube", "YouTube"),
        "whatsapp business" to listOf("com.whatsapp.w4b", "WhatsApp Business"),
        "wa" to listOf("com.whatsapp", "com.whatsapp.w4b", "WhatsApp"),
        "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b", "WhatsApp"),
        "watsapp" to listOf("com.whatsapp", "com.whatsapp.w4b", "WhatsApp"),
        "व्हाट्सएप" to listOf("com.whatsapp", "com.whatsapp.w4b", "WhatsApp"),
        "ह्वाट्सएप" to listOf("com.whatsapp", "com.whatsapp.w4b", "WhatsApp"),
        "tiktok" to listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go", "TikTok"),
        "टिकटक" to listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "TikTok"),
        "tg" to listOf("org.telegram.messenger", "org.telegram.plus", "Telegram"),
        "telegram" to listOf("org.telegram.messenger", "org.telegram.plus", "Telegram"),
        "टेलिग्राम" to listOf("org.telegram.messenger", "Telegram"),
        "esewa" to listOf("com.f1soft.esewa", "eSewa"),
        "e-sewa" to listOf("com.f1soft.esewa", "eSewa"),
        "इसेवा" to listOf("com.f1soft.esewa", "eSewa"),
        "khalti" to listOf("com.khalti", "Khalti"),
        "खल्ती" to listOf("com.khalti", "Khalti"),
        "ime pay" to listOf("com.imemarket.imepay", "IME Pay"),
        "imepay" to listOf("com.imemarket.imepay", "IME Pay"),
        "आइएमई पे" to listOf("com.imemarket.imepay", "IME Pay"),
        "patro" to listOf("com.hamropatro", "Hamro Patro"),
        "hamro patro" to listOf("com.hamropatro", "Hamro Patro"),
        "हाम्रो पात्रो" to listOf("com.hamropatro", "Hamro Patro"),
        "पात्रो" to listOf("com.hamropatro", "Hamro Patro"),
        "daraz" to listOf("com.daraz.android", "Daraz"),
        "दराज" to listOf("com.daraz.android", "Daraz"),
        "pathao" to listOf("com.pathao.user", "Pathao"),
        "पठाओ" to listOf("com.pathao.user", "Pathao"),
        "indrive" to listOf("sinet.startup.inDriver", "inDrive"),
        "snapchat" to listOf("com.snapchat.android", "Snapchat"),
        "snap" to listOf("com.snapchat.android", "Snapchat"),
        "स्न्यापच्याट" to listOf("com.snapchat.android", "Snapchat"),
        "spotify" to listOf("com.spotify.music", "Spotify"),
        "स्पोटिफाइ" to listOf("com.spotify.music", "Spotify"),
        "capcut" to listOf("com.lemon.lvoverseas", "CapCut"),
        "क्यापकट" to listOf("com.lemon.lvoverseas", "CapCut"),
        "netflix" to listOf("com.netflix.mediaclient", "Netflix"),
        "नेटफ्लिक्स" to listOf("com.netflix.mediaclient", "Netflix"),
        "zoom" to listOf("us.zoom.videomeetings", "Zoom"),
        "जुम" to listOf("us.zoom.videomeetings", "Zoom"),
        "chatgpt" to listOf("com.openai.chatgpt", "ChatGPT"),
        "chat gpt" to listOf("com.openai.chatgpt", "ChatGPT"),
        "gemini" to listOf("com.google.android.apps.bard", "Gemini"),
        "google pay" to listOf("com.google.android.apps.nbu.paisa.user", "Google Pay"),
        "gpay" to listOf("com.google.android.apps.nbu.paisa.user", "Google Pay"),
        "play store" to listOf("com.android.vending", "Google Play Store"),
        "playstore" to listOf("com.android.vending", "Google Play Store"),
        "store" to listOf("com.android.vending", "Google Play Store"),
        "प्ले स्टोर" to listOf("com.android.vending", "Google Play Store"),
        "gmail" to listOf("com.google.android.gm", "Gmail"),
        "इमेल" to listOf("com.google.android.gm", "Gmail"),
        "जिमेल" to listOf("com.google.android.gm", "Gmail"),
        "google drive" to listOf("com.google.android.apps.docs", "Google Drive"),
        "drive" to listOf("com.google.android.apps.docs", "Google Drive"),
        "google maps" to listOf("com.google.android.apps.maps", "Google Maps"),
        "maps" to listOf("com.google.android.apps.maps", "Google Maps"),
        "गुगल म्याप" to listOf("com.google.android.apps.maps", "Google Maps"),
        "नक्सा" to listOf("com.google.android.apps.maps", "Google Maps"),
        "files" to listOf("com.google.android.apps.nbu.files", "com.sec.android.app.myfiles", "com.mi.android.globalFileexplorer", "com.android.documentsui", "Files"),
        "file manager" to listOf("com.google.android.apps.nbu.files", "com.sec.android.app.myfiles", "com.mi.android.globalFileexplorer", "com.android.documentsui", "Files"),
        "notes" to listOf("com.google.android.keep", "com.samsung.android.app.notes", "com.miui.notes", "Notes"),
        "keep" to listOf("com.google.android.keep", "Google Keep"),
        "messages" to listOf("com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms", "Messages"),
        "sms" to listOf("com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms", "Messages"),
        "म्यासेज" to listOf("com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms", "Messages"),
        "contacts" to listOf("com.google.android.contacts", "com.samsung.android.app.contacts", "com.android.contacts", "Contacts"),
        "कन्ट्याक्ट" to listOf("com.google.android.contacts", "com.samsung.android.app.contacts", "com.android.contacts", "Contacts"),
        "calendar" to listOf("com.google.android.calendar", "com.samsung.android.calendar", "Calendar"),
        "क्यालेन्डर" to listOf("com.google.android.calendar", "com.samsung.android.calendar", "Calendar")
    )

    fun isAppCapabilityQuestion(query: String): Boolean {
        val lower = query.lowercase().trim()
        val hasAbilityWord = lower.contains("sakxa") || lower.contains("sakxau") || lower.contains("sakchau") ||
                lower.contains("sakcha") || lower.contains("sakchha") || lower.contains("saknu hunchha") ||
                lower.contains("saknu huncha") || lower.contains("can you") || lower.contains("milxa") ||
                lower.contains("milcha") || lower.contains("सक्छ") || lower.contains("सक्छौ") || lower.contains("सक्नुहुन्छ")
        val hasAppWord = lower.contains("app") || lower.contains("एप") || lower.contains("application") ||
                lower.contains("sabai") || lower.contains("सबै") || lower.contains("khol") || lower.contains("open")
        return hasAbilityWord && hasAppWord
    }

    private fun normalizeLabelForMatch(text: String): String {
        return text.lowercase()
            .replace("™", "")
            .replace("®", "")
            .replace(Regex("[^a-z0-9\\u0900-\\u097F]"), "")
    }

    private fun normalizePhoneticTypo(clean: String): String {
        return when (clean) {
            "watsapp", "whatapp", "whatsup", "whatsapp app" -> "whatsapp"
            "instgram", "instagarm", "igram" -> "instagram"
            "facbook", "face book" -> "facebook"
            "utube", "you tube" -> "youtube"
            "mesenger", "massenger" -> "messenger"
            "tik tok" -> "tiktok"
            "snap chat" -> "snapchat"
            "playstore" -> "play store"
            "freefire" -> "free fire"
            "chat gpt" -> "chatgpt"
            else -> clean
        }
    }

    private fun tryLaunchSystemCategory(category: String): Boolean {
        return try {
            val intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun findBestInstalledAppMatch(cleanQuery: String, installedApps: List<InstalledApp>): InstalledApp? {
        if (cleanQuery.isBlank() || installedApps.isEmpty()) return null
        val qLower = normalizePhoneticTypo(cleanQuery.lowercase().trim())
        val qAlpha = normalizeLabelForMatch(qLower)
        val qWords = qLower.split(Regex("\\s+")).filter { it.length >= 2 }

        var bestApp: InstalledApp? = null
        var bestScore = 0

        for (app in installedApps) {
            val appLower = app.appName.lowercase().replace("™", "").replace("®", "").trim()
            val appAlpha = normalizeLabelForMatch(appLower)
            val pkgLower = app.packageName.lowercase()
            var score = 0

            when {
                appLower == qLower -> score = 100
                qAlpha.isNotEmpty() && appAlpha == qAlpha -> score = 96
                qLower.length >= 3 && appLower.startsWith("$qLower ") -> score = 88
                qLower.length >= 3 && appLower.startsWith(qLower) -> score = 84
                qAlpha.length >= 3 && appAlpha.startsWith(qAlpha) -> score = 80
                qLower.length >= 3 && Regex("(?<=^|\\s)${Regex.escape(qLower)}(?=$|\\s)").containsMatchIn(appLower) -> score = 76
                qLower.length >= 3 && appLower.contains(qLower) -> score = 68
                qLower.length >= 4 && qLower.contains(appLower) && appLower.length >= 3 -> score = 62
                qAlpha.length >= 3 && pkgLower.split('.').any { seg -> seg == qAlpha } -> score = 58
                qAlpha.length >= 4 && pkgLower.contains(qAlpha) -> score = 48
                qWords.size >= 2 -> {
                    val appWords = appLower.split(Regex("\\s+"))
                    val matchedWords = qWords.count { qw -> appWords.any { aw -> aw == qw || (qw.length >= 3 && aw.startsWith(qw)) } }
                    if (matchedWords == qWords.size) {
                        score = 72
                    } else if (matchedWords > 0) {
                        score = 30 + matchedWords * 10
                    }
                }
            }

            if (score > bestScore) {
                bestScore = score
                bestApp = app
            }
        }
        return if (bestScore >= 48) bestApp else null
    }

    /**
     * Smart launcher for ALL installed apps, OEM system utilities, and services.
     * Always prioritizes real installed apps on the device BEFORE any web fallback.
     */
    fun openAppOrService(rawTarget: String): Pair<Boolean, String> {
        val lower = rawTarget.trim().lowercase()

        // 0. Capability Questions
        if (isAppCapabilityQuestion(lower)) {
            return Pair(
                true,
                "Yes Boss! I can open all installed apps on your device via voice command, including YouTube, Free Fire, Camera, Facebook, Calculator, WhatsApp, Settings, and more! Which app would you like me to open?"
            )
        }

        val clean = normalizePhoneticTypo(cleanAppQuery(rawTarget, stripModifiers = true))
        val looseClean = normalizePhoneticTypo(cleanAppQuery(rawTarget, stripModifiers = false))

        // Generic "apps" query
        if (clean.isEmpty() || clean == "app" || clean == "apps" || clean == "app haru" || clean == "एप") {
            openSystemSetting("apps")
            return Pair(true, "Opening Apps settings, Boss! Which app would you like to launch?")
        }

        val installedApps = getInstalledApps()

        // 1. Specific Settings sub-screens
        when {
            clean == "wifi settings" || clean == "wi-fi settings" -> {
                openSystemSetting("wifi")
                return Pair(true, "Opening Wi-Fi Settings, Boss!")
            }
            clean == "bluetooth settings" -> {
                openSystemSetting("bluetooth")
                return Pair(true, "Opening Bluetooth Settings, Boss!")
            }
            clean == "display settings" -> {
                openSystemSetting("display")
                return Pair(true, "Opening Display Settings, Boss!")
            }
            clean == "accessibility settings" -> {
                openSystemSetting("accessibility")
                return Pair(true, "Opening Accessibility Settings, Boss!")
            }
            clean == "settings" || clean == "setting" || clean == "सेटिङ" || clean == "सेटिङ्ग" -> {
                openSystemSetting("general")
                return Pair(true, "Opening Device Settings, Boss!")
            }
        }

        // 2. Priority 1: Check ALL installed apps on the device FIRST (exact / normalized / full-modifier match)
        val exactOrLooseInstalled = findBestInstalledAppMatch(looseClean, installedApps)
            ?: if (clean != looseClean) findBestInstalledAppMatch(clean, installedApps) else null

        // Only launch immediately here if score is strong exact/startsWith, or let longer multi-word aliases compete safely
        if (exactOrLooseInstalled != null &&
            (normalizeLabelForMatch(exactOrLooseInstalled.appName) == normalizeLabelForMatch(looseClean) ||
                normalizeLabelForMatch(exactOrLooseInstalled.appName) == normalizeLabelForMatch(clean))
        ) {
            if (launchAppByPackage(exactOrLooseInstalled.packageName)) {
                return Pair(true, "Opening ${exactOrLooseInstalled.appName}, Boss!")
            }
        }

        // 3. Priority 2: Well-known multi-variant aliases (checked longest key first so "youtube music" wins over "youtube")
        val sortedAliases = appAliases.entries.sortedByDescending { it.key.length }
        for ((aliasKey, targets) in sortedAliases) {
            val aliasPattern = Regex("(?<=^|\\s)${Regex.escape(aliasKey)}(?=$|\\s)")
            val matchesAlias = looseClean == aliasKey || clean == aliasKey ||
                aliasPattern.containsMatchIn(looseClean) || aliasPattern.containsMatchIn(clean)
            if (matchesAlias) {
                val appLabel = targets.last()
                val pkgList = targets.dropLast(1)
                for (pkg in pkgList) {
                    if (launchAppByPackage(pkg)) {
                        return Pair(true, "Opening $appLabel, Boss!")
                    }
                }
                // Try matching installed app by the alias's friendly label (e.g., Facebook Lite, WhatsApp Business)
                val installedAliasMatch = findBestInstalledAppMatch(appLabel, installedApps)
                if (installedAliasMatch != null && launchAppByPackage(installedAliasMatch.packageName)) {
                    return Pair(true, "Opening ${installedAliasMatch.appName}, Boss!")
                }
            }
        }

        // 4. Priority 3: Dedicated System Apps (Camera, Gallery, Clock, Dialer, Calculator, Messages, Contacts, Calendar, Browser)
        if (clean.contains("camera") || clean.contains("क्यामेरा") || clean.contains("photo khich") || clean.contains("फोटो खिच्") || clean == "फोटो") {
            val camApp = installedApps.firstOrNull {
                val l = it.appName.lowercase()
                l == "camera" || l.contains("camera") || it.packageName.contains("camera", ignoreCase = true)
            }
            if (camApp != null && launchAppByPackage(camApp.packageName)) {
                return Pair(true, "Opening ${camApp.appName}, Boss!")
            }
            val stillCamOk = try {
                val camIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(camIntent)
                true
            } catch (_: Exception) {
                try {
                    val fallbackCam = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(fallbackCam)
                    true
                } catch (_: Exception) {
                    false
                }
            }
            if (stillCamOk) return Pair(true, "Opening Camera, Boss!")
        }

        if (clean.contains("gallery") || clean.contains("ग्यालरी") || clean == "photos" || clean.contains("तस्विर")) {
            val galleryApp = installedApps.firstOrNull {
                val l = it.appName.lowercase()
                l.contains("gallery") || l == "photos" || l.contains("google photos") || l.contains("album")
            }
            if (galleryApp != null && launchAppByPackage(galleryApp.packageName)) {
                return Pair(true, "Opening ${galleryApp.appName}, Boss!")
            }
            if (tryLaunchSystemCategory(Intent.CATEGORY_APP_GALLERY)) {
                return Pair(true, "Opening Gallery, Boss!")
            }
            val viewImgOk = try {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    type = "image/*"
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } catch (_: Exception) { false }
            if (viewImgOk) return Pair(true, "Opening Gallery, Boss!")
        }

        if (clean.contains("calculator") || clean.contains("क्यालकुलेटर") || clean.contains("calculat") || clean.contains("हिसाब")) {
            val calcApp = installedApps.firstOrNull {
                it.appName.lowercase().contains("calculator") || it.appName.lowercase() == "calc"
            }
            if (calcApp != null && launchAppByPackage(calcApp.packageName)) {
                return Pair(true, "Opening ${calcApp.appName}, Boss!")
            }
            if (tryLaunchSystemCategory(Intent.CATEGORY_APP_CALCULATOR)) {
                return Pair(true, "Opening Calculator, Boss!")
            }
            openWebsite("https://www.google.com/search?q=calculator")
            return Pair(true, "Opening Calculator in browser...")
        }

        if (clean.contains("clock") || clean.contains("alarm") || clean.contains("घडी") || clean.contains("अलार्म")) {
            val clockApp = installedApps.firstOrNull { it.appName.lowercase().contains("clock") }
            if (clockApp != null && launchAppByPackage(clockApp.packageName)) {
                return Pair(true, "Opening ${clockApp.appName}, Boss!")
            }
            val alarmOk = try {
                val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } catch (_: Exception) { false }
            if (alarmOk) return Pair(true, "Opening Clock & Alarm, Boss!")
        }

        if (clean == "dialer" || clean == "phone" || clean == "फोन" || clean.contains("डायल") || clean == "call") {
            val dialOk = try {
                val intent = Intent(Intent.ACTION_DIAL).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } catch (_: Exception) { false }
            if (dialOk) return Pair(true, "Opening Phone Dialer, Boss!")
        }

        if (clean == "messages" || clean == "message" || clean == "sms" || clean == "म्यासेज") {
            val msgApp = installedApps.firstOrNull { it.appName.lowercase().contains("messages") }
            if (msgApp != null && launchAppByPackage(msgApp.packageName)) {
                return Pair(true, "Opening ${msgApp.appName}, Boss!")
            }
            if (tryLaunchSystemCategory(Intent.CATEGORY_APP_MESSAGING)) {
                return Pair(true, "Opening Messages, Boss!")
            }
        }

        if (clean == "contacts" || clean == "contact" || clean.contains("कन्ट्याक्ट")) {
            val contactsApp = installedApps.firstOrNull { it.appName.lowercase().contains("contacts") }
            if (contactsApp != null && launchAppByPackage(contactsApp.packageName)) {
                return Pair(true, "Opening ${contactsApp.appName}, Boss!")
            }
            if (tryLaunchSystemCategory(Intent.CATEGORY_APP_CONTACTS)) {
                return Pair(true, "Opening Contacts, Boss!")
            }
        }

        if (clean == "calendar" || clean.contains("क्यालेन्डर")) {
            val calApp = installedApps.firstOrNull { it.appName.lowercase().contains("calendar") }
            if (calApp != null && launchAppByPackage(calApp.packageName)) {
                return Pair(true, "Opening ${calApp.appName}, Boss!")
            }
            if (tryLaunchSystemCategory(Intent.CATEGORY_APP_CALENDAR)) {
                return Pair(true, "Opening Calendar, Boss!")
            }
        }

        if (clean.contains("chrome") || clean.contains("browser") || clean.contains("ब्राउजर") || clean.contains("इन्टरनेट") || clean == "google") {
            val targetPkg = if (clean == "google") "com.google.android.googlequicksearchbox" else "com.android.chrome"
            if (launchAppByPackage(targetPkg)) {
                val name = if (clean == "google") "Google" else "Chrome"
                return Pair(true, "Opening $name, Boss!")
            }
            val browserApp = installedApps.firstOrNull {
                val l = it.appName.lowercase()
                if (clean == "google") l == "google" else (l.contains("chrome") || l.contains("browser"))
            }
            if (browserApp != null && launchAppByPackage(browserApp.packageName)) {
                return Pair(true, "Opening ${browserApp.appName}, Boss!")
            }
            openWebsite("https://www.google.com")
            return Pair(true, "Opening Browser, Boss!")
        }

        // 5. Priority 4: Fuzzy / Prefix / Substring match across ALL remaining installed apps
        if (exactOrLooseInstalled != null && launchAppByPackage(exactOrLooseInstalled.packageName)) {
            return Pair(true, "Opening ${exactOrLooseInstalled.appName}, Boss!")
        }

        // 6. Priority 5: Quick Services Web Fallback ONLY if app is NOT installed on the phone
        val matchedService = quickServices.sortedByDescending { it.name.length }.firstOrNull { s ->
            val sName = s.name.lowercase()
            s.id == clean || sName == clean || sName == looseClean ||
                Regex("(?<=^|\\s)${Regex.escape(sName)}(?=$|\\s)").containsMatchIn(looseClean)
        }
        if (matchedService != null) {
            if (launchQuickService(matchedService.id)) {
                return Pair(true, "Opening ${matchedService.name}, Boss!")
            }
        }

        // 7. Priority 6: Play Store Search Fallback (allowing user to install missing app)
        return try {
            val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=${Uri.encode(clean)}&c=apps")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(marketIntent)
            Pair(true, "App '$clean' is not installed; searching Google Play Store, Boss...")
        } catch (e: Exception) {
            openWebsite("https://play.google.com/store/search?q=${Uri.encode(clean)}&c=apps")
            Pair(true, "Searching Google Play Store for '$clean', Boss...")
        }
    }

    internal fun cleanAppQuery(input: String, stripModifiers: Boolean = true): String {
        val multiWordPhrases = listOf(
            "kholdinxu k hernu man xa", "k hernu man xa", "k herna man xa",
            "hernu man xa", "herna man xa", "hernu xa", "herna xa",
            "open garide na", "open garideu", "open garide", "open gardinu na",
            "open gardinu", "open gardeu na", "open gardeu", "open gara na",
            "open gara", "open gar", "open please", "open app", "launch app",
            "sabai apps kholna", "sabai apps", "sabi apps", "application haru", "app haru",
            "kholna paryo", "kholnu paro", "kholnu paryo", "khol deu", "khol dinu",
            "kholdinus na", "kholdeu na", "kholideu na", "kholide na", "khola na", "kholna",
            "chalaideu na", "chalaide na", "chalaidinu na", "chalau na",
            "hey priya", "suna priya", "suna na", "hera priya", "ok priya", "oi priya",
            "mero lagi", "mro lagi", "khelne ho", "khelna man xa", "man xa",
            "खोल्दिनुस् न", "खोल्देउ न", "खोलिदेउ न", "खोल्नु पर्यो", "खोल न", "चलाइदेउ न"
        )
        var cleaned = input.lowercase().trim().trimEnd('?', '!', '.', ',', '।')
        for (phrase in multiWordPhrases) {
            val pattern = Regex("(?<=^|\\s)${Regex.escape(phrase)}(?=$|\\s)")
            cleaned = cleaned.replace(pattern, " ")
        }

        // Word-boundary verb & wake fillers (never strips inside app names like Instagram, Snapchat, TikTok, Kotak)
        val coreFillers = mutableListOf(
            "priya", "प्रिया", "sunana", "hera", "plz", "please", "kripaya", "hajur",
            "malai", "malaai", "lai", "लाई", "aba", "ahile", "aaja",
            "kholdinxu", "kholdinus", "kholdinu", "kholdeu", "kholde", "kholidinus", "kholideu",
            "kholide", "kholnu", "kholnus", "kholna", "khola", "khol",
            "खोल्दिनुस्", "खोल्दिनुस", "खोल्देउ", "खोल्दे", "खोलिदेउ", "खोलिदिनु", "खोल्नुहोस्", "खोल्नुस्", "खोल्नुस", "खोल्नु", "खोल", "खोलो",
            "chalaideu", "chalaide", "chalaidinu", "chalaunu", "chalau", "chalao",
            "चलाइदेउ", "चलाइदे", "चलाउनु", "चलाउ",
            "open", "launch", "khelau", "kheldeu", "khel", "खेल्ने", "खेल", "गेम",
            "paryo", "paro", "ta", "na", "deu", "dinu", "dinus", "bhaneko", "vaneko",
            "chahi", "chaahi", "gar", "gara", "gardeu", "garideu", "garide", "gardinu", "garidinu",
            "गर", "गरिदेउ", "गर्देउ", "न"
        )
        if (stripModifiers) {
            coreFillers.addAll(
                listOf(
                    "the", "my", "mero", "mro", "ko", "yo", "tyo", "yei", "hai", "ni",
                    "apps", "app", "application", "एप्स", "एप", "एप्लिकेशन", "game"
                )
            )
        }
        val fillerRegex = Regex(
            "(?<=^|\\s)(?:" + coreFillers.joinToString("|") { Regex.escape(it) } + ")(?=$|\\s|[?!.,।])"
        )
        cleaned = cleaned.replace(fillerRegex, " ")
        return cleaned.replace(Regex("\\s+"), " ").trim().trimEnd('?', '!', '.', ',', '।')
    }

    fun playVoiceDj(query: String): Pair<Boolean, String> {
        val lower = query.lowercase().trim()
        val currentPackage = PriyaAccessibilityService.activePackageName.value
        val isInAppIntent = lower.contains("yo app ma") || lower.contains("yo appma") ||
                lower.contains("this app") || lower.contains("yesma") || lower.contains("यसमा") || lower.contains("यो एपमा")

        val phraseFillers = listOf(
            "yo app ma", "yo appma", "this app", "yesma", "यो एपमा", "यसमा",
            "youtube ma", "spotify ma", "play gara na", "play gara", "play gardeu", "play gar",
            "bajaideu na", "yo yo"
        )
        var cleanSong = lower
        for (phrase in phraseFillers) {
            cleanSong = cleanSong.replace(Regex("(?<=^|\\s)${Regex.escape(phrase)}(?=$|\\s)"), " ")
        }
        val songWordFillers = listOf(
            "youtube", "spotify", "geet", "गीत", "songs", "song", "sangs", "sang", "गाना", "video",
            "yo", "bajaideu", "bajaau", "bajau", "बजाइदेउ", "बजाउ", "बजाइ",
            "play", "सुनाउ", "sunaideu", "sunaau", "ko", "को", "ma", "मा", "euta", "एउटा", "plz", "please"
        )
        val songFillerRegex = Regex(
            "(?<=^|\\s)(?:" + songWordFillers.joinToString("|") { Regex.escape(it) } + ")(?=$|\\s|[?!.,])"
        )
        cleanSong = cleanSong.replace(songFillerRegex, " ").replace(Regex("\\s+"), " ").trim()

        if (cleanSong.isBlank()) cleanSong = "Trending Nepali Songs"

        // If user is currently inside YouTube or specified YouTube:
        if (currentPackage.contains("youtube") || lower.contains("youtube") || isInAppIntent) {
            searchYouTube(cleanSong)
            com.example.jarvis.JarvisAudioEffects.playProtocolEngaged()
            return Pair(true, "Haan Boss! Playing '$cleanSong' on YouTube! Enjoy! 🎵")
        }

        if (lower.contains("spotify") || currentPackage.contains("spotify")) {
            val spotifyUri = Uri.parse("spotify:search:" + Uri.encode(cleanSong))
            val intent = Intent(Intent.ACTION_VIEW, spotifyUri).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            return try {
                context.startActivity(intent)
                com.example.jarvis.JarvisAudioEffects.playProtocolEngaged()
                Pair(true, "Opening Spotify for '$cleanSong', Boss!")
            } catch (e: Exception) {
                searchYouTube(cleanSong)
                com.example.jarvis.JarvisAudioEffects.playProtocolEngaged()
                Pair(true, "Spotify not found, playing '$cleanSong' on YouTube!")
            }
        }

        searchYouTube(cleanSong)
        com.example.jarvis.JarvisAudioEffects.playProtocolEngaged()
        return Pair(true, "Playing '$cleanSong' on YouTube, Boss! Enjoy! 🎵")
    }

    // Natural Language Voice & Command Intent detection
    fun parseAndExecuteIntent(spokenText: String): Pair<Boolean, String>? {
        val lower = spokenText.trim().lowercase()

        // 0. App Voice Capability Question ("aba priya le sabai apps kholna sakxa voice comand le", "can you open all apps")
        if (isAppCapabilityQuestion(lower)) {
            return Pair(
                true,
                "Yes Boss! I can open all installed apps on your device via voice command, including YouTube, Free Fire, Camera, Facebook, Calculator, WhatsApp, Settings, and more! Which app would you like me to open?"
            )
        }

        val app = context.applicationContext as? com.example.PriyaApplication

        // 0.0 Emergency SOS / Red Alert Protocol ("help me", "emergency", "म खतरामा छु", "sos", "red alert")
        if (lower.contains("help me") || lower.contains("emergency") || lower.contains("sos") ||
            lower.contains("red alert") || lower.contains("खतरा") || lower.contains("म खतरामा") || lower.contains("गुहार") || lower.contains("मलाई बचाउ")
        ) {
            val emgMgr = app?.jarvisEmergencyManager
            if (emgMgr != null) {
                return emgMgr.triggerRedAlert()
            }
        }

        // 0.005 Hands-Free In-App Chat Reply ("yeslai reply gara", "reply to this", "reply gara", "yeslai reply gra")
        val isReplyIntent = lower.contains("reply") || lower.contains("रिप्लाई") || lower.contains("जवाफ")
        if (isReplyIntent && (
                lower.contains("yeslai") || lower.contains("yesma") || lower.contains("this") ||
                lower.contains("to this") || lower.contains("gara") || lower.contains("gar") ||
                lower.contains("gardeu") || lower.contains("deu") || lower.contains("gra") ||
                lower.contains("pathau") || lower.contains("पठाउ") || lower.startsWith("reply") ||
                lower.startsWith("रिप्लाई")
            )) {
            var replyBody = lower
                .replace(Regex("^(yeslai|yesma|this|to this)\\s*reply\\s*(gara|gar|gra|gardeu|deu)?"), "")
                .replace(Regex("^reply\\s*(gara|gar|gra|gardeu|deu)?"), "")
                .replace(Regex("^(यसलाई|यसमा)\\s*रिप्लाई\\s*(गर|गरिदेउ|देउ)?"), "")
                .replace(Regex("^रिप्लाई\\s*(गर|गरिदेउ|देउ)?"), "")
                .replace("yeslai reply gara", "")
                .replace("yeslai reply gra", "")
                .replace("yeslai reply", "")
                .replace("reply gara", "")
                .replace("reply gra", "")
                .replace("reply gar", "")
                .replace("reply gardeu", "")
                .replace("reply", "")
                .replace("भनिदेउ", "").replace("भन", "")
                .trim()

            if (replyBody.isBlank()) {
                return Pair(
                    true,
                    "Boss, yeslai k reply pathaune ho? Boliye, ma tapai ko tyo message turunta type garera pathaidinchhu! (Example: reply gara ma bholi aauchu)"
                )
            } else {
                // 1. Try sending via Accessibility in active window (WhatsApp, Messenger, Instagram, Messages)
                val sentViaAccessibility = PriyaAccessibilityService.typeAndSendReply(replyBody)
                if (sentViaAccessibility) {
                    com.example.jarvis.JarvisAudioEffects.playProtocolEngaged()
                    return Pair(true, "Haan Boss! Current app ma '$replyBody' type garera reply pathaide! ✅")
                }

                // 2. Try sending via Notification RemoteInput if not in active window
                val notif = com.example.notifications.PriyaNotificationListenerService.latestNotification.value
                if (notif != null) {
                    val sentDirect = com.example.notifications.PriyaNotificationListenerService.sendReply(context, notif, replyBody)
                    if (sentDirect) {
                        com.example.jarvis.JarvisAudioEffects.playProtocolEngaged()
                        return Pair(true, "Haan Boss! ${notif.appName} ma ${notif.sender} lai '$replyBody' reply pathaide! ✅")
                    }
                }

                return Pair(false, "Boss, kripaya chat kholnuhos, ma turunta tapai ko reply type garera pathaidinchhu!")
            }
        }

        // 0.01 Hands-Free Voice Alarms & Quick Timers ("अलार्म", "alarm", "timer", "काउन्टडाउन")
        val alarmTimerMgr = app?.jarvisAlarmTimerManager
        if (alarmTimerMgr != null) {
            val alarmResult = alarmTimerMgr.parseAndExecute(lower)
            if (alarmResult != null) {
                return alarmResult
            }
        }

        // 0.02 Direct YouTube & Spotify Voice DJ ("YouTube ma geet bajaideu", "yo app ma yo yo sang play gara", "Spotify ma song", "geet bajaideu")
        val hasPlayVerb = lower.contains("baja") || lower.contains("play") || lower.contains("बजाउ") ||
                lower.contains("बजाइदेउ") || lower.contains("बजाइ") || lower.contains("सुनाउ") || lower.contains("sunaideu")
        val hasSongNoun = lower.contains("youtube") || lower.contains("spotify") || lower.contains("geet") ||
                lower.contains("गीत") || lower.contains("song") || lower.contains("sang") || lower.contains("गाना") ||
                lower.contains("music") || lower.contains("yo app ma") || lower.contains("yo appma") || lower.contains("yesma")

        if (hasPlayVerb && hasSongNoun) {
            return playVoiceDj(lower)
        }

        // 0.1 JARVIS Multi-Step Protocols ("morning protocol", "gaming protocol", "status report", "phone ko status", "night protocol", "focus protocol")
        for (protocol in com.example.jarvis.JarvisProtocolType.entries) {
            if (protocol.voiceKeywords.any { lower.contains(it) }) {
                val protoMgr = app?.jarvisProtocolManager
                if (protoMgr != null) {
                    val result = protoMgr.executeProtocol(protocol)
                    return Pair(result.success, result.spokenResponse)
                }
            }
        }

        // 0.15 Real Hardware & Accessibility Controls
        if (lower.contains("lock phone") || lower.contains("screen lock") || lower.contains("lock screen") ||
            lower.contains("screen off") || lower.contains("phone lock") || lower.contains("फोन लक")
        ) {
            val locked = PriyaAccessibilityService.performLockScreen()
            return if (locked) {
                com.example.jarvis.JarvisAudioEffects.playProtocolEngaged()
                Pair(true, "Screen locked using Accessibility Service, Boss.")
            } else {
                Pair(false, "Please enable PRIYA Accessibility Service in Settings to lock screen hands-free.")
            }
        }

        if (lower.contains("next video") || lower.contains("swipe left") || lower.contains("next reel")) {
            val swiped = PriyaAccessibilityService.performHorizontalSwipe(toLeft = true)
            return if (swiped) Pair(true, "Swiped left.") else Pair(false, "Enable Accessibility Service for hands-free swiping.")
        }
        if (lower.contains("prev video") || lower.contains("previous video") || lower.contains("swipe right")) {
            val swiped = PriyaAccessibilityService.performHorizontalSwipe(toLeft = false)
            return if (swiped) Pair(true, "Swiped right.") else Pair(false, "Enable Accessibility Service for hands-free swiping.")
        }

        if (lower.contains("volume") && (lower.contains("%") || lower.any { it.isDigit() })) {
            val digits = lower.filter { it.isDigit() }.toIntOrNull()?.coerceIn(0, 100)
            if (digits != null) {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
                val maxVol = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
                am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, (digits * maxVol) / 100, android.media.AudioManager.FLAG_SHOW_UI)
                com.example.jarvis.JarvisAudioEffects.playActionConfirmed()
                return Pair(true, "Volume set to $digits%.")
            }
        }

        if (lower.contains("brightness") || lower.contains("display brightness")) {
            val intent = Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return Pair(true, "Opened Display & Brightness settings.")
        }

        if (lower.contains("wifi on") || lower.contains("turn on wifi") || lower.contains("wifi off") || lower.contains("turn off wifi") || lower.contains("wifi settings")) {
            val intent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                Intent(android.provider.Settings.Panel.ACTION_WIFI)
            } else {
                Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)
            }.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return Pair(true, "Opened Wi-Fi controls.")
        }

        // 0.2 Flashlight / Torch Control ("torch bala", "flashlight on", "torch banda gara")
        if (lower.contains("torch") || lower.contains("flashlight") || lower.contains("फ्ल्यासलाइट") || lower.contains("टर्च")) {
            val protoMgr = app?.jarvisProtocolManager
            if (protoMgr != null) {
                val turnOff = lower.contains("off") || lower.contains("banda") || lower.contains("niva") || lower.contains("बन्द") || lower.contains("निभा")
                return protoMgr.toggleFlashlight(!turnOff)
            }
        }

        // 0.3 Hands-Free WhatsApp Messaging ("whatsapp ma Ram lai hello vanera pathaideu", "whatsapp message to Ram: k gardai chau")
        if (lower.contains("whatsapp") && (lower.contains("pathau") || lower.contains("pathaideu") || lower.contains("send") || lower.contains("message") || lower.contains("सन्देश"))) {
            val msgMgr = app?.jarvisMessagingManager
            if (msgMgr != null) {
                var targetName = ""
                var messageBody = ""
                if (lower.contains(" lai ") || lower.contains(" लाई ")) {
                    val splitWord = if (lower.contains(" lai ")) " lai " else " लाई "
                    val parts = lower.split(splitWord, limit = 2)
                    targetName = parts[0].replace(Regex("(?<=^|\\s)(whatsapp|ma|मा|send|message)(?=$|\\s)"), " ").replace(Regex("\\s+"), " ").trim()
                    messageBody = parts.getOrNull(1)
                        ?.replace(Regex("(?<=^|\\s)(pathaideu|pathau|message|vanera|भनेर|पठाइदेउ|पठाउ)(?=$|\\s)"), " ")
                        ?.replace(Regex("\\s+"), " ")
                        ?.trim() ?: ""
                } else if (lower.contains(" to ")) {
                    val afterTo = lower.substringAfter(" to ")
                    val parts = afterTo.split(" saying ", " message ", ":", limit = 2)
                    targetName = parts[0].trim()
                    messageBody = parts.getOrNull(1)?.trim() ?: ""
                }

                if (targetName.isNotEmpty() && messageBody.isNotEmpty()) {
                    return msgMgr.sendWhatsAppMessage(targetName, messageBody)
                } else if (targetName.isNotEmpty()) {
                    return msgMgr.sendWhatsAppMessage(targetName, "नमस्ते!")
                }
            }
        }

        // 0.4 Volume & Sound Control ("volume badha", "volume ghata", "mute gara")
        if (lower.contains("volume") || lower.contains("sound") || lower.contains("आवाज")) {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            if (lower.contains("badha") || lower.contains("up") || lower.contains("increase") || lower.contains("ठूलो") || lower.contains("बढाउ")) {
                am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_RAISE, android.media.AudioManager.FLAG_SHOW_UI)
                com.example.jarvis.JarvisAudioEffects.playActionConfirmed()
                return Pair(true, "Volume increased 🔊")
            } else if (lower.contains("ghata") || lower.contains("down") || lower.contains("decrease") || lower.contains("सानो") || lower.contains("घटाउ")) {
                am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_LOWER, android.media.AudioManager.FLAG_SHOW_UI)
                com.example.jarvis.JarvisAudioEffects.playActionConfirmed()
                return Pair(true, "Volume decreased 🔉")
            } else if (lower.contains("mute") || lower.contains("silent") || lower.contains("बन्द")) {
                am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 0, android.media.AudioManager.FLAG_SHOW_UI)
                com.example.jarvis.JarvisAudioEffects.playActionConfirmed()
                return Pair(true, "Volume muted 🔇")
            }
        }

        // 0.5 Daily Companion Notifications ("notification dine priya app sadhai 5 ota jati", "दैनिक ५ वटा नोटिफिकेसन")
        if ((lower.contains("notification") || lower.contains("नोटिफिकेसन")) &&
            (lower.contains("sadhai") || lower.contains("daily") || lower.contains("5") || lower.contains("पाँच") || lower.contains("deu") || lower.contains("pathau"))
        ) {
            app?.dailyNotificationManager?.scheduleAllDailyNotifications()
            return Pair(
                true,
                "Yes Boss! I have scheduled 5 daily lifestyle notifications for you—at 08:00 AM, 11:30 AM, 02:30 PM, 06:30 PM, and 10:00 PM!"
            )
        }

        // 1. Phone Calling & Contact Lookups ("phone lagaide Ram lai", "call 9800000000", "कल गर", "सम्पर्क")
        if (lower.startsWith("call ") || lower.contains("phone lagaide") || lower.contains("phone gara") ||
            lower.contains("कल गर") || lower.contains("फोन लगाउ") || lower.contains("फोन गर") ||
            lower.contains("call gara") || lower.startsWith("कल ") || lower.startsWith("फोन ")
        ) {
            val callFillers = listOf(
                "lai phone lagaide", "lai phone gara", "lai call gara",
                "phone lagaide", "phone gara", "call gara", "call",
                "कल गर", "फोन लगाउ", "फोन गर", "लाई", "lai", "कल", "फोन"
            )
            var query = lower
            for (f in callFillers) {
                query = query.replace(Regex("(?<=^|\\s)${Regex.escape(f)}(?=$|\\s)"), " ")
            }
            query = query.replace(Regex("\\s+"), " ").trim()
            if (query.isNotEmpty()) {
                return contactCallManager.makePhoneCall(query)
            }
        }

        // 2. YouTube & Music Playback ("youtube ma ... bajaideu", "play song", "music bajaide", "गीत बजाउ")
        if (lower.contains("stop music") || lower.contains("गीत रोक") || lower.contains("संगीत बन्द गर") || lower.contains("music banda gara")) {
            musicManager.stopMusic()
            return Pair(true, "Music stopped.")
        }
        if (lower.contains("youtube") || lower.contains("music bajaide") || lower.contains("गीत बजाउ") || lower.contains("play music") ||
            lower.contains("play song") || lower.contains("geet bajaide") || lower.contains("गीत लगाउ") ||
            lower.contains("bajaide") || lower.startsWith("play ") || lower.contains(" play gara")
        ) {
            val query = lower
                .replace("youtube ma", "")
                .replace("on youtube", "")
                .replace("youtube", "")
                .replace("music bajaide", "")
                .replace("geet bajaide", "")
                .replace("गीत बजाउ", "")
                .replace("गीत लगाउ", "")
                .replace("play music", "")
                .replace("play song", "")
                .replace("play gara", "")
                .replace("play ", "")
                .replace("bajaideu", "")
                .replace("bajaide", "")
                .replace("khoja", "")
                .trim()
            return musicManager.playMusicQuery(query)
        }

        // 3. Accessibility: Read Screen & Guide Me ("screen red", "screen read", "guide gara", "screen hera", "स्क्रिन पढ")
        if (lower.contains("screen red") || lower.contains("screen read") || lower.contains("read screen") ||
            lower.contains("guide gara") || lower.contains("guide me") || lower.contains("screen herera guide") ||
            lower.contains("screen ma k xa") || lower.contains("screen hera") || lower.contains("स्क्रिन पढ") ||
            lower.contains("के छ स्क्रिनमा") || lower.contains("screen dekha")
        ) {
            val screenSummary = PriyaAccessibilityService.readCurrentScreen()
            return Pair(true, screenSummary)
        }

        // 4. Accessibility: Tap / Click ("tap [name]", "click [name]", "tap on [name]", "मा क्लिक गर", "मा ट्याप गर")
        if (lower.startsWith("tap ") || lower.startsWith("click ") || lower.startsWith("tap on ") || lower.startsWith("click on ") ||
            lower.contains(" ma click gara") || lower.contains(" ma tap gara") || lower.contains(" ma tap") || lower.contains(" ma click") ||
            lower.startsWith("थिच ") || lower.contains("मा थिच")
        ) {
            val target = lower
                .replace("tap on ", "")
                .replace("click on ", "")
                .replace("tap ", "")
                .replace("click ", "")
                .replace(" ma click gara", "")
                .replace(" ma tap gara", "")
                .replace(" ma click", "")
                .replace(" ma tap", "")
                .replace("मा थिच", "")
                .replace("थिच ", "")
                .trim()
            val clicked = PriyaAccessibilityService.clickElementByText(target)
            return if (clicked) {
                Pair(true, "Tapped '$target' on screen, Boss.")
            } else {
                Pair(false, "Target '$target' not found on active screen.")
            }
        }

        // 5. Accessibility: Scrolling ("scroll down", "scroll up", "तल सार", "माथि सार")
        if (lower.contains("scroll down") || lower.contains("tala scroll") || lower.contains("तल स्क्रोल") || lower.contains("तल सार")) {
            val scrolled = PriyaAccessibilityService.scroll(forward = true)
            return Pair(true, if (scrolled) "Scrolled down screen." else "Screen scrolled.")
        }
        if (lower.contains("scroll up") || lower.contains("mathi scroll") || lower.contains("माथि स्क्रोल") || lower.contains("माथि सार")) {
            val scrolled = PriyaAccessibilityService.scroll(forward = false)
            return Pair(true, if (scrolled) "Scrolled up screen." else "Screen scrolled.")
        }

        // 6. Accessibility: Global navigation ("go home", "go back", "होम जाउ", "ब्याक जाउ")
        if (lower.contains("go home") || lower.contains("home screen") || lower.contains("होम जाउ") || lower.contains("होम स्क्रिन")) {
            PriyaAccessibilityService.performHome()
            return Pair(true, "Navigating to Home screen.")
        }
        if (lower.contains("go back") || lower.contains("back jaau") || lower.contains("ब्याक जाउ") || lower.contains("पछाडि जाउ")) {
            PriyaAccessibilityService.performBack()
            return Pair(true, "Navigating back.")
        }
        if (lower.contains("go home") || lower.contains("home ma ja") || lower.contains("होम जाउ") || lower.contains("होम स्क्रिन")) {
            PriyaAccessibilityService.performHome()
            return Pair(true, "Navigating to Home screen.")
        }
        if (lower.contains("go back") || lower.contains("back gara") || lower.contains("पछाडि जाउ") || lower.contains("फर्क")) {
            PriyaAccessibilityService.performBack()
            return Pair(true, "Navigating Back.")
        }
        if (lower.contains("open notifications") || lower.contains("नोटिफिकेसन हेर") || lower.contains("notifications khol")) {
            PriyaAccessibilityService.performNotifications()
            return Pair(true, "Pulling down notification panel.")
        }

        // 7. Browser Games & Arcade
        if (lower.contains("game banaide") || lower.contains("browser ma game") || lower.contains("game banau") ||
            lower.contains("make a game") || lower.contains("play snake") || lower.contains("सर्प खेल") ||
            lower.contains("play game") || lower.contains("brick breaker")
        ) {
            val gameId = if (lower.contains("brick")) "brick_breaker" else if (lower.contains("space")) "space_dodger" else "snake"
            webGameManager.loadGame(gameId)
            webGameManager.openInBrowser()
            return Pair(true, "Launching Neon Arcade Game in browser & web runner...")
        }

        // 8. Specific YouTube / Google Search queries with keywords
        if (lower.contains("youtube search") || lower.contains("search youtube for") || lower.contains("youtube ma search gara") || lower.contains("youtube ma search")) {
            val query = lower.replace("youtube search", "").replace("search youtube for", "").replace("youtube ma search gara", "").replace("youtube ma search", "").trim()
            if (query.isNotEmpty()) {
                searchYouTube(query)
                return Pair(true, "Searching YouTube for '$query'...")
            }
        }
        if (lower.contains("google search") || lower.contains("search google for") || lower.contains("google ma search gara") ||
            lower.contains("google ma khoja") || lower.contains("web search gara") || lower.contains("web search") ||
            lower.contains("internet ma khoja") || lower.contains("गुगलमा खोज") || lower.contains("khojide na") ||
            (lower.startsWith("search ") && !lower.contains("element") && !lower.contains("screen"))
        ) {
            val query = lower
                .replace("google search", "")
                .replace("search google for", "")
                .replace("google ma search gara", "")
                .replace("google ma khoja", "")
                .replace("web search gara", "")
                .replace("web search", "")
                .replace("internet ma khoja", "")
                .replace("गुगलमा खोज", "")
                .replace("khojide na", "")
                .replace(Regex("^search\\s+"), "")
                .replace("gara", "")
                .trim()
            val actualQuery = if (query.isBlank()) "Nepal News and Trending Updates" else query
            searchGoogle(actualQuery)
            return Pair(true, "Searching Google for '$actualQuery', Boss! 🌐🔍")
        }

        // 9. Maps & Directions
        if (lower.contains("open maps") || lower.contains("directions to") || lower.contains("maps khol") || lower.contains("नक्सा खोल")) {
            val destination = lower.replace("open maps", "").replace("directions to", "").replace("maps khol", "").replace("नक्सा खोल", "").trim()
            if (destination.isNotEmpty()) {
                searchMaps(destination)
                return Pair(true, "Finding maps for '$destination'...")
            } else {
                launchQuickService("maps")
                return Pair(true, "Opening Google Maps...")
            }
        }

        // 10. Comprehensive App Launching (Nepali, Romanized, English)
        val hasExplicitOpenVerb = lower.startsWith("open ") ||
                lower.contains(" open ") ||
                lower.startsWith("launch ") ||
                lower.contains(" launch ") ||
                lower.contains("khol") ||
                lower.contains("खोल") ||
                lower.contains("chalaideu") ||
                lower.contains("chalaide") ||
                lower.contains("chalau") ||
                lower.contains("चलाइदेउ") ||
                lower.contains("चलाइदे") ||
                lower.contains("चलाउ") ||
                lower.contains("खोल्नुहोस्") ||
                lower.contains("खोल्नु") ||
                lower.contains("खोल्देउ") ||
                lower.contains("खोलिदेउ")

        // Make sure it's not a query, vision command, or messaging intent
        val isNotOtherIntent = !lower.contains("note bana") &&
                !lower.contains("note lekh") &&
                !lower.contains("नोट लेख") &&
                !lower.contains("photo khich") &&
                !lower.contains("फोटो खिच") &&
                !lower.contains("message patha") &&
                !lower.contains("म्यासेज पठा") &&
                !lower.contains("pathau") &&
                !lower.contains("पठाउ") &&
                !lower.contains("कस्तो") &&
                !lower.contains("के छ") &&
                !lower.contains("भन") &&
                !lower.contains("सुनाउ") &&
                !lower.contains("खर्च") &&
                !lower.contains("हिसाब")

        if (hasExplicitOpenVerb && isNotOtherIntent) {
            val result = openAppOrService(lower)
            if (result.first) {
                return result
            }
        }

        return null
    }
}
