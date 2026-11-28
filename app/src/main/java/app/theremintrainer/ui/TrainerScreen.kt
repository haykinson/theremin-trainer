package app.theremintrainer.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.theremintrainer.settings.Settings
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.theremintrainer.UiState
import app.theremintrainer.pitch.NoteMath
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun TrainerScreen(
    state: UiState,
    onKeyTap: (Int) -> Unit,
    onSettingsChange: (Settings) -> Unit,
    onSnapBack: () -> Unit,
    onToggleMetronome: () -> Unit,
    onChangeBpm: (Int) -> Unit,
    onRequestPermission: () -> Unit,
) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.background)
    ) {
        if (!state.permissionGranted) {
            PermissionPrompt(onRequestPermission)
            return@Box
        }
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            TopBar(state, onOpenSettings = { showSettings = true })
            Row(
                Modifier.fillMaxWidth().weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
            ) {
                NoteDisplay(state)
                // Always laid out (invisible when off) so the big note never shifts sideways.
                ToneBox(state.toneNote, if (state.silent) null else state.note)
                Column(Modifier.widthIn(max = 420.dp).weight(1f, fill = false)) {
                    CentsMeter(state, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(16.dp))
                    MetronomeBar(
                        on = state.metronomeOn,
                        bpm = state.bpm,
                        beat = state.beat,
                        onToggle = onToggleMetronome,
                        onChangeBpm = onChangeBpm,
                    )
                }
            }
            Piano(
                midi = state.midi,
                note = state.note,
                toneNote = state.toneNote,
                silent = state.silent,
                centerOctave = state.centerOctave,
                onKeyTap = onKeyTap,
                snapBackMs = state.settings.recenterSeconds * 1000L,
                onSnapBack = onSnapBack,
                modifier = Modifier.fillMaxWidth().weight(0.8f).padding(bottom = 4.dp),
            )
        }
        if (showSettings) {
            SettingsPanel(
                settings = state.settings,
                onChange = onSettingsChange,
                onClose = { showSettings = false },
            )
        }
    }
}

@Composable
private fun TopBar(state: UiState, onOpenSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Chip(
            text = (if (state.inputIsUsb) "USB · " else "") + state.inputName,
            fg = if (state.inputIsUsb) Palette.inTune else Palette.close,
            bg = if (state.inputIsUsb) Palette.inTuneBg else Palette.warningBg,
        )
        LevelMeter(state.level)
        Spacer(Modifier.weight(1f))
        if (state.toneNote != null) {
            if (!state.inputIsUsb) {
                Chip("The phone mic can hear the tone", Palette.close, Palette.warningBg)
            }
            Chip("Octave locked · tap the purple key to stop", Palette.tone, Palette.toneBg)
        }
        Text(
            "A4 = ${state.settings.a4Hz} Hz  ·  Settings",
            color = Palette.textPrimary,
            fontSize = 13.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenSettings)
                .border(1.dp, Palette.border, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun Chip(text: String, fg: Color, bg: Color) {
    Text(
        text,
        color = fg,
        fontSize = 13.sp,
        modifier = Modifier
            .background(bg, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Small input-level bar, handy for setting the iRig's gain knob. */
@Composable
private fun LevelMeter(level: Float) {
    Canvas(Modifier.width(64.dp).height(6.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(Palette.surface, cornerRadius = r)
        val color = when {
            level > 0.95f -> Palette.off
            level > 0.8f -> Palette.close
            else -> Palette.inTune
        }
        drawRoundRect(color, size = Size(size.width * level, size.height), cornerRadius = r)
    }
}

@Composable
private fun NoteDisplay(state: UiState) {
    val note = state.note
    val matched = note != null && !state.silent && note == state.toneNote
    val color = when {
        note == null -> Palette.textMuted
        matched -> Palette.inTune
        state.silent -> Palette.textMuted
        else -> Palette.textPrimary
    }
    Row(
        Modifier.width(230.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = note?.let { noteName(it) } ?: AnnotatedString("Play a note"),
            color = color,
            fontSize = if (note == null) 26.sp else 128.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = if (note == null) 26.sp else 128.sp,
            modifier = if (note == null) Modifier.padding(bottom = 50.dp) else Modifier,
        )
        if (note != null) {
            Text(
                text = NoteMath.octave(note).toString(),
                color = if (matched) Palette.inTune else Palette.textSecondary,
                fontSize = 44.sp,
                modifier = Modifier.padding(start = 2.dp, bottom = 18.dp),
            )
        }
    }
}

/** Note letter with a smaller, raised sharp sign, as in printed music. */
private fun noteName(midi: Int): AnnotatedString = buildAnnotatedString {
    val name = NoteMath.name(midi)
    append(name.take(1))
    if (name.length > 1) {
        withStyle(SpanStyle(fontSize = 64.sp, baselineShift = BaselineShift(0.55f))) {
            append(name.drop(1))
        }
    }
}

@Composable
private fun ToneBox(tone: Int?, playedNote: Int?) {
    val toneNote = tone ?: 69
    Column(
        Modifier
            .alpha(if (tone == null) 0f else 1f)
            .width(150.dp)
            .border(1.5.dp, Palette.tone, RoundedCornerShape(10.dp))
            .background(Palette.toneBg, RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .widthIn(min = 96.dp),
    ) {
        Text("♪ Tone", color = Palette.tone, fontSize = 13.sp)
        Text(
            NoteMath.fullName(toneNote),
            color = Palette.tone,
            fontSize = 40.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 44.sp,
        )
        val diff = playedNote?.let { it - toneNote }
        Text(
            when {
                diff == null -> " "
                diff == 0 -> "✓ matched"
                else -> "${abs(diff)} semitone${if (abs(diff) > 1) "s" else ""} ${if (diff > 0) "above" else "below"}"
            },
            color = if (diff == 0) Palette.inTune else Palette.tone,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun CentsMeter(state: UiState, modifier: Modifier) {
    val cents = state.cents
    val active = cents != null && !state.silent
    val clamped = (cents ?: 0.0).coerceIn(-50.0, 50.0).toFloat()
    val needle by animateFloatAsState(
        clamped,
        spring(stiffness = Spring.StiffnessHigh),
        label = "needle",
    )
    val inTune = state.settings.inTuneCents
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            val rounded = cents?.roundToInt() ?: 0
            Text(
                // Beyond ±50¢ the label hasn't caught up with a jump yet; say so, not "−936¢".
                text = if (!active) "—" else when {
                    rounded > 50 -> "> +50¢"
                    rounded < -50 -> "< −50¢"
                    rounded > 0 -> "+$rounded¢"
                    rounded < 0 -> "−${-rounded}¢"
                    else -> "±0¢"
                },
                color = if (active) Palette.forCents(cents, inTune) else Palette.textMuted,
                fontSize = 30.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.weight(1f))
            val hz = state.midi?.takeIf { active }?.let { NoteMath.midiToHz(it, state.settings.a4Hz.toDouble()) }
            Text(
                hz?.let { "%.1f Hz".format(it) } ?: "no signal",
                color = Palette.textSecondary,
                fontSize = 15.sp,
            )
        }
        Spacer(Modifier.height(6.dp))
        Canvas(Modifier.fillMaxWidth().height(36.dp)) {
            val r = CornerRadius(8.dp.toPx())
            drawRoundRect(Palette.surface, cornerRadius = r)
            // ±50¢ spans the full width, so the ±inTune zone is inTune/50 of it.
            val zone = size.width * inTune / 50f
            drawRect(
                Palette.inTuneBg,
                topLeft = Offset((size.width - zone) / 2, 0f),
                size = Size(zone, size.height),
            )
            val mid = size.width / 2
            drawRect(
                Palette.textSecondary,
                topLeft = Offset(mid - 1.dp.toPx(), -3.dp.toPx()),
                size = Size(2.dp.toPx(), size.height + 6.dp.toPx()),
            )
            if (active) {
                val x = mid + needle / 50f * mid
                val w = 8.dp.toPx()
                drawRoundRect(
                    Palette.forCents(cents, inTune),
                    topLeft = Offset(x - w / 2, 3.dp.toPx()),
                    size = Size(w, size.height - 6.dp.toPx()),
                    cornerRadius = CornerRadius(w / 2),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text("−50 flat", color = Palette.textMuted, fontSize = 12.sp)
            Text("in tune", color = Palette.textMuted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Text("sharp +50", color = Palette.textMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun PermissionPrompt(onRequest: () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Theremin Trainer needs the microphone to hear your playing",
            color = Palette.textPrimary,
            fontSize = 18.sp,
        )
        Spacer(Modifier.size(16.dp))
        Button(
            onClick = onRequest,
            colors = ButtonDefaults.buttonColors(containerColor = Palette.accent),
        ) { Text("Allow microphone") }
    }
}
