package com.sbzala.jarvis

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object JarvisBrain {

    private const val PREFS = "jarvis_prefs"
    private const val KEY_API = "gemini_api_key"

    fun saveApiKey(context: Context, key: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_API, key.trim())
            .apply()
    }

    fun getApiKey(context: Context): String {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_API, "") ?: ""
    }

    fun ask(context: Context, userMessage: String, onReply: (String) -> Unit) {
        val apiKey = getApiKey(context)
        val mainHandler = Handler(Looper.getMainLooper())

        if (apiKey.isBlank()) {
            mainHandler.post {
                onReply("Please set your Gemini API key first.")
            }
            return
        }

        Thread {
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$apiKey")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                    connectTimeout = 15000
                    readTimeout = 20000
                }

                val systemPrompt = "You are JARVIS, a smart, concise Android voice assistant. " +
                    "Reply in 1 to 2 short sentences so it sounds natural when spoken aloud. " +
                    "Match the user's language (Gujarati, Hindi, or English)."

                val payload = JSONObject().apply {
                    put("system_instruction", JSONObject().apply {
                        put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                    })
                    put("contents", JSONArray().put(
                        JSONObject().apply {
                            put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
                        }
                    ))
                }

                OutputStreamWriter(conn.outputStream).use {
                    it.write(payload.toString())
                }

                val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
                val responseText = BufferedReader(InputStreamReader(stream)).use { it.readText() }

                val reply = if (conn.responseCode in 200..299) {
                    val json = JSONObject(responseText)
                    json.getJSONArray("candidates")
                        .getJSONObject(0)
                        .getJSONObject("content")
                        .getJSONArray("parts")
                        .getJSONObject(0)
                        .getString("text")
                        .trim()
                } else {
                    "AI error (${conn.responseCode}). Check your API key or internet."
                }

                mainHandler.post { onReply(reply) }
            } catch (e: Exception) {
                mainHandler.post { onReply("Network error: ${e.message ?: "try again"}") }
            }
        }.start()
    }
}
