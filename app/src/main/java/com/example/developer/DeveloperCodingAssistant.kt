package com.example.developer

import com.example.agent.PriyaEmotionState
import com.example.agent.PriyaPersonaMode
import com.example.ai.AIProviderManager
import com.example.data.security.SecureStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

enum class CodingLanguage(val id: String, val label: String) {
    KOTLIN("kotlin", "Android Kotlin"),
    REACT_VITE("react_vite", "React / Vite"),
    TYPESCRIPT("typescript", "TypeScript"),
    JAVASCRIPT("javascript", "JavaScript"),
    HTML_CSS("html_css", "HTML / CSS"),
    PYTHON("python", "Python"),
    JAVA("java", "Java"),
    CPP("cpp", "C / C++")
}

data class CodeBackupSnapshot(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val languageId: String,
    val code: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class VersionDiffResult(
    val addedLines: Int,
    val removedLines: Int,
    val unchangedLines: Int,
    val unifiedDiffPreview: String
)

data class GithubRepoSummary(
    val fullName: String,
    val description: String,
    val primaryLanguage: String,
    val stars: Int,
    val defaultBranch: String,
    val rootEntries: List<String>
)

/**
 * Multi-Language Coding, Debugging, Android Build, GitHub Repo & Version Diff Engine
 * for PRIYA Developer Edition.
 * Automatically persists source code backup snapshots before edits and supports line-level version diffing.
 */
class DeveloperCodingAssistant(
    private val aiProviderManager: AIProviderManager,
    private val secureStorage: SecureStorageManager,
    private val vipManager: DeveloperVipManager
) {
    companion object {
        private const val KEY_BACKUPS_JSON = "priya_dev_code_backups_json"
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val _backups = MutableStateFlow(loadBackups())
    val backups: StateFlow<List<CodeBackupSnapshot>> = _backups.asStateFlow()

    /**
     * Automatically saves a restorable backup snapshot before applying or analyzing a code change.
     */
    fun saveBackupSnapshot(label: String, language: CodingLanguage, code: String): CodeBackupSnapshot? {
        if (code.isBlank()) return null
        val snapshot = CodeBackupSnapshot(
            label = label.ifBlank { "${language.label} Backup" },
            languageId = language.id,
            code = code
        )
        val updated = listOf(snapshot) + _backups.value.take(19)
        persistBackups(updated)
        _backups.value = updated
        vipManager.recordDiagnostic("CodeBackup", "Saved snapshot '${snapshot.label}' (${code.lines().size} lines)", isError = false)
        return snapshot
    }

    fun deleteBackupSnapshot(id: String) {
        val updated = _backups.value.filterNot { it.id == id }
        persistBackups(updated)
        _backups.value = updated
    }

    /**
     * Line-by-line deterministic comparison between an older and newer version of source code.
     */
    fun compareVersions(oldCode: String, newCode: String): VersionDiffResult {
        val oldLines = if (oldCode.isEmpty()) emptyList() else oldCode.lines()
        val newLines = if (newCode.isEmpty()) emptyList() else newCode.lines()
        val oldSet = oldLines.toSet()
        val newSet = newLines.toSet()

        val preview = StringBuilder()
        var added = 0
        var removed = 0
        var unchanged = 0

        val maxLen = maxOf(oldLines.size, newLines.size)
        var i = 0
        var j = 0
        while (i < oldLines.size || j < newLines.size) {
            val o = oldLines.getOrNull(i)
            val n = newLines.getOrNull(j)
            when {
                o != null && n != null && o == n -> {
                    unchanged++
                    preview.appendLine("  $o")
                    i++
                    j++
                }
                o != null && o !in newSet -> {
                    removed++
                    preview.appendLine("- $o")
                    i++
                }
                n != null && n !in oldSet -> {
                    added++
                    preview.appendLine("+ $n")
                    j++
                }
                o != null && n != null -> {
                    removed++
                    added++
                    preview.appendLine("- $o")
                    preview.appendLine("+ $n")
                    i++
                    j++
                }
                o != null -> {
                    removed++
                    preview.appendLine("- $o")
                    i++
                }
                n != null -> {
                    added++
                    preview.appendLine("+ $n")
                    j++
                }
                else -> break
            }
            if (i + j > maxLen * 3) break
        }

        return VersionDiffResult(
            addedLines = added,
            removedLines = removed,
            unchangedLines = unchanged,
            unifiedDiffPreview = preview.toString().trim().ifBlank { "No differences detected between both versions." }
        )
    }

    /**
     * Deterministic instant static analyzer + AI deep diagnosis for Error Logs / Gradle / Runtime stacktraces.
     */
    suspend fun analyzeCodeOrError(
        language: CodingLanguage,
        taskMode: String, // "Write / Generate", "Explain", "Debug / Fix Error Log", "Review & Improve", "APK Build Help"
        promptOrInstruction: String,
        codeOrLogInput: String
    ): String {
        if (codeOrLogInput.isNotBlank()) {
            saveBackupSnapshot("Auto-backup before $taskMode", language, codeOrLogInput)
        }

        val quickDiagnosticHints = buildStaticErrorHints(codeOrLogInput)
        val devContext = vipManager.buildDeveloperContextBlock()
        val fullPrompt = buildString {
            appendLine("[PRIYA DEVELOPER EDITION — $taskMode | Language: ${language.label}]")
            appendLine(devContext)
            if (quickDiagnosticHints.isNotBlank()) {
                appendLine("\nLocal Pre-Analysis Hints:\n$quickDiagnosticHints")
            }
            if (promptOrInstruction.isNotBlank()) {
                appendLine("\nDeveloper Request: $promptOrInstruction")
            }
            if (codeOrLogInput.isNotBlank()) {
                appendLine("\nCode / Build Log / Context:\n```\n${codeOrLogInput.take(6000)}\n```")
            }
            appendLine("\nRespond clearly with exact root cause, clean fixed code/commands, and verification checklist (build & test reminder). Be truthful; never invent libraries or test results.")
        }

        return try {
            val res = aiProviderManager.generateResponse(
                prompt = fullPrompt,
                personaMode = PriyaPersonaMode.ASSISTANT_MODE,
                emotionState = PriyaEmotionState.CARING_WORRIED
            )
            if (res.text.isNotBlank()) {
                res.text
            } else {
                buildOfflineCodingFallback(language, taskMode, quickDiagnosticHints)
            }
        } catch (e: Exception) {
            vipManager.recordDiagnostic("CodingAssistant", "AI fallback used: ${e.message}", isError = false)
            buildOfflineCodingFallback(language, taskMode, quickDiagnosticHints)
        }
    }

    /**
     * Fetches real public GitHub repository metadata & root tree via GitHub REST API,
     * then generates an architectural improvement report.
     */
    suspend fun inspectGithubRepository(repoUrlOrSlug: String): Pair<GithubRepoSummary?, String> = withContext(Dispatchers.IO) {
        val slug = extractGithubSlug(repoUrlOrSlug)
            ?: return@withContext null to "Valid GitHub repo format dinuhos, jastai: owner/repo wa https://github.com/owner/repo"

        try {
            val repoReq = Request.Builder()
                .url("https://api.github.com/repos/$slug")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "PRIYA-Developer-Edition")
                .build()

            val repoBody = httpClient.newCall(repoReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext null to "GitHub API le HTTP ${resp.code} pathayo ($slug public ho ra exist garchha ki check garnuhos)."
                }
                resp.body?.string().orEmpty()
            }
            val repoJson = JSONObject(repoBody)
            val fullName = repoJson.optString("full_name", slug)
            val desc = repoJson.optString("description", "No description")
            val primaryLang = repoJson.optString("language", "Mixed")
            val stars = repoJson.optInt("stargazers_count", 0)
            val defaultBranch = repoJson.optString("default_branch", "main")

            val treeReq = Request.Builder()
                .url("https://api.github.com/repos/$slug/contents")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "PRIYA-Developer-Edition")
                .build()

            val entries = mutableListOf<String>()
            runCatching {
                httpClient.newCall(treeReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val arr = JSONArray(resp.body?.string().orEmpty())
                        for (i in 0 until minOf(arr.length(), 25)) {
                            val obj = arr.getJSONObject(i)
                            val typePrefix = if (obj.optString("type") == "dir") "📁" else "📄"
                            entries.add("$typePrefix ${obj.optString("name")}")
                        }
                    }
                }
            }

            val summary = GithubRepoSummary(
                fullName = fullName,
                description = desc,
                primaryLanguage = primaryLang,
                stars = stars,
                defaultBranch = defaultBranch,
                rootEntries = entries
            )

            val aiAnalysis = aiProviderManager.generateResponse(
                prompt = """
                    Analyze this real GitHub repository for developer KARAN:
                    Repo: $fullName | Language: $primaryLang | Branch: $defaultBranch | Stars: $stars
                    Description: $desc
                    Root files/folders: ${entries.joinToString(", ")}
                    Give practical architecture insights, potential build/test improvements, and modularization tips.
                """.trimIndent(),
                personaMode = PriyaPersonaMode.ASSISTANT_MODE
            ).text

            summary to aiAnalysis
        } catch (e: Exception) {
            null to "GitHub repository fetch garna sakiyena (${e.localizedMessage ?: "Network unavailable"}). Paste code or structure directly for local analysis."
        }
    }

    internal fun extractGithubSlug(input: String): String? {
        val cleaned = input.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .removePrefix("github.com/")
            .removeSuffix(".git")
            .trim('/')
        val parts = cleaned.split('/').filter { it.isNotBlank() }
        return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else null
    }

    internal fun buildStaticErrorHints(input: String): String {
        if (input.isBlank()) return ""
        val lower = input.lowercase()
        val hints = mutableListOf<String>()
        if (lower.contains("unresolved reference")) {
            hints.add("• Kotlin Unresolved Reference: Check missing import, misspelled symbol, or Gradle dependency sync in libs.versions.toml.")
        }
        if (lower.contains("argument type mismatch") || lower.contains("type mismatch")) {
            hints.add("• Type Mismatch: Verify parameter types (e.g. Char vs String, Int vs Float, StateFlow vs State).")
        }
        if (lower.contains("not found: value") || lower.contains("cannot find symbol")) {
            hints.add("• Missing Symbol: Verify module visibility (private vs internal/public) and package declaration.")
        }
        if (lower.contains("securityexception") || lower.contains("permission denial")) {
            hints.add("• Android SecurityException: Declare permission in AndroidManifest.xml and check runtime grant before calling OS API.")
        }
        if (lower.contains("nullpointerexception") || lower.contains("cannot read properties of undefined")) {
            hints.add("• Nullability Issue: Guard nullable values safely (`?.let`, `?:`, optional chaining) before dereferencing.")
        }
        if (lower.contains("duplicate class") || lower.contains("manifest merger failed")) {
            hints.add("• Gradle/Manifest Conflict: Check duplicate dependencies or conflicting manifest attributes/tools:replace.")
        }
        if (lower.contains("vite") || lower.contains("eaddrinuse") || lower.contains("module not found")) {
            hints.add("• React/Vite Build Hint: Check package.json dependencies, case-sensitive import paths, and run build verification.")
        }
        return hints.joinToString("\n")
    }

    private fun buildOfflineCodingFallback(
        language: CodingLanguage,
        taskMode: String,
        hints: String
    ): String {
        val sb = StringBuilder()
        sb.appendLine("🔧 ${language.label} — $taskMode (Backup Snapshot Saved)")
        if (hints.isNotBlank()) {
            sb.appendLine("\nDetected Patterns:")
            sb.appendLine(hints)
        } else {
            sb.appendLine("\nNo critical offline error signatures matched automatically.")
        }
        sb.appendLine("\nRecommended Safe Workflow:")
        sb.appendLine("1. Old source backup snapshot has been preserved above.")
        sb.appendLine("2. After applying changes, run Android build (`compile_applet`) or unit tests (`gradle :app:testDebugUnitTest`).")
        return sb.toString().trim()
    }

    private fun persistBackups(list: List<CodeBackupSnapshot>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("label", item.label)
                put("languageId", item.languageId)
                put("code", item.code)
                put("createdAtMs", item.createdAtMs)
            })
        }
        secureStorage.saveString(KEY_BACKUPS_JSON, arr.toString())
    }

    private fun loadBackups(): List<CodeBackupSnapshot> {
        val raw = secureStorage.getString(KEY_BACKUPS_JSON, "[]")
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                CodeBackupSnapshot(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    label = obj.optString("label", "Snapshot"),
                    languageId = obj.optString("languageId", "kotlin"),
                    code = obj.optString("code", ""),
                    createdAtMs = obj.optLong("createdAtMs", 0L)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
