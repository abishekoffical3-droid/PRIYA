package com.example.agent

import org.json.JSONObject

/**
 * Risk classification for actions according to security rules:
 * - LOW_RISK_REVERSIBLE: Screen reading, system navigation, UI inspection, volume, media, alarms, web search
 * - MEDIUM_RISK: Opening apps, web navigation, scrolling, normal taps
 * - HIGH_RISK_CONSEQUENTIAL: Outbound messaging, phone calls, notification replies, file deletion, settings/PC changes.
 *   HIGH_RISK actions REQUIRE explicit user confirmation ("म यो गरूँ त, Boss?").
 */
enum class ActionRiskLevel {
    LOW_RISK_REVERSIBLE,
    MEDIUM_RISK,
    HIGH_RISK_CONSEQUENTIAL
}

/**
 * Supported tools in PRIYA AI Agent Registry
 */
enum class ToolName(val id: String) {
    READ_SCREEN("read_screen"),
    SUMMARIZE_SCREEN("summarize_screen"),
    SEARCH_UI_ELEMENTS("search_ui_elements"),
    TAP_ELEMENT("tap_element"),
    TYPE_TEXT("type_text"),
    SCROLL_SCREEN("scroll_screen"),
    SYSTEM_NAVIGATION("system_navigation"),
    LAUNCH_APP("launch_app"),
    OPEN_URL("open_url"),
    COMPOSE_MESSAGE("compose_message"),
    CALL_CONTACT("call_contact"),
    TAKE_SCREENSHOT("take_screenshot"),
    DEVICE_UTILITY("device_utility"),
    MEDIA_CONTROL("media_control"),
    WINDOWS_PC_ACTION("windows_pc_action"),
    ALARM_TIMER("alarm_timer"),
    WEB_SEARCH("web_search"),
    SEND_NOTIFICATION_REPLY("send_notification_reply"),
    READ_NOTIFICATIONS("read_notifications"),
    BROWSER_AUTOMATION("browser_automation"),
    RUN_PYTHON_AUTOMATION("run_python_automation"),
    IN_APP_SEARCH_AND_ACTION("in_app_search_and_action"),
    AUTONOMOUS_UI_TASK("autonomous_ui_task");

    companion object {
        fun fromId(id: String): ToolName? {
            return entries.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) }
        }
    }
}

/**
 * Parameter definition for a tool schema
 */
data class ToolParam(
    val name: String,
    val type: String, // "string", "number", "boolean"
    val description: String,
    val required: Boolean = true,
    val allowedValues: List<String>? = null
)

/**
 * Metadata and specification for a tool
 */
data class AgentToolDefinition(
    val name: ToolName,
    val displayName: String,
    val description: String,
    val riskLevel: ActionRiskLevel,
    val requiredPermissions: List<String> = emptyList(),
    val parameters: List<ToolParam> = emptyList()
) {
    fun toJsonSchema(): JSONObject {
        val root = JSONObject()
        root.put("name", name.id)
        root.put("description", description)
        val props = JSONObject()
        val requiredList = mutableListOf<String>()

        parameters.forEach { param ->
            val p = JSONObject()
            p.put("type", param.type)
            p.put("description", param.description)
            if (param.allowedValues != null) {
                p.put("enum", org.json.JSONArray(param.allowedValues))
            }
            props.put(param.name, p)
            if (param.required) {
                requiredList.add(param.name)
            }
        }
        val paramsObj = JSONObject()
        paramsObj.put("type", "object")
        paramsObj.put("properties", props)
        paramsObj.put("required", org.json.JSONArray(requiredList))
        root.put("parameters", paramsObj)
        return root
    }
}

/**
 * Invocation request for a tool
 */
data class ToolInvocation(
    val tool: ToolName,
    val arguments: Map<String, Any>,
    val userConfirmed: Boolean = false,
    val rationale: String = ""
)

/**
 * Result of executing an action with verification
 */
sealed class ActionResult {
    data class Success(
        val tool: ToolName,
        val output: String,
        val verified: Boolean = true,
        val verificationDetails: String? = null,
        val executionTimeMs: Long = 0
    ) : ActionResult()

    data class Failure(
        val tool: ToolName,
        val error: String,
        val recoverySuggestion: String? = null,
        val retryable: Boolean = false
    ) : ActionResult()

    data class ConfirmationRequired(
        val tool: ToolName,
        val description: String,
        val invocation: ToolInvocation,
        val promptNepali: String,
        val promptEnglish: String
    ) : ActionResult()
}

/**
 * Timeline item for audit and UI visualization
 */
data class ActionTimelineEvent(
    val id: String = java.util.UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val stepIndex: Int,
    val stepTitle: String,
    val toolName: String,
    val status: TimelineStatus, // PENDING, RUNNING, VERIFIED, FAILED, AWAITING_CONFIRMATION
    val details: String,
    val verificationOutcome: String? = null
)

enum class TimelineStatus {
    PENDING,
    RUNNING,
    AWAITING_CONFIRMATION,
    VERIFIED,
    FAILED,
    CANCELLED
}
