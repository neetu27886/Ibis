package com.ibiscoach.assistant

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

class VideoStepLearner(private val apiKey: String) {

    companion object {
        // Newest first. If a model is retired / not available to this key (HTTP 404),
        // the next one is tried automatically, so the app keeps working when Google renames models.
        private val MODELS = listOf("gemini-3.8-flash", "gemini-3.5-flash", "gemini-2.5-flash")
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/"

        @Volatile
        private var workingModel: String? = null
    }

    private data class Frame(val base64: String, val timeMs: Long)

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .callTimeout(180, TimeUnit.SECONDS)
        .build()

    // ---------------------------------------------------------------- public API

    suspend fun learnStepsFromVideo(
        context: Context,
        videoUri: Uri,
        userGoal: String = "Learn the exact ibisPaint X drawing steps from this video"
    ): List<DrawingStep> = withContext(Dispatchers.IO) {
        val frames = extractFrames(context, videoUri, maxFrames = 16)
        if (frames.isEmpty()) error("Video theke frame pawa jayni. Onno video try koro.")

        val prompt = """
            You are an expert ibisPaint X drawing assistant.
            Analyze these sequential frames from a drawing tutorial video (each frame is labelled with its time).
            Goal: $userGoal
            Return ONLY a valid JSON array of steps. Each item must have these keys:
              "step_number": integer,
              "title": short title string,
              "voice_instruction": one short sentence in Banglish (Bangla written in English letters, NOT Bengali script),
              "action_type": one of "TAP", "STROKE", "WAIT", "GUIDE_ONLY",
              "points": array of {"x": 0.0-1.0, "y": 0.0-1.0} as fractions of the WHOLE phone screen (0,0 = top-left, 1,1 = bottom-right),
              "duration_ms": integer between 300 and 2500.
            For menus, sliders, fine artistic shading or anything you are not sure about, use GUIDE_ONLY with an empty points array.
            Do not wrap the JSON in markdown fences.
        """.trimIndent()

        val parts = JSONArray()
        parts.put(JSONObject().put("text", prompt))
        frames.forEachIndexed { i, f ->
            parts.put(JSONObject().put("text", "Frame ${i + 1} at ${f.timeMs / 1000}s:"))
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject().put("mime_type", "image/jpeg").put("data", f.base64)
                )
            )
        }

        parseStepsJson(callGemini(buildBody(parts)))
    }

    suspend fun commandToStep(command: String): DrawingStep = withContext(Dispatchers.IO) {
        val prompt = """
            You are a real-time drawing assistant controlling ibisPaint X on Android.
            User command (Bangla/Banglish/English): "$command"
            Convert this into ONE JSON object with:
              "step_number": 1,
              "title": short title,
              "voice_instruction": short reply in Banglish (Bangla written in English letters),
              "action_type": "TAP" | "STROKE" | "WAIT" | "GUIDE_ONLY",
              "points": array of {"x": 0.0-1.0, "y": 0.0-1.0} as fractions of the whole phone screen (center is 0.5, 0.5),
              "duration_ms": 600
            Return ONLY a raw JSON object, no markdown fences.
        """.trimIndent()

        val parts = JSONArray().put(JSONObject().put("text", prompt))
        parseSingleStep(extractJsonObject(callGemini(buildBody(parts))))
    }

    suspend fun audioToStep(audioFile: File): DrawingStep = withContext(Dispatchers.IO) {
        val audioBase64 = Base64.encodeToString(audioFile.readBytes(), Base64.NO_WRAP)
        val prompt = """
            You are a real-time drawing assistant controlling ibisPaint X on Android.
            Listen carefully to the user's spoken command (Bangla, Banglish, or English).
            Convert it into ONE JSON object with:
              "step_number": 1,
              "title": short title (what the user asked),
              "voice_instruction": short reply in Banglish (Bangla written in English letters) confirming the action,
              "action_type": "TAP" | "STROKE" | "WAIT" | "GUIDE_ONLY",
              "points": array of {"x": 0.0-1.0, "y": 0.0-1.0} as fractions of the whole phone screen (center is 0.5, 0.5),
              "duration_ms": 600
            If the user says "stop" or "thamo", use action_type "WAIT" and title "STOP".
            If the user says "next" or "porer step", use action_type "WAIT" and title "NEXT".
            Return ONLY a raw JSON object, no markdown fences.
        """.trimIndent()

        val parts = JSONArray()
        parts.put(JSONObject().put("text", prompt))
        parts.put(
            JSONObject().put(
                "inline_data",
                // The recorder writes raw AAC (ADTS), which Gemini lists as audio/aac.
                JSONObject().put("mime_type", "audio/aac").put("data", audioBase64)
            )
        )
        parseSingleStep(extractJsonObject(callGemini(buildBody(parts))))
    }

    // ---------------------------------------------------------------- Gemini HTTP

    private fun buildBody(parts: JSONArray): JSONObject = JSONObject()
        .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
        // Forces valid JSON output so parsing does not break on stray text.
        .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))

    private fun callGemini(bodyJson: JSONObject): String {
        val first = workingModel
        val models = if (first != null) listOf(first) + MODELS.filter { it != first } else MODELS
        val bodyText = bodyJson.toString()
        var lastError = "Kono Gemini model pawa jayni."

        for (model in models) {
            // API key goes in a header (not the URL) so it never shows up in error messages/logs.
            val request = Request.Builder()
                .url("$BASE_URL$model:generateContent")
                .header("x-goog-api-key", apiKey)
                .post(bodyText.toRequestBody("application/json".toMediaType()))
                .build()

            val (code, raw) = client.newCall(request).execute().use { resp ->
                Pair(resp.code, resp.body?.string().orEmpty())
            }

            when {
                code == 404 -> {
                    lastError = "Model '$model' available na (HTTP 404)."
                    continue
                }
                code == 400 && raw.contains("API key not valid", ignoreCase = true) ->
                    error("API key thik nai. Main app-e abar sothik key save koro.")
                code == 401 || code == 403 ->
                    error("API key/permission problem (HTTP $code): ${shortApiMessage(raw)}")
                code == 429 ->
                    error("Gemini free limit sesh (HTTP 429). Kichukkhon pore abar try koro.")
                code !in 200..299 ->
                    error("Gemini API error $code: ${shortApiMessage(raw)}")
            }

            workingModel = model
            return parseGeminiText(raw)
        }
        error(lastError)
    }

    private fun shortApiMessage(raw: String): String =
        runCatching { JSONObject(raw).getJSONObject("error").getString("message") }
            .getOrDefault(raw)
            .take(220)

    private fun parseGeminiText(raw: String): String {
        val json = JSONObject(raw)
        val candidates = json.optJSONArray("candidates")
        if (candidates == null || candidates.length() == 0) {
            val block = json.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
            error(if (block.isNotEmpty()) "Gemini request block korse ($block)." else "Gemini kono answer dey nai.")
        }
        val cand = candidates.getJSONObject(0)
        val parts = cand.optJSONObject("content")?.optJSONArray("parts")
        val sb = StringBuilder()
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val p = parts.getJSONObject(i)
                if (p.optBoolean("thought", false)) continue
                sb.append(p.optString("text", ""))
            }
        }
        val text = sb.toString().trim()
        if (text.isEmpty()) {
            error("Gemini-r answer faka (finishReason: ${cand.optString("finishReason", "?")}). Abar try koro.")
        }
        return text
    }

    // ---------------------------------------------------------------- video frames

    private fun extractFrames(context: Context, uri: Uri, maxFrames: Int): List<Frame> {
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Frame>()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 10000L
            val count = (durationMs / 1000L).toInt().coerceIn(1, maxFrames)
            for (i in 0 until count) {
                val tMs = durationMs * i / count
                val bmp = retriever.getFrameAtTime(tMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: continue
                if (bmp.width <= 0) {
                    bmp.recycle()
                    continue
                }
                val targetH = (512f * bmp.height / bmp.width).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(bmp, 512, targetH, true)
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
                frames.add(Frame(Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP), tMs))
                if (scaled !== bmp) scaled.recycle()
                bmp.recycle()
            }
        } finally {
            retriever.release()
        }
        return frames
    }

    // ---------------------------------------------------------------- JSON parsing

    private fun stripFences(raw: String): String =
        raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()

    private fun extractJsonArray(raw: String): JSONArray {
        val clean = stripFences(raw)
        val s = clean.indexOfFirst { it == '[' || it == '{' }
        if (s == -1) error("AI-r answer-e JSON pawa jayni.")
        if (clean[s] == '[') {
            val e = clean.lastIndexOf(']')
            if (e <= s) error("AI-r JSON array adha (kata).")
            return JSONArray(clean.substring(s, e + 1))
        }
        val e = clean.lastIndexOf('}')
        if (e <= s) error("AI-r JSON object adha (kata).")
        val obj = JSONObject(clean.substring(s, e + 1))
        obj.optJSONArray("steps")?.let { return it }
        return JSONArray().put(obj)
    }

    private fun extractJsonObject(raw: String): JSONObject {
        val clean = stripFences(raw)
        val s = clean.indexOfFirst { it == '{' || it == '[' }
        if (s == -1) error("AI-r answer-e JSON pawa jayni.")
        if (clean[s] == '[') {
            val e = clean.lastIndexOf(']')
            if (e <= s) error("AI-r JSON array adha (kata).")
            val arr = JSONArray(clean.substring(s, e + 1))
            if (arr.length() == 0) error("AI faka list diyeche.")
            return arr.getJSONObject(0)
        }
        val e = clean.lastIndexOf('}')
        if (e <= s) error("AI-r JSON object adha (kata).")
        return JSONObject(clean.substring(s, e + 1))
    }

    private fun parseStepsJson(raw: String): List<DrawingStep> {
        val arr = extractJsonArray(raw)
        val out = mutableListOf<DrawingStep>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(parseSingleStep(o, fallbackNumber = out.size + 1))
        }
        if (out.isEmpty()) error("AI kono step banate pare nai.")
        return out
    }

    private fun parseSingleStep(obj: JSONObject, fallbackNumber: Int = 1): DrawingStep {
        val pts = mutableListOf<NormalizedPoint>()
        val ptsArr = obj.optJSONArray("points") ?: JSONArray()
        for (j in 0 until ptsArr.length()) {
            val p = ptsArr.optJSONObject(j) ?: continue
            pts.add(
                NormalizedPoint(
                    p.optDouble("x", 0.5).toFloat().coerceIn(0f, 1f),
                    p.optDouble("y", 0.5).toFloat().coerceIn(0f, 1f)
                )
            )
        }
        val typeStr = obj.optString("action_type", "GUIDE_ONLY").trim().uppercase()
        val type = runCatching { StepActionType.valueOf(typeStr) }.getOrDefault(StepActionType.GUIDE_ONLY)
        return DrawingStep(
            stepNumber = obj.optInt("step_number", fallbackNumber),
            title = obj.optString("title", "Step"),
            voiceInstruction = obj.optString("voice_instruction", ""),
            actionType = type,
            points = pts,
            durationMs = obj.optLong("duration_ms", 600L).coerceIn(100L, 4000L)
        )
    }
}
