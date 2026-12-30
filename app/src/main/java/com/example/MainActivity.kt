package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.notifications.PlannerNotifier
import com.example.ui.AppTab
import com.example.ui.PlannerApp
import com.example.ui.PlannerViewModel
import com.example.ui.theme.TimeTrackerTheme

class MainActivity : FragmentActivity() {
    private val plannerViewModel: PlannerViewModel by viewModels()
    private var openChatTrigger by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        handleNotificationIntent(intent)
        setContent {
            val uiState by plannerViewModel.uiState.collectAsStateWithLifecycle()
            val isDark = uiState.isDarkMode
            val view = LocalView.current
            DisposableEffect(isDark) {
                val style = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
                onDispose {}
            }
            val shouldSecureWindow = uiState.isPinLocked ||
                uiState.requiredUpdateGate != null ||
                (uiState.activeTab == AppTab.CHAT && uiState.plannerData.security.lockChat) ||
                (uiState.activeTab == AppTab.NOTES && uiState.plannerData.security.lockNotes)
            DisposableEffect(shouldSecureWindow) {
                if (shouldSecureWindow) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                onDispose {}
            }
            val keepAwakeForGlow = uiState.isBlackTimerVisible && uiState.currentUser != null && !uiState.isPinLocked
            val showOverLockForTimer = uiState.isBlackTimerVisible || uiState.plannerData.timerSession.running
            DisposableEffect(keepAwakeForGlow, showOverLockForTimer) {
                if (keepAwakeForGlow) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                    setShowWhenLocked(showOverLockForTimer)
                } else {
                    @Suppress("DEPRECATION")
                    if (showOverLockForTimer) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
                    }
                }
                onDispose {}
            }
            TimeTrackerTheme(darkTheme = isDark) {
                PlannerApp(
                    openChatTrigger = openChatTrigger,
                    viewModel = plannerViewModel
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        plannerViewModel.setAppForeground(true)
        plannerViewModel.checkInactivityLock()
        runCatching { com.example.notifications.RoutineReminderScheduler.rescheduleStoredReminders(this) }
    }

    override fun onStop() {
        super.onStop()
        plannerViewModel.setAppForeground(false)
        plannerViewModel.persistActivityTimestamp()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        plannerViewModel.recordUserActivity()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent?.getStringExtra(PlannerNotifier.EXTRA_OPEN_TAB) == PlannerNotifier.TAB_CHAT) {
            openChatTrigger += 1
        }
        val callAction = intent?.getStringExtra(PlannerNotifier.EXTRA_CALL_ACTION)
        val callId = intent?.getStringExtra(PlannerNotifier.EXTRA_CALL_ID).orEmpty()
        if (callAction == PlannerNotifier.CALL_ACTION_ACCEPT && callId.isNotBlank()) {
            plannerViewModel.requestAcceptCallFromNotification(callId)
        }
    }
}
