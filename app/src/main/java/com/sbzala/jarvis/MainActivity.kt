package com.sbzala.jarvis

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private lateinit var tvStatus: TextView
    private lateinit var llCommandList: LinearLayout

    private val installedApps = mutableListOf<Pair<String, String>>() // appName to packageName
    private val actions = listOf(
        "Open App" to "OPEN_APP",
        "Next Reel (Scroll Up)" to "SCROLL_UP",
        "Previous Reel (Scroll Down)" to "SCROLL_DOWN",
        "Flashlight ON" to "FLASH_ON",
        "Flashlight OFF" to "FLASH_OFF",
        "Volume Up" to "VOL_UP",
        "Volume Down" to "VOL_DOWN",
        "Search on YouTube" to "SEARCH_YT",
        "Search on Google" to "SEARCH_GOOGLE"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tts = TextToSpeech(this, this)
        tvStatus = findViewById(R.id.tvStatus)
        llCommandList = findViewById(R.id.llCommandList)

        val btnArcMic = findViewById<FrameLayout>(R.id.btnArcMic)
        val btnStartBubble = findViewById<Button>(R.id.btnStartBubble)
        val btnStopBubble = findViewById<Button>(R.id.btnStopBubble)
        val btnMicPerm = findViewById<Button>(R.id.btnMicPerm)
        val btnOverlayPerm = findViewById<Button>(R.id.btnOverlayPerm)
        val btnAccessibilityPerm = findViewById<Button>(R.id.btnAccessibilityPerm)
        val etApiKey = findViewById<EditText>(R.id.etApiKey)
        val btnSaveKey = findViewById<Button>(R.id.btnSaveKey)
        val etCommandTrigger = findViewById<EditText>(R.id.etCommandTrigger)
        val spAppList = findViewById<Spinner>(R.id.spAppList)
        val spActionList = findViewById<Spinner>(R.id.spActionList)
        val btnAddCommand = findViewById<Button>(R.id.btnAddCommand)

        // Load Saved API Key
        etApiKey.setText(JarvisBrain.getApiKey(this))
        btnSaveKey.setOnClickListener {
            JarvisBrain.saveApiKey(this, etApiKey.text.toString())
            Toast.makeText(this, "Neural Core API Key Locked!", Toast.LENGTH_SHORT).show()
        }

        // Load Apps into Spinner
        loadInstalledApps()
        val appAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, installedApps.map { it.first })
        spAppList.adapter = appAdapter

        val actionAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, actions.map { it.first })
        spActionList.adapter = actionAdapter

        // Add Custom Command
        btnAddCommand.setOnClickListener {
            val trigger = etCommandTrigger.text.toString().trim()
            if (trigger.isEmpty()) {
                Toast.makeText(this, "Enter a voice command first!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val selectedApp = installedApps.getOrNull(spAppList.selectedItemPosition) ?: ("System" to "")
            val selectedAction = actions.getOrNull(spActionList.selectedItemPosition) ?: ("Open App" to "OPEN_APP")

            CommandManager.add(
                this,
                CustomCommand(trigger, selectedApp.first, selectedApp.second, selectedAction.second)
            )
            etCommandTrigger.text.clear()
            refreshCommandList()
            Toast.makeText(this, "Protocol Added: $trigger", Toast.LENGTH_SHORT).show()
        }

        refreshCommandList()

        // Permissions
        btnMicPerm.setOnClickListener {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 100)
        }
        btnOverlayPerm.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } else {
                Toast.makeText(this, "Overlay Already Active", Toast.LENGTH_SHORT).show()
            }
        }
        btnAccessibilityPerm.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        // Arc Core Tap to Speak
        btnArcMic.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 100)
                return@setOnClickListener
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            }
            startActivityForResult(intent, 200)
        }

        // Floating HUD Logo Service
        btnStartBubble.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                return@setOnClickListener
            }
            val svc = Intent(this, FloatingJarvisService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc) else startService(svc)
            tvStatus.text = "HUD ACTIVE // SAY \"JARVIS\""
        }

        btnStopBubble.setOnClickListener {
            stopService(Intent(this, FloatingJarvisService::class.java))
            tvStatus.text = "HUD ON STANDBY"
        }
    }

    private fun loadInstalledApps() {
        installedApps.clear()
        installedApps.add("System / Current App" to "")
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(mainIntent, 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase(Locale.getDefault()) }
        installedApps.addAll(apps)
    }

    private fun refreshCommandList() {
        llCommandList.removeAllViews()
        val list = CommandManager.getAll(this)
        list.forEach { cmd ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(16, 14, 16, 14)
                setBackgroundResource(R.drawable.bg_button_cyan)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 6, 0, 6) }
                layoutParams = lp
            }

            val info = TextView(this).apply {
                text = "“${cmd.trigger}”  ➜  ${cmd.appName} [${cmd.action}]"
                setTextColor(Color.parseColor("#E0FBFC"))
                textSize = 12f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val delBtn = Button(this).apply {
                text = "✕"
                setTextColor(Color.parseColor("#FF6B6B"))
                setBackgroundColor(Color.TRANSPARENT)
                layoutParams = LinearLayout.LayoutParams(100, 90)
                setOnClickListener {
                    CommandManager.delete(this@MainActivity, cmd.trigger)
                    refreshCommandList()
                }
            }

            row.addView(info)
            row.addView(delBtn)
            llCommandList.addView(row)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 200 && resultCode == RESULT_OK) {
            val heard = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
            tvStatus.text = "HEARD: $heard"
            CommandHandler.execute(this, heard, tts) { reply ->
                tvStatus.text = reply
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.getDefault()
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
