package com.sbzala.jarvis

import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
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
            val msg = "Online and ready, sir."
            speak(tts, msg); onResult(msg)
            return
        }

        // 1. Custom User Commands
        val customMatch = CommandManager.getAll(context).firstOrNull {
            cmd.contains(it.trigger.lowercase(Locale.getDefault()))
        }
        if (customMatch != null) {
            val reply = performAction(context, customMatch, cmd)
            ChatHistory.add(context, rawCommand, reply)
            speak(tts, reply); onResult(reply)
            return
        }

        // 2. Direct Phone Call: "call rahul" or "call 9876543210"
        if (cmd.startsWith("call ") || cmd.contains("call karo")) {
            val target = cmd.replace("call karo", "").removePrefix("call").trim()
            val phone = if (target.matches(Regex("^[+]?[0-9]{7,15}$"))) target
            else findPhoneByName(context, target)
            val reply = if (phone != null) {
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                "Dialing $target."
            } else {
                "Contact '$target' not found."
            }
            ChatHistory.add(context, rawCommand, reply)
            speak(tts, reply); onResult(reply)
            return
        }

        // 3. Set Timer: "timer 5 minutes" or "set timer 30 seconds"
        if (cmd.contains("timer")) {
            val num = Regex("\\d+").find(cmd)?.value?.toIntOrNull() ?: 1
            val seconds = if (cmd.contains("second") || cmd.contains("sec")) num else num * 60
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                putExtra(AlarmClock.EXTRA_MESSAGE, "JARVIS Timer")
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val reply = "Timer set for $num ${if (seconds == num) "seconds" else "minutes"}."
            ChatHistory.add(context, rawCommand, reply)
            speak(tts, reply); onResult(reply)
            return
        }

        // 4. Set Alarm: "alarm 6 30" or "set alarm 7"
        if (cmd.contains("alarm")) {
            val nums = Regex("\\d+").findAll(cmd).map { it.value.toInt() }.toList()
            val hour = nums.getOrNull(0) ?: 7
            val minute = nums.getOrNull(1) ?: 0
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
                putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                putExtra(AlarmClock.EXTRA_MESSAGE, "JARVIS Alarm")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val reply = "Alarm set for $hour:${minute.toString().padStart(2, '0')}."
            ChatHistory.add(context, rawCommand, reply)
            speak(tts, reply); onResult(reply)
            return
        }

        // 5. WhatsApp & SMS Messages
        if (cmd.startsWith("whatsapp message ") || cmd.startsWith("send whatsapp ")) {
            val body = cmd.replaceFirst(Regex("^(whatsapp message|send whatsapp)\\s+"), "").trim()
            val reply = handleMessage(context, body, isWhatsApp = true)
            ChatHistory.add(context, rawCommand, reply)
            speak(tts, reply); onResult(reply)
            return
        }
        if (cmd.startsWith("sms ") || cmd.startsWith("text ") || cmd.startsWith("send sms ")) {
            val body = cmd.replaceFirst(Regex("^(send sms|sms|text)\\s+"), "").trim()
            val reply = handleMessage(context, body, isWhatsApp = false)
            ChatHistory.add(context, rawCommand, reply)
            speak(tts, reply); onResult(reply)
            return
        }

        // 6. Auto-Tap & Screen Reading
        if (cmd.startsWith("click ") || cmd.startsWith("tap ")) {
            val label = cmd.replaceFirst(Regex("^(click|tap)\\s+"), "").trim()
            val ok = JarvisAccessibilityService.instance?.clickByText(label) ?: false
            val reply = if (ok) "Tapped $label." else "Could not find '$label' on screen."
            ChatHistory.add(context, rawCommand, reply)
            speak(tts, reply); onResult(reply)
            return
        }
        if (cmd.contains("read screen") || cmd.contains("screen vancho")) {
            val text = JarvisAccessibilityService.instance?.readScreenText() ?: "Enable Accessibility first."
            ChatHistory.add(context, rawCommand, text)
            speak(tts, text); onResult(text)
            return
        }

        // 7. Built-in Quick Protocols + Settings Toggles
        val instantReply: String? = when {
            cmd.contains("wifi") || cmd.contains("wi-fi") -> {
                openSettings(context, Settings.ACTION_WIFI_SETTINGS); "Opening Wi-Fi settings."
            }
            cmd.contains("bluetooth") -> {
                openSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS); "Opening Bluetooth settings."
            }
            cmd.contains("dnd") || cmd.contains("do not disturb") -> {
                openSettings(context, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS); "Opening Do Not Disturb."
            }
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
            ChatHistory.add(context, rawCommand, instantReply)
            speak(tts, instantReply)
            onResult(instantReply)
        } else {
            onResult("Analyzing...")
            JarvisBrain.ask(context, rawCommand) { aiReply ->
                ChatHistory.add(context, rawCommand, aiReply)
                speak(tts, aiReply)
                onResult(aiReply)
            }
        }
    }

    private fun handleMessage(context: Context, body: String, isWhatsApp: Boolean): String {
        val parts = body.split(" ", limit = 2)
        if (parts.isEmpty() || parts[0].isBlank()) return "Say contact name or number and message."
        val target = parts[0].trim()
        val msg = parts.getOrNull(1)?.trim() ?: ""
        val phone = if (target.matches(Regex("^[+]?[0-9]{7,15}$"))) target
        else findPhoneByName(context, target) ?: return "Contact '$target' not found."
        val cleanPhone = phone.replace(Regex("[^0-9+]"), "")
        return if (isWhatsApp) {
            val waPhone = if (cleanPhone.length == 10) "91$cleanPhone" else cleanPhone.removePrefix("+")
            openUrl(context, "https://wa.me/$waPhone?text=${Uri.encode(msg)}")
            "Opening WhatsApp to $target."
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
            val cursor: Cursor? = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$name%"),
                null
            )
            cursor?.use { if (it.moveToFirst()) return it.getString(1) }
            null
        } catch (_: Exception) { null }
    }

    private fun performAction(context: Context, custom: CustomCommand, fullCmd: String): String {
        return when (custom.action) {
            "OPEN_APP" -> if (custom.packageName.isNotBlank() && openApp(context, custom.packageName)) "Opening ${custom.appName}." else "Could not open ${custom.appName}."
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

    private fun openSettings(context: Context, action: String) {
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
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
