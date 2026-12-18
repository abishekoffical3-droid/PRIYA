package com.example.authorization

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.accessibility.PriyaAccessibilityService
import com.example.accessibility.PriyaPermissionHelper
import com.example.data.security.SecureStorageManager
import com.example.notifications.PriyaNotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class MobilePermissionDomain(
    val id: String,
    val titleEn: String,
    val titleNp: String,
    val capabilityDescNp: String,
    val capabilityDescEn: String,
    val requiresSpecialSystemToggle: Boolean
) {
    MICROPHONE(
        id = "microphone",
        titleEn = "Microphone",
        titleNp = "माइक्रोफोन (Microphone)",
        capabilityDescNp = "Voice Command र Conversation",
        capabilityDescEn = "Continuous voice commands and natural conversation",
        requiresSpecialSystemToggle = false
    ),
    CONTACTS(
        id = "contacts",
        titleEn = "Contacts",
        titleNp = "सम्पर्क (Contacts)",
        capabilityDescNp = "अनुमति दिएपछि सम्पर्क खोज्ने",
        capabilityDescEn = "Look up contacts when calling or messaging after permission",
        requiresSpecialSystemToggle = false
    ),
    NOTIFICATIONS(
        id = "notifications",
        titleEn = "Notifications",
        titleNp = "सूचना (Notifications)",
        capabilityDescNp = "Notification पढ्ने/व्यवस्थापन गर्ने, उपलब्ध अनुमति अनुसार",
        capabilityDescEn = "Read & manage notifications within granted Android listener limits",
        requiresSpecialSystemToggle = true
    ),
    CALENDAR(
        id = "calendar",
        titleEn = "Calendar",
        titleNp = "क्यालेन्डर (Calendar)",
        capabilityDescNp = "Event र Reminder व्यवस्थापन",
        capabilityDescEn = "Read & create calendar events and voice reminders",
        requiresSpecialSystemToggle = false
    ),
    FILES(
        id = "files",
        titleEn = "Files",
        titleNp = "फाइलहरू (Files - SAF)",
        capabilityDescNp = "अनुमति प्राप्त फाइल पढ्ने/व्यवस्थापन गर्ने",
        capabilityDescEn = "Access only user-selected folders/documents via Android Storage Access Framework",
        requiresSpecialSystemToggle = true
    ),
    ACCESSIBILITY(
        id = "accessibility",
        titleEn = "Accessibility",
        titleNp = "एक्सेसिबिलिटी (Accessibility)",
        capabilityDescNp = "स्वीकृत Accessibility कार्यहरू",
        capabilityDescEn = "Approved screen reading, scrolling, navigation & in-app taps",
        requiresSpecialSystemToggle = true
    ),
    LOCATION(
        id = "location",
        titleEn = "Location",
        titleNp = "स्थान (Location - Approximate)",
        capabilityDescNp = "अनुमति दिएपछि Location आधारित काम",
        capabilityDescEn = "Approximate location context for weather, maps & local info after permission",
        requiresSpecialSystemToggle = false
    )
}

data class MobilePermissionEntry(
    val domain: MobilePermissionDomain,
    val isGranted: Boolean,
    val statusDetail: String,
    val actionButtonLabel: String
)

data class MobileAuthorizationState(
    val masterAuthorized: Boolean = false,
    val lastUpdatedEpochMs: Long = 0L,
    val entries: List<MobilePermissionEntry> = emptyList(),
    val authorizedFolderCount: Int = 0,
    val grantedCount: Int = 0,
    val totalCount: Int = MobilePermissionDomain.entries.size
)

data class CalendarEventSummary(
    val id: Long,
    val title: String,
    val startTimeMs: Long,
    val location: String
)

data class ContactLookupResult(
    val name: String,
    val phone: String
)

/**
 * Unified "Authorize This Mobile to PRIYA" Manager & Honest Permission Dashboard.
 * Respects Android OS security boundaries and Google Play policies (SAF for files, coarse location,
 * explicit user consent for every dangerous permission & special system toggle).
 */
class MobileAuthorizationManager(
    private val context: Context,
    private val secureStorage: SecureStorageManager
) {
    companion object {
        private const val KEY_MASTER_AUTHORIZED = "priya_mobile_master_authorized"
        private const val KEY_MASTER_UPDATED_AT = "priya_mobile_master_updated_at"
        private const val KEY_AUTHORIZED_FOLDER_URIS = "priya_authorized_saf_uris"
    }

    private val permissionHelper = PriyaPermissionHelper(context)

    private val _state = MutableStateFlow(buildSnapshot())
    val state: StateFlow<MobileAuthorizationState> = _state.asStateFlow()

    fun refreshState(): MobileAuthorizationState {
        val snap = buildSnapshot()
        _state.value = snap
        return snap
    }

    fun setMasterAuthorized(enabled: Boolean) {
        secureStorage.saveBoolean(KEY_MASTER_AUTHORIZED, enabled)
        secureStorage.saveString(KEY_MASTER_UPDATED_AT, System.currentTimeMillis().toString())
        refreshState()
    }

    fun isMasterAuthorized(): Boolean = secureStorage.getBoolean(KEY_MASTER_AUTHORIZED, false)

    fun hasMicrophonePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun hasContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun hasCalendarPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasPostNotificationsPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isNotificationListenerGranted(): Boolean {
        if (PriyaNotificationListenerService.isConnected.value) return true
        return try {
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        } catch (_: Exception) {
            false
        }
    }

    fun isAccessibilityGranted(): Boolean = permissionHelper.isAccessibilityServiceEnabled()

    fun getAuthorizedFileUris(): List<String> {
        val raw = secureStorage.getString(KEY_AUTHORIZED_FOLDER_URIS, "[]")
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx -> arr.optString(idx).takeIf { it.isNotBlank() } }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun registerAuthorizedUri(uri: Uri) {
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: Exception) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
        }
        val existing = getAuthorizedFileUris().toMutableList()
        val uriStr = uri.toString()
        if (uriStr !in existing) {
            existing.add(uriStr)
            val arr = JSONArray(existing)
            secureStorage.saveString(KEY_AUTHORIZED_FOLDER_URIS, arr.toString())
        }
        refreshState()
    }

    fun clearAuthorizedFileUris() {
        getAuthorizedFileUris().forEach { uriStr ->
            try {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(uriStr),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) {}
        }
        secureStorage.saveString(KEY_AUTHORIZED_FOLDER_URIS, "[]")
        refreshState()
    }

    /**
     * Returns Android runtime permissions still missing so the Activity launcher can request them in one batch.
     */
    fun getMissingRuntimePermissions(): Array<String> {
        val missing = mutableListOf<String>()
        if (!hasMicrophonePermission()) missing.add(Manifest.permission.RECORD_AUDIO)
        if (!hasContactsPermission()) missing.add(Manifest.permission.READ_CONTACTS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPostNotificationsPermission()) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.READ_CALENDAR)
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.WRITE_CALENDAR)
        }
        if (!hasLocationPermission()) missing.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        return missing.toTypedArray()
    }

    private fun buildSnapshot(): MobileAuthorizationState {
        val mic = hasMicrophonePermission()
        val contacts = hasContactsPermission()
        val notifListener = isNotificationListenerGranted()
        val postNotif = hasPostNotificationsPermission()
        val notificationsGranted = notifListener && postNotif
        val calendar = hasCalendarPermission()
        val safUris = getAuthorizedFileUris()
        val filesGranted = safUris.isNotEmpty()
        val accessibility = isAccessibilityGranted()
        val location = hasLocationPermission()

        val entries = listOf(
            MobilePermissionEntry(
                domain = MobilePermissionDomain.MICROPHONE,
                isGranted = mic,
                statusDetail = if (mic) "Granted • Continuous Voice & Conversation active" else "Tap Grant to allow voice recognition",
                actionButtonLabel = if (mic) "Active" else "Grant"
            ),
            MobilePermissionEntry(
                domain = MobilePermissionDomain.CONTACTS,
                isGranted = contacts,
                statusDetail = if (contacts) "Granted • Contact lookup enabled" else "Tap Grant to search contacts by voice",
                actionButtonLabel = if (contacts) "Active" else "Grant"
            ),
            MobilePermissionEntry(
                domain = MobilePermissionDomain.NOTIFICATIONS,
                isGranted = notificationsGranted,
                statusDetail = when {
                    notifListener && postNotif -> "Granted • Reader & Alerts active"
                    postNotif -> "Needs Notification Access toggle in Android Settings"
                    else -> "Grant notification permission & listener access"
                },
                actionButtonLabel = if (notificationsGranted) "Active" else "Settings"
            ),
            MobilePermissionEntry(
                domain = MobilePermissionDomain.CALENDAR,
                isGranted = calendar,
                statusDetail = if (calendar) "Granted • Events & Reminders ready" else "Tap Grant to read & add calendar events",
                actionButtonLabel = if (calendar) "Active" else "Grant"
            ),
            MobilePermissionEntry(
                domain = MobilePermissionDomain.FILES,
                isGranted = filesGranted,
                statusDetail = if (filesGranted) "${safUris.size} folder/file(s) authorized via Android Picker" else "Select folder or file (Play-compliant SAF)",
                actionButtonLabel = if (filesGranted) "Add More" else "Authorize"
            ),
            MobilePermissionEntry(
                domain = MobilePermissionDomain.ACCESSIBILITY,
                isGranted = accessibility,
                statusDetail = if (accessibility) "Active • Screen read & approved taps enabled" else "Enable PRIYA AI in Android Accessibility Settings",
                actionButtonLabel = if (accessibility) "Active" else "Open OS"
            ),
            MobilePermissionEntry(
                domain = MobilePermissionDomain.LOCATION,
                isGranted = location,
                statusDetail = if (location) "Granted • Approximate location ready" else "Tap Grant for location-aware commands",
                actionButtonLabel = if (location) "Active" else "Grant"
            )
        )

        val master = isMasterAuthorized()
        return MobileAuthorizationState(
            masterAuthorized = master,
            lastUpdatedEpochMs = secureStorage.getString(KEY_MASTER_UPDATED_AT, "0").toLongOrNull() ?: 0L,
            entries = entries,
            authorizedFolderCount = safUris.size,
            grantedCount = entries.count { it.isGranted },
            totalCount = entries.size
        )
    }

    // =========================================================================
    // AUTHORIZED SYSTEM OPERATIONS (RUNS ONLY WITHIN GRANTED OS PERMISSIONS)
    // =========================================================================

    fun searchContacts(query: String, limit: Int = 5): List<ContactLookupResult> {
        if (!hasContactsPermission() || query.isBlank()) return emptyList()
        val results = mutableListOf<ContactLookupResult>()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val args = arrayOf("%${query.trim()}%")
        try {
            context.contentResolver.query(uri, projection, selection, args, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val phoneIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && results.size < limit) {
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                    val phone = if (phoneIdx >= 0) cursor.getString(phoneIdx).orEmpty() else ""
                    if (name.isNotBlank() && phone.isNotBlank()) {
                        results.add(ContactLookupResult(name, phone))
                    }
                }
            }
        } catch (_: Exception) {}
        return results
    }

    fun getUpcomingCalendarEvents(limit: Int = 5): List<CalendarEventSummary> {
        if (!hasCalendarPermission()) return emptyList()
        val now = System.currentTimeMillis()
        val list = mutableListOf<CalendarEventSummary>()
        val projection = arrayOf(
            CalendarContract.Events._ID,
            CalendarContract.Events.TITLE,
            CalendarContract.Events.DTSTART,
            CalendarContract.Events.EVENT_LOCATION
        )
        val selection = "${CalendarContract.Events.DTSTART} >= ?"
        val selectionArgs = arrayOf(now.toString())
        try {
            context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${CalendarContract.Events.DTSTART} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CalendarContract.Events._ID)
                val titleIdx = cursor.getColumnIndex(CalendarContract.Events.TITLE)
                val startIdx = cursor.getColumnIndex(CalendarContract.Events.DTSTART)
                val locIdx = cursor.getColumnIndex(CalendarContract.Events.EVENT_LOCATION)
                while (cursor.moveToNext() && list.size < limit) {
                    val title = if (titleIdx >= 0) cursor.getString(titleIdx).orEmpty() else ""
                    if (title.isNotBlank()) {
                        list.add(
                            CalendarEventSummary(
                                id = if (idIdx >= 0) cursor.getLong(idIdx) else 0L,
                                title = title,
                                startTimeMs = if (startIdx >= 0) cursor.getLong(startIdx) else now,
                                location = if (locIdx >= 0) cursor.getString(locIdx).orEmpty() else ""
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {}
        return list
    }

    fun addCalendarEventOrReminder(
        title: String,
        startMillis: Long,
        durationMinutes: Int = 30,
        description: String = "Scheduled via PRIYA AI"
    ): Pair<Boolean, String> {
        val cleanTitle = title.trim().ifBlank { "PRIYA Reminder" }
        val endMillis = startMillis + (durationMinutes * 60_000L)
        if (hasCalendarPermission()) {
            try {
                var calendarId = -1L
                context.contentResolver.query(
                    CalendarContract.Calendars.CONTENT_URI,
                    arrayOf(CalendarContract.Calendars._ID),
                    null,
                    null,
                    null
                )?.use { cur ->
                    if (cur.moveToFirst()) calendarId = cur.getLong(0)
                }
                if (calendarId >= 0L) {
                    val values = ContentValues().apply {
                        put(CalendarContract.Events.DTSTART, startMillis)
                        put(CalendarContract.Events.DTEND, endMillis)
                        put(CalendarContract.Events.TITLE, cleanTitle)
                        put(CalendarContract.Events.DESCRIPTION, description)
                        put(CalendarContract.Events.CALENDAR_ID, calendarId)
                        put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                    }
                    val inserted = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
                    if (inserted != null) {
                        val fmt = SimpleDateFormat("MMM dd, hh:mm a", Locale.ENGLISH).format(Date(startMillis))
                        return true to "Calendar event '$cleanTitle' ($fmt) save bhayo, Boss!"
                    }
                }
            } catch (_: Exception) {}
        }
        // Safe zero-permission Calendar Intent fallback
        return try {
            val intent = Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.Events.TITLE, cleanTitle)
                putExtra(CalendarContract.Events.DESCRIPTION, description)
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true to "Calendar ma '$cleanTitle' add garna dialog khole, Boss!"
        } catch (_: Exception) {
            false to "Calendar kholna sakiyena — Permissions Dashboard bata Calendar permission dinuhos."
        }
    }

    @SuppressLint("MissingPermission")
    fun getApproximateLocationSummary(): String {
        if (!hasLocationPermission()) {
            return "Location permission diyeko chhaina — Mobile Authorization bata Location allow garnuhos."
        }
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            val loc = lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm?.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
            if (loc != null) {
                "Approximate location available: Lat ${"%.3f".format(loc.latitude)}, Lon ${"%.3f".format(loc.longitude)}."
            } else {
                "Location permission active chha, tara ahile cached coordinate bhetiyena."
            }
        } catch (_: Exception) {
            "Location service inspect garna sakiyena."
        }
    }

    fun listAuthorizedFilesSummary(limit: Int = 8): List<String> {
        val uris = getAuthorizedFileUris()
        if (uris.isEmpty()) return emptyList()
        val names = mutableListOf<String>()
        for (raw in uris) {
            if (names.size >= limit) break
            try {
                val uri = Uri.parse(raw)
                val docId = DocumentsContract.getTreeDocumentId(uri)
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(uri, docId)
                context.contentResolver.query(
                    childrenUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    while (cursor.moveToNext() && names.size < limit) {
                        val n = cursor.getString(0)
                        if (!n.isNullOrBlank()) names.add(n)
                    }
                }
            } catch (_: Exception) {
                names.add(raw.substringAfterLast('/').take(32))
            }
        }
        return names
    }

    fun openAccessibilitySettings(): Boolean {
        return try {
            context.startActivity(permissionHelper.createAccessibilitySettingsIntent())
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openNotificationListenerSettings(): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openAppDetailsSettings(): Boolean {
        return try {
            context.startActivity(permissionHelper.createAppSettingsIntent())
            true
        } catch (_: Exception) {
            false
        }
    }
}
