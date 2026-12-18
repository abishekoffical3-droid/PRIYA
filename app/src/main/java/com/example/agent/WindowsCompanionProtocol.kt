package com.example.agent

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Windows PC Companion Protocol for PRIYA AI.
 * Dispatches authenticated JSON commands over local network to PriyaCompanion running on port 48922.
 */
object WindowsCompanionProtocol {

    private const val TAG = "WindowsCompanion"
    private const val DEFAULT_PORT = 48922

    enum class ConnectionState {
        DISCONNECTED,
        PAIRING_REQUIRED,
        CONNECTED
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .build()

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _pairedPcName = MutableStateFlow<String?>(null)
    val pairedPcName: StateFlow<String?> = _pairedPcName.asStateFlow()

    private val _pairedPcIp = MutableStateFlow<String?>(null)
    val pairedPcIp: StateFlow<String?> = _pairedPcIp.asStateFlow()

    private var pairingAuthToken: String? = null

    val ALLOWLISTED_COMMANDS = listOf(
        "status",
        "lock",
        "launch_app",
        "open_url",
        "media_play_pause",
        "media_next",
        "media_previous",
        "volume_up",
        "volume_down"
    )

    fun pairWithHost(hostIp: String, pcName: String, token: String): Boolean {
        if (hostIp.isBlank() || token.isBlank()) return false
        _pairedPcIp.value = hostIp.trim()
        _pairedPcName.value = pcName.ifBlank { "Windows PC (${hostIp.trim()})" }
        pairingAuthToken = token.trim()
        _connectionState.value = ConnectionState.CONNECTED
        return true
    }

    fun disconnectAndRevoke() {
        _connectionState.value = ConnectionState.DISCONNECTED
        _pairedPcName.value = null
        _pairedPcIp.value = null
        pairingAuthToken = null
    }

    /**
     * Executes an allowlisted command on the paired Windows PC companion HTTP service.
     */
    fun executeCommand(command: String, param: String = ""): ActionResult {
        val host = _pairedPcIp.value
        val token = pairingAuthToken
        if (_connectionState.value != ConnectionState.CONNECTED || host.isNullOrBlank() || token.isNullOrBlank()) {
            return ActionResult.Failure(
                tool = ToolName.WINDOWS_PC_ACTION,
                error = "Windows PC Companion is not connected. Please pair your Windows PC in PRIYA Settings > Computer Control.",
                recoverySuggestion = "Start PriyaCompanion on your Windows PC and enter its local IP and pairing code."
            )
        }

        val normalizedCmd = command.lowercase().trim()
        if (!ALLOWLISTED_COMMANDS.contains(normalizedCmd)) {
            return ActionResult.Failure(
                tool = ToolName.WINDOWS_PC_ACTION,
                error = "Command '$command' is not on the Windows PC companion allowlist. Allowed: $ALLOWLISTED_COMMANDS"
            )
        }

        val pc = _pairedPcName.value ?: "Windows PC"
        val baseHost = if (host.startsWith("http://") || host.startsWith("https://")) host else "http://$host"
        val endpoint = if (baseHost.substringAfter("://").contains(":")) {
            "$baseHost/command"
        } else {
            "$baseHost:$DEFAULT_PORT/command"
        }

        val payload = JSONObject().apply {
            put("action", normalizedCmd)
            put("param", param)
            put("token", token)
            put("timestamp", System.currentTimeMillis())
        }

        return try {
            val body = payload.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder()
                .url(endpoint)
                .header("Authorization", "Bearer $token")
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val replyMessage = try {
                        JSONObject(respBody).optString("message").ifBlank { "Executed '$normalizedCmd' on $pc." }
                    } catch (_: Exception) {
                        "Executed '$normalizedCmd' on $pc."
                    }
                    ActionResult.Success(
                        tool = ToolName.WINDOWS_PC_ACTION,
                        output = replyMessage,
                        verified = true,
                        verificationDetails = "PC $host responded HTTP ${response.code}."
                    )
                } else {
                    ActionResult.Failure(
                        tool = ToolName.WINDOWS_PC_ACTION,
                        error = "PC Companion rejected command (HTTP ${response.code}): ${respBody.ifBlank { response.message }}",
                        recoverySuggestion = "Verify pairing token and ensure PriyaCompanion allows this action."
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Windows PC command dispatch failed: ${e.message}", e)
            ActionResult.Failure(
                tool = ToolName.WINDOWS_PC_ACTION,
                error = "Could not reach $pc at $endpoint (${e.localizedMessage ?: "connection failed"}).",
                recoverySuggestion = "Ensure phone and PC are on the same Wi-Fi and PriyaCompanion is listening on port $DEFAULT_PORT.",
                retryable = true
            )
        }
    }

    fun getSetupInstructions(): String {
        return """
            PRIYA AI Windows PC Companion Setup:
            1. Run PriyaCompanion on your Windows PC (listens on local port $DEFAULT_PORT).
            2. Enter the local IP (e.g. 192.168.1.100) and pairing token in Screen Intelligence > Pair PC.
            3. Once paired, Priya dispatches authenticated HTTP commands over your local Wi-Fi.
        """.trimIndent()
    }
}
