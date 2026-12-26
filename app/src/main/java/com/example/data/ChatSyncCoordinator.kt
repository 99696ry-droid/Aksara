package com.example.data

import kotlinx.coroutines.sync.Mutex

/**
 * Process-wide coordinator that serializes shared chat sync/push operations across
 * PlannerViewModel, NotificationSyncService, and BackgroundSyncReceiver while caching
 * the Firebase RTDB ETag so unchanged chat polls return HTTP 304 without re-downloading
 * multi-MB attachments.
 */
object ChatSyncCoordinator {
    val mutex = Mutex()

    @Volatile
    var lastChatETag: String? = null

    @Volatile
    var lastUiSyncAtMs: Long = 0L

    @Volatile
    var lastBgSyncAtMs: Long = 0L

    fun invalidateETag() {
        lastChatETag = null
    }

    fun reset() {
        lastChatETag = null
        lastUiSyncAtMs = 0L
        lastBgSyncAtMs = 0L
    }
}
