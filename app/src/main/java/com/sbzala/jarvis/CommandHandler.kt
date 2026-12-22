package com.sbzala.jarvis

import android.content.Context
import android.content.Intent
import android.net.Uri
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
            speak(tts, "Yes, I am ready.")
            onResult("Yes, I am ready.")
            return
        }

        val reply = when {
            cmd.contains("next reel") || cmd.contains("scroll up") || cmd.contains("swipe up") -> {
                val ok = JarvisAccessibilityService.instance?.scrollUp() ?: false
                if (ok) "Scrolling to next reel." else "Please enable Accessibility permission first."
            }
            cmd.contains("previous reel") || cmd.contains("scroll down") || cmd.contains("swipe down") -> {
                val ok = JarvisAccessibilityService.instance?.scrollDown() ?: false
                if (ok) "Scrolling down." else "Please enable Accessibility permission first."
            }
            cmd.startsWith("youtube ") || cmd.contains("search video on youtube") -> {
                val topic = cmd
                    .replace("search video on youtube", "")
                    .replace("youtube", "")
                    .trim()
                val url = "https://www.youtube.com/results?search_query=${Uri.encode(topic)}"
                openUrl(context, url)
                "Searching YouTube for $topic"
            }
            cmd.startsWith("google ") || cmd.startsWith("search ") -> {
                val q = cmd.replaceFirst(Regex("^(google|search)\\s+"), "").trim()
                val url = "https://www.google.com/search?q=${Uri.encode(q)}"
                openUrl(context, url)
                "Searching Google for $q"
            }
            cmd.contains("open whatsapp") || cmd.contains("whatsapp kholo") -> {
                openUrl(context, "https://api.whatsapp.com/")
                "Opening WhatsApp."
            }
            cmd.contains("open youtube") || cmd.contains("youtube kholo") -> {
                openUrl(context, "https://www.youtube.com/")
                "Opening YouTube."
            }
            cmd.contains("open instagram") || cmd.contains("instagram kholo") -> {
                openUrl(context, "https://www.instagram.com/")
                "Opening Instagram."
            }
            cmd.contains("time") || cmd.contains("samay") -> {
                val t = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                "The time is $t"
            }
            cmd.contains("date") || cmd.contains("tarikh") -> {
                val d = SimpleDateFormat("EEEE, dd MMM yyyy", Locale.getDefault()).format(Date())
                "Today is $d"
            }
            else -> "Heard: $cmd"
        }

        speak(tts, reply)
        onResult(reply)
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
