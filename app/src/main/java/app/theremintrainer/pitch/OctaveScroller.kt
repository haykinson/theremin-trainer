package app.theremintrainer.pitch

import kotlin.math.floor

/**
 * Decides which octave the on-screen keyboard (three octaves wide) is centered on.
 *
 * It looks at the notes played over the last [holdMs] of playing time and works out the
 * octave that best centers that range (ignoring the lowest and highest 10% of the time,
 * so glides and stray notes don't count). If that ideal octave differs from the current
 * one for [holdMs] of playing, the view moves there. So playing anywhere in C5–C6 moves
 * the view to C4–B6 once the delay has passed, even though you never stay in one octave.
 *
 * Silence pauses everything: it neither counts toward a move nor ages out history. While
 * [update] is called with `locked = true` (tone mode), the view never moves on its own.
 */
class OctaveScroller(
    @Volatile var holdMs: Long = 10_000,
    private val minCenter: Int = 3,
    private val maxCenter: Int = 5,
    initialCenter: Int = 4,
) {
    @Volatile var center: Int = initialCenter
        private set

    private val counts = IntArray(128)
    private val history = ArrayDeque<Long>() // packed (voicedTime shl 8) or note
    private var voicedClock = 0L
    private var accumulated = 0L
    private var lastT: Long? = null

    /** Moves the view directly, e.g. when snapping back after manual scrolling. */
    @Synchronized
    fun setCenter(octave: Int) {
        center = octave.coerceIn(minCenter, maxCenter)
        accumulated = 0
    }

    /** True when [note] falls inside the three octaves currently shown. */
    fun isVisible(note: Int): Boolean = NoteMath.octave(note) in (center - 1)..(center + 1)

    /** [note] is the stable note currently being played, or null while silent. */
    @Synchronized
    fun update(timeMs: Long, note: Int?, locked: Boolean): Int {
        // Cap the step so a stalled audio thread can't jump the timer forward.
        val dt = lastT?.let { (timeMs - it).coerceIn(0L, 200L) } ?: 0L
        lastT = timeMs
        if (note == null || note !in 0..127) return center

        voicedClock += dt
        history.addLast((voicedClock shl 8) or note.toLong())
        counts[note]++
        while (history.isNotEmpty() && (history.first() shr 8) < voicedClock - holdMs) {
            counts[(history.removeFirst() and 0xFF).toInt()]--
        }

        if (locked) {
            accumulated = 0
            return center
        }
        val ideal = idealCenter()
        if (ideal == center) {
            accumulated = 0
        } else {
            accumulated += dt
            if (accumulated >= holdMs) {
                center = ideal
                accumulated = 0
            }
        }
        return center
    }

    private fun idealCenter(): Int {
        val total = history.size
        val low = percentile(total, 0.1)
        val high = percentile(total, 0.9)
        val mid = (low + high) / 2.0
        // Don't bother moving while everything played is on screen and the middle of the
        // range is still near the middle of the view.
        val viewMiddle = (center + 1) * 12 + 6.0 // F♯ of the center octave
        if (isVisible(low) && isVisible(high) && kotlin.math.abs(mid - viewMiddle) < STAY_SEMITONES) {
            return center
        }
        return (floor(mid / 12.0).toInt() - 1).coerceIn(minCenter, maxCenter)
    }

    private companion object {
        const val STAY_SEMITONES = 8.0
    }

    private fun percentile(total: Int, fraction: Double): Int {
        val target = (total * fraction).toInt().coerceIn(0, total - 1)
        var seen = 0
        for (n in counts.indices) {
            seen += counts[n]
            if (seen > target) return n
        }
        return 127
    }
}
