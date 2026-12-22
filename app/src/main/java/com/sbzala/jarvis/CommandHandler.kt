package com.sbzala.jarvis

import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.ContactsContract
import android.speech.tts.TextToSpeech
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CommandHandler {

    fun execute(context: Context, rawCommand: String, tts: TextToSpeech?, onResult: (String) -> Unit) {
        val cmd = rawCommand.lowercase(Locale.getDefault())
            .replace(Regex("^(hey\\s+)?jarvis[,:\\s]*"), "")
            .trim()

        if (cmd.isEmpty()) {
            speak(tts, "Online and ready, sir.")
            onResult("Online and ready, sir.")
            return
        }

        // 1. Check User's Dynamic Custom Commands FIRST
        val customMatch = CommandManager.getAll(context).firstOrNull {
            cmd.contains(it.trigger.lowercase(Locale.getDefault()))
        }
        if (customMatch != null) {
            val reply = performAction(context, customMatch, cmd)
            speak(tts, reply)
            onResult(reply)
            return
        }

        // 2. Direct WhatsApp Message: "whatsapp message 9876543210 hello" OR "whatsapp message rahul hello"
        if (cmd.startsWith("whatsapp message ") || cmd.startsWith("send whatsapp ")) {
            val body = cmd.replaceFirst(Regex("^(whatsapp message|send whatsapp)\\s+"), "").trim()
            val reply = handleMessage(context, body, isWhatsApp = true)
            speak(tts, reply)
            onResult(reply)
            return
        }

        // 3. Direct SMS Message: "sms 9876543210 hello" OR "message rahul hello"
        if (cmd.startsWith("sms ") || cmd.startsWith("text ") || cmd.startsWith("send sms ")) {
            val body = cmd.replaceFirst(Regex("^(send sms|sms|text)\\s+"), "").trim()
            val reply = handleMessage(context, body, isWhatsApp = false)
            speak(tts, reply)
            onResult(reply)
            return
        }

        // 4. Built-in Quick Protocols
        val instantReply: String? = when {
            cmd.contains("next reel") || cmd.contains("scroll up") || cmd.contains("swipe up") || cmd.contains("agali reel") -> {
                if (JarvisAccessibilityService.instance?.scrollUp() == true) "Scrolling up." else "Enable Accessibility first."
            }
            cmd.contains("previous reel") || cmd.contains("scroll down") || cmd.contains("swipe down") -> {
                if (JarvisAccessibilityService.instance?.scrollDown() == true) "Scrolling down." else "Enable Accessibility first."
            }
            cmd.contains("flashlight on") || cmd.contains("torch on") -> {
                if (setFlashlight(context, true)) "Flashlight engaged." else "Torch unavailable."
            }
            cmd.contains("flashlight off") || cmd.contains("torch off") -> {
                if (setFlashlight(context, false)) "Flashlight offline." else "Torch unavailable."
            }
            cmd.contains("volume up") || cmd.contains("avaj vadhare") -> {
                adjustVolume(context, AudioManager.ADJUST_RAISE); "Volume increased."
            }
            cmd.contains("volume down") || cmd.contains("avaj ochho") -> {
                adjustVolume(context, AudioManager.ADJUST_LOWER); "Volume lowered."
            }
            cmd.startsWith("youtube ") -> {
                val topic = cmd.removePrefix("youtube ").trim()
                openUrl(context, "https://www.youtube.com/results?search_query=${Uri.encode(topic)}")
                "Searching YouTube for $topic"
            }
            cmd.startsWith("google ") || cmd.startsWith("search ") -> {
                val q = cmd.replaceFirst(Regex("^(google|search)\\s+"), "").trim()
                openUrl(context, "https://www.google.com/search?q=${Uri.encode(q)}")
                "Searching Google for $q"
            }
            cmd.contains("open whatsapp") || cmd == "whatsapp" -> {
                if (openApp(context, "com.whatsapp") || openApp(context, "com.whatsapp.w4b")) "Opening WhatsApp."
                else "WhatsApp not installed."
            }
            cmd.contains("open youtube") || cmd == "youtube" -> {
                if (openApp(context, "com.google.android.youtube")) "Opening YouTube."
                else { openUrl(context, "https://www.youtube.com/"); "Opening YouTube." }
            }
            cmd.contains("open instagram") || cmd == "instagram" -> {
                if (openApp(context, "com.instagram.android")) "Opening Instagram."
                else { openUrl(context, "https://www.instagram.com/"); "Opening Instagram." }
            }
            cmd.contains("time") || cmd.contains("samay") || cmd.contains("ketla vagya") -> {
                "It is ${SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())}"
            }
            cmd.contains("date") || cmd.contains("tarikh") -> {
                "Today is ${SimpleDateFormat("EEEE, dd MMM yyyy", Locale.getDefault()).format(Date())}"
            }
            else -> null
        }

        if (instantReply != null) {
            speak(tts, instantReply)
            onResult(instantReply)
        } else {
            // 5. Fallback to Gemini AI Brain
            onResult("Analyzing...")
            JarvisBrain.ask(context, rawCommand) { aiReply ->
                speak(tts, aiReply)
                onResult(aiReply)
            }
        }
    }

    private fun handleMessage(context: Context, body: String, isWhatsApp: Boolean): String {
        val parts = body.split(" ", limit = 2)
        if (parts.isEmpty() || parts[0].isBlank()) {
            return "Please say contact name or number and message."
        }
        val target = parts[0].trim()
        val msg = parts.getOrNull(1)?.trim() ?: ""

        // Check if target is a phone number or a contact name
        val phone = if (target.matches(Regex("^[+]?[0-9]{7,15}$"))) {
            target
        } else {
            findPhoneByName(context, target) ?: return "Contact '$target' not found. Allow Contacts permission or say number."
        }

        val cleanPhone = phone.replace(Regex("[^0-9+]"), "")
        return if (isWhatsApp) {
            val waPhone = if (cleanPhone.length == 10) "91$cleanPhone" else cleanPhone.removePrefix("+")
            val url = "https://wa.me/$waPhone?text=${Uri.encode(msg)}"
            openUrl(context, url)
            "Opening WhatsApp message to $target."
        } else {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$cleanPhone")).apply {
                putExtra("sms_body", msg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Opening SMS to $target."
        }
    }

    private fun findPhoneByName(context: Context, name: String): String? {
        return try {
            val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            val cursor: Cursor? = context.contentResolver.query(
                uri, projection,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$name%"),
                null
            )
            cursor?.use {
                if (it.moveToFirst()) return it.getString(1)
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun performAction(context: Context, custom: CustomCommand, fullCmd: String): String {
        return when (custom.action) {
            "OPEN_APP" -> {
                if (custom.packageName.isNotBlank() && openApp(context, custom.packageName)) {
                    "Opening ${custom.appName}."
                } else {
                    "Could not open ${custom.appName}."
                }
            }
            "SCROLL_UP" -> if (JarvisAccessibilityService.instance?.scrollUp() == true) "Scrolling up." else "Enable Accessibility first."
            "SCROLL_DOWN" -> if (JarvisAccessibilityService.instance?.scrollDown() == true) "Scrolling down." else "Enable Accessibility first."
            "FLASH_ON" -> if (setFlashlight(context, true)) "Flashlight on." else "Torch unavailable."
            "FLASH_OFF" -> if (setFlashlight(context, false)) "Flashlight off." else "Torch unavailable."
            "VOL_UP" -> { adjustVolume(context, AudioManager.ADJUST_RAISE); "Volume up." }
            "VOL_DOWN" -> { adjustVolume(context, AudioManager.ADJUST_LOWER); "Volume down." }
            "SEARCH_YT" -> {
                val q = fullCmd.replace(custom.trigger.lowercase(Locale.getDefault()), "").trim().ifEmpty { custom.appName }
                openUrl(context, "https://www.youtube.com/results?search_query=${Uri.encode(q)}")
                "Searching YouTube for $q"
            }
            "SEARCH_GOOGLE" -> {
                val q = fullCmd.replace(custom.trigger.lowercase(Locale.getDefault()), "").trim().ifEmpty { custom.appName }
                openUrl(context, "https://www.google.com/search?q=${Uri.encode(q)}")
                "Searching Google for $q"
            }
            else -> "Executed ${custom.trigger}"
        }
    }

    private fun setFlashlight(context: Context, on: Boolean): Boolean {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull() ?: return false
            cm.setTorchMode(id, on)
            true
        } catch (_: Exception) { false }
    }

    private fun adjustVolume(context: Context, direction: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
    }

    private fun openApp(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true
    }

    private fun openUrl(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun speak(tts: TextToSpeech?, text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_tts")
    }
}
