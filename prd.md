

# PRD: Kalemle Çiz, Hocan Anlatsın
**Sürüm:** 3.1 Final (Uygulamaya Hazır Son Taslak)  
**Tarih:** 17 Aralık 2026  
**Hedef Cihaz:** Samsung Galaxy Tab S9 serisi (S Pen, One UI) — test amaçlı Android telefon desteğiyle  
**Dil & Altyapı:** Saf Kotlin (Native Android) · Tek `app` modülü  
**Geliştirme Ortamı:** Android Studio YOK — VS Code / Cursor + Komut Satırı (JDK + Android Command-line Tools) + Kablosuz/USB `adb` + `scrcpy`  
**Dağıtım:** Kişisel kullanım (Sideload Debug/Release APK — Play Store yayını yok)  
**Ana Hedef:** Google Circle to Search deneyimini tek işe odaklayarak daha hızlı sunan; **ekranı dondurmayan**, **ekran görüntüsü kaydetmeyen**, çözümü kendi yüzen penceresinde **satır satır kopyalanabilir, sesli ve takılınan yeri tek dokunuşla hocaya sorulabilir** kişisel çalışma yardımcısı.

---

## 1. Ürün Özeti ve Değişmez İlkeler

Öğrenci Samsung Notes (veya herhangi bir PDF/soru uygulaması) üzerinde çalışırken köşede duran **"Sor"** butonuna basar. Ekran dondurulmadan hafifçe kararır; öğrenci S Pen ile soruyu köşegenden sürükleyip dikdörtgen içine alır. Kalem kalktığı anda sıfır bekleme ile soru yapay zekaya gider; ekranın uygun kenarında açılan küçük, sürüklenebilir yüzen pencerede önce soru metni, ardından her çözüm adımı ve açıklama satır satır yazılır ve aynı anda Türkçe seslendirilir. Öğrenci anlamadığı bir adım olursa doğrudan o satıra dokunup **"Bu adımı aç"** diyebilir veya alttaki **"Anlamadığın yeri sor"** butonuyla hızlı çiplerden/yazarak ek açıklama alabilir. Sonucu tek tıkla temiz düz metin olarak kopyalayıp Samsung Notes'a yapıştırır.

### Değişmez İlkeler (İhlal Edilemez)
1. **Donmuş ekran yok:** Seçim sırasında veya sonrasında kullanıcıya dondurulmuş bir ekran görüntüsü gösterilmez; arka planda her zaman canlı uygulama görünür.
2. **Kaydedilen ekran görüntüsü yok:** Galeriye, dosya sistemine, önbelleğe veya veritabanına hiçbir görüntü dosyası yazılmaz. Yakalanan kare yalnızca bellekte (RAM) kırpılıp işlendikten sonra anında serbest bırakılır.
3. **Resim üstüne çizim yok:** Yapay zeka Samsung Notes sayfasına veya bir ekran görüntüsü üstüne çizim/not düşmez. Tüm çıktı, kopyalanabilir düz metin olarak kendi yüzen penceresinde üretilir.
4. **Tam buton kontrolü:** Köşedeki **"Sor"** butonunun ekranda görünmesi veya tamamen gizlenmesi %100 kullanıcının elindedir (Hızlı Ayarlar karesi + sürükleyip `X` ile kapatma + opsiyonel uygulama filtresi).
5. **Hız önceliklidir:** Kalem kalkışından ilk anlamlı satırın **ekranda görünmesine** kadar geçen süre **0,7 – 1,5 saniye** bandında tutulur. Seslendirme ancak ilk satır tamamen aktıktan sonra başlayabileceği için ilk ses hedefi ayrıdır: **p90 ≤ 2,2 saniye**. Metin bazlı takip sorularında (**Hocaya Sor**) ilk token süresi **≤ 0,9 saniye** bandında tutulur.

---

## 2. Sorun Tanımı ve Mimari Karar Kaydı

### Çözülen Sorun
Samsung Notes veya PDF kitapçığında takılınan/yanlış yapılan soruyu yapay zekaya sormak için ekran görüntüsü alma, kırpma, uygulama değiştirme, yükleme, açıklama okuma ve cevabı geri taşıma döngüsü çalışma akışını böler ve soru başına 15–40 saniye kaybettirir.

### Kesinleşen Kararlar ve Elenen Alternatifler
| Elenen Yaklaşım | Neden Elendi? | Seçilen Çözüm |
|---|---|---|
| Web uygulaması (PWA / Chrome) | Android güvenliği nedeniyle Samsung Notes üstüne buton koyamaz ve ekran alanı yakalayamaz | Native Android Overlay |
| Samsung Notes içi eklenti | Samsung Notes 3. parti eklenti/uzantı mimarisi sunmaz | Üst katman servis (`AccessibilityService` + `WindowManager`) |
| Flutter (Dart) | Ekstra engine açılışı (~30–60 MB RAM) ve köprü; kritik servisler yine Kotlin'de yazılır | Saf Kotlin (Native Android) |
| React Native (JS/TS) | JS bridge serileştirmesi ve 120 Hz S Pen gecikmesi; servisler yine Kotlin gerektirir | Saf Kotlin (Native Android) |
| `MediaProjection` API | Her oturumda "Ekran paylaşımı başlatılsın mı?" onay penceresi çıkarır | `AccessibilityService.takeScreenshot()` |
| Ekran dondurma + üstüne not | Kullanıcının istemediği akış; notlar temiz metin olarak Samsung Notes'a alınmalı | Kendi yüzen penceresinde satır satır kopyalanabilir metin |
| Daire (lasso) + 1 sn bekleme | İki sütunlu YDS'de taşma riski + her soruda gereksiz +1 sn gecikme | Köşegen dikdörtgen + 0 ms gönderim (+ pencerede İptal) |
| Proxy / Cloud Function ara katmanı | Kişisel tek kullanıcılı APK'da ek ağ sıçraması ve cold-start gecikmesi | Tabletten direkt HTTPS (HTTP/2 Keep-Alive) + hard cap |
| Android Studio + Emülatör | Bilgisayarda yüklü değil; S Pen, Samsung Notes ve One UI davranışı emülatörde test edilemez | VS Code/Cursor + CLI araçları + `adb` + `scrcpy` ile gerçek cihaz |

---

## 3. Kullanıcı, Kapsam ve Hedef Dersler

### Kullanıcı ve Çalışma Senaryosu
* Tek kullanıcı (kişisel araç), ana cihaz Galaxy Tab S9 + S Pen + Samsung Notes.
* Dersler: İki sütunlu YDS/YDT İngilizce testleri, matematik/geometri (kesir, üs, kök, şekil), fen bilimleri ve sözel/paragraf soruları; hem temiz PDF'ler hem el yazısı/işaretli çözüm kontrolleri.

### Sürüm Kapsamı

#### Olmazsa Olmaz (v3.1 — İlk Tam Çalışan Sürüm)
* Hızlı Ayarlar (`TileService`) ile tek tıkla açılıp kapatılan, kenara yapışan sürüklenebilir **"Sor"** butonu ve `X` alanına sürükleyerek anında gizleme.
* Opsiyonel "Yalnızca seçili uygulamalarda göster" filtresi (varsayılan: Samsung Notes; istenirse her yerde sabit).
* Canlı karartmalı dikdörtgen seçim katmanı (S Pen öncelikli, parmak destekli, avuç içi reddi).
* Sıfır bekleme (0 ms), yalnızca RAM içi kırpma ve anında serbest bırakma (`recycle()` + `fill(0)`).
* Modüler prompt sistemi (`M` Mat, `İ` İng, `F` Fen, `S` Sözel, `O` Oto) + buton üzerinde tek harflik ders rozeti.
* Hibrit gönderim hattı: Metin ağırlıklı modüllerde cihaz içi bundled OCR (hızlı yol), formül/şekil/el yazısında küçük RAM JPEG (doğruluk yolu).
* Kendi yüzen penceresinde akışlı (streaming), satır satır açıklamalı ve Samsung Notes'a temiz yapışan düz Unicode metin (LaTeX/tablo/markdown yok).
* **Hocaya Sor (Anlamadığın yeri sor):** Kart altında sabit **"Anlamadığın yeri sor"** butonu (hızlı çipler + kısa metin kutusu + isteğe bağlı *"Görseli de ekle"* anahtarı) ve her çözüm satırına dokununca açılan **"Bu adımı aç"** aksiyonu.
* Kopyalama aksiyonları: **Tümünü Kopyala** (varsa `Hoca Notu:` dahil), **Sadece Çözümü Kopyala**, **Sadece Hoca Notunu Kopyala** ve **Tek Satır Kopyala**.
* Önceden ısıtılmış yerleşik Türkçe TTS (`TextToSpeech`), satır bazlı okuma, duraklat/devam, tekrar dinle, sustur ve hız seçimi (`1.0x` – `1.4x`).
* Yüzen pencerede: **İptal**, **Derin Çöz**, **Başka Dersle Çöz** ve seçim şeridinde **Bağlam Tut (Önceki sayfa/paragraf)**.
* Köşede açılıp kapatılabilen mikro gecikme sayacı (`kırpma/OCR ms | TTFT ms | ilk ses ms | hat`).

#### Sonraki Sürüm (v3.2+)
* Yanlışlar defteri (yalnızca *metin* olarak cihaz içi Room veritabanına kayıt — görsel yine kesinlikle saklanmaz).
* İngilizce modülünde çıkarılan kelimelerden kelime kartı dışa aktarma (CSV / Anki).
* **Hocaya Sor** çekmecesindeki hazır yuvaya mikrofon/sesle soru sorma (`SpeechRecognizer`) bağlantısı.
* Çoklu sağlayıcı karşılaştırma modu (aynı RAM verisini 2 modele paralel gönderip benchmark alma).

#### Kesin Kapsam Dışı
* Donmuş ekran veya galeriye/diske ekran görüntüsü kaydetme.
* Samsung Notes sayfası içine veya görsel üstüne AI çizimi/notu işleme.
* Çok kullanıcılı hesap/giriş sistemi, abonelik altyapısı ve Play Store yayını.
* Cevap penceresinde LaTeX render motoru, tablo veya karmaşık Markdown.

---

## 4. Uçtan Uca Kullanıcı Akışı ve Durum Makinesi

### Durumlar (`OverlayState`)
`IDLE_HIDDEN` ↔ `IDLE_BUTTON` → `SELECTING` → `CAPTURING` → `STREAMING` → `DONE` ↔ `FOLLOW_UP_STREAMING`; herhangi bir kart durumundan → `DISMISSED` (bellek temizliği) → `IDLE_BUTTON`

### Adım Adım Akış
1. **Hazır Bekleme (`IDLE_HIDDEN` / `IDLE_BUTTON`):**
   * Üst paneldeki **Hızlı Ayarlar → Sor Butonu** karesiyle buton açılır veya kapatılır.
   * Açıldığında yarı saydam, kenara yapışan **Sor** butonu ve üstündeki tek harflik ders rozeti (`M`, `İ`, `F`, `S`, `O`) belirir. Aynı anda TTS motoru ve OkHttp HTTP/2 Keep-Alive bağlantısı arka planda ısınır (buton gizliyken pil tüketimi sıfırdır).
2. **Seçim Modu (`SELECTING`):**
   * **Sor** butonuna dokunulduğunda buton gizlenir ve ekran **dondurulmadan** hafifçe kararır (~%35–45 siyah yarı saydam katman). Arka plan canlıdır.
   * Üstte kompakt kontrol şeridi görünür: `[Aktif Ders] [OCR/Görsel] [Bağlam Tut] [Kapat]`.
   * Kullanıcı S Pen ile sol üstten sağ alta (veya herhangi iki zıt köşeden) tek sürükleme ile soruyu dikdörtgen içine alır. Seçili alanın içi şeffaf/parlak kalır.
3. **Anlık Yakalama (`CAPTURING`):**
   * Kalem kalktığında (`ACTION_UP`) minimum boyut eşiği (48×48 dp) kontrol edilir; altındaysa yanlış dokunuş sayılıp yoksayılır.
   * Eşik aşılırsa karartma katmanı, seçim çerçevesi **ve uygulamaya ait diğer tüm overlay view'ler** (açıksa önceki cevap kartı dahil) gizlenir (`alpha = 0f` + `View.INVISIBLE`); aksi halde kart/buton yeni karenin içine girebilir. `Choreographer.postFrameCallback` ile en az 1–2 çizim karesi beklenip katmanlar ekrandan kalktıktan sonra `AccessibilityService.takeScreenshot()` çağrılır.
   * Dönen `HardwareBuffer` belleğe yazılımsal olarak kopyalanır, seçilen koordinatlara göre kırpılır ve tam ekran referansı **anında serbest bırakılır (`close()` / `recycle()`)**.
4. **Hızlı Gönderim + Anında Pencere (`STREAMING`):**
   * **0. ms:** Yüzen cevap penceresi seçili alanın **ters tarafında** hemen açılır ve ince ilerleme çubuğu gösterir.
   * Aktif modüle göre yerel bundled OCR (metin) veya RAM JPEG sıkıştırma (800–1024 px, kalite %75–80) çalıştırılır.
   * Sıcak HTTP/2 bağlantısı üzerinden `CORE + AKTİF MODÜL` promptu ile SSE streaming istek atılır.
5. **Okuma, Seslendirme ve Etkileşim (`STREAMING` → `DONE`):**
   * Token'lar pencereye anında akar; her yeni satır (`\n`) tamamlandığında `SymbolNormalizer`'dan geçip TTS kuyruğuna verilir.
   * Kullanıcı **İptal** ile akışı ve sesi anında kesebilir, **Kopyala** ile Samsung Notes'a yapıştırabilir, aynı RAM kırpmasıyla **Derin Çöz** veya **Başka Dersle Çöz** tetikleyebilir.
6. **Hocaya Sor / Takip Akışı (`DONE` → `FOLLOW_UP_STREAMING` → `DONE`):**
   * **Satır bazlı (sıfır yazma):** Kullanıcı herhangi bir çözüm satırına dokunur → yanında çıkan **"Bu adımı aç"** butonuna basar → o satır `selectedLineText` olarak doğrudan `[EK_SORU]` hattına gider.
   * **Genel buton:** Alttaki **"Anlamadığın yeri sor"** butonuna basılınca kompakt bir çekmece açılır; hızlı çipler (*Daha basit anlat*, *Başka yolla çöz*, *Neden bu şık değil?*, *Benzer 1 örnek ver*), serbest soru kutusu ve *"Görseli de ekle"* anahtarı görünür.
   * **Hafif payload:** Varsayılan olarak görsel tekrar gönderilmez (`includeImageInFollowUp = false`); yalnızca `soru metni + önceki çözüm + seçili satır + yeni soru` gider. `M` veya `F` modülünde şekil/diyagram sorulursa kullanıcı *"Görseli de ekle"* anahtarıyla RAM'deki mevcut `ImageJpeg`'i tek tıkla isteğe dahil eder.
   * Gelen ek açıklama aynı kart içinde girintili **`Hoca Notu:`** bloğu olarak akar ve `\n` bazlı seslendirilir.
7. **Bellek Temizliği (`DISMISSED`):**
   * Pencere kapatıldığında veya yeni seçim başladığında ilk çözüm, tüm `Hoca Notu:` blokları ve RAM `ByteArray` / metin kopyaları derhal sıfırlanır (`fill(0)`) ve **Sor** butonu köşesine döner.

### Hata ve İstisna Davranışları
* `ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT`: kullanıcıya hata göstermeden 350 ms sonra tek otomatik yeniden deneme.
* `takeScreenshot()` başarısız olur, null döner veya retry da sonuçsuz kalırsa: sessiz çökme yok — pencerede *"Ekran yakalanamadı, tekrar dene."* mesajı gösterilir ve durum `IDLE_BUTTON`'a döner.
* Bağlantı yok: 1,5 sn bağlantı zaman aşımı sonrası pencerede net mesaj (*"Bağlantı yok; yanıt alınamadı."*).
* Karartma sırasında geri tuşu veya **Kapat**: doğrudan `IDLE_BUTTON` durumuna dönüş.

---

## 5. Fonksiyonel Gereksinimler ve Kabul Kriterleri

| ID | Özellik | Detay ve Kabul Kriteri |
|---|---|---|
| **FR-01** | **Buton Kontrolü** | `TileService` ile tek tıkla aç/kapat. Kenara yapışma (snap-to-edge), ayarlanabilir saydamlık, alttaki `X` hedefine sürükleyince tamamen gizleme. |
| **FR-02** | **Uygulama Filtresi** | Ayarlarda "Her zaman göster" veya "Yalnızca seçili uygulamalarda göster" (varsayılan: `com.samsung.android.app.notes`). Klavye (`IME`) açıldığında buton yukarı kayar veya gizlenir. |
| **FR-03** | **Canlı Karartmalı Seçim** | Donmuş bitmap çizilmez. S Pen öncelikli, parmak destekli serbest yönlü dikdörtgen seçim; dikey/yatay dönüş ve Split Screen'de doğru koordinat eşleşmesi. |
| **FR-04** | **Minimum Dokunuş Eşiği** | 48×48 dp altındaki dokunuş/çizimler API çağrısı tetiklemez; sessizce iptal edilir. |
| **FR-05** | **RAM-Only Garanti** | `MediaStore`, `getExternalFilesDir`, `cacheDir` veya DB'ye hiçbir görüntü yazılmaz. Depolama/galeri izni istenmez. Tam bitmap ≤100 ms içinde recycle edilir; pencere kapanınca kırpma baytları `fill(0)` ile silinir. |
| **FR-06** | **Ders Modülü Rozeti** | **Sor** butonundaki rozet (`M`, `İ`, `F`, `S`, `O`) dokununca değişir/mini şerit açar. Seçim hem promptu hem OCR/JPEG hattını otomatik ayarlar. |
| **FR-07** | **Önceki Sayfa Bağlam Tut** | **Bağlam Tut** açıkken yapılan seçim yapay zekaya **soru olarak gönderilmez**; yalnızca OCR ile geçici RAM metni olarak kaydedilir ve kartta kısa onay gösterilir. Sonraki soru isteklerine `contextPassage` olarak eklenir. Bağlam kaydı için modül ne olursa olsun OCR zorlanır. **"Bağlamı Sil"** veya oturum kapanışında silinir. |
| **FR-08** | **Yüzen Pencere & Kopyalama** | Sürüklenebilir, boyutlandırılabilir kart. LaTeX/tablo/markdown içermez. **Tümünü Kopyala** (`Hoca Notu:` blokları dahil), **Sadece Çözümü Kopyala**, **Sadece Hoca Notunu Kopyala** ve **Tek Satır Kopyala** aksiyonları bulunur. |
| **FR-09** | **İki Vites & Modül Değişimi** | Pencere açıkken tekrar çizmeden aynı RAM kırpmasıyla **Derin Çöz** veya **Başka Dersle Çöz** (`M/İ/F/S/O`) çalıştırılır. |
| **FR-10** | **Sesli Anlatım (TTS)** | Otomatik okuma açık/kapalı tercihi hatırlanır. İlk çözüm ve `Hoca Notu:` için satır bazlı streaming, duraklat/devam, tekrar dinle, sustur ve hız (`1.0x`, `1.15x`, `1.25x`, `1.4x`). Unicode semboller ekranda korunur, TTS'de Türkçeleştirilir. |
| **FR-11** | **Hocaya Sor Butonu** | Kart altında sabit **"Anlamadığın yeri sor"** butonu bulunur. Çözüm satırına **tek dokunuş** satırın altında mini aksiyon çubuğu açar: `[Bu adımı aç] [Satırı Kopyala]`; **uzun basma** ise doğrudan o satırı panoya kopyalar (jest çakışması olmaz). Genel buton; hızlı çipler (*Daha basit anlat*, *Başka yolla çöz*, *Neden bu şık değil?*, *Benzer 1 örnek ver*), kısa metin kutusu ve isteğe bağlı *"Görseli de ekle"* anahtarı (varsayılan kapalı) açar (v3.2 için mikrofon yuvası ayrılır). Ek açıklama aynı kartta girintili `Hoca Notu:` bloğu olarak akar, `\n` bazlı seslendirilir ve **Tümünü Kopyala**'ya temiz düz metin olarak dahil edilir. |
| **FR-12** | **Mikro Telemetri** | İsteğe bağlı tek satır sayaç: `Kırpma/OCR: X ms \| İlk Token: Y ms \| İlk Ses: Z ms \| Hat: OCR/JPEG/Takip`. |
| **FR-13** | **İptal & Yarış Önleme** | Monoton `requestId` hem ilk çözüm hem **Hocaya Sor** takip isteklerinde kullanılır. İptal, yeni satır sorusu veya yeni ekran seçimi geldiğinde aktif OkHttp `Call.cancel()` ve TTS kuyruğu anında kesilir; eski token'lar ekrana sızmaz. |

---

## 6. Hız Mimarisi ve Gecikme Bütçesi (NFR)

| Aşama | Yavaş / Standart Kurulum | Optimize Hedef (v3.1) | Uygulanan Teknik |
|---|---|---|---|
| Seçim sonrası bekleme | 1.000 ms | **0 ms** | İptal beklemesi yok; İptal butonu pencerede |
| Overlay gizleme + `takeScreenshot` | 200–400 ms | **40–80 ms** | `Choreographer` 1–2 frame senkron + RAM kopya |
| Kırpma + OCR veya JPEG | 300–600 ms (disk/PNG) | **50–150 ms** | Sıfır disk I/O; JPEG %75–80 (≤1024 px) veya bundled OCR |
| Bağlantı + upload | 400–1.000 ms | **100–250 ms** | OkHttp HTTP/2 Keep-Alive + direkt API + küçük payload |
| İlk token (TTFT — İlk soru) | 2.500–6.000 ms | **400–1.000 ms** | Hızlı multimodal sınıf + thinking kapalı + kısa cache'li prompt |
| İlk token (TTFT — Hocaya Sor) | 1.500–4.000 ms (görsel tekrar yüklenirse) | **400–800 ms (p50 ≤ 0,9 sn)** | Metin-only varsayılan (`includeImageInFollowUp = false`) + sıcak bağlantı |
| İlk ses çıkışı | Tüm metin bitince (3–8 sn) | **1. satır bitince (+~120 ms)** | Pre-warmed TTS + `\n` bazlı buffer flush |
| **Toplam (Kalem kalktı → İlk yanıt)** | **4,4 – 8,5+ sn** | **~0,7 – 1,5 sn** | **p90 ≤ 2,2 sn hedefi** |

### Hibrit OCR ↔ Görsel Karar Tablosu
| Modül | Varsayılan Hat | Gerekçe | İstisna / Fallback |
|---|---|---|---|
| `İ` (İngilizce / YDS) | **Bundled ML Kit OCR → Sadece Metin** | 50–150 ms; görsel token süresini ve maliyetini sıfırlar | Bulanık/boş çıktı sezgisel ölçütlerinde (aşağıya bak) otomatik JPEG fallback; manuel toggle |
| `S` (Sözel / Paragraf) | **Bundled ML Kit OCR → Sadece Metin** | Paragraf ve şıklar düz metindir | Harita/grafik/karikatür için tek tıkla JPEG |
| `M` (Matematik / Geometri) | **RAM JPEG (Gri tonlama)** | Kesir, üs, kök ve şekillerde OCR hata yapar | Yok |
| `F` (Fen Bilimleri) | **RAM JPEG (Renkli)** | Diyagram, devre, tepkime ve renkler kritiktir | Yok |
| `O` (Oto) | **RAM JPEG** | Ders önceden bilinmediğinde güvenli varsayılan | Kullanıcı ayarından gri/renkli seçebilir |
| **Takip (`EK_SORU`)** | **Sadece Metin (Varsayılan)** | Soru ve çözüm zaten RAM'de; görsel yüklemeden ≤0,9 sn | Kullanıcı *"Görseli de ekle"* anahtarını açarsa RAM'deki JPEG eklenir |

**Görsel Sıkıştırma Kuralları:** PNG yasak; yalnızca JPEG (kalite `75–80`). Uzun kenar üst sınırı modül bazlıdır (**960–1024 px**, `SubjectModule` tanımındaki değerler geçerlidir; küçük kırpmalar büyütülmez/upscale yapılmaz). "Renkli el yazısı işaretlerimi koru" kapalıysa `M` ve `İ` görselleri gri tonlamaya çevrilir (~%25–40 boyut kazancı).

**OCR Fallback Ölçütleri (önemli teknik not):** ML Kit Text Recognition **güven skoru (confidence) döndürmez** — bu API'de böyle bir alan yoktur. Bu yüzden fallback kararı sezgisel ölçütlerle verilir: (a) boş veya birkaç karakterlik çıktı, (b) seçim alanına göre düşük karakter yoğunluğu (yaklaşık piksel alanı/beklenen karakter), (c) alfanumerik olmayan karakter oranının aşırı yüksekliği (anlamsız sembol yağmuru), (d) tek satırlık dev blok yerine parçalı/tanımsız yapı. Bu ölçütlerden ikisi birden tutarsa JPEG fallback tetiklenir.

---

## 7. Kesinleşen Teknik Mimari ve Android Spec'leri

### Teknoloji Yığını
| Katman | Karar | Gerekçe |
|---|---|---|
| **Dil & Platform** | **Kotlin (Native Android)** | Sıfır köprü, en düşük gecikme ve RAM, tek dilde tam sistem erişimi |
| **Modül Yapısı** | **Tek `app` modülü** (paket bazlı temiz ayrım) | Kişisel proje için hızlı derleme ve sade bakım |
| **Hedef ABI** | **`arm64-v8a` only** | Küçük APK ve hızlı artımlı derleme (Galaxy Tab S9 ve güncel telefonlar) |
| **SDK Tabanı** | **Min SDK 31 (Android 12+)** | `takeScreenshot()` ve modern WindowMetrics API için temiz taban |
| **Overlay & UI** | **Hibrit:** Saf Android `View`/`Canvas` (karartma & seçim) + **Jetpack Compose** (ayarlar & cevap kartı) | Seçimde 120 Hz S Pen akıcılığı, kart ve çekmecelerde hızlı geliştirme |
| **Ekran Yakalama & İzleme** | **`AccessibilityService`** (`takeScreenshot()` + `TYPE_WINDOW_STATE_CHANGED`) | İzin penceresiz yakalama ve aktif uygulama kontrolü |
| **Buton Kontrolü** | **`TileService`** (Quick Settings Tile) | Üst panelden tek tıkla aç/kapa |
| **Yerel OCR** | **Bundled ML Kit Text Recognition** (Latin) | İnternetsiz ve ilk açılışta indirme beklemeyen 50–150 ms OCR |
| **Ağ & Streaming** | **OkHttp (`ConnectionPool` sıcak) + SSE streaming parser** | Direkt HTTP/2 Keep-Alive, `Call.cancel()`, düşük bağımlılık yükü |
| **Ses (TTS)** | **Önceden ısıtılmış yerleşik Android `TextToSpeech` (`tr-TR`)** | Sıfır ağ gecikmeli en hızlı ilk ses *(arayüz soyut; bulut TTS sonradan takılabilir)* |
| **Ayarlar & Güvenlik** | **DataStore** (ayarlar) + **Android Keystore / `EncryptedSharedPreferences`** (API anahtarı) | Şifreli anahtar saklama; sıfır veritabanı yükü (v3.2'de opsiyonel Room) |

*(Not: Gradle, AGP, Kotlin, Compose, OkHttp ve ML Kit sürümleri proje iskeleti oluşturulurken güncel kararlı sürümlerden sabitlenir.)*

### Paket / Dizin Yapısı
```text
app/src/main/java/com/kalemleciz/
├── service/
│   ├── StudyAccessibilityService.kt   // takeScreenshot(), aktif paket dinleme, yaşam döngüsü
│   ├── FloatingControlTileService.kt  // Hızlı Ayarlar karesi
│   └── OverlayController.kt           // Buton, seçim katmanı, cevap penceresi ve takip orkestrasyonu
├── capture/
│   ├── RamCapturePipeline.kt          // HardwareBuffer -> yazılım kopyası -> kırp -> resize -> JPEG -> wipe/recycle
│   ├── OnDeviceOcrEngine.kt           // Bundled ML Kit sarmalayıcı + güven skoru/fallback kararı
│   └── CoordinateMapper.kt            // Rotasyon, DisplayCutout, Split Screen dönüşümleri
├── overlay/
│   ├── FloatingAskButton.kt           // Sürüklenebilir buton + ders rozeti + X kapatma hedefi
│   ├── DimSelectionOverlay.kt         // Canlı karartmalı dikdörtgen Canvas (S Pen öncelikli)
│   └── AnswerFloatingCard.kt          // Compose yüzen kart: satır bazlı 'Bu adımı aç', 'Anlamadığın yeri sor' çekmecesi, kopyalama, telemetri
├── ai/
│   ├── AiProvider.kt                  // Sağlayıcıdan bağımsız streaming interface
│   ├── GeminiProvider.kt              // Hızlı multimodal + thinking off SSE adaptörü
│   ├── ClaudeProvider.kt              // Hızlı multimodal SSE adaptörü
│   ├── PromptRegistry.kt              // CORE + MOD_* + EK_MOD + EK_SORU
│   └── SubjectModule.kt               // Modül enum ve OCR/JPEG parametreleri
├── tts/
│   ├── WarmTtsEngine.kt               // Pre-warm, \n satır kuyruğu, hız ayarı, anında kesme
│   └── SymbolNormalizer.kt            // Ekrandaki Unicode -> doğal Türkçe TTS metni
└── settings/
    ├── AppPreferences.kt              // DataStore (modül, hız, filtreli paketler, saydamlık)
    ├── SecureKeyStore.kt              // EncryptedSharedPreferences (API anahtarları)
    └── SettingsActivity.kt            // İzin rehberi, sağlayıcı/model seçimi, One UI pil uyarısı
```

### Çekirdek Kotlin Veri Sözleşmeleri
```kotlin
enum class SubjectModule(
    val badge: String,
    val displayName: String,
    val preferOcr: Boolean,
    val preferGrayscale: Boolean,
    val maxLongEdgePx: Int,
    val jpegQuality: Int
) {
    MAT("M", "Matematik / Geometri", preferOcr = false, preferGrayscale = true,  maxLongEdgePx = 1024, jpegQuality = 80),
    ING("İ", "İngilizce (YDS/YDT)",  preferOcr = true,  preferGrayscale = true,  maxLongEdgePx = 1024, jpegQuality = 78),
    FEN("F", "Fen Bilimleri",        preferOcr = false, preferGrayscale = false, maxLongEdgePx = 1024, jpegQuality = 80),
    SOZEL("S", "Sözel / Paragraf",   preferOcr = true,  preferGrayscale = true,  maxLongEdgePx = 960,  jpegQuality = 75),
    OTO("O", "Oto",                  preferOcr = false, preferGrayscale = false, maxLongEdgePx = 1024, jpegQuality = 78)
}

sealed class QuestionPayload {
    data class TextOnly(val text: String, val contextPassage: String? = null) : QuestionPayload()
    data class ImageJpeg(val jpegBytes: ByteArray, val contextPassage: String? = null) : QuestionPayload() {
        fun wipe() = jpegBytes.fill(0)
    }
}

data class AiRequest(
    val requestId: Long,
    val module: SubjectModule,
    val payload: QuestionPayload,
    val deepMode: Boolean = false,
    val followUpQuestion: String? = null,
    val selectedLineText: String? = null,       // Satırdan 'Bu adımı aç' tıklandıysa ilgili adım
    val includeImageInFollowUp: Boolean = false, // Varsayılan false: sadece metin giderek ≤0,9 sn TTFT
    val priorAnswerText: String? = null
)

interface CancelableRequest {
    fun cancel()
}

interface AiProvider {
    val providerName: String
    fun streamExplanation(
        request: AiRequest,
        onDelta: (String) -> Unit,
        onFirstToken: (ttftMs: Long) -> Unit,
        onComplete: () -> Unit,
        onError: (Throwable) -> Unit
    ): CancelableRequest
}
```

### Kritik Android ve One UI Uygulama Notları
* **`HardwareBuffer` dönüşümü:** `takeScreenshot()` sonucu `Bitmap.Config.HARDWARE` döner; kırpma ve JPEG sıkıştırma için yazılımsal kopya alınmalı, kaynak hardware bitmap ve buffer hemen kapatılmalıdır.
* **Karartma sızıntısı önleme:** `DimSelectionOverlay` gizlendikten (`alpha = 0f` + `View.INVISIBLE`) sonra `Choreographer.getInstance().postFrameCallback` ile en az 1–2 frame beklenip sonra `takeScreenshot()` tetiklenir.
* **Split Screen / Yatay Mod:** `MotionEvent.rawX / rawY` koordinatları `getMaximumWindowMetrics()` + `DisplayCutout` ile eşlenir; kırpma sınırları bitmap boyutlarına `coerceIn` ile kıstırılır.
* **S Pen önceliği ve avuç içi reddi:** `TOOL_TYPE_STYLUS` aktifken parmak dokunuşları yoksayılır; yalnızca kalem temas etmiyorken `TOOL_TYPE_FINGER` kabul edilir. Geniş `touchMajor` temasları avuç içi olarak elenir.
* **RAM kırpması her modda saklanır:** OCR öncelikli modüllerde (`İ`, `S`) bile kırpılan alan OCR ile **paralel olarak** RAM'de JPEG'e sıkıştırılır ve kart açık kaldığı sürece tutulur. Bu zorunludur; aksi halde OCR yolundan gelen bir soruda **Derin Çöz**, **Başka Dersle Çöz** ve *"Görseli de ekle"* çalışamaz. Paralel sıkıştırma OCR gecikmesini etkilemez (ayrı worker thread).
* **Metin-only takibin gizli dayanağı:** `M`/`F` gibi görsel modüllerde soru metni hiç OCR'dan geçmez; takip isteğindeki soru metni, ilk çözümün **modelin yazdığı ilk satırdan** (CORE kuralı: "İlk satırda soruyu temiz düz metin olarak yaz") ve `priorAnswerText`'ten gelir. Bu satır bu yüzden zorunludur ve kopyalama/parse mantığı buna güvenir.
* **Takip isteği serileştirme kuralı:** `followUpQuestion != null || selectedLineText != null` iken `includeImageInFollowUp == false` ise `AiProvider` gövdesine `ImageJpeg` baytları eklenmez; yalnızca metin gönderilir. `ImageJpeg` baytları kart açık kaldığı sürece (kullanıcı *"Görseli de ekle"* diyebilsin diye) RAM'de tutulur, kart kapanınca veya yeni soru başlayınca `wipe()` ile sıfırlanır.
* **Overlay Lifecycle (Compose):** Compose tabanlı yüzen pencere `WindowManager` üstünde çalışacağı için kendi minimal `LifecycleOwner`, `SavedStateRegistryOwner` ve `ViewModelStoreOwner` bağlamına sarılır.
* **One UI pil yönetimi:** Kurulum ekranı kullanıcıyı doğrudan **Ayarlar → Uygulamalar → Pil → Kısıtlanmamış** ayarına yönlendirir.

---

## 8. Android Studio'suz Geliştirme ve Canlı Test Akışı

Android Studio ve emülatör kurulmaz; tüm geliştirme doğrudan gerçek cihazda (**Galaxy Tab S9** ve gerekirse telefon) yapılır.

### Gerekli Hafif Araçlar (Bilgisayar)
* Kod editörü: **VS Code** veya **Cursor** (veya CLI destekli AI kodlama aracı)
* **JDK** (Gradle'ın gerektirdiği güncel LTS)
* **Android Command-line Tools** (`sdkmanager` ile yalnızca `platform-tools`, ilgili `platforms` ve `build-tools` kurulur — emülatör ve sistem imajları indirilmez)
* **`scrcpy`** (tablet ekranını gecikmesiz bilgisayarda pencere olarak yansıtmak için)

### Canlı Bağlantı ve Günlük Döngü
1. Tablet/telefonda **Geliştirici Seçenekleri → Kablosuz Hata Ayıklama** (veya USB hata ayıklama) açılır ve bir kez eşleştirilir (`adb pair` → `adb connect`).
2. Ayrı terminalde `scrcpy` açık tutulur: S Pen ile tablette yapılan çizimler ve yüzen pencere eş zamanlı olarak monitörde izlenir.
3. Sıcak Gradle daemon sayesinde ilk derlemeden sonraki küçük değişiklikler birkaç saniyede artımlı olarak kurulur:

```bash
# Canlı ekran yansıtma (ayrı terminalde açık kalır)
scrcpy

# Artımlı derleme + kurulum + otomatik başlatma
./gradlew installDebug && adb shell am start -n com.kalemleciz/.settings.SettingsActivity

# Canlı gecikme ve hata izleme
adb logcat -s KalemleCiz
```

### Bilinen Geliştirme Notları
* **Hot Reload yok:** Flutter veya Compose Live Edit gibi milisaniyelik arayüz yenileme yoktur; bunun yerine hızlı **derle → kur → aç** döngüsü kullanılır (isteğe bağlı küçük bir dosya izleyici script ile kayıt anında otomatik çalıştırılabilir).
* **Güncelleme sonrası `AccessibilityService`:** One UI bazen debug APK yeniden yüklendiğinde erişilebilirlik servisini kapatıp tekrar açmayı ister. Aynı debug imzasıyla kurulum ayarları silmez; buton yanıt vermezse tablette servis anahtarı kapat-aç yapılır.

---

## 9. Yapay Zeka Sağlayıcı Stratejisi (İki Vitesli, Kilitsiz)

Varsayılan sağlayıcı (**Gemini** veya **Claude**) henüz kilitlenmemiştir. İki adaptör de `AiProvider` arayüzünün arkasında hazır tutulur; model ID'leri kod içine gömülmez ve Ayarlar ekranından değiştirilir:

| Vites | Kullanım | Hedef Model Sınıfı | Kritik Parametreler |
|---|---|---|---|
| **Hızlı Vites (Varsayılan)** | Günlük soruların ~%90'ı ve metin-only `Hocaya Sor` | Düşük gecikmeli multimodal sınıf (*Gemini Flash/Lite* veya *Claude Haiku* sınıfı) | Thinking/reasoning kapalı (`0`), kısa çıktı, SSE streaming, önerilen timeout `6 sn` |
| **Derin Vites (`Derin Çöz`)** | Zor matematik, şüpheli YDS çeldiricileri | Akıl yürütme destekli üst sınıf multimodal model | Doğrulama öncelikli ek prompt (`EK_MOD`), önerilen timeout `20 sn` |

*Prompt Caching:* Sağlayıcı destekliyorsa sabit `[CORE]` ve modül promptları önbellekleme başlığıyla gönderilir.

---

## 10. Modüler Prompt Mimarisi ve Kopyalanabilir Çıktı Standardı

İlk çözümde modele yalnızca **`[CORE] + [Aktif Modül]`** (~90–120 kelime), takip isteğinde ise **`[EK_SORU]`** + soru/önceki çözüm bağlamı gider.

```text
[CORE — Her istekte sabit, cache'lenen blok]
Türkçe, sade ve sabırlı bir öğretmensin.
Selamlama, övgü veya giriş cümlesi yazma; ilk satırdan doğrudan başla.
İlk satırda soruyu temiz düz metin olarak tek satırda yaz (Bağlam metni varsa yalnızca ilgili kısmı özetle).
Metin Samsung Notes'a kopyalanacak ve satır satır sesli okunacak: LaTeX, tablo, yıldızlı kalın yazı (**), # başlık veya karmaşık markdown KULLANMA.
Yalnızca düz Unicode semboller kullan: ×, ÷, ², ³, √, ≠, ≤, ≥, π, °, →.
Her mantıksal adımı veya açıklamayı ayrı bir yeni satırda, kısa ve akıcı cümlelerle yaz.
Görselde öğrencinin el yazısı veya işaretlediği bir şık varsa onu çözüm denemesi kabul et; orijinal soruyu çöz ve yanlış işaretlediyse nerede hata yaptığını tek satırda söyle.
Görüntü veya metin eksik/okunaksızsa tahmin yürütme, doğrudan "Soru tam okunmuyor, yeniden seç." yaz.
```

```text
[MOD_MAT — Matematik / Geometri]
Her işlem adımını şu düzende yaz: "1. işlem → kısa neden".
Önce verilenleri ve izlenecek yolu 1 satırda özetle, sonra adım adım çöz.
Son satırda "Sonuç: ..." yaz ve işlemi zihinden kontrol ederek tek satırda doğrula.
```

```text
[MOD_ING — İngilizce (YDS / YDT / Okuma)]
1. çözüm satırı: İpucu veren kelime, bağlaç veya dilbilgisi yapısını göster.
2. çözüm satırı: "Cevap: X — kısa gerekçe".
Sonraki satırlarda diğer şıkları "A) yanlış çünkü..." biçiminde tek tek, kısaca ele.
En sonda en fazla 3 önemli kelimeyi "kelime: Türkçe anlam" biçiminde alt alta ver.
```

```text
[MOD_FEN — Fizik / Kimya / Biyoloji]
Sayısal soruda: verilenler → kullanılacak formül → birimleriyle adım adım çözüm → Sonuç.
Sözel soruda: temel kavram (1 cümle) → "Cevap: X — neden" → diğer şıkların kısa elemesi.
```

```text
[MOD_SOZEL — Türkçe / Tarih / Coğrafya]
Paragrafta belirleyici ifade veya anahtar cümleyi kısa alıntıyla göster.
Ardından "Cevap: X — neden" ve çeldirici şıkkın neden düştüğünü tek satırda açıkla.
```

```text
[MOD_OTO — Karışık Test Güvenlik Ağı]
Sorunun dersini içten belirle (adını çıktıya yazma):
- Sayısal/işlemse: her adım "numara. işlem → kısa neden", sonda Sonuç.
- Yabancı dilse: ipucu → Cevap → şık elemesi → en fazla 3 kelime.
- Sözel/bilimse: temel kavram/anahtar ifade → Cevap → kısa eleme.
```

```text
[EK_MOD — Derin Çöz aktifken CORE sonuna eklenir]
Acele etme. Her şıkkı ve her ara işlemi dikkatle doğrula; olası tuzakları ve çeldirici mantığını kontrol ettikten sonra temiz satır düzenini koruyarak yanıt ver.
```

```text
[EK_SORU — Hocaya Sor (Genel veya Satır Bazlı)]
Öğrenci önceki çözümde takıldığı bir yeri tekrar soruyor.
Sabırlı bir öğretmen gibi yalnızca sorulan noktayı (varsa belirtilen satırı) ilk seferdekinden DAHA SADE bir dille ve farklı bir açıdan açıkla.
Gerekiyorsa çok kısa, günlük hayattan tek satırlık benzetme veya minik bir sayı/kelime örneği ver.
Selamlama yapma; doğrudan açıklamaya gir ve 2-5 kısa satırda bitir.
LaTeX, tablo, ** veya # kullanma; yalnızca düz Unicode semboller (×, ÷, ², ³, √, ≠, ≤, ≥, π, °, →) kullan.
```

### Örnek Çıktılar (Samsung Notes'a Doğrudan Yapıştırılmaya Hazır)

**Matematik:**
```text
Soru: 2x + 6 = 14 ise x kaçtır?
Verilen: Birinci dereceden denklem, amaç x'i yalnız bırakmak.
1. 2x + 6 = 14 → Başlangıç denklemi.
2. 2x = 14 - 6 → +6 karşıya -6 olarak geçer.
3. 2x = 8 → Çıkarma işlemini yap.
4. x = 8 ÷ 2 → İki tarafı 2'ye böl.
5. x = 4 → Doğrulama: 2 × 4 + 6 = 14.
Sonuç: 4
```

**Satır Bazlı "Bu adımı aç" → `Hoca Notu:` Görünümü (Kopyalanabilir):**
```text
2. 2x = 14 - 6 → +6 karşıya -6 olarak geçer.   [Bu adımı aç]

Hoca Notu:
Terazi gibi düşün: Sol tarafta +6 fazlalık var.
Eşitlik bozulmasın diye iki taraftan da 6 çıkarırız.
Solda 2x + 6 - 6 = 2x kalır.
Sağda 14 - 6 = 8 olur.
```

**İngilizce (YDS):**
```text
Soru: Although the new method is costly, it _____ significant time in clinical trials.
İpucu: "Although" zıtlık bağlacıdır; pahalı olmasına rağmen olumlu bir sonuç beklenir.
Cevap: C — "saves" (tasarruf sağlar), maliyet dezavantajıyla anlamlı zıtlık kurar.
A) delays → geciktirmek, zıtlık yerine olumsuz anlam verir.
B) ignores → görmezden gelmek, "significant time" ile uyuşmaz.
D) requires → gerektirmek, olumlu bir kazanım ifade etmez.
E) wastes → boşa harcamak, "Although" yapısına ters düşer.
significant: önemli, kayda değer
clinical trial: klinik deney
costly: maliyetli
```

### `SymbolNormalizer` (Ekranda Korunur, Yalnızca TTS Kopyasında Dönüştürülür)
| Ekranda / Panoda | TTS Seslendirme Metni |
|---|---|
| `×` | ` çarpı ` |
| `÷` | ` bölü ` |
| `²` / `³` | ` kare ` / ` küp ` |
| `√` | ` karekök ` |
| `→` | `, yani ` |
| `≠` / `≤` / `≥` | ` eşit değildir ` / ` küçük eşittir ` / ` büyük eşittir ` |
| `°` / `π` | ` derece ` / ` pi ` |
| `A)` .. `E)` | `A şıkkı, ` .. `E şıkkı, ` |
| `=` | ` eşittir ` |

*Cümle bölme kuralı:* Tampon öncelikle `\n` karakterinde TTS'ye gönderilir (`vb.`, `örn.`, `Dr.` veya `3.14` gibi kısaltma/ondalık noktalarında erken kesilme önlenir). 180 karakteri aşan satırlar yalnızca `, ` veya `; ` üzerinden bölünür.

---

## 11. Gizlilik, Güvenlik ve İzin Minimumu

* **Sıfır görsel saklama:** Bitmap/JPEG yalnızca RAM'de yaşar; kart açıkken *"Görseli de ekle"* seçeneği için geçici olarak bellekte tutulur, pencere kapanınca veya yeni soru seçilince ilk çözüm, tüm `Hoca Notu:` metinleri ve `ImageJpeg` baytları `fill(0)` + `recycle()` ile anında silinir. Manifest'te `allowBackup="false"`.
* **İstenen izinler (yalnızca gerekli olanlar):** `SYSTEM_ALERT_WINDOW` (kullanıcı onaylı), `INTERNET` (normal izin). `BIND_ACCESSIBILITY_SERVICE` kullanıcıya sorulan bir izin değildir; servisin manifest deklarasyonunda kullanılan imza seviyesi bir korumadır — erişilebilirlik servisi kullanıcı tarafından Ayarlar'dan elle açılır.
* **İstenmeyen izinler:** Depolama, Galeri/Medya, Konum, Rehber, Kamera *(v3.2'de sesle sorma eklenmedikçe Mikrofon izni de istenmez)*.
* **API anahtar güvenliği:** Git/kaynak koduna yazılmaz; Ayarlar'dan girilip `EncryptedSharedPreferences` / Android Keystore içinde saklanır. Sağlayıcı panelinde **aylık harcama limiti (hard cap)** tanımlanması zorunlu kurulum adımıdır. Logcat'e görüntü baytları, API anahtarı veya soru metni yazılmaz.

---

## 12. 30 Soruluk Doğrulama, QA ve Benchmark Protokolü

**Test Seti (Galaxy Tab S9, Wi-Fi, Samsung Notes içinde gerçek PDF + el yazısı):**  
10 YDS/YDT (iki sütunlu, 3'ü önceki sayfa paragraflı, 2'si el yazısı işaretli) + 10 Matematik/Geometri (5 işlem, 3 kesir/üs/kök, 2 şekilli) + 5 Fen (3 sayısal, 2 görselli) + 5 Sözel/Paragraf.

| Metrik | Geçme Eşiği | Ölçüm Yöntemi |
|---|---|---|
| Hız p50 (kalem kalktı → ilk token) | **≤ 1,1 sn** | Mikro telemetri logu (medyan) |
| Hız p90 (kalem kalktı → ilk ses) | **≤ 2,2 sn** | Mikro telemetri logu |
| Hocaya Sor p50 TTFT (metin-only) | **≤ 0,9 sn** | 10 takip sorusunun medyanı (5 satır bazlı + 5 çip/metin) |
| Satır bazlı etkileşim | **1 ek dokunuş** | Satıra dokun → "Bu adımı aç" ile yazmadan yanıt akışı |
| Doğruluk (`Hızlı Vites`) | **≥ 26 / 30** (YDS ≥ 9/10) | Cevap anahtarı kıyaslaması |
| Doğruluk (`Derin Çöz`) | **≥ 28 / 30** | Hızlı vitesin kaçırdığı sorularda ikinci koşu |
| Kopyalama temizliği | **30 / 30** | Samsung Notes'a yapıştırınca (`Hoca Notu:` dahil) `**`, `\frac`, `#`, tablo yok |
| Disk garantisi | **0 görüntü dosyası** | Test sonrası app data / cache / galeri kontrolü |
| Karartma sızıntısı | **0 / 30** | Yalnızca debug doğrulamasında parlaklık kontrolü |
| OCR vs JPEG (10 YDS sorusu) | OCR ≥ **300 ms** daha hızlı ve ≥ eşit doğruluk | Aynı 10 soruda A/B testi |

---

## 13. Riskler ve Azaltma Stratejileri

| Risk | Etki | Azaltma |
|---|---|---|
| `takeScreenshot()` karartmayı yakalar | Karanlık/okunaksız görsel | `alpha = 0f` + `Choreographer` 1–2 frame bekleme |
| Arka arkaya hızlı seçimde OS rate-limit | 2. istek hata verir | `INTERVAL_TIME_SHORT` yakalanıp 350 ms sonra tek retry |
| One UI servisi arka planda veya debug kurulumda kapatır | Buton kaybolur/yanıt vermez | "Pil: Kısıtlanmamış" yönlendirmesi + Hızlı Ayarlar karesinden tek tık uyandırma |
| Hızlı model ilk satırda yanlış şıkka kilitlenir | Yanlış şıkkı savunma | Önce ipucu/ilk işlem sonra cevap + tek tık `Derin Çöz` |
| Split Screen / yatay mod koordinat kayması | Yanlış bölge kırpılır | `rawX/rawY` + `WindowMetrics` + `DisplayCutout` + `coerceIn` |
| `Hocaya Sor`'da geometri şekli eksik kalır | Eksik takip açıklaması | Çekmecede tek tık *"Görseli de ekle"* anahtarı |
| Arka arkaya takip sorusunda eski yanıt karışır | Ekranda/seste çakışma | Monoton `requestId` + `Call.cancel()` + TTS kuyruk temizliği |
| Android Türkçe TTS robotik/yavaş kalır | Dinleme yorgunluğu | `WarmTtsEngine` soyutlamasıyla ileride bulut TTS adaptörü takabilme |
| Beklenmeyen API maliyeti | Bütçe aşımı | Sağlayıcı hard cap + JPEG/OCR + kısa prompt + metin-only takip + Prompt Caching |
| El yazısı karalamasının harfleri örtmesi | OCR/model hatası | `İ` modunda sezgisel bulanık/boş çıktı ölçütlerinde otomatik JPEG fallback + `CORE` karalama kuralı |

---

## 14. Geliştirme Yol Haritası ve Çıkış Kapıları (DoD)

* **Faz 0 — CLI Kurulum & Çekirdek Kanıt:** JDK + Command-line Tools + `adb` + `scrcpy` kurulumu; minimal `AccessibilityService` + `TileService` + canlı karartmalı dikdörtgen seçim + `Choreographer` RAM kırpma.  
  *DoD:* Samsung Notes açıkken karartmasız temiz kırpma ve diske 0 dosya (dikey, yatay, Split Screen).
* **Faz 1 — Hızlı Uçtan Uca Döngü:** OkHttp Keep-Alive + `AiProvider` (1. sağlayıcı) + `[CORE] + [MOD_MAT / MOD_ING]` + Compose yüzen kart + kopyalama + iptal + mikro telemetri.  
  *DoD:* Kalem kalktı → ilk token ≤ 1,5 sn (10 deneme ortalaması).
* **Faz 2 — Ses, Modüller, Hibrit OCR & Hocaya Sor:** `WarmTtsEngine` + `SymbolNormalizer` + bundled ML Kit OCR + 5 modül rozeti + **Bağlam Tut** + **Derin Çöz** + **Başka Dersle Çöz** + **"Anlamadığın yeri sor"** çekmecesi + satır bazlı **"Bu adımı aç"** + `Hoca Notu:` kopyalama.  
  *DoD:* İlk ses 1. satırla başlar, matematik sembolleri doğal okunur, OCR fallback ve metin-only takip (≤ 0,9 sn TTFT) sorunsuz çalışır.
* **Faz 3 — 30 Soruluk QA & Optimizasyon:** Bölüm 12 test setini koşma; OCR vs JPEG, `Hocaya Sor` ve Gemini vs Claude A/B testi; prompt ve JPEG ince ayarı; 4+ saat kesintisiz One UI pil testi.  
  *DoD:* Tüm geçme eşikleri yeşil.
* **Faz 4 — Opsiyonel Genişlemeler (v3.2):** Metin tabanlı yanlışlar defteri (Room), kelime kartı dışa aktarma, **Hocaya Sor** için sesle giriş (`SpeechRecognizer`).

---

## 15. Başlangıcı Bloklamayan Son 4 Açık Parametre

1. **Varsayılan Birincil Sağlayıcı:** Gemini Flash/Lite sınıfı vs Claude Haiku sınıfı — Faz 1'de mevcut anahtar/bütçe tercihine göre biri bağlanır, Faz 3'teki 30 soruluk testle kalıcı varsayılan seçilir.
2. **İngilizce Modülü OCR Fallback Eşiği:** ML Kit güven skoru vermediği için başlangıç hipotezi sezgiseldir: karakter yoğunluğu beklenenin `< %50`si veya alfanumerik dışı oran `> %30` ise fallback; gerçek YDS PDF'leriyle kalibre edilir.
3. **Timeout Değerleri:** Timeout'un kapsamı nettir — **bağlantı + ilk token (TTFT) timeout'u** Hızlı Vites ve metin-only takip için `6 sn`, Derin Vites için `20 sn`. Akış başladıktan sonra token'lar arası boşluk (stall) timeout'u ayrıca `10 sn`'dir; toplam akış süresi sınırlanmaz.
4. **Cihaz TTS Motoru:** Tab S9'daki Samsung TTS vs Google Speech Services Türkçe sesi yan yana dinlenip varsayılan seçilir.

