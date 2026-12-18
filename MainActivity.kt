package com.ibiscoach.assistant

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var isProcessing = false

    private val videoPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) processVideo(uri)
    }

    // Mic + (Android 13+) notification permission are asked together, then the overlay starts.
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (!hasMic()) {
            statusText.text = "Status: Mic permission denied. Text command use korte parba."
        }
        launchOverlayAndIbis()
    }

    private fun hasMic() = ContextCompat.checkSelfPermission(
        this, Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val apiKeyInput = findViewById<EditText>(R.id.apiKeyInput)
        statusText = findViewById(R.id.statusText)
        val prefs = getSharedPreferences("ibis_coach", MODE_PRIVATE)
        apiKeyInput.setText(prefs.getString("api_key", ""))

        // Restore steps learned earlier (EMUI often kills background apps)
        CoachState.ensureLoaded(this)

        findViewById<Button>(R.id.saveKeyBtn).setOnClickListener {
            val key = apiKeyInput.text.toString().trim()
            prefs.edit().putString("api_key", key).apply()
            statusText.text = "Status: API key saved."
        }

        findViewById<Button>(R.id.overlayPermBtn).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } else {
                statusText.text = "Status: Overlay permission already granted."
            }
        }

        findViewById<Button>(R.id.accessibilityPermBtn).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.batteryBtn).setOnClickListener { openBatterySettings() }

        findViewById<Button>(R.id.pickVideoBtn).setOnClickListener {
            if (!isProcessing) videoPicker.launch("video/*")
        }

        findViewById<Button>(R.id.loadPresetBtn).setOnClickListener {
            CoachState.setSteps(this, PuffyFlowerPreset.getSteps())
            statusText.text = "Status: 3D Puffy Flower preset loaded (${CoachState.learnedSteps.size} steps)! Ekhon button 5 chapo."
        }

        findViewById<Button>(R.id.launchOverlayBtn).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                statusText.text = "Status: Age Button 2 (Overlay Permission) allow koro!"
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                return@setOnClickListener
            }

            val missing = mutableListOf<String>()
            if (!hasMic()) missing.add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                missing.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (missing.isEmpty()) {
                launchOverlayAndIbis()
            } else {
                permissionLauncher.launch(missing.toTypedArray())
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!isProcessing) {
            val acc = if (CoachState.accessibilityService != null) "ON" else "OFF"
            val ovl = if (Settings.canDrawOverlays(this)) "ON" else "OFF"
            statusText.text = "Status: Overlay $ovl | Accessibility $acc | Steps: ${CoachState.learnedSteps.size}"
        }
    }

    /** Huawei/EMUI kills overlays and services of other apps unless allowed to run in background. */
    private fun openBatterySettings() {
        val huaweiScreens = listOf(
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity")
        )
        for (cn in huaweiScreens) {
            try {
                startActivity(Intent().setComponent(cn))
                statusText.text = "Status: 'Ibis Voice Coach' khuje 'Manage manually' koro, tarpor Auto-launch + Secondary launch + Run in background tinta ON koro."
                return
            } catch (_: Exception) {
                // try the next screen
            }
        }
        try {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            statusText.text = "Status: List-e 'Ibis Voice Coach' khuje 'Don't optimize / Allow' koro."
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    private fun launchOverlayAndIbis() {
        startForegroundService(Intent(this, FloatingOverlayService::class.java))
        val ibisIntent = packageManager.getLaunchIntentForPackage("jp.ne.ibis.ibispaintx.app")
        if (ibisIntent != null) {
            startActivity(ibisIntent)
        } else {
            statusText.text = "Status: Floating assistant ON (ibisPaint X pawa jayni, nije open koro)."
        }
    }

    private fun processVideo(uri: Uri) {
        val apiKey = getSharedPreferences("ibis_coach", MODE_PRIVATE).getString("api_key", "") ?: ""
        if (apiKey.isBlank()) {
            statusText.text = "Status: Age Gemini API key save koro (ba Preset button chapo)!"
            return
        }
        isProcessing = true
        statusText.text = "Status: Video frame extract kore AI diye step shikhtesi... (1-2 minute lagte pare)"
        uiScope.launch {
            try {
                val steps = VideoStepLearner(apiKey).learnStepsFromVideo(this@MainActivity, uri)
                CoachState.setSteps(this@MainActivity, steps)
                statusText.text = "Status: ${steps.size} ta step shikha hoye gese! Ekhon button 5 chapo."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                statusText.text = "Error: ${e.message?.take(250)}"
            } finally {
                isProcessing = false
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        uiScope.cancel()
    }
}
