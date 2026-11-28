package app.theremintrainer.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.theremintrainer.pitch.NoteMath
import kotlin.math.floor
import kotlin.math.roundToInt

/** The whole keyboard runs C2–B6; three octaves are visible at a time. */
const val PIANO_LOW = 36
const val PIANO_HIGH = 95
private const val VISIBLE_WHITES = 21
private const val TOTAL_WHITES = 35
private const val MAX_VIEW_START = (TOTAL_WHITES - VISIBLE_WHITES).toFloat()
private const val BLACK_WIDTH = 0.6f
private const val BLACK_HEIGHT = 0.62f

private val WHITE_INDEX = intArrayOf(0, -1, 1, -1, 2, 3, -1, 4, -1, 5, -1, 6)
/** For black keys: the white-key boundary they sit on, within the octave. */
private val BLACK_BOUNDARY = intArrayOf(-1, 1, -1, 2, -1, -1, 4, -1, 5, -1, 6, -1)
private val WHITE_PITCH_CLASSES = intArrayOf(0, 2, 4, 5, 7, 9, 11)

private fun isBlack(midi: Int) = WHITE_INDEX[Math.floorMod(midi, 12)] < 0

/** Horizontal center of a key, in white-key widths from the left edge of C2. */
internal fun keyCenter(midi: Int): Float {
    val octave = Math.floorDiv(midi - PIANO_LOW, 12)
    val pc = Math.floorMod(midi, 12)
    return if (isBlack(midi)) {
        (octave * 7 + BLACK_BOUNDARY[pc]).toFloat()
    } else {
        octave * 7 + WHITE_INDEX[pc] + 0.5f
    }
}

/** Horizontal position of a continuous pitch, sliding smoothly between key centers. */
internal fun pitchPosition(midi: Double): Float {
    val low = floor(midi).toInt()
    val fraction = (midi - low).toFloat()
    return keyCenter(low) + (keyCenter(low + 1) - keyCenter(low)) * fraction
}

/** First white key (in white-key widths from C2) shown when [centerOctave] is centered. */
private fun viewStartFor(centerOctave: Int) = ((centerOctave - 1) - NoteMath.octave(PIANO_LOW)) * 7f

@Composable
fun Piano(
    midi: Double?,
    note: Int?,
    toneNote: Int?,
    silent: Boolean,
    centerOctave: Int,
    onKeyTap: (Int) -> Unit,
    /** How long after the last touch a manually scrolled keyboard returns. */
    snapBackMs: Long,
    onSnapBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Left edge of the view, in white keys from C2. Animated for automatic moves,
    // set directly while you drag.
    val view = remember { Animatable(viewStartFor(centerOctave)) }
    var manual by remember { mutableStateOf(false) }
    var lastTouch by remember { mutableLongStateOf(0L) }
    val scope = rememberCoroutineScope()
    val currentOnTap by rememberUpdatedState(onKeyTap)
    val currentOnSnapBack by rememberUpdatedState(onSnapBack)
    val textMeasurer = rememberTextMeasurer()

    LaunchedEffect(centerOctave, manual) {
        if (!manual) view.animateTo(viewStartFor(centerOctave), tween(700, easing = FastOutSlowInEasing))
    }
    // Every touch restarts this; once it runs out, hand the view back.
    LaunchedEffect(manual, lastTouch, snapBackMs) {
        if (manual) {
            delay(snapBackMs)
            currentOnSnapBack()
            manual = false
        }
    }
    val viewStart = view.value

    Canvas(
        modifier
            .clipToBounds()
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    if (manual) lastTouch = System.nanoTime()
                    val top = MARKER_SPACE.toPx()
                    keyAt(pos, size.width.toFloat(), size.height - top, top, view.value)
                        ?.let(currentOnTap)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        manual = true
                        lastTouch = System.nanoTime()
                    },
                    onDragEnd = { lastTouch = System.nanoTime() },
                ) { change, dx ->
                    change.consume()
                    val keyWidth = size.width.toFloat() / VISIBLE_WHITES
                    val next = (view.value - dx / keyWidth).coerceIn(0f, MAX_VIEW_START)
                    scope.launch { view.snapTo(next) }
                    lastTouch = System.nanoTime()
                }
            }
    ) {
        val top = MARKER_SPACE.toPx()
        val keyHeight = size.height - top
        val keyWidth = size.width / VISIBLE_WHITES
        val gap = 1.5.dp.toPx()
        val radius = CornerRadius(4.dp.toPx())
        val played = if (silent) null else note

        fun keyColor(m: Int, black: Boolean): Color = when {
            m == toneNote && m == played -> if (black) Palette.blackKeyMatched else Palette.whiteKeyMatched
            m == toneNote -> if (black) Palette.blackKeyTone else Palette.whiteKeyTone
            m == played -> if (black) Palette.blackKeyPlayed else Palette.whiteKeyPlayed
            else -> if (black) Palette.blackKey else Palette.whiteKey
        }

        for (m in PIANO_LOW..PIANO_HIGH) {
            if (isBlack(m)) continue
            val left = (keyCenter(m) - 0.5f - viewStart) * keyWidth
            if (left > size.width || left + keyWidth < 0) continue
            drawRoundRect(
                color = keyColor(m, black = false),
                topLeft = Offset(left + gap / 2, top),
                size = Size(keyWidth - gap, keyHeight),
                cornerRadius = radius,
            )
            if (Math.floorMod(m, 12) == 0) {
                drawCentered(textMeasurer, NoteMath.fullName(m), left + keyWidth / 2, top + keyHeight - 22.dp.toPx())
            }
        }
        for (m in PIANO_LOW..PIANO_HIGH) {
            if (!isBlack(m)) continue
            val left = (keyCenter(m) - BLACK_WIDTH / 2 - viewStart) * keyWidth
            if (left > size.width || left + keyWidth < 0) continue
            drawRoundRect(
                color = keyColor(m, black = true),
                topLeft = Offset(left, top),
                size = Size(keyWidth * BLACK_WIDTH, keyHeight * BLACK_HEIGHT),
                cornerRadius = radius,
            )
        }

        if (midi != null && !silent) {
            val x = (pitchPosition(midi) - viewStart) * keyWidth
            if (x in 0f..size.width) {
                val half = 8.dp.toPx()
                drawPath(
                    Path().apply {
                        moveTo(x - half, 0f)
                        lineTo(x + half, 0f)
                        lineTo(x, top - 1.dp.toPx())
                        close()
                    },
                    Palette.marker,
                )
            } else {
                drawEdgeLabel(textMeasurer, midi.roundToInt(), onLeft = x < 0, y = top + keyHeight * 0.72f)
            }
        }
    }
}

private val MARKER_SPACE = 14.dp

private fun keyAt(pos: Offset, width: Float, keyHeight: Float, top: Float, viewStart: Float): Int? {
    val keyWidth = width / VISIBLE_WHITES
    val y = (pos.y - top).coerceAtLeast(0f)
    if (y < keyHeight * BLACK_HEIGHT) {
        for (m in PIANO_LOW..PIANO_HIGH) {
            if (!isBlack(m)) continue
            val left = (keyCenter(m) - BLACK_WIDTH / 2 - viewStart) * keyWidth
            if (pos.x >= left && pos.x <= left + keyWidth * BLACK_WIDTH) return m
        }
    }
    val white = floor(pos.x / keyWidth + viewStart).toInt()
    if (white < 0) return null
    val m = PIANO_LOW + (white / 7) * 12 + WHITE_PITCH_CLASSES[white % 7]
    return m.takeIf { it in PIANO_LOW..PIANO_HIGH }
}

private fun DrawScope.drawCentered(tm: TextMeasurer, text: String, cx: Float, y: Float) {
    val layout = tm.measure(text, TextStyle(color = Palette.keyLabel, fontSize = 12.sp))
    drawText(layout, topLeft = Offset(cx - layout.size.width / 2f, y))
}

/** Shown at the keyboard's edge when the pitch is outside the visible octaves. */
private fun DrawScope.drawEdgeLabel(tm: TextMeasurer, midi: Int, onLeft: Boolean, y: Float) {
    val text = if (onLeft) "◀ ${NoteMath.fullName(midi)}" else "${NoteMath.fullName(midi)} ▶"
    val layout = tm.measure(
        text,
        TextStyle(color = Palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium),
    )
    val padX = 8.dp.toPx()
    val padY = 3.dp.toPx()
    val w = layout.size.width + padX * 2
    val h = layout.size.height + padY * 2
    val x = if (onLeft) 4.dp.toPx() else size.width - w - 4.dp.toPx()
    drawRoundRect(Palette.off, Offset(x, y - h / 2), Size(w, h), CornerRadius(6.dp.toPx()))
    drawText(layout, topLeft = Offset(x + padX, y - h / 2 + padY))
}
