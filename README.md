# Theremin Trainer

An Android app for practicing the theremin. Set the phone up in landscape where you can see it while you play. It shows the note you're playing, how sharp or flat you are, and where that note sits on a piano keyboard.

![Theremin Trainer reading C6, 14 cents flat, with the keyboard centered on C4–B6 and the metronome controls below the cents meter](docs/screenshot.png)

## Features

- **Large note name.** Snaps to the nearest note. The name only changes after a new note has held for 250 ms and you've moved more than 60¢ away, so vibrato doesn't make it flicker. A smaller, raised ♯ follows the letter, as in printed music.
- **Cents meter.** Follows your pitch live. The needle is green inside the in-tune zone (±10¢ by default), amber up to 2.5 times that zone, and red beyond it.
- **Piano keyboard.** Spans C2–B6 and shows three octaves at a time, with a marker for your exact pitch.
  - The keyboard recenters on the range you've been playing once the recenter delay passes (10 s by default). For example, playing across C5–C6 moves the view to C4–B6.
  - Drag the keyboard sideways to look at another part of the range. After the same delay with no touches, it returns.
  - A red label at the edge shows your note when it's off screen.
- **Tone mode.** Tap a key to play a sine reference tone through the phone's speaker. Tap another key to change the note, or tap the purple key again to stop. While the tone plays, the big note name turns green when you match it, and the keyboard stays put.
- **Metronome.** Plays a click through the speaker, with − and + buttons for the tempo (hold to repeat, 30–240 BPM). A light flashes on each beat. The tempo is remembered between runs.
- **Audio input.** Uses a USB audio interface such as the IK Multimedia iRig when one is plugged in, and the phone's mic otherwise. It switches automatically when you plug in or unplug. An input level bar helps you set the interface's gain.
- **Settings** (top-right button), saved between runs:

  | Setting | Range | Default |
  | --- | --- | --- |
  | A4 reference | 430–450 Hz | 440 Hz |
  | Note hold time | 100–600 ms | 250 ms |
  | Keyboard recenter delay | 3–30 s | 10 s |
  | In-tune zone | ±3–25¢ | ±10¢ |
  | Tone volume | 10–100% | 50% |
  | Audio input | USB when plugged in, or always the phone mic | USB when plugged in |

The screen is dark, landscape only, stays awake, and hides the system bars.

## How it works

- **Pitch detection** uses the [YIN algorithm](http://audition.ens.fr/adc/pdf/2002_JASA_YIN.pdf) on 2048-sample windows at 48 kHz, updated every ~21 ms. That covers roughly 50 Hz to 2.2 kHz. Audio is recorded with Android's `UNPROCESSED` source where available, so automatic gain and noise suppression don't distort the pitch.
- **Smoothing** happens in two layers. A median filter plus light averaging drives the needle and keyboard marker. A separate hold time and switch margin decide when the note name changes.
- **The tone and metronome** are written sample by sample to low-latency `AudioTrack`s routed to the built-in speaker. Tone fades and note changes are click-free. Metronome beats are timed by sample count, so they don't drift.
- **The UI** is Jetpack Compose. The code is in `app/src/main/java/app/theremintrainer/`:

  | Package | Contents |
  | --- | --- |
  | `pitch/` | Detector, note tracker, keyboard recentering logic, note math (no Android dependencies) |
  | `audio/` | Mic/USB input, tone generator, metronome |
  | `settings/` | Settings model and storage |
  | `ui/` | Main screen, keyboard, settings panel, metronome controls |

## Building

You need the Android SDK with platform 36 (set `sdk.dir` in `local.properties`, or set `ANDROID_HOME`). Gradle downloads the Java 17 toolchain it needs.

Run the unit tests:

```bash
./gradlew testDebugUnitTest
```

Build the app and install it on a connected device:

```bash
./gradlew installDebug
```

The app needs Android 10 (API 29) or newer. It was developed on a Pixel 10 Pro with an IK Multimedia iRig USB.

## Tips

- Start with the iRig's gain knob low. A theremin's line output is louder than a guitar, and the level bar shouldn't reach red.
- With the phone mic, the reference tone from the speaker is picked up too, and the app shows a warning. The iRig doesn't have this problem.
