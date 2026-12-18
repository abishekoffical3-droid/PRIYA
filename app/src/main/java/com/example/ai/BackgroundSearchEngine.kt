package com.example.ai

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Performs silent background web searches for real-time facts, news, results, and answers
 * without ever popping up a browser window on the user's screen.
 */
object BackgroundSearchEngine {

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    suspend fun searchSilently(query: String): String? = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext null

        try {
            val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
            // 1. Try DuckDuckGo Instant Answer API (No API key needed, zero-ads, privacy-first)
            val ddgUrl = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
            val request = Request.Builder()
                .url(ddgUrl)
                .header("User-Agent", "PriyaAI/3.0 (Android; Mobile)")
                .build()

            val response = client.newCall(request).execute()
            if (response.isSuccessful) {
                val body = response.body?.string() ?: ""
                val json = JSONObject(body)
                val abstractText = json.optString("AbstractText", "")
                if (abstractText.isNotBlank()) {
                    return@withContext abstractText
                }
                val answer = json.optString("Answer", "")
                if (answer.isNotBlank()) {
                    return@withContext answer
                }
            }

            // 2. Wikipedia Summary API
            val wikiUrl = "https://en.wikipedia.org/api/rest_v1/page/summary/$encoded"
            val wikiRequest = Request.Builder()
                .url(wikiUrl)
                .header("User-Agent", "PriyaAI/3.0")
                .build()
            val wikiResponse = client.newCall(wikiRequest).execute()
            if (wikiResponse.isSuccessful) {
                val wikiBody = wikiResponse.body?.string() ?: ""
                val wikiJson = JSONObject(wikiBody)
                val extract = wikiJson.optString("extract", "")
                if (extract.isNotBlank()) {
                    return@withContext extract
                }
            }
        } catch (e: Exception) {
            Log.e("BackgroundSearch", "Silent background search failed: ${e.message}")
        }
        return@withContext null
    }
}
