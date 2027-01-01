package com.example.core

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

private const val VOICE_TAG = "VoiceCommandEngine"

sealed interface AssistantIntent {
    data class OpenConnectHub(val searchQuery: String = "") : AssistantIntent
    data object OpenTokenManager : AssistantIntent
    data object OpenSettings : AssistantIntent
    data object OpenWorkflows : AssistantIntent
    data object OpenApprovals : AssistantIntent
    data object OpenProjectsFiles : AssistantIntent
    data object OpenEmailDraft : AssistantIntent
    data object OpenCalendarDraft : AssistantIntent
    data class ExplainBuildApk(val message: String) : AssistantIntent
    data class ExplainFeature(val message: String) : AssistantIntent
    data class SendToManagerAi(val objective: String) : AssistantIntent
}

/**
 * Natural Hindi / Hinglish / English command router for Gemini AI Workforce.
 * Routes direct app actions instantly and forwards complex goals to Manager AI (Gemini).
 */
fun routeAssistantCommand(rawCommand: String): AssistantIntent {
    val text = rawCommand.trim()
    val lower = text.lowercase(Locale.ROOT)
    return when {
        // Token / Gemini / Firebase config commands
        listOf("token manager", "update token", "change token", "token badlo", "gemini config", "update gemini", "gemini configuration", "api key", "validate config", "firebase config").any { it in lower } ->
            AssistantIntent.OpenTokenManager

        // App Check / Settings diagnostics
        listOf("app check", "sha-1", "sha1", "sha-256", "settings", "debug token").any { it in lower } ->
            AssistantIntent.OpenSettings

        // Connect specific apps
        ("connect" in lower || "jodo" in lower || "link" in lower) && "gmail" in lower ->
            AssistantIntent.OpenConnectHub("Gmail")
        ("connect" in lower || "jodo" in lower || "link" in lower) && "github" in lower ->
            AssistantIntent.OpenConnectHub("GitHub")
        ("connect" in lower || "jodo" in lower || "link" in lower) && "calendar" in lower ->
            AssistantIntent.OpenConnectHub("Calendar")
        ("connect" in lower || "jodo" in lower || "link" in lower) && "drive" in lower ->
            AssistantIntent.OpenConnectHub("Drive")
        listOf("connected app", "connected apps", "connect hub", "universal connect", "apps check", "konse app", "kaunse app").any { it in lower } ->
            AssistantIntent.OpenConnectHub("")

        // Email draft
        listOf("draft email", "draft an email", "write email", "email likho", "email draft", "mail likho").any { it in lower } ->
            AssistantIntent.OpenEmailDraft

        // Calendar draft
        listOf("calendar event", "create event", "meeting schedule", "event banao", "calendar mein").any { it in lower } ->
            AssistantIntent.OpenCalendarDraft

        // Documents / files
        listOf("find a document", "find document", "open document", "file dhundo", "document kholo", "upload file").any { it in lower } ->
            AssistantIntent.OpenProjectsFiles

        // Automations / workflows
        listOf("run automation", "run workflow", "automation chalao", "workflow chalao", "open workflow").any { it in lower } ->
            AssistantIntent.OpenWorkflows

        // Approvals
        listOf("approval", "approvals", "pending approval", "approve").any { it in lower } ->
            AssistantIntent.OpenApprovals

        // APK Build guidance
        listOf("build apk", "apk banao", "release apk", "github actions build").any { it in lower } ->
            AssistantIntent.ExplainBuildApk(
                "APK build runs via GitHub Actions (`.github/workflows/build-apk.yml`). Push/Sync your repo to GitHub to generate `AI-WORKFORCE.apk` (Debug). For a signed Release APK, add `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, and `RELEASE_KEY_PASSWORD` to GitHub Secrets."
            )

        // How to use / help
        listOf("how to use", "kaise use", "explain", "help", "madad").any { it in lower } && text.split(" ").size <= 7 ->
            AssistantIntent.ExplainFeature(
                "Say or type: 'Connect Gmail', 'Check connected apps', 'Update Gemini config', 'Draft an email', 'Create a calendar event', 'Find a document', 'Run an automation', or enter any goal for Manager AI (Gemini)."
            )

        else -> AssistantIntent.SendToManagerAi(text)
    }
}

class VoiceCommandEngine(context: Context) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                ttsReady = (status == TextToSpeech.SUCCESS)
                if (ttsReady) {
                    tts?.language = Locale("en", "IN")
                }
            }
        } catch (e: Exception) {
            Log.w(VOICE_TAG, "TTS unavailable: ${e.message}")
        }
    }

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startListening(
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        onListeningChange: (Boolean) -> Unit
    ) {
        if (!isAvailable()) {
            onError("Speech recognition service is not available on this device.")
            return
        }
        stopListening()
        try {
            recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) = onListeningChange(true)
                    override fun onBeginningOfSpeech() = onListeningChange(true)
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = onListeningChange(false)
                    override fun onError(error: Int) {
                        onListeningChange(false)
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                            SpeechRecognizer.ERROR_NO_MATCH -> "No speech matched. Please try again."
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                            SpeechRecognizer.ERROR_NETWORK -> "Network error during speech recognition."
                            else -> "Voice input failed (code $error)."
                        }
                        onError(msg)
                    }
                    override fun onResults(results: Bundle?) {
                        onListeningChange(false)
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val best = matches?.firstOrNull()?.trim().orEmpty()
                        if (best.isNotBlank()) onResult(best) else onError("No speech detected.")
                    }
                    override fun onPartialResults(partialResults: Bundle?) = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            onListeningChange(false)
            Log.e(VOICE_TAG, "Failed starting SpeechRecognizer", e)
            onError(e.localizedMessage ?: "Unable to start voice recognition.")
        }
    }

    fun stopListening() {
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {
        } finally {
            recognizer = null
        }
    }

    fun speak(message: String) {
        if (!ttsReady) return
        try {
            tts?.speak(message.take(280), TextToSpeech.QUEUE_FLUSH, null, "ai_workforce_tts")
        } catch (_: Exception) {
        }
    }

    fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    fun release() {
        stopListening()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        } finally {
            tts = null
            ttsReady = false
        }
    }
}
