package com.thewordjourney.app.audio

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.thewordjourney.app.data.db.BibleVerse
import com.thewordjourney.app.data.model.BibleCanon
import java.util.Locale
import java.util.UUID

enum class TtsMode {
    IDLE,
    SINGLE_VERSE,
    CONTINUOUS
}

data class KjvTtsUiState(
    val isInitialized: Boolean = false,
    val isAvailable: Boolean = true,
    val errorMessage: String? = null,
    val mode: TtsMode = TtsMode.IDLE,
    val isSpeaking: Boolean = false,
    val isPaused: Boolean = false,
    val currentVerse: BibleVerse? = null,
    val speechRate: Float = 1.0f,
    val queueIndex: Int = 0,
    val queueSize: Int = 0
) {
    val isBarVisible: Boolean get() = mode != TtsMode.IDLE && currentVerse != null

    val currentReferenceLabel: String
        get() = currentVerse?.let { v ->
            val book = BibleCanon.getById(v.bookId).name
            "$book ${v.chapterNumber}:${v.verseNumber}"
        }.orEmpty()
}

/**
 * Pure speech formatting helpers (easy to unit-test without Android TTS service).
 */
object KjvSpeechFormatter {
    val SUPPORTED_RATES = listOf(0.8f, 1.0f, 1.2f, 1.5f)

    fun formatVerse(
        bookName: String,
        chapterNumber: Int,
        verseNumber: Int,
        verseText: String,
        includeBookAndChapter: Boolean = true
    ): String {
        val cleanText = verseText.trim()
        return if (includeBookAndChapter) {
            "$bookName, chapter $chapterNumber, verse $verseNumber. $cleanText"
        } else {
            "Verse $verseNumber. $cleanText"
        }
    }

    fun nextRate(current: Float): Float {
        val idx = SUPPORTED_RATES.indexOfFirst { kotlin.math.abs(it - current) < 0.05f }
        return if (idx < 0) 1.0f else SUPPORTED_RATES[(idx + 1) % SUPPORTED_RATES.size]
    }
}

/**
 * Offline-first Android TextToSpeech controller for KJV Scripture.
 * Prefers local/offline English voices, explicitly disables network synthesis,
 * highlights the currently spoken verse, and cleanly shuts down on disposal.
 */
class KjvTtsController(
    context: Context
) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var queue: List<BibleVerse> = emptyList()
    private var pendingAction: (() -> Unit)? = null
    private var lastChapterSpokenKey: String? = null
    private var activeUtteranceId: String? = null
    private var isReleased = false

    var uiState by mutableStateOf(KjvTtsUiState())
        private set

    init {
        tts = try {
            TextToSpeech(appContext, this)
        } catch (e: Exception) {
            uiState = uiState.copy(
                isInitialized = true,
                isAvailable = false,
                errorMessage = "Text-to-Speech is unavailable on this device."
            )
            null
        }
    }

    override fun onInit(status: Int) {
        if (isReleased) return
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            post {
                uiState = uiState.copy(
                    isInitialized = true,
                    isAvailable = false,
                    errorMessage = "Could not initialize device Text-to-Speech engine."
                )
                pendingAction = null
            }
            return
        }

        val langRes = selectOfflineEnglishVoice(engine)
        if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
            post {
                uiState = uiState.copy(
                    isInitialized = true,
                    isAvailable = false,
                    errorMessage = "Install an offline English voice in Android Settings → Text-to-Speech to listen offline."
                )
                pendingAction = null
            }
            return
        }

        engine.setSpeechRate(uiState.speechRate)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (utteranceId != activeUtteranceId) return
                post {
                    uiState = uiState.copy(isSpeaking = true, isPaused = false, errorMessage = null)
                }
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId != activeUtteranceId) return
                post { handleUtteranceCompleted() }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId != activeUtteranceId) return
                post {
                    uiState = uiState.copy(
                        isSpeaking = false,
                        isPaused = false,
                        errorMessage = "Could not read verse aloud offline. Check installed device TTS voices."
                    )
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId != activeUtteranceId) return
                post {
                    uiState = uiState.copy(
                        isSpeaking = false,
                        isPaused = false,
                        errorMessage = "Could not read verse aloud offline (code $errorCode)."
                    )
                }
            }
        })

        post {
            uiState = uiState.copy(isInitialized = true, isAvailable = true, errorMessage = null)
            pendingAction?.invoke()
            pendingAction = null
        }
    }

    private fun selectOfflineEnglishVoice(engine: TextToSpeech): Int {
        val preferredLocales = listOf(Locale.getDefault(), Locale.UK, Locale.US, Locale.ENGLISH)
        val availableVoices = runCatching { engine.voices }.getOrNull().orEmpty()
        val offlineEnglish = availableVoices.firstOrNull { v ->
            v.locale.language.equals("en", ignoreCase = true) && !v.isNetworkConnectionRequired
        }
        if (offlineEnglish != null) {
            runCatching { engine.voice = offlineEnglish }
            return TextToSpeech.LANG_AVAILABLE
        }
        for (loc in preferredLocales) {
            if (!loc.language.equals("en", ignoreCase = true)) continue
            val res = engine.setLanguage(loc)
            if (res >= TextToSpeech.LANG_AVAILABLE) return res
        }
        return engine.setLanguage(Locale.US)
    }

    fun speakSingleVerse(verse: BibleVerse) {
        val action = {
            queue = listOf(verse)
            lastChapterSpokenKey = null
            uiState = uiState.copy(
                mode = TtsMode.SINGLE_VERSE,
                queueIndex = 0,
                queueSize = 1,
                currentVerse = verse,
                isPaused = false,
                errorMessage = null
            )
            speakAtIndex(0, includeHeader = true)
        }
        executeOrQueue(action)
    }

    fun speakTextSnippet(
        bookId: Int,
        chapterNumber: Int,
        verseNumber: Int,
        text: String
    ) {
        val synthetic = BibleVerse(
            id = bookId * 1_000_000 + chapterNumber * 1_000 + verseNumber,
            chapterCanonicalId = BibleCanon.chapterCanonicalId(bookId, chapterNumber),
            bookId = bookId,
            chapterNumber = chapterNumber,
            verseNumber = verseNumber,
            text = text
        )
        speakSingleVerse(synthetic)
    }

    fun startContinuousFrom(verses: List<BibleVerse>, startIndex: Int = 0) {
        if (verses.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, verses.lastIndex)
        val action = {
            queue = verses
            lastChapterSpokenKey = null
            uiState = uiState.copy(
                mode = TtsMode.CONTINUOUS,
                queueIndex = safeIdx,
                queueSize = verses.size,
                currentVerse = verses[safeIdx],
                isPaused = false,
                errorMessage = null
            )
            speakAtIndex(safeIdx, includeHeader = true)
        }
        executeOrQueue(action)
    }

    fun togglePauseResume() {
        if (uiState.mode == TtsMode.IDLE || queue.isEmpty()) return
        if (uiState.isSpeaking && !uiState.isPaused) {
            activeUtteranceId = null
            tts?.stop()
            uiState = uiState.copy(isSpeaking = false, isPaused = true)
        } else {
            uiState = uiState.copy(isPaused = false)
            speakAtIndex(uiState.queueIndex, includeHeader = false)
        }
    }

    fun nextVerse() {
        if (queue.isEmpty() || uiState.queueIndex >= queue.lastIndex) return
        val nextIdx = uiState.queueIndex + 1
        uiState = uiState.copy(queueIndex = nextIdx, currentVerse = queue[nextIdx], isPaused = false)
        speakAtIndex(nextIdx, includeHeader = false)
    }

    fun previousVerse() {
        if (queue.isEmpty() || uiState.queueIndex <= 0) return
        val prevIdx = uiState.queueIndex - 1
        uiState = uiState.copy(queueIndex = prevIdx, currentVerse = queue[prevIdx], isPaused = false)
        speakAtIndex(prevIdx, includeHeader = false)
    }

    fun cycleSpeechRate() {
        val rate = KjvSpeechFormatter.nextRate(uiState.speechRate)
        setSpeechRate(rate)
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.6f, 2.0f)
        tts?.setSpeechRate(clamped)
        uiState = uiState.copy(speechRate = clamped)
        if (uiState.isSpeaking && !uiState.isPaused && queue.isNotEmpty()) {
            speakAtIndex(uiState.queueIndex, includeHeader = false)
        }
    }

    fun stop() {
        activeUtteranceId = null
        pendingAction = null
        tts?.stop()
        lastChapterSpokenKey = null
        uiState = uiState.copy(
            mode = TtsMode.IDLE,
            isSpeaking = false,
            isPaused = false,
            currentVerse = null,
            queueIndex = 0,
            queueSize = 0
        )
    }

    fun clearError() {
        uiState = uiState.copy(errorMessage = null)
    }

    fun release() {
        isReleased = true
        activeUtteranceId = null
        pendingAction = null
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }

    private fun executeOrQueue(action: () -> Unit) {
        if (!uiState.isInitialized) {
            pendingAction = action
            return
        }
        if (!uiState.isAvailable) {
            // Keep explicit error message visible
            if (uiState.errorMessage == null) {
                uiState = uiState.copy(errorMessage = "Text-to-Speech is unavailable on this device.")
            }
            return
        }
        action()
    }

    private fun speakAtIndex(index: Int, includeHeader: Boolean) {
        val engine = tts ?: return
        val verse = queue.getOrNull(index) ?: return
        val bookName = BibleCanon.getById(verse.bookId).name
        val chapterKey = "${verse.bookId}:${verse.chapterNumber}"
        val announceChapter = includeHeader || lastChapterSpokenKey != chapterKey
        lastChapterSpokenKey = chapterKey

        val utterance = KjvSpeechFormatter.formatVerse(
            bookName = bookName,
            chapterNumber = verse.chapterNumber,
            verseNumber = verse.verseNumber,
            verseText = verse.text,
            includeBookAndChapter = announceChapter
        )
        val uttId = "kjv_${UUID.randomUUID()}"
        activeUtteranceId = uttId

        val params = Bundle().apply {
            // Explicitly keep synthesis offline / local-only alongside offline voice selection
            @Suppress("DEPRECATION")
            putString(TextToSpeech.Engine.KEY_FEATURE_NETWORK_SYNTHESIS, "false")
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, uttId)
        }
        engine.setSpeechRate(uiState.speechRate)
        val res = engine.speak(utterance, TextToSpeech.QUEUE_FLUSH, params, uttId)
        if (res == TextToSpeech.ERROR) {
            uiState = uiState.copy(
                isSpeaking = false,
                isPaused = false,
                errorMessage = "Unable to start offline Text-to-Speech."
            )
        } else {
            uiState = uiState.copy(isSpeaking = true, isPaused = false, currentVerse = verse)
        }
    }

    private fun handleUtteranceCompleted() {
        if (uiState.isPaused || uiState.mode == TtsMode.IDLE) return
        if (uiState.mode == TtsMode.CONTINUOUS && uiState.queueIndex < queue.lastIndex) {
            val nextIdx = uiState.queueIndex + 1
            uiState = uiState.copy(queueIndex = nextIdx, currentVerse = queue[nextIdx])
            speakAtIndex(nextIdx, includeHeader = false)
        } else {
            stop()
        }
    }

    private fun post(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }
}

@Composable
fun rememberKjvTtsController(): KjvTtsController {
    val context = LocalContext.current
    val controller = remember(context) { KjvTtsController(context) }
    DisposableEffect(controller) {
        onDispose { controller.release() }
    }
    return controller
}
