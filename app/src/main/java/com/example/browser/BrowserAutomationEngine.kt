package com.example.browser

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.actions.ActionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class WebPageExtract(
    val url: String,
    val title: String,
    val textSummary: String,
    val success: Boolean,
    val error: String? = null
)

/**
 * Voice-driven Browser Control & Live Web Reader Engine.
 * Supports:
 * 1. Opening websites or launching Google/YouTube/Maps/Bing searches in the system browser.
 * 2. Fetching and extracting readable web page text / live news / search snippets cleanly in Kotlin.
 */
class BrowserAutomationEngine(
    private val context: Context,
    private val actionManager: ActionManager = ActionManager(context)
) {
    companion object {
        private const val TAG = "BrowserAutomationEngine"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun openUrl(rawUrl: String): Pair<Boolean, String> {
        val normalized = normalizeUrl(rawUrl)
        val ok = actionManager.openWebsite(normalized)
        return if (ok) {
            Pair(true, "Opened $normalized in browser.")
        } else {
            Pair(false, "Could not open URL $normalized.")
        }
    }

    fun searchInBrowser(query: String, engine: String = "google"): Pair<Boolean, String> {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return Pair(false, "Search query is empty.")
        val encoded = Uri.encode(cleanQuery)
        val url = when (engine.lowercase()) {
            "youtube" -> "https://www.youtube.com/results?search_query=$encoded"
            "duckduckgo" -> "https://duckduckgo.com/?q=$encoded"
            "bing" -> "https://www.bing.com/search?q=$encoded"
            "wikipedia" -> "https://en.wikipedia.org/wiki/Special:Search?search=$encoded"
            "maps" -> "https://www.google.com/maps/search/?api=1&query=$encoded"
            else -> "https://www.google.com/search?q=$encoded"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            Pair(true, "Opened $engine search for '$cleanQuery'.")
        } catch (e: Exception) {
            Log.w(TAG, "Browser launch failed: ${e.message}")
            Pair(false, "Could not open browser for '$cleanQuery'.")
        }
    }

    suspend fun fetchAndReadPage(rawUrl: String, maxChars: Int = 1800): WebPageExtract = withContext(Dispatchers.IO) {
        val normalized = normalizeUrl(rawUrl)
        try {
            val req = Request.Builder()
                .url(normalized)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"
                )
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext WebPageExtract(
                        url = normalized,
                        title = "",
                        textSummary = "",
                        success = false,
                        error = "HTTP ${resp.code}"
                    )
                }
                val body = resp.body?.string().orEmpty()
                val title = extractHtmlTitle(body)
                val cleanText = stripHtmlToReadableText(body).take(maxChars)
                if (cleanText.isBlank()) {
                    return@withContext WebPageExtract(
                        url = normalized,
                        title = title,
                        textSummary = "",
                        success = false,
                        error = "No readable text found on page."
                    )
                }
                WebPageExtract(
                    url = normalized,
                    title = title,
                    textSummary = cleanText,
                    success = true
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "fetchAndReadPage failed for $normalized: ${e.message}")
            WebPageExtract(
                url = normalized,
                title = "",
                textSummary = "",
                success = false,
                error = e.localizedMessage ?: "Network error"
            )
        }
    }

    suspend fun searchWebLiveSummary(query: String): String = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext "Empty web query."

        // 1. Try existing silent snippet engine (DuckDuckGo Instant / Wikipedia)
        val quickSnippet = runCatching {
            com.example.ai.BackgroundSearchEngine.searchSilently(clean)
        }.getOrNull()
        if (!quickSnippet.isNullOrBlank()) {
            return@withContext quickSnippet
        }

        // 2. Fallback: Query DuckDuckGo HTML lite / Wikipedia REST API directly
        val wikiResult = fetchWikipediaSummary(clean)
        if (!wikiResult.isNullOrBlank()) {
            return@withContext wikiResult
        }

        val ddgHtml = fetchDuckDuckGoLiteSnippets(clean)
        if (!ddgHtml.isNullOrBlank()) {
            return@withContext ddgHtml
        }

        "No live web summary returned for '$clean'."
    }

    private fun fetchWikipediaSummary(query: String): String? {
        return try {
            val encoded = Uri.encode(query.replace(" ", "_"))
            val req = Request.Builder()
                .url("https://en.wikipedia.org/api/rest_v1/page/summary/$encoded")
                .header("User-Agent", "PriyaAssistant/3.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string().orEmpty())
                val title = json.optString("title")
                val extract = json.optString("extract")
                if (extract.isNotBlank()) "$title: ${extract.take(650)}" else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchDuckDuckGoLiteSnippets(query: String): String? {
        return try {
            val url = "https://lite.duckduckgo.com/lite/?q=${Uri.encode(query)}"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val html = resp.body?.string().orEmpty()
                val text = stripHtmlToReadableText(html).take(900)
                text.takeIf { it.length > 40 }
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${Uri.encode(trimmed)}"
        }
    }

    internal fun extractHtmlTitle(html: String): String {
        val match = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)
        return match?.groupValues?.getOrNull(1)?.let(::decodeBasicEntities)?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
    }

    internal fun stripHtmlToReadableText(html: String): String {
        if (html.isBlank()) return ""
        val withoutScripts = html
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<noscript[^>]*>.*?</noscript>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), " ")
            .replace(Regex("</?(p|div|li|h[1-6]|br|tr)[^>]*>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), " ")
        return decodeBasicEntities(withoutScripts)
            .lines()
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.length >= 3 }
            .joinToString("\n")
    }

    private fun decodeBasicEntities(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
    }
}
