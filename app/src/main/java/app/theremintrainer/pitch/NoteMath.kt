package app.theremintrainer.pitch

import kotlin.math.ln
import kotlin.math.pow

/** Conversions between frequency, MIDI note numbers and note names (A4 = MIDI 69). */
object NoteMath {
    const val A4_HZ = 440.0

    private val NAMES = arrayOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")

    fun hzToMidi(hz: Double, a4: Double = A4_HZ): Double = 69.0 + 12.0 * ln(hz / a4) / ln(2.0)

    fun midiToHz(midi: Double, a4: Double = A4_HZ): Double = a4 * 2.0.pow((midi - 69.0) / 12.0)

    /** Pitch class name, e.g. "C♯". */
    fun name(midi: Int): String = NAMES[Math.floorMod(midi, 12)]

    /** Scientific-pitch octave number: MIDI 60 is C4. */
    fun octave(midi: Int): Int = Math.floorDiv(midi, 12) - 1

    fun fullName(midi: Int): String = name(midi) + octave(midi)
}
