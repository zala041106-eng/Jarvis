package com.sbzala.jarvis

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class CustomCommand(
    val trigger: String,
    val appName: String,
    val packageName: String,
    val action: String // "OPEN_APP", "SCROLL_UP", "SCROLL_DOWN", "FLASH_ON", "FLASH_OFF", "VOL_UP", "VOL_DOWN", "SEARCH_YT", "SEARCH_GOOGLE"
)

object CommandManager {
    private const val PREFS = "jarvis_prefs"
    private const val KEY_COMMANDS = "custom_commands_json"

    fun getAll(context: Context): MutableList<CustomCommand> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_COMMANDS, null)

        val list = mutableListOf<CustomCommand>()
        if (raw.isNullOrBlank()) {
            // Default Stark Protocols
            list.add(CustomCommand("whatsapp kholo", "WhatsApp", "com.whatsapp", "OPEN_APP"))
            list.add(CustomCommand("instagram kholo", "Instagram", "com.instagram.android", "OPEN_APP"))
            list.add(CustomCommand("youtube kholo", "YouTube", "com.google.android.youtube", "OPEN_APP"))
            list.add(CustomCommand("next reel", "Instagram / YT", "", "SCROLL_UP"))
            list.add(CustomCommand("previous reel", "Instagram / YT", "", "SCROLL_DOWN"))
            list.add(CustomCommand("light chalu", "System Torch", "", "FLASH_ON"))
            list.add(CustomCommand("light bandh", "System Torch", "", "FLASH_OFF"))
            saveAll(context, list)
            return list
        }

        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    CustomCommand(
                        trigger = o.getString("trigger"),
                        appName = o.getString("appName"),
                        packageName = o.optString("packageName", ""),
                        action = o.getString("action")
                    )
                )
            }
        } catch (_: Exception) { }
        return list
    }

    fun add(context: Context, cmd: CustomCommand) {
        val list = getAll(context)
        list.removeAll { it.trigger.equals(cmd.trigger, ignoreCase = true) }
        list.add(0, cmd)
        saveAll(context, list)
    }

    fun delete(context: Context, trigger: String) {
        val list = getAll(context)
        list.removeAll { it.trigger.equals(trigger, ignoreCase = true) }
        saveAll(context, list)
    }

    private fun saveAll(context: Context, list: List<CustomCommand>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("trigger", it.trigger)
                put("appName", it.appName)
                put("packageName", it.packageName)
                put("action", it.action)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_COMMANDS, arr.toString()).apply()
    }
}
