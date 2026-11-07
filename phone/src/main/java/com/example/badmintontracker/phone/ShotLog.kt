package com.example.badmintontracker.phone

import org.json.JSONArray
import org.json.JSONObject

/**
 * One classified shot within a session — mirrors the watch app's
 * ShotLogEntry (app/.../ShotLog.kt) on purpose, same shape, same JSON
 * field names, so the two sides can be kept in sync by inspection.
 */
data class ShotLogEntry(
    val timestampMillis: Long,
    val type: String, // "Smash" | "Clear" | "Drop" | "Serve"
    val speedKph: Float
)

fun List<ShotLogEntry>.toJsonArray(): JSONArray = JSONArray().also { array ->
    forEach { entry ->
        array.put(
            JSONObject().apply {
                put("timestamp", entry.timestampMillis)
                put("type", entry.type)
                // Rounded to one decimal, exactly as the watch serializes it
                // (see ShotLog.toJsonObject there). Handing org.json a raw
                // Float->Double widening exposes the float's binary rounding
                // error as ~17 digits (187.34f becomes 187.33999633789062),
                // and this is the encoding that grows the phone's single stored
                // JSON blob — 100 sessions x 1,000 shots of those extra digits
                // is what PhoneMainActivity has to parse back on screen
                // foreground. No accelerometer reading ever had that precision.
                put("speedKph", Math.round(entry.speedKph * 10f) / 10.0)
            }
        )
    }
}

/** Tolerant of a null/absent array (sessions synced before this feature existed) and of individual malformed entries. */
fun JSONArray?.toShotLogEntries(): List<ShotLogEntry> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { i ->
        runCatching {
            val obj = getJSONObject(i)
            ShotLogEntry(
                timestampMillis = obj.optLong("timestamp", 0L),
                type = obj.optString("type", "Smash"),
                speedKph = obj.optDouble("speedKph", 0.0).toFloat()
            )
        }.getOrNull()
    }
}
