package com.example.notifications

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import com.example.data.AuthCredentials
import com.example.data.CallSignalStatus
import com.example.data.FirebaseRtdbClient
import com.example.data.PlannerJsonCodec
import com.example.data.PlannerStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Lightweight background receiver that polls Firebase RTDB when the app is
 * backgrounded or closed so private chat and call notifications still arrive.
 */
class BackgroundSyncReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val storage = PlannerStorage(appContext)
        val activeUser = storage.getActiveSessionUser()

        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                if (activeUser != null) {
                    scheduleNext(appContext, delayMs = 15_000L)
                }
                return
            }
        }

        if (activeUser == null) {
            cancel(appContext)
            return
        }

        // Reschedule first so polling survives even if the network call times out
        scheduleNext(appContext, delayMs = POLL_INTERVAL_MS)

        // Always poll when screen is off, locked, or app is not actively in foreground
        if (isActivelyVisibleToUser(appContext)) return

        val pendingResult = goAsync()
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = runCatching {
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aksara:bg_notif_wl")?.apply {
                acquire(10_000L)
            }
        }.getOrNull()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                checkRemoteNotifications(appContext, storage, activeUser)
            } catch (_: Throwable) {
                // Swallow to keep receiver reliable; next scheduled alarm will retry
            } finally {
                runCatching {
                    if (wakeLock?.isHeld == true) wakeLock.release()
                }
                runCatching { pendingResult.finish() }
            }
        }
    }

    private suspend fun checkRemoteNotifications(
        context: Context,
        storage: PlannerStorage,
        activeUser: String
    ) {
        val rtdb = FirebaseRtdbClient()
        val notifier = PlannerNotifier(context)

        val remoteAuth = rtdb.fetchAuthConfig().getOrNull()
        val authConfig = if (remoteAuth != null) {
            storage.saveAuthConfig(remoteAuth)
            remoteAuth
        } else {
            storage.loadAuthConfig()
        }

        val isSuppressed = activeUser != AuthCredentials.USER_RAHUL &&
            authConfig.userChatNotificationsDisabled
        if (isSuppressed) {
            notifier.cancelChatMessageNotification()
            notifier.cancelIncomingCallNotification()
            return
        }

        if (!notifier.hasNotificationPermission()) return

        // 1. Check for fresh incoming messages
        val remoteChat = rtdb.fetchChat().getOrNull()
        if (remoteChat != null) {
            val localChat = storage.loadChatState()
            val merged = PlannerJsonCodec.mergeChatStates(localChat, remoteChat)
            storage.saveChatState(merged)

            val notifiedMsgIds = storage.loadNotifiedMessageIds()
            val unseenIncoming = merged.messages.filter { it.sender != activeUser && !it.seen }
            val fresh = unseenIncoming.filter { it.id !in notifiedMsgIds }
            if (fresh.isNotEmpty()) {
                val posted = notifier.showChatMessageNotification(
                    sender = "AKSARA",
                    preview = "Nayi notification aayi hai",
                    unreadCount = unseenIncoming.size,
                    isPrivateLockActive = true
                )
                if (posted) {
                    storage.saveNotifiedMessageIds(notifiedMsgIds + fresh.map { it.id })
                }
            }
        }

        // 2. Check for fresh incoming ringing call
        val remoteCall = rtdb.fetchCallSignal().getOrNull()
        val now = System.currentTimeMillis()
        if (remoteCall != null &&
            remoteCall.callee == activeUser &&
            remoteCall.status == CallSignalStatus.RINGING &&
            (now - remoteCall.createdAt) in 0..60_000L
        ) {
            val notifiedCallIds = storage.loadNotifiedCallIds()
            if (remoteCall.callId !in notifiedCallIds) {
                notifier.showIncomingCallNotification(remoteCall)
                storage.saveNotifiedCallIds(notifiedCallIds + remoteCall.callId)
            }
        }
    }

    private fun isActivelyVisibleToUser(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val screenOn = pm?.isInteractive ?: true
        if (!screenOn) return false

        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val locked = km?.isKeyguardLocked ?: false
        if (locked) return false

        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    companion object {
        const val ACTION_POLL_NOTIFICATIONS = "com.example.aksara.ACTION_POLL_NOTIFICATIONS"
        private const val REQUEST_CODE = 87421
        private const val POLL_INTERVAL_MS = 25_000L

        fun scheduleNext(context: Context, delayMs: Long = POLL_INTERVAL_MS) {
            val appContext = context.applicationContext
            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = buildPendingIntent(appContext, create = true) ?: return
            val triggerAt = System.currentTimeMillis() + delayMs.coerceAtLeast(15_000L)
            runCatching {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms() -> {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                    }
                    Build.VERSION.SDK_INT in Build.VERSION_CODES.M..Build.VERSION_CODES.R -> {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> {
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                    }
                    else -> {
                        alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                    }
                }
            }.onFailure {
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                    } else {
                        alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                    }
                }
            }
        }

        fun cancel(context: Context) {
            val appContext = context.applicationContext
            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = buildPendingIntent(appContext, create = false) ?: return
            runCatching {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }

        private fun buildPendingIntent(context: Context, create: Boolean): PendingIntent? {
            val intent = Intent(context, BackgroundSyncReceiver::class.java).apply {
                action = ACTION_POLL_NOTIFICATIONS
            }
            val flags = if (create) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            }
            return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags)
        }
    }
}
