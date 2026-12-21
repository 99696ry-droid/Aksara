package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CallMode
import com.example.data.CallSignal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PlannerNotifier(private val context: Context) {

    companion object {
        const val CHANNEL_CALLS = "aksara_priority_alerts_v3"
        const val CHANNEL_CHAT = "aksara_notifications_v4"
        const val CHANNEL_REMINDERS = "aksara_daily_reminders_v3"
        const val NOTIF_ID_CALL = 9101
        const val NOTIF_ID_CHAT = 9102
        const val NOTIF_ID_REMINDER_BASE = 9200
        const val EXTRA_OPEN_TAB = "open_tab"
        const val TAB_CHAT = "chat"
    }

    private var activeRingtone: Ringtone? = null
    private var ringbackJob: Job? = null
    private var toneGenerator: ToneGenerator? = null

    init {
        ensureChannels()
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val alertSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val alertAudioAttr = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val ringtoneSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) ?: alertSoundUri
        val ringtoneAudioAttr = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val callChannel = NotificationChannel(
            CHANNEL_CALLS,
            "AKSARA Priority Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Priority call and urgent alerts"
            enableVibration(true)
            enableLights(true)
            setBypassDnd(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            vibrationPattern = longArrayOf(0L, 500L, 250L, 500L, 250L, 500L)
            setSound(ringtoneSoundUri, ringtoneAudioAttr)
        }

        val chatChannel = NotificationChannel(
            CHANNEL_CHAT,
            "AKSARA Notifications",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Private chat notifications"
            enableVibration(true)
            enableLights(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            vibrationPattern = longArrayOf(0L, 220L, 110L, 220L)
            setSound(alertSoundUri, alertAudioAttr)
        }

        val reminderSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: alertSoundUri
        val reminderAudioAttr = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val reminderChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            "Daily Routine Alarms",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Daily study, wake-up, library, and sleep alarms"
            enableVibration(true)
            enableLights(true)
            setBypassDnd(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            vibrationPattern = longArrayOf(0L, 450L, 200L, 450L, 200L, 450L)
            setSound(reminderSoundUri, reminderAudioAttr)
        }

        manager.createNotificationChannel(callChannel)
        manager.createNotificationChannel(chatChannel)
        manager.createNotificationChannel(reminderChannel)
    }

    fun hasNotificationPermission(): Boolean {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun openChatPendingIntent(requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, TAB_CHAT)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun showIncomingCallNotification(@Suppress("UNUSED_PARAMETER") signal: CallSignal) {
        if (!hasNotificationPermission()) return
        ensureChannels()
        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val publicVersion = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_stat_aksara)
            .setContentTitle("AKSARA")
            .setContentText("Nayi notification aayi hai")
            .build()

        val notification = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_stat_aksara)
            .setContentTitle("AKSARA")
            .setContentText("Nayi notification aayi hai")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setSound(ringtoneUri)
            .setVibrate(longArrayOf(0L, 500L, 250L, 500L, 250L, 500L))
            .setDefaults(NotificationCompat.DEFAULT_LIGHTS)
            .setPublicVersion(publicVersion)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setTimeoutAfter(45_000L)
            .setOnlyAlertOnce(false)
            .setAutoCancel(true)
            .setContentIntent(openChatPendingIntent(101))
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_CALL, notification)
        }
    }

    fun cancelIncomingCallNotification() {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIF_ID_CALL)
        }
    }

    fun cancelChatMessageNotification() {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIF_ID_CHAT)
        }
    }

    fun playInAppMessageChime() {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            RingtoneManager.getRingtone(context, uri)?.play()
        }
    }

    fun showChatMessageNotification(
        @Suppress("UNUSED_PARAMETER") sender: String,
        @Suppress("UNUSED_PARAMETER") preview: String,
        unreadCount: Int = 1,
        @Suppress("UNUSED_PARAMETER") isPrivateLockActive: Boolean = true
    ): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannels()
        val publicVersion = NotificationCompat.Builder(context, CHANNEL_CHAT)
            .setSmallIcon(R.drawable.ic_stat_aksara)
            .setContentTitle("AKSARA")
            .setContentText("Nayi notification aayi hai")
            .build()

        val notification = NotificationCompat.Builder(context, CHANNEL_CHAT)
            .setSmallIcon(R.drawable.ic_stat_aksara)
            .setContentTitle("AKSARA")
            .setContentText("Nayi notification aayi hai")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setPublicVersion(publicVersion)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setNumber(unreadCount)
            .setOnlyAlertOnce(false)
            .setAutoCancel(true)
            .setContentIntent(openChatPendingIntent(102))
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_CHAT, notification)
            true
        }.getOrDefault(false)
    }

    fun showRoutineReminderNotification(
        reminderId: String,
        title: String,
        timeLabel: String
    ): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannels()

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            (reminderId.hashCode() and 0x7FFF) + 300,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val bodyText = "Samay ho gaya ($timeLabel) — apna routine poora karke Notes me Done mark karein!"
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_aksara)
            .setContentTitle("⏰ AKSARA Routine: $title")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSound(alarmSound)
            .setVibrate(longArrayOf(0L, 350L, 140L, 350L))
            .setDefaults(NotificationCompat.DEFAULT_LIGHTS)
            .setOnlyAlertOnce(false)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        val notifId = NOTIF_ID_REMINDER_BASE + ((reminderId.hashCode() and 0x0FFF) % 500)
        return runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
            true
        }.getOrDefault(false)
    }

    fun startIncomingRingtone() {
        stopTones()
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ringtone = RingtoneManager.getRingtone(context, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone?.isLooping = true
            }
            ringtone?.play()
            activeRingtone = ringtone
        }
    }

    fun startOutgoingRingback(scope: CoroutineScope) {
        stopTones()
        ringbackJob = scope.launch(Dispatchers.Default) {
            runCatching {
                val tg = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 55)
                toneGenerator = tg
                while (isActive) {
                    tg.startTone(ToneGenerator.TONE_SUP_RINGTONE, 1000)
                    delay(3000L)
                }
            }
        }
    }

    fun stopTones() {
        ringbackJob?.cancel()
        ringbackJob = null
        runCatching {
            activeRingtone?.stop()
        }
        activeRingtone = null
        runCatching {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        }
        toneGenerator = null
    }
}
