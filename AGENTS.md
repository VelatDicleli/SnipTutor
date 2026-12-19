# Kalemle Çiz — Proje Notları

## Derleme
```bash
export ANDROID_HOME="$LOCALAPPDATA/Android/Sdk"
./gradlew :app:assembleDebug          # APK: app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
./gradlew installDebug                # cihaz bağlıysa kurar
adb shell am start -n com.kalemleciz.debug/com.kalemleciz.settings.SettingsActivity
adb logcat -s KalemleCiz
```

## Ortam notları (Windows)
- Android SDK: `%LOCALAPPDATA%/Android/Sdk` (compileSdk 35 yüklü)
- Gradle 8.9: `~/gradle-dist/gradle-8.9` — wrapper da mevcut (`./gradlew`)
- Java 20 yüklü; Gradle daemon JDK 17 bytecode üretir
- Bu makinede git-bash curl'i bozuk CA yolu kullanıyor (certifi/Python39); indirme işlerini PowerShell `-UseBasicParsing` script dosyalarıyla yap
- sdkmanager yalnızca .bat: PowerShell script dosyasından çağır

## Mimari notlar
- lifecycle 2.8.x ViewTree* sınıfları Kotlin'de internal: `OverlayViewTreeAttacher.java` üzerinden erişiliyor (Kotlin derleyicisi engeller, Java engellemez)
- ML Kit confidence döndürmez: OCR fallback sezgisel ölçütlerle (OnDeviceOcrEngine)
- OCR modüllerinde bile JPEG paralel üretilip RAM'de tutulur (Derin Çöz/Görseli de ekle için)
- Debug paket adı: com.kalemleciz.debug (applicationIdSuffix)
- TTS sessiz satir kurali: tts/TtsLineFilter.kt. "Soru:" her zaman, "Kelime:" ilk cozumde, "A)".."E)" satirlari yalniz Ingilizce modulunde okunmaz (ekranda kalir). MODULE_ENGLISH onekleri (Cevap/Isaretin/Ipucu/Anlam/Celdirici) bu kurala bagli; prompt onekini degistirirsen TtsLineFilterTest de guncelle.
- Edge TTS thread kurali: satir sirasi tts/LineSequencer.kt (stopAll -> reset ile sira ileri sarilir; LineSequencerTest). MediaPlayer yalniz oynatma thread inde olusturulur/release edilir; baska thread den release etme (eski hata: 120 sn kilit + kalici sessizlik).
- UI tasarım dili: Compose tarafında ortak "Ink + Highlighter" renkleri `ui/InkTheme.kt` içinde; cevap kartı ve ayarlar bu renkleri kullanır, native overlay sınıflarında aynı palet elle uygulanır

## Edge TTS DRM portu (YARIM KALDI - sonraki oturum)
- EdgeTtsEngine.kt yazildi ama 403 aliyor: Sec-MS-GEC token'i v2 formatinda ve obfuske hash gerektiriyor.
- Cozum: reference/edge_drm.py dosyasindaki algoritmayi Kotlin'e BIREBIR port et (64-bit arithmetic = Kotlin Long).
  Format: "<cs64 16hex>-<sha256 64hex>", ticks = (unix+11644473600) 300'e yuvarlanip x10^7, str = ticks+TOKEN ascii.
  Dikkat: sabitler STANDART sha256 degil (ornegin 14. round sabiti 0xC9DC06A7, normalde 0x9BDC06A7). Python'un e*0x100000001 hilesi Kotlin'de Long carpimi + ushr ile yapilir.
- Dogrulama: reference/test_vectors.txt — ayni timestamp icin Kotlin ayni tokeni uretmeli (unit test veya log).
- URL/query: wss url + &Sec-MS-GEC=<token>&Sec-MS-GEC-Version=2-143.0.3650.75 (2- on ekine dikkat!), headers: reference/edge_constants.py WSS_HEADERS.
- edge-tts pip paketi PC'de calisiyor (test edildi, mp3 uretiyor) — servis canli.

## Dogrulama / test
- Unit test: `./gradlew :app:testDebugUnitTest` — EdgeDrm token test vektorleri app/src/test altinda kalici (3 vektor, reference/test_vectors.txt ile ayni). EdgeDrm portuna dokunursan once bu testi calistir.
- EdgeDrm v2 portu TAMAMLANDI (17 Ara): test vektorleri Kotlin'de birebir eslesiyor, EdgeTtsEngine EdgeDrm.generate() kullaniyor.

## Ses kanali (Ekran / Hoca sesi ayrimi)
- SubjectModule.voiceChannel=true olan modullerde (MAT, OTO) prompt'a PromptRegistry.VOICE_CHANNEL eklenir: model hocanin soyleyecegi cumleleri "Ses:" (PromptRegistry.VOICE_PREFIX) onekli ayri satirlara yazar.
- Ses satirlari kartta gizlenir (ses kapaliyken italik altyazi olur); yalniz onlar okunur. Ekran satirlari okunmaz. Karar TtsLineFilter.isSpoken(..., voiceOnly) icinde.
- Model hic "Ses:" satiri uretmezse cevap bitince eski davranisla tum satirlar okunur (OverlayController.finishStreaming).
- Baska bir modulde acmak icin SubjectModule'de voiceChannel = true yeterli.
- git-bash'te rg yok; grep/sed kullan.
