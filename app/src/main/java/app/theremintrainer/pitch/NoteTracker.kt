package app.theremintrainer.pitch

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Turns a stream of raw pitch readings into two things:
 *
 * - a lightly smoothed continuous pitch ([Reading.midi]) for the needle and piano marker, and
 * - a stable note label ([Reading.note]) that only changes after the new note has been held
 *   for [holdMs] *and* the pitch has moved more than [switchMargin] semitones away from the
 *   old note. Vibrato and small wobbles therefore never make the label flicker.
 */
class NoteTracker(
    var holdMs: Long = 250,
    /** Reference pitch for A4. Call [reset] after changing it. */
    var a4Hz: Double = NoteMath.A4_HZ,
    private val switchMargin: Double = 0.6,
    private val silenceMs: Long = 150,
    private val smoothing: Double = 0.5,
) {
    data class Reading(
        /** The stable, snapped note (MIDI number), or null before anything was heard. */
        val note: Int?,
        /** Smoothed continuous pitch in MIDI units, or null while silent. */
        val midi: Double?,
        /** How far [midi] is from [note], in cents. */
        val cents: Double?,
        val silent: Boolean,
    )

    private val recent = DoubleArray(3)
    private var recentCount = 0
    private var recentNext = 0
    private var smoothed: Double? = null
    private var lastVoicedT = Long.MIN_VALUE / 2
    private var shown: Int? = null
    private var candidate: Int? = null
    private var candidateSince = 0L

    fun reset() {
        recentCount = 0
        recentNext = 0
        smoothed = null
        shown = null
        candidate = null
        lastVoicedT = Long.MIN_VALUE / 2
    }

    /** [timeMs] is a monotonic clock; [hz] is null when no tone was detected. */
    fun update(timeMs: Long, hz: Double?): Reading {
        if (hz == null) {
            val silent = timeMs - lastVoicedT > silenceMs
            if (silent) {
                smoothed = null
                recentCount = 0
                candidate = null
            }
            val m = smoothed
            return Reading(shown, m, centsFrom(m), silent)
        }

        lastVoicedT = timeMs
        val raw = NoteMath.hzToMidi(hz, a4Hz)

        // Median of the last three readings removes single-frame glitches.
        recent[recentNext] = raw
        recentNext = (recentNext + 1) % recent.size
        if (recentCount < recent.size) recentCount++
        val median = median(recent, recentCount)

        // Exponential smoothing takes the edge off the jitter without adding visible lag.
        val s = smoothed?.let { it + smoothing * (median - it) } ?: median
        smoothed = s

        val nearest = s.roundToInt()
        if (nearest != candidate) {
            candidate = nearest
            candidateSince = timeMs
        }
        val current = shown
        if (nearest != current &&
            timeMs - candidateSince >= holdMs &&
            (current == null || abs(s - current) > switchMargin)
        ) {
            shown = nearest
        }
        return Reading(shown, s, centsFrom(s), false)
    }

    private fun centsFrom(m: Double?): Double? {
        val n = shown ?: return null
        return m?.let { (it - n) * 100.0 }
    }

    private fun median(values: DoubleArray, count: Int): Double = when (count) {
        1 -> values[0]
        2 -> (values[0] + values[1]) / 2
        else -> {
            val a = values[0]
            val b = values[1]
            val c = values[2]
            maxOf(minOf(a, b), minOf(maxOf(a, b), c))
        }
    }
}
