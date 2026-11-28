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

    @Test
    fun returningToCenterOctaveRestartsCount() {
        val s = OctaveScroller()
        var t = s.run(0, 8_000, note = 76)
        t = s.run(t, 500, note = 69) // back in octave 4
        s.run(t, 8_000, note = 76)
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
