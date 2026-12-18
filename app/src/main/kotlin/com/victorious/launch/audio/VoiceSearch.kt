package com.victorious.launch.audio

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.mutableStateOf
import com.victorious.launch.core.launcher.HeadsetLogic

sealed interface VoiceState {
    data object Idle : VoiceState

    data class Listening(val partial: String, val mic: String) : VoiceState

    data class Error(val message: String) : VoiceState
}

/**
 * One-shot voice input for drawer search. Listens only after a tap and only until a result,
 * an error or [cancel]. Routes capture to the headset mic for that time and releases it after.
 */
class VoiceSearch(private val context: Context) {
    val state = mutableStateOf<VoiceState>(VoiceState.Idle)
    private var recognizer: SpeechRecognizer? = null
    private var releaseRoute: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())

    fun available(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun start(onText: (String) -> Unit) {
        cancel()
        if (!available()) {
            state.value = VoiceState.Error("No speech recognizer is installed on this phone.")
            return
        }
        val (micLabel, warmup) = routeToHeadset()
        state.value = VoiceState.Listening("", micLabel)
        // Bluetooth needs a moment to open its mic. [Guessing] on timing.
        main.postDelayed({ listen(onText) }, if (warmup) 700L else 0L)
    }

    private fun listen(onText: (String) -> Unit) {
        if (state.value !is VoiceState.Listening) return
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = sr
        sr.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) = Unit

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() = Unit

                override fun onEvent(eventType: Int, params: Bundle?) = Unit

                override fun onError(error: Int) {
                    release()
                    state.value = VoiceState.Error(errorText(error))
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val t = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
                    (state.value as? VoiceState.Listening)?.let { state.value = it.copy(partial = t) }
                }

                override fun onResults(results: Bundle?) {
                    val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    release()
                    state.value = VoiceState.Idle
                    if (t.isNullOrBlank()) state.value = VoiceState.Error("I didn't catch that.") else onText(t)
                }
            },
        )
        sr.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName),
        )
    }

    fun cancel() {
        main.removeCallbacksAndMessages(null)
        release()
        state.value = VoiceState.Idle
    }

    private fun release() {
        recognizer?.let {
            runCatching { it.cancel() }
            runCatching { it.destroy() }
        }
        recognizer = null
        releaseRoute?.let { runCatching(it) }
        releaseRoute = null
    }

    /** Returns the mic label and whether to wait for Bluetooth. Android 12+: communication device; older: SCO. */
    private fun routeToHeadset(): Pair<String, Boolean> =
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (Build.VERSION.SDK_INT >= 31) {
                val devs = am.availableCommunicationDevices
                val i = HeadsetLogic.pickMicRoute(devs.map { HeadsetWatcher.portOf(it.type) }) ?: return@runCatching "Phone mic" to false
                val dev = devs[i]
                if (!am.setCommunicationDevice(dev)) return@runCatching "Phone mic" to false
                releaseRoute = { am.clearCommunicationDevice() }
                val bt = dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                (dev.productName?.toString()?.ifBlank { null } ?: "Headset mic") to bt
            } else {
                val hasSco = am.getDevices(AudioManager.GET_DEVICES_ALL).any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
                val wired = am.getDevices(AudioManager.GET_DEVICES_INPUTS).any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
                when {
                    wired -> "Headset mic" to false // a plugged-in headset mic is already the default input
                    hasSco && am.isBluetoothScoAvailableOffCall -> {
                        @Suppress("DEPRECATION")
                        am.startBluetoothSco()
                        @Suppress("DEPRECATION")
                        am.isBluetoothScoOn = true
                        releaseRoute = {
                            @Suppress("DEPRECATION")
                            am.isBluetoothScoOn = false
                            @Suppress("DEPRECATION")
                            am.stopBluetoothSco()
                        }
                        "Bluetooth headset" to true
                    }
                    else -> "Phone mic" to false
                }
            }
        }.getOrDefault("Phone mic" to false)

    private fun errorText(error: Int) =
        when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I didn't catch that."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone access is off for VictorLaunch."
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "The speech recognizer needs a network connection."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "The speech recognizer is busy. Try again."
            SpeechRecognizer.ERROR_AUDIO -> "The microphone could not be opened."
            else -> "Voice search stopped (error $error)."
        }
}
