<div align="center">

<img src="docs/media/hero_banner.svg" alt="SnipTutor — Kalemle Çiz" width="100%" />

<br/>

[![Watch Demo Video](https://img.shields.io/badge/%E2%96%B6%20Watch%20Full%20Demo%20(1%3A23%20with%20Audio)-FFC857?style=for-the-badge&logoColor=241A04&labelColor=FFC857&color=241A04)](soru_cozum_videosu/soru_cozumleri.mp4)

![Platform](https://img.shields.io/badge/Android-12%2B%20(API%2031--35)-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-100%25-7F52FF?logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/UI-Compose%20%2B%20Native%20Canvas-4285F4?logo=jetpackcompose&logoColor=white)
![AI](https://img.shields.io/badge/AI-Gemini%20%7C%20Claude%20SSE-FFC857)
![Privacy](https://img.shields.io/badge/Captures-100%25%20RAM--Only-9CE6A7)
![Tests](https://img.shields.io/badge/Tests-JUnit%204-4FC3F7)

**[Live Demo](#-live-demo--showcase)** · **[Why SnipTutor?](#-why-sniptutor-exists)** · **[How It Teaches](#-how-it-teaches-differently)** · **[6 Solve Modes](#-the-6-solve-modes)** · **[Architecture](#-system-architecture)** · **[Privacy & Security](#-privacy--security-by-design)** · **[Setup & Build](#-build--quick-setup)**

</div>

---

## 🎬 Live Demo & Showcase

**SnipTutor** (*Kalemle Çiz*) is a native Android overlay tutor built for **Galaxy Tab + S Pen** study sessions. While working inside **Samsung Notes**, a PDF textbook, or a browser exam sheet, tap the edge-docked **`Sor`** button and drag a rectangle over any question. The moment your pen lifts, a floating card streams a structured solution **on the opposite side of your selection**, explains the intuition aloud in natural Turkish, and highlights key parts **directly on top of your live page**—without ever freezing the screen or saving a screenshot.

<div align="center">

<a href="soru_cozum_videosu/soru_cozumleri.mp4">
  <img src="docs/media/demo_hero.gif" alt="SnipTutor S Pen selection and live streaming demo — click for full video with audio" width="440" />
</a>

<p>
  <sub>👆 <b>Auto-playing preview</b> — <a href="soru_cozum_videosu/soru_cozumleri.mp4"><b>Click here to open the full 1:23 HD showcase video with Turkish teacher narration (MP4)</b></a></sub>
</p>

</div>

### Multi-Subject & Multi-Language Walkthrough Clips

Every capture below comes directly from a real tablet session. Click any card to watch its standalone clip with audio:

| 🧮 Quantitative (`S`) | 📖 Verbal Paragraph (`P`) | 🈶 Chinese Reading (`D`) | 🌐 Exam English / YDS (`D`) |
|:---:|:---:|:---:|:---:|
| [<img src="docs/media/shot_math.jpg" width="210" alt="Quantitative Ridge Regression solve" />](soru_cozum_videosu/ham_klipler/kc_math.mp4) | [<img src="docs/media/shot_tr.jpg" width="210" alt="Turkish paragraph analysis" />](soru_cozum_videosu/ham_klipler/kc_tr.mp4) | [<img src="docs/media/shot_zh.jpg" width="210" alt="Chinese reading comprehension" />](soru_cozum_videosu/ham_klipler/kc_zh.mp4) | [<img src="docs/media/shot_en.jpg" width="210" alt="English YDS reading comprehension" />](soru_cozum_videosu/ham_klipler/kc_en.mp4) |
| **Matrix & Calculus**<br/><sub>Scratchpad math + live formula highlight + shortcut & trap</sub><br/>[▶ `kc_math.mp4`](soru_cozum_videosu/ham_klipler/kc_math.mp4) | **Paragraph Inference**<br/><sub>Exact text quote (`Kanıt`) → inference → distractor check</sub><br/>[▶ `kc_tr.mp4`](soru_cozum_videosu/ham_klipler/kc_tr.mp4) | **Foreign Script**<br/><sub>Turkish explanation + option breakdown + 3 extracted vocab items</sub><br/>[▶ `kc_zh.mp4`](soru_cozum_videosu/ham_klipler/kc_zh.mp4) | **YDS / YDT Reading**<br/><sub>Live spoken line tracking + on-page answer highlight</sub><br/>[▶ `kc_en.mp4`](soru_cozum_videosu/ham_klipler/kc_en.mp4) |

<details>
<summary><b>🇹🇷 Türkçe Özet — Bu Proje Neden Var ve Hangi Eksikliği Çözüyor? (Tıkla Aç)</b></summary>
<br/>

Tablette **Samsung Notes** veya PDF üzerinde S Pen ile soru çözerken takıldığın bir soruyu yapay zekâya sormak normalde **25–40 saniyelik odak bozan bir angaryadır**: *ekran görüntüsü al → kırp → galeriye kaydet → uygulamadan çık → ChatGPT/Gemini'yi aç → görseli yükle → uzun LaTeX cevabı oku → geri dön → galeride biriken soru çöplerini sil.*

**Kalemle Çiz (SnipTutor)**, mevcut hiçbir uygulamanın tek başına çözemediği şu boşlukları kapatmak için geliştirildi:
- **Samsung Notes'un eksiği:** Üçüncü parti eklenti desteği yoktur; kendi AI araçları yalnız metin özetler, soru çözemez ve senin soru üstüne yazdığın el yazısı işlem hatasını veya yanlış şık işaretini değerlendiremez.
- **Google Circle to Search'ün eksiği:** Ekranı dondurur (alttaki kağıda yazmaya devam edemezsin), serbest daire çizimi iki sütunlu testlerde yan sütuna taşar, sesli öğretmen anlatımı veya önceki sayfadaki paragrafı hafızada tutma (**Bağlam Tut**) özelliği yoktur.
- **ChatGPT / Claude / Gemini uygulamalarının eksiği:** Çalıştığın kağıdın üstünde yüzen katman olarak çalışmazlar; LaTeX (`\frac{}`) çıktıları Samsung Notes'a bozuk yapışır ve denklemleri robot gibi sembol sembol okurlar.
- **Photomath / Gauth tarzı uygulamaların eksiği:** Yalnız tek tip işlem sonucu verirler; anlamadığın tek bir ara satıra dokunup **"Bu adımı aç"** diyemezsin, **Sesli sor** ile araya girip soru soramazsın.

**Kalemle Çiz'de ne farklı?**
1. **Sıfır ekran dondurma & %100 RAM içi yakalama:** Galeriye veya diske hiçbir görüntü yazılmaz; işlenen kare anında sıfırlanır (`wipe()`). Kartı `—` ile hap boyutuna küçültüp Notes'ta yazmaya devam edebilirsin.
2. **Tahta yazısı ile hoca sesinin ayrılması:** Kartta kısa karalama adımları yazarken hoca arkada `Ses:` kanalıyla işlemin mantığını ve tuzağını doğal sohbet diliyle anlatır.
3. **Sesle senkronize canlı işaretleme:** Hoca hangi adımı anlatıyorsa tam o anda alttaki sorunun üstünde geçici fosforlu kalem vurgusu (`@highlight`), elips (`@oval`) veya yardımcı çizgi (`@line`) belirir.
4. **Tam kontrol:** 6 uzman çözüm modu (`Genel`, `Sayısal`, `Dil`, `Fen`, `Paragraf`, `Şekil`), satır bazlı adım açma, sesli takip sorusu, `Derin çöz` ve veri saklamayan yerel `Öğrenci hafızası` (`Zorlandım`).

</details>

---

## 💡 Why SnipTutor Exists

Asking AI about a single exam question on a tablet shouldn't force you out of your notebook or leave hundreds of cropped screenshots in your gallery.

<div align="center">
  <img src="docs/media/workflow_comparison.svg" alt="Without SnipTutor vs With SnipTutor workflow comparison" width="100%" />
</div>

### How It Compares to Existing Tools

| Capability | ChatGPT / Gemini / Claude Apps | Google Circle to Search | Samsung Notes Built-in AI | Photomath / Gauth | **SnipTutor (Kalemle Çiz)** |
|---|:---:|:---:|:---:|:---:|:---:|
| **Stays on top of your live study app** | ❌ App switch | ⚠️ Freezes screen | ✅ Inside Notes only | ❌ Camera / upload | **✅ Live non-blocking overlay** |
| **Zero gallery clutter (100% RAM-only)** | ❌ Saves / uploads files | ✅ Transient | ✅ | ❌ | **✅ Cropped & zero-wiped in RAM** |
| **Two-column exam precision** | Manual crop | ❌ Lasso bleeds across columns | N/A | Manual crop box | **✅ Instant diagonal S Pen box** |
| **Separate visual steps vs. spoken intuition** | ❌ Reads raw symbols aloud | ❌ Web search results | ❌ | ❌ | **✅ Concise board + conversational voice** |
| **Synchronized live marks on the question** | ❌ | ❌ | ❌ | ❌ | **✅ Timed `@highlight` / `@oval` / `@line`** |
| **Checks your handwriting & circled option** | ⚠️ Manual prompting | ❌ | ❌ | ❌ | **✅ Built into core tutor prompt** |
| **Tap any single step → *"Explain this step"*** | ❌ | ❌ | ❌ | ⚠️ Limited | **✅ 1-tap per line + voice follow-up** |
| **Multi-page passage memory (*Hold Context*)** | Manual copy-paste | ❌ | ❌ | ❌ | **✅ 1-tap OCR context buffer** |
| **Pastes cleanly into Samsung Notes** | ❌ Broken LaTeX / Markdown | ❌ | ✅ | ❌ | **✅ Pure Unicode (`× ÷ ² √ π →`)** |

---

## 🧠 How It Teaches Differently

### 1. Dual-Channel Pedagogy: *Scratchpad on Screen, Teacher in Your Ear*
Most AI tools either dump a wall of prose onto a tiny screen or read raw equations aloud (`"left parenthesis x cubed slash three..."`).
In **Quantitative (`S`)** and **General (`G`)** modes, SnipTutor splits the model's stream into two synchronized channels (`PromptRegistry.SES_KANALI` + `TtsLineFilter`):
- **Board lines** stay ultra-compact like a student's scratchpad (`Kilit`, `1. işlem`, `Cevap`, `Kısa yol`, `Tuzak`)—scannable at a glance with color-coded tags.
- **Voice lines (`Ses:`)** are hidden from the card while audio is on and spoken aloud in natural conversational Turkish (*"Notice how ln 1 becomes zero here, leaving 1/9..."*). If you mute audio, voice lines gracefully appear as italic subtitles.

### 2. Voice-Timed Live Page Annotations (`TeachingOverlay`)
Before emitting an explanation step, the tutor can attach normalized geometry commands (`@highlight`, `@oval`, `@line` on `0..1000` coordinates for images, or `@word` mapped to ML Kit OCR bounding boxes).
- Commands are stripped out of the text stream in `AnswerCardState`—they never pollute speech or clipboard copies.
- At the exact millisecond `tts.onPlaybackStart` fires for that line, a non-touchable `TYPE_ACCESSIBILITY_OVERLAY` draws a soft rounded highlighter stroke or coral ink mark **directly over your live question** for 3.3 seconds, leaving S Pen input in the underlying app untouched.

### 3. Handwriting & Distractor Awareness
If your selection includes your own handwritten attempt or a circled multiple-choice option, SnipTutor treats it as your work: it solves the original problem and explicitly tells you whether your mark is right or which trap caught you (`İşaretin:` / `Tuzak:` / `Çeldirici:`).

### 4. Zero-Friction Follow-Ups & Minimize-to-Pill
- **Tap any line → `Bu adımı aç` (*Expand step*):** Sends just that step + prior context for a simpler explanation in ≤ 0.9s without re-uploading the image.
- **`Sesli sor` (*Ask by voice*):** Pauses TTS narration, opens Android's Turkish speech recognizer (`VoiceQuestionActivity`), and sends your spoken question as a follow-up (or resumes narration if canceled).
- **`Bağlam Tut` (*Hold Context*):** Reading passage on page 1, question on page 2? Toggle *Hold Context* on the selection dock to OCR and pin the passage in RAM, then frame the question right after.
- **`Derin çöz` (*Deep Solve*) & `Mod ▾`:** Escalate tough problems from the fast model (`gemini-3.1-flash-lite` / `claude-haiku-4-5`) to the reasoning model (`gemini-3.1-pro-preview` / `claude-sonnet-4-5`) or re-solve in another mode using the in-RAM JPEG.
- **Minimize (`—`):** Collapse the card into a compact draggable pill while writing out the solution yourself in Samsung Notes—without wiping the session or losing audio controls.

### 5. Privacy-First Student Memory (`Öğrenci Hafızası`)
Disabled by default. When enabled in Settings, tapping **`Zorlandım`** (*Struggled*) on a card lets you tag a topic (`Kesirler`, `Geometri`, `Bağlaçlar`, `Paragraf ve çıkarım`, etc.). Only local integer counters per topic are stored in `DataStore`—**never** questions, images, or voice transcripts. Future prompts receive your top-ranked topics so the tutor proactively includes a quick verification trick when relevant.

---

## 📚 The 6 Solve Modes

Tap the badge on the floating **`Sor`** button—or use the bottom dock on the selection overlay—to pick any mode in **one tap**:

| Badge | Mode | Pipeline | Voice Policy | Structured Output Template |
|:---:|---|---|---|---|
| **`G`** | **Genel** *(General)* | Vision JPEG (`≤1024px`, q78, color) | Dual-channel (`Ses:`) | `Soru` → `İpucu` → `Çözüm` → `Cevap` |
| **`S`** | **Sayısal · İşlem** *(Quantitative)* | Vision JPEG (`≤1024px`, q80, grayscale*) | Dual-channel (`Ses:`) | `Konu` → `Verilenler → istenen` → `Kilit` → `1..n işlem` → `Cevap` → `Kısa yol` → `Eleme` → `Tuzak` |
| **`D`** | **Yabancı Dil** *(Language / YDS)* | Hybrid ML Kit OCR → JPEG fallback | Selective (`A)..E)` & `Kelime:` silent) | `Soru` → `Cevap` → `İşaretin` → `İpucu` → `Anlam` → `Çeldirici` → `A)..E) analysis` → `Kelime (×3)` |
| **`F`** | **Fen · Kavram** *(Science)* | Vision JPEG (`≤1024px`, q80, color) | Direct line narration | `Soru` → `Kavram` → `Uygulama` → `Cevap` |
| **`P`** | **Sözel · Paragraf** *(Verbal)* | Hybrid ML Kit OCR → JPEG fallback | Direct line narration | `Soru` → `Kanıt` *(quote)* → `Çıkarım` → `Cevap` → `Çeldirici` |
| **`Ş`** | **Şekil · Grafik** *(Figures & Charts)* | Hi-Res Color JPEG (`≤1280px`, q85, color) | Direct line narration | `Soru` → `Okuma` *(labels/units)* → `İlişki` → `Cevap` *(no unlabelled angle/length guessing)* |

<sub>*Grayscale compression saves bandwidth on printed math/text; enable <b>Keep colored handwriting marks</b> in Settings to preserve colored pen annotations across all modes. Even in OCR modes, a parallel in-RAM JPEG is retained so <i>Deep Solve</i> and <i>Include image</i> work instantly.</sub>

---

## 🏗️ System Architecture

```mermaid
flowchart TB
    subgraph Android["📱 Android Tablet (arm64 · API 31–35)"]
        Tile["FloatingControlTileService<br/><i>Quick Settings 1-tap toggle</i>"]
        A11y["StudyAccessibilityService<br/><i>takeScreenshot() · app filter · rotation</i>"]
        VoiceAct["VoiceQuestionActivity<br/><i>Turkish speech-to-text follow-up</i>"]
        Ctrl["OverlayController<br/><i>State machine · focus guard · RAM session wipe</i>"]

        subgraph Overlays["overlay/ (120 Hz S Pen + Compose)"]
            AskBtn["FloatingAskButton<br/><i>Edge-snapping squircle + 6-mode popup</i>"]
            Dim["DimSelectionOverlay<br/><i>Live dim · palm rejection · bottom dock</i>"]
            Card["AnswerFloatingCard<br/><i>Compose UI · tags · pill minimize</i>"]
            Marks["TeachingOverlay<br/><i>Non-touchable @highlight / @oval / @line</i>"]
        end

        subgraph Capture["capture/ (Zero Disk I/O)"]
            Crop["RamCapturePipeline<br/><i>HardwareBuffer → crop → JPEG → zero-wipe</i>"]
            OCR["OnDeviceOcrEngine<br/><i>Bundled ML Kit + 4-rule quality gate + word boxes</i>"]
        end

        subgraph AI["ai/ (Warm HTTP/2 SSE)"]
            Prompt["PromptRegistry<br/><i>CORE + 6 templates + SES_KANALI + marks + topics</i>"]
            Stream["AnswerStream + TokenDeadline<br/><i>Gemini & Claude SSE parser · stall timeout</i>"]
        end

        subgraph Audio["tts/ (Ordered RAM Playback)"]
            Norm["SymbolNormalizer + TtsLineFilter"]
            Seq["LineSequencer<br/><i>Epoch-safe ordered synthesis queue</i>"]
            Engines["EdgeTtsEngine (EdgeDrm v2) · GeminiTtsEngine · WarmTtsEngine"]
        end

        subgraph Store["settings/"]
            Prefs["AppPreferences (DataStore)<br/><i>Mode · app filter · topic counts</i>"]
            Keys["SecureKeyStore<br/><i>Android Keystore AES-GCM</i>"]
        end
    end

    LLM["☁️ Gemini / Anthropic API"]
    EdgeCloud["☁️ Edge Neural Read-Aloud WSS"]

    Tile --> Ctrl
    A11y --> Ctrl
    VoiceAct --> Ctrl
    Ctrl --> AskBtn & Dim & Card & Marks
    Dim --> Crop & OCR
    Ctrl --> Prompt --> Stream --> LLM
    Card --> Norm --> Seq --> Engines
    Engines --> EdgeCloud
    Engines -.->|optional cloud TTS| LLM
    Prefs & Keys --> Ctrl
```

### The 5-Stage Sub-Second Pipeline

1. **Pre-Warm (`IDLE_BUTTON`):** Toggling the Quick Settings tile shows the edge-snapping `Sor` button and pre-warms the selected TTS engine plus OkHttp's shared HTTP/2 connection pool.
2. **Live Frame Selection (`SELECTING`):** Screen dims lightly with **zero frozen screenshot**. S Pen input takes priority over finger touches; contacts wider than `30dp` are rejected as palm rests.
3. **Zero-Leak Capture (`CAPTURING`):** On pen-up, all app overlays hide (`INVISIBLE`), `Choreographer` waits two vsync frames so no UI leaks into the capture, `AccessibilityService.takeScreenshot()` grabs a `HardwareBuffer`, crops in RAM, and recycles the full-screen buffer immediately.
4. **Hybrid Routing & Token Deadlines (`STREAMING`):** Text-heavy modes (`D`, `P`) run bundled offline ML Kit OCR (`50–150 ms`) with a 4-heuristic quality gate (falling back to JPEG on formulas/columns). `AnswerStream` enforces strict first-token (`6s` fast / `20s` deep) and inter-token (`10s`) deadlines.
5. **Ordered Neural Speech (`TTS`):** Completed lines pass through `TtsLineFilter` and `SymbolNormalizer` (`×` → *çarpı*, `√` → *karekök*, `B)` → *B şıkkı*) into `LineSequencer`, which prefetches audio in parallel while guaranteeing strict line-by-line playback from RAM (`MediaDataSource` / `AudioTrack`) with automatic fallback to on-device `TextToSpeech`.

---

## 🔒 Privacy & Security by Design

- **Zero image persistence:** Captures, crops, JPEG buffers, and synthesized MP3/PCM audio buffers live strictly in RAM. Transient `ByteArray` payloads are explicitly zero-filled (`fill(0)`) right after request serialization and when a card closes.
- **Hardware-backed key storage:** API keys are encrypted via Android Keystore (`AES/GCM/NoPadding`) inside `SecureKeyStore` and sent exclusively via `x-goog-api-key` / `x-api-key` HTTP headers (never in URL query strings).
- **Anti-tapjacking & screen-capture protection:** `SettingsActivity` sets `filterTouchesWhenObscured = true`, enables `FLAG_SECURE` whenever an API key is revealed, and automatically re-masks keys in `onPause()`.
- **Non-intrusive window focus:** `AnswerFloatingCard` runs with `FLAG_NOT_FOCUSABLE` during reading/listening so back gestures and S Pen shortcuts keep working in Samsung Notes underneath, requesting input focus only while typing a follow-up question.
- **Bounded network streams & model validation:** Model IDs are validated against path injection before URL construction, and SSE/TTS responses enforce strict byte caps (`10–16 MB`) and token stall timers.

---

## 📁 Project Structure

```text
app/src/main/java/com/kalemleciz/
├── ai/          AiProvider · AnswerStream · GeminiProvider · ClaudeProvider
│                PromptRegistry · SubjectModule · StudyTopic · TeachingMark
├── capture/     RamCapturePipeline · OnDeviceOcrEngine · CoordinateMapper
├── overlay/     FloatingAskButton · DimSelectionOverlay · AnswerFloatingCard
│                TeachingOverlay · OverlayLifecycleOwner · OverlayViewTreeAttacher.java
├── service/     StudyAccessibilityService · FloatingControlTileService
│                OverlayController · VoiceQuestionActivity
├── settings/    SettingsActivity · AppPreferences · SecureKeyStore
├── tts/         TtsEngine · EdgeTtsEngine · EdgeDrm · GeminiTtsEngine · WarmTtsEngine
│                LineSequencer · SymbolNormalizer · TtsLineFilter
└── ui/          InkTheme (InkColors · InkShapes · custom Canvas InkIcon set)

app/src/test/    JUnit 4 suites — EdgeDrm test vectors, LineSequencer, TtsLineFilter,
                 SymbolNormalizer, AnswerStream, AnswerCardState, SolveMode & CoachTest
soru_cozum_videosu/
├── soru_cozumleri.mp4        Full 1:23 multi-subject tablet demo with audio
└── ham_klipler/              Standalone clips (kc_math, kc_tr, kc_zh, kc_en)
```

---

## 🛠️ Build & Quick Setup

### Requirements
- **Android 12+** (`minSdk 31`, `targetSdk 35`, `arm64-v8a`) — tuned for **Samsung Galaxy Tab S9 / S9 FE + S Pen**
- **JDK 17+** and Android SDK Platform 35

### Build & Test from Terminal
```bash
export ANDROID_HOME="$LOCALAPPDATA/Android/Sdk"   # Windows Git Bash (or ~/Library/Android/sdk on macOS)

./gradlew :app:testDebugUnitTest                  # Run all unit tests (EdgeDrm vectors, streaming, TTS, marks)
./gradlew :app:assembleDebug                      # Output: app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
./gradlew installDebug                            # Install directly onto a connected device via ADB
```

### 4-Step First Run on Your Tablet
1. Open **Kalemle Çiz** and grant the 3 guided setup items (**Accessibility Service**, **Appear on Top**, and **Unrestricted Battery**).
2. Enter your **Gemini** or **Claude** API key in the **Zeka** section (for local debug builds, you can also pre-seed `geminiApiKey=...` or `claudeApiKey=...` in a git-ignored `secrets.properties` file).
3. Choose where the button appears (**Show everywhere**, or pick study apps like *Samsung Notes*, *Chrome*, *Drive PDF*, *Flexcil*, *Xodo*, *Goodnotes*) and pick your **Voice Engine** (*Edge Natural Voice* works out of the box with no extra key).
4. Add the **Sor Butonu** tile to Android's **Quick Settings** panel (or tap *Sor butonunu test et* inside the app), tap **`Sor`**, and frame your first question with S Pen.

---

## ⚠️ Technical Notes & Caveats

- **Unofficial Edge TTS protocol:** `EdgeTtsEngine` + `EdgeDrm` implement Microsoft Edge's keyless Read-Aloud WebSocket protocol (`Sec-MS-GEC` v2 clock-rounded SHA-256 token, verified against `reference/test_vectors.txt`). If Microsoft changes the endpoint or the device is offline, playback automatically falls back to Android's on-device `TextToSpeech`.
- **Turkish-first instruction & speech pipeline:** UI strings, exam templates (`PromptRegistry`), speech normalization (`SymbolNormalizer`), and `TtsLineFilter` are purpose-built for Turkish explanations (even when solving English, Chinese, or symbolic math questions).
- **Why `OverlayViewTreeAttacher.java` is written in Java:** `androidx.lifecycle` 2.8.x marks `ViewTreeLifecycleOwner` / `ViewTreeViewModelStoreOwner` as `internal` in Kotlin metadata while keeping bytecode `public`; the tiny Java bridge attaches Compose's lifecycle owners cleanly inside a `WindowManager` service overlay.

---

<div align="center">
  <sub>Built with Kotlin · Jetpack Compose · Native Canvas · ML Kit · OkHttp SSE · Android Keystore</sub>
</div>
