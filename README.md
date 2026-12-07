# Tuneq

Original Android equalizer — Kotlin, Jetpack Compose, Material You.
No paywall, no accounts, no telemetry. Local presets only.

## Modules

| Path | Role |
|------|------|
| `:app` | UI (Compose), ViewModel, foreground service |
| `:core:eq` | Pure Kotlin: band grids, presets, curve math (unit-tested) |
| `:core:audio` | Android `AudioEffect` + `Visualizer` wrappers |
| `:core:design` | Material 3 theme / typography (dynamic color) |

## Features (v0.1)

- Graphic EQ: 5 / 10 / 15 / 31 bands, ±15 dB, log-frequency curve preview
- Built-in presets (Flat, Bass, Treble, Vocal, …) + save/delete custom
- Bass boost, virtualizer, loudness, balance, limiter toggle
- Spectrum visualizer (system `Visualizer`, graceful fallback)
- Material You dynamic color (Android 12+)
- Effects via platform `Equalizer` / `BassBoost` / `Virtualizer` / `LoudnessEnhancer`

## Develop (Nix)

```bash
nix develop          # JDK 17, Android SDK, Gradle
gradle :app:assembleDebug
gradle :app:installDebug
```

`flake.nix` wires `JAVA_HOME`, `ANDROID_HOME`, and writes `local.properties`.

## Without Nix

- JDK 17
- Android SDK 35 + build-tools 35.0.0
- `gradle wrapper` if you need a full wrapper JAR, then `./gradlew :app:assembleDebug`

## Tests

```bash
gradle :core:eq:test
```

## Notes

- Target the global playback session (`audioSessionId = 0`) for system-wide
  output shaping; OEM skins may restrict this.
- All feature implementations are original; no third-party app code or assets.
