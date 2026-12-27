package com.merqace.rise

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import java.time.ZonedDateTime

object Scheduler {
    const val EXTRA_ID = "id"
    private const val ACTION = "com.merqace.rise.RING"

    fun sync(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val now = ZonedDateTime.now()
        val show = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        Store.state.value.alarms.forEach { alarm ->
            val at = alarm.nextMillis(now)
            if (at == null) cancel(context, alarm.id)
            else runCatching { manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pending(context, alarm.id)) }
        }
    }

    fun cancel(context: Context, id: Int) = context.getSystemService(AlarmManager::class.java).cancel(pending(context, id))

    fun allowed(context: Context) = Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun pending(context: Context, id: Int) = PendingIntent.getBroadcast(
        context, id,
        Intent(context, AlarmReceiver::class.java).setAction(ACTION).putExtra(EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(Scheduler.EXTRA_ID, -1)
        val alarm = Store.alarm(id)?.takeIf { it.on || it.snoozedUntil > 0 } ?: return
        context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rise:start")
            .acquire(20_000)
        val fromSnooze = alarm.snoozedUntil > 0
        Store.change(id) { it.copy(snoozedUntil = 0, on = it.on && (fromSnooze || it.days.isNotEmpty())) }
        Scheduler.sync(context)
        ContextCompat.startForegroundService(context, Intent(context, RingService::class.java).setAction(RingService.RING).putExtra(Scheduler.EXTRA_ID, id))
    }
}

class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Scheduler.sync(context)
}
