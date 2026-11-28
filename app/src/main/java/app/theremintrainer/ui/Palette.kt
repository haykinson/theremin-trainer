package app.theremintrainer.ui

import androidx.compose.ui.graphics.Color

/** Dark, low-glare colors so the screen is easy to read from a music stand. */
object Palette {
    val background = Color(0xFF111317)
    val surface = Color(0xFF1B1E24)
    val border = Color(0xFF2C3038)
    val textPrimary = Color(0xFFECEDEE)
    val textSecondary = Color(0xFF9BA1A6)
    val textMuted = Color(0xFF5F656B)

    val inTune = Color(0xFF4CC38A)
    val inTuneBg = Color(0xFF16352A)
    val close = Color(0xFFF2B544)
    val off = Color(0xFFEF5F5F)
    val warningBg = Color(0xFF3A2E12)

    val accent = Color(0xFF4C9AFF)
    val accentBg = Color(0xFF15294A)

    val tone = Color(0xFFA78BFA)
    val toneBg = Color(0xFF261F45)

    val whiteKey = Color(0xFFE6E7EA)
    val whiteKeyPlayed = Color(0xFF8FB8FF)
    val whiteKeyTone = Color(0xFFBFAEFF)
    val whiteKeyMatched = Color(0xFF86DDB0)
    val blackKey = Color(0xFF22252B)
    val blackKeyPlayed = Color(0xFF3B7BFF)
    val blackKeyTone = Color(0xFF7C5CF0)
    val blackKeyMatched = Color(0xFF2E9E68)
    val keyLabel = Color(0xFF7A8087)
    val marker = Color(0xFFEF5F5F)

    /** Needle color: green within the in-tune zone, amber within 2.5× of it, red beyond. */
    fun forCents(cents: Double, inTuneCents: Int): Color {
        val c = kotlin.math.abs(cents)
        return when {
            c <= inTuneCents -> inTune
            c <= inTuneCents * 2.5 -> close
            else -> off
        }
    }
}
