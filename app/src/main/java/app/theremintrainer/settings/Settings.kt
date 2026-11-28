package app.theremintrainer.settings

import android.content.Context

enum class InputMode {
    /** Use a USB audio interface when one is plugged in, otherwise the phone mic. */
    AUTO,
    /** Always use the phone's built-in mic. */
    PHONE_MIC,
}

data class Settings(
    /** Reference pitch for A4. */
    val a4Hz: Int = 440,
    /** How long a new note must last before the note name changes. */
    val holdMs: Int = 250,
    /** How long you must stay in another octave before the keyboard recenters. */
    val recenterSeconds: Int = 10,
    /** Within ±this many cents counts as in tune (green). Amber extends to 2.5× this. */
    val inTuneCents: Int = 10,
    val toneVolumePercent: Int = 50,
    val inputMode: InputMode = InputMode.AUTO,
) {
    companion object {
        val A4_RANGE = 430..450
        val HOLD_RANGE = 100..600
        val RECENTER_RANGE = 3..30
        val IN_TUNE_RANGE = 3..25
        val VOLUME_RANGE = 10..100
    }
}

/** Saves settings in SharedPreferences so they survive restarts. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): Settings {
        val d = Settings()
        return Settings(
            a4Hz = prefs.getInt(KEY_A4, d.a4Hz).coerceIn(Settings.A4_RANGE),
            holdMs = prefs.getInt(KEY_HOLD, d.holdMs).coerceIn(Settings.HOLD_RANGE),
            recenterSeconds = prefs.getInt(KEY_RECENTER, d.recenterSeconds).coerceIn(Settings.RECENTER_RANGE),
            inTuneCents = prefs.getInt(KEY_IN_TUNE, d.inTuneCents).coerceIn(Settings.IN_TUNE_RANGE),
            toneVolumePercent = prefs.getInt(KEY_VOLUME, d.toneVolumePercent).coerceIn(Settings.VOLUME_RANGE),
            inputMode = runCatching {
                InputMode.valueOf(prefs.getString(KEY_INPUT, d.inputMode.name)!!)
            }.getOrDefault(d.inputMode),
        )
    }

    fun save(s: Settings) {
        prefs.edit()
            .putInt(KEY_A4, s.a4Hz)
            .putInt(KEY_HOLD, s.holdMs)
            .putInt(KEY_RECENTER, s.recenterSeconds)
            .putInt(KEY_IN_TUNE, s.inTuneCents)
            .putInt(KEY_VOLUME, s.toneVolumePercent)
            .putString(KEY_INPUT, s.inputMode.name)
            .apply()
    }

    /** Metronome tempo is kept apart from [Settings] so "Reset to defaults" leaves it alone. */
    fun loadBpm(default: Int, range: IntRange): Int = prefs.getInt(KEY_BPM, default).coerceIn(range)

    fun saveBpm(bpm: Int) {
        prefs.edit().putInt(KEY_BPM, bpm).apply()
    }

    private companion object {
        const val KEY_BPM = "metronome_bpm"
        const val KEY_A4 = "a4_hz"
        const val KEY_HOLD = "hold_ms"
        const val KEY_RECENTER = "recenter_seconds"
        const val KEY_IN_TUNE = "in_tune_cents"
        const val KEY_VOLUME = "tone_volume_percent"
        const val KEY_INPUT = "input_mode"
    }
}
