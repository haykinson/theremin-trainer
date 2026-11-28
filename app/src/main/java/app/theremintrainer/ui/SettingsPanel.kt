package app.theremintrainer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.theremintrainer.settings.InputMode
import app.theremintrainer.settings.Settings
import kotlin.math.roundToInt

/**
 * Settings overlay. Changes apply immediately (and are saved), so you can keep playing
 * and hear or see the effect. Tap outside the card or "Done" to close.
 */
@Composable
fun SettingsPanel(
    settings: Settings,
    onChange: (Settings) -> Unit,
    onClose: () -> Unit,
) {
    val noRipple = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(interactionSource = noRipple, indication = null, onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 900.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Palette.surface)
                .border(1.dp, Palette.border, RoundedCornerShape(16.dp))
                // Swallow taps so they don't fall through to the scrim and close the panel.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Settings", color = Palette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { onChange(Settings()) }) {
                    Text("Reset to defaults", color = Palette.textSecondary)
                }
                Button(
                    onClick = onClose,
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.accent),
                ) { Text("Done") }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                Column(Modifier.weight(1f)) {
                    SliderSetting(
                        label = "A4 reference",
                        hint = "Pitch the notes are measured against",
                        valueText = "${settings.a4Hz} Hz",
                        value = settings.a4Hz,
                        range = Settings.A4_RANGE,
                        step = 1,
                    ) { onChange(settings.copy(a4Hz = it)) }
                    SliderSetting(
                        label = "Note hold time",
                        hint = "How long a new note must last before the name changes",
                        valueText = "${settings.holdMs} ms",
                        value = settings.holdMs,
                        range = Settings.HOLD_RANGE,
                        step = 50,
                    ) { onChange(settings.copy(holdMs = it)) }
                    SliderSetting(
                        label = "Keyboard recenter delay",
                        hint = "Before the keyboard follows you, or returns after scrolling",
                        valueText = "${settings.recenterSeconds} s",
                        value = settings.recenterSeconds,
                        range = Settings.RECENTER_RANGE,
                        step = 1,
                    ) { onChange(settings.copy(recenterSeconds = it)) }
                }
                Column(Modifier.weight(1f)) {
                    SliderSetting(
                        label = "In-tune zone",
                        hint = "Green within this range; amber up to 2.5× it",
                        valueText = "±${settings.inTuneCents}¢",
                        value = settings.inTuneCents,
                        range = Settings.IN_TUNE_RANGE,
                        step = 1,
                    ) { onChange(settings.copy(inTuneCents = it)) }
                    SliderSetting(
                        label = "Tone volume",
                        hint = "Loudness of the reference tone",
                        valueText = "${settings.toneVolumePercent}%",
                        value = settings.toneVolumePercent,
                        range = Settings.VOLUME_RANGE,
                        step = 10,
                    ) { onChange(settings.copy(toneVolumePercent = it)) }
                    InputSetting(settings.inputMode) { onChange(settings.copy(inputMode = it)) }
                }
            }
        }
    }
}

@Composable
private fun SliderSetting(
    label: String,
    hint: String,
    valueText: String,
    value: Int,
    range: IntRange,
    step: Int,
    onChange: (Int) -> Unit,
) {
    Column(Modifier.padding(top = 10.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(label, color = Palette.textPrimary, fontSize = 15.sp)
            Spacer(Modifier.weight(1f))
            Text(valueText, color = Palette.accent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
        Text(hint, color = Palette.textSecondary, fontSize = 12.sp)
        Slider(
            value = value.toFloat(),
            onValueChange = { raw ->
                val snapped = range.first + ((raw - range.first) / step).roundToInt() * step
                val v = snapped.coerceIn(range)
                if (v != value) onChange(v)
            },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first) / step - 1,
            colors = SliderDefaults.colors(
                thumbColor = Palette.accent,
                activeTrackColor = Palette.accent,
                inactiveTrackColor = Palette.border,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
            modifier = Modifier.height(32.dp),
        )
    }
}

@Composable
private fun InputSetting(mode: InputMode, onChange: (InputMode) -> Unit) {
    Column(Modifier.padding(top = 10.dp)) {
        Text("Audio input", color = Palette.textPrimary, fontSize = 15.sp)
        Text("Which input to listen to", color = Palette.textSecondary, fontSize = 12.sp)
        Row(
            Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Choice("USB when plugged in", mode == InputMode.AUTO) { onChange(InputMode.AUTO) }
            Choice("Always phone mic", mode == InputMode.PHONE_MIC) { onChange(InputMode.PHONE_MIC) }
        }
    }
}

@Composable
private fun Choice(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Text(
        text,
        color = if (selected) Palette.accent else Palette.textSecondary,
        fontSize = 14.sp,
        modifier = Modifier
            .clip(shape)
            .background(if (selected) Palette.accentBg else Color.Transparent)
            .border(1.dp, if (selected) Palette.accent else Palette.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}
