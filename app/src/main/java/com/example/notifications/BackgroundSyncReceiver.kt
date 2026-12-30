package com.example.notifications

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
import com.example.data.ChatMessage
import com.example.data.ChatSyncCoordinator
import com.example.data.FirebaseRtdbClient
import com.example.data.PlannerJsonCodec
import com.example.data.PlannerStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/**
 * Lightweight background receiver that polls Firebase RTDB when the app is
 * backgrounded or closed so private chat and call notifications still arrive,
 * and handles notification actions such as declining an incoming call.
 */
class BackgroundSyncReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val storage = PlannerStorage(appContext)
        val activeUser = storage.getActiveSessionUser()

        when (intent.action) {
            ACTION_DECLINE_CALL -> {
                val targetCallId = intent.getStringExtra(PlannerNotifier.EXTRA_CALL_ID).orEmpty()
                val notifier = PlannerNotifier(appContext)
                notifier.stopTones()
                notifier.cancelIncomingCallNotification()
                if (activeUser != null) {
                    val pendingResult = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            val rtdb = FirebaseRtdbClient()
                            val remoteCall = rtdb.fetchCallSignal().getOrNull()
                            if (remoteCall != null &&
                                (targetCallId.isBlank() || remoteCall.callId == targetCallId) &&
                                remoteCall.status == CallSignalStatus.RINGING
                            ) {
                                rtdb.saveCallSignal(
                                    remoteCall.copy(
                                        status = CallSignalStatus.DECLINED,
                                        updatedAt = System.currentTimeMillis()
                                    )
                                )
                            }
                        } catch (_: Throwable) {
                        } finally {
                            runCatching { pendingResult.finish() }
                        }
                    }
                }
                return
            }

            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                if (activeUser != null) {
                    NotificationSyncService.startIfLoggedIn(appContext)
                    scheduleNext(appContext, delayMs = 15_000L)
                }
                return
            }
        }

        if (activeUser == null) {
            cancel(appContext)
            NotificationSyncService.stop(appContext)
            return
        }

        // Ensure persistent SSE sync service stays running & reschedule fallback alarm
        NotificationSyncService.startIfLoggedIn(appContext)
        scheduleNext(appContext, delayMs = POLL_INTERVAL_MS)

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
            notifier.stopTones()
            return
        }

        // 1. Check for fresh incoming messages & acknowledge delivery when data is connected (ETag cached)
        val nowSync = System.currentTimeMillis()
        ChatSyncCoordinator.mutex.withLock {
            val fetchRes = rtdb.fetchChatWithETag(ChatSyncCoordinator.lastChatETag).getOrNull()
            if (fetchRes != null) {
                ChatSyncCoordinator.lastBgSyncAtMs = System.currentTimeMillis()
                if (!fetchRes.etag.isNullOrBlank()) {
                    ChatSyncCoordinator.lastChatETag = fetchRes.etag
                }
                val localChat = storage.loadChatState()
                val remoteChat = fetchRes.state
                var merged = if (!fetchRes.notModified && remoteChat != null) {
                    PlannerJsonCodec.mergeChatStates(localChat, remoteChat)
                } else {
                    localChat
                }
                var deliveredChanged = false
                var sentFlagChanged = false
                val remoteIndexUpdates = mutableMapOf<Int, ChatMessage>()
                if (!fetchRes.notModified && remoteChat != null) {
                    remoteChat.messages.forEachIndexed { idx, rm ->
                        if (rm.sender != activeUser && !rm.delivered) {
                            remoteIndexUpdates[idx] = rm.copy(
                                sentToServer = true,
                                delivered = true,
                                deliveredAt = if (rm.deliveredAt > 0L) rm.deliveredAt else nowSync
                            )
                        }
                    }
                }
                val ackedMessages = merged.messages.map { m ->
                    if (m.sender != activeUser && !m.delivered) {
                        deliveredChanged = true
                        m.copy(
                            sentToServer = true,
                            delivered = true,
                            deliveredAt = if (m.deliveredAt > 0L) m.deliveredAt else nowSync
                        )
                    } else if (!fetchRes.notModified && remoteChat != null && !m.sentToServer && remoteChat.messages.any { it.id == m.id }) {
                        sentFlagChanged = true
                        m.copy(sentToServer = true)
                    } else m
                }
                if (deliveredChanged || sentFlagChanged) {
                    merged = merged.copy(messages = ackedMessages, updatedAt = maxOf(nowSync, merged.updatedAt + 1L))
                }
                if (!fetchRes.notModified || deliveredChanged || sentFlagChanged) {
                    storage.saveChatState(merged)
                }
                if (deliveredChanged) {
                    if (remoteIndexUpdates.isNotEmpty()) {
                        rtdb.patchChatMessageTicks(remoteIndexUpdates, merged.updatedAt)
                            .onSuccess { ChatSyncCoordinator.lastChatETag = null }
                            .onFailure {
                                rtdb.saveChatWithETag(merged).onSuccess { newEtag ->
                                    if (!newEtag.isNullOrBlank()) ChatSyncCoordinator.lastChatETag = newEtag
                                }
                            }
                    } else {
                        rtdb.saveChatWithETag(merged).onSuccess { newEtag ->
                            if (!newEtag.isNullOrBlank()) ChatSyncCoordinator.lastChatETag = newEtag
                        }
                    }
                }

                if (notifier.hasNotificationPermission()) {
                    val notifiedMsgIds = storage.loadNotifiedMessageIds()
                    val unseenIncoming = merged.messages.filter { it.sender != activeUser && !it.seen }
                    val fresh = unseenIncoming.filter { it.id !in notifiedMsgIds }
                    if (fresh.isNotEmpty()) {
                        val lockChat = storage.loadUserPlanner(activeUser).security.lockChat
                        val latest = fresh.last()
                        val previewText = when {
                            latest.text.isNotBlank() -> latest.text
                            latest.photo.isNotBlank() -> "Photo"
                            latest.attachment != null -> "Attachment: ${latest.attachment.name}"
                            else -> "New message"
                        }
                        val posted = notifier.showChatMessageNotification(
                            sender = if (lockChat) "AKSARA" else latest.sender,
                            preview = if (lockChat) "New message received" else previewText,
                            unreadCount = unseenIncoming.size,
                            isPrivateLockActive = lockChat
                        )
                        if (posted) {
                            storage.saveNotifiedMessageIds(notifiedMsgIds + fresh.map { it.id })
                        }
                    }
                }
            }
        }

        if (!notifier.hasNotificationPermission()) return

        // 2. Check for fresh incoming ringing call
        val remoteCall = rtdb.fetchCallSignal().getOrNull()
        val now = System.currentTimeMillis()
        if (remoteCall != null &&
            remoteCall.callee == activeUser &&
            remoteCall.status == CallSignalStatus.RINGING &&
            (now - remoteCall.createdAt) in -300_000L..90_000L
        ) {
            if (remoteCall.deliveredAt <= 0L) {
                runCatching { rtdb.markCallDelivered(remoteCall.callId, now) }
            }
            val notifiedCallIds = storage.loadNotifiedCallIds()
            if (remoteCall.callId !in notifiedCallIds) {
                notifier.showIncomingCallNotification(remoteCall)
                notifier.startIncomingRingtone()
                storage.saveNotifiedCallIds(notifiedCallIds + remoteCall.callId)
            }
        } else if (remoteCall == null || remoteCall.status != CallSignalStatus.RINGING) {
            notifier.cancelIncomingCallNotification()
            notifier.stopTones()
        }
    }

    companion object {
        const val ACTION_POLL_NOTIFICATIONS = "com.example.aksara.ACTION_POLL_NOTIFICATIONS"
        const val ACTION_DECLINE_CALL = "com.example.aksara.ACTION_DECLINE_CALL"
        private const val REQUEST_CODE = 87421
        private const val POLL_INTERVAL_MS = 25_000L

        @Volatile
        private var uiResumedUnlocked: Boolean = false

        @Volatile
        private var chatActivelyOpen: Boolean = false

        fun updateUiVisibility(resumedUnlocked: Boolean, chatOpen: Boolean) {
            uiResumedUnlocked = resumedUnlocked
            chatActivelyOpen = resumedUnlocked && chatOpen
        }

        internal fun isChatOpenAndVisible(context: Context): Boolean {
            return isActivelyVisibleToUser(context) && chatActivelyOpen
        }

        internal fun isActivelyVisibleToUser(context: Context): Boolean {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val screenOn = pm?.isInteractive ?: true
            if (!screenOn) return false

            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            val locked = km?.isKeyguardLocked ?: false
            if (locked) return false

            return uiResumedUnlocked
        }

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
