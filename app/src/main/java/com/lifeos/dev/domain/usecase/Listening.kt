package com.lifeos.dev.domain.usecase

import com.lifeos.dev.data.local.entity.MusicTrackEntity
import kotlin.random.Random

data class Sample(
    val key: String, val title: String, val artist: String, val durationMs: Long?,
    val positionMs: Long, val playing: Boolean, val atMs: Long
)

data class Finished(val last: Sample, val listenedMs: Long, val changedTrack: Boolean)

/** Counts observed listening only: pauses and seeks add nothing beyond real elapsed time. */
class ListeningTracker {
    private var last: Sample? = null
    private var listened = 0L

    /** Pass null when the session disappears. Returns a session when one has ended. */
    fun update(next: Sample?): Finished? {
        val previous = last
        var finished: Finished? = null
        if (previous != null) {
            val same = next?.key == previous.key
            if (same && previous.playing) {
                listened += minOf(next!!.atMs - previous.atMs, next.positionMs - previous.positionMs)
                    .coerceAtLeast(0)
            }
            val half = (previous.durationMs ?: Long.MAX_VALUE) / 2
            val restarted = same && next!!.positionMs < 5_000 && previous.positionMs > half
            if (!same || restarted) {
                finished = Finished(previous, listened, changedTrack = next != null)
                listened = 0
            }
        }
        last = next
        return finished
    }
}

/** +1 only for strictly more than half. A skip needs a change of track, not an interruption. */
fun rewardFor(listenedMs: Long, durationMs: Long?, changedTrack: Boolean, penalizeSkips: Boolean): Double? {
    if (durationMs == null || durationMs <= 0) return null
    val ratio = listenedMs.toDouble() / durationMs
    return when {
        ratio > 0.5 -> 1.0
        ratio < 0.2 && changedTrack && penalizeSkips -> -0.5
        else -> 0.0
    }
}

/** Exponential moving average, so recent taste counts more and scores stay bounded. */
fun nextScore(old: Double, reward: Double, alpha: Double = 0.3) = alpha * reward + (1 - alpha) * old

fun timeSlot(hour: Int) = hour / 6

/** Epsilon-greedy: usually the best score, sometimes a rarely played track. */
fun recommend(
    tracks: List<MusicTrackEntity>, now: Long, slot: Int,
    epsilon: Double = 0.15, random: Random = Random.Default
): Pair<MusicTrackEntity, String>? {
    val eligible = tracks.filter { now - it.lastPlayedAt > 30 * 60_000 }
    if (eligible.isEmpty()) return null
    if (random.nextDouble() < epsilon) {
        val fewest = eligible.minOf { it.sessions }
        return eligible.filter { it.sessions == fewest }.random(random) to "Trying one you rarely play"
    }
    val artists = tracks.groupBy { it.artist }.mapValues { (_, list) -> list.map { it.score }.average() }
    fun value(t: MusicTrackEntity) =
        t.score + 0.5 * artists.getValue(t.artist) + (if (t.lastSlot == slot) 0.1 else 0.0)
    val best = eligible.maxBy(::value)
    if (value(best) <= 0) return null
    return best to "Based on how often you listen past halfway"
}
