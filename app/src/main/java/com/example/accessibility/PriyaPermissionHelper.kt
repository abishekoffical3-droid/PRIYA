package com.example.accessibility

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat

/**
 * Helper class to inspect and manage runtime permissions for Accessibility,
 * Contacts, File/Storage, Voice Microphone, and Phone Calling, as well as
 * providing the capability structure for voice and screen interactions.
 */
class PriyaPermissionHelper(private val context: Context) {

    companion object {
        const val PERM_ACCESSIBILITY = "android.settings.ACCESSIBILITY_SETTINGS"
        const val PERM_CONTACTS = Manifest.permission.READ_CONTACTS
        const val PERM_CALL_PHONE = Manifest.permission.CALL_PHONE
        const val PERM_RECORD_AUDIO = Manifest.permission.RECORD_AUDIO
    }

    // =========================================================================
    // PERMISSION CHECKS
    // =========================================================================

    /**
     * Check if PriyaAccessibilityService is currently enabled in Android OS Settings.
     */
    fun isAccessibilityServiceEnabled(): Boolean {
        // Fast-path: check in-process companion state
        if (PriyaAccessibilityService.isAccessibilityEnabled.value) {
            return true
        }

        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        val expectedComponentName = ComponentName(context, PriyaAccessibilityService::class.java)

        return enabledServices.any { service ->
            service.resolveInfo.serviceInfo.packageName == expectedComponentName.packageName &&
                    service.resolveInfo.serviceInfo.name == expectedComponentName.className
        }
    }

    /**
     * Check if Contact reading permission is granted.
     */
    fun hasContactPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Check if Phone call making permission is granted.
     */
    fun hasCallPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Check if Microphone audio recording permission is granted.
     */
    fun hasMicrophonePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Get an aggregated snapshot of all critical permissions.
     */
    fun getCurrentPermissionState(): PermissionSnapshot {
        return PermissionSnapshot(
            isAccessibilityEnabled = isAccessibilityServiceEnabled(),
            hasContactPermission = hasContactPermission(),
            hasCallPermission = hasCallPermission(),
            hasMicrophonePermission = hasMicrophonePermission()
        )
    }

    // =========================================================================
    // INTENT BUILDERS
    // =========================================================================

    /**
     * Intent to open the Android Accessibility settings page.
     */
    fun createAccessibilitySettingsIntent(): Intent {
        return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    /**
     * Intent to open the App Details Settings (useful when permission is permanently denied).
     */
    fun createAppSettingsIntent(): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    // =========================================================================
    // CAPABILITY VALIDATION & STRUCTURE
    // =========================================================================

    /**
     * Verify if the app has required permissions to execute a specific capability.
     */
    fun validateCapabilityRequirements(capability: VoiceInteractionCapability): CapabilityRequirementResult {
        return when (capability) {
            is VoiceInteractionCapability.PhoneCall -> {
                if (!hasContactPermission()) {
                    CapabilityRequirementResult(
                        canExecute = false,
                        missingPermission = Manifest.permission.READ_CONTACTS,
                        instructions = "Permission required to access contacts for placing calls."
                    )
                } else if (!hasCallPermission()) {
                    CapabilityRequirementResult(
                        canExecute = false,
                        missingPermission = Manifest.permission.CALL_PHONE,
                        instructions = "Permission required to place phone calls directly."
                    )
                } else {
                    CapabilityRequirementResult(canExecute = true)
                }
            }

            is VoiceInteractionCapability.ScreenControl -> {
                if (!isAccessibilityServiceEnabled()) {
                    CapabilityRequirementResult(
                        canExecute = false,
                        missingPermission = PERM_ACCESSIBILITY,
                        instructions = "Please enable Priya Accessibility in Settings to read screen and tap buttons."
                    )
                } else {
                    CapabilityRequirementResult(canExecute = true)
                }
            }

            is VoiceInteractionCapability.PlayMedia -> {
                CapabilityRequirementResult(canExecute = true)
            }

            is VoiceInteractionCapability.OpenApplication,
            is VoiceInteractionCapability.WebGamePlay -> {
                CapabilityRequirementResult(canExecute = true)
            }
        }
    }
}

// =============================================================================
// DATA MODELS & INTERACTION STRUCTURES
// =============================================================================

/**
 * Snapshot of all critical permissions for UI and background decision-making.
 */
data class PermissionSnapshot(
    val isAccessibilityEnabled: Boolean,
    val hasContactPermission: Boolean,
    val hasCallPermission: Boolean,
    val hasMicrophonePermission: Boolean
) {
    val allRequiredGranted: Boolean
        get() = isAccessibilityEnabled && hasContactPermission && hasCallPermission && hasMicrophonePermission
}

/**
 * Validation result when checking if a capability can run.
 */
data class CapabilityRequirementResult(
    val canExecute: Boolean,
    val missingPermission: String? = null,
    val instructions: String? = null
)

/**
 * Screen interaction actions handled via Accessibility Services.
 */
sealed interface ScreenInteractionCapability {
    data class ReadScreen(val includeContentDescriptions: Boolean = true) : ScreenInteractionCapability
    data class ClickElement(val targetText: String, val exactMatch: Boolean = false) : ScreenInteractionCapability
    data class ScrollScreen(val forward: Boolean = true) : ScreenInteractionCapability
    data class NavigateSystem(val action: SystemNavAction) : ScreenInteractionCapability
}

enum class SystemNavAction {
    HOME,
    BACK,
    RECENTS,
    NOTIFICATIONS,
    QUICK_SETTINGS
}

/**
 * Voice commands and interaction requests structured for Priya AI execution.
 */
sealed interface VoiceInteractionCapability {
    data class PhoneCall(val contactOrNumber: String) : VoiceInteractionCapability
    data class PlayMedia(val searchQuery: String) : VoiceInteractionCapability
    data class OpenApplication(val appQuery: String) : VoiceInteractionCapability
    data class ScreenControl(val screenAction: ScreenInteractionCapability) : VoiceInteractionCapability
    data class WebGamePlay(val gameId: String) : VoiceInteractionCapability
}
