package app.theremintrainer.pitch

/**
 * Decides which octave the on-screen keyboard is centered on.
 *
 * The view only moves after the player has spent [holdMs] entirely in one other octave.
 * Returning to the centered octave restarts the count. Silence pauses the count without
 * restarting it, so breathing between phrases doesn't cancel a pending move. While
 * [update] is called with `locked = true` (tone mode), the view never moves and the count
 * is cleared.
 */
class OctaveScroller(
    @Volatile var holdMs: Long = 10_000,
    private val minCenter: Int = 3,
    private val maxCenter: Int = 5,
    initialCenter: Int = 4,
) {
    var center: Int = initialCenter
        private set

    private var streakOctave: Int? = null
    private var accumulated = 0L
    private var lastT: Long? = null

    /** [note] is the stable note currently being played, or null while silent. */
    fun update(timeMs: Long, note: Int?, locked: Boolean): Int {
        // Cap the step so a stalled audio thread can't jump the timer forward.
        val dt = lastT?.let { (timeMs - it).coerceIn(0L, 200L) } ?: 0L
        lastT = timeMs

        if (locked) {
            streakOctave = null
            accumulated = 0
            return center
        }
        if (note == null) return center

        val octave = NoteMath.octave(note)
        if (octave == center) {
            streakOctave = null
            accumulated = 0
            return center
        }
        if (octave != streakOctave) {
            streakOctave = octave
            accumulated = 0
        }
        accumulated += dt
        if (accumulated >= holdMs) {
            center = octave.coerceIn(minCenter, maxCenter)
            streakOctave = null
            accumulated = 0
        }
        return center
    }
}
