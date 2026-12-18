package com.example.jarvis

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 100% Hands-Free Voice Call Announcer and Voice Answer/Decline Engine.
 * When a call rings, announces the caller's name and listens for "उठाउ" (Answer) or "काट" (Decline).
 */
class JarvisCallAnnouncerManager(private val context: Context) {

    private val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    private val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager

    private val _isCallAnnouncerEnabled = MutableStateFlow(true)
    val isCallAnnouncerEnabled: StateFlow<Boolean> = _isCallAnnouncerEnabled

    private val _incomingCallerName = MutableStateFlow<String?>(null)
    val incomingCallerName: StateFlow<String?> = _incomingCallerName

    private val _isCallRinging = MutableStateFlow(false)
    val isCallRinging: StateFlow<Boolean> = _isCallRinging

    var onIncomingCallRinging: ((callerName: String, number: String) -> Unit)? = null
    var onCallEnded: (() -> Unit)? = null

    private var telephonyCallback: Any? = null

    fun setCallAnnouncerEnabled(enabled: Boolean) {
        _isCallAnnouncerEnabled.value = enabled
    }

    @SuppressLint("NewApi")
    fun startListening() {
        if (!_isCallAnnouncerEnabled.value) return
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            return
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) {
                        handleCallState(state, null)
                    }
                }
                telephonyManager?.registerTelephonyCallback(context.mainExecutor, callback)
                telephonyCallback = callback
            } else {
                @Suppress("DEPRECATION")
                val listener = object : PhoneStateListener() {
                    @Deprecated("Deprecated in Java")
                    override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                        handleCallState(state, phoneNumber)
                    }
                }
                @Suppress("DEPRECATION")
                telephonyManager?.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
                telephonyCallback = listener
            }
        } catch (e: Exception) {
            Log.e("CallAnnouncer", "Error starting call listener: ${e.message}")
        }
    }

    fun stopListening() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (telephonyCallback as? TelephonyCallback)?.let {
                    telephonyManager?.unregisterTelephonyCallback(it)
                }
            } else {
                @Suppress("DEPRECATION")
                (telephonyCallback as? PhoneStateListener)?.let {
                    telephonyManager?.listen(it, PhoneStateListener.LISTEN_NONE)
                }
            }
            telephonyCallback = null
        } catch (e: Exception) {
            Log.e("CallAnnouncer", "Error stopping call listener: ${e.message}")
        }
    }

    private fun handleCallState(state: Int, incomingNumber: String?) {
        when (state) {
            TelephonyManager.CALL_STATE_RINGING -> {
                _isCallRinging.value = true
                val number = incomingNumber ?: "Unknown Number"
                val contactName = resolveContactName(number) ?: number
                _incomingCallerName.value = contactName

                if (_isCallAnnouncerEnabled.value) {
                    onIncomingCallRinging?.invoke(contactName, number)
                }
            }
            TelephonyManager.CALL_STATE_IDLE, TelephonyManager.CALL_STATE_OFFHOOK -> {
                if (_isCallRinging.value) {
                    _isCallRinging.value = false
                    _incomingCallerName.value = null
                    onCallEnded?.invoke()
                }
            }
        }
    }

    /**
     * Hands-free voice command to answer the incoming call
     */
    @SuppressLint("MissingPermission")
    fun answerCall(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED) {
                    telecomManager?.acceptRingingCall()
                    true
                } else {
                    false
                }
            } else {
                false
            }
        } catch (e: Exception) {
            Log.e("CallAnnouncer", "Failed to answer call: ${e.message}")
            false
        }
    }

    /**
     * Hands-free voice command to decline/end the incoming call
     */
    @SuppressLint("MissingPermission")
    fun declineCall(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED) {
                    telecomManager?.endCall()
                    true
                } else {
                    false
                }
            } else {
                false
            }
        } catch (e: Exception) {
            Log.e("CallAnnouncer", "Failed to decline call: ${e.message}")
            false
        }
    }

    private fun resolveContactName(phoneNumber: String): String? {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(phoneNumber))
            val projection = arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME)
            val cursor: Cursor? = context.contentResolver.query(uri, projection, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val index = it.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME)
                    if (index >= 0) it.getString(index) else null
                } else null
            }
        } catch (e: Exception) {
            null
        }
    }
}
