package app.theremintrainer.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Metronome on/off button, a light that flashes on each beat, and −/+ tempo buttons.
 * Holding − or + keeps changing the tempo.
 */
@Composable
fun MetronomeBar(
    on: Boolean,
    bpm: Int,
    beat: Long,
    onToggle: () -> Unit,
    onChangeBpm: (Int) -> Unit,
) {
    val flash = remember { Animatable(0f) }
    LaunchedEffect(beat) {
        if (on && beat > 0) {
            flash.snapTo(1f)
            flash.animateTo(0f, tween(220))
        }
    }
    LaunchedEffect(on) { if (!on) flash.snapTo(0f) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        val shape = RoundedCornerShape(10.dp)
        Row(
            Modifier
                .height(44.dp)
                .clip(shape)
                .background(if (on) Palette.accentBg else Palette.surface)
                .border(1.dp, if (on) Palette.accent else Palette.border, shape)
                .clickable(onClick = onToggle)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(
                        if (on) lerp(Palette.accentBg, Palette.accent, 0.35f + 0.65f * flash.value)
                        else Palette.textMuted
                    )
            )
            Spacer(Modifier.width(10.dp))
            // Same label both ways so the tempo buttons never shift; color and light show state.
            Text(
                "Metronome",
                color = if (on) Palette.accent else Palette.textSecondary,
                fontSize = 15.sp,
            )
        }
        Spacer(Modifier.width(14.dp))
        RepeatButton("−") { onChangeBpm(-1) }
        Text(
            "$bpm BPM",
            color = if (on) Palette.textPrimary else Palette.textSecondary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(96.dp),
        )
        RepeatButton("+") { onChangeBpm(1) }
    }
}

/** A round button that fires once on press, then repeats quickly while held. */
@Composable
private fun RepeatButton(label: String, onStep: () -> Unit) {
    val scope = rememberCoroutineScope()
    val step by rememberUpdatedState(onStep)
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Palette.surface)
            .border(1.dp, Palette.border, CircleShape)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    step()
                    val repeat = scope.launch {
                        delay(400)
                        while (true) {
                            step()
                            delay(70)
                        }
                    }
                    tryAwaitRelease()
                    repeat.cancel()
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Palette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Medium)
    }
}
