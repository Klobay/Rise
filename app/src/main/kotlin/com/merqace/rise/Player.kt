package com.merqace.rise

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock

class Player(private val context: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private var current: Voice? = null

    fun play(sound: String, rising: Boolean) {
        stop()
        current = start(sound, rising) ?: start(Sounds.builtIn.first().id, rising)
    }

    fun stop() {
        current?.fadeOut()
        current = null
    }

    private fun start(sound: String, rising: Boolean): Voice? {
        val media = MediaPlayer()
        return try {
            media.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            )
            val builtIn = Sounds.builtIn.find { it.id == sound }
            if (builtIn != null) context.resources.openRawResourceFd(builtIn.res).use { media.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            else media.setDataSource(Sounds.file(context, sound).path)
            media.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
            media.isLooping = true
            media.prepare()
            Voice(media, if (rising) .12f else 1f, if (rising) 20_000 else 1).also { it.begin() }
        } catch (_: Exception) {
            media.release()
            null
        }
    }

    private inner class Voice(private val media: MediaPlayer, private val from: Float, private val rise: Long) : Runnable {
        private var level = from
        private val started = SystemClock.uptimeMillis()
        private var fadingSince = 0L

        fun begin() {
            apply(from)
            media.start()
            handler.post(this)
        }

        fun fadeOut() {
            fadingSince = SystemClock.uptimeMillis()
            handler.removeCallbacks(this)
            handler.post(this)
        }

        private fun apply(value: Float) = media.setVolume(value * value, value * value)

        override fun run() {
            val now = SystemClock.uptimeMillis()
            if (fadingSince > 0) {
                val left = 1f - (now - fadingSince) / 220f
                if (left <= 0f) {
                    runCatching { media.stop() }
                    media.release()
                } else {
                    apply(level * left)
                    handler.postDelayed(this, 12)
                }
                return
            }
            level = (from + (1f - from) * (now - started) / rise).coerceAtMost(1f)
            apply(level)
            if (level < 1f) handler.postDelayed(this, 40)
        }
    }
}
