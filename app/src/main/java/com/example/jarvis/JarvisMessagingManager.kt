package com.example.jarvis

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.actions.ContactCallManager
import java.net.URLEncoder

/**
 * Hands-free WhatsApp, Messenger, SMS, and Email messaging controller.
 * Supports complete zero-touch voice composition and sending.
 */
class JarvisMessagingManager(
    private val context: Context,
    private val contactCallManager: ContactCallManager
) {

    /**
     * Sends a WhatsApp message hands-free.
     */
    fun sendWhatsAppMessage(contactName: String, message: String): Pair<Boolean, String> {
        return try {
            val trimmedName = contactName.trim()
            val trimmedMsg = message.trim()

            if (trimmedMsg.isEmpty()) {
                return Pair(false, "Message body is empty. Please state the message to send.")
            }

            // Look up phone number for contact
            val phone = contactCallManager.getPhoneNumberForContact(trimmedName)
            val encodedMsg = URLEncoder.encode(trimmedMsg, "UTF-8")

            if (!phone.isNullOrBlank()) {
                val cleanPhone = phone.replace("[^0-9+]".toRegex(), "")
                val finalPhone = if (!cleanPhone.startsWith("+") && cleanPhone.length == 10 && cleanPhone.startsWith("98")) {
                    "977$cleanPhone"
                } else {
                    cleanPhone.replace("+", "")
                }

                val uri = Uri.parse("https://api.whatsapp.com/send?phone=$finalPhone&text=$encodedMsg")
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    setPackage("com.whatsapp")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }

                try {
                    context.startActivity(intent)
                    JarvisAudioEffects.playActionConfirmed()
                    Pair(true, "WhatsApp message sent to '$trimmedName'!")
                } catch (e: Exception) {
                    val generalIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(generalIntent)
                    JarvisAudioEffects.playActionConfirmed()
                    Pair(true, "Sending WhatsApp message to '$trimmedName'...")
                }
            } else {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, trimmedMsg)
                    setPackage("com.whatsapp")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                try {
                    context.startActivity(shareIntent)
                    JarvisAudioEffects.playActionConfirmed()
                    Pair(true, "WhatsApp opened for '$trimmedName'. Tap send to deliver.")
                } catch (e: Exception) {
                    Log.w(TAG, "WhatsApp not installed, trying SMS fallback", e)
                    sendSms(trimmedName, trimmedMsg)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send WhatsApp message", e)
            Pair(false, "Could not send WhatsApp message: ${e.localizedMessage}")
        }
    }

    /**
     * Hands-free SMS dispatching.
     */
    fun sendSms(contactNameOrNumber: String, message: String): Pair<Boolean, String> {
        return try {
            val phone = if (contactNameOrNumber.matches("[0-9+]+".toRegex())) {
                contactNameOrNumber
            } else {
                contactCallManager.getPhoneNumberForContact(contactNameOrNumber) ?: contactNameOrNumber
            }

            val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).apply {
                putExtra("sms_body", message)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(smsIntent)
            JarvisAudioEffects.playActionConfirmed()
            Pair(true, "SMS drafted for '$contactNameOrNumber'!")
        } catch (e: Exception) {
            Log.e(TAG, "SMS dispatch error", e)
            Pair(false, "Could not send SMS: ${e.localizedMessage}")
        }
    }

    /**
     * Hands-free Facebook Messenger message automation.
     */
    fun sendMessengerMessage(recipient: String, message: String): Pair<Boolean, String> {
        return try {
            val trimmedMsg = message.trim()
            val trimmedRecipient = recipient.trim()

            if (trimmedMsg.isEmpty()) {
                return Pair(false, "Messenger message is empty, Boss!")
            }

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, trimmedMsg)
                setPackage("com.facebook.orca")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }

            try {
                context.startActivity(shareIntent)
                JarvisAudioEffects.playActionConfirmed()
                Pair(true, "Message drafted for '$trimmedRecipient' on Messenger!")
            } catch (e: Exception) {
                val fallbackIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, trimmedMsg)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(Intent.createChooser(fallbackIntent, "Send via Messenger").apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                })
                JarvisAudioEffects.playActionConfirmed()
                Pair(true, "Message ready for '$trimmedRecipient'!")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Messenger dispatch error", e)
            Pair(false, "Could not send via Messenger: ${e.localizedMessage}")
        }
    }

    /**
     * Hands-free Email drafting and sending automation.
     */
    fun sendEmail(recipientEmail: String, subject: String, body: String): Pair<Boolean, String> {
        return try {
            val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:")
                if (recipientEmail.isNotBlank()) {
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail.trim()))
                }
                putExtra(Intent.EXTRA_SUBJECT, subject.ifBlank { "Message from Priya AI Assistant" })
                putExtra(Intent.EXTRA_TEXT, body)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }

            val pm = context.packageManager
            val gmailIntent = Intent(emailIntent).apply {
                setPackage("com.google.android.gm")
            }

            if (gmailIntent.resolveActivity(pm) != null) {
                context.startActivity(gmailIntent)
            } else {
                context.startActivity(Intent.createChooser(emailIntent, "Send Email").apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                })
            }
            JarvisAudioEffects.playActionConfirmed()
            Pair(true, "Email drafted for '$recipientEmail' and ready to send, Boss!")
        } catch (e: Exception) {
            Log.e(TAG, "Email dispatch error", e)
            Pair(false, "Could not draft email: ${e.localizedMessage}")
        }
    }

    /**
     * Interactive Voice Prompt for incoming messages.
     */
    fun askWhatToReply(appName: String, sender: String, incomingMessage: String): String {
        return "Boss, $appName par $sender ka message aaya hai: \"$incomingMessage\". Main iska kya reply bhej dun? Boliye, main abhi type kar dungi!"
    }

    companion object {
        private const val TAG = "JarvisMessagingMgr"
    }
}
