# SnipTutor (Kalemle Çiz) — "Draw with a Pen, Let the Teacher Explain"

An Android overlay tutor that lives **on top of your study app**. While you work in
Samsung Notes (or any PDF/question app), a floating **Ask** button lets you select a
question with your S Pen — the screen is never frozen, nothing is ever saved to disk,
and a streamed, line-by-line explanation appears in a draggable floating card and is
read aloud in Turkish as it is written.

> Personal project, single-user APK. UI strings and AI prompts are in Turkish —
> that is the product's target behavior, not unfinished localization.

## How it works

1. Tap the floating **Sor** button (edge-snapping, draggable, Quick Settings tile toggle).
2. The live screen dims (~40%) — the background stays the real app, no screenshot is shown.
3. Drag a rectangle over the question with S Pen (finger supported, palm rejection).
4. The moment the pen lifts (**0 ms wait**), the selection is cropped in RAM, sent to
   an AI provider, and the answer card opens on the opposite side of the selection.
5. The answer streams line by line — each completed line is normalized and queued for TTS.
6. Tap any line for **"Explain this step"**, use quick-reply chips under
   **"Ask the teacher"**, copy everything as clean plain text into Samsung Notes.

## Key features

- **Zero-latency capture** — `AccessibilityService.takeScreenshot()`, RAM-only
  `HardwareBuffer → software copy → crop → recycle`. No `MediaProjection` prompt,
  no disk writes, no storage permission.
- **Hybrid OCR ↔ vision pipeline** — bundled ML Kit OCR (text path) for
  text-heavy modules, small RAM JPEG (80–1024 px, q75–80) for math/figures/handwriting.
  Heuristic OCR quality checks trigger automatic JPEG fallback (ML Kit returns no confidence).
- **Subject modules** — one-letter badge on the button (`M` Math, `İ` English/YDS,
  `F` Science, `S` Verbal, `O` Auto) switches prompt + capture pipeline per subject.
- **Hold Context** — capture a passage without sending it; it is attached as
  `contextPassage` to the next question.
- **Three TTS engines** — pre-warmed on-device `TextToSpeech` (instant),
  Gemini cloud TTS (natural voice, PCM via `AudioTrack`, quota fallback),
  and a keyless Microsoft Edge neural TTS port (`EdgeDrm` Sec-MS-GEC v2 token,
  verified against `reference/test_vectors.txt`, device-voice fallback on failure).
- **Follow-up questions** — text-only by default (~0.9 s first token); optional
  "include image" reuses the JPEG already in RAM.
- **Privacy by design** — API keys encrypted with Android Keystore AES/GCM;
  captures live and die in RAM (`fill(0)` + `recycle()`); `allowBackup=false`.
- **Two AI providers** — Gemini and Claude, SSE streaming over a warm HTTP/2
  OkHttp pool, monotonic `requestId` race protection.

## Tech stack

| Layer | Choice |
|---|---|
| Language | Kotlin, single `app` module |
| UI | Jetpack Compose (settings, answer card) + classic `View`/`Canvas` overlays (dim, selection, button) |
| Screen capture | `AccessibilityService.takeScreenshot()` + `TYPE_WINDOW_STATE_CHANGED` foreground tracking |
| Toggle | `TileService` Quick Settings tile |
| OCR | ML Kit Text Recognition (bundled, Latin) |
| Networking | OkHttp 4.12 (HTTP/2 keep-alive pool) + hand-rolled SSE parsing |
| TTS | Android `TextToSpeech`, Gemini `generateContent` AUDIO, Edge neural TTS (WebSocket + SSML) |
| Storage | Jetpack DataStore (prefs) + Android Keystore (API keys) |
| Min / Target SDK | 31 (Android 12) / 35, `arm64-v8a` only |

## Project structure

```text
app/src/main/java/com/kalemleciz/
├── service/
│   ├── StudyAccessibilityService.kt   # takeScreenshot, foreground package tracking
│   ├── FloatingControlTileService.kt  # Quick Settings tile
│   └── OverlayController.kt           # orchestrates button, selection, card, requests, TTS
├── capture/
│   ├── RamCapturePipeline.kt          # crop → resize → JPEG → wipe (RAM only)
│   ├── OnDeviceOcrEngine.kt           # ML Kit wrapper + heuristic quality gate
│   └── CoordinateMapper.kt            # overlay coords → bitmap coords
├── overlay/
│   ├── FloatingAskButton.kt           # draggable edge-snapping button + subject badge
│   ├── DimSelectionOverlay.kt         # live-dimmed rectangle selection (S Pen aware)
│   ├── AnswerFloatingCard.kt          # Compose card: lines, follow-up drawer, telemetry
│   ├── OverlayLifecycleOwner.kt       # LifecycleOwner trio for WindowManager views
│   └── OverlayViewTreeAttacher.java   # ViewTree* attach (Java: Kotlin marks them internal)
├── ai/
│   ├── AiProvider.kt                  # provider-agnostic streaming contract
│   ├── GeminiProvider.kt / ClaudeProvider.kt   # SSE adapters
│   ├── PromptRegistry.kt              # CORE + per-module prompts + follow-up prompt
│   └── SubjectModule.kt               # module enum + OCR/JPEG parameters
├── tts/
│   ├── TtsEngine.kt                   # engine abstraction
│   ├── WarmTtsEngine.kt               # on-device TTS, line queue, pause/resume
│   ├── GeminiTtsEngine.kt             # cloud TTS, parallel synth + ordered playback
│   ├── EdgeTtsEngine.kt + EdgeDrm.kt  # Edge neural TTS + Sec-MS-GEC v2 token
│   ├── LineSequencer.kt               # ordered playback despite out-of-order synthesis
│   ├── SymbolNormalizer.kt            # screen Unicode → spoken Turkish
│   └── TtsLineFilter.kt               # which lines are read aloud
└── settings/
    ├── AppPreferences.kt              # DataStore snapshot/settings
    ├── SecureKeyStore.kt              # Keystore AES/GCM API key storage
    └── SettingsActivity.kt            # permissions guide, provider/model, TTS engine

app/src/test/                          # JUnit: EdgeDrm vectors, LineSequencer, filters
reference/                             # edge-tts Python reference + DRM test vectors
```

## Requirements & permissions

- Android 12+ (API 31), arm64 device (developed on Galaxy Tab S9 + S Pen).
- **Accessibility service** — required for `takeScreenshot()` capture.
- **Display over other apps** — required for overlays.
- **Battery optimization exemption** — recommended for stable background service.
- No storage/media permissions are requested by design.

## Build

```bash
export ANDROID_HOME="$LOCALAPPDATA/Android/Sdk"   # Windows; adjust for your SDK path
./gradlew :app:assembleDebug        # APK: app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
./gradlew :app:testDebugUnitTest    # unit tests (incl. EdgeDrm token vectors)
```

## Configuration

- **AI providers**: enter a Gemini or Claude API key in the app's Settings screen,
  or pre-seed via `secrets.properties` (git-ignored, never committed):
  ```properties
  geminiApiKey=...
  claudeApiKey=...
  ```
- **TTS engine**: Settings → choose Device / Gemini / Edge. Edge requires no key;
  if the unofficial endpoint fails or rate-limits, the engine falls back to device
  voice automatically (60 s cooldown).

## Notes & caveats

- **Unofficial Edge TTS**: `EdgeDrm.kt` is a Kotlin port of the `edge-tts`
  package's Sec-MS-GEC v2 token algorithm. Microsoft may change the protocol and
  break it; unit tests against `reference/test_vectors.txt` catch drift early.
  Use at your own discretion.
- **Turkish-first product**: prompts instruct the model to answer in Turkish and
  the TTS pipeline normalizes symbols to spoken Turkish. Adapting to other
  languages means reworking `PromptRegistry`, `SymbolNormalizer`, `TtsLineFilter`
  and the subject modules.
- `OverlayViewTreeAttacher` is Java on purpose: the `ViewTree*` classes are
  `internal` in Kotlin metadata (compiler blocks access) but public at bytecode
  level, so Java can attach them.
