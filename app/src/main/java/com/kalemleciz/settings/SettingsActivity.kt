package com.kalemleciz.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kalemleciz.BuildConfig
import com.kalemleciz.ai.AiRequest
import com.kalemleciz.service.StudyAccessibilityService
import com.kalemleciz.ui.InkColors
import com.kalemleciz.ui.InkMaterialTheme
import com.kalemleciz.ui.InkShapes
import kotlinx.coroutines.launch

class SettingsActivity : ComponentActivity() {

    private lateinit var prefs: AppPreferences
    private lateinit var keyStore: SecureKeyStore
    private val uiRefresh = mutableStateOf(0)
    private val maskSecretsTick = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.filterTouchesWhenObscured = true
        prefs = AppPreferences(this)
        keyStore = SecureKeyStore(this)

        // first-run convenience: keys from secrets.properties are added to empty fields
        if (!keyStore.hasApiKey(AppPreferences.PROVIDER_GEMINI) && BuildConfig.PRESEED_GEMINI_KEY.isNotBlank()) {
            keyStore.saveApiKey(AppPreferences.PROVIDER_GEMINI, BuildConfig.PRESEED_GEMINI_KEY)
        }
        if (!keyStore.hasApiKey(AppPreferences.PROVIDER_CLAUDE) && BuildConfig.PRESEED_CLAUDE_KEY.isNotBlank()) {
            keyStore.saveApiKey(AppPreferences.PROVIDER_CLAUDE, BuildConfig.PRESEED_CLAUDE_KEY)
        }

        setContent {
            InkMaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = InkColors.Background
                ) {
                    SettingsScreen(
                        prefs = prefs,
                        keyStore = keyStore,
                        refreshTick = uiRefresh.value,
                        maskTick = maskSecretsTick.value,
                        onSecureWindowChanged = { secure ->
                            if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                            else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        }
                    )
                }
            }
        }
    }

    override fun onPause() {
        maskSecretsTick.value += 1
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        // recomposition is triggered to reflect permission state changes
        uiRefresh.value += 1
    }
}

@Composable
fun SettingsScreen(
    prefs: AppPreferences,
    keyStore: SecureKeyStore,
    refreshTick: Int,
    maskTick: Int = 0,
    onSecureWindowChanged: (Boolean) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val context = androidx.compose.ui.platform.LocalContext.current

    var snap by remember { mutableStateOf(AppPreferences.Snapshot()) }
    var geminiKey by remember { mutableStateOf(keyStore.getApiKey(AppPreferences.PROVIDER_GEMINI) ?: "") }
    var claudeKey by remember { mutableStateOf(keyStore.getApiKey(AppPreferences.PROVIDER_CLAUDE) ?: "") }
    var geminiDirty by remember { mutableStateOf(false) }
    var claudeDirty by remember { mutableStateOf(false) }
    var geminiRevealed by remember(maskTick) { mutableStateOf(false) }
    var claudeRevealed by remember(maskTick) { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(geminiRevealed, claudeRevealed) {
        onSecureWindowChanged(geminiRevealed || claudeRevealed)
    }

    val accessibilityOn = remember(refreshTick) { StudyAccessibilityService.isRunning() }
    val overlayOn = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val batteryOn = remember(refreshTick) { isBatteryUnrestricted(context) }
    val readyCount = listOf(accessibilityOn, overlayOn, batteryOn).count { it }
    val allReady = readyCount == 3

    androidx.compose.runtime.LaunchedEffect(Unit) {
        prefs.snapshots.collect { snap = it }
    }

    val isWideScreen = LocalConfiguration.current.screenWidthDp >= 600
    val horizontalInset = if (isWideScreen) 64.dp else 18.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(horizontal = horizontalInset, vertical = 18.dp)
        ) {
            HeroCard(
                allReady = allReady,
                readyCount = readyCount,
                serviceAttached = StudyAccessibilityService.instance != null,
                onTestButton = { StudyAccessibilityService.instance?.controller?.toggleButton() }
            )

            Spacer(Modifier.height(14.dp))

            SectionCard(
                title = "Kurulum",
                subtitle = if (allReady) "Her şey hazır" else "$readyCount/3 adım tamam"
            ) {
                PermissionRow(
                    title = "Erişilebilirlik servisi",
                    detail = "Ekran seçimi ve soru yakalama için gerekli",
                    active = accessibilityOn,
                    buttonLabel = "Ayarları aç"
                ) {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                }
                PermissionRow(
                    title = "Üstte gösterme izni",
                    detail = "Sor butonu ve hoca kartı için gerekli",
                    active = overlayOn,
                    buttonLabel = "İzin ver"
                ) {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                PermissionRow(
                    title = "Pil: kısıtlanmamış",
                    detail = "Arka plan hazır bekletme için önerilir",
                    active = batteryOn,
                    buttonLabel = "Pil ayarını aç"
                ) {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
                Text(
                    "Sonra Hızlı Ayarlar paneline 'Sor Butonu' karesini ekle ve bir kez dokun.",
                    color = InkColors.TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(top = 7.dp)
                )
            }

            SectionCard(
                title = "Zeka",
                subtitle = "Sağlayıcı, anahtarlar ve model vitesleri"
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProviderChip("Gemini", snap.provider == AppPreferences.PROVIDER_GEMINI) {
                        scope.launch {
                            prefs.setProvider(AppPreferences.PROVIDER_GEMINI)
                            snap = prefs.snapshot()
                        }
                    }
                    Spacer(Modifier.padding(4.dp))
                    ProviderChip("Claude", snap.provider == AppPreferences.PROVIDER_CLAUDE) {
                        scope.launch {
                            prefs.setProvider(AppPreferences.PROVIDER_CLAUDE)
                            snap = prefs.snapshot()
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))

                SecretKeyField(
                    label = "Gemini API anahtarı",
                    value = geminiKey,
                    saved = keyStore.hasApiKey(AppPreferences.PROVIDER_GEMINI),
                    dirty = geminiDirty,
                    revealed = geminiRevealed,
                    onRevealedChange = { geminiRevealed = it },
                    onSave = {
                        keyStore.saveApiKey(AppPreferences.PROVIDER_GEMINI, geminiKey.trim())
                        geminiKey = geminiKey.trim()
                        geminiDirty = false
                    },
                    onClear = {
                        keyStore.clearApiKey(AppPreferences.PROVIDER_GEMINI)
                        geminiKey = ""
                        geminiDirty = false
                        geminiRevealed = false
                    }
                ) { newValue ->
                    geminiKey = newValue
                    geminiDirty = true
                }
                SecretKeyField(
                    label = "Claude API anahtarı",
                    value = claudeKey,
                    saved = keyStore.hasApiKey(AppPreferences.PROVIDER_CLAUDE),
                    dirty = claudeDirty,
                    revealed = claudeRevealed,
                    onRevealedChange = { claudeRevealed = it },
                    onSave = {
                        keyStore.saveApiKey(AppPreferences.PROVIDER_CLAUDE, claudeKey.trim())
                        claudeKey = claudeKey.trim()
                        claudeDirty = false
                    },
                    onClear = {
                        keyStore.clearApiKey(AppPreferences.PROVIDER_CLAUDE)
                        claudeKey = ""
                        claudeDirty = false
                        claudeRevealed = false
                    }
                ) { newValue ->
                    claudeKey = newValue
                    claudeDirty = true
                }

                var advancedOpen by remember { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 5.dp)
                        .clickable { advancedOpen = !advancedOpen }
                        .defaultMinSize(minHeight = 44.dp)
                ) {
                    Text(
                        "Gelişmiş model ayarları",
                        color = InkColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        if (advancedOpen) "Küçült" else "Aç",
                        color = InkColors.Highlighter,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (advancedOpen) {
                    var fastModel by remember(snap.fastModelId) { mutableStateOf(snap.fastModelId) }
                    var deepModel by remember(snap.deepModelId) { mutableStateOf(snap.deepModelId) }
                    KeyField("Hızlı vites model ID", fastModel) { newValue ->
                        fastModel = newValue
                        if (AiRequest.isValidModelId(newValue) && AiRequest.isValidModelId(deepModel.trim())) {
                            scope.launch { prefs.setModels(newValue, deepModel.trim()) }
                        }
                    }
                    KeyField("Derin vites model ID", deepModel) { newValue ->
                        deepModel = newValue
                        if (AiRequest.isValidModelId(fastModel.trim()) && AiRequest.isValidModelId(newValue)) {
                            scope.launch { prefs.setModels(fastModel.trim(), newValue) }
                        }
                    }
                    Text(
                        "Varsayılanlar sağlayıcı değişiminde sıfırlanır. Model adını bilmiyorsan bu bölümü değiştirme.",
                        color = InkColors.TextMuted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
            }

            SectionCard(
                title = "Öğrenci hafızası",
                subtitle = "İsteğe bağlı"
            ) {
                Text("Kartta Zorlandım’a dokunup konuyu seç. Cihazda yalnız konu ve sayaç tutulur. Açıkken konu adları önem sırasıyla yapay zekâ sağlayıcına gönderilir. Kapatmak kayıtları silmez.",
                    color = InkColors.TextMuted, fontSize = 12.sp)
                ToggleRow("Anlatımı bana uyarla", snap.memoryEnabled) {
                    scope.launch { prefs.setMemoryEnabled(it) }
                }
                snap.topics.entries.sortedByDescending { it.value }.forEach { (topic, count) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${topic.label} · $count", modifier = Modifier.weight(1f), color = InkColors.TextPrimary)
                        TextButton(onClick = {
                            scope.launch { prefs.forgetTopics(listOf(topic)) }
                        }) { Text("Unut") }
                    }
                }
                if (snap.topics.isNotEmpty()) {
                    var confirm by remember { mutableStateOf(false) }
                    TextButton(onClick = {
                        if (!confirm) confirm = true else scope.launch {
                            prefs.forgetTopics(snap.topics.keys)
                            confirm = false
                        }
                    }) { Text(if (confirm) "Tüm konuları silmeyi onayla" else "Hafızayı temizle") }
                }
            }

            SectionCard(
                title = "Ses ve çalışma davranışı",
                subtitle = "Hoca nasıl konuşsun, buton nerede görünsün?"
            ) {
                ToggleRow("Her uygulamada göster", snap.showEverywhere) {
                    scope.launch { prefs.setShowEverywhere(it); snap = prefs.snapshot() }
                }
                if (!snap.showEverywhere) {
                    StudyAppsSelector(
                        selectedPackages = snap.filteredPackages,
                        onTogglePackage = { pkg ->
                            val next = if (pkg in snap.filteredPackages) {
                                (snap.filteredPackages - pkg).ifEmpty { setOf(pkg) }
                            } else {
                                snap.filteredPackages + pkg
                            }
                            scope.launch { prefs.setFilteredPackages(next) }
                        }
                    )
                }
                ButtonAlphaRow(
                    alpha = snap.buttonAlpha,
                    onAlphaChange = { value ->
                        scope.launch { prefs.setButtonAlpha(value) }
                    }
                )
                ToggleRow("Otomatik sesli okuma", snap.ttsAutoRead) {
                    scope.launch { prefs.setTtsAutoRead(it); snap = prefs.snapshot() }
                }
                ToggleRow("Sorunun üzerinde işaretle", snap.teachingMarks) {
                    scope.launch { prefs.setTeachingMarks(it) }
                }
                Text("Sesli sor, Android’in konuşma tanıma hizmetini açar. Hizmet ağ kullanabilir. Tanınan metin hocaya gönderilir.",
                    color = InkColors.TextMuted, fontSize = 12.sp)

                Spacer(Modifier.height(8.dp))
                Text(
                    "Ses motoru",
                    color = InkColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 5.dp)
                )
                VoiceEngineOption(
                    title = "Edge doğal ses",
                    detail = "Ücretsiz · anahtar gerektirmez · önerilen",
                    selected = snap.ttsEngine == AppPreferences.TTS_EDGE
                ) {
                    scope.launch { prefs.setTtsEngine(AppPreferences.TTS_EDGE); snap = prefs.snapshot() }
                }
                VoiceEngineOption(
                    title = "Gemini doğal ses",
                    detail = "En doğal · bulut · günlük kota",
                    selected = snap.ttsEngine == AppPreferences.TTS_GEMINI
                ) {
                    scope.launch { prefs.setTtsEngine(AppPreferences.TTS_GEMINI); snap = prefs.snapshot() }
                }
                VoiceEngineOption(
                    title = "Cihaz sesi",
                    detail = "Çevrimdışı · en hızlı ilk ses",
                    selected = snap.ttsEngine == AppPreferences.TTS_DEVICE
                ) {
                    scope.launch { prefs.setTtsEngine(AppPreferences.TTS_DEVICE); snap = prefs.snapshot() }
                }

                Spacer(Modifier.height(5.dp))
                ToggleRow("Mikro telemetri sayacı", snap.telemetryEnabled) {
                    scope.launch { prefs.setTelemetry(it); snap = prefs.snapshot() }
                }
                ToggleRow("Renkli el yazısı işaretlerini koru", snap.keepColorMarks) {
                    scope.launch { prefs.setKeepColorMarks(it); snap = prefs.snapshot() }
                }
            }

            Spacer(Modifier.height(8.dp))
            SectionCard(
                title = "Kullanım",
                subtitle = "4 adımda ilk soru"
            ) {
                UsageStep(1, "Hızlı Ayarlar paneline Sor Butonu karesini ekle.")
                UsageStep(2, "Kareye dokun veya yukarıdaki test butonuyla Sor butonunu aç.")
                UsageStep(3, "Butona dokun; alttaki çubuktan modu seçip S Pen ile soruyu köşeden köşeye çerçevele.")
                UsageStep(4, "Çözümde bir satıra dokunup adımı açabilir, kartı küçültebilir veya basılı tutarak satırı kopyalayabilirsin.")
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

private val STUDY_APP_PRESETS = listOf(
    "Samsung Notes" to "com.samsung.android.app.notes",
    "Chrome" to "com.android.chrome",
    "Samsung Internet" to "com.sec.android.app.sbrowser",
    "Drive / PDF" to "com.google.android.apps.docs",
    "Adobe Acrobat" to "com.adobe.reader",
    "Flexcil" to "com.flexcil.flexcilnote",
    "Xodo PDF" to "com.xodo.pdf.reader",
    "Goodnotes" to "com.goodnotes.android"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudyAppsSelector(
    selectedPackages: Set<String>,
    onTogglePackage: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .background(InkColors.SurfaceSoft, InkShapes.Panel)
            .padding(11.dp)
    ) {
        Text(
            "Sor butonunun görüneceği çalışma uygulamaları",
            color = InkColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 7.dp)
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            STUDY_APP_PRESETS.forEach { (label, pkg) ->
                val active = pkg in selectedPackages
                Surface(
                    color = if (active) InkColors.HighlighterSoft else InkColors.SurfaceRaised,
                    shape = InkShapes.Pill,
                    border = BorderStroke(
                        1.dp,
                        if (active) InkColors.Highlighter else InkColors.Outline.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier.clickable { onTogglePackage(pkg) }
                ) {
                    Text(
                        text = if (active) "✓ $label" else label,
                        color = if (active) InkColors.Highlighter else InkColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ButtonAlphaRow(alpha: Float, onAlphaChange: (Float) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Sor butonu görünürlüğü",
                color = InkColors.TextPrimary,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                "%${(alpha * 100).toInt()}",
                color = InkColors.Highlighter,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = alpha.coerceIn(0.35f, 1.0f),
            onValueChange = onAlphaChange,
            valueRange = 0.35f..1.0f,
            colors = SliderDefaults.colors(
                thumbColor = InkColors.Highlighter,
                activeTrackColor = InkColors.Highlighter,
                inactiveTrackColor = InkColors.SurfaceRaised
            )
        )
    }
}

private fun isBatteryUnrestricted(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

@Composable
private fun HeroCard(
    allReady: Boolean,
    readyCount: Int,
    serviceAttached: Boolean,
    onTestButton: () -> Unit
) {
    var feedbackText by remember { mutableStateOf<String?>(null) }

    Surface(
        color = Color.Transparent,
        shape = InkShapes.Card,
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                listOf(InkColors.Highlighter.copy(alpha = 0.38f), InkColors.Outline)
            )
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF202636), Color(0xFF171B26), Color(0xFF261E12))
                    )
                )
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Kalemle Çiz",
                        color = InkColors.TextPrimary,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        "Sessiz çalışma koçun",
                        color = InkColors.TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Surface(
                    color = if (allReady) InkColors.SuccessSurface else InkColors.HighlighterSoft,
                    shape = InkShapes.Pill,
                    border = BorderStroke(
                        1.dp,
                        if (allReady) InkColors.Success.copy(alpha = 0.45f) else InkColors.Highlighter.copy(alpha = 0.5f)
                    )
                ) {
                    Text(
                        if (allReady) "Çalışmaya hazır" else "$readyCount/3 hazır",
                        color = if (allReady) InkColors.Success else InkColors.Highlighter,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(Modifier.height(15.dp))
            Button(
                onClick = {
                    if (serviceAttached) {
                        onTestButton()
                        feedbackText = "Buton durumu değiştirildi — tabletin kenarına bak."
                    } else {
                        feedbackText = "Önce erişilebilirlik servisini aç; sonra test çalışır."
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = InkColors.Highlighter,
                    contentColor = InkColors.InkOnHighlighter
                ),
                shape = InkShapes.Pill,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Sor butonunu test et", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                feedbackText ?: if (!serviceAttached) {
                    "Erişilebilirlik servisi kapalıyken test butonu çalışmaz; önce kurulumu tamamla."
                } else {
                    "Servis hazırken bu buton Hızlı Ayarlar karesiyle aynı işi yapar."
                },
                color = if (serviceAttached) InkColors.TextSecondary else InkColors.Highlighter,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun SectionCard(title: String, subtitle: String, content: @Composable () -> Unit) {
    Surface(
        color = InkColors.Surface,
        shape = InkShapes.Card,
        border = BorderStroke(1.dp, InkColors.Outline.copy(alpha = 0.72f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    color = InkColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    subtitle,
                    color = InkColors.TextMuted,
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun PermissionRow(title: String, detail: String, active: Boolean, buttonLabel: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(29.dp)
                .background(
                    if (active) InkColors.SuccessSurface else InkColors.HighlighterSoft,
                    CircleShape
                )
        ) {
            Text(
                if (active) "✓" else "!",
                color = if (active) InkColors.Success else InkColors.Highlighter,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.padding(5.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = InkColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, color = InkColors.TextMuted, fontSize = 11.sp)
        }
        if (!active) {
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = InkColors.Highlighter,
                    contentColor = InkColors.InkOnHighlighter
                ),
                shape = InkShapes.Pill
            ) {
                Text(buttonLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ProviderChip(label: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (active) InkColors.Highlighter else InkColors.SurfaceRaised,
        shape = InkShapes.Pill,
        border = BorderStroke(
            1.dp,
            if (active) InkColors.Highlighter else InkColors.Outline.copy(alpha = 0.7f)
        ),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            label,
            color = if (active) InkColors.InkOnHighlighter else InkColors.TextSecondary,
            fontSize = 13.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun KeyField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, fontSize = 12.sp) },
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = InkColors.TextPrimary),
        shape = InkShapes.Panel,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    )
}

@Composable
private fun SecretKeyField(
    label: String,
    value: String,
    saved: Boolean,
    dirty: Boolean,
    revealed: Boolean,
    onRevealedChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    onClear: () -> Unit,
    onChange: (String) -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 3.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(label, fontSize = 12.sp) },
            singleLine = true,
            visualTransformation = if (revealed) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                Text(
                    if (revealed) "Gizle" else "Göster",
                    color = InkColors.Highlighter,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { onRevealedChange(!revealed) }
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                )
            },
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = InkColors.TextPrimary),
            shape = InkShapes.Panel,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, start = 3.dp, end = 3.dp)
        ) {
            Text(
                when {
                    dirty && value.trim().length <= 20 -> "Kaydedilmedi — anahtar çok kısa görünüyor"
                    dirty -> "Kaydedilmedi — Kaydet'e dokun"
                    saved -> "Kayıtlı • Android Keystore ile şifreli"
                    else -> "Henüz anahtar girilmedi"
                },
                color = when {
                    dirty -> InkColors.Highlighter
                    saved -> InkColors.Success
                    else -> InkColors.TextMuted
                },
                fontSize = 10.sp,
                modifier = Modifier.weight(1f)
            )
            if (saved || value.isNotEmpty()) {
                Text(
                    "Temizle",
                    color = InkColors.Error,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { onClear() }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                )
            }
            if (dirty) {
                val canSave = value.trim().length > 20
                Text(
                    "Kaydet",
                    color = if (canSave) InkColors.Highlighter else InkColors.TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable(enabled = canSave) { onSave() }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun VoiceEngineOption(
    title: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) InkColors.HighlighterSoft else InkColors.SurfaceRaised.copy(alpha = 0.55f),
        shape = InkShapes.Panel,
        border = BorderStroke(
            1.dp,
            if (selected) InkColors.Highlighter.copy(alpha = 0.55f) else InkColors.Outline.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clickable { onClick() }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(18.dp)
                    .background(
                        if (selected) InkColors.Highlighter else InkColors.Outline,
                        CircleShape
                    )
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(InkColors.InkOnHighlighter, CircleShape)
                    )
                }
            }
            Spacer(Modifier.padding(5.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = InkColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    detail,
                    color = if (selected) Color(0xFFD9CBA6) else InkColors.TextMuted,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun UsageStep(number: Int, text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(24.dp)
                .background(InkColors.HighlighterSoft, CircleShape)
        ) {
            Text(
                number.toString(),
                color = InkColors.Highlighter,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text,
            color = InkColors.TextSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(start = 9.dp)
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(vertical = 3.dp)
            .defaultMinSize(minHeight = 48.dp)
    ) {
        Text(label, color = InkColors.TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = InkColors.InkOnHighlighter,
                checkedTrackColor = InkColors.Highlighter,
                uncheckedThumbColor = InkColors.TextSecondary,
                uncheckedTrackColor = InkColors.SurfaceRaised,
                uncheckedBorderColor = InkColors.Outline
            )
        )
    }
}
