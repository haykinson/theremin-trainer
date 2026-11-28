package app.theremintrainer

import android.content.Context
import android.os.SystemClock
import app.theremintrainer.audio.AudioInput
import app.theremintrainer.audio.TonePlayer
import app.theremintrainer.pitch.NoteMath
import app.theremintrainer.pitch.NoteTracker
import app.theremintrainer.pitch.OctaveScroller
import app.theremintrainer.pitch.YinPitchDetector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.log10
import kotlin.math.sqrt

data class UiState(
    val permissionGranted: Boolean = false,
    val inputName: String = "Starting…",
    val inputIsUsb: Boolean = false,
    /** Input level, 0 (−60 dBFS or quieter) to 1 (full scale). */
    val level: Float = 0f,
    /** Stable, snapped note being played (MIDI number). */
    val note: Int? = null,
    /** Smoothed continuous pitch in MIDI units. */
    val midi: Double? = null,
    val cents: Double? = null,
    val silent: Boolean = true,
    val centerOctave: Int = 4,
    /** Note being generated in tone mode, or null when tone mode is off. */
    val toneNote: Int? = null,
)

/** Connects audio in, pitch tracking, the octave view and the tone generator. */
class TrainerEngine(context: Context) {
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private val tracker = NoteTracker()
    private val scroller = OctaveScroller()
    private val tone = TonePlayer(context)

    @Volatile private var detector: YinPitchDetector? = null
    @Volatile private var toneNote: Int? = null

    private val input = AudioInput(
        context = context,
        windowSize = WINDOW,
        hopSize = HOP,
        onWindow = ::onWindow,
        onSourceChanged = ::onSourceChanged,
    )

    fun start() {
        _state.update { it.copy(permissionGranted = true) }
        input.start()
    }

    fun stop() {
        input.stop()
        setTone(null)
    }

    fun setPermissionGranted(granted: Boolean) {
        _state.update { it.copy(permissionGranted = granted) }
    }

    /** Tapping the playing key stops tone mode; tapping any other key starts or changes it. */
    fun onKeyTap(note: Int) {
        setTone(if (toneNote == note) null else note)
    }

    private fun setTone(note: Int?) {
        toneNote = note
        if (note == null) tone.stop() else tone.play(NoteMath.midiToHz(note.toDouble()))
        _state.update { it.copy(toneNote = note) }
    }

    private fun onSourceChanged(source: AudioInput.Source) {
        detector = YinPitchDetector(source.sampleRate, bufferSize = WINDOW)
        synchronized(tracker) { tracker.reset() }
        _state.update { it.copy(inputName = source.name, inputIsUsb = source.isUsb) }
    }

    private fun onWindow(window: FloatArray) {
        val now = SystemClock.uptimeMillis()

        var sumSquares = 0.0
        for (s in window) sumSquares += s * s
        val rms = sqrt(sumSquares / window.size)
        val db = if (rms > 0) 20 * log10(rms) else -120.0
        val level = ((db + 60) / 60).toFloat().coerceIn(0f, 1f)

        val hz = if (rms < SILENCE_RMS) null else detector?.detect(window)?.frequency
        val reading = synchronized(tracker) { tracker.update(now, hz) }
        val center = scroller.update(
            now,
            note = if (reading.silent) null else reading.note,
            locked = toneNote != null,
        )

        _state.update {
            it.copy(
                level = level,
                note = reading.note,
                midi = reading.midi,
                cents = reading.cents,
                silent = reading.silent,
                centerOctave = center,
            )
        }
    }

    companion object {
        /** About 43 ms at 48 kHz; long enough for notes down to ~50 Hz. */
        private const val WINDOW = 2048
        /** About 21 ms between pitch updates. */
        private const val HOP = 1024
        /** Roughly −54 dBFS. Quieter input counts as silence. */
        private const val SILENCE_RMS = 0.002
    }
}
