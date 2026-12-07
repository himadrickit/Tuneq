# TuneQ

![image](./assets/Design.png)

Original Android equalizer — Kotlin, Jetpack Compose, Material You.
No paywall, no accounts, no telemetry. Local presets only.

## Features (D1)

- Graphic EQ: 5 / 10 / 15 / 31 bands, ±15 dB, log-frequency curve preview
- Built-in presets (Flat, Bass, Treble, Vocal, …) + save/delete custom
- Bass boost, virtualizer, loudness, balance, limiter toggle
- Spectrum visualizer (system `Visualizer`, graceful fallback)
- Material You dynamic color (Android 12+)
- Effects via platform `Equalizer` / `BassBoost` / `Virtualizer` / `LoudnessEnhancer`

## Features (D2)

- Added Theme Support
- Import Presets

## Features (D3)

- Fix: Amoled Black shows up on Dark mode
- Export Presets
- Preset Repos

## Features (D4)

- Background Servicing with notification

## Features (D5)

- Version Checker and update

## Develop 
### Nix

```bash
nix develop          # JDK 17, Android SDK, Gradle
gradle :app:assembleDebug
gradle :app:installDebug
```

`flake.nix` wires `JAVA_HOME`, `ANDROID_HOME`, and writes `local.properties`.

### Without Nix

- JDK 17
- Android SDK 35 + build-tools 35.0.0
- `gradle wrapper` if you need a full wrapper JAR, then `./gradlew :app:assembleDebug`

## Tests

```bash
gradle :core:eq:test
```

## Notes

- Target the global playback session (`audioSessionId = 0`) for system-wide output shaping; OEM skins may restrict this.
- All feature implementations are original; no third-party app code or assets.
