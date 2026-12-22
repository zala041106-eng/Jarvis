package com.sbzala.jarvis

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object ChatHistory {
    private const val PREFS = "jarvis_prefs"
    private const val KEY_CHAT = "chat_history_json"

    fun add(context: Context, user: String, reply: String) {
        val arr = getRawArray(context)
        arr.put(JSONObject().apply {
            put("u", user)
            put("r", reply)
        })
        while (arr.length() > 30) arr.remove(0)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_CHAT, arr.toString()).apply()
    }

    fun getAll(context: Context): List<Pair<String, String>> {
        val arr = getRawArray(context)
        val list = mutableListOf<Pair<String, String>>()
        for (i in arr.length() - 1 downTo 0) {
            val o = arr.getJSONObject(i)
            list.add(o.optString("u") to o.optString("r"))
        }
        return list
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_CHAT).apply()
    }

    private fun getRawArray(context: Context): JSONArray {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CHAT, "[]")
        return try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
    }
}
