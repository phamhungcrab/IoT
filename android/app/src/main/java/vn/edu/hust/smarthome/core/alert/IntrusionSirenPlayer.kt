package vn.edu.hust.smarthome.core.alert

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Plays a looping urgent alarm sound (on Android's ALARM stream) and/or vibration cadence
 * when an intrusion is detected. Automatically stops after [maxDurationMs] so an unattended
 * phone never rings indefinitely.
 */
class IntrusionSirenPlayer(
    context: Context,
    private val maxDurationMs: Long = 45_000L
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Any()

    private var mediaPlayer: MediaPlayer? = null
    private var toneGenerator: ToneGenerator? = null
    private var autoStopJob: Job? = null

    fun start(playSound: Boolean, vibrate: Boolean) {
        if (!playSound && !vibrate) return
        stop()

        synchronized(lock) {
            if (playSound) {
                startAlarmAudioLocked()
            }
            if (vibrate) {
                startVibrationLocked()
            }
            autoStopJob = scope.launch {
                delay(maxDurationMs)
                stop()
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            autoStopJob?.cancel()
            autoStopJob = null

            runCatching {
                mediaPlayer?.let { mp ->
                    if (mp.isPlaying) mp.stop()
                    mp.reset()
                    mp.release()
                }
            }
            mediaPlayer = null

            runCatching {
                toneGenerator?.stopTone()
                toneGenerator?.release()
            }
            toneGenerator = null

            runCatching {
                resolveVibrator()?.cancel()
            }
        }
    }

    private fun startAlarmAudioLocked() {
        val candidateUris: List<Uri> = listOfNotNull(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        )

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        for (uri in candidateUris) {
            val started = runCatching {
                val player = MediaPlayer().apply {
                    setAudioAttributes(audioAttrs)
                    setDataSource(appContext, uri)
                    isLooping = true
                    prepare()
                    start()
                }
                mediaPlayer = player
                true
            }.getOrElse { ex ->
                Log.w(TAG, "Alarm MediaPlayer failed for $uri: ${ex.message}")
                false
            }
            if (started) return
        }

        // Last-resort fallback tone when the device has no configured alarm/ringtone URI
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_ALARM, 100)
            tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 4_000)
            toneGenerator = tg
        }.onFailure { ex ->
            Log.w(TAG, "Fallback ToneGenerator failed: ${ex.message}")
        }
    }

    private fun startVibrationLocked() {
        val vibrator = resolveVibrator() ?: return
        if (!vibrator.hasVibrator()) return
        val pattern = longArrayOf(0L, 500L, 250L, 500L, 250L, 700L, 400L)
        runCatching {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
        }.onFailure { ex ->
            Log.w(TAG, "Alarm vibration failed: ${ex.message}")
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveVibrator(): Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    private companion object {
        const val TAG = "IntrusionSiren"
    }
}
