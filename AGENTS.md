# SnipTutor (Kalemle Çiz) — Project Notes

## Build & Run
```bash
export ANDROID_HOME="$LOCALAPPDATA/Android/Sdk"
./gradlew :app:assembleDebug          # APK: app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
./gradlew installDebug                # installs onto a connected device
adb shell am start -n com.kalemleciz.debug/com.kalemleciz.settings.SettingsActivity
adb logcat -s KalemleCiz
```

## Environment Notes (Windows)
- Android SDK: `%LOCALAPPDATA%/Android/Sdk` (`compileSdk 35` installed)
- Gradle 8.9: `~/gradle-dist/gradle-8.9` — Gradle wrapper is also included (`./gradlew`)
- Java 20 installed; Gradle daemon emits JDK 17 bytecode
- On this machine, git-bash `curl` points to a broken CA bundle (`certifi/Python39`); use PowerShell `-UseBasicParsing` scripts for downloads if needed
- `sdkmanager` is `.bat` only: invoke from PowerShell scripts

## Architecture Notes
- `lifecycle` 2.8.x `ViewTree*` classes are `internal` in Kotlin metadata: accessed via `OverlayViewTreeAttacher.java` (public at bytecode level)
- ML Kit does not return confidence scores: OCR fallback uses heuristic quality gates (`OnDeviceOcrEngine`)
- Even in OCR-preferred modules, a RAM JPEG is generated in parallel and kept in memory (for Deep Solve / Re-solve / Include image in follow-up) and zeroed on session wipe or after serialization
- Debug application ID: `com.kalemleciz.debug` (`applicationIdSuffix`)
- TTS silent-line rules: `tts/TtsLineFilter.kt`. `"Soru:"` always stays silent; `"Kelime:"` stays silent on initial solve; `"A)"`..`"E)"` option lines stay silent only in `SubjectModule.ING` (still shown on screen). `PromptRegistry.MODULE_ENGLISH` prefixes (`Cevap`/`İşaretin`/`İpucu`/`Anlam`/`Çeldirici`) rely on this rule — update `TtsLineFilterTest` if changed
- Edge TTS threading rule: line ordering lives in `tts/LineSequencer.kt` (`stopAll -> reset` advances the sequence; covered by `LineSequencerTest`). `MediaPlayer` is created and released exclusively on the playback thread; never release it from another thread
- UI design language: Compose shares the "Ink + Highlighter" palette in `ui/InkTheme.kt`; native `View` overlays apply the same palette manually

## Edge TTS DRM Port
- `EdgeDrm.kt` is a 1:1 Kotlin port of `reference/edge_drm.py` generating `Sec-MS-GEC` v2 tokens (`<cs64 16hex>-<sha256 64hex>` with custom round constants)
- Verification: `./gradlew :app:testDebugUnitTest` checks all vectors in `EdgeDrmTest` against `reference/test_vectors.txt`
- Query params: `&Sec-MS-GEC=<token>&Sec-MS-GEC-Version=2-143.0.3650.75` (`2-` prefix required)

## Voice Channel (Screen vs. Teacher Voice Split)
- Modules with `SubjectModule.voiceChannel = true` (`MAT`, `OTO`) append `PromptRegistry.VOICE_CHANNEL`: the model emits spoken teacher explanations on separate lines prefixed with `"Ses:"` (`PromptRegistry.VOICE_PREFIX`)
- Voice lines are hidden on the card (or shown as italic subtitles when muted) and are the only lines read aloud; screen lines stay visual. Controlled by `TtsLineFilter.isSpoken(..., voiceOnly)`
- Fallback: if the model produces zero `"Ses:"` lines, `OverlayController.finishStreaming` reads all eligible lines aloud
- Enable on additional modules by setting `voiceChannel = true` in `SubjectModule`
