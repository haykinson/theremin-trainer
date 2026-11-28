package app.theremintrainer.pitch

import org.junit.Assert.assertEquals
import org.junit.Test

class OctaveScrollerTest {
    private val step = 20L

    private fun OctaveScroller.run(from: Long, ms: Long, note: Int?, locked: Boolean = false): Long {
        var t = from
        while (t < from + ms) {
            update(t, note, locked)
            t += step
        }
        return t
    }

    @Test
    fun staysPutForLessThanTenSeconds() {
        val s = OctaveScroller()
        s.run(0, 9_500, note = 76) // E5
        assertEquals(4, s.center)
    }

    @Test
    fun recentersAfterTenSecondsInAnotherOctave() {
        val s = OctaveScroller()
        s.run(0, 10_100, note = 76)
        assertEquals(5, s.center)
    }

    /** Plays [notes] in turn, [each] ms per note, for [ms] in total. */
    private fun OctaveScroller.cycle(from: Long, ms: Long, each: Long, vararg notes: Int): Long {
        var t = from
        while (t < from + ms) {
            update(t, notes[((t - from) / each % notes.size).toInt()], false)
            t += step
        }
        return t
    }

    @Test
    fun playingAcrossC5AndC6RecentersAfterDelay() {
        val s = OctaveScroller()
        // Phrases spread over C5–C6, never staying in one octave.
        s.cycle(0, 9_000, 400, 72, 76, 79, 84, 81, 77)
        assertEquals(4, s.center)
        s.cycle(9_000, 1_500, 400, 72, 76, 79, 84, 81, 77)
        assertEquals(5, s.center)
    }

    @Test
    fun briefExcursionsDoNotMoveTheView() {
        val s = OctaveScroller()
        // Mostly around A4, with a short jump up to E5 every few seconds.
        var t = 0L
        repeat(6) {
            t = s.run(t, 3_000, note = 69)
            t = s.run(t, 600, note = 76)
        }
        assertEquals(4, s.center)
    }

    @Test
    fun movingBackBeforeTheDelayCancelsTheMove() {
        val s = OctaveScroller()
        var t = s.run(0, 8_000, note = 76)
        t = s.run(t, 10_000, note = 64) // long enough to wash the E5s out of history
        assertEquals(4, s.center)
    }

    @Test
    fun setCenterMovesImmediatelyAndClamps() {
        val s = OctaveScroller()
        s.setCenter(6)
        assertEquals(5, s.center)
        s.setCenter(4)
        assertEquals(4, s.center)
    }

    @Test
    fun silencePausesWithoutRestarting() {
        val s = OctaveScroller()
        var t = s.run(0, 6_000, note = 76)
        t = s.run(t, 3_000, note = null)
        assertEquals(4, s.center)
        s.run(t, 4_100, note = 76)
        assertEquals(5, s.center)
    }

    @Test
    fun lockedNeverMoves() {
        val s = OctaveScroller()
        val t = s.run(0, 15_000, note = 76, locked = true)
        assertEquals(4, s.center)
        // After unlocking, the count starts from zero.
        s.run(t, 9_000, note = 76)
        assertEquals(4, s.center)
    }

    @Test
    fun shorterRecenterDelay() {
        val s = OctaveScroller(holdMs = 3_000)
        s.run(0, 3_100, note = 76)
        assertEquals(5, s.center)
    }

    @Test
    fun clampsToKeyboardRange() {
        val s = OctaveScroller()
        s.run(0, 10_100, note = 40) // E2
        assertEquals(3, s.center)
    }
}
