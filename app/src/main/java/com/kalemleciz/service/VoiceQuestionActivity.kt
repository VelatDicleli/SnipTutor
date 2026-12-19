package com.kalemleciz.service

import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

class VoiceQuestionActivity : ComponentActivity() {
    private val recognize = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val text = if (it.resultCode == RESULT_OK) {
            it.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        } else null
        complete(text)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Sorunu söyle. Tanınan metin hocaya gönderilecek.")
        }
        runCatching { recognize.launch(request) }.onFailure { complete(null, unavailable = true) }
    }

    private fun complete(text: String?, unavailable: Boolean = false) {
        StudyAccessibilityService.instance?.controller?.onVoiceResult(
            intent.getStringExtra("turn") ?: "", text, unavailable
        )
        finish()
    }
}
