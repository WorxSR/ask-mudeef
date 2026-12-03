package com.example.ui.util

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import java.util.Locale

class MudeefVoiceSpeaker(context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var isReady = false
    private var pendingSpeak: Triple<String, String, Boolean>? = null

    var speakingMessageId by mutableStateOf<String?>(null)
        private set

    init {
        val appContext = context.applicationContext
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isReady = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post { speakingMessageId = utteranceId }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            if (speakingMessageId == utteranceId) speakingMessageId = null
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            if (speakingMessageId == utteranceId) speakingMessageId = null
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        mainHandler.post {
                            if (speakingMessageId == utteranceId) speakingMessageId = null
                        }
                    }
                })
                pendingSpeak?.let { (id, txt, ar) ->
                    pendingSpeak = null
                    speak(id, txt, ar)
                }
            }
        }
    }

    fun speak(messageId: String, rawText: String, preferArabic: Boolean) {
        val cleaned = cleanTextForSpeech(rawText)
        if (cleaned.isBlank()) return

        if (speakingMessageId == messageId) {
            stop()
            return
        }

        if (!isReady) {
            pendingSpeak = Triple(messageId, cleaned, preferArabic)
            return
        }

        val engine = tts ?: return
        val hasArabic = cleaned.any { it in '\u0600'..'\u06FF' }
        val targetLocale = if (hasArabic || preferArabic) Locale.forLanguageTag("ar") else Locale.US
        val langResult = engine.setLanguage(targetLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(if (hasArabic) Locale.forLanguageTag("ar-SA") else Locale.US)
        }
        speakingMessageId = messageId
        engine.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, messageId)
    }

    fun stop() {
        pendingSpeak = null
        tts?.stop()
        speakingMessageId = null
    }

    fun shutdown() {
        pendingSpeak = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        speakingMessageId = null
    }

    companion object {
        fun cleanTextForSpeech(raw: String): String {
            return raw
                .replace(Regex("https?://\\S+"), "")
                .replace(Regex("[*_`#>\\[\\]]"), " ")
                .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), " ")
                .replace(Regex("[✅🌿🛒💳🛋️🍕☕✨🏷️🔍🗑️📦📷🎙️🔊]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }
}

class VoiceInputController(
    var isListening: Boolean,
    val startOrStop: () -> Unit,
)

@Composable
fun rememberMudeefVoiceSpeaker(): MudeefVoiceSpeaker {
    val context = LocalContext.current
    val speaker = remember { MudeefVoiceSpeaker(context) }
    DisposableEffect(speaker) {
        onDispose { speaker.shutdown() }
    }
    return speaker
}

@Composable
fun rememberVoiceInputController(
    preferArabic: Boolean,
    onPartialResult: (String) -> Unit,
    onFinalResult: (String) -> Unit,
    onErrorMessage: (String) -> Unit,
): VoiceInputController {
    val context = LocalContext.current
    val latestArabic by rememberUpdatedState(preferArabic)
    val latestPartial by rememberUpdatedState(onPartialResult)
    val latestFinal by rememberUpdatedState(onFinalResult)
    val latestError by rememberUpdatedState(onErrorMessage)

    var isListening by remember { mutableStateOf(false) }
    val speechRecognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        } else {
            null
        }
    }

    val intentFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        isListening = false
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotEmpty()) {
                latestFinal(spoken)
            }
        }
    }

    val buildSpeechIntent: () -> Intent = {
        val langTag = if (latestArabic) "ar-KW" else "en-US"
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                if (latestArabic) "تحدث الآن مع مُضيف…" else "Speak to Mudeef…",
            )
        }
    }

    val launchVoiceNow: () -> Unit = {
        val recognizer = speechRecognizer
        if (recognizer != null) {
            isListening = true
            runCatching {
                recognizer.startListening(buildSpeechIntent())
            }.onFailure {
                isListening = false
                runCatching {
                    isListening = true
                    intentFallbackLauncher.launch(buildSpeechIntent())
                }.onFailure {
                    isListening = false
                    latestError(
                        if (latestArabic) "التعرف الصوتي غير متاح على هذا الجهاز."
                        else "Voice recognition is unavailable on this device.",
                    )
                }
            }
        } else {
            runCatching {
                isListening = true
                intentFallbackLauncher.launch(buildSpeechIntent())
            }.onFailure {
                isListening = false
                latestError(
                    if (latestArabic) "التعرف الصوتي غير متاح على هذا الجهاز."
                    else "Voice recognition is unavailable on this device.",
                )
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            launchVoiceNow()
        } else {
            latestError(
                if (latestArabic) "يرجى السماح بصلاحية الميكروفون للتحدث الصوتي."
                else "Please allow Microphone permission to use voice chat.",
            )
        }
    }

    DisposableEffect(speechRecognizer) {
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isListening = false
            }

            override fun onError(error: Int) {
                isListening = false
                if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                    runCatching { speechRecognizer.cancel() }
                } else if (error != SpeechRecognizer.ERROR_CLIENT && error != SpeechRecognizer.ERROR_NO_MATCH) {
                    latestError(
                        if (latestArabic) "لم يتم التقاط الصوت بوضوح، حاول مرة أخرى."
                        else "Could not capture speech clearly. Please try again.",
                    )
                }
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                val spoken = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (spoken.isNotEmpty()) {
                    latestFinal(spoken)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotEmpty()) {
                    latestPartial(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        onDispose {
            runCatching { speechRecognizer?.destroy() }
        }
    }

    return VoiceInputController(
        isListening = isListening,
        startOrStop = {
            if (isListening) {
                isListening = false
                runCatching { speechRecognizer?.stopListening() }
            } else {
                val hasPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (hasPermission) {
                    launchVoiceNow()
                } else {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        },
    )
}

