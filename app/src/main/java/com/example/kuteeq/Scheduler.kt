package com.example.kuteeq

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

object AlarmScheduler {
    const val CHANNEL_ID = "alarm_ringing_v1"
    const val EXTRA_ALARM_ID = "alarm_id"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Alarm ringing",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Full-screen alarm alerts"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }

    fun requestCode(id: Long): Int = (id % 100_000_000L).toInt()

    private fun broadcastIntent(context: Context, alarmId: Long, action: String): Intent {
        return Intent(context, AlarmReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_ALARM_ID, alarmId)
        }
    }

    private fun setAlarm(context: Context, triggerAt: Long, pi: PendingIntent) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canScheduleExact(context)) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    fun schedule(context: Context, alarm: AlarmItem) {
        if (!alarm.enabled) return
        ensureChannel(context)
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode(alarm.id),
            broadcastIntent(context, alarm.id, "com.example.kuteeq.ALARM_${alarm.id}"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        setAlarm(context, alarm.nextTrigger(), pi)
    }

    fun snooze(context: Context, alarmId: Long, minutes: Int) {
        ensureChannel(context)
        val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, minutes) }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode(alarmId) + 500_000,
            broadcastIntent(context, alarmId, "com.example.kuteeq.SNOOZE_${alarmId}_$minutes"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        setAlarm(context, cal.timeInMillis, pi)
    }

    fun cancel(context: Context, alarm: AlarmItem) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode(alarm.id),
            broadcastIntent(context, alarm.id, "com.example.kuteeq.ALARM_${alarm.id}"),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }

    fun rescheduleAll(context: Context) {
        AlarmStore.load(context).filter { it.enabled }.forEach { schedule(context, it) }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        val alarm = AlarmStore.find(context, id) ?: return
        val isSnooze = intent.action?.contains("SNOOZE") == true
        if (!alarm.enabled && !isSnooze) return

        if (!isSnooze) {
            if (alarm.repeatDays.isEmpty()) {
                AlarmStore.setEnabled(context, alarm.copy(enabled = false))
            } else {
                AlarmScheduler.schedule(context, alarm)
            }
        }

        try {
            val svc = Intent(context, AlarmSoundService::class.java).apply {
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarm.id)
            }
            context.startForegroundService(svc)
        } catch (e: Exception) {
        }

        try {
            val ring = Intent(context, AlarmRingActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarm.id)
            }
            context.startActivity(ring)
        } catch (e: Exception) {
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> AlarmScheduler.rescheduleAll(context)
        }
    }
}
