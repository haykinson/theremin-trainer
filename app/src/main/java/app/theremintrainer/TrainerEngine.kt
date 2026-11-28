package app.theremintrainer

import android.content.Context
import android.os.SystemClock
import app.theremintrainer.audio.AudioInput
import app.theremintrainer.audio.MetronomePlayer
import app.theremintrainer.audio.TonePlayer
import app.theremintrainer.pitch.NoteMath
import app.theremintrainer.pitch.NoteTracker
import app.theremintrainer.pitch.OctaveScroller
import app.theremintrainer.pitch.YinPitchDetector
import app.theremintrainer.settings.InputMode
import app.theremintrainer.settings.Settings
import app.theremintrainer.settings.SettingsStore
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
    val settings: Settings = Settings(),
    val metronomeOn: Boolean = false,
    val bpm: Int = MetronomePlayer.DEFAULT_BPM,
    /** Counts up on every metronome beat; drives the beat light. */
    val beat: Long = 0,
)

/** Connects audio in, pitch tracking, the octave view and the tone generator. */
class TrainerEngine(context: Context, private val store: SettingsStore) {
    private val _state = MutableStateFlow(
        UiState(
            settings = store.load(),
            bpm = store.loadBpm(MetronomePlayer.DEFAULT_BPM, MetronomePlayer.MIN_BPM..MetronomePlayer.MAX_BPM),
        )
    )
    val state: StateFlow<UiState> = _state

    private val tracker = NoteTracker()
    private val scroller = OctaveScroller()
    private val tone = TonePlayer(context)
    private val metronome = MetronomePlayer(context).apply {
        bpm = _state.value.bpm
        onBeat = { n -> _state.update { it.copy(beat = n) } }
    }

    @Volatile private var detector: YinPitchDetector? = null
    @Volatile private var toneNote: Int? = null
    @Volatile private var a4Hz = NoteMath.A4_HZ

    private val input = AudioInput(
        context = context,
        windowSize = WINDOW,
        hopSize = HOP,
        onWindow = ::onWindow,
        onSourceChanged = ::onSourceChanged,
    )

    init {
        apply(_state.value.settings)
    }

    fun start() {
        _state.update { it.copy(permissionGranted = true) }
        input.start()
    }

    fun stop() {
        input.stop()
        setTone(null)
        setMetronome(false)
    }

    fun toggleMetronome() = setMetronome(!metronome.isRunning)

    private fun setMetronome(on: Boolean) {
        if (on) metronome.start() else metronome.stop()
        _state.update { it.copy(metronomeOn = on) }
    }

    /** Nudges the tempo by [delta] BPM and remembers it for next time. */
    fun changeBpm(delta: Int) {
        val bpm = (_state.value.bpm + delta).coerceIn(MetronomePlayer.MIN_BPM, MetronomePlayer.MAX_BPM)
        if (bpm == _state.value.bpm) return
        metronome.bpm = bpm
        store.saveBpm(bpm)
        _state.update { it.copy(bpm = bpm) }
    }

    fun setPermissionGranted(granted: Boolean) {
        _state.update { it.copy(permissionGranted = granted) }
    }

    /** Applies and saves new settings. Main thread only. */
    fun updateSettings(settings: Settings) {
        if (settings == _state.value.settings) return
        store.save(settings)
        apply(settings)
        _state.update { it.copy(settings = settings) }
    }

    private fun apply(s: Settings) {
        val newA4 = s.a4Hz.toDouble()
        synchronized(tracker) {
            tracker.holdMs = s.holdMs.toLong()
            if (tracker.a4Hz != newA4) {
                tracker.a4Hz = newA4
                tracker.reset()
            }
        }
        scroller.holdMs = s.recenterSeconds * 1000L
        tone.volume = s.toneVolumePercent / 100f
        input.allowUsb = s.inputMode == InputMode.AUTO
        if (a4Hz != newA4) {
            a4Hz = newA4
            toneNote?.let { tone.play(NoteMath.midiToHz(it.toDouble(), newA4)) }
        }
    }

    /**
     * Called when a manually scrolled keyboard times out. In tone mode the view centers on
     * the tone's octave. Otherwise it returns to the automatic view, or to the recognized
     * note's octave if that view wouldn't show the note.
     */
    fun snapBackView() {
        val tone = toneNote
        val note = _state.value.note
        val target = when {
            tone != null -> NoteMath.octave(tone)
            note != null && !scroller.isVisible(note) -> NoteMath.octave(note)
            else -> null
        }
        if (target != null) scroller.setCenter(target)
        _state.update { it.copy(centerOctave = scroller.center) }
    }

    /** Tapping the playing key stops tone mode; tapping any other key starts or changes it. */
    fun onKeyTap(note: Int) {
        setTone(if (toneNote == note) null else note)
    }

    private fun setTone(note: Int?) {
        toneNote = note
        if (note == null) tone.stop() else tone.play(NoteMath.midiToHz(note.toDouble(), a4Hz))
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
