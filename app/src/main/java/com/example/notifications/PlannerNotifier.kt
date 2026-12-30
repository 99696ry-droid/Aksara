package com.example.notifications

import android.Manifest
import android.app.Notification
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
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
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
        const val CHANNEL_CALLS = "aksara_incoming_calls_v4"
        const val CHANNEL_CHAT = "aksara_chat_alerts_v6"
        const val CHANNEL_REMINDERS = "aksara_routine_alarms_v4"
        const val CHANNEL_GOALS = "aksara_goals_v1"
        const val CHANNEL_MOTIVATION = "aksara_motivation_v1"
        const val CHANNEL_BACKGROUND_SYNC = "aksara_bg_sync_v1"
        const val NOTIF_ID_CALL = 9101
        const val NOTIF_ID_CHAT = 9102
        const val NOTIF_ID_BG_SYNC = 9103
        const val NOTIF_ID_TARGET_ACHIEVED = 9104
        const val NOTIF_ID_MOTIVATION = 9105
        const val NOTIF_ID_REMINDER_BASE = 9200
        const val EXTRA_OPEN_TAB = "open_tab"
        const val TAB_CHAT = "chat"
        const val EXTRA_CALL_ACTION = "call_action"
        const val EXTRA_CALL_ID = "call_id"
        const val CALL_ACTION_ACCEPT = "accept_call"
        const val GROUP_CALLS = "aksara_group_calls"
        const val GROUP_CHAT = "aksara_group_chat"
        const val GROUP_ALARMS = "aksara_group_alarms"
        const val GROUP_GOALS = "aksara_group_goals"
        const val GROUP_SYNC = "aksara_group_sync"

        private val toneLock = Any()

        @Volatile
        private var isCallAudioActive: Boolean = false

        fun isCallAudioActiveNow(): Boolean = isCallAudioActive ||
            (sharedCallRingtone?.isPlaying == true) ||
            (sharedRingbackJob?.isActive == true)

        @Volatile
        private var sharedAlarmRingtone: Ringtone? = null
        @Volatile
        private var sharedAlarmStopJob: Job? = null
        @Volatile
        private var sharedAlarmWakeLock: PowerManager.WakeLock? = null

        @Volatile
        private var sharedCallRingtone: Ringtone? = null
        @Volatile
        private var sharedCallLoopJob: Job? = null
        @Volatile
        private var sharedRingbackJob: Job? = null
        @Volatile
        private var sharedToneGenerator: ToneGenerator? = null
        @Volatile
        private var sharedChimeRingtone: Ringtone? = null

        private fun getVibrator(context: Context): Vibrator? {
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
            }.getOrNull()
        }

        fun stopRoutineAlarm(context: Context? = null, notifId: Int? = null) {
            synchronized(toneLock) {
                sharedAlarmStopJob?.cancel()
                sharedAlarmStopJob = null
                runCatching { sharedAlarmRingtone?.stop() }
                sharedAlarmRingtone = null
                runCatching {
                    if (sharedAlarmWakeLock?.isHeld == true) {
                        sharedAlarmWakeLock?.release()
                    }
                }
                sharedAlarmWakeLock = null
            }
            if (context != null) {
                runCatching { getVibrator(context)?.cancel() }
                if (notifId != null) {
                    runCatching { NotificationManagerCompat.from(context).cancel(notifId) }
                }
            }
        }

        fun stopCallTones(context: Context? = null) {
            synchronized(toneLock) {
                sharedCallLoopJob?.cancel()
                sharedCallLoopJob = null
                sharedRingbackJob?.cancel()
                sharedRingbackJob = null
                runCatching { sharedCallRingtone?.stop() }
                sharedCallRingtone = null
                runCatching {
                    sharedToneGenerator?.stopTone()
                    sharedToneGenerator?.release()
                }
                sharedToneGenerator = null
                isCallAudioActive = false
            }
            if (context != null) {
                runCatching { getVibrator(context)?.cancel() }
            }
        }
    }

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
            "AKSARA Incoming Calls",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Incoming voice and video call ringtone alerts"
            enableVibration(true)
            enableLights(true)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            vibrationPattern = longArrayOf(0L, 600L, 400L, 600L, 400L)
            setSound(ringtoneSoundUri, ringtoneAudioAttr)
        }

        val chatAudioAttr = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val chatChannel = NotificationChannel(
            CHANNEL_CHAT,
            "AKSARA Messages",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Private chat message notifications"
            enableVibration(true)
            enableLights(true)
            setShowBadge(true)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            vibrationPattern = longArrayOf(0L, 180L, 90L, 220L)
            setSound(alertSoundUri, chatAudioAttr)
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
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            vibrationPattern = longArrayOf(0L, 450L, 200L, 450L, 200L, 450L)
            setSound(reminderSoundUri, reminderAudioAttr)
        }

        val goalsChannel = NotificationChannel(
            CHANNEL_GOALS,
            "Study Target Achievements",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when you complete your daily study target"
            enableVibration(true)
            enableLights(true)
            setShowBadge(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(alertSoundUri, alertAudioAttr)
        }

        val motivationChannel = NotificationChannel(
            CHANNEL_MOTIVATION,
            "Motivational Quotes",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Automatic motivational reminders controlled by Admin"
            enableVibration(false)
            enableLights(true)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(alertSoundUri, alertAudioAttr)
        }

        val syncChannel = NotificationChannel(
            CHANNEL_BACKGROUND_SYNC,
            "Background Alerts Active",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Keeps alerts and alarms active while closed"
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        }

        manager.createNotificationChannel(callChannel)
        manager.createNotificationChannel(chatChannel)
        manager.createNotificationChannel(reminderChannel)
        manager.createNotificationChannel(goalsChannel)
        manager.createNotificationChannel(motivationChannel)
        manager.createNotificationChannel(syncChannel)
    }

    fun buildOngoingSyncNotification(): Notification {
        ensureChannels()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            99,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_BACKGROUND_SYNC)
            .setSmallIcon(R.drawable.ic_stat_aksara)
            .setContentTitle("AKSARA")
            .setContentText("Alerts & alarms active")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .setGroup(GROUP_SYNC)
            .setSortKey("9_sync")
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setContentIntent(pi)
            .build()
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

    fun showIncomingCallNotification(signal: CallSignal) {
        if (!hasNotificationPermission()) return
        ensureChannels()
        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val openCallIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, TAB_CHAT)
            putExtra(EXTRA_CALL_ID, signal.callId)
        }
        val openCallPi = PendingIntent.getActivity(
            context,
            101,
            openCallIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val acceptIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, TAB_CHAT)
            putExtra(EXTRA_CALL_ACTION, CALL_ACTION_ACCEPT)
            putExtra(EXTRA_CALL_ID, signal.callId)
        }
        val acceptPi = PendingIntent.getActivity(
            context,
            103,
            acceptIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val declineIntent = Intent(context, BackgroundSyncReceiver::class.java).apply {
            action = BackgroundSyncReceiver.ACTION_DECLINE_CALL
            putExtra(EXTRA_CALL_ID, signal.callId)
        }
        val declinePi = PendingIntent.getBroadcast(
            context,
            104,
            declineIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val callTypeTitle = if (signal.mode == CallMode.VIDEO) {
            "📹 Incoming Video Call"
        } else {
            "📞 Incoming Voice Call"
        }
        val callerLabel = signal.caller.ifBlank { "AKSARA" }

        val publicVersion = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_stat_aksara)
            .setContentTitle(callTypeTitle)
            .setContentText("AKSARA Call ringing...")
            .build()

        val callBuilder = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_stat_aksara)
            .setContentTitle(callTypeTitle)
            .setContentText("$callerLabel calling...")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setGroup(GROUP_CALLS)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_ALL)
            .setSortKey("0_call")
            .setDefaults(NotificationCompat.DEFAULT_LIGHTS)
            .setPublicVersion(publicVersion)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setTimeoutAfter(60_000L)
            .setOnlyAlertOnce(false)
            .setContentIntent(openCallPi)
            .setFullScreenIntent(openCallPi, true)
            .setDeleteIntent(declinePi)
            .addAction(R.drawable.ic_stat_aksara, "Decline", declinePi)
            .addAction(R.drawable.ic_stat_aksara, "Answer", acceptPi)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            callBuilder.setSound(ringtoneUri)
            callBuilder.setVibrate(longArrayOf(0L, 600L, 400L, 600L, 400L))
        }
        val notification = callBuilder.build()
        notification.flags = notification.flags or Notification.FLAG_INSISTENT

        runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null && !pm.isInteractive) {
                @Suppress("DEPRECATION")
                val wl = pm.newWakeLock(
                    PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                    "aksara:incoming_call_wake"
                )
                wl.acquire(5_000L)
            }
        }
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
        val appCtx = context.applicationContext
        runCatching {
            runCatching { sharedChimeRingtone?.stop() }
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ringtone = RingtoneManager.getRingtone(appCtx, uri)?.apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                }
                play()
            }
            sharedChimeRingtone = ringtone
        }
        runCatching {
            val vib = getVibrator(appCtx)
            val pulse = longArrayOf(0L, 65L, 55L, 85L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib?.vibrate(VibrationEffect.createWaveform(pulse, -1))
            } else {
                @Suppress("DEPRECATION")
                vib?.vibrate(pulse, -1)
            }
        }
    }

    fun showChatMessageNotification(
        sender: String,
        preview: String,
        unreadCount: Int = 1,
        isPrivateLockActive: Boolean = true
    ): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannels()
        val msgSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val countLabel = if (unreadCount > 1) {
            "$unreadCount new messages waiting"
        } else {
            "New message received"
        }
        val titleText = if (isPrivateLockActive || sender.isBlank()) "AKSARA" else sender
        val bodyText = if (isPrivateLockActive || preview.isBlank()) {
            countLabel
        } else {
            preview.take(160)
        }
        val publicVersion = NotificationCompat.Builder(context, CHANNEL_CHAT)
            .setSmallIcon(R.drawable.ic_stat_aksara)
            .setContentTitle("AKSARA")
            .setContentText(countLabel)
            .build()

        val openPi = openChatPendingIntent(102)
        val style = if (!isPrivateLockActive && sender.isNotBlank() && preview.isNotBlank()) {
            NotificationCompat.BigTextStyle()
                .bigText(bodyText)
                .setSummaryText(if (unreadCount > 1) "$unreadCount unread" else "Message")
        } else {
            NotificationCompat.BigTextStyle().bigText(countLabel)
        }

        val chatBuilder = NotificationCompat.Builder(context, CHANNEL_CHAT)
            .setSmallIcon(R.drawable.ic_stat_aksara)
            .setContentTitle(titleText)
            .setContentText(bodyText)
            .setSubText(if (unreadCount > 1) "$unreadCount unread" else "AKSARA")
            .setStyle(style)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setGroup(GROUP_CHAT)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_ALL)
            .setSortKey("2_chat")
            .setDefaults(NotificationCompat.DEFAULT_LIGHTS)
            .setPublicVersion(publicVersion)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setNumber(unreadCount)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setOnlyAlertOnce(false)
            .setAutoCancel(true)
            .addAction(R.drawable.ic_stat_aksara, "Open Chat", openPi)
            .setContentIntent(openPi)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            chatBuilder.setSound(msgSound)
            chatBuilder.setVibrate(longArrayOf(0L, 180L, 90L, 220L))
        }
        val notification = chatBuilder.build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_CHAT, notification)
            true
        }.getOrDefault(false)
    }

    fun showTargetAchievedNotification(userName: String, targetLabel: String): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannels()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            9104,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val firstName = userName.trim().substringBefore(" ").ifBlank { "Champ" }
        val body = "Great work, $firstName! You reached today's study target ($targetLabel)."
        val notification = NotificationCompat.Builder(context, CHANNEL_GOALS)
            .setSmallIcon(R.drawable.ic_stat_aksara)
            .setContentTitle("Daily Target Achieved!")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setGroup(GROUP_GOALS)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_TARGET_ACHIEVED, notification)
            true
        }.getOrDefault(false)
    }

    fun showMotivationNotification(quote: String): Boolean {
        val clean = quote.trim()
        if (clean.isEmpty() || !hasNotificationPermission()) return false
        ensureChannels()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            9105,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_MOTIVATION)
            .setSmallIcon(R.drawable.ic_stat_aksara)
            .setContentTitle("Stay Focused • Daily Boost")
            .setContentText(clean)
            .setStyle(NotificationCompat.BigTextStyle().bigText(clean))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setGroup(GROUP_GOALS)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_MOTIVATION, notification)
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
        val notifId = RoutineReminderScheduler.notifIdFor(reminderId)
        val stopIntent = Intent(context, RoutineReminderReceiver::class.java).apply {
            action = RoutineReminderReceiver.ACTION_STOP_ROUTINE_ALARM
            putExtra(RoutineReminderReceiver.EXTRA_NOTIF_ID, notifId)
        }
        val stopPi = PendingIntent.getBroadcast(
            context,
            notifId + 1000,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val bodyText = "It's time ($timeLabel) — complete your routine and mark Done in Notes!"
        val callBusy = isCallAudioActiveNow()
        val alarmBuilder = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_aksara)
            .setContentTitle("⏰ AKSARA Routine: $title")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(if (callBusy) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setGroup(GROUP_ALARMS)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setSortKey("1_alarm_${reminderId}")
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_LIGHTS)
            .setSilent(callBusy)
            .addAction(R.drawable.ic_stat_aksara, "Stop Alarm", stopPi)
            .setDeleteIntent(stopPi)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(pi)
        if (!callBusy && Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            alarmBuilder.setSound(alarmSound)
            alarmBuilder.setVibrate(longArrayOf(0L, 450L, 200L, 450L, 200L, 450L))
        }
        val notification = alarmBuilder.build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
            true
        }.getOrDefault(false)
    }

    fun playRoutineAlarmBurst() {
        val appCtx = context.applicationContext
        if (isCallAudioActiveNow()) return
        stopRoutineAlarm(appCtx)
        runCatching {
            val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val wl = runCatching {
                pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aksara:routine_alarm_wl")?.apply {
                    acquire(15_000L)
                }
            }.getOrNull()

            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ringtone = RingtoneManager.getRingtone(appCtx, uri)?.apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    isLooping = true
                }
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                play()
            }

            synchronized(toneLock) {
                sharedAlarmWakeLock = wl
                sharedAlarmRingtone = ringtone
                sharedAlarmStopJob = CoroutineScope(Dispatchers.Default).launch {
                    delay(12_000L)
                    stopRoutineAlarm(appCtx)
                }
            }

            val vib = getVibrator(appCtx)
            val pattern = longArrayOf(0L, 500L, 250L, 500L, 250L, 500L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vib?.vibrate(pattern, -1)
            }
        }
    }

    fun startIncomingRingtone() {
        val appCtx = context.applicationContext
        stopRoutineAlarm(appCtx)
        stopCallTones(appCtx)
        isCallAudioActive = true
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ringtone = RingtoneManager.getRingtone(appCtx, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    isLooping = true
                }
                play()
            }

            val vib = getVibrator(appCtx)
            val vibPattern = longArrayOf(0L, 600L, 500L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib?.vibrate(VibrationEffect.createWaveform(vibPattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vib?.vibrate(vibPattern, 0)
            }

            synchronized(toneLock) {
                sharedCallRingtone = ringtone
                sharedCallLoopJob = CoroutineScope(Dispatchers.Default).launch {
                    val startedAt = System.currentTimeMillis()
                    while (isActive && System.currentTimeMillis() - startedAt < 65_000L) {
                        delay(2_200L)
                        val r = sharedCallRingtone ?: break
                        if (!r.isPlaying) {
                            runCatching { r.play() }
                        }
                    }
                    stopCallTones(appCtx)
                }
            }
        }
    }

    fun startOutgoingRingback(scope: CoroutineScope) {
        val appCtx = context.applicationContext
        stopRoutineAlarm(appCtx)
        stopCallTones(appCtx)
        isCallAudioActive = true
        val job = scope.launch(Dispatchers.Default) {
            runCatching {
                val tg = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 55)
                synchronized(toneLock) { sharedToneGenerator = tg }
                while (isActive) {
                    tg.startTone(ToneGenerator.TONE_SUP_RINGTONE, 1000)
                    delay(3000L)
                }
            }
        }
        synchronized(toneLock) {
            sharedRingbackJob = job
        }
    }

    fun stopTones() {
        stopCallTones(context.applicationContext)
    }
}
