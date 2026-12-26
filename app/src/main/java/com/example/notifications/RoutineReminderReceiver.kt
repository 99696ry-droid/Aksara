package com.example.notifications

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager

class RoutineReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_STOP_ROUTINE_ALARM -> {
                val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1).takeIf { it > 0 }
                PlannerNotifier.stopRoutineAlarm(context.applicationContext, notifId)
                return
            }
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                RoutineReminderScheduler.rescheduleStoredReminders(context)
                return
            }
        }

        val id = intent.getStringExtra(EXTRA_REMINDER_ID)?.takeIf { it.isNotBlank() } ?: return
        if (!RoutineReminderScheduler.isReminderEnabled(context, id)) return

        val title = intent.getStringExtra(EXTRA_REMINDER_TITLE)?.takeIf { it.isNotBlank() } ?: "Daily Reminder"
        val hour = intent.getIntExtra(EXTRA_REMINDER_HOUR, 8).coerceIn(0, 23)
        val minute = intent.getIntExtra(EXTRA_REMINDER_MINUTE, 0).coerceIn(0, 59)
        val timeLabel = intent.getStringExtra(EXTRA_REMINDER_TIME_LABEL).orEmpty()

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        runCatching {
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aksara:routine_alarm_wl")?.acquire(14_000L)
        }

        val todayIso = com.example.data.PlannerFormatting.todayIso()
        if (!RoutineReminderScheduler.isDoneOnDate(context, id, todayIso) &&
            RoutineReminderScheduler.markFiredIfFresh(context, id, todayIso, hour, minute)
        ) {
            val notifier = PlannerNotifier(context)
            notifier.showRoutineReminderNotification(
                reminderId = id,
                title = title,
                timeLabel = timeLabel.ifBlank { String.format(java.util.Locale.US, "%02d:%02d", hour, minute) }
            )
            notifier.playRoutineAlarmBurst()
        }

        RoutineReminderScheduler.scheduleNextOccurrence(
            context = context,
            id = id,
            title = title,
            hour = hour,
            minute = minute,
            timeLabel = timeLabel,
            forceTomorrow = true
        )
    }

    companion object {
        const val ACTION_STOP_ROUTINE_ALARM = "com.example.aksara.ACTION_STOP_ROUTINE_ALARM"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_REMINDER_TITLE = "extra_reminder_title"
        const val EXTRA_REMINDER_HOUR = "extra_reminder_hour"
        const val EXTRA_REMINDER_MINUTE = "extra_reminder_minute"
        const val EXTRA_REMINDER_TIME_LABEL = "extra_reminder_time_label"
    }
}
