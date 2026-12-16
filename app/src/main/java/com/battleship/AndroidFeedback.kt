package com.battleship

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.battleship.theme.FeedbackEvent
import com.battleship.theme.ThemeId
import com.battleship.res.Res

class AndroidFeedback(context: Context, private val settings: Settings) : Feedback, AutoCloseable {
    private val pool = SoundPool.Builder()
        .setMaxStreams(1)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    @Suppress("DEPRECATION")
    private val vibrator = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        context.getSystemService(Vibrator::class.java)
    }

    private val loaded = mutableSetOf<Int>()
    private val samples: Map<String, Int>
    private var streamId = 0

    init {
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) loaded.add(sampleId)
        }
        samples = ThemeId.entries
            .flatMap { id -> FeedbackEvent.entries.map(id.theme::sound) }
            .distinct()
            .associateWith { path ->
                context.assets.openFd(Res.getUri(path).removePrefix("file:///android_asset/")).use { pool.load(it, 1) }
            }
    }

    override val canVibrate = true

    override fun play(event: FeedbackEvent) {
        val options = settings.current
        if (options.sound) {
            val sample = samples[options.theme.theme.sound(event)]
            if (sample != null && sample in loaded) {
                streamId = pool.play(sample, 1f, 1f, 1, 0, 1f)
            }
        }
        if (options.vibration) {
            val pattern = options.theme.theme.vibration(event)
            if (pattern.any { it > 0 }) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            }
        }
    }

    override fun applySettings() {
        if (!settings.current.sound && streamId != 0) pool.stop(streamId)
        if (!settings.current.vibration) vibrator?.cancel()
    }

    override fun stop() {
        if (streamId != 0) pool.stop(streamId)
        vibrator?.cancel()
    }

    override fun close() {
        stop()
        pool.release()
    }
}
