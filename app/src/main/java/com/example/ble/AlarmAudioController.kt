package com.example.ble

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.model.AlarmSoundType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

class AlarmAudioController(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var audioJob: Job? = null
    private var previewJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null
    private var audioTrack: AudioTrack? = null

    @Volatile
    var isPlaying: Boolean = false
        private set

    fun startAlarm(
        soundType: AlarmSoundType,
        volumePercent: Int,
        vibrationEnabled: Boolean
    ) {
        stopAlarm()
        isPlaying = true
        val gain = (volumePercent.coerceIn(10, 100) / 100f)

        if (vibrationEnabled) {
            startVibration()
        }

        if (soundType == AlarmSoundType.SYSTEM_ALARM) {
            startSystemAlarm(gain)
        } else {
            audioJob = scope.launch {
                runSynthesizedAlarmLoop(soundType, gain, loopForever = true)
            }
        }
    }

    fun startBluetoothOffAlert(volumePercent: Int, vibrationEnabled: Boolean) {
        stopAlarm()
        isPlaying = true
        val gain = (volumePercent.coerceIn(10, 100) / 100f)
        if (vibrationEnabled) {
            startBluetoothOffVibration()
        }
        audioJob = scope.launch {
            runSynthesizedSamplesLoop(
                bufferSamples = generateBluetoothOffSamples(sampleRate = 22050),
                gain = gain,
                loopForever = true
            )
        }
    }

    fun playPreview(soundType: AlarmSoundType, volumePercent: Int, vibrationEnabled: Boolean) {
        stopAlarm()
        val gain = (volumePercent.coerceIn(10, 100) / 100f)
        if (vibrationEnabled) {
            vibrateOnce()
        }
        if (soundType == AlarmSoundType.SYSTEM_ALARM) {
            startSystemAlarm(gain)
            previewJob = scope.launch {
                delay(2200)
                stopAlarm()
            }
        } else {
            previewJob = scope.launch {
                runSynthesizedAlarmLoop(soundType, gain, loopForever = false)
            }
        }
    }

    fun stopAlarm() {
        isPlaying = false
        audioJob?.cancel()
        audioJob = null
        previewJob?.cancel()
        previewJob = null

        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        }
        audioTrack = null

        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null

        stopVibration()
    }

    private fun startSystemAlarm(gain: Float) {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context, uri)
                isLooping = true
                setVolume(gain, gain)
                prepare()
                start()
            }
            mediaPlayer = player
        }.onFailure {
            // Fallback to synthesized siren if device has no default alarm ringtone
            audioJob = scope.launch {
                runSynthesizedAlarmLoop(AlarmSoundType.HIGH_PITCH_SIREN, gain, loopForever = true)
            }
        }
    }

    private fun CoroutineScope.runSynthesizedAlarmLoop(
        soundType: AlarmSoundType,
        gain: Float,
        loopForever: Boolean
    ) {
        val sampleRate = 22050
        val bufferSamples = generatePatternSamples(soundType, sampleRate)
        runSynthesizedSamplesLoop(bufferSamples, gain, loopForever, sampleRate)
    }

    private fun CoroutineScope.runSynthesizedSamplesLoop(
        bufferSamples: ShortArray,
        gain: Float,
        loopForever: Boolean,
        sampleRate: Int = 22050
    ) {
        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(bufferSamples.size * 2)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build()
            )
            .setBufferSizeInBytes(minBufBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack = track
        track.setVolume(gain)
        track.play()

        try {
            do {
                if (!isActive) break
                track.write(bufferSamples, 0, bufferSamples.size)
            } while (loopForever && isActive)
        } finally {
            runCatching {
                track.stop()
                track.release()
            }
            if (audioTrack === track) {
                audioTrack = null
            }
        }
    }

    private fun generatePatternSamples(soundType: AlarmSoundType, sampleRate: Int): ShortArray {
        val durationSeconds = 1.6
        val totalSamples = (sampleRate * durationSeconds).toInt()
        val samples = ShortArray(totalSamples)

        when (soundType) {
            AlarmSoundType.HIGH_PITCH_SIREN -> {
                var phase = 0.0
                for (i in 0 until totalSamples) {
                    val t = i.toDouble() / sampleRate
                    // Dual-sweep urgent siren between 1200 Hz and 2150 Hz
                    val sweep = (sin(2.0 * PI * 1.25 * t) + 1.0) * 0.5
                    val freq = 1200.0 + sweep * 950.0
                    phase += 2.0 * PI * freq / sampleRate
                    val wave = sin(phase) * 0.85 + sin(phase * 2.0) * 0.15
                    samples[i] = (wave * Short.MAX_VALUE * 0.92).toInt().toShort()
                }
            }

            AlarmSoundType.PULSED_KLAXON -> {
                for (i in 0 until totalSamples) {
                    val t = i.toDouble() / sampleRate
                    val cyclePos = t % 0.4
                    val active = cyclePos < 0.24
                    val envelope = if (active) 1.0 else 0.0
                    val wave = (sin(2.0 * PI * 880.0 * t) * 0.6 +
                        sin(2.0 * PI * 1318.5 * t) * 0.4) * envelope
                    samples[i] = (wave * Short.MAX_VALUE * 0.92).toInt().toShort()
                }
            }

            AlarmSoundType.URGENT_CHIME -> {
                for (i in 0 until totalSamples) {
                    val t = i.toDouble() / sampleRate
                    val active = t < 0.14 || (t in 0.22..0.36) || (t in 0.44..0.64)
                    val envelope = if (active) 1.0 else 0.0
                    val freq = if (t > 0.44) 2400.0 else 1950.0
                    val wave = sin(2.0 * PI * freq * t) * envelope
                    samples[i] = (wave * Short.MAX_VALUE * 0.92).toInt().toShort()
                }
            }

            AlarmSoundType.SYSTEM_ALARM -> Unit
        }
        return samples
    }

    private fun generateBluetoothOffSamples(sampleRate: Int): ShortArray {
        val durationSeconds = 1.8
        val totalSamples = (sampleRate * durationSeconds).toInt()
        val samples = ShortArray(totalSamples)
        // Distinct descending double-tone warning chime ("BT OFF")
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val freq = when {
                t < 0.18 -> 1650.0
                t in 0.24..0.44 -> 980.0
                t in 0.62..0.80 -> 1650.0
                t in 0.86..1.08 -> 980.0
                else -> 0.0
            }
            val wave = if (freq > 0.0) sin(2.0 * PI * freq * t) else 0.0
            samples[i] = (wave * Short.MAX_VALUE * 0.90).toInt().toShort()
        }
        return samples
    }

    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun startVibration() {
        val vibrator = getVibrator() ?: return
        if (!vibrator.hasVibrator()) return
        val pattern = longArrayOf(0, 450, 180, 450, 180, 700, 350)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val effect = VibrationEffect.createWaveform(pattern, 0)
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(pattern, 0, attrs)
        }
    }

    private fun startBluetoothOffVibration() {
        val vibrator = getVibrator() ?: return
        if (!vibrator.hasVibrator()) return
        val pattern = longArrayOf(0, 220, 140, 380, 900)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val effect = VibrationEffect.createWaveform(pattern, 0)
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(pattern, 0, attrs)
        }
    }

    private fun vibrateOnce() {
        val vibrator = getVibrator() ?: return
        if (!vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(250, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(250)
        }
    }

    private fun stopVibration() {
        runCatching { getVibrator()?.cancel() }
    }
}
