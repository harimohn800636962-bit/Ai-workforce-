package com.example.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class VoiceCoreState(val label: String) {
    IDLE("Ready"),
    LISTENING("Listening…"),
    THINKING("Thinking…"),
    SPEAKING("Speaking…"),
    INTERRUPTED("Interrupted")
}

data class VoiceLiveSessionState(
    val coreState: VoiceCoreState = VoiceCoreState.IDLE,
    val isMuted: Boolean = false,
    val isPaused: Boolean = false,
    val sessionActive: Boolean = true,
    val lastUserLine: String = "",
    val lastAssistantLine: String = "Tap the orb or speak anytime to run your workforce.",
    val statusNote: String = ""
)

/**
 * Modular voice session state controller (Android mirror of `useLiveVoiceSession`).
 * Supports instant barge-in interruption, mute, pause, and end-session lifecycle.
 *
 * TODO: For raw bidirectional PCM WebSocket streaming against the Gemini Live API,
 * fetch a short-lived ephemeral session token from your backend HTTPS endpoint here
 * (never hardcode client-side API keys) and stream AudioRecord/AudioTrack frames.
 * Currently powers live voice capture & spoken responses via Android SpeechRecognizer,
 * TextToSpeech, and Firebase AI Logic (Gemini).
 */
class VoiceLiveSessionController(context: Context) {
    private val voiceEngine = VoiceCommandEngine(context)

    private val _state = MutableStateFlow(VoiceLiveSessionState())
    val state: StateFlow<VoiceLiveSessionState> = _state.asStateFlow()

    fun startListening(
        onHeard: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (_state.value.isPaused) {
            _state.value = _state.value.copy(isPaused = false)
        }
        // Instant barge-in: cancel any active TTS playback before capturing mic input.
        if (_state.value.coreState == VoiceCoreState.SPEAKING) {
            voiceEngine.stopSpeaking()
            _state.value = _state.value.copy(coreState = VoiceCoreState.INTERRUPTED)
        }
        _state.value = _state.value.copy(
            isMuted = false,
            sessionActive = true,
            coreState = VoiceCoreState.LISTENING,
            statusNote = ""
        )
        voiceEngine.startListening(
            onResult = { heard ->
                _state.value = _state.value.copy(
                    lastUserLine = heard,
                    coreState = VoiceCoreState.THINKING
                )
                onHeard(heard)
            },
            onError = { err ->
                _state.value = _state.value.copy(
                    coreState = VoiceCoreState.IDLE,
                    statusNote = err
                )
                onError(err)
            },
            onListeningChange = { listening ->
                if (listening) {
                    _state.value = _state.value.copy(coreState = VoiceCoreState.LISTENING)
                } else if (_state.value.coreState == VoiceCoreState.LISTENING) {
                    _state.value = _state.value.copy(coreState = VoiceCoreState.IDLE)
                }
            }
        )
    }

    fun interruptOrBargeIn() {
        voiceEngine.stopSpeaking()
        voiceEngine.stopListening()
        _state.value = _state.value.copy(coreState = VoiceCoreState.INTERRUPTED)
    }

    fun setThinking(userText: String) {
        voiceEngine.stopSpeaking()
        _state.value = _state.value.copy(
            sessionActive = true,
            isPaused = false,
            lastUserLine = userText,
            coreState = VoiceCoreState.THINKING,
            statusNote = ""
        )
    }

    fun speakReply(reply: String, ttsEnabled: Boolean) {
        val trimmed = reply.trim()
        _state.value = _state.value.copy(
            lastAssistantLine = trimmed.ifBlank { _state.value.lastAssistantLine },
            coreState = if (ttsEnabled && trimmed.isNotBlank()) VoiceCoreState.SPEAKING else VoiceCoreState.IDLE
        )
        if (ttsEnabled && trimmed.isNotBlank()) {
            voiceEngine.speak(trimmed)
        }
    }

    fun markIdle() {
        _state.value = _state.value.copy(coreState = VoiceCoreState.IDLE)
    }

    fun toggleMute() {
        val nextMuted = !_state.value.isMuted
        if (nextMuted) voiceEngine.stopListening()
        _state.value = _state.value.copy(
            isMuted = nextMuted,
            coreState = if (nextMuted) VoiceCoreState.IDLE else _state.value.coreState
        )
    }

    fun togglePause() {
        val nextPaused = !_state.value.isPaused
        if (nextPaused) {
            voiceEngine.stopSpeaking()
            voiceEngine.stopListening()
        }
        _state.value = _state.value.copy(
            isPaused = nextPaused,
            coreState = VoiceCoreState.IDLE
        )
    }

    fun endSession() {
        voiceEngine.stopSpeaking()
        voiceEngine.stopListening()
        _state.value = VoiceLiveSessionState(
            coreState = VoiceCoreState.IDLE,
            sessionActive = false,
            lastAssistantLine = "Session paused. Tap the mic to resume Voice Live."
        )
    }

    fun release() {
        voiceEngine.release()
    }
}
