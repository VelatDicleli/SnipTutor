<div align="center">

# ✏️ SnipTutor <sub>(Kalemle Çiz)</sub>

**Draw with a pen. Let the teacher explain.**

An Android overlay tutor that lives **on top of your study app** — select any question
with your S Pen and get a streamed, line-by-line, read-aloud explanation in a
floating card. The screen is never frozen. Captures and answers stay in RAM in the app.

- **Voice follow-up** (`Sesli sor`) pauses narration and opens Android speech recognition. The recognizer may use the network. Recognized text is sent as a follow-up to the selected AI provider; cancel to resume.
- **On-screen teaching marks** (`Sorunun üzerinde işaretle`) shows temporary marks on the original selection, timed to voice playback when enabled. Marks do not track scrolling or edit the underlying document.
- **Student memory** (`Öğrenci hafızası`) is off by default. Enable it in settings and choose **Struggled** (`Zorlandım`) on a card to count a topic locally. Only ranked topic names are added to AI prompts. Disabling stops use; settings can remove individual topics or clear the list.

![Platform](https://img.shields.io/badge/Android-12%2B-3DDC84?logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Kotlin-100%25-7F52FF?logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/Jetpack%20Compose-2024.12-4285F4)
![Min%20SDK](https://img.shields.io/badge/minSdk-31-blue)
![Target%20SDK](https://img.shields.io/badge/targetSdk-35-blue)
![ABI](https://img.shields.io/badge/ABI-arm64--v8a-green)
![Tests](https://img.shields.io/badge/tests-JUnit%204-orange)

</div>

---

## 🎯 What it does

While you work in **Samsung Notes** (or any PDF / question app), a floating
**Sor** button stays at the screen edge. Tap it, drag a rectangle over the
question with your S Pen — and the moment the pen lifts, the answer starts
streaming into a draggable card **on the opposite side of your selection**,
read aloud in Turkish line by line.

```
┌──────────────────────────────────────────────────────────────┐
│  Samsung Notes / PDF / any app            ┌───────────────┐  │
│                                            │   ┌───┐       │  │
│   question text  ┌──────────┐              │   │Sor│  M    │  │
│   with options   │ selection│  S Pen drag  │   └───┘       │  │
│                  └──────────┘ ──────────►  │               │  │
│                                            └───────────────┘  │
└──────────────────────────────────────────────────────────────┘
              │ pen lifts (0 ms wait)
              ▼
   RAM crop → OCR/JPEG → AI (Gemini/Claude) → streaming card + TTS 🔊
```

## ⚡ The 5-second flow

| # | Step | What happens under the hood |
|---|------|------------------------------|
| 1 | **Tap `Sor` button** | Edge-snapping floating button + subject badge (`M İ F S O`). TTS engine & HTTP/2 pool pre-warm in background. |
| 2 | **Select** | Live screen dims ~40% — **no frozen screenshot, ever**. S Pen priority, finger support, palm rejection. |
| 3 | **Pen lifts** | `takeScreenshot()` → `HardwareBuffer` → software copy → crop → **full-screen bitmap recycled instantly**. |
| 4 | **AI streams** | Hybrid OCR (ML Kit) or JPEG sent over warm HTTP/2; answer lines flow into the card as they arrive. |
| 5 | **Listen & learn** | Each finished line → `SymbolNormalizer` → TTS queue. Tap a line → *"Explain this step"*. Copy all → paste into Notes. |

## 🧠 Architecture at a glance

```mermaid
flowchart LR
    subgraph Device["📱 Android device"]
        A11y["StudyAccessibilityService<br/><i>takeScreenshot + foreground tracking</i>"]
        Tile["FloatingControlTileService<br/><i>Quick Settings toggle</i>"]
        Ctrl["OverlayController<br/><i>orchestrator · state machine · RAM wipe</i>"]

        subgraph Capture["capture/"]
            Pipe["RamCapturePipeline<br/>crop → resize → JPEG → wipe"]
            OCR["OnDeviceOcrEngine<br/>ML Kit + heuristic quality gate"]
            Map["CoordinateMapper"]
        end

        subgraph Overlay["overlay/"]
            Btn["FloatingAskButton"]
            Dim["DimSelectionOverlay"]
            Card["AnswerFloatingCard<br/>(Compose)"]
        end

        subgraph AI["ai/"]
            Prov["AiProvider<br/>SSE streaming contract"]
            Gem["GeminiProvider"]
            Cla["ClaudeProvider"]
            Prompts["PromptRegistry<br/>CORE + module prompts"]
        end

        subgraph TTS["tts/"]
            Warm["WarmTtsEngine<br/>on-device"]
            GTTS["GeminiTtsEngine<br/>cloud PCM"]
            Edge["EdgeTtsEngine + EdgeDrm<br/>neural, keyless"]
            Seq["LineSequencer<br/>ordered playback"]
        end
    end

    Cloud["☁️ Gemini / Claude API"]
    EdgeAPI["☁️ Edge neural TTS"]

    Tile --> Ctrl
    A11y --> Ctrl
    Ctrl --> Btn & Dim & Card
    Dim --> Pipe & OCR & Map
    Ctrl --> Prov
    Prov --> Gem & Cla
    Gem & Cla --> Cloud
    Prompts -.-> Prov
    Card --> TTS
    Warm & GTTS & Edge --> Seq
    Edge --> EdgeAPI
    GTTS --> Cloud
```

## ✨ Feature matrix

| Feature | Detail |
|---|---|
| 🚀 **Zero-latency** | Pen-up → first answer line target **~0.7–1.5 s** (p90 ≤ 2.2 s). Follow-up questions ≤ 0.9 s first token (text-only). |
| 🔒 **RAM-only captures** | No `MediaProjection` prompt or storage permission. Preferences and optional topic counts use DataStore. API keys in Android Keystore AES/GCM. |
| 📚 **Subject modules** | `M` Math · `İ` English/YDS · `F` Science · `S` Verbal · `O` Auto — badge tap cycles; each module tunes prompt + capture pipeline. |
| 🧩 **Hybrid OCR ↔ vision** | ML Kit OCR for text modules (fast), RAM JPEG q75–80 ≤1024 px for formulas/figures/handwriting. Heuristic fallback when OCR output looks bad. |
| 🗂️ **Hold Context** | Capture a passage *without* sending it — attached as context to your next question. |
| 🗣️ **Three TTS engines** | On-device (instant) · Gemini cloud (natural) · Edge neural (keyless, unofficial). Auto-fallback to device voice on failure. |
| 💬 **Follow-ups** | Tap any answer line → *"Explain this step"*, or quick chips: *simpler, another way, why not this option, similar example*. Optional "include image" reuses RAM JPEG. |
| 🧹 **Clean output** | Plain Unicode text — no LaTeX, no markdown tables — sized for direct paste into Samsung Notes. |

## 🛠️ Tech stack

| Layer | Choice | Why |
|---|---|---|
| Language | **Kotlin** (single `app` module) | zero bridge, lowest latency/RAM |
| Overlay UI | Classic `View`/`Canvas` + **Jetpack Compose** | 120 Hz S Pen smoothness where it matters |
| Capture | `AccessibilityService.takeScreenshot()` | permission-free, instant |
| Toggle | `TileService` Quick Settings tile | one tap from the shade |
| OCR | ML Kit Text Recognition (bundled) | offline, 50–150 ms |
| Networking | OkHttp 4.12 + SSE | warm HTTP/2 pool, `Call.cancel()` |
| TTS | `TextToSpeech` · Gemini AUDIO · Edge WSS+SSML | abstraction via `TtsEngine` |
| Storage | DataStore + Keystore | prefs + encrypted keys, no DB |

## 📁 Project structure

```text
app/src/main/java/com/kalemleciz/
├── service/    StudyAccessibilityService · FloatingControlTileService · OverlayController · VoiceQuestionActivity
├── capture/    RamCapturePipeline · OnDeviceOcrEngine · CoordinateMapper
├── overlay/    FloatingAskButton · DimSelectionOverlay · AnswerFloatingCard · TeachingOverlay
│               OverlayLifecycleOwner · OverlayViewTreeAttacher.java
├── ai/         AiProvider · AnswerStream · GeminiProvider · ClaudeProvider
│               PromptRegistry · SubjectModule · StudyTopic · TeachingMark
├── tts/        TtsEngine · WarmTtsEngine · GeminiTtsEngine · EdgeTtsEngine · EdgeDrm
│               LineSequencer · SymbolNormalizer · TtsLineFilter
└── settings/   AppPreferences · SecureKeyStore · SettingsActivity

app/src/test/   JUnit — EdgeDrm token vectors, LineSequencer, TTS filters, streaming, marks & security
reference/      edge-tts Python reference + DRM test vectors
```

## 🔧 Build & run

```bash
# set ANDROID_HOME to your Android SDK path first, e.g.:
#   export ANDROID_HOME="$LOCALAPPDATA/Android/Sdk"   (Windows)
./gradlew :app:assembleDebug                  # app-arm64-v8a-debug.apk
./gradlew :app:testDebugUnitTest              # unit tests (incl. EdgeDrm vectors)
```

**Requirements:** Android 12+ (API 31), arm64. Grant **Accessibility Service**,
**Display over other apps**, and (recommended) **battery-optimization exemption**
— all guided inside the app's Settings screen.

## 🔑 Configuration

| Setting | Where |
|---|---|
| Gemini / Claude API key | In-app Settings, or `secrets.properties` (git-ignored): `geminiApiKey=…` `claudeApiKey=…` |
| AI provider & models | In-app Settings (defaults: `gemini-3.1-flash-lite` / `gemini-3.1-pro-preview`) |
| TTS engine | In-app Settings: **Device** · **Gemini** · **Edge** (keyless) |
| App filter | Show everywhere, or only selected apps (default: Samsung Notes) |

## ⚠️ Honest caveats

- **Edge TTS is unofficial** — `EdgeDrm.kt` ports the `edge-tts` Sec-MS-GEC v2
  token algorithm. Microsoft can change the protocol anytime; unit tests against
  `reference/test_vectors.txt` catch drift. Device-voice fallback keeps the app usable.
- **Turkish-first product** — prompts, UI strings and TTS normalization target
  Turkish (ALES/KPSS/YDS-style exams). Other languages need rework of
  `PromptRegistry`, `SymbolNormalizer`, `TtsLineFilter` and subject modules.
- `OverlayViewTreeAttacher` is Java **on purpose**: `ViewTree*` classes are
  `internal` in Kotlin metadata but public at bytecode level.
- Personal, single-user project — built for one Galaxy Tab S9 + S Pen workflow.

---

<div align="center">
<sub>Built with Kotlin · Jetpack Compose · OkHttp · ML Kit · Android Keystore</sub>
</div>
