package com.example.notifications

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.data.AppUpdateChecker
import com.example.data.AuthCredentials
import com.example.data.CallSignalStatus
import com.example.data.ChatMessage
import com.example.data.ChatSyncCoordinator
import com.example.data.FirebaseRtdbClient
import com.example.data.PlannerFormatting
import com.example.data.PlannerJsonCodec
import com.example.data.PlannerStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Calendar

/**
 * Persistent lightweight dataSync foreground service that maintains real-time
 * Firebase RTDB SSE listeners for private chat, incoming call alerts, and
 * routine alarm checks even when the app UI is closed or swiped away.
 */
class NotificationSyncService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watchJob: Job? = null
    private val checkMutex = Mutex()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        val storage = PlannerStorage(applicationContext)
        val activeUser = storage.getActiveSessionUser()
        if (activeUser == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        BackgroundSyncReceiver.scheduleNext(applicationContext, delayMs = 25_000L)
        startWatchers()
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val appCtx = applicationContext
        val storage = PlannerStorage(appCtx)
        if (storage.getActiveSessionUser() != null) {
            BackgroundSyncReceiver.updateUiVisibility(resumedUnlocked = false, chatOpen = false)
            BackgroundSyncReceiver.scheduleNext(appCtx, delayMs = 15_000L)
            runCatching { startIfLoggedIn(appCtx) }
        }
    }

    override fun onDestroy() {
        watchJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startAsForeground() {
        val notifier = PlannerNotifier(applicationContext)
        val notification = notifier.buildOngoingSyncNotification()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    PlannerNotifier.NOTIF_ID_BG_SYNC,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(PlannerNotifier.NOTIF_ID_BG_SYNC, notification)
            }
        }
    }

    private fun startWatchers() {
        val appCtx = applicationContext
        val rtdb = FirebaseRtdbClient()
        val storage = PlannerStorage(appCtx)
        val notifier = PlannerNotifier(appCtx)
        if (watchJob?.isActive == true) {
            serviceScope.launch { checkNow(appCtx, storage, rtdb, notifier) }
            return
        }

        watchJob = serviceScope.launch {
            launch { checkNow(appCtx, storage, rtdb, notifier) }

            // Real-time SSE listener for incoming chat messages (checks on initial connect & updates)
            launch {
                rtdb.observePathSse("chats/shared_dual_chat") { _ ->
                    checkNow(appCtx, storage, rtdb, notifier)
                }
            }

            // Real-time SSE listener for incoming call signals
            launch {
                rtdb.observePathSse("chats/call_session") { _ ->
                    checkNow(appCtx, storage, rtdb, notifier)
                }
            }

            // Real-time SSE listener for admin notification toggle / auth updates
            launch {
                rtdb.observePathSse("auth/credentials_config") { _ ->
                    checkNow(appCtx, storage, rtdb, notifier)
                }
            }

            // Periodic safety reconciliation & exact-minute routine backup check
            while (isActive) {
                delay(15_000L)
                val user = storage.getActiveSessionUser()
                if (user == null) {
                    stopSelf()
                    break
                }
                val uiRecentlySynced = BackgroundSyncReceiver.isActivelyVisibleToUser(appCtx) &&
                    (System.currentTimeMillis() - ChatSyncCoordinator.lastUiSyncAtMs) < 6_500L
                if (!uiRecentlySynced) {
                    checkNow(appCtx, storage, rtdb, notifier)
                }
                checkDueRoutineBackup(appCtx, storage, notifier)
            }
        }
    }

    private suspend fun checkNow(
        context: Context,
        storage: PlannerStorage,
        rtdb: FirebaseRtdbClient,
        notifier: PlannerNotifier
    ) = checkMutex.withLock {
        val activeUser = storage.getActiveSessionUser() ?: return@withLock

        val gate = rtdb.fetchAppUpdateGate().getOrNull() ?: storage.loadRequiredUpdateGate()
        if (gate != null && AppUpdateChecker.isUpdateRequired(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME, gate)) {
            storage.saveRequiredUpdateGate(gate)
            notifier.cancelChatMessageNotification()
            notifier.cancelIncomingCallNotification()
            notifier.stopTones()
            BackgroundSyncReceiver.cancel(context)
            stopSelf()
            return@withLock
        }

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
            return@withLock
        }

        val visibleUi = BackgroundSyncReceiver.isActivelyVisibleToUser(context)
        val chatOpenNow = BackgroundSyncReceiver.isChatOpenAndVisible(context)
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

                if (notifier.hasNotificationPermission() && !chatOpenNow) {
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

        if (!notifier.hasNotificationPermission()) return@withLock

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
            if (!visibleUi) {
                val notifiedCallIds = storage.loadNotifiedCallIds()
                if (remoteCall.callId !in notifiedCallIds) {
                    notifier.showIncomingCallNotification(remoteCall)
                    notifier.startIncomingRingtone()
                    storage.saveNotifiedCallIds(notifiedCallIds + remoteCall.callId)
                }
            }
        } else if (remoteCall == null || remoteCall.status != CallSignalStatus.RINGING) {
            notifier.cancelIncomingCallNotification()
            if (!visibleUi) {
                notifier.stopTones()
            }
        }
    }

    private fun checkDueRoutineBackup(
        context: Context,
        storage: PlannerStorage,
        notifier: PlannerNotifier
    ) {
        val user = storage.getActiveSessionUser() ?: return
        val now = System.currentTimeMillis()
        val today = PlannerFormatting.todayIso(now)
        val cal = PlannerFormatting.istCalendar(now)
        val hh = cal.get(Calendar.HOUR_OF_DAY)
        val mm = cal.get(Calendar.MINUTE)
        val planner = storage.loadUserPlanner(user)
        val todayDoneMap = planner.dailyRoutineDoneByDate[today].orEmpty()
        RoutineReminderScheduler.syncDoneForDate(context, today, todayDoneMap.filterValues { it }.keys)
        planner.routineReminders.filter {
            it.enabled && it.hour == hh && it.minute == mm &&
                todayDoneMap[it.id] != true &&
                !RoutineReminderScheduler.isDoneOnDate(context, it.id, today)
        }.forEach { r ->
            if (RoutineReminderScheduler.markFiredIfFresh(context, r.id, today, hh, mm)) {
                notifier.showRoutineReminderNotification(r.id, r.title, r.formattedTime12h())
                if (!PlannerNotifier.isCallAudioActiveNow()) {
                    notifier.playRoutineAlarmBurst()
                }
            }
        }

        // Admin-controlled motivational quote notifications (quiet hours 10 PM - 6 AM)
        val authConfig = storage.loadAuthConfig()
        val quotes = authConfig.motivationQuotes.filter { it.isNotBlank() }
        if (authConfig.motivationEnabled && quotes.isNotEmpty() && hh in 6..21 && notifier.hasNotificationPermission()) {
            val intervalMs = authConfig.motivationIntervalMinutes.coerceIn(30, 1440) * 60_000L
            val lastAt = storage.loadLastMotivationNotifiedAt()
            if (now - lastAt >= intervalMs) {
                val idx = storage.loadLastMotivationQuoteIndex().coerceAtLeast(0) % quotes.size
                if (notifier.showMotivationNotification(quotes[idx])) {
                    storage.saveLastMotivationNotifiedAt(now)
                    storage.saveLastMotivationQuoteIndex((idx + 1) % quotes.size)
                }
            }
        }
    }

    companion object {
        fun startIfLoggedIn(context: Context) {
            val appCtx = context.applicationContext
            val storage = PlannerStorage(appCtx)
            if (storage.getActiveSessionUser() == null) return
            if (!PlannerNotifier(appCtx).hasNotificationPermission()) return
            val intent = Intent(appCtx, NotificationSyncService::class.java)
            runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            runCatching {
                appCtx.stopService(Intent(appCtx, NotificationSyncService::class.java))
            }
        }
    }
}
