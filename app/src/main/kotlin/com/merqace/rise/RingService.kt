package com.merqace.rise

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import java.time.LocalTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class RingService : Service() {
    private lateinit var player: Player
    private val handler = Handler(Looper.getMainLooper())
    private val giveUp = Runnable { finish(missed = true) }
    private val vibrator by lazy { @Suppress("DEPRECATION") (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        player = Player(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            RING -> ring(intent.getIntExtra(Scheduler.EXTRA_ID, -1))
            SNOOZE -> snooze()
            STOP -> finish(missed = false)
            SEEN -> ringing.value?.let { show(it, quiet = true) } ?: stopSelf()
            else -> if (ringing.value == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun ring(id: Int) {
        val alarm = Store.alarm(id)
        show(alarm, quiet = MainActivity.visible || RingActivity.visible)
        if (alarm == null) return finish(missed = false)
        flow.value = alarm
        player.play(alarm.sound, rising = true)
        if (Store.state.value.vibrate) vibrate()
        handler.removeCallbacks(giveUp)
        handler.postDelayed(giveUp, 10 * 60_000L)
        runCatching { startActivity(Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun show(alarm: Alarm?, quiet: Boolean) {
        val notification = notification(this, alarm, quiet)
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTICE, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        else startForeground(NOTICE, notification)
    }

    private fun vibrate() {
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 380, 900, 380, 1700), 0)
        @Suppress("DEPRECATION")
        vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
    }

    private fun snooze() {
        val alarm = ringing.value ?: return stopSelf()
        val minutes = alarm.snooze.takeIf { it > 0 } ?: return finish(missed = false)
        val until = System.currentTimeMillis() / 60_000 * 60_000 + minutes * 60_000L
        Store.change(alarm.id) { it.copy(snoozedUntil = until) }
        finish(missed = false)
    }

    private fun finish(missed: Boolean) {
        val alarm = ringing.value
        handler.removeCallbacks(giveUp)
        player.stop()
        vibrator.cancel()
        flow.value = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (missed && alarm != null) runCatching { getSystemService(NotificationManager::class.java).notify(MISSED, missedNotice(alarm)) }
        handler.postDelayed({ if (ringing.value == null) stopSelf() }, 400)
    }

    private fun missedNotice(alarm: Alarm): Notification {
        channels(this)
        return Notification.Builder(this, QUIET)
            .setSmallIcon(R.drawable.ic_ring)
            .setContentTitle("Missed alarm")
            .setContentText("${alarm.name}, ${clock(alarm.hour, alarm.minute, Store.state.value.twelve)}")
            .setContentIntent(PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .build()
    }

    override fun onDestroy() {
        handler.removeCallbacks(giveUp)
        if (ringing.value != null) {
            player.stop()
            vibrator.cancel()
            flow.value = null
        }
        super.onDestroy()
    }

    companion object {
        const val RING = "com.merqace.rise.action.RING"
        const val SNOOZE = "com.merqace.rise.action.SNOOZE"
        const val STOP = "com.merqace.rise.action.STOP"
        const val SEEN = "com.merqace.rise.action.SEEN"
        private const val CALM = "ringing_open"
        private const val LOUD = "ringing"
        private const val QUIET = "missed"
        private const val NOTICE = 1
        private const val MISSED = 2

        private val flow = MutableStateFlow<Alarm?>(null)
        val ringing: StateFlow<Alarm?> get() = flow

        fun send(context: Context, action: String) {
            runCatching { context.startService(Intent(context, RingService::class.java).setAction(action)) }
        }

        fun channels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(LOUD, "Ringing alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                setBypassDnd(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            })
            manager.createNotificationChannel(NotificationChannel(CALM, "Ringing, app open", NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            })
            manager.createNotificationChannel(NotificationChannel(QUIET, "Missed alarms", NotificationManager.IMPORTANCE_DEFAULT))
        }

        private fun notification(context: Context, alarm: Alarm?, quiet: Boolean): Notification {
            channels(context)
            val screen = PendingIntent.getActivity(
                context, 2, Intent(context, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            fun action(code: Int, name: String, title: String) = Notification.Action.Builder(
                null, title, PendingIntent.getService(context, code, Intent(context, RingService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE),
            ).build()
            val now = LocalTime.now()
            return Notification.Builder(context, if (quiet) CALM else LOUD)
                .setColor(0xFF1C1C1E.toInt())
                .setSmallIcon(R.drawable.ic_ring)
                .setContentTitle(alarm?.name ?: "Alarm")
                .setContentText(clock(now.hour, now.minute, Store.state.value.twelve))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setShowWhen(false)
                .setContentIntent(screen)
                .apply { if (!quiet) setFullScreenIntent(screen, true) }
                .apply { if (alarm != null && alarm.snooze > 0) addAction(action(3, SNOOZE, "Snooze ${alarm.snooze} min")) }
                .addAction(action(4, STOP, "Stop"))
                .apply { if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }
                .build()
        }
    }
}
