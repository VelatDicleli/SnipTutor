package com.kalemleciz.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kalemleciz.ai.SubjectModule
import com.kalemleciz.ai.StudyTopic
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "kalemleciz_prefs")

class AppPreferences(private val context: Context) {

    data class Snapshot(
        val module: SubjectModule = SubjectModule.OTO,
        val provider: String = PROVIDER_GEMINI,
        val fastModelId: String = DEFAULT_GEMINI_FAST,
        val deepModelId: String = DEFAULT_GEMINI_DEEP,
        val ttsAutoRead: Boolean = true,
        val teachingMarks: Boolean = true,
        val memoryEnabled: Boolean = false,
        val topics: Map<StudyTopic, Int> = emptyMap(),
        val ttsSpeed: Float = 1.0f,
        val showEverywhere: Boolean = false,
        val filteredPackages: Set<String> = setOf("com.samsung.android.app.notes"),
        val buttonAlpha: Float = 0.85f,
        val telemetryEnabled: Boolean = true,
        val keepColorMarks: Boolean = false,
        val manualImageMode: Boolean = false, // OCR/Image manual override: true = force JPEG
        val ttsEngine: String = TTS_EDGE
    )

    suspend fun snapshot(): Snapshot = snapshots.first()

    val snapshots = context.dataStore.data.map { prefs ->
        Snapshot(
            module = prefs[KEY_MODULE]?.let { runCatching { SubjectModule.valueOf(it) }.getOrNull() } ?: SubjectModule.OTO,
            provider = prefs[KEY_PROVIDER] ?: PROVIDER_GEMINI,
            fastModelId = prefs[KEY_FAST_MODEL] ?: defaultFastModel(prefs[KEY_PROVIDER] ?: PROVIDER_GEMINI),
            deepModelId = prefs[KEY_DEEP_MODEL] ?: defaultDeepModel(prefs[KEY_PROVIDER] ?: PROVIDER_GEMINI),
            ttsAutoRead = prefs[KEY_TTS_AUTO] ?: true,
            teachingMarks = prefs[KEY_MARKS] ?: true,
            memoryEnabled = prefs[KEY_MEMORY] ?: false,
            topics = topicKeys.mapValues { prefs[it.value] ?: 0 }.filterValues { it > 0 },
            ttsSpeed = prefs[KEY_TTS_SPEED] ?: 1.0f,
            showEverywhere = prefs[KEY_SHOW_EVERYWHERE] ?: false,
            filteredPackages = prefs[KEY_FILTERED_PACKAGES]?.split(",")?.filter { it.isNotBlank() }?.toSet()
                ?: setOf("com.samsung.android.app.notes"),
            buttonAlpha = prefs[KEY_BUTTON_ALPHA] ?: 0.85f,
            telemetryEnabled = prefs[KEY_TELEMETRY] ?: true,
            keepColorMarks = prefs[KEY_KEEP_COLOR] ?: false,
            manualImageMode = prefs[KEY_MANUAL_IMAGE] ?: false,
            ttsEngine = prefs[KEY_TTS_ENGINE] ?: TTS_EDGE
        )
    }

    val moduleFlow = context.dataStore.data.map { prefs ->
        prefs[KEY_MODULE]?.let { runCatching { SubjectModule.valueOf(it) }.getOrNull() } ?: SubjectModule.OTO
    }

    suspend fun setModule(module: SubjectModule) {
        context.dataStore.edit { it[KEY_MODULE] = module.name }
    }

    suspend fun setProvider(provider: String) {
        context.dataStore.edit {
            it[KEY_PROVIDER] = provider
            // when the provider changes, also change the model defaults
            it[KEY_FAST_MODEL] = defaultFastModel(provider)
            it[KEY_DEEP_MODEL] = defaultDeepModel(provider)
        }
    }

    suspend fun setModels(fast: String, deep: String) {
        context.dataStore.edit {
            it[KEY_FAST_MODEL] = fast
            it[KEY_DEEP_MODEL] = deep
        }
    }

    suspend fun setTtsAutoRead(value: Boolean) = context.dataStore.edit { it[KEY_TTS_AUTO] = value }.let { }
    suspend fun setTeachingMarks(value: Boolean) = context.dataStore.edit { it[KEY_MARKS] = value }.let { }
    suspend fun setMemoryEnabled(value: Boolean) {
        context.dataStore.edit { it[KEY_MEMORY] = value }
    }

    suspend fun rememberDifficulty(topic: StudyTopic) {
        context.dataStore.edit { prefs ->
            if (prefs[KEY_MEMORY] != true) return@edit
            val key = topicKeys.getValue(topic)
            prefs[key] = ((prefs[key] ?: 0) + 1).coerceAtMost(999)
        }
    }

    suspend fun forgetTopics(topics: Collection<StudyTopic>) {
        context.dataStore.edit { prefs -> topics.forEach { prefs.remove(topicKeys.getValue(it)) } }
    }
    suspend fun setTtsSpeed(value: Float) = context.dataStore.edit { it[KEY_TTS_SPEED] = value }.let { }
    suspend fun setShowEverywhere(value: Boolean) = context.dataStore.edit { it[KEY_SHOW_EVERYWHERE] = value }.let { }
    suspend fun setButtonAlpha(value: Float) = context.dataStore.edit { it[KEY_BUTTON_ALPHA] = value }.let { }
    suspend fun setTelemetry(value: Boolean) = context.dataStore.edit { it[KEY_TELEMETRY] = value }.let { }
    suspend fun setKeepColorMarks(value: Boolean) = context.dataStore.edit { it[KEY_KEEP_COLOR] = value }.let { }
    suspend fun setManualImageMode(value: Boolean) = context.dataStore.edit { it[KEY_MANUAL_IMAGE] = value }.let { }
    suspend fun setTtsEngine(value: String) = context.dataStore.edit { it[KEY_TTS_ENGINE] = value }.let { }

    suspend fun setFilteredPackages(packages: Set<String>) {
        context.dataStore.edit { it[KEY_FILTERED_PACKAGES] = packages.joinToString(",") }
    }

    companion object {
        const val PROVIDER_GEMINI = "gemini"
        const val PROVIDER_CLAUDE = "claude"
        const val DEFAULT_GEMINI_FAST = "gemini-3.1-flash-lite"
        const val DEFAULT_GEMINI_DEEP = "gemini-3.1-pro-preview"
        const val DEFAULT_CLAUDE_FAST = "claude-haiku-4-5"
        const val DEFAULT_CLAUDE_DEEP = "claude-sonnet-4-5"

        fun defaultFastModel(provider: String) =
            if (provider == PROVIDER_CLAUDE) DEFAULT_CLAUDE_FAST else DEFAULT_GEMINI_FAST

        fun defaultDeepModel(provider: String) =
            if (provider == PROVIDER_CLAUDE) DEFAULT_CLAUDE_DEEP else DEFAULT_GEMINI_DEEP

        private val KEY_MODULE = stringPreferencesKey("module")
        private val KEY_PROVIDER = stringPreferencesKey("provider")
        private val KEY_FAST_MODEL = stringPreferencesKey("fast_model")
        private val KEY_DEEP_MODEL = stringPreferencesKey("deep_model")
        private val KEY_TTS_AUTO = booleanPreferencesKey("tts_auto")
        private val KEY_MARKS = booleanPreferencesKey("teaching_marks")
        private val KEY_MEMORY = booleanPreferencesKey("memory_enabled")
        private val topicKeys = StudyTopic.entries.associateWith { intPreferencesKey("difficulty_${it.name}") }
        private val KEY_TTS_SPEED = floatPreferencesKey("tts_speed")
        private val KEY_SHOW_EVERYWHERE = booleanPreferencesKey("show_everywhere")
        private val KEY_FILTERED_PACKAGES = stringPreferencesKey("filtered_packages")
        private val KEY_BUTTON_ALPHA = floatPreferencesKey("button_alpha")
        private val KEY_TELEMETRY = booleanPreferencesKey("telemetry")
        private val KEY_KEEP_COLOR = booleanPreferencesKey("keep_color")
        private val KEY_MANUAL_IMAGE = booleanPreferencesKey("manual_image")
        private val KEY_TTS_ENGINE = stringPreferencesKey("tts_engine")

        const val TTS_DEVICE = "device"
        const val TTS_GEMINI = "gemini"
        const val TTS_EDGE = "edge"
    }
}
