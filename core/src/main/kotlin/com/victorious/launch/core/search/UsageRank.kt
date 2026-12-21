package com.victorious.launch.core.search

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlin.math.pow

/**
 * "Rank by what you use", Sesame style. Each open of an app or shortcut adds 1 to its score, and
 * scores halve every [HALF_LIFE_DAYS], so habits from months ago fade. Kept on the phone only,
 * capped at [MAX_ENTRIES] keys, and never exported.
 */
@Serializable
data class UsageScore(val score: Double, val lastMs: Long)

object UsageRank {
    const val HALF_LIFE_DAYS = 14.0
    const val MAX_ENTRIES = 300
    const val MAX_BOOST = 400
    private const val DAY_MS = 86_400_000.0
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), UsageScore.serializer())

    fun decayed(s: UsageScore, nowMs: Long): Double {
        val days = ((nowMs - s.lastMs).coerceAtLeast(0)) / DAY_MS
        return s.score * 0.5.pow(days / HALF_LIFE_DAYS)
    }

    /** Records one use of [key]; drops the weakest keys past [MAX_ENTRIES]. */
    fun record(all: Map<String, UsageScore>, key: String, nowMs: Long): Map<String, UsageScore> {
        if (key.isBlank()) return all
        val next = all + (key to UsageScore(all[key]?.let { decayed(it, nowMs) }.orZero() + 1.0, nowMs))
        if (next.size <= MAX_ENTRIES) return next
        return next.entries.sortedByDescending { decayed(it.value, nowMs) }.take(MAX_ENTRIES).associate { it.key to it.value }
    }

    /**
     * Score points to add in search ranking. Search scores run to about 1000 for a prefix match,
     * so a heavy habit lifts an item past others of the same match kind but never past a much
     * better match.
     */
    fun boost(all: Map<String, UsageScore>, key: String, nowMs: Long): Int {
        val s = all[key] ?: return 0
        return (decayed(s, nowMs) * 40).toInt().coerceIn(0, MAX_BOOST)
    }

    fun encode(all: Map<String, UsageScore>): String = json.encodeToString(serializer, all)

    fun decode(raw: String?): Map<String, UsageScore> =
        if (raw.isNullOrBlank()) {
            emptyMap()
        } else {
            try {
                json.decodeFromString(serializer, raw).filter { (k, v) -> k.isNotBlank() && v.score.isFinite() && v.score >= 0 }
            } catch (_: Exception) {
                emptyMap()
            }
        }

    private fun Double?.orZero(): Double = this ?: 0.0
}
