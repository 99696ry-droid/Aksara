package com.example.ui

import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AdminSystemBackupBundle
import com.example.data.AdminSystemBackupSummary
import com.example.data.AppUpdateChecker
import com.example.data.AppUpdateGateConfig
import com.example.data.AuthConfig
import com.example.data.AuthCredentials
import com.example.data.BackupSummaryCounts
import com.example.data.CallMediaEngine
import com.example.data.CallMode
import com.example.data.CallSignal
import com.example.data.CallSignalStatus
import com.example.data.ChatAttachment
import com.example.data.ChatMessage
import com.example.data.ChatNotification
import com.example.data.ChatReplyTarget
import com.example.data.ChatState
import com.example.data.ChatSyncCoordinator
import com.example.data.DailyTaskItem
import com.example.data.DailyTaskTemplate
import com.example.data.DayHistory
import com.example.data.DefaultCivilData
import com.example.data.DeviceSessionGuard
import com.example.data.DeviceSessionSlot
import com.example.data.FirebaseRtdbClient
import com.example.data.FullBackupBundle
import com.example.data.GoogleAuthHelper
import com.example.data.MediaUriHelper
import com.example.data.NoteItem
import com.example.data.NotesTaskItem
import com.example.data.PinAttemptLimiter
import com.example.data.PlannerAppData
import com.example.data.PlannerFormatting
import com.example.data.PlannerJsonCodec
import com.example.data.PlannerStorage
import com.example.data.RoutineReminder
import com.example.data.SecuritySettings
import com.example.data.StudyTaskPlanner
import com.example.data.SubjectItem
import com.example.data.TestRecordEntry
import com.example.data.TimerRolloverHelper
import com.example.data.TimerSession
import com.example.data.UserProfile
import com.example.data.VerifiedGoogleAccount
import com.example.data.VoicePlaybackState
import com.example.data.VoicePlayerController
import com.example.notifications.BackgroundSyncReceiver
import com.example.notifications.NotificationSyncService
import com.example.notifications.PlannerNotifier
import com.example.notifications.RoutineReminderScheduler
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

enum class AppTab(val label: String) {
    DASHBOARD("Dashboard"),
    PLANNER("Planner"),
    STUDY_DAY("Daily Report"),
    NOTES("Notes"),
    CHAT("Chat"),
    LOGIN("Login")
}

enum class PlannerFilter(val label: String) {
    ALL("All"),
    COMPLETED("Completed ✓"),
    NON_COMPLETED("Pending ⏳")
}

enum class CloudSyncStatus {
    CONNECTING,
    SYNCED,
    SYNCING,
    ERROR
}

data class ChatBannerAlert(
    val sender: String,
    val preview: String,
    val unreadCount: Int
)

data class PlannerUiState(
    val currentUser: String? = null,
    val currentUserEmail: String? = null,
    val activeTab: AppTab = AppTab.DASHBOARD,
    val selectedDate: String = PlannerFormatting.todayIso(),
    val inspectedCalendarDate: String = PlannerFormatting.todayIso(),
    val calendarYear: Int = PlannerFormatting.istCalendar().get(Calendar.YEAR),
    val calendarMonth: Int = PlannerFormatting.istCalendar().get(Calendar.MONTH),
    val plannerData: PlannerAppData = DefaultCivilData.createUserState("Civil JE Aspirant"),
    val activeTimerSubId: String? = null,
    val timerDisplaySeconds: Long = 0L,
    val liveClockMillis: Long = System.currentTimeMillis(),
    val plannerFilter: PlannerFilter = PlannerFilter.ALL,
    val cloudSyncId: String = "civil_je_default_user",
    val cloudSyncStatus: CloudSyncStatus = CloudSyncStatus.CONNECTING,
    val isPinLocked: Boolean = false,
    val isChatUnlocked: Boolean = false,
    val authConfig: AuthConfig = AuthConfig(),
    val chatState: ChatState = ChatState(),
    val isPartnerOnline: Boolean = false,
    val isPartnerTyping: Boolean = false,
    val partnerPhoto: String = "",
    val isNetworkOnline: Boolean = true,
    val isOutgoingCallDelivered: Boolean = false,
    val replyTarget: ChatReplyTarget? = null,
    val pendingAttachment: ChatAttachment? = null,
    val activeCallSignal: CallSignal? = null,
    val incomingCallSignal: CallSignal? = null,
    val callSeconds: Long = 0L,
    val isCallMuted: Boolean = false,
    val isCallCamOff: Boolean = false,
    val chatBannerAlert: ChatBannerAlert? = null,
    val isDarkMode: Boolean = false,
    val requiredUpdateGate: AppUpdateGateConfig? = null,
    val isCheckingUpdate: Boolean = false,
    val loginMethod: String = "google",
    val isAdminLoggingIn: Boolean = false,
    val pendingMasterGoogleUser: String? = null,
    val isBlackTimerVisible: Boolean = false,
    val isViewingUserFromAdmin: Boolean = false,
    val activeDeviceSlots: Map<String, DeviceSessionSlot> = emptyMap(),
    val lastCloudBackupAt: Long = 0L,
    val isBackupBusy: Boolean = false,
    val toastMessage: String? = null,
    val loginError: String? = null
)

class PlannerViewModel(application: Application) : AndroidViewModel(application) {
    private val storage = PlannerStorage(application)
    private val rtdb = FirebaseRtdbClient()
    private val notifier = PlannerNotifier(application)
    private val callMediaEngine = CallMediaEngine(application, rtdb)
    private val voicePlayer = VoicePlayerController()
    private val deviceId = storage.getOrCreateDeviceId()

    val callMicLevel: StateFlow<Float> = callMediaEngine.micLevel
    val callRemoteVideoJpeg: StateFlow<ByteArray?> = callMediaEngine.remoteVideoJpeg
    val isCallSpeakerOn: StateFlow<Boolean> = callMediaEngine.isSpeakerOn
    val voicePlaybackState: StateFlow<VoicePlaybackState> = voicePlayer.playbackState

    private val _uiState = MutableStateFlow(
        PlannerUiState(
            cloudSyncId = storage.getCloudSyncId(),
            authConfig = storage.loadAuthConfig(),
            isDarkMode = storage.loadDarkMode(),
            requiredUpdateGate = storage.loadRequiredUpdateGate()?.takeIf { gate ->
                AppUpdateChecker.isUpdateRequired(
                    currentVersionCode = BuildConfig.VERSION_CODE,
                    currentVersionName = BuildConfig.VERSION_NAME,
                    gate = gate
                )
            } ?: run {
                storage.clearRequiredUpdateGate()
                null
            }
        )
    )
    val uiState: StateFlow<PlannerUiState> = _uiState.asStateFlow()

    private var syncJob: Job? = null
    private var debouncedPushJob: Job? = null
    private var debouncedBackupJob: Job? = null
    private val plannerPushMutex = Mutex()
    private val plannerPullMutex = Mutex()
    private val authSyncMutex = Mutex()
    private val authPushMutex = Mutex()
    @Volatile
    private var autoBackupInFlight: Boolean = false
    @Volatile
    private var lastPlannerETag: String? = null
    @Volatile
    private var lastPlannerSyncKey: String = ""
    @Volatile
    private var lastKnownRemoteUpdatedAt: Long = 0L
    @Volatile
    private var notifiedMessageIds: Set<String> = storage.loadNotifiedMessageIds()
    @Volatile
    private var notifiedCallIds: Set<String> = storage.loadNotifiedCallIds()

    @Synchronized
    private fun recordNotifiedMessages(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val next = notifiedMessageIds + ids
        if (next.size != notifiedMessageIds.size) {
            notifiedMessageIds = next
            storage.saveNotifiedMessageIds(next)
        }
    }

    @Synchronized
    private fun recordNotifiedCall(callId: String) {
        if (callId.isBlank()) return
        val next = notifiedCallIds + callId
        if (next.size != notifiedCallIds.size) {
            notifiedCallIds = next
            storage.saveNotifiedCallIds(next)
        }
    }
    private var pendingAcceptCallId: String? = null
    private var dismissedCallId: String? = null
    private var loggedCallSummaryId: String? = null
    private var isAppForeground: Boolean = false
    private var isLocalTyping: Boolean = false
    private var lastTypingPushMs: Long = 0L
    private var lastActivityMillis: Long = System.currentTimeMillis()
    private var lastPersistedActivityMillis: Long = 0L
    private var outgoingRingbackStartedForCallId: String? = null
    private var connectivityCallback: ConnectivityManager.NetworkCallback? = null
    private val pinAttemptLimiter = PinAttemptLimiter()

    private fun checkNetworkConnectedNow(): Boolean {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val activeNet = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(activeNet) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } else {
            @Suppress("DEPRECATION")
            cm.activeNetworkInfo?.isConnected == true
        }
    }

    private fun updateNetworkStatus(online: Boolean) {
        val prevOnline = _uiState.value.isNetworkOnline
        _uiState.update { state ->
            state.copy(
                isNetworkOnline = online,
                isOutgoingCallDelivered = if (online) state.isOutgoingCallDelivered else false
            )
        }
        val cur = _uiState.value
        val activeCall = cur.activeCallSignal
        if (!online && activeCall?.status == CallSignalStatus.RINGING) {
            outgoingRingbackStartedForCallId = null
            notifier.stopTones()
        } else if (online && !prevOnline &&
            activeCall != null &&
            activeCall.status == CallSignalStatus.RINGING &&
            activeCall.caller == cur.currentUser &&
            !cur.isOutgoingCallDelivered
        ) {
            viewModelScope.launch {
                val res = rtdb.saveCallSignal(activeCall)
                if (res.isSuccess && _uiState.value.activeCallSignal?.callId == activeCall.callId) {
                    _uiState.update { it.copy(isOutgoingCallDelivered = true) }
                    maybeStartOutgoingRingback()
                }
            }
        }
    }

    private fun maybeStartOutgoingRingback() {
        val st = _uiState.value
        val active = st.activeCallSignal ?: return
        val curUser = st.currentUser ?: return
        if (active.caller != curUser || active.status != CallSignalStatus.RINGING) return
        val reachable = st.isPartnerOnline || active.deliveredAt > 0L
        if (st.isNetworkOnline && st.isOutgoingCallDelivered && reachable) {
            if (outgoingRingbackStartedForCallId != active.callId) {
                outgoingRingbackStartedForCallId = active.callId
                notifier.startOutgoingRingback(viewModelScope)
            }
        }
    }

    private fun publishUiVisibility(state: PlannerUiState = _uiState.value) {
        val unlockedVisible = isAppForeground &&
            state.currentUser != null &&
            !state.isPinLocked &&
            state.requiredUpdateGate == null
        val chatOpen = unlockedVisible &&
            state.activeTab == AppTab.CHAT &&
            (!state.plannerData.security.lockChat || state.isChatUnlocked)
        BackgroundSyncReceiver.updateUiVisibility(
            resumedUnlocked = unlockedVisible,
            chatOpen = chatOpen
        )
    }

    fun requestAcceptCallFromNotification(callId: String) {
        if (callId.isBlank()) return
        pendingAcceptCallId = callId
        val incoming = _uiState.value.incomingCallSignal
        if (incoming != null && incoming.callId == callId) {
            pendingAcceptCallId = null
            acceptIncomingCall()
        } else {
            viewModelScope.launch {
                runCatching { pollCallSignaling() }
            }
        }
    }

    init {
        runCatching { storage.cleanupLegacyUnusedPrefs() }
        _uiState.update { it.copy(isNetworkOnline = checkNetworkConnectedNow()) }
        runCatching {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val cb = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        updateNetworkStatus(checkNetworkConnectedNow())
                    }

                    override fun onLost(network: Network) {
                        updateNetworkStatus(checkNetworkConnectedNow())
                    }

                    override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                        val valid = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                            networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                        updateNetworkStatus(valid)
                    }
                }
                connectivityCallback = cb
                cm.registerDefaultNetworkCallback(cb)
            }
        }
        startClockTicker()
        startVersionGateMonitor()
        viewModelScope.launch {
            runCatching { checkAppUpdateRequired(manual = false) }
            val resolvedAuth = runCatching { refreshAuthConfigFromCloud() }.getOrNull()
            if (resolvedAuth != null &&
                !resolvedAuth.adminMasterLoginEnabled &&
                _uiState.value.currentUser != null &&
                _uiState.value.loginMethod == "admin_master"
            ) {
                logout()
                _uiState.update {
                    it.copy(loginError = "Please continue with Google.")
                }
            }
        }
        val fbUser = runCatching { Firebase.auth.currentUser }.getOrNull()
        val verifiedGoogle = GoogleAuthHelper.verifyAuthorizedFirebaseUser(fbUser)
        val savedUser = storage.getActiveSessionUser()
        val savedMethod = storage.getActiveSessionMethod()
        val cachedAuth = storage.loadAuthConfig()
        if (verifiedGoogle != null) {
            val useSavedMaster = savedMethod == DeviceSessionGuard.SLOT_MASTER &&
                cachedAuth.adminMasterLoginEnabled &&
                savedUser != null &&
                GoogleAuthHelper.canAccountAccessTargetUser(verifiedGoogle, savedUser)
            val restoredUser = if (useSavedMaster) savedUser else verifiedGoogle.userName
            val restoredMethod = if (useSavedMaster) DeviceSessionGuard.SLOT_MASTER else DeviceSessionGuard.SLOT_GOOGLE
            val restoredEmail = if (useSavedMaster) {
                AuthCredentials.authorizedEmailOf(restoredUser)
            } else {
                verifiedGoogle.email
            }
            storage.saveActiveSessionUser(restoredUser)
            storage.saveActiveSessionMethod(restoredMethod)
            enterSession(
                userName = restoredUser,
                freshLogin = false,
                verifiedEmail = restoredEmail,
                loginMethod = restoredMethod
            )
        } else {
            storage.saveActiveSessionUser(null)
            storage.saveActiveSessionMethod(null)
            if (fbUser != null) {
                runCatching { Firebase.auth.signOut() }
                _uiState.update {
                    it.copy(loginError = "❌ Only authorized verified Gmail accounts can sign in.")
                }
            }
        }
    }

    fun recordUserActivity() {
        val state = _uiState.value
        if (state.currentUser == null || state.isPinLocked) return
        val now = System.currentTimeMillis()
        lastActivityMillis = now
        if (now - lastPersistedActivityMillis >= 10_000L) {
            lastPersistedActivityMillis = now
            storage.saveLastActivityAt(now)
        }
    }

    fun persistActivityTimestamp() {
        if (_uiState.value.currentUser != null && !_uiState.value.isPinLocked) {
            storage.saveLastActivityAt(lastActivityMillis)
        }
    }

    fun setAppForeground(foreground: Boolean) {
        isAppForeground = foreground
        val state = _uiState.value
        publishUiVisibility(state)
        if (foreground) {
            viewModelScope.launch {
                runCatching { checkAppUpdateRequired(manual = false) }
                val user = _uiState.value.currentUser
                if (user != null && _uiState.value.requiredUpdateGate == null) {
                    runCatching { refreshAuthConfigFromCloud() }
                    runCatching { pullPlannerFromCloud(_uiState.value.cloudSyncId, user, notify = false) }
                    val canReadChat = !_uiState.value.isPinLocked && _uiState.value.activeTab == AppTab.CHAT &&
                        (!_uiState.value.plannerData.security.lockChat || _uiState.value.isChatUnlocked)
                    runCatching { syncChatOnce(markSeenIfInChat = canReadChat) }
                }
            }
            if (state.requiredUpdateGate == null && state.incomingCallSignal != null && state.activeCallSignal == null) {
                notifier.startIncomingRingtone()
            }
        } else {
            val user = state.currentUser
            if (user != null && state.requiredUpdateGate == null) {
                isLocalTyping = false
                NotificationSyncService.startIfLoggedIn(getApplication())
                BackgroundSyncReceiver.scheduleNext(getApplication(), delayMs = 20_000L)
                viewModelScope.launch {
                    runCatching { rtdb.setChatPresence(user, deviceId, open = false, typing = false) }
                    runCatching { flushPendingPlannerPush(user) }
                    runCatching { flushPendingAuthConfig() }
                    runCatching { flushPendingAutoBackup(user) }
                }
            }
            if (state.activeCallSignal == null && state.incomingCallSignal == null) {
                notifier.stopTones()
            }
        }
    }

    private fun startVersionGateMonitor() {
        viewModelScope.launch {
            launch {
                rtdb.observePathSse("app_config/version_gate") { isInitial ->
                    if (!isInitial) {
                        runCatching { checkAppUpdateRequired(manual = false) }
                    }
                }
            }
            while (true) {
                delay(30_000L)
                runCatching { checkAppUpdateRequired(manual = false) }
            }
        }
    }

    fun refreshUpdateCheck() {
        viewModelScope.launch {
            checkAppUpdateRequired(manual = true)
        }
    }

    private suspend fun checkAppUpdateRequired(manual: Boolean = false) {
        if (manual) {
            _uiState.update { it.copy(isCheckingUpdate = true) }
        }
        val (rtdbRes, ghRes) = coroutineScope {
            val d1 = async { rtdb.fetchAppUpdateGate() }
            val d2 = async { rtdb.fetchLatestGithubReleaseGate() }
            d1.await() to d2.await()
        }
        val rtdbGate = rtdbRes.getOrNull()
        val ghGate = ghRes.getOrNull()
        val curCode = BuildConfig.VERSION_CODE
        val curName = BuildConfig.VERSION_NAME

        val requiredRtdb = rtdbGate?.takeIf { AppUpdateChecker.isUpdateRequired(curCode, curName, it) }
        val requiredGh = ghGate?.takeIf { AppUpdateChecker.isUpdateRequired(curCode, curName, it) }
        val chosenGate = when {
            requiredRtdb != null && requiredGh != null -> {
                if (AppUpdateChecker.compareVersionTags(requiredGh.latestVersionName, requiredRtdb.latestVersionName) > 0) {
                    requiredGh
                } else {
                    requiredRtdb
                }
            }
            requiredRtdb != null -> requiredRtdb
            else -> requiredGh
        }

        if (chosenGate != null) {
            storage.saveRequiredUpdateGate(chosenGate)
            notifier.stopTones()
            notifier.cancelIncomingCallNotification()
            notifier.cancelChatMessageNotification()
            callMediaEngine.stop(cleanupRemote = false, cleanupScope = viewModelScope)
            BackgroundSyncReceiver.cancel(getApplication())
            NotificationSyncService.stop(getApplication())
            _uiState.update {
                it.copy(
                    requiredUpdateGate = chosenGate,
                    isCheckingUpdate = false,
                    incomingCallSignal = null,
                    activeCallSignal = null,
                    chatBannerAlert = null
                )
            }
            publishUiVisibility(_uiState.value)
        } else if (rtdbRes.isSuccess || ghRes.isSuccess) {
            storage.clearRequiredUpdateGate()
            _uiState.update { it.copy(requiredUpdateGate = null, isCheckingUpdate = false) }
            publishUiVisibility(_uiState.value)
            if (manual) {
                showToast("✅ Your app is up to date")
            }
        } else {
            _uiState.update { it.copy(isCheckingUpdate = false) }
            if (manual) {
                showToast("⚠️ Check your internet connection to verify updates")
            }
        }
    }

    fun checkInactivityLock(nowMillis: Long = System.currentTimeMillis()) {
        val state = _uiState.value
        if (state.currentUser != null &&
            !state.isPinLocked &&
            state.activeCallSignal == null &&
            state.incomingCallSignal == null &&
            AuthCredentials.isInactivityTimedOut(lastActivityMillis, nowMillis)
        ) {
            _uiState.update { it.copy(isPinLocked = true, isChatUnlocked = false) }
        }
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            var lastKnownToday = PlannerFormatting.todayIso()
            var lastCheckedMinuteKey = ""
            val firedRoutineKeysToday = mutableSetOf<String>()
            while (true) {
                val msIntoSecond = System.currentTimeMillis() % 1000L
                val sleepMs = (1000L - msIntoSecond + 15L).coerceIn(100L, 1015L)
                delay(sleepMs)
                val now = System.currentTimeMillis()
                val today = PlannerFormatting.todayIso(now)
                val rolledOver = today != lastKnownToday
                if (rolledOver) {
                    lastKnownToday = today
                    firedRoutineKeysToday.clear()
                }
                var timedOutRinging = false
                var timerRolledOverPersist: PlannerAppData? = null
                _uiState.update { state ->
                    val nextSelectedDate = if (rolledOver && state.currentUser != null) today else state.selectedDate
                    var nextData = if (state.currentUser != null && rolledOver) {
                        ensureTasksForDate(state.plannerData, today)
                    } else state.plannerData
                    if (state.currentUser != null) {
                        val (rolledData, didRollTimer) = TimerRolloverHelper.rolloverToToday(nextData, today, now)
                        if (didRollTimer) {
                            nextData = rolledData
                            timerRolledOverPersist = rolledData
                        }
                    }
                    val activeCall = state.activeCallSignal
                    if (activeCall != null &&
                        activeCall.status == CallSignalStatus.RINGING &&
                        activeCall.caller == state.currentUser &&
                        (now - activeCall.createdAt) >= 45_000L
                    ) {
                        timedOutRinging = true
                    }
                    val nextCallSeconds = if (activeCall?.status == CallSignalStatus.ACCEPTED) {
                        activeCall.connectedSeconds(now)
                    } else {
                        0L
                    }
                    state.copy(
                        selectedDate = nextSelectedDate,
                        liveClockMillis = now,
                        timerDisplaySeconds = nextData.timerSession.currentSeconds(now),
                        plannerData = nextData,
                        callSeconds = nextCallSeconds
                    )
                }
                timerRolledOverPersist?.let { rolled ->
                    val u = _uiState.value.currentUser
                    if (u != null) {
                        val stamped = rolled.copy(owner = u, updatedAt = maxOf(now, rolled.updatedAt + 1L))
                        storage.saveUserPlanner(u, stamped)
                        storage.setPendingPlannerPush(u, true)
                        _uiState.update { it.copy(plannerData = stamped, timerDisplaySeconds = stamped.timerSession.currentSeconds(now)) }
                        viewModelScope.launch { flushPendingPlannerPush(u) }
                        showToast("🕛 Day changed — previous day's stopwatch saved automatically")
                    }
                }
                if (timedOutRinging) {
                    stopCall(recordSummary = true)
                    showToast("📵 Partner did not answer the call")
                }
                val curSnapshot = _uiState.value
                if (curSnapshot.currentUser != null && curSnapshot.requiredUpdateGate == null) {
                    val istCal = PlannerFormatting.istCalendar(now)
                    val hh = istCal.get(Calendar.HOUR_OF_DAY)
                    val mm = istCal.get(Calendar.MINUTE)
                    val minuteKey = "${today}_${hh}_$mm"
                    if (minuteKey != lastCheckedMinuteKey) {
                        lastCheckedMinuteKey = minuteKey
                        checkAndNotifyDailyTarget(now)
                        curSnapshot.plannerData.routineReminders.filter { r ->
                            r.enabled && r.hour == hh && r.minute == mm &&
                                !curSnapshot.plannerData.isRoutineDoneOn(today, r.id)
                        }.forEach { due ->
                            val fireToken = "${due.id}_$minuteKey"
                            if (firedRoutineKeysToday.add(fireToken) &&
                                RoutineReminderScheduler.markFiredIfFresh(getApplication(), due.id, today, hh, mm)
                            ) {
                                val callBusy = curSnapshot.activeCallSignal != null || curSnapshot.incomingCallSignal != null
                                notifier.showRoutineReminderNotification(
                                    reminderId = due.id,
                                    title = due.title,
                                    timeLabel = due.formattedTime12h()
                                )
                                if (!callBusy) {
                                    notifier.playRoutineAlarmBurst()
                                }
                                showToast("⏰ ${due.title} (${due.formattedTime12h()})")
                            }
                        }
                    }
                }
                checkInactivityLock(now)
            }
        }
    }

    private fun checkAndNotifyDailyTarget(nowMs: Long = System.currentTimeMillis()) {
        val state = _uiState.value
        val user = state.currentUser ?: return
        val today = PlannerFormatting.todayIso(nowMs)
        if (storage.loadLastTargetNotifiedDate(user) == today) return
        val targetSec = (state.plannerData.dailyTargetHours * 3600.0).toLong().coerceAtLeast(1800L)
        val savedToday = state.plannerData.dailyStudySec[today]?.values?.sum() ?: 0L
        val activeElapsed = if (state.plannerData.timerSession.effectiveDate(today) == today) {
            state.plannerData.timerSession.currentSeconds(nowMs)
        } else 0L
        if (savedToday + activeElapsed >= targetSec) {
            val hrs = state.plannerData.dailyTargetHours
            val label = if (hrs % 1.0 == 0.0) "${hrs.toInt()} Hr" else "$hrs Hr"
            storage.saveLastTargetNotifiedDate(user, today)
            notifier.showTargetAchievedNotification(user, label)
            showToast("🎉 Daily target achieved ($label)!")
        }
    }

    fun setBlackTimerVisible(visible: Boolean) {
        _uiState.update { it.copy(isBlackTimerVisible = visible) }
    }

    private suspend fun flushPendingAuthConfig() = withContext(NonCancellable) {
        authPushMutex.withLock {
            if (!storage.isPendingAuthConfigPush()) return@withLock
            val latestLocal = storage.loadAuthConfig()
            val res = rtdb.saveAuthConfig(latestLocal)
            if (res.isSuccess && storage.loadAuthConfig().updatedAt <= latestLocal.updatedAt) {
                storage.setPendingAuthConfigPush(false)
            }
        }
    }

    private suspend fun refreshAuthConfigFromCloud(): AuthConfig = authSyncMutex.withLock {
        if (storage.isPendingAuthConfigPush()) {
            flushPendingAuthConfig()
        }
        val local = storage.loadAuthConfig()
        val remote = rtdb.fetchAuthConfig().getOrNull()
        val resolved = when {
            remote != null && remote.updatedAt > local.updatedAt -> {
                storage.saveAuthConfig(remote)
                storage.setPendingAuthConfigPush(false)
                remote
            }
            remote != null && local.updatedAt > remote.updatedAt -> {
                storage.setPendingAuthConfigPush(true)
                flushPendingAuthConfig()
                local
            }
            remote == null && local.updatedAt > 0L -> {
                storage.setPendingAuthConfigPush(true)
                flushPendingAuthConfig()
                local
            }
            else -> local
        }
        _uiState.update { it.copy(authConfig = resolved) }
        val curState = _uiState.value
        if (isChatNotificationsSuppressed(curState)) {
            notifier.cancelChatMessageNotification()
            notifier.cancelIncomingCallNotification()
            notifier.stopTones()
            _uiState.update { it.copy(chatBannerAlert = null, incomingCallSignal = null) }
        }
        if (curState.currentUser != null &&
            curState.loginMethod == "admin_master" &&
            !resolved.adminMasterLoginEnabled
        ) {
            logout()
            _uiState.update {
                it.copy(loginError = "🔒 Security Key login has been disabled by Admin.")
            }
        }
        resolved
    }

    fun completeGoogleLogin(account: VerifiedGoogleAccount) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val slot = DeviceSessionGuard.SLOT_GOOGLE
            val remoteSlots = runCatching { rtdb.fetchDeviceSessions(account.userName).getOrNull() }.getOrNull()
            if (remoteSlots != null && !DeviceSessionGuard.isSlotAllowed(remoteSlots[slot], deviceId, now)) {
                _uiState.update {
                    it.copy(
                        loginError = "This Google login slot is already active on another device. Log out there first or use Security Key login."
                    )
                }
                return@launch
            }
            lastActivityMillis = now
            lastPersistedActivityMillis = now
            storage.saveLastActivityAt(now)
            storage.saveActiveSessionUser(account.userName)
            storage.saveActiveSessionMethod(slot)
            runCatching { rtdb.registerDeviceSession(account.userName, slot, deviceId) }
            enterSession(
                userName = account.userName,
                freshLogin = true,
                verifiedEmail = account.email,
                loginMethod = slot
            )
            showToast("✅ Welcome ${account.userName}")
        }
    }

    fun switchAccountByAdminPassword(password: String): Boolean {
        val passClean = password.trim()
        val isRahulAdmin = _uiState.value.currentUser == AuthCredentials.USER_RAHUL
        val sec = _uiState.value.plannerData.security
        val authCfg = _uiState.value.authConfig
        val effectiveMasterLock = authCfg.effectiveMasterLockPassword()
        val isValid = !isRahulAdmin ||
            passClean == effectiveMasterLock ||
            passClean == authCfg.effectiveAkshanshiMasterPassword() ||
            passClean == authCfg.effectiveRahulMasterPassword() ||
            (sec.pin.isNotBlank() && passClean == sec.pin) ||
            (sec.notesPin.isNotBlank() && passClean == sec.notesPin)
        if (!isValid) {
            showToast("❌ Invalid Password")
            return false
        }
        performAccountSwitch(isRahulAdmin)
        return true
    }

    fun switchAccountByBiometric() {
        val isRahulAdmin = _uiState.value.currentUser == AuthCredentials.USER_RAHUL
        performAccountSwitch(isRahulAdmin)
    }

    private fun performAccountSwitch(isRahulAdmin: Boolean) {
        viewModelScope.launch {
            val targetUser = if (isRahulAdmin) AuthCredentials.USER_AKSHANSHI else AuthCredentials.USER_RAHUL
            storage.saveActiveSessionUser(targetUser)
            storage.saveActiveSessionMethod("google")
            _uiState.update { it.copy(isViewingUserFromAdmin = isRahulAdmin) }
            enterSession(
                userName = targetUser,
                freshLogin = true,
                verifiedEmail = AuthCredentials.authorizedEmailOf(targetUser),
                loginMethod = "google"
            )
            showToast("✅ Switched to $targetUser")
        }
    }

    fun returnToAdminFromSecretSwitch() {
        if (!_uiState.value.isViewingUserFromAdmin) return
        viewModelScope.launch {
            val targetUser = AuthCredentials.USER_RAHUL
            storage.saveActiveSessionUser(targetUser)
            storage.saveActiveSessionMethod("google")
            _uiState.update { it.copy(isViewingUserFromAdmin = false) }
            enterSession(
                userName = targetUser,
                freshLogin = true,
                verifiedEmail = AuthCredentials.authorizedEmailOf(targetUser),
                loginMethod = "google"
            )
            switchTab(AppTab.NOTES)
        }
    }

    fun loginWithAdminMaster(rawPassword: String) {
        val passClean = rawPassword.trim()
        if (passClean.isEmpty()) {
            _uiState.update { it.copy(loginError = "⚠️ Enter Password.") }
            return
        }
        val targetUser = AuthCredentials.authenticateByMasterPasswordOnly(passClean, _uiState.value.authConfig)
        if (targetUser == null) {
            _uiState.update {
                it.copy(
                    isAdminLoggingIn = false,
                    loginError = "❌ Invalid Password."
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAdminLoggingIn = true, loginError = null) }
            val currentFbUser = runCatching { Firebase.auth.currentUser }.getOrNull()
            if (currentFbUser == null) {
                runCatching { Firebase.auth.signInAnonymously().await() }
            }
            storage.saveActiveSessionUser(targetUser)
            storage.saveActiveSessionMethod("google")
            enterSession(
                userName = targetUser,
                freshLogin = true,
                verifiedEmail = AuthCredentials.authorizedEmailOf(targetUser),
                loginMethod = "google"
            )
            _uiState.update { it.copy(isAdminLoggingIn = false) }
            showToast("✅ Welcome $targetUser")
        }
    }

    fun completeMasterGoogleLogin(account: VerifiedGoogleAccount) {
        val expectedUser = _uiState.value.pendingMasterGoogleUser
        if (expectedUser == null || !GoogleAuthHelper.canAccountAccessTargetUser(account, expectedUser)) {
            _uiState.update {
                it.copy(
                    isAdminLoggingIn = false,
                    pendingMasterGoogleUser = null,
                    loginError = "❌ Account does not match the entered Security Key."
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAdminLoggingIn = true, pendingMasterGoogleUser = null, loginError = null) }
            finalizeMasterGoogleSession(targetUser = expectedUser)
        }
    }

    fun cancelPendingMasterGoogleLogin(errorMessage: String? = null) {
        _uiState.update {
            it.copy(
                isAdminLoggingIn = false,
                pendingMasterGoogleUser = null,
                loginError = errorMessage
            )
        }
    }

    private suspend fun finalizeMasterGoogleSession(targetUser: String) {
        val now = System.currentTimeMillis()
        val slot = DeviceSessionGuard.SLOT_MASTER
        val refreshedAuth = runCatching { refreshAuthConfigFromCloud() }.getOrElse { _uiState.value.authConfig }
        if (!refreshedAuth.adminMasterLoginEnabled) {
            _uiState.update {
                it.copy(
                    isAdminLoggingIn = false,
                    pendingMasterGoogleUser = null,
                    loginError = "🔒 Security Key access is currently disabled."
                )
            }
            return
        }
        val remoteSlots = runCatching { rtdb.fetchDeviceSessions(targetUser).getOrNull() }.getOrNull()
        if (remoteSlots != null && !DeviceSessionGuard.isSlotAllowed(remoteSlots[slot], deviceId, now)) {
            _uiState.update {
                it.copy(
                    isAdminLoggingIn = false,
                    pendingMasterGoogleUser = null,
                    loginError = "Security Key slot is already active on another device (max 2 devices: 1 Google + 1 Security Key)."
                )
            }
            return
        }
        lastActivityMillis = now
        lastPersistedActivityMillis = now
        storage.saveLastActivityAt(now)
        storage.saveActiveSessionUser(targetUser)
        storage.saveActiveSessionMethod(slot)
        runCatching { rtdb.registerDeviceSession(targetUser, slot, deviceId) }
        _uiState.update { it.copy(isAdminLoggingIn = false, pendingMasterGoogleUser = null, loginError = null) }
        enterSession(
            userName = targetUser,
            freshLogin = true,
            verifiedEmail = AuthCredentials.authorizedEmailOf(targetUser),
            loginMethod = slot
        )
        showToast("🛡️ Signed in ($targetUser) • Syncing cloud data")
    }

    fun toggleAdminMasterLoginEnabled(enabled: Boolean) {
        val state = _uiState.value
        if (state.currentUser != AuthCredentials.USER_RAHUL) {
            showToast("🔒 Admin access required")
            return
        }
        val nextTs = maxOf(System.currentTimeMillis(), state.authConfig.updatedAt + 1L)
        val next = state.authConfig.copy(
            adminMasterLoginEnabled = enabled,
            updatedAt = nextTs
        )
        storage.saveAuthConfig(next)
        storage.setPendingAuthConfigPush(true)
        _uiState.update { it.copy(authConfig = next) }
        viewModelScope.launch {
            flushPendingAuthConfig()
        }
        showToast(if (enabled) "🛡️ Security Key access turned ON" else "🔒 Security Key access turned OFF")
    }

    private fun isChatNotificationsSuppressed(state: PlannerUiState = _uiState.value): Boolean {
        return state.currentUser != AuthCredentials.USER_RAHUL &&
            state.authConfig.userChatNotificationsDisabled
    }

    fun toggleUserChatNotificationsDisabled(disabled: Boolean) {
        val state = _uiState.value
        if (state.currentUser != AuthCredentials.USER_RAHUL) {
            showToast("🔒 Only Admin can change this setting")
            return
        }
        val nextTs = maxOf(System.currentTimeMillis(), state.authConfig.updatedAt + 1L)
        val next = state.authConfig.copy(
            userChatNotificationsDisabled = disabled,
            updatedAt = nextTs
        )
        storage.saveAuthConfig(next)
        storage.setPendingAuthConfigPush(true)
        _uiState.update { it.copy(authConfig = next) }
        viewModelScope.launch {
            flushPendingAuthConfig()
        }
        showToast(if (disabled) "🔕 User chat/call notifications muted" else "🔔 User chat/call notifications enabled")
    }

    fun updateAdminMasterPassword(targetUser: String, newPassword: String) {
        val state = _uiState.value
        if (state.currentUser != AuthCredentials.USER_RAHUL) {
            showToast("🔒 Admin access required")
            return
        }
        val cleaned = newPassword.trim()
        if (cleaned.length < 4) {
            showToast("⚠️ Enter a valid security key")
            return
        }
        val curCfg = state.authConfig
        val nextTs = maxOf(System.currentTimeMillis(), curCfg.updatedAt + 1L)
        val next = if (targetUser == AuthCredentials.USER_AKSHANSHI) {
            if (cleaned == curCfg.effectiveRahulMasterPassword()) {
                showToast("⚠️ Both security keys must be different")
                return
            }
            curCfg.copy(
                akshanshiMasterPassword = cleaned,
                akshanshiMasterCustom = cleaned != AuthCredentials.DEFAULT_AKSHANSHI_MASTER_PASSWORD,
                updatedAt = nextTs
            )
        } else {
            if (cleaned == curCfg.effectiveAkshanshiMasterPassword()) {
                showToast("⚠️ Both security keys must be different")
                return
            }
            curCfg.copy(
                rahulMasterPassword = cleaned,
                rahulMasterCustom = cleaned != AuthCredentials.DEFAULT_RAHUL_MASTER_PASSWORD,
                updatedAt = nextTs
            )
        }
        storage.saveAuthConfig(next)
        storage.setPendingAuthConfigPush(true)
        _uiState.update { it.copy(authConfig = next) }
        viewModelScope.launch {
            flushPendingAuthConfig()
        }
        showToast("🔑 Security key updated")
    }

    fun updateMasterLockPassword(newPassword: String) {
        val state = _uiState.value
        if (state.currentUser != AuthCredentials.USER_RAHUL) {
            showToast("🔒 Admin access required")
            return
        }
        val cleaned = newPassword.trim()
        if (cleaned.length < 4) {
            showToast("⚠️ Enter a valid Lock Master Password")
            return
        }
        val curCfg = state.authConfig
        val nextTs = maxOf(System.currentTimeMillis(), curCfg.updatedAt + 1L)
        val next = curCfg.copy(
            masterLockPassword = cleaned,
            masterLockCustom = cleaned != AuthCredentials.MASTER_PIN,
            updatedAt = nextTs
        )
        storage.saveAuthConfig(next)
        storage.setPendingAuthConfigPush(true)
        _uiState.update { it.copy(authConfig = next) }
        viewModelScope.launch {
            flushPendingAuthConfig()
        }
        showToast("🔐 Master Lock Password updated")
    }

    fun resetMasterLockPassword() {
        val state = _uiState.value
        if (state.currentUser != AuthCredentials.USER_RAHUL) {
            showToast("🔒 Admin access required")
            return
        }
        val next = state.authConfig.copy(
            masterLockPassword = AuthCredentials.MASTER_PIN,
            masterLockCustom = false,
            updatedAt = maxOf(System.currentTimeMillis(), state.authConfig.updatedAt + 1L)
        )
        storage.saveAuthConfig(next)
        storage.setPendingAuthConfigPush(true)
        _uiState.update { it.copy(authConfig = next) }
        viewModelScope.launch { flushPendingAuthConfig() }
        showToast("🔐 Master Lock Password reset to default")
    }

    fun resetAdminMasterPassword(targetUser: String) {
        val state = _uiState.value
        if (state.currentUser != AuthCredentials.USER_RAHUL) {
            showToast("🔒 Admin access required")
            return
        }
        val curCfg = state.authConfig
        val next = if (targetUser == AuthCredentials.USER_AKSHANSHI) {
            curCfg.copy(
                akshanshiMasterPassword = AuthCredentials.DEFAULT_AKSHANSHI_MASTER_PASSWORD,
                akshanshiMasterCustom = false,
                updatedAt = maxOf(System.currentTimeMillis(), curCfg.updatedAt + 1L)
            )
        } else {
            curCfg.copy(
                rahulMasterPassword = AuthCredentials.DEFAULT_RAHUL_MASTER_PASSWORD,
                rahulMasterCustom = false,
                updatedAt = maxOf(System.currentTimeMillis(), curCfg.updatedAt + 1L)
            )
        }
        storage.saveAuthConfig(next)
        storage.setPendingAuthConfigPush(true)
        _uiState.update { it.copy(authConfig = next) }
        viewModelScope.launch { flushPendingAuthConfig() }
        showToast("🔑 Login password reset to default")
    }

    fun toggleMotivationEnabled(enabled: Boolean) {
        val state = _uiState.value
        if (state.currentUser != AuthCredentials.USER_RAHUL) {
            showToast("🔒 Admin access required")
            return
        }
        val next = state.authConfig.copy(
            motivationEnabled = enabled,
            updatedAt = maxOf(System.currentTimeMillis(), state.authConfig.updatedAt + 1L)
        )
        storage.saveAuthConfig(next)
        storage.setPendingAuthConfigPush(true)
        _uiState.update { it.copy(authConfig = next) }
        viewModelScope.launch { flushPendingAuthConfig() }
        showToast(if (enabled) "💡 Motivational alerts turned ON" else "🔕 Motivational alerts turned OFF")
    }

    fun updateMotivationInterval(minutes: Int) {
        val state = _uiState.value
        if (state.currentUser != AuthCredentials.USER_RAHUL) {
            showToast("🔒 Admin access required")
            return
        }
        val safeMin = minutes.coerceIn(30, 1440)
        val next = state.authConfig.copy(
            motivationIntervalMinutes = safeMin,
            updatedAt = maxOf(System.currentTimeMillis(), state.authConfig.updatedAt + 1L)
        )
        storage.saveAuthConfig(next)
        storage.setPendingAuthConfigPush(true)
        _uiState.update { it.copy(authConfig = next) }
        viewModelScope.launch { flushPendingAuthConfig() }
        showToast("⏱️ Quote reminder set to every ${safeMin / 60}h")
    }

    fun addMotivationQuote(rawQuote: String) {
        val state = _uiState.value
        if (state.currentUser != AuthCredentials.USER_RAHUL) {
            showToast("🔒 Admin access required")
            return
        }
        val clean = rawQuote.trim()
        if (clean.length < 6) {
            showToast("⚠️ Enter a meaningful quote")
            return
        }
        val updatedQuotes = (state.authConfig.motivationQuotes + clean).distinct().take(30)
        val next = state.authConfig.copy(
            motivationQuotes = updatedQuotes,
            updatedAt = maxOf(System.currentTimeMillis(), state.authConfig.updatedAt + 1L)
        )
        storage.saveAuthConfig(next)
        storage.setPendingAuthConfigPush(true)
        _uiState.update { it.copy(authConfig = next) }
        viewModelScope.launch { flushPendingAuthConfig() }
        showToast("✨ Quote added")
    }

    fun deleteMotivationQuote(quote: String) {
        val state = _uiState.value
        if (state.currentUser != AuthCredentials.USER_RAHUL) {
            showToast("🔒 Admin access required")
            return
        }
        val remaining = state.authConfig.motivationQuotes.filterNot { it == quote }
        if (remaining.isEmpty()) {
            showToast("⚠️ Keep at least one quote")
            return
        }
        val next = state.authConfig.copy(
            motivationQuotes = remaining,
            updatedAt = maxOf(System.currentTimeMillis(), state.authConfig.updatedAt + 1L)
        )
        storage.saveAuthConfig(next)
        storage.setPendingAuthConfigPush(true)
        _uiState.update { it.copy(authConfig = next) }
        viewModelScope.launch { flushPendingAuthConfig() }
        showToast("🗑️ Quote removed")
    }

    fun sendTestMotivationQuote() {
        val state = _uiState.value
        if (state.currentUser != AuthCredentials.USER_RAHUL) {
            showToast("🔒 Admin access required")
            return
        }
        val quotes = state.authConfig.motivationQuotes.ifEmpty { AuthConfig.DEFAULT_MOTIVATION_QUOTES }
        val idx = storage.loadLastMotivationQuoteIndex().coerceAtLeast(0) % quotes.size
        val sent = notifier.showMotivationNotification(quotes[idx])
        if (sent) {
            storage.saveLastMotivationQuoteIndex((idx + 1) % quotes.size)
            showToast("💡 Test quote notification sent")
        } else {
            showToast("⚠️ Enable notification permission first")
        }
    }

    fun setLoginError(message: String?) {
        _uiState.update { it.copy(loginError = message) }
    }

    private fun enterSession(
        userName: String,
        freshLogin: Boolean = false,
        verifiedEmail: String? = AuthCredentials.authorizedEmailOf(userName),
        loginMethod: String = "google"
    ) {
        val today = PlannerFormatting.todayIso()
        val now = System.currentTimeMillis()
        val savedLastActivity = storage.loadLastActivityAt()
        val inactivityTimedOut = !freshLogin && savedLastActivity > 0L &&
            AuthCredentials.isInactivityTimedOut(savedLastActivity, now)
        if (freshLogin || !inactivityTimedOut) {
            lastActivityMillis = now
            lastPersistedActivityMillis = now
            storage.saveLastActivityAt(now)
        } else {
            lastActivityMillis = savedLastActivity
        }

        val loadedLocal = storage.loadUserPlanner(userName)
        val hasSaved = storage.hasSavedUserPlanner(userName)
        val migratedLocal = if (hasSaved && loadedLocal.statsResetVersion < DefaultCivilData.CURRENT_STATS_RESET_VERSION) {
            DefaultCivilData.resetRecordedStatsData(loadedLocal).also {
                storage.saveUserPlanner(userName, it)
            }
        } else {
            loadedLocal
        }
        val localPlanner = if (hasSaved) {
            val withTasks = ensureTasksForDate(migratedLocal, today)
            val (rolled, didRoll) = TimerRolloverHelper.rolloverToToday(withTasks, today, now)
            if (didRoll) {
                val stamped = rolled.copy(owner = userName, updatedAt = maxOf(now, rolled.updatedAt + 1L))
                storage.saveUserPlanner(userName, stamped)
                storage.setPendingPlannerPush(userName, true)
                stamped
            } else withTasks
        } else {
            migratedLocal
        }
        val localChat = storage.loadChatState()
        val persistedMsgIds = storage.loadNotifiedMessageIds()
        notifiedMessageIds = persistedMsgIds + localChat.messages.filter { it.sender == userName || it.seen }.map { it.id }.toSet()
        storage.saveNotifiedMessageIds(notifiedMessageIds)
        notifiedCallIds = storage.loadNotifiedCallIds()
        dismissedCallId = null
        loggedCallSummaryId = null
        lastPlannerSyncKey = ""
        lastPlannerETag = null
        lastKnownRemoteUpdatedAt = 0L
        ChatSyncCoordinator.reset()
        val defaultActiveSub = resolveActiveTimerSubId(localPlanner)

        val cal = PlannerFormatting.istCalendar()
        val partner = AuthCredentials.partnerOf(userName)
        val cachedPartnerPhoto = storage.loadPartnerPhoto(partner)
        val lastBackupAt = storage.loadLastCloudBackupAt(userName)
        _uiState.update {
            it.copy(
                currentUser = userName,
                currentUserEmail = verifiedEmail ?: AuthCredentials.authorizedEmailOf(userName),
                loginMethod = loginMethod,
                activeTab = AppTab.DASHBOARD,
                selectedDate = today,
                inspectedCalendarDate = today,
                calendarYear = cal.get(Calendar.YEAR),
                calendarMonth = cal.get(Calendar.MONTH),
                plannerData = localPlanner,
                activeTimerSubId = defaultActiveSub,
                timerDisplaySeconds = localPlanner.timerSession.currentSeconds(),
                isPinLocked = !freshLogin && (localPlanner.security.lockOnStart || inactivityTimedOut),
                isChatUnlocked = false,
                chatState = localChat,
                partnerPhoto = cachedPartnerPhoto,
                lastCloudBackupAt = lastBackupAt,
                cloudSyncStatus = CloudSyncStatus.CONNECTING,
                isDarkMode = storage.loadDarkMode(),
                loginError = null
            )
        }
        syncRoutineAlarmSchedule(localPlanner.routineReminders, localPlanner.dailyRoutineDoneByDate)
        publishUiVisibility(_uiState.value)
        NotificationSyncService.startIfLoggedIn(getApplication())
        BackgroundSyncReceiver.scheduleNext(getApplication(), delayMs = 20_000L)
        startCloudSyncLoop()
    }

    fun toggleDarkMode(enabled: Boolean) {
        storage.saveDarkMode(enabled)
        _uiState.update { it.copy(isDarkMode = enabled) }
    }

    fun logout() {
        val user = _uiState.value.currentUser
        stopCall(recordSummary = false)
        voicePlayer.stop()
        notifier.stopTones()
        PlannerNotifier.stopRoutineAlarm(getApplication())
        notifier.cancelIncomingCallNotification()
        notifier.cancelChatMessageNotification()
        syncJob?.cancel()
        debouncedPushJob?.cancel()
        debouncedBackupJob?.cancel()
        lastPlannerSyncKey = ""
        lastPlannerETag = null
        lastKnownRemoteUpdatedAt = 0L
        ChatSyncCoordinator.reset()
        notifiedMessageIds = emptySet()
        notifiedCallIds = emptySet()
        storage.clearNotifiedTracking()
        BackgroundSyncReceiver.cancel(getApplication())
        NotificationSyncService.stop(getApplication())
        storage.saveActiveSessionUser(null)
        storage.saveActiveSessionMethod(null)
        val logoutMethod = _uiState.value.loginMethod
        if (user != null) {
            viewModelScope.launch {
                runCatching { flushPendingPlannerPush(user) }
                runCatching { flushPendingAuthConfig() }
                runCatching { flushPendingAutoBackup(user) }
                runCatching { rtdb.setChatPresence(user, deviceId, open = false) }
                runCatching { rtdb.releaseDeviceSession(user, logoutMethod, deviceId) }
            }
        }
        _uiState.update {
            PlannerUiState(
                cloudSyncId = storage.getCloudSyncId(),
                authConfig = storage.loadAuthConfig(),
                isDarkMode = storage.loadDarkMode()
            )
        }
        publishUiVisibility(_uiState.value)
    }

    fun switchTab(tab: AppTab) {
        _uiState.update { state ->
            val canReadAfterSwitch = tab == AppTab.CHAT && (!state.plannerData.security.lockChat || state.isChatUnlocked)
            state.copy(
                activeTab = tab,
                isChatUnlocked = if (tab == AppTab.CHAT) state.isChatUnlocked else false,
                chatBannerAlert = if (canReadAfterSwitch) null else state.chatBannerAlert
            )
        }
        publishUiVisibility(_uiState.value)
        val user = _uiState.value.currentUser ?: return
        val canReadChat = tab == AppTab.CHAT && (!_uiState.value.plannerData.security.lockChat || _uiState.value.isChatUnlocked)
        if (canReadChat) {
            notifier.cancelChatMessageNotification()
        }
        viewModelScope.launch {
            runCatching { rtdb.setChatPresence(user, deviceId, open = canReadChat) }
            runCatching { pullPlannerFromCloud(_uiState.value.cloudSyncId, user, notify = false) }
            runCatching { refreshAuthConfigFromCloud() }
            if (canReadChat) {
                runCatching { syncChatOnce(markSeenIfInChat = true) }
            }
        }
    }

    fun openChatFromNotification() {
        if (_uiState.value.currentUser != null) {
            _uiState.update { it.copy(chatBannerAlert = null) }
            notifier.cancelChatMessageNotification()
            switchTab(AppTab.CHAT)
        }
    }

    fun dismissChatBanner() {
        _uiState.update { it.copy(chatBannerAlert = null) }
    }

    fun setChatTyping(typing: Boolean) {
        val state = _uiState.value
        val user = state.currentUser ?: return
        val now = System.currentTimeMillis()
        if (typing == isLocalTyping && (!typing || now - lastTypingPushMs < 1_800L)) return
        isLocalTyping = typing
        lastTypingPushMs = now
        viewModelScope.launch {
            runCatching {
                rtdb.setChatPresence(
                    userName = user,
                    deviceId = deviceId,
                    open = isAppForeground,
                    typing = typing
                )
            }
        }
    }

    fun refreshUnreadChatNotifications() {
        val state = _uiState.value
        val user = state.currentUser ?: return
        NotificationSyncService.startIfLoggedIn(getApplication())
        if (isChatNotificationsSuppressed(state)) {
            notifier.cancelChatMessageNotification()
            _uiState.update { it.copy(chatBannerAlert = null) }
            return
        }
        val canReadChat = !state.isPinLocked && state.activeTab == AppTab.CHAT &&
            (!state.plannerData.security.lockChat || state.isChatUnlocked)
        if (canReadChat) return
        val unseen = state.chatState.messages.filter { it.sender != user && !it.seen }
        val freshToNotify = unseen.filter { !notifiedMessageIds.contains(it.id) }
        if (freshToNotify.isNotEmpty()) {
            val posted = notifier.showChatMessageNotification(
                sender = "AKSARA",
                preview = "New message received",
                unreadCount = unseen.size,
                isPrivateLockActive = true
            )
            if (posted) {
                recordNotifiedMessages(freshToNotify.map { it.id })
            }
        }
    }

    private fun startCloudSyncLoop() {
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            val user = _uiState.value.currentUser ?: return@launch
            val syncId = _uiState.value.cloudSyncId
            val partner = AuthCredentials.partnerOf(user)

            coroutineScope {
                launch { runCatching { refreshAuthConfigFromCloud() } }
                launch { runCatching { pullPlannerFromCloud(syncId, user, notify = false, bypassETag = true, forceMerge = true) } }
                launch { runCatching { pullPartnerProfile(syncId, partner) } }
                launch {
                    val initialCanReadChat = _uiState.value.activeTab == AppTab.CHAT &&
                        (!_uiState.value.plannerData.security.lockChat || _uiState.value.isChatUnlocked)
                    runCatching { syncChatOnce(markSeenIfInChat = initialCanReadChat) }
                }
                launch { runCatching { pollCallSignaling() } }
            }

            // Real-time SSE listener for current user's planner (shared by Google + Master login across devices)
            launch {
                rtdb.observePathSse(rtdb.plannerPath(syncId, user)) { isInitial ->
                    val st = _uiState.value
                    val curUser = st.currentUser ?: return@observePathSse
                    if (curUser == user && st.cloudSyncId == syncId && !isInitial) {
                        runCatching {
                            pullPlannerFromCloud(syncId, curUser, notify = false, bypassETag = true)
                        }
                    }
                }
            }

            // Real-time SSE listener for shared chat
            launch {
                rtdb.observePathSse("chats/shared_dual_chat") { isInitial ->
                    if (!isInitial) {
                        val st = _uiState.value
                        if (st.currentUser != null) {
                            val canReadChat = !st.isPinLocked && st.activeTab == AppTab.CHAT &&
                                (!st.plannerData.security.lockChat || st.isChatUnlocked)
                            runCatching { syncChatOnce(markSeenIfInChat = canReadChat) }
                        }
                    }
                }
            }

            // Real-time SSE listener for global security/master config
            launch {
                rtdb.observePathSse("auth/credentials_config") { isInitial ->
                    if (!isInitial && _uiState.value.currentUser != null) {
                        runCatching { refreshAuthConfigFromCloud() }
                    }
                }
            }

            // Real-time SSE listener for incoming/active call signaling
            launch {
                rtdb.observePathSse("chats/call_session") { isInitial ->
                    if (!isInitial && _uiState.value.currentUser != null) {
                        runCatching { pollCallSignaling() }
                    }
                }
            }

            // Real-time SSE listener for partner online / typing status
            launch {
                val partnerSlug = AuthCredentials.slugOf(partner)
                rtdb.observePathSse("chats/chat_open_presence/$partnerSlug") {
                    if (_uiState.value.currentUser != null) {
                        runCatching {
                            rtdb.fetchPartnerPresenceState(partner).onSuccess { presence ->
                                _uiState.update {
                                    it.copy(
                                        isPartnerOnline = presence.online,
                                        isPartnerTyping = presence.typing
                                    )
                                }
                                maybeStartOutgoingRingback()
                            }
                        }
                    }
                }
            }

            // Periodic fallback reconciliation & presence/backup heartbeat (every 4s)
            var tick = 0
            while (true) {
                delay(4000L)
                tick += 1
                val curState = _uiState.value
                val curUser = curState.currentUser ?: break
                val curSyncId = curState.cloudSyncId
                val curPartner = AuthCredentials.partnerOf(curUser)
                val canReadChat = !curState.isPinLocked && curState.activeTab == AppTab.CHAT &&
                    (!curState.plannerData.security.lockChat || curState.isChatUnlocked)
                val appOnline = isAppForeground && !curState.isPinLocked

                coroutineScope {
                    launch { runCatching { pollCallSignaling() } }
                    launch { runCatching { pullPlannerFromCloud(curSyncId, curUser, notify = false) } }
                    launch { runCatching { refreshAuthConfigFromCloud() } }
                    launch { runCatching { syncChatOnce(markSeenIfInChat = canReadChat) } }
                    if (tick == 1 || tick % 15 == 0) {
                        launch {
                            runCatching {
                                rtdb.registerDeviceSession(curUser, curState.loginMethod, deviceId)
                                rtdb.fetchDeviceSessions(curUser).onSuccess { slots ->
                                    _uiState.update { it.copy(activeDeviceSlots = slots) }
                                }
                            }
                        }
                    }
                    launch {
                        runCatching {
                            rtdb.setChatPresence(
                                curUser,
                                deviceId,
                                open = appOnline,
                                typing = isLocalTyping && canReadChat
                            )
                        }
                    }
                    launch {
                        runCatching {
                            rtdb.fetchPartnerPresenceState(curPartner).onSuccess { presence ->
                                _uiState.update {
                                    it.copy(
                                        isPartnerOnline = presence.online,
                                        isPartnerTyping = presence.typing
                                    )
                                }
                            }
                        }
                    }
                    if (tick % 2 == 0) {
                        launch { runCatching { pullPartnerProfile(curSyncId, curPartner) } }
                        launch { runCatching { flushPendingAutoBackup(curUser) } }
                    }
                    if (tick % 5 == 0) {
                        launch { runCatching { checkAppUpdateRequired(manual = false) } }
                    }
                }
            }
        }
    }

    private suspend fun pullPartnerProfile(syncId: String, partnerName: String) {
        rtdb.fetchUserProfile(syncId, partnerName).onSuccess { profile ->
            val photo = profile?.photo ?: ""
            storage.savePartnerPhoto(partnerName, photo)
            _uiState.update { it.copy(partnerPhoto = photo) }
        }
    }

    private suspend fun pollCallSignaling() {
        val state = _uiState.value
        val curUser = state.currentUser ?: return
        val partner = AuthCredentials.partnerOf(curUser)
        val remoteRes = rtdb.fetchCallSignal()
        if (remoteRes.isSuccess) {
            val curNet = checkNetworkConnectedNow()
            if (curNet != state.isNetworkOnline) {
                updateNetworkStatus(curNet)
            }
        }
        val remote = remoteRes.getOrNull()
        val now = System.currentTimeMillis()

        val active = _uiState.value.activeCallSignal
        val incoming = _uiState.value.incomingCallSignal

        // 1. Incoming RINGING call for current user (tolerate device clock skew)
        if (remote != null &&
            remote.callee == curUser &&
            remote.status == CallSignalStatus.RINGING &&
            (now - remote.createdAt) in -300_000L..90_000L &&
            dismissedCallId != remote.callId &&
            active?.callId != remote.callId
        ) {
            if (remote.deliveredAt <= 0L) {
                runCatching { rtdb.markCallDelivered(remote.callId, now) }
            }
            if (isChatNotificationsSuppressed(state)) {
                notifier.cancelIncomingCallNotification()
                notifier.stopTones()
                if (incoming != null) {
                    _uiState.update { it.copy(incomingCallSignal = null) }
                }
                return
            }
            notifiedCallIds = notifiedCallIds + storage.loadNotifiedCallIds()
            val isNewAlertForCall = remote.callId !in notifiedCallIds
            if (isNewAlertForCall) {
                recordNotifiedCall(remote.callId)
                notifier.showIncomingCallNotification(remote)
            }
            if (pendingAcceptCallId == remote.callId) {
                pendingAcceptCallId = null
                _uiState.update { it.copy(incomingCallSignal = remote) }
                acceptIncomingCall()
                return
            }
            if (incoming?.callId != remote.callId) {
                _uiState.update { it.copy(incomingCallSignal = remote) }
                notifier.startIncomingRingtone()
            }
            return
        }

        // 2. Incoming call cancelled/ended before receiver answered
        if (incoming != null &&
            (remote == null || remote.callId != incoming.callId || remote.status != CallSignalStatus.RINGING)
        ) {
            notifier.stopTones()
            notifier.cancelIncomingCallNotification()
            _uiState.update { it.copy(incomingCallSignal = null) }
            if (remote?.callId == incoming.callId && remote.status == CallSignalStatus.MISSED) {
                showToast("📵 Missed call")
            }
        }

        // 3. Outgoing/Active call updates from partner
        if (active != null && remote != null && remote.callId == active.callId) {
            when {
                active.status == CallSignalStatus.RINGING && remote.status == CallSignalStatus.RINGING -> {
                    val deliveryUpdated = remote.deliveredAt != active.deliveredAt || !_uiState.value.isOutgoingCallDelivered
                    if (deliveryUpdated) {
                        _uiState.update {
                            it.copy(
                                activeCallSignal = remote,
                                isOutgoingCallDelivered = true
                            )
                        }
                        maybeStartOutgoingRingback()
                    }
                }
                active.status == CallSignalStatus.RINGING && remote.status == CallSignalStatus.ACCEPTED -> {
                    outgoingRingbackStartedForCallId = null
                    notifier.stopTones()
                    _uiState.update {
                        it.copy(
                            activeCallSignal = remote,
                            isOutgoingCallDelivered = true,
                            callSeconds = remote.connectedSeconds(now)
                        )
                    }
                    callMediaEngine.start(
                        scope = viewModelScope,
                        callId = remote.callId,
                        myUser = curUser,
                        partnerUser = partner,
                        isVideo = remote.mode == CallMode.VIDEO,
                        initialMuted = _uiState.value.isCallMuted,
                        initialCamOff = _uiState.value.isCallCamOff
                    )
                    showToast("✅ $partner joined the call")
                }
                active.status == CallSignalStatus.RINGING && remote.status == CallSignalStatus.DECLINED -> {
                    outgoingRingbackStartedForCallId = null
                    notifier.stopTones()
                    callMediaEngine.stop(cleanupRemote = true, cleanupScope = viewModelScope)
                    _uiState.update {
                        it.copy(
                            activeCallSignal = null,
                            isOutgoingCallDelivered = false,
                            callSeconds = 0L,
                            isCallMuted = false,
                            isCallCamOff = false
                        )
                    }
                    recordCallChatSummary(remote, "❌ Declined")
                    showToast("❌ $partner declined the call")
                }
                remote.status == CallSignalStatus.ENDED || remote.status == CallSignalStatus.MISSED -> {
                    outgoingRingbackStartedForCallId = null
                    notifier.stopTones()
                    notifier.cancelIncomingCallNotification()
                    callMediaEngine.stop(cleanupRemote = true, cleanupScope = viewModelScope)
                    val finalDur = if (active.status == CallSignalStatus.ACCEPTED) {
                        PlannerFormatting.formatCallDuration(active.connectedSeconds(now))
                    } else null
                    _uiState.update {
                        it.copy(
                            activeCallSignal = null,
                            isOutgoingCallDelivered = false,
                            callSeconds = 0L,
                            isCallMuted = false,
                            isCallCamOff = false
                        )
                    }
                    if (finalDur != null) {
                        recordCallChatSummary(active, finalDur)
                    }
                    showToast("📵 Call ended")
                }
            }
        }
    }

    private suspend fun flushPendingPlannerPush(userName: String): Boolean = withContext(NonCancellable) {
        plannerPushMutex.withLock {
            if (!storage.isPendingPlannerPush(userName)) return@withLock true
            val syncId = storage.getCloudSyncId()
            val snapshot = if (_uiState.value.currentUser == userName) {
                _uiState.value.plannerData
            } else {
                storage.loadUserPlanner(userName)
            }
            if (_uiState.value.currentUser == userName) {
                _uiState.update { it.copy(cloudSyncStatus = CloudSyncStatus.SYNCING) }
            }
            rtdb.savePlannerWithETag(syncId, userName, snapshot).fold(
                onSuccess = { newEtag ->
                    val currentMatchesOrLower = _uiState.value.currentUser != userName ||
                        _uiState.value.plannerData.updatedAt <= snapshot.updatedAt
                    if (currentMatchesOrLower) {
                        storage.setPendingPlannerPush(userName, false)
                        if (_uiState.value.currentUser == userName) {
                            _uiState.update { it.copy(cloudSyncStatus = CloudSyncStatus.SYNCED) }
                        }
                    }
                    lastKnownRemoteUpdatedAt = maxOf(lastKnownRemoteUpdatedAt, snapshot.updatedAt)
                    val syncKey = "${syncId}_${userName}"
                    if (lastPlannerSyncKey == syncKey && !newEtag.isNullOrBlank()) {
                        lastPlannerETag = newEtag
                    }
                    true
                },
                onFailure = {
                    if (_uiState.value.currentUser == userName) {
                        _uiState.update { it.copy(cloudSyncStatus = CloudSyncStatus.ERROR) }
                    }
                    false
                }
            )
        }
    }

    private suspend fun pullPlannerFromCloud(
        syncId: String,
        userName: String,
        notify: Boolean,
        bypassETag: Boolean = false,
        forceMerge: Boolean = false
    ) = plannerPullMutex.withLock {
        val hadPendingLocal = storage.isPendingPlannerPush(userName)
        val syncKey = "${syncId}_${userName}"
        if (lastPlannerSyncKey != syncKey) {
            lastPlannerSyncKey = syncKey
            lastPlannerETag = null
            lastKnownRemoteUpdatedAt = 0L
        }
        val reqEtag = if (notify || bypassETag || forceMerge || hadPendingLocal) null else lastPlannerETag
        rtdb.fetchPlannerWithETag(syncId, userName, reqEtag).fold(
            onSuccess = { fetchRes ->
                if (_uiState.value.currentUser != userName) return@withLock
                if (fetchRes.notModified) {
                    val localNow = _uiState.value.plannerData
                    val hasLocalNow = storage.hasSavedUserPlanner(userName) &&
                        (localNow.updatedAt > 0L || localNow.plannerResetAt > 0L)
                    if (hadPendingLocal || storage.isPendingPlannerPush(userName) ||
                        (hasLocalNow && lastKnownRemoteUpdatedAt > 0L && localNow.updatedAt > lastKnownRemoteUpdatedAt)
                    ) {
                        storage.setPendingPlannerPush(userName, true)
                        flushPendingPlannerPush(userName)
                    } else {
                        _uiState.update { it.copy(cloudSyncStatus = CloudSyncStatus.SYNCED) }
                    }
                    if (notify) showToast("☁️ $userName data is synced")
                    return@withLock
                }

                lastPlannerETag = fetchRes.etag
                val rawRemote = fetchRes.data
                val remote = rawRemote?.let { r ->
                    if (r.statsResetVersion < DefaultCivilData.CURRENT_STATS_RESET_VERSION) {
                        DefaultCivilData.resetRecordedStatsData(r)
                    } else r
                }
                if (remote != null) {
                    lastKnownRemoteUpdatedAt = maxOf(lastKnownRemoteUpdatedAt, remote.updatedAt)
                }

                val rawLocal = _uiState.value.plannerData
                val local = if (rawLocal.statsResetVersion < DefaultCivilData.CURRENT_STATS_RESET_VERSION) {
                    DefaultCivilData.resetRecordedStatsData(rawLocal).also {
                        storage.saveUserPlanner(userName, it)
                        storage.setPendingPlannerPush(userName, true)
                    }
                } else rawLocal
                val hasMeaningfulRemote = remote != null && (
                    remote.subjects.any { it.name != "Subject 1" } ||
                        remote.notes.isNotEmpty() ||
                        remote.dailyStudySec.isNotEmpty() ||
                        remote.dailyHistory.isNotEmpty()
                )
                val localLooksLikeFreshDefault = local.plannerResetAt == 0L &&
                    local.subjects.size <= 1 &&
                    local.subjects.all { it.id == "sub_1" && it.name == "Subject 1" && it.currentClassIdx == 0 } &&
                    local.notes.isEmpty() &&
                    local.dailyStudySec.isEmpty()
                val hasLocalSaved = storage.hasSavedUserPlanner(userName) &&
                    (local.updatedAt > 0L || local.plannerResetAt > 0L) &&
                    !(hasMeaningfulRemote && localLooksLikeFreshDefault)
                val needsSafeMerge = forceMerge || hadPendingLocal || storage.isPendingPlannerPush(userName)

                when {
                    remote == null -> {
                        if (hasLocalSaved) {
                            storage.setPendingPlannerPush(userName, true)
                            flushPendingPlannerPush(userName)
                            if (notify) showToast("☁️ Saved $userName data to cloud")
                        } else {
                            val hydrated = ensureTasksForDate(local, _uiState.value.selectedDate).copy(
                                owner = userName,
                                updatedAt = maxOf(System.currentTimeMillis(), local.updatedAt + 1L)
                            )
                            storage.saveUserPlanner(userName, hydrated)
                            storage.setPendingPlannerPush(userName, true)
                            _uiState.update { it.copy(plannerData = hydrated) }
                            flushPendingPlannerPush(userName)
                            if (notify) showToast("☁️ Ready for $userName")
                        }
                    }
                    !hasLocalSaved -> {
                        val todayNow = PlannerFormatting.todayIso()
                        val (rolledRemote, didRollRemote) = TimerRolloverHelper.rolloverToToday(
                            ensureTasksForDate(remote, _uiState.value.selectedDate),
                            todayNow
                        )
                        val hydrated = rolledRemote
                        storage.saveUserPlanner(userName, hydrated)
                        storage.setPendingPlannerPush(userName, didRollRemote)
                        if (didRollRemote || rawRemote.statsResetVersion < DefaultCivilData.CURRENT_STATS_RESET_VERSION) {
                            storage.setPendingPlannerPush(userName, true)
                            flushPendingPlannerPush(userName)
                        }
                        val validSub = resolveActiveTimerSubId(hydrated)
                        _uiState.update {
                            it.copy(
                                plannerData = hydrated,
                                activeTimerSubId = validSub,
                                timerDisplaySeconds = hydrated.timerSession.currentSeconds(),
                                cloudSyncStatus = CloudSyncStatus.SYNCED
                            )
                        }
                        syncRoutineAlarmSchedule(hydrated.routineReminders)
                        if (notify) showToast("☁️ Loaded saved data for $userName")
                    }
                    local.statsResetVersion > rawRemote.statsResetVersion -> {
                        val hydrated = ensureTasksForDate(local, _uiState.value.selectedDate)
                        storage.saveUserPlanner(userName, hydrated)
                        storage.setPendingPlannerPush(userName, true)
                        val validSub = resolveActiveTimerSubId(hydrated)
                        _uiState.update {
                            it.copy(
                                plannerData = hydrated,
                                activeTimerSubId = validSub,
                                timerDisplaySeconds = hydrated.timerSession.currentSeconds()
                            )
                        }
                        flushPendingPlannerPush(userName)
                        if (notify) showToast("☁️ Stats reset synced to cloud")
                    }
                    local.plannerResetAt > remote.plannerResetAt -> {
                        val hydrated = ensureTasksForDate(local, _uiState.value.selectedDate)
                        storage.saveUserPlanner(userName, hydrated)
                        storage.setPendingPlannerPush(userName, true)
                        val validSub = resolveActiveTimerSubId(hydrated)
                        _uiState.update {
                            it.copy(
                                plannerData = hydrated,
                                activeTimerSubId = validSub,
                                timerDisplaySeconds = hydrated.timerSession.currentSeconds()
                            )
                        }
                        flushPendingPlannerPush(userName)
                        if (notify) showToast("☁️ Clean planner state synced to cloud")
                    }
                    remote.plannerResetAt > local.plannerResetAt -> {
                        val todayNow = PlannerFormatting.todayIso()
                        val (hydrated, didRollRemote) = TimerRolloverHelper.rolloverToToday(
                            ensureTasksForDate(remote, _uiState.value.selectedDate),
                            todayNow
                        )
                        storage.saveUserPlanner(userName, hydrated)
                        storage.setPendingPlannerPush(userName, didRollRemote)
                        if (didRollRemote) flushPendingPlannerPush(userName)
                        val validSub = resolveActiveTimerSubId(hydrated)
                        _uiState.update {
                            it.copy(
                                plannerData = hydrated,
                                activeTimerSubId = validSub,
                                timerDisplaySeconds = hydrated.timerSession.currentSeconds(),
                                cloudSyncStatus = CloudSyncStatus.SYNCED
                            )
                        }
                        syncRoutineAlarmSchedule(hydrated.routineReminders, hydrated.dailyRoutineDoneByDate)
                        if (notify) showToast("☁️ Loaded cloud data for $userName")
                    }
                    needsSafeMerge && local.updatedAt != remote.updatedAt -> {
                        val todayNow = PlannerFormatting.todayIso()
                        val (merged, _) = TimerRolloverHelper.rolloverToToday(
                            ensureTasksForDate(
                                PlannerJsonCodec.mergePlanners(local, remote),
                                _uiState.value.selectedDate
                            ),
                            todayNow
                        )
                        storage.saveUserPlanner(userName, merged)
                        val validSub = resolveActiveTimerSubId(merged)
                        _uiState.update {
                            it.copy(
                                plannerData = merged,
                                activeTimerSubId = validSub,
                                timerDisplaySeconds = merged.timerSession.currentSeconds()
                            )
                        }
                        storage.setPendingPlannerPush(userName, true)
                        flushPendingPlannerPush(userName)
                        syncRoutineAlarmSchedule(merged.routineReminders, merged.dailyRoutineDoneByDate)
                        if (notify) showToast("☁️ Merged & synced $userName data")
                    }
                    remote.updatedAt > local.updatedAt -> {
                        val todayNow = PlannerFormatting.todayIso()
                        val (hydrated, didRollRemote) = TimerRolloverHelper.rolloverToToday(
                            ensureTasksForDate(remote, _uiState.value.selectedDate),
                            todayNow
                        )
                        storage.saveUserPlanner(userName, hydrated)
                        storage.setPendingPlannerPush(userName, didRollRemote)
                        if (didRollRemote) flushPendingPlannerPush(userName)
                        val validSub = resolveActiveTimerSubId(hydrated)
                        _uiState.update {
                            it.copy(
                                plannerData = hydrated,
                                activeTimerSubId = validSub,
                                timerDisplaySeconds = hydrated.timerSession.currentSeconds(),
                                cloudSyncStatus = CloudSyncStatus.SYNCED
                            )
                        }
                        syncRoutineAlarmSchedule(hydrated.routineReminders, hydrated.dailyRoutineDoneByDate)
                        if (notify) showToast("☁️ Loaded cloud data for $userName")
                    }
                    local.updatedAt > remote.updatedAt -> {
                        storage.setPendingPlannerPush(userName, true)
                        flushPendingPlannerPush(userName)
                        if (notify) showToast("☁️ Saved latest $userName data to cloud")
                    }
                    else -> {
                        storage.setPendingPlannerPush(userName, false)
                        _uiState.update { it.copy(cloudSyncStatus = CloudSyncStatus.SYNCED) }
                        if (notify) showToast("☁️ $userName local data is up to date")
                    }
                }
            },
            onFailure = {
                if (_uiState.value.currentUser == userName) {
                    _uiState.update { it.copy(cloudSyncStatus = CloudSyncStatus.ERROR) }
                    if (notify) showToast("⚠️ Cloud load error (check internet connection)")
                }
            }
        )
    }

    private suspend fun syncChatOnce(markSeenIfInChat: Boolean) = ChatSyncCoordinator.mutex.withLock {
        val state = _uiState.value
        val user = state.currentUser ?: return@withLock
        ChatSyncCoordinator.lastUiSyncAtMs = System.currentTimeMillis()
        rtdb.fetchChatWithETag(ChatSyncCoordinator.lastChatETag).onSuccess { fetchRes ->
            if (!fetchRes.etag.isNullOrBlank()) {
                ChatSyncCoordinator.lastChatETag = fetchRes.etag
            }
            val local = withContext(Dispatchers.IO) { storage.loadChatState() }
            val remote = fetchRes.state
            var merged = if (!fetchRes.notModified && remote != null) {
                PlannerJsonCodec.mergeChatStates(local, remote)
            } else {
                local
            }

            val canReadChat = !state.isPinLocked && state.activeTab == AppTab.CHAT &&
                (!state.plannerData.security.lockChat || state.isChatUnlocked)

            val suppressNotifs = isChatNotificationsSuppressed(state)
            notifiedMessageIds = notifiedMessageIds + withContext(Dispatchers.IO) { storage.loadNotifiedMessageIds() }
            val unseenIncoming = merged.messages.filter { m -> m.sender != user && !m.seen }
            val freshUnnotified = unseenIncoming.filter { !notifiedMessageIds.contains(it.id) }

            if (suppressNotifs) {
                notifier.cancelChatMessageNotification()
                recordNotifiedMessages(unseenIncoming.map { it.id })
            } else if (freshUnnotified.isNotEmpty() && !canReadChat) {
                val lockChat = state.plannerData.security.lockChat
                val latestIncoming = freshUnnotified.last()
                val previewText = when {
                    latestIncoming.text.isNotBlank() -> latestIncoming.text
                    latestIncoming.photo.isNotBlank() -> "Photo"
                    latestIncoming.attachment != null -> "Attachment: ${latestIncoming.attachment.name}"
                    else -> "New message"
                }
                _uiState.update {
                    it.copy(
                        chatBannerAlert = ChatBannerAlert(
                            sender = if (lockChat) "AKSARA" else latestIncoming.sender,
                            preview = if (lockChat) "New message received" else previewText,
                            unreadCount = unseenIncoming.size
                        )
                    )
                }
                notifier.playInAppMessageChime()
                val posted = notifier.showChatMessageNotification(
                    sender = if (lockChat) "AKSARA" else latestIncoming.sender,
                    preview = if (lockChat) "New message received" else previewText,
                    unreadCount = unseenIncoming.size,
                    isPrivateLockActive = lockChat
                )
                if (posted) {
                    recordNotifiedMessages(freshUnnotified.map { it.id })
                }
            }

            var changed = false
            var sentFlagChanged = false
            val nowTs = System.currentTimeMillis()
            val remoteIds = remote?.messages?.map { it.id }.orEmpty().toSet()
            val hasUnsentLocal = local.messages.any { !it.sentToServer && it.sender == user }
            val remoteTickPatches = mutableMapOf<Int, ChatMessage>()
            if (!fetchRes.notModified && remote != null) {
                remote.messages.forEachIndexed { idx, rm ->
                    val isFromPartner = rm.sender != user
                    val needDelivered = isFromPartner && !rm.delivered
                    val needSeen = markSeenIfInChat && canReadChat && isFromPartner && !rm.seen
                    if (needDelivered || needSeen) {
                        remoteTickPatches[idx] = rm.copy(
                            sentToServer = true,
                            delivered = true,
                            deliveredAt = if (rm.deliveredAt > 0L) rm.deliveredAt else nowTs,
                            seen = rm.seen || needSeen
                        )
                    }
                }
            }
            val updatedMsgs = merged.messages.map { m ->
                val isFromPartner = m.sender != user
                val needDelivered = isFromPartner && !m.delivered
                val needSeen = markSeenIfInChat && canReadChat && isFromPartner && !m.seen
                val needSentFlag = !fetchRes.notModified && !m.sentToServer && (m.id in remoteIds || needDelivered || needSeen)
                if (needDelivered || needSeen || needSentFlag) {
                    if (needDelivered || needSeen) changed = true
                    if (needSentFlag) sentFlagChanged = true
                    m.copy(
                        sentToServer = true,
                        delivered = m.delivered || needDelivered || needSeen,
                        deliveredAt = if (needDelivered && m.deliveredAt <= 0L) nowTs else m.deliveredAt,
                        seen = m.seen || needSeen
                    )
                } else m
            }
            if (markSeenIfInChat && canReadChat) {
                recordNotifiedMessages(updatedMsgs.map { it.id })
            }
            merged = merged.copy(
                messages = updatedMsgs,
                updatedAt = if (changed) maxOf(nowTs, merged.updatedAt + 1L) else merged.updatedAt
            )
            if (!fetchRes.notModified || changed || sentFlagChanged) {
                withContext(Dispatchers.IO) { storage.saveChatState(merged) }
            }
            _uiState.update {
                it.copy(
                    chatState = merged,
                    chatBannerAlert = if (suppressNotifs || canReadChat || unseenIncoming.isEmpty()) null else it.chatBannerAlert
                )
            }
            val structuralPushNeeded = when {
                fetchRes.notModified -> hasUnsentLocal
                remote == null -> true
                else -> local.clearedAt > remote.clearedAt ||
                    hasUnsentLocal ||
                    merged.messages.size > remote.messages.size ||
                    merged.deletedMessageIds.size > remote.deletedMessageIds.size
            }
            if (structuralPushNeeded) {
                val uploadPayload = merged.copy(
                    messages = merged.messages.map { if (!it.sentToServer) it.copy(sentToServer = true) else it },
                    updatedAt = maxOf(nowTs, merged.updatedAt + 1L)
                )
                rtdb.saveChatWithETag(uploadPayload).onSuccess { newEtag ->
                    if (!newEtag.isNullOrBlank()) ChatSyncCoordinator.lastChatETag = newEtag
                    withContext(Dispatchers.IO) { storage.saveChatState(uploadPayload) }
                    _uiState.update { it.copy(chatState = uploadPayload) }
                }
            } else if (changed && remoteTickPatches.isNotEmpty()) {
                rtdb.patchChatMessageTicks(remoteTickPatches, merged.updatedAt)
                    .onSuccess { ChatSyncCoordinator.lastChatETag = null }
                    .onFailure {
                        rtdb.saveChatWithETag(merged).onSuccess { newEtag ->
                            if (!newEtag.isNullOrBlank()) ChatSyncCoordinator.lastChatETag = newEtag
                        }
                    }
            } else if (changed) {
                rtdb.saveChatWithETag(merged).onSuccess { newEtag ->
                    if (!newEtag.isNullOrBlank()) ChatSyncCoordinator.lastChatETag = newEtag
                }
            }
        }
    }

    private fun updatePlannerAndPersist(immediateCloud: Boolean = true, transform: (PlannerAppData) -> PlannerAppData) {
        val user = _uiState.value.currentUser ?: return
        val currentData = _uiState.value.plannerData
        val monotonicTs = maxOf(
            System.currentTimeMillis(),
            currentData.updatedAt + 1L,
            lastKnownRemoteUpdatedAt + 1L
        )
        val next = transform(currentData).copy(
            owner = user,
            updatedAt = monotonicTs
        )
        storage.saveUserPlanner(user, next)
        storage.setPendingPlannerPush(user, true)
        _uiState.update {
            it.copy(
                plannerData = next,
                timerDisplaySeconds = next.timerSession.currentSeconds(),
                cloudSyncStatus = CloudSyncStatus.SYNCING
            )
        }
        syncRoutineAlarmSchedule(next.routineReminders, next.dailyRoutineDoneByDate)
        triggerSilentAutoBackup(immediate = immediateCloud)
        debouncedPushJob?.cancel()
        debouncedPushJob = viewModelScope.launch {
            if (!immediateCloud) delay(150L)
            flushPendingPlannerPush(user)
        }
    }

    private fun triggerSilentAutoBackup(immediate: Boolean = false) {
        val user = _uiState.value.currentUser ?: return
        val bundle = createFullBackupBundle()
        storage.saveLocalAutoBackupSnapshot(user, bundle)
        storage.setPendingCloudBackup(user, true)

        debouncedBackupJob?.cancel()
        debouncedBackupJob = viewModelScope.launch {
            if (!immediate) delay(1200L)
            flushPendingAutoBackup(user)
        }
    }

    private suspend fun flushPendingAutoBackup(userName: String) {
        if (autoBackupInFlight) return
        if (!storage.isPendingCloudBackup(userName)) return
        val state = _uiState.value
        if (state.currentUser != userName) return

        autoBackupInFlight = true
        try {
            val bundle = createFullBackupBundle().let { current ->
                if (current.planner.subjects.isNotEmpty() || current.planner.notes.isNotEmpty()) {
                    storage.saveLocalAutoBackupSnapshot(userName, current)
                    current
                } else {
                    storage.loadLocalAutoBackupSnapshot(userName) ?: current
                }
            }
            val result = rtdb.saveFullBackup(state.cloudSyncId, userName, bundle)
            if (result.isSuccess) {
                storage.setPendingCloudBackup(userName, false)
                storage.saveLastCloudBackupAt(userName, bundle.exportedAt)
                _uiState.update { it.copy(lastCloudBackupAt = bundle.exportedAt) }
            }
        } finally {
            autoBackupInFlight = false
        }
    }

    private fun ensureTasksForDate(data: PlannerAppData, dateStr: String): PlannerAppData {
        return StudyTaskPlanner.ensureTasksForDate(data, dateStr)
    }

    fun selectDate(dateStr: String) {
        if (dateStr.isBlank()) return
        val cur = _uiState.value.plannerData
        val updated = ensureTasksForDate(cur, dateStr)
        _uiState.update {
            it.copy(
                selectedDate = dateStr,
                inspectedCalendarDate = dateStr
            )
        }
        if (updated != cur) {
            updatePlannerAndPersist(immediateCloud = true) { ensureTasksForDate(it, dateStr) }
        }
    }

    fun changeCalendarMonth(delta: Int) {
        val cal = PlannerFormatting.istCalendar().apply {
            set(Calendar.YEAR, _uiState.value.calendarYear)
            set(Calendar.MONTH, _uiState.value.calendarMonth)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, delta)
        }
        _uiState.update {
            it.copy(
                calendarYear = cal.get(Calendar.YEAR),
                calendarMonth = cal.get(Calendar.MONTH)
            )
        }
    }

    fun selectCalendarDate(dateStr: String) {
        _uiState.update { it.copy(inspectedCalendarDate = dateStr) }
    }

    private fun resolveActiveTimerSubId(data: PlannerAppData): String? {
        val currentId = data.timerSession.subId ?: return null
        return if (data.subjects.any { it.id == currentId && it.isActiveOnDashboard && !it.isFullyComplete() }) {
            currentId
        } else {
            null
        }
    }

    private fun switchTimerSubjectOnData(
        data: PlannerAppData,
        date: String,
        targetSubId: String?,
        startIfStopped: Boolean
    ): Pair<PlannerAppData, String?> {
        val now = System.currentTimeMillis()
        val today = PlannerFormatting.todayIso(now)
        val (rolledData, _) = TimerRolloverHelper.rolloverToToday(data, today, now)
        val oldSubId = rolledData.timerSession.subId
        if (oldSubId == targetSubId) {
            return if (startIfStopped && !rolledData.timerSession.running) {
                rolledData.copy(
                    timerSession = rolledData.timerSession.copy(
                        running = true,
                        startedAt = now,
                        subId = targetSubId,
                        sessionDate = today
                    )
                ) to null
            } else {
                rolledData to null
            }
        }

        val elapsed = rolledData.timerSession.currentSeconds(now)
        val wasRunning = rolledData.timerSession.running
        val nextRunning = wasRunning || startIfStopped
        val nextStartedAt = if (nextRunning) now else null
        val targetName = rolledData.subjects.find { it.id == targetSubId }?.name
        val saveDate = rolledData.timerSession.effectiveDate(today)

        if (elapsed > 0L) {
            val prevBucket = oldSubId ?: DefaultCivilData.BLANK_STUDY_KEY
            val prevName = if (oldSubId != null) {
                rolledData.subjects.find { it.id == oldSubId }?.name ?: "Previous"
            } else {
                "Study"
            }
            val dayMap = (rolledData.dailyStudySec[saveDate] ?: emptyMap()).toMutableMap()
            dayMap[prevBucket] = (dayMap[prevBucket] ?: 0L) + elapsed
            val nextData = rolledData.copy(
                dailyStudySec = rolledData.dailyStudySec + (saveDate to dayMap),
                timerSession = TimerSession(
                    running = nextRunning,
                    startedAt = nextStartedAt,
                    accumulatedSec = 0L,
                    subId = targetSubId,
                    sessionDate = today
                )
            )
            val msg = if (targetName != null) {
                "✅ Saved ${PlannerFormatting.formatHMS(elapsed)} for $prevName • Switched to \"$targetName\""
            } else {
                "✅ Saved ${PlannerFormatting.formatHMS(elapsed)} for $prevName"
            }
            return nextData to msg
        }

        val nextData = rolledData.copy(
            timerSession = rolledData.timerSession.copy(
                running = nextRunning,
                startedAt = nextStartedAt,
                subId = targetSubId,
                sessionDate = today
            )
        )
        val msg = when {
            startIfStopped && targetName != null -> "▶ \"$targetName\" timer started"
            targetName != null -> "📘 Timer: $targetName"
            else -> null
        }
        return nextData to msg
    }

    // Select Subject for Timer ONLY (does not auto-start; locked while timer is running)
    fun selectSubjectForTimer(subId: String) {
        val cur = _uiState.value
        if (cur.plannerData.timerSession.running) {
            showToast("⏸️ Timer is running — Pause or Save first")
            return
        }
        val sub = cur.plannerData.subjects.find { it.id == subId } ?: return
        if (sub.isFullyComplete()) {
            showToast("✅ This item is already 100% completed")
            return
        }
        if (cur.activeTimerSubId == sub.id && cur.plannerData.timerSession.subId == sub.id) {
            showToast("⏱️ \"${sub.name}\" is selected — tap ▶ Start to begin")
            return
        }
        val date = cur.selectedDate
        var switchMessage: String? = null
        updatePlannerAndPersist { data ->
            val (nextData, msg) = switchTimerSubjectOnData(
                data = data,
                date = date,
                targetSubId = sub.id,
                startIfStopped = false
            )
            switchMessage = msg
            nextData
        }
        _uiState.update { it.copy(activeTimerSubId = sub.id) }
        showToast(switchMessage ?: "⏱️ \"${sub.name}\" selected — tap ▶ Start")
    }

    fun selectBlankTimer() {
        val cur = _uiState.value
        if (cur.plannerData.timerSession.running) {
            showToast("⏸️ Timer is running — Pause or Save first")
            return
        }
        if (cur.activeTimerSubId == null && cur.plannerData.timerSession.subId == null) {
            showToast("⏱️ Free Study mode selected — tap ▶ Start")
            return
        }
        val date = cur.selectedDate
        var switchMessage: String? = null
        updatePlannerAndPersist { data ->
            val (nextData, msg) = switchTimerSubjectOnData(
                data = data,
                date = date,
                targetSubId = null,
                startIfStopped = false
            )
            switchMessage = msg
            nextData
        }
        _uiState.update { it.copy(activeTimerSubId = null) }
        showToast(switchMessage ?: "⏱️ Free Study selected — tap ▶ Start")
    }

    fun startTimer(explicitSubId: String? = null) {
        val cur = _uiState.value
        if (cur.plannerData.timerSession.running) return
        val now = System.currentTimeMillis()
        val today = PlannerFormatting.todayIso(now)
        val subId = explicitSubId
            ?: cur.activeTimerSubId?.takeIf { id ->
                cur.plannerData.subjects.any { it.id == id && !it.isFullyComplete() }
            }
        updatePlannerAndPersist { data ->
            val (rolled, _) = TimerRolloverHelper.rolloverToToday(data, today, now)
            rolled.copy(
                timerSession = rolled.timerSession.copy(
                    running = true,
                    startedAt = now,
                    subId = subId,
                    sessionDate = today
                )
            )
        }
        _uiState.update { it.copy(activeTimerSubId = subId) }
    }

    fun pauseTimer() {
        val now = System.currentTimeMillis()
        val today = PlannerFormatting.todayIso(now)
        updatePlannerAndPersist { data ->
            val (rolled, _) = TimerRolloverHelper.rolloverToToday(data, today, now)
            val totalNow = rolled.timerSession.currentSeconds(now)
            rolled.copy(
                timerSession = rolled.timerSession.copy(
                    running = false,
                    startedAt = null,
                    accumulatedSec = totalNow,
                    sessionDate = today
                )
            )
        }
    }

    fun resetTimer() {
        if (_uiState.value.plannerData.timerSession.running) {
            showToast("⏸️ Timer is running — Pause before resetting")
            return
        }
        val today = PlannerFormatting.todayIso()
        updatePlannerAndPersist { data ->
            data.copy(
                timerSession = data.timerSession.copy(
                    running = false,
                    startedAt = null,
                    accumulatedSec = 0L,
                    sessionDate = today
                )
            )
        }
        _uiState.update { it.copy(isBlackTimerVisible = false) }
        showToast("↺ Timer reset")
    }

    fun saveStudyTime() {
        val now = System.currentTimeMillis()
        val today = PlannerFormatting.todayIso(now)
        val state = _uiState.value
        val (preRolled, didRoll) = TimerRolloverHelper.rolloverToToday(state.plannerData, today, now)
        val secToSave = preRolled.timerSession.currentSeconds(now)
        if (secToSave <= 0L) {
            if (didRoll) {
                updatePlannerAndPersist { preRolled }
                showToast("🕛 Previous day's time was saved to its own day")
            } else {
                showToast("⚠️ Start the timer first")
            }
            return
        }
        val targetSubId = (state.activeTimerSubId ?: preRolled.timerSession.subId)?.takeIf { id ->
            preRolled.subjects.any { it.id == id }
        }
        val bucketKey = targetSubId ?: DefaultCivilData.BLANK_STUDY_KEY
        val saveDate = preRolled.timerSession.effectiveDate(today)
        val subName = targetSubId?.let { id -> preRolled.subjects.find { it.id == id }?.name }
        updatePlannerAndPersist { data ->
            val (rolled, _) = TimerRolloverHelper.rolloverToToday(data, today, now)
            val sec = rolled.timerSession.currentSeconds(now)
            val dayMap = (rolled.dailyStudySec[saveDate] ?: emptyMap()).toMutableMap()
            dayMap[bucketKey] = (dayMap[bucketKey] ?: 0L) + sec
            rolled.copy(
                dailyStudySec = rolled.dailyStudySec + (saveDate to dayMap),
                timerSession = rolled.timerSession.copy(
                    running = false,
                    startedAt = null,
                    accumulatedSec = 0L,
                    subId = targetSubId,
                    sessionDate = today
                )
            )
        }
        _uiState.update { it.copy(isBlackTimerVisible = false) }
        checkAndNotifyDailyTarget(now)
        showToast(
            if (subName != null) {
                "✅ Saved ${PlannerFormatting.formatHMS(secToSave)} for $subName"
            } else {
                "✅ Saved ${PlannerFormatting.formatHMS(secToSave)} under Free Study"
            }
        )
    }

    fun updateTimerTargetHours(hours: Double) {
        val safeHrs = hours.coerceIn(0.5, 24.0)
        updatePlannerAndPersist { data ->
            data.copy(dailyTargetHours = safeHrs)
        }
        val fmt = if (safeHrs % 1.0 == 0.0) "${safeHrs.toInt()}" else "$safeHrs"
        showToast("🎯 Daily study target set to $fmt Hr")
    }

    // Subject & Class Steps (auto-advances to next incomplete class only when all 3 steps are done)
    fun toggleCurrentClassStep(subId: String, stepIdx: Int) {
        applyClassStepToggle(subId = subId, targetClassIdx = null, stepIdx = stepIdx)
    }

    private fun applyClassStepToggle(subId: String, targetClassIdx: Int?, stepIdx: Int) {
        val cur = _uiState.value
        val date = cur.selectedDate
        val targetSub = cur.plannerData.subjects.find { it.id == subId } ?: return
        val checkIdx = (targetClassIdx ?: targetSub.currentClassIdx)
            .coerceIn(0, (targetSub.totalClasses - 1).coerceAtLeast(0))
        val curSteps = targetSub.classSteps.getOrNull(checkIdx) ?: listOf(false, false, false)
        val stepLabels = SubjectItem.stepFullLabelsFor(targetSub.kind)
        if (!curSteps.getOrElse(stepIdx) { false } && stepIdx > 0 && !curSteps.getOrElse(stepIdx - 1) { false }) {
            showToast("⚠️ Complete ${stepLabels[stepIdx - 1]} first!")
            return
        }

        var turnedGreenUnit = false
        var subjectCompleted100 = false
        var completedSubTitle = ""
        var toggledStepLabel = stepLabels.getOrElse(stepIdx) { "Step" }
        var stepBecameDone = false
        var nextActiveTimerId: String? = cur.activeTimerSubId

        updatePlannerAndPersist { data ->
            var completedUnitIdx = 0
            var completedSubName = ""
            var unitLabelSingular = "Class"
            val updatedSubjects = data.subjects.map { sub ->
                if (sub.id != subId) return@map sub
                val cIdx = (targetClassIdx ?: sub.currentClassIdx)
                    .coerceIn(0, (sub.totalClasses - 1).coerceAtLeast(0))
                completedUnitIdx = cIdx
                completedSubName = sub.name
                completedSubTitle = sub.name
                unitLabelSingular = SubjectItem.shortUnitSingularFor(sub.kind)
                toggledStepLabel = SubjectItem.stepFullLabelsFor(sub.kind).getOrElse(stepIdx) { "Step" }
                val steps = sub.classSteps.getOrNull(cIdx)?.toMutableList() ?: mutableListOf(false, false, false)
                val nextDone = !steps.getOrElse(stepIdx) { false }
                stepBecameDone = nextDone
                steps[stepIdx] = nextDone
                if (!nextDone) {
                    for (i in (stepIdx + 1) until 3) steps[i] = false
                }
                val newClassSteps = sub.classSteps.toMutableList().apply { set(cIdx, steps) }
                val updated = sub.copy(classSteps = newClassSteps)
                val isGreenNow = updated.isClassComplete(cIdx)
                val moved = if (isGreenNow) {
                    turnedGreenUnit = true
                    val nextIdx = updated.firstIncompleteClassIdx(cIdx + 1)
                    if (nextIdx != null) updated.copy(currentClassIdx = nextIdx) else updated
                } else if (!nextDone && cIdx < updated.currentClassIdx) {
                    updated.copy(currentClassIdx = cIdx)
                } else {
                    updated
                }
                if (moved.isFullyComplete()) {
                    subjectCompleted100 = true
                    moved.copy(isActiveOnDashboard = false)
                } else {
                    moved
                }
            }

            val newHistory = if (turnedGreenUnit && completedSubName.isNotBlank()) {
                val curHist = data.dailyHistory[date] ?: DayHistory()
                val label = "$completedSubName - $unitLabelSingular #${completedUnitIdx + 1}"
                if (curHist.completedLog.contains(label)) data.dailyHistory
                else data.dailyHistory + (date to curHist.copy(completedLog = curHist.completedLog + label))
            } else data.dailyHistory

            val syncedBase = ensureTasksForDate(
                data.copy(
                    subjects = updatedSubjects,
                    dailyHistory = newHistory
                ),
                date
            )

            // Never edit or switch an already-running timer; if completed 100%, advance fallback only when stopped
            if (syncedBase.timerSession.running) {
                nextActiveTimerId = syncedBase.timerSession.subId
                syncedBase
            } else if (subjectCompleted100 && syncedBase.timerSession.subId == subId) {
                val nextCandidate = syncedBase.subjects.firstOrNull { it.isActiveOnDashboard && !it.isFullyComplete() }?.id
                nextActiveTimerId = nextCandidate
                val (afterSwitch, _) = switchTimerSubjectOnData(
                    data = syncedBase,
                    date = date,
                    targetSubId = nextCandidate,
                    startIfStopped = false
                )
                afterSwitch
            } else {
                nextActiveTimerId = resolveActiveTimerSubId(syncedBase)
                syncedBase
            }
        }
        _uiState.update { it.copy(activeTimerSubId = nextActiveTimerId) }
        if (subjectCompleted100) {
            showToast("🎉 $completedSubTitle is 100% completed! Moved to Completed section")
        } else if (turnedGreenUnit) {
            showToast("✅ Unit completed! Next unit tasks are ready")
        } else if (stepBecameDone) {
            showToast("✅ $toggledStepLabel marked completed")
        } else {
            showToast("↩️ $toggledStepLabel marked pending")
        }
    }

    fun toggleRevisionTag(subId: String, revKey: String) {
        val date = _uiState.value.selectedDate
        updatePlannerAndPersist { data ->
            var becameDone = false
            var subName = ""
            val updatedSubs = data.subjects.map { sub ->
                if (sub.id != subId) sub else {
                    subName = sub.name
                    val nextVal = !(sub.revisions[revKey] ?: false)
                    becameDone = nextVal
                    sub.copy(revisions = sub.revisions + (revKey to nextVal))
                }
            }
            val nextHist = if (becameDone && subName.isNotBlank()) {
                val curHist = data.dailyHistory[date] ?: DayHistory()
                val entry = "$subName [$revKey Rev]"
                if (curHist.completedLog.contains(entry)) data.dailyHistory
                else data.dailyHistory + (date to curHist.copy(completedLog = curHist.completedLog + entry))
            } else data.dailyHistory
            data.copy(subjects = updatedSubs, dailyHistory = nextHist)
        }
        showToast("✅ $revKey revision updated")
    }

    fun toggleWeakTopic(subId: String) {
        updatePlannerAndPersist { data ->
            data.copy(
                subjects = data.subjects.map { s ->
                    if (s.id == subId) s.copy(weakTopic = !s.weakTopic) else s
                }
            )
        }
    }

    fun selectClassNumber(subId: String, classIdx: Int) {
        val date = _uiState.value.selectedDate
        updatePlannerAndPersist { data ->
            val updatedSubs = data.subjects.map { s ->
                if (s.id == subId) s.copy(currentClassIdx = classIdx.coerceIn(0, s.totalClasses - 1)) else s
            }
            ensureTasksForDate(data.copy(subjects = updatedSubs), date)
        }
        showToast("📘 Active: #${classIdx + 1}")
    }

    fun saveSubjectNote(subId: String, note: String) {
        val date = _uiState.value.selectedDate
        updatePlannerAndPersist { data ->
            val curHist = data.dailyHistory[date] ?: DayHistory()
            val updatedComments = curHist.smsComments + (subId to note.trim())
            data.copy(dailyHistory = data.dailyHistory + (date to curHist.copy(smsComments = updatedComments)))
        }
        showToast("📝 Note saved")
    }

    fun togglePlannerClassComplete(subId: String, classIdx: Int) {
        val date = _uiState.value.selectedDate
        var subjectCompleted100 = false
        var completedSubTitle = ""
        updatePlannerAndPersist { data ->
            var markedComplete = false
            var subName = ""
            var unitSingular = "Class"
            val updatedSubs = data.subjects.map { sub ->
                if (sub.id != subId) sub else {
                    subName = sub.name
                    completedSubTitle = sub.name
                    unitSingular = SubjectItem.shortUnitSingularFor(sub.kind)
                    val steps = sub.classSteps.getOrNull(classIdx) ?: listOf(false, false, false)
                    val currentlyDone = steps[0] && steps[1] && steps[2]
                    markedComplete = !currentlyDone
                    val nextList = sub.classSteps.toMutableList().apply {
                        set(classIdx, if (currentlyDone) listOf(false, false, false) else listOf(true, true, true))
                    }
                    val updatedSub = sub.copy(classSteps = nextList)
                    val moved = if (markedComplete && sub.currentClassIdx == classIdx) {
                        val nextIdx = updatedSub.firstIncompleteClassIdx(classIdx + 1)
                        if (nextIdx != null) updatedSub.copy(currentClassIdx = nextIdx) else updatedSub
                    } else if (!markedComplete && classIdx < sub.currentClassIdx) {
                        updatedSub.copy(currentClassIdx = classIdx)
                    } else {
                        updatedSub
                    }
                    if (moved.isFullyComplete()) {
                        subjectCompleted100 = true
                        moved.copy(isActiveOnDashboard = false)
                    } else {
                        moved
                    }
                }
            }
            val nextHist = if (markedComplete && subName.isNotBlank()) {
                val curHist = data.dailyHistory[date] ?: DayHistory()
                val label = "$subName - $unitSingular #${classIdx + 1}"
                if (curHist.completedLog.contains(label)) data.dailyHistory
                else data.dailyHistory + (date to curHist.copy(completedLog = curHist.completedLog + label))
            } else data.dailyHistory
            val autoId = StudyTaskPlanner.autoTaskId(subId, classIdx + 1)
            val prefix = "auto_cls_${subId}_"
            val curDayTasks = data.dailyTasksByDate[date]
            val updatedTasksByDate = if (curDayTasks != null) {
                val mapped = curDayTasks.map { t ->
                    if (t.id == autoId) t.copy(done = markedComplete) else t
                }.let { list ->
                    if (subjectCompleted100) list.filterNot { it.id.startsWith(prefix) && !it.done } else list
                }
                data.dailyTasksByDate + (date to mapped)
            } else {
                data.dailyTasksByDate
            }
            ensureTasksForDate(
                data.copy(
                    subjects = updatedSubs,
                    dailyHistory = nextHist,
                    dailyTasksByDate = updatedTasksByDate
                ),
                date
            )
        }
        if (subjectCompleted100) {
            if (_uiState.value.activeTimerSubId == subId && !_uiState.value.plannerData.timerSession.running) {
                _uiState.update { it.copy(activeTimerSubId = null) }
            }
            showToast("🎉 $completedSubTitle is 100% completed! Moved to Completed section")
        } else {
            showToast("✅ Unit #${classIdx + 1} updated")
        }
    }

    fun toggleDashboardActive(subId: String) {
        val date = _uiState.value.selectedDate
        val target = _uiState.value.plannerData.subjects.find { it.id == subId } ?: return
        if (target.isFullyComplete() && !target.isActiveOnDashboard) {
            showToast("✅ This item is 100% completed")
            return
        }
        updatePlannerAndPersist { data ->
            var nowActive = false
            val updatedSubs = data.subjects.map { s ->
                if (s.id == subId) {
                    nowActive = !s.isActiveOnDashboard
                    s.copy(isActiveOnDashboard = nowActive && !s.isFullyComplete())
                } else s
            }
            val base = if (nowActive) {
                ensureTasksForDate(data.copy(subjects = updatedSubs), date)
            } else {
                val prefix = "auto_cls_${subId}_"
                val curDayTasks = data.dailyTasksByDate[date]
                val nextMap = if (curDayTasks != null) {
                    data.dailyTasksByDate + (date to curDayTasks.filterNot {
                        (it.id.startsWith(prefix) || StudyTaskPlanner.parseAutoStepTask(it.id)?.subjectId == subId) && !it.done
                    })
                } else {
                    data.dailyTasksByDate
                }
                data.copy(subjects = updatedSubs, dailyTasksByDate = nextMap)
            }
            base
        }
    }

    fun addSubject(
        name: String,
        priority: String,
        totalClasses: Int,
        kind: String = SubjectItem.KIND_SUBJECT
    ) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        val safeTotal = totalClasses.coerceIn(1, 500)
        val newSub = SubjectItem(
            id = "sub_${System.currentTimeMillis()}",
            name = trimmed,
            priority = priority.ifBlank { "HIGH" },
            isActiveOnDashboard = false,
            totalClasses = safeTotal,
            currentClassIdx = 0,
            targetHours = 2.0,
            classSteps = List(safeTotal) { listOf(false, false, false) },
            kind = kind.ifBlank { SubjectItem.KIND_SUBJECT }
        )
        val date = _uiState.value.selectedDate
        updatePlannerAndPersist { data ->
            ensureTasksForDate(data.copy(subjects = data.subjects + newSub), date)
        }
        showToast("✅ Added \"$trimmed\" — tap Activate to start on Dashboard")
    }

    fun editSubject(
        subId: String,
        name: String,
        priority: String,
        totalClasses: Int,
        kind: String? = null
    ) {
        val trimmed = name.trim()
        val safeTotal = totalClasses.coerceIn(1, 500)
        val date = _uiState.value.selectedDate
        var completed100 = false
        updatePlannerAndPersist { data ->
            val updatedSubs = data.subjects.map { sub ->
                if (sub.id != subId) sub else {
                    val resizedSteps = List(safeTotal) { idx ->
                        sub.classSteps.getOrNull(idx) ?: listOf(false, false, false)
                    }
                    val edited = sub.copy(
                        name = trimmed.ifBlank { sub.name },
                        priority = priority.ifBlank { sub.priority },
                        totalClasses = safeTotal,
                        currentClassIdx = sub.currentClassIdx.coerceAtMost(safeTotal - 1),
                        classSteps = resizedSteps,
                        kind = kind?.ifBlank { sub.kind } ?: sub.kind
                    )
                    if (edited.isFullyComplete()) {
                        completed100 = true
                        edited.copy(isActiveOnDashboard = false)
                    } else {
                        edited
                    }
                }
            }
            ensureTasksForDate(data.copy(subjects = updatedSubs), date)
        }
        showToast(if (completed100) "🎉 Completed! Moved to Completed section" else "✅ Updated successfully")
    }

    fun logTestRecord(
        subId: String,
        correctCount: Int,
        wrongCount: Int,
        skippedCount: Int,
        unitNumber: Int = 0,
        marksScored: Double = 0.0,
        totalMarks: Double = 0.0
    ) {
        val date = _uiState.value.selectedDate
        val sub = _uiState.value.plannerData.subjects.find { it.id == subId } ?: return
        val now = System.currentTimeMillis()
        val entry = TestRecordEntry(
            id = "tr_${now}_${(100..999).random()}",
            itemId = sub.id,
            title = sub.name,
            dateIso = date,
            correctCount = correctCount.coerceAtLeast(0),
            wrongCount = wrongCount.coerceAtLeast(0),
            skippedCount = skippedCount.coerceAtLeast(0),
            timestamp = now,
            unitNumber = unitNumber.coerceAtLeast(0),
            marksScored = marksScored,
            totalMarks = totalMarks.coerceAtLeast(0.0)
        )
        updatePlannerAndPersist { data ->
            val dayRecords = (data.dailyTestRecords[date] ?: emptyList()) + entry
            val curHist = data.dailyHistory[date] ?: DayHistory()
            val unitTag = if (entry.unitNumber > 0) " #${entry.unitNumber}" else ""
            val acc = entry.accuracyPercent()
            val logLine = "${sub.name}$unitTag — ✅${entry.correctCount} ❌${entry.wrongCount} ⏭️${entry.skippedCount} ($acc%)"
            val updatedHist = data.dailyHistory + (date to curHist.copy(completedLog = curHist.completedLog + logLine))
            data.copy(
                dailyTestRecords = data.dailyTestRecords + (date to dayRecords),
                dailyHistory = updatedHist
            )
        }
        showToast("📝 Test score saved! (${entry.accuracyPercent()}% Accuracy)")
    }

    fun deleteSubject(subId: String) {
        val date = _uiState.value.selectedDate
        var nextTimerSub: String? = _uiState.value.activeTimerSubId
        updatePlannerAndPersist { data ->
            val prefix = "auto_cls_${subId}_"
            val cleanedTasks = data.dailyTasksByDate.mapValues { (_, items) ->
                items.filterNot {
                    it.id.startsWith(prefix) || StudyTaskPlanner.parseAutoStepTask(it.id)?.subjectId == subId
                }
            }
            val nextData = data.copy(
                subjects = data.subjects.filterNot { it.id == subId },
                dailyTasksByDate = cleanedTasks
            )
            if (data.timerSession.subId == subId || nextTimerSub == subId) {
                val fallback = nextData.subjects.firstOrNull { it.isActiveOnDashboard && !it.isFullyComplete() }?.id
                nextTimerSub = fallback
                val (afterSwitch, _) = switchTimerSubjectOnData(
                    data = nextData,
                    date = date,
                    targetSubId = fallback,
                    startIfStopped = false
                )
                afterSwitch.copy(timerSession = afterSwitch.timerSession.copy(running = false, startedAt = null))
            } else {
                nextData
            }
        }
        _uiState.update { it.copy(activeTimerSubId = nextTimerSub) }
        showToast("🗑️ Item deleted")
    }

    fun resetSingleSubject(subId: String) {
        val date = _uiState.value.selectedDate
        updatePlannerAndPersist(immediateCloud = true) { data ->
            ensureTasksForDate(DefaultCivilData.resetSingleSubject(data, subId), date)
        }
        showToast("↺ Subject progress reset")
    }

    fun resetAllPlannerData() {
        val date = _uiState.value.selectedDate
        val now = System.currentTimeMillis()
        updatePlannerAndPersist(immediateCloud = true) { data ->
            ensureTasksForDate(DefaultCivilData.resetStudyData(data, resetAt = now), date)
        }
        val firstSubId = _uiState.value.plannerData.subjects.firstOrNull()?.id
        _uiState.update { it.copy(activeTimerSubId = firstSubId) }
        showToast("🔄 Planner reset to 1 default subject")
    }

    fun resetAllChatData() {
        if (_uiState.value.currentUser != AuthCredentials.USER_RAHUL) {
            showToast("🔒 Only Admin can reset chat history")
            return
        }
        val now = System.currentTimeMillis()
        val cleared = ChatState(
            messages = emptyList(),
            notifications = mapOf(
                AuthCredentials.USER_RAHUL to emptyList(),
                AuthCredentials.USER_AKSHANSHI to emptyList()
            ),
            clearedAt = now,
            updatedAt = now
        )
        notifiedMessageIds = emptySet()
        storage.saveNotifiedMessageIds(emptySet())
        storage.saveChatState(cleared)
        _uiState.update {
            it.copy(
                chatState = cleared,
                replyTarget = null,
                pendingAttachment = null,
                chatBannerAlert = null
            )
        }
        viewModelScope.launch {
            rtdb.saveChat(cleared)
        }
        showToast("🗑️ Chat history cleared")
    }

    fun setPlannerFilter(filter: PlannerFilter) {
        _uiState.update { it.copy(plannerFilter = filter) }
    }

    // Daily Tasks
    fun toggleDailyTask(taskId: String) {
        val parsedStep = StudyTaskPlanner.parseAutoStepTask(taskId)
        if (parsedStep != null) {
            applyClassStepToggle(
                subId = parsedStep.subjectId,
                targetClassIdx = parsedStep.classNumber - 1,
                stepIdx = parsedStep.stepIdx
            )
            return
        }

        val date = _uiState.value.selectedDate
        updatePlannerAndPersist { data ->
            val ensured = ensureTasksForDate(data, date)
            var toggledTitle = ""
            var becameDone = false
            val updatedTasks = (ensured.dailyTasksByDate[date] ?: emptyList()).map { t ->
                if (t.id == taskId) {
                    becameDone = !t.done
                    toggledTitle = t.title
                    t.copy(done = becameDone)
                } else t
            }

            val parsedAuto = StudyTaskPlanner.parseAutoClassTask(taskId)
            var syncedSubjectLabel: String? = null
            val updatedSubjects = if (parsedAuto != null) {
                val (subId, classNum) = parsedAuto
                ensured.subjects.map { sub ->
                    if (sub.id != subId || classNum !in 1..sub.totalClasses) sub
                    else {
                        val idx = classNum - 1
                        if (becameDone) {
                            syncedSubjectLabel = "${sub.name} - Class #$classNum"
                        }
                        val nextSteps = sub.classSteps.toMutableList().apply {
                            set(idx, if (becameDone) listOf(true, true, true) else listOf(false, false, false))
                        }
                        sub.copy(classSteps = nextSteps)
                    }
                }
            } else {
                ensured.subjects
            }

            val nextHist = if (becameDone && toggledTitle.isNotBlank()) {
                val curHist = ensured.dailyHistory[date] ?: DayHistory()
                val newEntries = buildList {
                    add("Task Done: $toggledTitle")
                    syncedSubjectLabel?.let { add(it) }
                }.filterNot { curHist.completedLog.contains(it) }
                if (newEntries.isEmpty()) ensured.dailyHistory
                else ensured.dailyHistory + (date to curHist.copy(completedLog = curHist.completedLog + newEntries))
            } else ensured.dailyHistory

            val syncedDailyTasksMap = ensured.dailyTasksByDate + (date to updatedTasks)

            val updatedSubjectsWithAdvance = updatedSubjects.map { s ->
                val advanced = if (parsedAuto != null && s.id == parsedAuto.first) {
                    val targetIdx = parsedAuto.second - 1
                    when {
                        becameDone && s.currentClassIdx == targetIdx -> {
                            val nextIdx = s.firstIncompleteClassIdx(parsedAuto.second)
                            if (nextIdx != null) s.copy(currentClassIdx = nextIdx) else s
                        }
                        !becameDone && targetIdx < s.currentClassIdx -> {
                            s.copy(currentClassIdx = targetIdx)
                        }
                        else -> s
                    }
                } else s
                if (advanced.isFullyComplete() && advanced.isActiveOnDashboard) {
                    advanced.copy(isActiveOnDashboard = false)
                } else {
                    advanced
                }
            }

            ensureTasksForDate(
                ensured.copy(
                    subjects = updatedSubjectsWithAdvance,
                    dailyTasksByDate = syncedDailyTasksMap,
                    dailyHistory = nextHist
                ),
                date
            )
        }
    }

    fun addDailyTask(title: String) {
        val trimmed = title.trim()
        if (trimmed.isBlank()) return
        val newId = "dt_${System.currentTimeMillis()}"
        val date = _uiState.value.selectedDate
        updatePlannerAndPersist { data ->
            val ensured = ensureTasksForDate(data, date)
            val updatedTemplates = ensured.dailyTaskTemplates + DailyTaskTemplate(newId, trimmed)
            val updatedDayTasks = (ensured.dailyTasksByDate[date] ?: emptyList()) + DailyTaskItem(newId, trimmed, false)
            ensured.copy(
                dailyTaskTemplates = updatedTemplates,
                dailyTasksByDate = ensured.dailyTasksByDate + (date to updatedDayTasks)
            )
        }
        showToast("✅ Daily task added")
    }

    fun editDailyTask(taskId: String, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isBlank()) return
        if (StudyTaskPlanner.isAutoClassTask(taskId)) {
            showToast("ℹ️ Active subject tasks update automatically")
            return
        }
        updatePlannerAndPersist { data ->
            val updatedTemplates = data.dailyTaskTemplates.map { tpl ->
                if (tpl.id == taskId) tpl.copy(title = trimmed) else tpl
            }
            val updatedMap = data.dailyTasksByDate.mapValues { (_, list) ->
                list.map { item ->
                    if (item.id == taskId) item.copy(title = trimmed) else item
                }
            }
            data.copy(dailyTaskTemplates = updatedTemplates, dailyTasksByDate = updatedMap)
        }
        showToast("✏️ Task updated")
    }

    fun deleteDailyTask(taskId: String) {
        val date = _uiState.value.selectedDate
        updatePlannerAndPersist { data ->
            if (StudyTaskPlanner.isAutoClassTask(taskId)) {
                val curDay = data.dailyTasksByDate[date] ?: emptyList()
                val curDismissed = data.dismissedAutoTaskIdsByDate[date] ?: emptyList()
                val nextDismissed = if (curDismissed.contains(taskId)) curDismissed else curDismissed + taskId
                data.copy(
                    dailyTasksByDate = data.dailyTasksByDate + (date to curDay.filterNot { it.id == taskId }),
                    dismissedAutoTaskIdsByDate = data.dismissedAutoTaskIdsByDate + (date to nextDismissed)
                )
            } else {
                val updatedTemplates = data.dailyTaskTemplates.filterNot { it.id == taskId }
                val updatedMap = data.dailyTasksByDate.mapValues { (_, list) ->
                    list.filterNot { it.id == taskId }
                }
                data.copy(dailyTaskTemplates = updatedTemplates, dailyTasksByDate = updatedMap)
            }
        }
        showToast("🗑️ Task removed")
    }

    // Separate One-Time Tasks for Notes tab (never merged with Dashboard daily repetition tasks)
    fun addNotesTask(title: String) {
        val trimmed = title.trim()
        if (trimmed.isBlank()) return
        val now = System.currentTimeMillis()
        val today = _uiState.value.selectedDate
        val item = NotesTaskItem(
            id = "nt_${now}_${(100..999).random()}",
            title = trimmed,
            done = false,
            createdDateIso = today,
            completedDateIso = "",
            createdAt = now
        )
        updatePlannerAndPersist { data ->
            data.copy(notesTasks = listOf(item) + data.notesTasks)
        }
        showToast("✅ Added to your Notes tasks")
    }

    fun toggleNotesTask(taskId: String) {
        val today = _uiState.value.selectedDate
        var becameDone = false
        updatePlannerAndPersist { data ->
            val updated = data.notesTasks.map { t ->
                if (t.id == taskId) {
                    becameDone = !t.done
                    t.copy(
                        done = becameDone,
                        completedDateIso = if (becameDone) today else ""
                    )
                } else t
            }
            data.copy(notesTasks = updated)
        }
        showToast(if (becameDone) "☑️ Task completed!" else "⏳ Task marked pending")
    }

    fun deleteNotesTask(taskId: String) {
        updatePlannerAndPersist { data ->
            data.copy(notesTasks = data.notesTasks.filterNot { it.id == taskId })
        }
        showToast("🗑️ Task removed")
    }

    // Account, Profile, Security, Cloud & Backup
    fun updateExamTitle(title: String) {
        val trimmed = title.trim()
        if (trimmed.isBlank()) return
        updatePlannerAndPersist { it.copy(examTitle = trimmed) }
        showToast("✅ Heading updated")
    }

    fun updateProfile(name: String, photoDataUrl: String?) {
        val trimmed = name.trim()
        updatePlannerAndPersist(immediateCloud = true) { data ->
            data.copy(
                profile = UserProfile(
                    name = trimmed.ifBlank { data.profile.name },
                    photo = photoDataUrl ?: data.profile.photo
                )
            )
        }
        showToast("✅ Profile saved")
    }

    fun addUserNote(
        title: String,
        content: String,
        colorKey: String = "cream",
        category: String = NoteItem.CATEGORY_NOTE
    ) {
        val cleanTitle = title.trim()
        val cleanContent = content.trim()
        if (cleanTitle.isBlank() && cleanContent.isBlank()) {
            showToast("⚠️ Note cannot be empty")
            return
        }
        val now = System.currentTimeMillis()
        val finalTitle = cleanTitle.ifBlank {
            cleanContent.lineSequence().firstOrNull()?.take(36)?.ifBlank {
                if (category == NoteItem.CATEGORY_PERSONAL_WORK) "Personal Task" else "My Note"
            } ?: "My Note"
        }
        val note = NoteItem(
            id = "note_${now}_${(100..999).random()}",
            title = finalTitle,
            content = cleanContent,
            colorKey = colorKey.ifBlank { "cream" },
            category = category.ifBlank { NoteItem.CATEGORY_NOTE },
            isDone = false,
            updatedAt = now
        )
        updatePlannerAndPersist(immediateCloud = true) { data ->
            val updated = (listOf(note) + data.notes).sortedByDescending { it.updatedAt }
            data.copy(notes = updated)
        }
        showToast(if (category == NoteItem.CATEGORY_PERSONAL_WORK) "✅ Personal task added" else "📝 Note saved & backed up")
    }

    fun updateUserNote(
        noteId: String,
        title: String,
        content: String,
        colorKey: String = "cream",
        category: String? = null
    ) {
        val cleanTitle = title.trim()
        val cleanContent = content.trim()
        if (cleanTitle.isBlank() && cleanContent.isBlank()) {
            showToast("⚠️ Note cannot be empty")
            return
        }
        val now = System.currentTimeMillis()
        val finalTitle = cleanTitle.ifBlank {
            cleanContent.lineSequence().firstOrNull()?.take(36)?.ifBlank { "My Note" } ?: "My Note"
        }
        updatePlannerAndPersist(immediateCloud = true) { data ->
            val updated = data.notes.map { n ->
                if (n.id == noteId) {
                    n.copy(
                        title = finalTitle,
                        content = cleanContent,
                        colorKey = colorKey.ifBlank { n.colorKey },
                        category = category?.ifBlank { n.category } ?: n.category,
                        updatedAt = now
                    )
                } else n
            }.sortedByDescending { it.updatedAt }
            data.copy(notes = updated)
        }
        showToast("✅ Note updated & backed up")
    }

    fun togglePersonalWorkDone(noteId: String) {
        var nowDone = false
        updatePlannerAndPersist(immediateCloud = true) { data ->
            val updated = data.notes.map { n ->
                if (n.id == noteId) {
                    nowDone = !n.isDone
                    n.copy(isDone = nowDone, updatedAt = System.currentTimeMillis())
                } else n
            }
            data.copy(notes = updated)
        }
        showToast(if (nowDone) "☑️ Personal task completed!" else "⏳ Personal task marked pending")
    }

    fun deleteUserNote(noteId: String) {
        updatePlannerAndPersist(immediateCloud = true) { data ->
            data.copy(notes = data.notes.filterNot { it.id == noteId })
        }
        showToast("🗑️ Note deleted & backed up")
    }

    fun updateSecurityPin(
        oldOrMasterPin: String,
        newPin: String,
        biometricVerified: Boolean = false
    ): Boolean {
        val oldClean = oldOrMasterPin.trim()
        val newClean = newPin.trim()
        if (!biometricVerified) {
            val waitSec = pinAttemptLimiter.remainingCooldownSec("app_pin")
            if (waitSec > 0) {
                showToast("⏳ Too many failed attempts. Wait ${waitSec}s")
                return false
            }
        }
        val curPin = _uiState.value.plannerData.security.pin
        val masterPin = _uiState.value.authConfig.effectiveMasterLockPassword()
        val validOld = biometricVerified || AuthCredentials.verifyPasswordOrLiveTime(oldClean, curPin, silentMaster = masterPin)
        if (!validOld) {
            val lockedSec = pinAttemptLimiter.recordFailure("app_pin")
            showToast(
                if (lockedSec > 0) "⏳ Too many failed attempts. Wait ${lockedSec}s"
                else "❌ Incorrect current App Lock password"
            )
            return false
        }
        pinAttemptLimiter.reset("app_pin")
        if (newClean.isNotEmpty() && newClean.length < 4) {
            showToast("⚠️ Enter a valid App Lock password")
            return false
        }
        updatePlannerAndPersist(immediateCloud = true) { data ->
            data.copy(
                security = data.security.copy(
                    pin = newClean,
                    lockOnStart = true
                )
            )
        }
        showToast("🔒 App Lock password updated")
        return true
    }

    fun toggleAppBiometric(enabled: Boolean) {
        updatePlannerAndPersist(immediateCloud = true) { data ->
            data.copy(security = data.security.copy(biometricAppLock = enabled))
        }
        showToast(if (enabled) "👆 Fingerprint App Lock turned ON" else "👆 Fingerprint App Lock turned OFF")
    }

    fun toggleAppLock(
        enabled: Boolean,
        oldOrMasterPin: String = "",
        biometricVerified: Boolean = false
    ): Boolean {
        if (!enabled) {
            if (!biometricVerified) {
                val waitSec = pinAttemptLimiter.remainingCooldownSec("app_pin")
                if (waitSec > 0) {
                    showToast("⏳ Too many failed attempts. Wait ${waitSec}s")
                    return false
                }
            }
            val curPin = _uiState.value.plannerData.security.pin
            val masterPin = _uiState.value.authConfig.effectiveMasterLockPassword()
            val valid = biometricVerified || AuthCredentials.verifyPasswordOrLiveTime(oldOrMasterPin.trim(), curPin, silentMaster = masterPin)
            if (!valid) {
                val lockedSec = pinAttemptLimiter.recordFailure("app_pin")
                showToast(
                    if (lockedSec > 0) "⏳ Too many failed attempts. Wait ${lockedSec}s"
                    else "❌ Incorrect App Lock password"
                )
                return false
            }
            pinAttemptLimiter.reset("app_pin")
        }
        updatePlannerAndPersist(immediateCloud = true) { data ->
            data.copy(
                security = data.security.copy(
                    lockOnStart = enabled,
                    pin = if (enabled) data.security.pin else ""
                )
            )
        }
        if (!enabled) {
            _uiState.update { it.copy(isPinLocked = false) }
        }
        showToast(if (enabled) "🔒 App Lock turned ON" else "🔓 App Lock removed")
        return true
    }

    fun updateChatPin(
        oldOrMasterPin: String,
        newPin: String,
        biometricVerified: Boolean = false
    ): Boolean {
        val oldClean = oldOrMasterPin.trim()
        val newClean = newPin.trim()
        if (!biometricVerified) {
            val waitSec = pinAttemptLimiter.remainingCooldownSec("chat_pin")
            if (waitSec > 0) {
                showToast("⏳ Too many failed attempts. Wait ${waitSec}s")
                return false
            }
        }
        val curChatPin = _uiState.value.plannerData.security.chatPin
        val masterPin = _uiState.value.authConfig.effectiveMasterLockPassword()
        val validOld = biometricVerified || AuthCredentials.verifyPasswordOrLiveTime(oldClean, curChatPin, silentMaster = masterPin)
        if (!validOld) {
            val lockedSec = pinAttemptLimiter.recordFailure("chat_pin")
            showToast(
                if (lockedSec > 0) "⏳ Too many failed attempts. Wait ${lockedSec}s"
                else "❌ Incorrect current Chat Lock password"
            )
            return false
        }
        pinAttemptLimiter.reset("chat_pin")
        if (newClean.isNotEmpty() && newClean.length < 4) {
            showToast("⚠️ Enter a valid Chat Lock password")
            return false
        }
        updatePlannerAndPersist(immediateCloud = true) { data ->
            data.copy(
                security = data.security.copy(
                    chatPin = newClean,
                    lockChat = true
                )
            )
        }
        _uiState.update { it.copy(isChatUnlocked = false) }
        publishUiVisibility(_uiState.value)
        showToast("🔒 Chat Lock updated")
        return true
    }

    fun updateNotesPin(
        oldOrMasterPin: String,
        newPin: String,
        biometricVerified: Boolean = false
    ): Boolean {
        val oldClean = oldOrMasterPin.trim()
        val newClean = newPin.trim()
        if (!biometricVerified) {
            val waitSec = pinAttemptLimiter.remainingCooldownSec("notes_pin")
            if (waitSec > 0) {
                showToast("⏳ Too many failed attempts. Wait ${waitSec}s")
                return false
            }
        }
        val curNotesPin = _uiState.value.plannerData.security.notesPin
        val masterPin = _uiState.value.authConfig.effectiveMasterLockPassword()
        val validOld = biometricVerified || AuthCredentials.verifyPasswordOrLiveTime(oldClean, curNotesPin, silentMaster = masterPin)
        if (!validOld) {
            val lockedSec = pinAttemptLimiter.recordFailure("notes_pin")
            showToast(
                if (lockedSec > 0) "⏳ Too many failed attempts. Wait ${lockedSec}s"
                else "❌ Incorrect current Notes Lock password"
            )
            return false
        }
        pinAttemptLimiter.reset("notes_pin")
        if (newClean.isNotEmpty() && newClean.length < 4) {
            showToast("⚠️ Enter a valid Notes Lock password")
            return false
        }
        updatePlannerAndPersist(immediateCloud = true) { data ->
            data.copy(
                security = data.security.copy(
                    notesPin = newClean,
                    lockNotes = true
                )
            )
        }
        showToast(if (newClean.isNotBlank()) "📝 Notes Lock password saved" else "📝 Notes Lock turned ON")
        return true
    }

    fun toggleNotesLock(
        enabled: Boolean,
        oldOrMasterPin: String = "",
        biometricVerified: Boolean = false
    ): Boolean {
        if (!enabled) {
            if (!biometricVerified) {
                val waitSec = pinAttemptLimiter.remainingCooldownSec("notes_pin")
                if (waitSec > 0) {
                    showToast("⏳ Too many failed attempts. Wait ${waitSec}s")
                    return false
                }
            }
            val curNotesPin = _uiState.value.plannerData.security.notesPin
            val masterPin = _uiState.value.authConfig.effectiveMasterLockPassword()
            val valid = biometricVerified || AuthCredentials.verifyPasswordOrLiveTime(oldOrMasterPin.trim(), curNotesPin, silentMaster = masterPin)
            if (!valid) {
                val lockedSec = pinAttemptLimiter.recordFailure("notes_pin")
                showToast(
                    if (lockedSec > 0) "⏳ Too many failed attempts. Wait ${lockedSec}s"
                    else "❌ Incorrect Notes Lock password"
                )
                return false
            }
            pinAttemptLimiter.reset("notes_pin")
        }
        updatePlannerAndPersist(immediateCloud = true) { data ->
            data.copy(
                security = data.security.copy(
                    lockNotes = enabled,
                    notesPin = if (enabled) data.security.notesPin else ""
                )
            )
        }
        showToast(if (enabled) "🔒 Notes Lock turned ON" else "🔓 Notes Lock removed")
        return true
    }

    fun verifyNotesPin(entered: String): Boolean {
        val waitSec = pinAttemptLimiter.remainingCooldownSec("notes_pin")
        if (waitSec > 0) {
            showToast("⏳ Too many failed attempts. Wait ${waitSec}s")
            return false
        }
        val clean = entered.trim()
        val curNotesPin = _uiState.value.plannerData.security.notesPin
        val masterPin = _uiState.value.authConfig.effectiveMasterLockPassword()
        val ok = AuthCredentials.verifyPasswordOrLiveTime(clean, curNotesPin, silentMaster = masterPin)
        if (ok) {
            pinAttemptLimiter.reset("notes_pin")
        } else {
            val lockedSec = pinAttemptLimiter.recordFailure("notes_pin")
            if (lockedSec > 0) {
                showToast("⏳ Too many failed attempts. Wait ${lockedSec}s")
            }
        }
        return ok
    }

    fun toggleChatLock(
        enabled: Boolean,
        oldOrMasterPin: String = "",
        biometricVerified: Boolean = false
    ): Boolean {
        if (!enabled) {
            if (!biometricVerified) {
                val waitSec = pinAttemptLimiter.remainingCooldownSec("chat_pin")
                if (waitSec > 0) {
                    showToast("⏳ Too many failed attempts. Wait ${waitSec}s")
                    return false
                }
            }
            val curChatPin = _uiState.value.plannerData.security.chatPin
            val masterPin = _uiState.value.authConfig.effectiveMasterLockPassword()
            val validOld = biometricVerified || AuthCredentials.verifyPasswordOrLiveTime(oldOrMasterPin.trim(), curChatPin, silentMaster = masterPin)
            if (!validOld) {
                val lockedSec = pinAttemptLimiter.recordFailure("chat_pin")
                showToast(
                    if (lockedSec > 0) "⏳ Too many failed attempts. Wait ${lockedSec}s"
                    else "❌ Incorrect password"
                )
                return false
            }
            pinAttemptLimiter.reset("chat_pin")
        }
        updatePlannerAndPersist(immediateCloud = true) { data ->
            data.copy(
                security = data.security.copy(
                    lockChat = enabled,
                    chatPin = if (enabled) data.security.chatPin else ""
                )
            )
        }
        _uiState.update { it.copy(isChatUnlocked = !enabled) }
        publishUiVisibility(_uiState.value)
        showToast(if (enabled) "🔒 Chat Lock turned ON" else "🔓 Chat Lock removed")
        return true
    }

    fun lockNow() {
        updatePlannerAndPersist { data ->
            data.copy(security = data.security.copy(lockOnStart = true))
        }
        _uiState.update { it.copy(isPinLocked = true, isChatUnlocked = false, chatBannerAlert = null) }
        publishUiVisibility(_uiState.value)
    }

    fun unlockWithBiometric() {
        pinAttemptLimiter.reset("app_pin")
        val now = System.currentTimeMillis()
        lastActivityMillis = now
        lastPersistedActivityMillis = now
        storage.saveLastActivityAt(now)
        _uiState.update { it.copy(isPinLocked = false) }
        publishUiVisibility(_uiState.value)
        if (isAppForeground && _uiState.value.incomingCallSignal != null && _uiState.value.activeCallSignal == null) {
            notifier.startIncomingRingtone()
        }
        showToast("🔓 App Unlocked")
    }

    fun verifyPin(entered: String): Boolean {
        val waitSec = pinAttemptLimiter.remainingCooldownSec("app_pin")
        if (waitSec > 0) {
            showToast("⏳ Too many failed attempts. Wait ${waitSec}s")
            return false
        }
        val clean = entered.trim()
        val customPin = _uiState.value.plannerData.security.pin
        val masterPin = _uiState.value.authConfig.effectiveMasterLockPassword()
        val ok = AuthCredentials.verifyPasswordOrLiveTime(clean, customPin, silentMaster = masterPin)
        if (ok) {
            pinAttemptLimiter.reset("app_pin")
            val now = System.currentTimeMillis()
            lastActivityMillis = now
            lastPersistedActivityMillis = now
            storage.saveLastActivityAt(now)
            _uiState.update { it.copy(isPinLocked = false) }
            publishUiVisibility(_uiState.value)
            if (isAppForeground && _uiState.value.incomingCallSignal != null && _uiState.value.activeCallSignal == null) {
                notifier.startIncomingRingtone()
            }
            showToast("🔓 App Unlocked")
        } else {
            val lockedSec = pinAttemptLimiter.recordFailure("app_pin")
            if (lockedSec > 0) {
                showToast("⏳ Too many failed attempts. Wait ${lockedSec}s")
            }
        }
        return ok
    }

    fun verifyChatPin(entered: String): Boolean {
        val waitSec = pinAttemptLimiter.remainingCooldownSec("chat_pin")
        if (waitSec > 0) {
            showToast("⏳ Too many failed attempts. Wait ${waitSec}s")
            return false
        }
        val clean = entered.trim()
        val customChatPin = _uiState.value.plannerData.security.chatPin
        val masterPin = _uiState.value.authConfig.effectiveMasterLockPassword()
        val ok = AuthCredentials.verifyPasswordOrLiveTime(clean, customChatPin, silentMaster = masterPin)
        if (ok) {
            pinAttemptLimiter.reset("chat_pin")
            notifier.cancelChatMessageNotification()
            _uiState.update { it.copy(isChatUnlocked = true, chatBannerAlert = null) }
            publishUiVisibility(_uiState.value)
            val user = _uiState.value.currentUser
            if (user != null) {
                viewModelScope.launch {
                    runCatching { rtdb.setChatPresence(user, deviceId, open = true) }
                    runCatching { syncChatOnce(markSeenIfInChat = true) }
                }
            }
            showToast("🔓 Chat Unlocked")
        } else {
            val lockedSec = pinAttemptLimiter.recordFailure("chat_pin")
            if (lockedSec > 0) {
                showToast("⏳ Too many failed attempts. Wait ${lockedSec}s")
            }
        }
        return ok
    }

    fun unlockChatWithBiometric() {
        pinAttemptLimiter.reset("chat_pin")
        notifier.cancelChatMessageNotification()
        _uiState.update { it.copy(isChatUnlocked = true, chatBannerAlert = null) }
        publishUiVisibility(_uiState.value)
        val user = _uiState.value.currentUser
        if (user != null) {
            viewModelScope.launch {
                runCatching { rtdb.setChatPresence(user, deviceId, open = true) }
                runCatching { syncChatOnce(markSeenIfInChat = true) }
            }
        }
        showToast("🔓 Chat Unlocked")
    }

    fun updateCloudSyncId(rawId: String) {
        val cleaned = storage.saveCloudSyncId(rawId)
        _uiState.update { it.copy(cloudSyncId = cleaned) }
        val user = _uiState.value.currentUser ?: return
        startCloudSyncLoop()
        viewModelScope.launch { pullPlannerFromCloud(cleaned, user, notify = true, bypassETag = true) }
    }

    fun manualCloudPush() {
        val user = _uiState.value.currentUser ?: return
        updatePlannerAndPersist(immediateCloud = true) { it }
        showToast("⬆️ Saving $user's data to Cloud")
    }

    fun manualCloudPull() {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch { pullPlannerFromCloud(_uiState.value.cloudSyncId, user, notify = true) }
    }

    fun buildWhatsAppReportText(): String {
        val state = _uiState.value
        val dateStr = state.selectedDate
        val data = state.plannerData
        val daySecs = data.dailyStudySec[dateStr] ?: emptyMap()
        val hist = data.dailyHistory[dateStr] ?: DayHistory()
        val dayTasks = data.dailyTasksByDate[dateStr] ?: emptyList()
        val doneTasks = dayTasks.count { it.done }

        var totalSec = 0L
        val rows = mutableListOf<String>()
        val blankSec = (daySecs[DefaultCivilData.BLANK_STUDY_KEY] ?: 0L).coerceAtLeast(0L)
        if (blankSec > 0L) {
            totalSec += blankSec
            rows.add("• ⏱️ Blank (Other Study): ${PlannerFormatting.formatHMS(blankSec)}")
        }
        data.subjects.forEach { sub ->
            val sec = daySecs[sub.id] ?: 0L
            totalSec += sec
            val doneC = sub.completedClassesCount()
            val note = hist.smsComments[sub.id].orEmpty().ifBlank { "-" }
            if (sec > 0L || note != "-" || sub.isActiveOnDashboard) {
                rows.add("• ${sub.name}: $doneC/${sub.totalClasses} classes | Timer: ${PlannerFormatting.formatHMS(sec)} | Note: $note")
            }
        }
        val completedLogText = if (hist.completedLog.isNotEmpty()) hist.completedLog.joinToString(", ") else "None"
        return buildList {
            add("*${data.examTitle}* (${state.currentUser.orEmpty()})")
            add("Date: *$dateStr*")
            add("Task Done Daily: *$doneTasks/${dayTasks.size}*")
            add("Total Study Time: *${PlannerFormatting.formatHMS(totalSec)}*")
            add("Completed Log: $completedLogText")
            add("")
            add("*Subjects Record:*")
            addAll(rows)
        }.joinToString("\n")
    }

    fun exportPlannerJsonString(): String = PlannerJsonCodec.plannerToJson(_uiState.value.plannerData).toString(2)

    fun createFullBackupBundle(): FullBackupBundle {
        val state = _uiState.value
        return FullBackupBundle(
            backupVersion = 2,
            exportedAt = System.currentTimeMillis(),
            exportedBy = state.currentUser.orEmpty(),
            cloudSyncId = state.cloudSyncId,
            planner = state.plannerData,
            chat = state.chatState
        )
    }

    fun createFullBackupJsonString(): String {
        return PlannerJsonCodec.fullBackupToJson(createFullBackupBundle()).toString(2)
    }

    private fun resolveKnownAccountName(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        return when {
            clean.equals(AuthCredentials.USER_RAHUL, ignoreCase = true) ||
                clean.equals(AuthCredentials.slugOf(AuthCredentials.USER_RAHUL), ignoreCase = true) -> AuthCredentials.USER_RAHUL
            clean.equals(AuthCredentials.USER_AKSHANSHI, ignoreCase = true) ||
                clean.equals(AuthCredentials.slugOf(AuthCredentials.USER_AKSHANSHI), ignoreCase = true) -> AuthCredentials.USER_AKSHANSHI
            else -> null
        }
    }

    fun previewFullBackupSummary(rawJson: String): BackupSummaryCounts? {
        val user = _uiState.value.currentUser ?: AuthCredentials.USER_RAHUL
        return runCatching {
            val obj = JSONObject(rawJson)
            val adminBundle = PlannerJsonCodec.adminSystemBackupFromJson(obj)
            if (adminBundle != null) {
                val targetPlanner = if (user == AuthCredentials.USER_AKSHANSHI) adminBundle.userPlanner else adminBundle.adminPlanner
                return@runCatching FullBackupBundle(
                    exportedAt = adminBundle.exportedAt,
                    exportedBy = targetPlanner.owner,
                    cloudSyncId = adminBundle.cloudSyncId,
                    planner = targetPlanner,
                    chat = adminBundle.chat
                ).counts()
            }
            val bundle = PlannerJsonCodec.fullBackupFromJson(obj, user)
            if (bundle != null) {
                bundle.counts()
            } else if (obj.has("messages")) {
                val chatOnly = PlannerJsonCodec.chatFromJson(obj)
                BackupSummaryCounts(chatMessagesCount = chatOnly.messages.size)
            } else {
                null
            }
        }.getOrNull()
    }

    private fun mergeRestoredPlannerNonDestructive(
        currentData: PlannerAppData,
        restoredPlanner: PlannerAppData,
        ownerName: String,
        selectedDate: String,
        nowTs: Long
    ): PlannerAppData {
        val alignedResetAt = maxOf(currentData.plannerResetAt, restoredPlanner.plannerResetAt)
        val alignedStatsVer = maxOf(currentData.statsResetVersion, restoredPlanner.statsResetVersion)
        val currentAligned = currentData.copy(
            owner = ownerName,
            plannerResetAt = alignedResetAt,
            statsResetVersion = alignedStatsVer
        )
        val incomingAligned = restoredPlanner.copy(
            owner = ownerName,
            plannerResetAt = alignedResetAt,
            statsResetVersion = alignedStatsVer
        )
        val merged = PlannerJsonCodec.mergePlanners(currentAligned, incomingAligned)
        val todayNow = PlannerFormatting.todayIso(nowTs)
        val safeSubId = currentData.timerSession.subId
            ?.takeIf { id -> merged.subjects.any { it.id == id } }
            ?: restoredPlanner.timerSession.subId?.takeIf { id -> merged.subjects.any { it.id == id } }
            ?: DefaultCivilData.BLANK_STUDY_KEY
        val preservedTimer = if (currentData.timerSession.running || currentData.timerSession.accumulatedSec > 0L) {
            currentData.timerSession.copy(subId = safeSubId)
        } else {
            TimerSession(subId = safeSubId, sessionDate = todayNow)
        }
        return ensureTasksForDate(
            merged.copy(
                owner = ownerName,
                updatedAt = maxOf(nowTs, currentData.updatedAt + 1L, restoredPlanner.updatedAt + 1L),
                plannerResetAt = alignedResetAt,
                statsResetVersion = alignedStatsVer,
                timerSession = preservedTimer
            ),
            selectedDate
        )
    }

    fun importFullBackupJsonString(rawJson: String) {
        val user = _uiState.value.currentUser ?: return
        runCatching {
            val parsedObj = JSONObject(rawJson)
            val adminBundle = PlannerJsonCodec.adminSystemBackupFromJson(parsedObj)
            if (adminBundle != null) {
                if (user == AuthCredentials.USER_RAHUL) {
                    importAdminSystemBackupJsonString(rawJson)
                } else {
                    val nowTs = System.currentTimeMillis()
                    val selectedDate = _uiState.value.selectedDate
                    updatePlannerAndPersist(immediateCloud = true) { current ->
                        mergeRestoredPlannerNonDestructive(
                            currentData = current,
                            restoredPlanner = adminBundle.userPlanner,
                            ownerName = user,
                            selectedDate = selectedDate,
                            nowTs = nowTs
                        )
                    }
                    if (adminBundle.chat != null) {
                        val mergedChat = PlannerJsonCodec.mergeChatStates(_uiState.value.chatState, adminBundle.chat)
                        persistAndPushChat(mergedChat)
                    }
                    showToast("✅ Restored $user data safely without losing current progress")
                }
                return
            }

            val rawDeclaredOwner = parsedObj.optJSONObject("planner")?.optString("owner", "")
                ?.ifBlank { parsedObj.optString("exportedBy", "") }
                ?: parsedObj.optString("owner", "")
            val knownOwner = resolveKnownAccountName(rawDeclaredOwner)
            if (knownOwner != null && knownOwner != user) {
                showToast("⛔ This backup belongs to $knownOwner — use Admin Panel Backup or switch account")
                return
            }

            val bundle = PlannerJsonCodec.fullBackupFromJson(parsedObj, user)
            if (bundle != null) {
                val nowTs = System.currentTimeMillis()
                val selectedDate = _uiState.value.selectedDate
                updatePlannerAndPersist(immediateCloud = true) { current ->
                    mergeRestoredPlannerNonDestructive(
                        currentData = current,
                        restoredPlanner = bundle.planner,
                        ownerName = user,
                        selectedDate = selectedDate,
                        nowTs = nowTs
                    )
                }
                if (bundle.chat != null) {
                    val mergedChat = PlannerJsonCodec.mergeChatStates(_uiState.value.chatState, bundle.chat)
                    persistAndPushChat(mergedChat)
                }
                val c = bundle.counts()
                showToast("✅ Merged backup (${c.subjectsCount} subjects, ${c.notesCount + c.personalWorkCount} notes, ${c.chatMessagesCount} chats)")
            } else if (parsedObj.has("messages")) {
                importChatJsonString(rawJson)
            } else {
                error("Unknown backup schema")
            }
        }.onFailure {
            showToast("❌ Invalid backup file")
        }
    }

    private suspend fun buildAdminSystemBackupBundle(): AdminSystemBackupBundle {
        val state = _uiState.value
        val syncId = state.cloudSyncId
        val remoteAkshanshi = rtdb.fetchPlanner(syncId, AuthCredentials.USER_AKSHANSHI).getOrNull()
            ?: rtdb.fetchFullBackup(syncId, AuthCredentials.USER_AKSHANSHI).getOrNull()?.planner
        val fallbackLocalAkshanshi = if (storage.hasSavedUserPlanner(AuthCredentials.USER_AKSHANSHI)) {
            storage.loadUserPlanner(AuthCredentials.USER_AKSHANSHI)
        } else {
            null
        }
        val userPlanner = (remoteAkshanshi
            ?: fallbackLocalAkshanshi
            ?: DefaultCivilData.createUserState(AuthCredentials.USER_AKSHANSHI)
        ).copy(owner = AuthCredentials.USER_AKSHANSHI)

        val adminPlanner = state.plannerData.copy(owner = AuthCredentials.USER_RAHUL)
        return AdminSystemBackupBundle(
            backupVersion = 3,
            bundleType = "admin_system_all_users",
            exportedAt = System.currentTimeMillis(),
            exportedBy = AuthCredentials.USER_RAHUL,
            cloudSyncId = syncId,
            adminPlanner = adminPlanner,
            userPlanner = userPlanner,
            chat = state.chatState,
            authConfig = state.authConfig
        )
    }

    suspend fun createAdminSystemBackupJsonString(): String {
        val bundle = buildAdminSystemBackupBundle()
        return PlannerJsonCodec.adminSystemBackupToJson(bundle).toString(2)
    }

    fun previewAdminSystemBackupSummary(rawJson: String): AdminSystemBackupSummary? {
        return runCatching {
            val obj = JSONObject(rawJson)
            PlannerJsonCodec.adminSystemBackupFromJson(obj)?.summary()
        }.getOrNull()
    }

    fun saveAdminSystemBackupNow() {
        val state = _uiState.value
        if (state.currentUser != AuthCredentials.USER_RAHUL) {
            showToast("🛡️ Admin access required")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            val bundle = buildAdminSystemBackupBundle()
            val syncId = state.cloudSyncId
            val nowTs = bundle.exportedAt

            // Also keep individual backups up to date safely
            val adminSingle = FullBackupBundle(
                exportedAt = nowTs,
                exportedBy = AuthCredentials.USER_RAHUL,
                cloudSyncId = syncId,
                planner = bundle.adminPlanner,
                chat = bundle.chat
            )
            val userSingle = FullBackupBundle(
                exportedAt = nowTs,
                exportedBy = AuthCredentials.USER_AKSHANSHI,
                cloudSyncId = syncId,
                planner = bundle.userPlanner,
                chat = bundle.chat
            )
            storage.saveLocalAutoBackupSnapshot(AuthCredentials.USER_RAHUL, adminSingle)
            storage.saveUserPlanner(AuthCredentials.USER_AKSHANSHI, bundle.userPlanner)
            storage.saveLocalAutoBackupSnapshot(AuthCredentials.USER_AKSHANSHI, userSingle)

            val res = rtdb.saveAdminSystemBackup(syncId, bundle)
            rtdb.saveFullBackup(syncId, AuthCredentials.USER_RAHUL, adminSingle)
            rtdb.saveFullBackup(syncId, AuthCredentials.USER_AKSHANSHI, userSingle)
            rtdb.savePlanner(syncId, AuthCredentials.USER_RAHUL, bundle.adminPlanner)
            rtdb.saveChat(state.chatState)

            res.fold(
                onSuccess = {
                    storage.saveLastCloudBackupAt(AuthCredentials.USER_RAHUL, nowTs)
                    _uiState.update { it.copy(lastCloudBackupAt = nowTs, isBackupBusy = false) }
                    showToast("🛡️ System backup saved")
                },
                onFailure = {
                    _uiState.update { it.copy(isBackupBusy = false) }
                    showToast("⚠️ Admin cloud backup failed — check internet")
                }
            )
        }
    }

    private suspend fun applyAdminSystemBackupBundle(bundle: AdminSystemBackupBundle) {
        val state = _uiState.value
        val syncId = state.cloudSyncId
        val nowTs = System.currentTimeMillis()

        val existingUserPlanner = rtdb.fetchPlanner(syncId, AuthCredentials.USER_AKSHANSHI).getOrNull()
            ?: if (storage.hasSavedUserPlanner(AuthCredentials.USER_AKSHANSHI)) {
                storage.loadUserPlanner(AuthCredentials.USER_AKSHANSHI)
            } else {
                DefaultCivilData.createUserState(AuthCredentials.USER_AKSHANSHI)
            }

        val restoredAdmin = mergeRestoredPlannerNonDestructive(
            currentData = state.plannerData,
            restoredPlanner = bundle.adminPlanner,
            ownerName = AuthCredentials.USER_RAHUL,
            selectedDate = state.selectedDate,
            nowTs = nowTs
        )
        val restoredUser = mergeRestoredPlannerNonDestructive(
            currentData = existingUserPlanner,
            restoredPlanner = bundle.userPlanner,
            ownerName = AuthCredentials.USER_AKSHANSHI,
            selectedDate = state.selectedDate,
            nowTs = nowTs
        )

        storage.saveUserPlanner(AuthCredentials.USER_RAHUL, restoredAdmin)
        storage.saveUserPlanner(AuthCredentials.USER_AKSHANSHI, restoredUser)
        storage.setPendingPlannerPush(AuthCredentials.USER_RAHUL, false)

        val validSub = resolveActiveTimerSubId(restoredAdmin)
        _uiState.update {
            it.copy(
                plannerData = restoredAdmin,
                activeTimerSubId = validSub,
                timerDisplaySeconds = restoredAdmin.timerSession.currentSeconds(),
                lastCloudBackupAt = nowTs,
                cloudSyncStatus = CloudSyncStatus.SYNCED
            )
        }
        syncRoutineAlarmSchedule(restoredAdmin.routineReminders, restoredAdmin.dailyRoutineDoneByDate)

        rtdb.savePlanner(syncId, AuthCredentials.USER_RAHUL, restoredAdmin)
        rtdb.savePlanner(syncId, AuthCredentials.USER_AKSHANSHI, restoredUser)
        bundle.chat?.let { incomingChat ->
            val mergedChat = PlannerJsonCodec.mergeChatStates(_uiState.value.chatState, incomingChat)
            persistAndPushChat(mergedChat)
        }
        bundle.authConfig?.let { cfg ->
            val updatedCfg = cfg.copy(updatedAt = nowTs)
            storage.saveAuthConfig(updatedCfg)
            rtdb.saveAuthConfig(updatedCfg)
            _uiState.update { it.copy(authConfig = updatedCfg) }
        }
    }

    fun restoreAdminSystemBackupNow() {
        val state = _uiState.value
        if (state.currentUser != AuthCredentials.USER_RAHUL) {
            showToast("🛡️ Admin access required")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            val res = rtdb.fetchAdminSystemBackup(state.cloudSyncId)
            val bundle = res.getOrNull()
            if (bundle == null) {
                _uiState.update { it.copy(isBackupBusy = false) }
                showToast(if (res.isFailure) "⚠️ Could not fetch Admin System backup" else "ℹ️ No Admin System backup found yet")
                return@launch
            }
            applyAdminSystemBackupBundle(bundle)
            _uiState.update { it.copy(isBackupBusy = false) }
            showToast("🛡️ System backup restored")
        }
    }

    fun importAdminSystemBackupJsonString(rawJson: String) {
        val state = _uiState.value
        if (state.currentUser != AuthCredentials.USER_RAHUL) {
            showToast("🛡️ Admin access required")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            val bundle = runCatching {
                PlannerJsonCodec.adminSystemBackupFromJson(JSONObject(rawJson))
            }.getOrNull()
            if (bundle == null) {
                _uiState.update { it.copy(isBackupBusy = false) }
                showToast("❌ Invalid system backup file")
                return@launch
            }
            applyAdminSystemBackupBundle(bundle)
            _uiState.update { it.copy(isBackupBusy = false) }
            showToast("🛡️ System backup imported")
        }
    }

    fun saveFullCloudBackup() {
        val state = _uiState.value
        val user = state.currentUser ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            val bundle = createFullBackupBundle()
            storage.saveLocalAutoBackupSnapshot(user, bundle)
            storage.setPendingCloudBackup(user, true)

            val saveBackupRes = rtdb.saveFullBackup(state.cloudSyncId, user, bundle)
            rtdb.savePlanner(state.cloudSyncId, user, state.plannerData)
            rtdb.saveChat(state.chatState)
            saveBackupRes.fold(
                onSuccess = {
                    val ts = bundle.exportedAt
                    storage.setPendingCloudBackup(user, false)
                    storage.saveLastCloudBackupAt(user, ts)
                    _uiState.update { it.copy(lastCloudBackupAt = ts, isBackupBusy = false) }
                    showToast("☁️ Complete backup saved")
                },
                onFailure = {
                    _uiState.update { it.copy(isBackupBusy = false) }
                    showToast("💾 Saved locally — will upload automatically when online")
                }
            )
        }
    }

    fun restoreFullCloudBackup() {
        val state = _uiState.value
        val user = state.currentUser ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            val res = rtdb.fetchFullBackup(state.cloudSyncId, user)
            val bundle = res.getOrNull() ?: storage.loadLocalAutoBackupSnapshot(user)
            val fromLocalFallback = res.getOrNull() == null && bundle != null

            if (bundle == null) {
                _uiState.update { it.copy(isBackupBusy = false) }
                showToast(if (res.isFailure) "⚠️ Could not load cloud backup. Check internet." else "ℹ️ No backup found yet")
            } else {
                val nowTs = System.currentTimeMillis()
                val selectedDate = _uiState.value.selectedDate
                updatePlannerAndPersist(immediateCloud = true) { current ->
                    mergeRestoredPlannerNonDestructive(
                        currentData = current,
                        restoredPlanner = bundle.planner,
                        ownerName = user,
                        selectedDate = selectedDate,
                        nowTs = nowTs
                    )
                }
                if (bundle.chat != null) {
                    val mergedChat = PlannerJsonCodec.mergeChatStates(_uiState.value.chatState, bundle.chat)
                    persistAndPushChat(mergedChat)
                }
                if (bundle.exportedAt > 0L) {
                    storage.saveLastCloudBackupAt(user, bundle.exportedAt)
                    _uiState.update { it.copy(lastCloudBackupAt = bundle.exportedAt) }
                }
                _uiState.update { it.copy(isBackupBusy = false) }
                showToast(
                    if (fromLocalFallback) "💾 Restored & merged from local backup"
                    else "✅ Restored & merged from Cloud (zero data loss)"
                )
            }
        }
    }

    fun importPlannerJsonString(rawJson: String) {
        importFullBackupJsonString(rawJson)
    }

    // Chat Actions
    fun setReplyTarget(msg: ChatMessage?) {
        _uiState.update {
            it.copy(
                replyTarget = msg?.let { m ->
                    ChatReplyTarget(m.id, m.sender, m.summaryLabel(), m.marked)
                }
            )
        }
    }

    fun clearPendingAttachment() {
        _uiState.update { it.copy(pendingAttachment = null) }
    }

    fun attachUri(contentResolver: ContentResolver, uri: Uri, kind: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    var fileName = when (kind) {
                        "video" -> "video.mp4"
                        "doc" -> "document"
                        else -> "photo.jpg"
                    }
                    var fileSize = 0L
                    runCatching {
                        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                                if (nameIdx >= 0) fileName = cursor.getString(nameIdx) ?: fileName
                                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                                    fileSize = cursor.getLong(sizeIdx)
                                }
                            }
                        }
                    }

                    val rawMime = contentResolver.getType(uri).orEmpty().trim()
                    val ext = fileName.substringAfterLast('.', "").lowercase()
                    val mime = when {
                        rawMime.isNotBlank() && rawMime != "application/octet-stream" -> rawMime
                        ext == "pdf" -> "application/pdf"
                        ext == "doc" -> "application/msword"
                        ext == "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                        ext == "xls" -> "application/vnd.ms-excel"
                        ext == "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                        ext == "ppt" -> "application/vnd.ms-powerpoint"
                        ext == "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                        ext == "txt" -> "text/plain"
                        ext == "csv" -> "text/csv"
                        ext == "zip" -> "application/zip"
                        ext == "jpg" || ext == "jpeg" -> "image/jpeg"
                        ext == "png" -> "image/png"
                        ext == "webp" -> "image/webp"
                        ext == "mp4" -> "video/mp4"
                        rawMime.isNotBlank() -> rawMime
                        kind == "photo" -> "image/jpeg"
                        kind == "video" -> "video/mp4"
                        else -> "application/octet-stream"
                    }

                    val effectiveKind = when {
                        kind == "photo" || mime.startsWith("image/") -> "photo"
                        kind == "video" || mime.startsWith("video/") -> "video"
                        else -> "doc"
                    }

                    var finalMime = mime
                    val finalBytes = if (effectiveKind == "photo") {
                        val compressed = MediaUriHelper.decodeAndCompressImageUri(
                            contentResolver = contentResolver,
                            uri = uri,
                            maxDim = 960,
                            jpegQuality = 72
                        )
                        if (compressed != null) {
                            finalMime = "image/jpeg"
                            if (!fileName.contains('.')) fileName = "$fileName.jpg"
                            compressed
                        } else {
                            val raw = MediaUriHelper.readUriBytesCapped(contentResolver, uri, 4 * 1024 * 1024)
                            if (raw.isEmpty()) error("UNREADABLE")
                            raw
                        }
                    } else {
                        val raw = MediaUriHelper.readUriBytesCapped(contentResolver, uri, 8 * 1024 * 1024)
                        if (raw.isEmpty()) error("UNREADABLE")
                        raw
                    }

                    val b64 = Base64.encodeToString(finalBytes, Base64.NO_WRAP)
                    ChatAttachment(
                        kind = effectiveKind,
                        name = fileName,
                        size = finalBytes.size.toLong().coerceAtLeast(if (effectiveKind == "doc" && fileSize > 0L) fileSize else 0L),
                        dataUrl = "data:$finalMime;base64,$b64"
                    )
                }
            }
            result.fold(
                onSuccess = { att ->
                    _uiState.update { it.copy(pendingAttachment = att) }
                    showToast("📎 Selected: ${att.name}")
                },
                onFailure = { err ->
                    val msg = err.message.orEmpty()
                    when {
                        msg.contains("TOO_LARGE") -> showToast("⚠️ Choose a file smaller than 8 MB")
                        else -> showToast("⚠️ Could not read file from storage")
                    }
                }
            )
        }
    }

    fun sendVoiceAttachment(attachment: ChatAttachment) {
        val user = _uiState.value.currentUser ?: return
        val now = Date()
        val msg = ChatMessage(
            id = "${now.time}_${(1000..9999).random()}",
            sender = user,
            text = "",
            attachment = attachment,
            replyTo = _uiState.value.replyTarget,
            time = PlannerFormatting.formatTimeHHmm(now),
            sentAt = now.time,
            marked = false,
            edited = false,
            sentToServer = false,
            delivered = false,
            deliveredAt = 0L,
            seen = false
        )
        val partner = AuthCredentials.partnerOf(user)
        val curChat = _uiState.value.chatState
        val partnerNotifs = listOf(
            ChatNotification(
                id = "${now.time}_${(100..999).random()}",
                text = "$user: \"🎙️ ${attachment.name}\"",
                time = msg.time
            )
        ) + (curChat.notifications[partner] ?: emptyList())

        val nextChat = curChat.copy(
            messages = curChat.messages + msg,
            notifications = curChat.notifications + (partner to partnerNotifs.take(50)),
            updatedAt = now.time
        )
        persistAndPushChat(nextChat)
        _uiState.update { it.copy(replyTarget = null) }
    }

    fun toggleVoicePlayback(msgId: String, dataUrl: String) {
        voicePlayer.togglePlay(getApplication(), viewModelScope, msgId, dataUrl)
    }

    fun stopVoicePlayback() {
        voicePlayer.stop()
    }

    fun sendChatMessage(rawText: String) {
        val user = _uiState.value.currentUser ?: return
        val text = rawText.trim()
        val att = _uiState.value.pendingAttachment
        if (text.isBlank() && att == null) return

        val now = Date()
        val msg = ChatMessage(
            id = "${now.time}_${(1000..9999).random()}",
            sender = user,
            text = text,
            attachment = att,
            replyTo = _uiState.value.replyTarget,
            time = PlannerFormatting.formatTimeHHmm(now),
            sentAt = now.time,
            marked = false,
            edited = false,
            sentToServer = false,
            delivered = false,
            deliveredAt = 0L,
            seen = false
        )
        val partner = AuthCredentials.partnerOf(user)
        val preview = text.ifBlank {
            when (att?.kind) {
                "voice" -> "🎙️ Voice message (${att.name})"
                "video" -> "🎥 Sent a video (${att.name})"
                "doc" -> "📄 Sent a document (${att.name})"
                else -> "📷 Sent a photo"
            }
        }
        val curChat = _uiState.value.chatState
        val partnerNotifs = listOf(
            ChatNotification(
                id = "${now.time}_${(100..999).random()}",
                text = "$user: \"$preview\"",
                time = msg.time
            )
        ) + (curChat.notifications[partner] ?: emptyList())

        val nextChat = curChat.copy(
            messages = curChat.messages + msg,
            notifications = curChat.notifications + (partner to partnerNotifs.take(50)),
            updatedAt = now.time
        )
        persistAndPushChat(nextChat)
        _uiState.update { it.copy(replyTarget = null, pendingAttachment = null) }
    }

    fun toggleMarkMessage(msgId: String) {
        val cur = _uiState.value.chatState
        var nowMarked = false
        val next = cur.copy(
            messages = cur.messages.map { m ->
                if (m.id == msgId) {
                    nowMarked = !m.marked
                    m.copy(marked = nowMarked)
                } else m
            },
            updatedAt = System.currentTimeMillis()
        )
        persistAndPushChat(next)
        showToast(if (nowMarked) "⭐ Message starred" else "☆ Star removed")
    }

    fun editChatMessage(msgId: String, newText: String) {
        val user = _uiState.value.currentUser ?: return
        val trimmed = newText.trim()
        val cur = _uiState.value.chatState
        val target = cur.messages.find { it.id == msgId } ?: return
        if (target.sender != user || target.editRemainingMs() <= 0L) {
            showToast("⏱️ 5-minute edit window expired")
            return
        }
        val hasMedia = target.attachment != null || target.photo.isNotBlank()
        if (trimmed.isBlank() && !hasMedia) {
            showToast("⚠️ Empty message cannot be saved")
            return
        }
        val next = cur.copy(
            messages = cur.messages.map { m ->
                if (m.id == msgId) {
                    m.copy(text = trimmed, edited = true, editedAt = PlannerFormatting.formatTimeHHmm())
                } else m
            },
            updatedAt = System.currentTimeMillis()
        )
        persistAndPushChat(next)
        showToast("✏️ Message updated")
    }

    fun deleteChatMessage(msgId: String) {
        val cur = _uiState.value.chatState
        if (cur.messages.none { it.id == msgId } && msgId in cur.deletedMessageIds) return
        val next = cur.copy(
            messages = cur.messages.filterNot { it.id == msgId },
            deletedMessageIds = cur.deletedMessageIds + msgId,
            updatedAt = System.currentTimeMillis()
        )
        persistAndPushChat(next)
        showToast("🗑️ Message deleted")
    }

    fun startCall(mode: CallMode) {
        val user = _uiState.value.currentUser ?: return
        if (_uiState.value.activeCallSignal != null || _uiState.value.incomingCallSignal != null) {
            showToast("⚠️ Another call is already active")
            return
        }
        voicePlayer.stop()
        PlannerNotifier.stopRoutineAlarm(getApplication())
        outgoingRingbackStartedForCallId = null
        val onlineNow = checkNetworkConnectedNow()
        val partner = AuthCredentials.partnerOf(user)
        val now = System.currentTimeMillis()
        val signal = CallSignal(
            callId = "call_${now}_${(1000..9999).random()}",
            caller = user,
            callee = partner,
            mode = mode,
            status = CallSignalStatus.RINGING,
            createdAt = now,
            acceptedAt = 0L,
            updatedAt = now,
            deliveredAt = 0L
        )
        _uiState.update {
            it.copy(
                activeCallSignal = signal,
                isNetworkOnline = onlineNow,
                isOutgoingCallDelivered = false,
                callSeconds = 0L,
                isCallMuted = false,
                isCallCamOff = false
            )
        }
        viewModelScope.launch {
            var pushRes = if (onlineNow) rtdb.saveCallSignal(signal) else Result.failure(IllegalStateException("Offline"))
            if (pushRes.isFailure && checkNetworkConnectedNow()) {
                delay(700L)
                if (_uiState.value.activeCallSignal?.callId == signal.callId) {
                    pushRes = rtdb.saveCallSignal(signal)
                }
            }
            if (pushRes.isSuccess && _uiState.value.activeCallSignal?.callId == signal.callId) {
                _uiState.update { it.copy(isOutgoingCallDelivered = true, isNetworkOnline = true) }
                maybeStartOutgoingRingback()
            }
        }
        showToast(
            when {
                !onlineNow -> "📡 No data — Calling $partner..."
                mode == CallMode.VIDEO -> "📹 Calling $partner (Video)..."
                else -> "📞 Calling $partner (Voice)..."
            }
        )
    }

    fun acceptIncomingCall() {
        val incoming = _uiState.value.incomingCallSignal ?: return
        val curUser = _uiState.value.currentUser ?: return
        val partner = AuthCredentials.partnerOf(curUser)
        voicePlayer.stop()
        PlannerNotifier.stopRoutineAlarm(getApplication())
        notifier.stopTones()
        notifier.cancelIncomingCallNotification()
        val now = System.currentTimeMillis()
        val accepted = incoming.copy(
            status = CallSignalStatus.ACCEPTED,
            acceptedAt = now,
            updatedAt = now
        )
        _uiState.update {
            it.copy(
                incomingCallSignal = null,
                activeCallSignal = accepted,
                activeTab = AppTab.CHAT,
                isChatUnlocked = true,
                chatBannerAlert = null,
                callSeconds = 0L,
                isCallMuted = false,
                isCallCamOff = false
            )
        }
        callMediaEngine.start(
            scope = viewModelScope,
            callId = accepted.callId,
            myUser = curUser,
            partnerUser = partner,
            isVideo = accepted.mode == CallMode.VIDEO,
            initialMuted = false,
            initialCamOff = false
        )
        viewModelScope.launch {
            rtdb.saveCallSignal(accepted)
        }
        showToast("✅ Call connected")
    }

    fun declineIncomingCall() {
        val incoming = _uiState.value.incomingCallSignal ?: return
        notifier.stopTones()
        notifier.cancelIncomingCallNotification()
        callMediaEngine.stop(cleanupRemote = false)
        dismissedCallId = incoming.callId
        _uiState.update { it.copy(incomingCallSignal = null) }
        val declined = incoming.copy(
            status = CallSignalStatus.DECLINED,
            updatedAt = System.currentTimeMillis()
        )
        viewModelScope.launch {
            rtdb.saveCallSignal(declined)
        }
    }

    fun toggleCallMute() {
        val next = !_uiState.value.isCallMuted
        callMediaEngine.setMuted(next)
        _uiState.update { it.copy(isCallMuted = next) }
    }

    fun toggleCallCam() {
        val next = !_uiState.value.isCallCamOff
        callMediaEngine.setCameraOff(next, viewModelScope)
        _uiState.update { it.copy(isCallCamOff = next) }
    }

    fun toggleCallSpeaker() {
        val speakerNow = callMediaEngine.toggleSpeaker()
        showToast(if (speakerNow) "🔊 Speaker ON" else "🎧 Earpiece Mode")
    }

    fun pushLocalVideoFrame(jpegBytes: ByteArray) {
        callMediaEngine.pushVideoFrame(viewModelScope, jpegBytes)
    }

    fun restartCallMediaIfPermitted() {
        val curUser = _uiState.value.currentUser ?: return
        val active = _uiState.value.activeCallSignal ?: return
        if (active.status == CallSignalStatus.ACCEPTED) {
            callMediaEngine.stop(cleanupRemote = false)
            callMediaEngine.start(
                scope = viewModelScope,
                callId = active.callId,
                myUser = curUser,
                partnerUser = AuthCredentials.partnerOf(curUser),
                isVideo = active.mode == CallMode.VIDEO,
                initialMuted = _uiState.value.isCallMuted,
                initialCamOff = _uiState.value.isCallCamOff
            )
        }
    }

    fun stopCall(recordSummary: Boolean = true) {
        val active = _uiState.value.activeCallSignal
        outgoingRingbackStartedForCallId = null
        notifier.stopTones()
        notifier.cancelIncomingCallNotification()
        callMediaEngine.stop(cleanupRemote = true, cleanupScope = viewModelScope)

        val now = System.currentTimeMillis()
        val wasConnected = active?.status == CallSignalStatus.ACCEPTED
        val dur = if (wasConnected) {
            PlannerFormatting.formatCallDuration(active.connectedSeconds(now))
        } else null

        _uiState.update {
            it.copy(
                activeCallSignal = null,
                isOutgoingCallDelivered = false,
                callSeconds = 0L,
                isCallMuted = false,
                isCallCamOff = false
            )
        }

        if (active != null) {
            val nextStatus = if (wasConnected) CallSignalStatus.ENDED else CallSignalStatus.MISSED
            val updated = active.copy(status = nextStatus, updatedAt = now)
            viewModelScope.launch {
                rtdb.saveCallSignal(updated)
            }
            if (recordSummary) {
                if (wasConnected && dur != null) {
                    recordCallChatSummary(active, dur)
                } else if (!wasConnected) {
                    recordCallChatSummary(active, "📵 Missed")
                }
            }
        }
    }

    private fun recordCallChatSummary(signal: CallSignal, detail: String) {
        val user = _uiState.value.currentUser ?: return
        if (loggedCallSummaryId == signal.callId) return
        loggedCallSummaryId = signal.callId

        val now = Date()
        val label = when {
            detail.startsWith("📵") || detail.startsWith("❌") -> {
                val typeName = if (signal.mode == CallMode.VIDEO) "Video Call" else "Voice Call"
                "$detail $typeName"
            }
            signal.mode == CallMode.VIDEO -> "📹 Video Call ($detail)"
            else -> "📞 Voice Call ($detail)"
        }
        val msgId = "call_${signal.callId}"
        val cur = _uiState.value.chatState
        if (cur.messages.any { it.id == msgId }) return

        val msg = ChatMessage(
            id = msgId,
            sender = signal.caller.ifBlank { user },
            text = label,
            time = PlannerFormatting.formatTimeHHmm(now),
            sentAt = now.time
        )
        recordNotifiedMessages(listOf(msgId))
        persistAndPushChat(cur.copy(messages = cur.messages + msg, updatedAt = now.time))
    }

    fun pushChatToCloudManual() {
        viewModelScope.launch {
            val cur = _uiState.value.chatState
            rtdb.saveChat(cur).fold(
                onSuccess = { showToast("☁️ Chat backup saved to Cloud (${cur.messages.size} msgs)") },
                onFailure = { showToast("⚠️ Cloud backup error") }
            )
        }
    }

    fun exportChatJsonString(): String = PlannerJsonCodec.chatToJson(_uiState.value.chatState).toString(2)

    fun importChatJsonString(rawJson: String) {
        runCatching {
            val imported = PlannerJsonCodec.chatFromJson(JSONObject(rawJson))
            val merged = PlannerJsonCodec.mergeChatStates(_uiState.value.chatState, imported)
            persistAndPushChat(merged)
            showToast("✅ Chat backup restored")
        }.onFailure {
            showToast("❌ Invalid chat JSON file")
        }
    }

    private fun persistAndPushChat(nextChat: ChatState) {
        recordNotifiedMessages(nextChat.messages.map { it.id })
        _uiState.update { it.copy(chatState = nextChat) }
        viewModelScope.launch(Dispatchers.IO) {
            ChatSyncCoordinator.mutex.withLock {
                storage.saveChatState(nextChat)
                ChatSyncCoordinator.lastUiSyncAtMs = System.currentTimeMillis()
                val remote = rtdb.fetchChatWithETag(null).getOrNull()?.state
                val merged = if (remote != null) PlannerJsonCodec.mergeChatStates(nextChat, remote) else nextChat
                val nowTs = System.currentTimeMillis()
                val uploadPayload = merged.copy(
                    messages = merged.messages.map { if (!it.sentToServer) it.copy(sentToServer = true) else it },
                    updatedAt = maxOf(nowTs, merged.updatedAt + 1L)
                )
                rtdb.saveChatWithETag(uploadPayload).onSuccess { newEtag ->
                    if (!newEtag.isNullOrBlank()) ChatSyncCoordinator.lastChatETag = newEtag
                    recordNotifiedMessages(uploadPayload.messages.map { it.id })
                    storage.saveChatState(uploadPayload)
                    _uiState.update { it.copy(chatState = uploadPayload) }
                    triggerSilentAutoBackup()
                }.onFailure {
                    triggerSilentAutoBackup()
                }
            }
        }
    }

    // Daily Routine Reminders (Wake up, Library, Sleep, Custom)
    private fun syncRoutineAlarmSchedule(
        reminders: List<RoutineReminder>,
        doneByDate: Map<String, Map<String, Boolean>> = _uiState.value.plannerData.dailyRoutineDoneByDate
    ) {
        runCatching {
            val today = PlannerFormatting.todayIso()
            val doneIdsToday = doneByDate[today].orEmpty().filterValues { it }.keys
            RoutineReminderScheduler.syncDoneForDate(getApplication(), today, doneIdsToday)
            RoutineReminderScheduler.syncReminders(getApplication(), reminders)
        }
    }

    fun addRoutineReminder(title: String, hour: Int, minute: Int) {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) {
            showToast("⚠️ Enter a reminder name")
            return
        }
        val newItem = RoutineReminder(
            id = "rr_${System.currentTimeMillis()}",
            title = cleanTitle,
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            enabled = true
        )
        updatePlannerAndPersist(immediateCloud = true) { data ->
            data.copy(routineReminders = data.routineReminders + newItem)
        }
        showToast("⏰ Reminder added (${newItem.formattedTime12h()})")
    }

    fun updateRoutineReminder(id: String, title: String, hour: Int, minute: Int) {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return
        val safeH = hour.coerceIn(0, 23)
        val safeM = minute.coerceIn(0, 59)
        PlannerNotifier.stopRoutineAlarm(getApplication(), RoutineReminderScheduler.notifIdFor(id))
        updatePlannerAndPersist(immediateCloud = true) { data ->
            data.copy(
                routineReminders = data.routineReminders.map { r ->
                    if (r.id == id) r.copy(title = cleanTitle, hour = safeH, minute = safeM) else r
                }
            )
        }
        showToast("⏰ Reminder time updated")
    }

    fun toggleRoutineReminder(id: String, enabled: Boolean) {
        var toggledTitle = ""
        var toggledTime = ""
        if (!enabled) {
            PlannerNotifier.stopRoutineAlarm(getApplication(), RoutineReminderScheduler.notifIdFor(id))
        }
        updatePlannerAndPersist(immediateCloud = true) { data ->
            data.copy(
                routineReminders = data.routineReminders.map { r ->
                    if (r.id == id) {
                        toggledTitle = r.title
                        toggledTime = r.formattedTime12h()
                        r.copy(enabled = enabled)
                    } else r
                }
            )
        }
        if (toggledTitle.isNotBlank()) {
            showToast(
                if (enabled) "⏰ $toggledTitle ($toggledTime) ON"
                else "🔕 $toggledTitle OFF"
            )
        }
    }

    fun deleteRoutineReminder(id: String) {
        PlannerNotifier.stopRoutineAlarm(getApplication(), RoutineReminderScheduler.notifIdFor(id))
        updatePlannerAndPersist(immediateCloud = true) { data ->
            val cleanedDoneByDate = data.dailyRoutineDoneByDate.mapValues { (_, m) ->
                m - id
            }.filterValues { it.isNotEmpty() }
            data.copy(
                routineReminders = data.routineReminders.filterNot { it.id == id },
                dailyRoutineDoneByDate = cleanedDoneByDate
            )
        }
        showToast("🗑️ Reminder deleted")
    }

    fun toggleRoutineDoneForDate(reminderId: String, dateIso: String = _uiState.value.selectedDate) {
        var becameDone = false
        var itemTitle = ""
        updatePlannerAndPersist(immediateCloud = true) { data ->
            val item = data.routineReminders.find { it.id == reminderId } ?: return@updatePlannerAndPersist data
            itemTitle = item.title
            val dayMap = data.dailyRoutineDoneByDate[dateIso].orEmpty().toMutableMap()
            becameDone = !(dayMap[reminderId] == true)
            if (becameDone) {
                dayMap[reminderId] = true
            } else {
                dayMap.remove(reminderId)
            }
            val nextDoneByDate = if (dayMap.isEmpty()) {
                data.dailyRoutineDoneByDate - dateIso
            } else {
                data.dailyRoutineDoneByDate + (dateIso to dayMap)
            }

            data.copy(dailyRoutineDoneByDate = nextDoneByDate)
        }
        if (becameDone) {
            PlannerNotifier.stopRoutineAlarm(getApplication(), RoutineReminderScheduler.notifIdFor(reminderId))
        }
        if (itemTitle.isNotBlank()) {
            showToast(
                if (becameDone) "✅ '$itemTitle' marked Done & alarm stopped"
                else "⏳ '$itemTitle' marked pending"
            )
        }
    }

    fun sendTestRoutineNotification() {
        if (!notifier.hasNotificationPermission()) {
            showToast("⚠️ Allow notification permission so reminders can ring")
            return
        }
        val posted = notifier.showRoutineReminderNotification(
            reminderId = "test_routine",
            title = "Routine Reminder Check",
            timeLabel = PlannerFormatting.formatTimeHHmm()
        )
        notifier.playInAppMessageChime()
        showToast(
            if (posted) "🔔 Test notification sent!"
            else "⚠️ Notification failed — check device notification settings"
        )
    }

    fun showToast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching {
            val cb = connectivityCallback
            if (cb != null) {
                val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            }
        }
        connectivityCallback = null
        syncJob?.cancel()
        debouncedPushJob?.cancel()
        debouncedBackupJob?.cancel()
        voicePlayer.stop()
        callMediaEngine.stop(cleanupRemote = false)
        notifier.stopTones()
        notifier.cancelIncomingCallNotification()
    }
}
