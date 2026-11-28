package app.theremintrainer.pitch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class NoteTrackerTest {
    private val step = 21L // ms between readings, matching the app's hop size

    private fun hz(midi: Double) = NoteMath.midiToHz(midi)

    /** Feeds [durationMs] of readings from [pitchAt] starting at [startMs]; returns the end time. */
    private fun NoteTracker.feed(startMs: Long, durationMs: Long, pitchAt: (Long) -> Double?): Pair<Long, NoteTracker.Reading> {
        var t = startMs
        var last: NoteTracker.Reading? = null
        while (t < startMs + durationMs) {
            last = update(t, pitchAt(t)?.let(::hz))
            t += step
        }
        return t to last!!
    }

    @Test
    fun firstNoteAppearsOnlyAfterHoldTime() {
        val tracker = NoteTracker()
        val (_, early) = tracker.feed(0, 200) { 69.0 }
        assertNull(early.note)
        val (_, later) = tracker.feed(200, 100) { 69.0 }
        assertEquals(69, later.note)
    }

    @Test
    fun vibratoAcrossTheBoundaryDoesNotFlicker() {
        val tracker = NoteTracker()
        var (t, _) = tracker.feed(0, 400) { 69.0 }
        // ±45 cent, 5.5 Hz vibrato centred 20 cents sharp of A4: crosses the halfway point often.
        val seen = mutableSetOf<Int?>()
        val end = t + 3000
        while (t < end) {
            val m = 69.2 + 0.45 * sin(2 * PI * 5.5 * t / 1000.0)
            seen += tracker.update(t, hz(m)).note
            t += step
        }
        assertEquals(setOf(69), seen)
    }

    @Test
    fun movingToANewNoteSwitchesAfterHold() {
        val tracker = NoteTracker()
        val (t1, _) = tracker.feed(0, 400) { 69.0 }
        val (t2, mid) = tracker.feed(t1, 150) { 71.0 }
        assertEquals(69, mid.note)
        val (_, after) = tracker.feed(t2, 200) { 71.0 }
        assertEquals(71, after.note)
    }

    @Test
    fun centsAreRelativeToShownNote() {
        val tracker = NoteTracker()
        val (_, r) = tracker.feed(0, 500) { 69.15 }
        assertEquals(69, r.note)
        assertEquals(15.0, r.cents!!, 0.5)
    }

    @Test
    fun customA4ShiftsTheReference() {
        val tracker = NoteTracker(a4Hz = 442.0)
        var t = 0L
        var r: NoteTracker.Reading? = null
        while (t < 500) {
            r = tracker.update(t, 442.0)
            t += step
        }
        assertEquals(69, r!!.note)
        assertEquals(0.0, r.cents!!, 0.5)
    }

    @Test
    fun customHoldTimeIsRespected() {
        val tracker = NoteTracker(holdMs = 500)
        val (_, at400) = tracker.feed(0, 400) { 69.0 }
        assertNull(at400.note)
        val (_, at550) = tracker.feed(400, 150) { 69.0 }
        assertEquals(69, at550.note)
    }

    @Test
    fun silenceKeepsLastNoteButMarksSilent() {
        val tracker = NoteTracker()
        val (t, _) = tracker.feed(0, 400) { 64.0 }
        val (_, brief) = tracker.feed(t, 100) { null }
        assertTrue(!brief.silent)
        val (_, long) = tracker.feed(t + 100, 200) { null }
        assertTrue(long.silent)
        assertEquals(64, long.note)
        assertNull(long.midi)
    }
}
