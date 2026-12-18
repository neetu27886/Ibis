package com.ibiscoach.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class NormalizedPoint(val x: Float, val y: Float)

enum class StepActionType {
    TAP,
    STROKE,
    WAIT,
    GUIDE_ONLY
}

data class DrawingStep(
    val stepNumber: Int,
    val title: String,
    val voiceInstruction: String,
    val actionType: StepActionType,
    val points: List<NormalizedPoint>,
    val durationMs: Long = 600L
)

object CoachState {
    @Volatile var learnedSteps: List<DrawingStep> = emptyList()

    /** Index of the NEXT step that "Run" will present (0 = nothing presented yet). */
    @Volatile var currentStepIndex: Int = 0

    @Volatile var stopRequested: Boolean = false
    @Volatile var accessibilityService: IbisAccessibilityService? = null

    /** Replace the step list, restart from step 1 and remember it across app restarts. */
    fun setSteps(context: Context, steps: List<DrawingStep>) {
        learnedSteps = steps
        currentStepIndex = 0
        StepStore.save(context, steps)
    }

    /** Restore saved steps after the process was killed (common on EMUI). */
    fun ensureLoaded(context: Context) {
        if (learnedSteps.isEmpty()) {
            learnedSteps = StepStore.load(context)
            currentStepIndex = 0
        }
    }
}

object StepStore {
    private const val PREFS = "ibis_coach"
    private const val KEY = "saved_steps"

    fun save(context: Context, steps: List<DrawingStep>) {
        val arr = JSONArray()
        for (s in steps) {
            val pts = JSONArray()
            for (p in s.points) {
                pts.put(JSONObject().put("x", p.x.toDouble()).put("y", p.y.toDouble()))
            }
            arr.put(
                JSONObject()
                    .put("n", s.stepNumber)
                    .put("t", s.title)
                    .put("v", s.voiceInstruction)
                    .put("a", s.actionType.name)
                    .put("p", pts)
                    .put("d", s.durationMs)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }

    fun load(context: Context): List<DrawingStep> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = mutableListOf<DrawingStep>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val pts = mutableListOf<NormalizedPoint>()
                val pa = o.optJSONArray("p") ?: JSONArray()
                for (j in 0 until pa.length()) {
                    val po = pa.optJSONObject(j) ?: continue
                    pts.add(NormalizedPoint(po.optDouble("x", 0.5).toFloat(), po.optDouble("y", 0.5).toFloat()))
                }
                val type = runCatching { StepActionType.valueOf(o.optString("a")) }
                    .getOrDefault(StepActionType.GUIDE_ONLY)
                out.add(
                    DrawingStep(
                        stepNumber = o.optInt("n", i + 1),
                        title = o.optString("t", "Step"),
                        voiceInstruction = o.optString("v", ""),
                        actionType = type,
                        points = pts,
                        durationMs = o.optLong("d", 600L)
                    )
                )
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }
}
