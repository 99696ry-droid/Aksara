package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.PlannerFormatting
import com.example.data.RoutineReminder
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

object RoutineReminderScheduler {
    private const val PREF_NAME = "aksara_routine_scheduler"
    private const val KEY_IDS = "scheduled_ids"
    private const val KEY_REMINDERS_JSON = "stored_reminders_json"
    private const val KEY_FIRED_DATE = "fired_date_iso"
    private const val KEY_FIRED_TOKENS = "fired_tokens_set"
    private const val KEY_DONE_DATE = "done_date_iso"
    private const val KEY_DONE_IDS = "done_ids_set"

    fun notifIdFor(reminderId: String): Int =
        PlannerNotifier.NOTIF_ID_REMINDER_BASE + ((reminderId.hashCode() and 0x0FFF) % 500)

    @Synchronized
    fun syncDoneForDate(context: Context, dateIso: String, doneIds: Set<String>) {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_DONE_DATE, dateIso)
            .putStringSet(KEY_DONE_IDS, doneIds)
            .commit()
    }

    @Synchronized
    fun isDoneOnDate(context: Context, reminderId: String, dateIso: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val savedDate = prefs.getString(KEY_DONE_DATE, "") ?: ""
        if (savedDate != dateIso) return false
        return reminderId in prefs.getStringSet(KEY_DONE_IDS, emptySet()).orEmpty()
    }

    @Synchronized
    fun markFiredIfFresh(
        context: Context,
        reminderId: String,
        todayIso: String,
        hour: Int,
        minute: Int
    ): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val savedDate = prefs.getString(KEY_FIRED_DATE, "")
        val existing = if (savedDate == todayIso) {
            prefs.getStringSet(KEY_FIRED_TOKENS, emptySet()).orEmpty().toMutableSet()
        } else {
            mutableSetOf()
        }
        val token = "${reminderId}_${todayIso}_${hour}_$minute"
        if (token in existing) return false
        existing.add(token)
        prefs.edit()
            .putString(KEY_FIRED_DATE, todayIso)
            .putStringSet(KEY_FIRED_TOKENS, existing)
            .commit()
        return true
    }

    fun syncReminders(context: Context, reminders: List<RoutineReminder>) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val oldIds = prefs.getStringSet(KEY_IDS, emptySet()).orEmpty()
        val enabled = reminders.filter { it.enabled }
        val activeIds = enabled.map { it.id }.toSet()

        (oldIds - activeIds).forEach { removedId ->
            cancelReminder(context, removedId)
        }
        reminders.filter { !it.enabled }.forEach { disabled ->
            cancelReminder(context, disabled.id)
        }

        val snapshotArr = JSONArray().apply {
            enabled.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("title", r.title)
                    put("hour", r.hour)
                    put("minute", r.minute)
                    put("enabled", r.enabled)
                })
            }
        }
        prefs.edit()
            .putStringSet(KEY_IDS, activeIds)
            .putString(KEY_REMINDERS_JSON, snapshotArr.toString())
            .commit()

        enabled.forEach { r ->
            scheduleNextOccurrence(
                context = context,
                id = r.id,
                title = r.title,
                hour = r.hour,
                minute = r.minute,
                timeLabel = r.formattedTime12h(),
                forceTomorrow = false
            )
        }
    }

    fun rescheduleStoredReminders(context: Context) {
        val reminders = loadStoredEnabledReminders(context)
        reminders.forEach { r ->
            scheduleNextOccurrence(
                context = context,
                id = r.id,
                title = r.title,
                hour = r.hour,
                minute = r.minute,
                timeLabel = r.formattedTime12h(),
                forceTomorrow = false
            )
        }
    }

    fun isReminderEnabled(context: Context, id: String): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val ids = prefs.getStringSet(KEY_IDS, emptySet()).orEmpty()
        return id in ids
    }

    private fun loadStoredEnabledReminders(context: Context): List<RoutineReminder> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_REMINDERS_JSON, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val title = obj.optString("title").trim()
                    if (id.isBlank() || title.isBlank()) continue
                    add(
                        RoutineReminder(
                            id = id,
                            title = title,
                            hour = obj.optInt("hour", 8).coerceIn(0, 23),
                            minute = obj.optInt("minute", 0).coerceIn(0, 59),
                            enabled = obj.optBoolean("enabled", true)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun scheduleNextOccurrence(
        context: Context,
        id: String,
        title: String,
        hour: Int,
        minute: Int,
        timeLabel: String,
        forceTomorrow: Boolean
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildPendingIntent(
            context = context,
            id = id,
            title = title,
            hour = hour,
            minute = minute,
            timeLabel = timeLabel,
            create = true
        ) ?: return

        val now = System.currentTimeMillis()
        val targetCal = PlannerFormatting.istCalendar(now).apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (forceTomorrow || timeInMillis <= now + 500L) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        val triggerAt = targetCal.timeInMillis
        val showIntent = PendingIntent.getActivity(
            context,
            (id.hashCode() and 0x7FFF) + 500,
            Intent(context, com.example.MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                val alarmClockInfo = AlarmManager.AlarmClockInfo(triggerAt, showIntent)
                alarmManager.setAlarmClock(alarmClockInfo, pi)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }.onFailure {
            runCatching {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms() -> {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                    }
                    Build.VERSION.SDK_INT in Build.VERSION_CODES.M..Build.VERSION_CODES.R -> {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                    }
                    else -> {
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                    }
                }
            }.onFailure {
                runCatching {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                }
            }
        }
    }

    fun cancelReminder(context: Context, id: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildPendingIntent(
            context = context,
            id = id,
            title = "",
            hour = 8,
            minute = 0,
            timeLabel = "",
            create = false
        ) ?: return
        runCatching {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun buildPendingIntent(
        context: Context,
        id: String,
        title: String,
        hour: Int,
        minute: Int,
        timeLabel: String,
        create: Boolean
    ): PendingIntent? {
        val intent = Intent(context, RoutineReminderReceiver::class.java).apply {
            action = "com.example.aksara.ROUTINE_REMINDER_$id"
            putExtra(RoutineReminderReceiver.EXTRA_REMINDER_ID, id)
            putExtra(RoutineReminderReceiver.EXTRA_REMINDER_TITLE, title)
            putExtra(RoutineReminderReceiver.EXTRA_REMINDER_HOUR, hour)
            putExtra(RoutineReminderReceiver.EXTRA_REMINDER_MINUTE, minute)
            putExtra(RoutineReminderReceiver.EXTRA_REMINDER_TIME_LABEL, timeLabel)
        }
        val flags = if (create) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        }
        val requestCode = (id.hashCode() and 0x7FFFFFFF) % 90000 + 1000
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }
}
