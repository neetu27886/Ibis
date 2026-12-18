package com.ibiscoach.assistant

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale

class FloatingOverlayService : Service(), TextToSpeech.OnInitListener {

    companion object {
        private const val CHANNEL_ID = "ibis_coach_overlay"
        private const val NOTIF_ID = 101
    }

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var overlayParams: WindowManager.LayoutParams? = null

    private lateinit var stepDisplay: TextView
    private lateinit var cmdInput: EditText
    private lateinit var btnMic: Button

    private var mediaRecorder: MediaRecorder? = null
    private var isRecording = false
    private var audioFile: File? = null

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    @Volatile private var speechDone: CompletableDeferred<Unit>? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var workJob: Job? = null
    private var typing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        CoachState.ensureLoaded(this)
        startForegroundCompat()
        runCatching { tts = TextToSpeech(this, this) }
        if (!Settings.canDrawOverlays(this) || !setupOverlay()) {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Called every time "Launch" is pressed: refreshes the notification and the foreground type
        // (e.g. adds the microphone type after the user has just granted the mic permission).
        startForegroundCompat()
        return START_NOT_STICKY
    }

    // ------------------------------------------------------------------ foreground / TTS

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun startForegroundCompat() {
        val channel = NotificationChannel(CHANNEL_ID, "Ibis Voice Coach", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)

        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Ibis Voice Coach Active")
            .setContentText("Floating assistant ready over ibisPaint X")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Android 14 crashes if a microphone-type service starts without the mic permission,
            // so the microphone type is only requested when the permission is really granted.
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            if (hasMicPermission()) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            startForeground(NOTIF_ID, notif, type)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    override fun onInit(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) return

        // Steps are written in Banglish (Bangla in English letters), so an English voice reads them
        // best, and it is far more likely to be installed than a Bangla voice on a phone without GMS.
        for (loc in listOf(Locale("en", "IN"), Locale.US, Locale.ENGLISH)) {
            val r = engine.setLanguage(loc)
            if (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED) {
                ttsReady = true
                break
            }
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                speechDone?.complete(Unit)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                speechDone?.complete(Unit)
            }
        })
    }

    private fun speak(text: String) {
        if (ttsReady && text.isNotBlank()) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "coach_tts")
        }
    }

    /** Speaks and waits until the sentence is finished (or a reading-time estimate if TTS is unavailable). */
    private suspend fun speakAndWait(text: String) {
        val readingMs = (2500L + text.length * 55L).coerceAtMost(14000L)
        val engine = tts
        if (ttsReady && engine != null && text.isNotBlank()) {
            val d = CompletableDeferred<Unit>()
            speechDone = d
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "coach_tts")
            withTimeoutOrNull(readingMs + 8000L) { d.await() }
            delay(800L)
        } else {
            delay(readingMs)
        }
    }

    // ------------------------------------------------------------------ overlay window

    private fun setupOverlay(): Boolean {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_panel, null)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 180
        }

        windowManager = wm
        overlayView = view
        overlayParams = params

        stepDisplay = view.findViewById(R.id.stepDisplay)
        cmdInput = view.findViewById(R.id.cmdInput)
        btnMic = view.findViewById(R.id.btnMic)
        val dragHandle: TextView = view.findViewById(R.id.dragHandle)

        // Drag the panel by its title
        var initX = 0
        var initY = 0
        var initTouchX = 0f
        var initTouchY = 0f
        dragHandle.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    initTouchX = event.rawX
                    initTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initX + (event.rawX - initTouchX).toInt()
                    params.y = initY + (event.rawY - initTouchY).toInt()
                    runCatching { wm.updateViewLayout(view, params) }
                    true
                }
                else -> false
            }
        }

        // Typing: the window is only focusable while the user is typing, so ibisPaint X keeps
        // its Back button and canvas gestures the rest of the time.
        cmdInput.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_DOWN) beginTyping()
            false
        }
        cmdInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                sendTypedCommand()
                true
            } else {
                false
            }
        }
        view.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE && typing) endTyping()
            false
        }

        view.findViewById<Button>(R.id.btnCloseOverlay).setOnClickListener { stopSelf() }
        view.findViewById<Button>(R.id.btnStop).setOnClickListener { stopEverything() }
        view.findViewById<Button>(R.id.btnPrev).setOnClickListener { runPrev() }
        view.findViewById<Button>(R.id.btnRunStep).setOnClickListener { runNext() }
        view.findViewById<Button>(R.id.btnAutoAll).setOnClickListener { autoRun() }
        view.findViewById<Button>(R.id.btnSendCmd).setOnClickListener { sendTypedCommand() }
        btnMic.setOnClickListener {
            if (!isRecording) startAudioRecording() else stopAudioAndSendToGemini()
        }

        refreshStepText()

        return try {
            wm.addView(view, params)
            true
        } catch (e: Exception) {
            overlayView = null
            false
        }
    }

    private fun setWindowFlag(flag: Int, enabled: Boolean) {
        val p = overlayParams ?: return
        val v = overlayView ?: return
        p.flags = if (enabled) p.flags or flag else p.flags and flag.inv()
        runCatching { windowManager?.updateViewLayout(v, p) }
    }

    private fun beginTyping() {
        typing = true
        setWindowFlag(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, false)
        cmdInput.post {
            cmdInput.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(cmdInput, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun endTyping() {
        typing = false
        cmdInput.clearFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(cmdInput.windowToken, 0)
        setWindowFlag(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, true)
    }

    private fun sendTypedCommand() {
        val txt = cmdInput.text.toString().trim()
        cmdInput.setText("")
        endTyping()
        if (txt.isNotEmpty()) handleNaturalCommand(txt)
    }

    /** While a gesture is being injected the panel must not sit on top of the canvas and swallow it. */
    private fun setOverlayTouchable(touchable: Boolean) {
        setWindowFlag(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, !touchable)
    }

    // ------------------------------------------------------------------ step control

    private fun isGesture(step: DrawingStep) =
        step.actionType == StepActionType.TAP || step.actionType == StepActionType.STROKE

    private fun refreshStepText() {
        val steps = CoachState.learnedSteps
        stepDisplay.text = when {
            steps.isEmpty() -> "Mic chepe kotha bolo (abar chaple pathabe), ba text likho."
            CoachState.currentStepIndex >= steps.size ->
                "Sob ${steps.size} step sesh! Abar shuru korte Run chapo."
            else -> "${steps.size} ta step ready. Run chepe Step ${CoachState.currentStepIndex + 1} shuru koro."
        }
    }

    private fun showStep(step: DrawingStep, idx: Int, total: Int, prefix: String = "") {
        stepDisplay.text = "${prefix}Step ${idx + 1}/$total: ${step.title}\n${step.voiceInstruction}"
    }

    private fun busy(): Boolean {
        if (workJob?.isActive == true) {
            stepDisplay.text = "Ekta kaj cholche. Sesh howar jonno opekkha koro, ba Stop chapo."
            return true
        }
        return false
    }

    /** Runs a TAP/STROKE through the accessibility service and waits for the result. */
    private suspend fun runGesture(step: DrawingStep): Boolean {
        val acc = CoachState.accessibilityService ?: return false
        val done = CompletableDeferred<Boolean>()
        setOverlayTouchable(false)
        try {
            acc.executeStep(step) { ok -> done.complete(ok) }
            return done.await()
        } finally {
            setOverlayTouchable(true)
        }
    }

    private fun stopEverything() {
        CoachState.stopRequested = true
        workJob?.cancel()
        tts?.stop()
        speechDone?.complete(Unit)
        if (isRecording) {
            runCatching { mediaRecorder?.stop() }
            runCatching { mediaRecorder?.release() }
            mediaRecorder = null
            isRecording = false
            btnMic.text = "Mic"
        }
        setOverlayTouchable(true)
        stepDisplay.text = "Stopped."
    }

    /** Presents the next step (reads it out and, for TAP/STROKE steps, performs it). */
    private fun runNext() {
        val steps = CoachState.learnedSteps
        if (steps.isEmpty()) {
            stepDisplay.text = "Age step load koro: main app-e Preset ba Video button chapo."
            return
        }
        if (busy()) return

        var idx = CoachState.currentStepIndex
        if (idx >= steps.size) idx = 0
        val step = steps[idx]

        CoachState.stopRequested = false
        showStep(step, idx, steps.size)
        speak(step.voiceInstruction)

        if (isGesture(step)) {
            if (CoachState.accessibilityService == null) {
                stepDisplay.append("\n\nAccessibility Service enable koro age (main app, button 3)!")
                return
            }
            workJob = serviceScope.launch {
                val ok = runGesture(step)
                if (ok) {
                    CoachState.currentStepIndex = idx + 1
                } else {
                    stepDisplay.append("\n\nGesture hoyni (stop kora hoyeche ba screen-e problem).")
                }
            }
        } else {
            CoachState.currentStepIndex = idx + 1
        }
    }

    private fun runPrev() {
        val steps = CoachState.learnedSteps
        if (steps.isEmpty()) return
        if (busy()) return
        CoachState.currentStepIndex = (CoachState.currentStepIndex - 2).coerceAtLeast(0)
        runNext()
    }

    /**
     * Auto mode: performs TAP/STROKE steps by itself. A GUIDE_ONLY step needs the person's hands
     * (menus, sliders...), so Auto reads it out completely and then waits for the person.
     */
    private fun autoRun() {
        val steps = CoachState.learnedSteps
        if (steps.isEmpty()) {
            stepDisplay.text = "Age step load koro: main app-e Preset ba Video button chapo."
            return
        }
        if (busy()) return
        if (steps.any { isGesture(it) } && CoachState.accessibilityService == null) {
            stepDisplay.text = "Accessibility Service enable koro age (main app, button 3)!"
            return
        }

        CoachState.stopRequested = false
        workJob = serviceScope.launch {
            if (CoachState.currentStepIndex >= steps.size) CoachState.currentStepIndex = 0
            while (!CoachState.stopRequested && CoachState.currentStepIndex < steps.size) {
                val idx = CoachState.currentStepIndex
                val step = steps[idx]
                showStep(step, idx, steps.size, "Auto ")

                when {
                    step.actionType == StepActionType.GUIDE_ONLY -> {
                        speakAndWait(step.voiceInstruction)
                        CoachState.currentStepIndex = idx + 1
                        stepDisplay.append("\n\nEi step tumi koro. Sesh hole Auto ba Run chapo.")
                        return@launch
                    }
                    step.actionType == StepActionType.WAIT -> {
                        speak(step.voiceInstruction)
                        delay(step.durationMs.coerceIn(300L, 4000L))
                    }
                    else -> {
                        speak(step.voiceInstruction)
                        if (!runGesture(step)) {
                            stepDisplay.append("\n\nGesture hoyni. Auto thambo.")
                            return@launch
                        }
                        delay(400L)
                    }
                }
                CoachState.currentStepIndex = idx + 1
            }
            if (!CoachState.stopRequested) refreshStepText()
        }
    }

    // ------------------------------------------------------------------ typed / spoken commands

    private fun handleNaturalCommand(command: String) {
        val lower = command.lowercase(Locale.ROOT).trim()
        val shortCmd = lower.split(Regex("\\s+")).size <= 3
        if (shortCmd && Regex("\\b(stop|thamo|thamun)\\b").containsMatchIn(lower)) {
            stopEverything()
            return
        }
        if (shortCmd && Regex("\\b(next|porer)\\b").containsMatchIn(lower)) {
            runNext()
            return
        }
        if (shortCmd && Regex("\\b(prev|previous|back|ager)\\b").containsMatchIn(lower)) {
            runPrev()
            return
        }

        val apiKey = getSharedPreferences("ibis_coach", MODE_PRIVATE).getString("api_key", "") ?: ""
        if (apiKey.isBlank()) {
            stepDisplay.text = "Main app-e Gemini API Key save koro age."
            return
        }
        if (busy()) return

        CoachState.stopRequested = false
        stepDisplay.text = "Thinking: $command"
        workJob = serviceScope.launch {
            try {
                runAiStep(VideoStepLearner(apiKey).commandToStep(command))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                stepDisplay.text = "Error: ${e.message?.take(200)}"
            }
        }
    }

    private suspend fun runAiStep(step: DrawingStep) {
        stepDisplay.text = "${step.title}: ${step.voiceInstruction}"
        speak(step.voiceInstruction)
        when {
            isGesture(step) -> {
                if (CoachState.accessibilityService == null) {
                    stepDisplay.append("\n\nAccessibility Service enable koro age (main app, button 3)!")
                } else if (!runGesture(step)) {
                    stepDisplay.append("\n\nGesture hoyni.")
                }
            }
            step.actionType == StepActionType.WAIT -> delay(step.durationMs.coerceIn(100L, 4000L))
            else -> Unit
        }
    }

    // ------------------------------------------------------------------ voice recording

    private fun startAudioRecording() {
        if (!hasMicPermission()) {
            stepDisplay.text = "Mic permission nai! Main app theke Launch chepe Allow koro."
            return
        }
        if (busy()) return

        val outFile = File(cacheDir, "voice_cmd.aac")
        audioFile = outFile
        var recorder: MediaRecorder? = null
        try {
            recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            // Raw AAC (ADTS) = "audio/aac", a format Gemini documents as supported.
            recorder.setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioSamplingRate(16000)
            recorder.setAudioEncodingBitRate(64000)
            recorder.setMaxDuration(20000)
            recorder.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED && isRecording) {
                    stopAudioAndSendToGemini()
                }
            }
            recorder.setOutputFile(outFile.absolutePath)
            recorder.prepare()
            recorder.start()
            mediaRecorder = recorder
            isRecording = true
            btnMic.text = "Send"
            stepDisplay.text = "Recording... sesh hole 'Send' chapo."
        } catch (e: Exception) {
            runCatching { recorder?.release() }
            mediaRecorder = null
            isRecording = false
            btnMic.text = "Mic"
            stepDisplay.text = "Mic start error: ${e.message?.take(150)}"
        }
    }

    private fun stopAudioAndSendToGemini() {
        try {
            mediaRecorder?.stop()
        } catch (_: Exception) {
            // stop() throws if almost nothing was recorded; the length check below handles it
        } finally {
            runCatching { mediaRecorder?.release() }
            mediaRecorder = null
            isRecording = false
            btnMic.text = "Mic"
        }

        val file = audioFile
        if (file == null || !file.exists() || file.length() < 500L) {
            stepDisplay.text = "Kono audio record hoyni. Abar try koro."
            return
        }

        val apiKey = getSharedPreferences("ibis_coach", MODE_PRIVATE).getString("api_key", "") ?: ""
        if (apiKey.isBlank()) {
            stepDisplay.text = "Main app-e Gemini API Key save koro age."
            file.delete()
            return
        }

        stepDisplay.text = "Voice pathacchi (Gemini)..."
        CoachState.stopRequested = false
        workJob = serviceScope.launch {
            try {
                val step = VideoStepLearner(apiKey).audioToStep(file)
                when (step.title.trim().uppercase(Locale.ROOT)) {
                    "STOP" -> stopEverything()
                    "NEXT" -> {
                        // This voice job is finished; clear it so runNext() is not blocked by busy().
                        workJob = null
                        runNext()
                    }
                    else -> runAiStep(step)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                stepDisplay.text = "Voice AI error: ${e.message?.take(200)}"
            } finally {
                file.delete()
            }
        }
    }

    // ------------------------------------------------------------------ cleanup

    override fun onDestroy() {
        super.onDestroy()
        workJob?.cancel()
        serviceScope.cancel()
        runCatching { mediaRecorder?.release() }
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        overlayView?.let { v -> runCatching { windowManager?.removeView(v) } }
        overlayView = null
    }
}
