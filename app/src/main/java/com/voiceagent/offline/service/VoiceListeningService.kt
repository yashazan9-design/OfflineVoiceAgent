package com.voiceagent.offline.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import com.voiceagent.offline.brain.CommandParser
import com.voiceagent.offline.executor.PhoneActionExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Foreground Service that continuously listens for offline voice commands
 * using Android's on-device SpeechRecognizer (API 33+) with offline preference flag.
 *
 * Upgrade Hook: Replace startListeningCycle() with Sherpa-ONNX OfflineRecognizer
 * if you want custom wake-word + bundled Whisper Hinglish weights.
 */
class VoiceListeningService : Service() {

    companion object {
        const val CHANNEL_ID = "offline_voice_agent_channel"
        const val NOTIFICATION_ID = 101

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning

        private val _lastTranscript = MutableStateFlow("")
        val lastTranscript: StateFlow<String> = _lastTranscript

        private val _lastStatus = MutableStateFlow("Ready")
        val lastStatus: StateFlow<String> = _lastStatus
    }

    private var speechRecognizer: SpeechRecognizer? = null
    private lateinit var parser: CommandParser
    private lateinit var executor: PhoneActionExecutor
    private val mainHandler = Handler(Looper.getMainLooper())
    private var keepListening = false

    override fun onCreate() {
        super.onCreate()
        parser = CommandParser()
        executor = PhoneActionExecutor(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification("Sun raha hoon (Offline Mode)..."))
        keepListening = true
        _isRunning.value = true
        _lastStatus.value = "Listening (Offline)..."
        initRecognizerAndStart()
        return START_STICKY
    }

    override fun onDestroy() {
        keepListening = false
        _isRunning.value = false
        _lastStatus.value = "Stopped"
        mainHandler.removeCallbacksAndMessages(null)
        speechRecognizer?.destroy()
        executor.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun initRecognizerAndStart() {
        mainHandler.post {
            speechRecognizer?.destroy()
            speechRecognizer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
            ) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            } else {
                SpeechRecognizer.createSpeechRecognizer(this)
            }

            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _lastStatus.value = "Boliye... (Offline)"
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    if (keepListening) {
                        mainHandler.postDelayed({ startListeningCycle() }, 500L)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()

                    if (spoken.isNotBlank()) {
                        _lastTranscript.value = spoken
                        val action = parser.parse(spoken)
                        val feedback = executor.execute(action)
                        _lastStatus.value = feedback
                    }

                    if (keepListening) {
                        mainHandler.postDelayed({ startListeningCycle() }, 900L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            startListeningCycle()
        }
    }

    private fun startListeningCycle() {
        if (!keepListening) return
        val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        speechRecognizer?.startListening(recognizerIntent)
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Offline Voice Agent",
            NotificationManager.IMPORTANCE_LOW
        )
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(content: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("OfflineVoiceAgent Active")
            .setContentText(content)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
    }
}
