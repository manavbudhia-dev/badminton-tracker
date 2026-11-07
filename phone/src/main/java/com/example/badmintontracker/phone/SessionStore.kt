package com.example.badmintontracker.phone

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

data class SessionSummary(
    val timestamp: Long,
    val smashCount: Int,
    val clearCount: Int,
    val dropCount: Int,
    val serveCount: Int,
    val bestSpeedKph: Double,
    val rallyCount: Int,
    val longestRally: Int,
    val avgHeartRate: Double,
    val calories: Double,
    // Average heart-rate drop (bpm) between a rally ending and the next
    // serve, across the session — see HeartRateRecovery.kt on the watch
    // side. Defaults to 0.0 so sessions synced before this field existed
    // still load fine.
    val avgRecoveryBpm: Double = 0.0,
    // Per-shot log for this session — see ShotLog.kt. Empty for sessions
    // synced before this feature existed.
    val shots: List<ShotLogEntry> = emptyList()
)

/**
 * Every shot this session classified, by type.
 *
 * `serveCount` is deliberately NOT part of it: a serve is an extra flag on a
 * shot that is already counted once under smash/clear/drop — the two are
 * orthogonal by design on the watch side (see ServeDetector.kt), so a serve
 * that looks like a smash raises smashCount and serveCount together. Summing
 * all four counted every serve twice, which inflated the shot totals, the
 * breakdown bar's proportions and the shots-per-rally average on every screen
 * that uses this.
 */
val SessionSummary.classifiedShotCount: Int
    get() = smashCount + clearCount + dropCount

/**
 * Very simple local history store using SharedPreferences (a JSON array
 * under one key). Fine for a personal project / a few dozen sessions —
 * swap for a Room database if you want proper querying later.
 */
object SessionStore {
    private const val PREFS = "badminton_sessions"
    private const val KEY = "sessions_json"
    private const val MAX_SESSIONS = 100

    /**
     * @Synchronized (not present before this fix) closes the real hole:
     * without it, two concurrent calls — plausible here since
     * WearDataListenerService.onDataChanged can run on Binder threads that
     * aren't guaranteed to be serialized across separate invocations — can
     * both call loadRaw() and read the same "existing" array before either
     * has written back. Whichever finishes last then overwrites the
     * other's addition entirely; that's a lost update, not a stale-read
     * timing issue, so it happens regardless of apply() vs commit().
     *
     * commit() is the other half: it blocks until the write is flushed to
     * disk, so by the time this call returns, the session is durably
     * saved. That matters specifically because WearDataListenerService
     * calls Wearable.getDataClient().deleteDataItems() right after this —
     * with apply() (async disk write), a process death between the apply()
     * call and its background flush could delete the source DataItem from
     * the watch's sync queue while the local write never actually landed,
     * losing the session permanently. commit() closes that gap. The
     * blocking write is a non-issue here since this always runs off the
     * main thread (see onDataChanged).
     */
    @Synchronized
    fun save(context: Context, session: SessionSummary) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = loadRaw(context)
        // The watch's synced DataItem for a session can legitimately arrive
        // more than once (e.g. this app's cleanup delete fails after a
        // successful save, so the same item gets redelivered next sync) —
        // skip it instead of storing the same session twice.
        for (i in 0 until existing.length()) {
            if (existing.getJSONObject(i).optLong("timestamp") == session.timestamp) return
        }
        existing.put(sessionToJson(session))
        while (existing.length() > MAX_SESSIONS) existing.remove(0)
        prefs.edit().putString(KEY, existing.toString()).commit()
    }

    fun loadAll(context: Context): List<SessionSummary> {
        val array = loadRaw(context)
        // Skip individual unparseable entries rather than letting one bad
        // object crash the whole load (which would otherwise crash the app
        // every time it's opened from now on, with no way to recover).
        return (0 until array.length()).mapNotNull { i ->
            runCatching {
                val obj = array.getJSONObject(i)
                SessionSummary(
                    timestamp = obj.optLong("timestamp", 0L),
                    smashCount = obj.optInt("smashCount", 0),
                    clearCount = obj.optInt("clearCount", 0),
                    dropCount = obj.optInt("dropCount", 0),
                    // optInt so older stored sessions (saved before rally
                    // tracking / serve detection existed) still load fine,
                    // just showing 0.
                    serveCount = obj.optInt("serveCount", 0),
                    bestSpeedKph = obj.optDouble("bestSpeedKph", 0.0),
                    rallyCount = obj.optInt("rallyCount", 0),
                    longestRally = obj.optInt("longestRally", 0),
                    avgHeartRate = obj.optDouble("avgHeartRate", 0.0),
                    calories = obj.optDouble("calories", 0.0),
                    avgRecoveryBpm = obj.optDouble("avgRecoveryBpm", 0.0),
                    shots = obj.optJSONArray("shots").toShotLogEntries()
                )
            }.onFailure { e ->
                Log.w("SessionStore", "Skipping unreadable session at index $i", e)
            }.getOrNull()
        }.sortedByDescending { it.timestamp }
    }

    private fun loadRaw(context: Context): JSONArray {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY, null) ?: return JSONArray()
        return try {
            JSONArray(raw)
        } catch (e: Exception) {
            Log.w("SessionStore", "Stored session history is corrupt, starting fresh", e)
            JSONArray()
        }
    }

    private fun sessionToJson(session: SessionSummary): JSONObject = JSONObject().apply {
        put("timestamp", session.timestamp)
        put("smashCount", session.smashCount)
        put("clearCount", session.clearCount)
        put("dropCount", session.dropCount)
        put("serveCount", session.serveCount)
        put("bestSpeedKph", session.bestSpeedKph)
        put("rallyCount", session.rallyCount)
        put("longestRally", session.longestRally)
        put("avgHeartRate", session.avgHeartRate)
        put("calories", session.calories)
        put("avgRecoveryBpm", session.avgRecoveryBpm)
        put("shots", session.shots.toJsonArray())
    }
}
