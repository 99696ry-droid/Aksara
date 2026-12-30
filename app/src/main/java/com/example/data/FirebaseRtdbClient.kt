package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

class FirebaseRtdbClient(
    private val baseUrl: String = RTDB_BASE_URL
) {
    companion object {
        const val RTDB_BASE_URL = "https://project-e227244d-649f-496a-8a1-default-rtdb.asia-southeast1.firebasedatabase.app"
    }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()
    private val sseClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun plannerPath(syncId: String, userName: String): String =
        "planners/$syncId/${AuthCredentials.slugOf(userName)}"

    suspend fun observePathSse(
        path: String,
        onRemoteChange: suspend (isInitial: Boolean) -> Unit
    ) = withContext(Dispatchers.IO) {
        var backoffMs = 1000L
        var forceRefreshNext = false
        while (currentCoroutineContext().isActive) {
            val openedAt = System.currentTimeMillis()
            val url = buildUrl(path, forceRefresh = forceRefreshNext)
            forceRefreshNext = false
            val request = Request.Builder()
                .url(url)
                .header("Accept", "text/event-stream")
                .header("Cache-Control", "no-cache")
                .get()
                .build()
            val call = sseClient.newCall(request)
            val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion {
                runCatching { call.cancel() }
            }
            var shouldReconnectQuickly = false
            try {
                call.execute().use { response ->
                    if (response.code == 401 && Firebase.auth.currentUser != null) {
                        forceRefreshNext = true
                        shouldReconnectQuickly = true
                    }
                    if (!response.isSuccessful) {
                        error("SSE HTTP ${response.code}")
                    }
                    val reader = response.body?.charStream()?.buffered() ?: return@use
                    var eventName = ""
                    var hasData = false
                    var eventCount = 0
                    while (currentCoroutineContext().isActive) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) {
                            if (eventName == "auth_revoked" || eventName == "cancel") {
                                shouldReconnectQuickly = eventName == "auth_revoked"
                                if (eventName == "auth_revoked") forceRefreshNext = true
                                break
                            }
                            if ((eventName == "put" || eventName == "patch") && hasData) {
                                eventCount += 1
                                onRemoteChange(eventCount == 1)
                            }
                            eventName = ""
                            hasData = false
                        } else if (line.startsWith("event:")) {
                            eventName = line.removePrefix("event:").trim()
                        } else if (line.startsWith("data:")) {
                            hasData = true
                        }
                    }
                }
            } catch (_: Throwable) {
                // Reconnect after backoff when stream drops or network flaps
            } finally {
                cancelHandle?.dispose()
            }
            if (!currentCoroutineContext().isActive) break
            val aliveFor = System.currentTimeMillis() - openedAt
            if (shouldReconnectQuickly || aliveFor > 15_000L) {
                backoffMs = 1000L
            }
            delay(backoffMs)
            backoffMs = (backoffMs * 2L).coerceAtMost(6000L)
        }
    }

    private suspend fun buildUrl(path: String, forceRefresh: Boolean = false): String {
        val trimmedBase = baseUrl.trimEnd('/')
        val trimmedPath = path.trimStart('/')
        val rawUrl = "$trimmedBase/$trimmedPath.json"
        val idToken = runCatching {
            Firebase.auth.currentUser?.getIdToken(forceRefresh)?.await()?.token
        }.getOrNull()?.takeIf { it.isNotBlank() }
        return if (idToken != null) {
            "$rawUrl?auth=${URLEncoder.encode(idToken, "UTF-8")}"
        } else {
            rawUrl
        }
    }

    private suspend inline fun <T> executeWithTokenRetry(
        path: String,
        buildRequest: (url: String) -> Request,
        handleResponse: (okhttp3.Response) -> T
    ): T {
        val firstUrl = buildUrl(path, forceRefresh = false)
        client.newCall(buildRequest(firstUrl)).execute().use { response ->
            if (response.code == 401 && runCatching { Firebase.auth.currentUser }.getOrNull() != null) {
                val refreshedUrl = buildUrl(path, forceRefresh = true)
                return client.newCall(buildRequest(refreshedUrl)).execute().use { retryResponse ->
                    handleResponse(retryResponse)
                }
            }
            return handleResponse(response)
        }
    }

    data class ETagJsonResult(
        val notModified: Boolean,
        val json: JSONObject? = null,
        val etag: String? = null
    )

    suspend fun getJsonWithETag(path: String, ifNoneMatch: String?): Result<ETagJsonResult> = withContext(Dispatchers.IO) {
        runCatching {
            executeWithTokenRetry(
                path = path,
                buildRequest = { url ->
                    val builder = Request.Builder()
                        .url(url)
                        .header("X-Firebase-ETag", "true")
                        .get()
                    if (!ifNoneMatch.isNullOrBlank()) {
                        builder.header("If-None-Match", ifNoneMatch)
                    }
                    builder.build()
                },
                handleResponse = { response ->
                    if (response.code == 304) {
                        ETagJsonResult(notModified = true, etag = ifNoneMatch)
                    } else {
                        if (!response.isSuccessful) {
                            error("HTTP ${response.code}")
                        }
                        val newEtag = response.header("ETag")
                        val body = response.body?.string()?.trim().orEmpty()
                        val json = if (body.isEmpty() || body == "null") null else JSONObject(body)
                        ETagJsonResult(notModified = false, json = json, etag = newEtag)
                    }
                }
            )
        }
    }

    suspend fun getJson(path: String, forceNetwork: Boolean = false): Result<JSONObject?> = withContext(Dispatchers.IO) {
        runCatching {
            executeWithTokenRetry(
                path = path,
                buildRequest = { url ->
                    val builder = Request.Builder()
                        .url(url)
                        .get()
                    if (forceNetwork) {
                        builder.cacheControl(CacheControl.FORCE_NETWORK)
                        builder.header("Cache-Control", "no-cache")
                    }
                    builder.build()
                },
                handleResponse = { response ->
                    if (!response.isSuccessful) {
                        error("HTTP ${response.code}")
                    }
                    val body = response.body?.string()?.trim().orEmpty()
                    if (body.isEmpty() || body == "null") null else JSONObject(body)
                }
            )
        }
    }

    suspend fun putJsonWithETag(path: String, json: JSONObject): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = json.toString()
            executeWithTokenRetry(
                path = path,
                buildRequest = { url ->
                    Request.Builder()
                        .url(url)
                        .header("X-Firebase-ETag", "true")
                        .put(payload.toRequestBody(jsonMediaType))
                        .build()
                },
                handleResponse = { response ->
                    if (!response.isSuccessful) {
                        error("HTTP ${response.code}")
                    }
                    response.header("ETag")
                }
            )
        }
    }

    suspend fun putJson(path: String, json: JSONObject): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = json.toString()
            executeWithTokenRetry(
                path = path,
                buildRequest = { url ->
                    Request.Builder()
                        .url(url)
                        .put(payload.toRequestBody(jsonMediaType))
                        .build()
                },
                handleResponse = { response ->
                    if (!response.isSuccessful) {
                        error("HTTP ${response.code}")
                    }
                }
            )
        }
    }

    suspend fun patchJson(path: String, json: JSONObject): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = json.toString()
            executeWithTokenRetry(
                path = path,
                buildRequest = { url ->
                    Request.Builder()
                        .url(url)
                        .patch(payload.toRequestBody(jsonMediaType))
                        .build()
                },
                handleResponse = { response ->
                    if (!response.isSuccessful) {
                        error("HTTP ${response.code}")
                    }
                }
            )
        }
    }

    data class PlannerFetchResult(
        val notModified: Boolean,
        val data: PlannerAppData? = null,
        val etag: String? = null
    )

    suspend fun fetchPlannerWithETag(
        syncId: String,
        userName: String,
        ifNoneMatch: String?
    ): Result<PlannerFetchResult> {
        val path = "planners/$syncId/${AuthCredentials.slugOf(userName)}"
        return getJsonWithETag(path, ifNoneMatch).map { res ->
            if (res.notModified) {
                PlannerFetchResult(notModified = true, etag = res.etag)
            } else {
                PlannerFetchResult(
                    notModified = false,
                    data = res.json?.let { PlannerJsonCodec.plannerFromJson(it, userName) },
                    etag = res.etag
                )
            }
        }
    }

    suspend fun fetchPlanner(syncId: String, userName: String): Result<PlannerAppData?> {
        val path = "planners/$syncId/${AuthCredentials.slugOf(userName)}"
        return getJson(path).map { json ->
            json?.let { PlannerJsonCodec.plannerFromJson(it, userName) }
        }
    }

    suspend fun savePlannerWithETag(syncId: String, userName: String, data: PlannerAppData): Result<String?> {
        val path = "planners/$syncId/${AuthCredentials.slugOf(userName)}"
        return putJsonWithETag(path, PlannerJsonCodec.plannerToJson(data))
    }

    suspend fun savePlanner(syncId: String, userName: String, data: PlannerAppData): Result<Unit> {
        val path = "planners/$syncId/${AuthCredentials.slugOf(userName)}"
        return putJson(path, PlannerJsonCodec.plannerToJson(data))
    }

    suspend fun fetchUserProfile(syncId: String, userName: String): Result<UserProfile?> {
        val path = "planners/$syncId/${AuthCredentials.slugOf(userName)}/profile"
        return getJson(path).map { json ->
            json?.let {
                UserProfile(
                    name = it.optString("name").ifBlank { userName },
                    photo = it.optString("photo", "")
                )
            }
        }
    }

    data class ChatFetchResult(
        val notModified: Boolean,
        val state: ChatState? = null,
        val etag: String? = null
    )

    suspend fun fetchChatWithETag(ifNoneMatch: String?): Result<ChatFetchResult> {
        return getJsonWithETag("chats/shared_dual_chat", ifNoneMatch).map { res ->
            if (res.notModified) {
                ChatFetchResult(notModified = true, etag = res.etag)
            } else {
                ChatFetchResult(
                    notModified = false,
                    state = res.json?.let { PlannerJsonCodec.chatFromJson(it) },
                    etag = res.etag
                )
            }
        }
    }

    suspend fun fetchChat(): Result<ChatState?> {
        return getJson("chats/shared_dual_chat").map { json ->
            json?.let { PlannerJsonCodec.chatFromJson(it) }
        }
    }

    suspend fun saveChatWithETag(state: ChatState): Result<String?> {
        return putJsonWithETag("chats/shared_dual_chat", PlannerJsonCodec.chatToJson(state))
    }

    suspend fun saveChat(state: ChatState): Result<Unit> {
        return putJson("chats/shared_dual_chat", PlannerJsonCodec.chatToJson(state))
    }

    data class PartnerPresence(
        val online: Boolean = false,
        val typing: Boolean = false
    )

    suspend fun setChatPresence(
        userName: String,
        deviceId: String,
        open: Boolean,
        typing: Boolean = false
    ): Result<Unit> {
        val slug = AuthCredentials.slugOf(userName)
        val now = System.currentTimeMillis()
        val payload = JSONObject().apply {
            put("open", open)
            put("typing", typing)
            put("typingAt", if (typing) now else 0L)
            put("updatedAt", now)
        }
        return putJson("chats/chat_open_presence/$slug/devices/$deviceId", payload)
    }

    suspend fun fetchPartnerPresenceState(partnerName: String): Result<PartnerPresence> {
        val slug = AuthCredentials.slugOf(partnerName)
        val now = System.currentTimeMillis()
        return getJson("chats/chat_open_presence/$slug").map { json ->
            if (json == null) return@map PartnerPresence()
            var anyOnline = false
            var anyTyping = false
            val devicesObj = json.optJSONObject("devices")
            if (devicesObj != null) {
                val keys = devicesObj.keys()
                while (keys.hasNext()) {
                    val devObj = devicesObj.optJSONObject(keys.next()) ?: continue
                    val updated = devObj.optLong("updatedAt", 0L)
                    if (devObj.optBoolean("open", false) && (now - updated) <= 75_000L) {
                        anyOnline = true
                        if (devObj.optBoolean("typing", false) &&
                            (now - devObj.optLong("typingAt", 0L)) <= 7_000L
                        ) {
                            anyTyping = true
                        }
                    }
                }
            } else if (json.optBoolean("open", false) && (now - json.optLong("updatedAt", 0L)) <= 75_000L) {
                anyOnline = true
                if (json.optBoolean("typing", false) &&
                    (now - json.optLong("typingAt", 0L)) <= 7_000L
                ) {
                    anyTyping = true
                }
            }
            PartnerPresence(online = anyOnline, typing = anyTyping)
        }
    }

    suspend fun fetchPartnerPresence(partnerName: String): Result<Boolean> {
        return fetchPartnerPresenceState(partnerName).map { it.online }
    }

    suspend fun deletePath(path: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            executeWithTokenRetry(
                path = path,
                buildRequest = { url ->
                    Request.Builder()
                        .url(url)
                        .delete()
                        .build()
                },
                handleResponse = { response ->
                    if (!response.isSuccessful && response.code != 404) {
                        error("HTTP ${response.code}")
                    }
                }
            )
        }
    }

    suspend fun fetchCallSignal(): Result<CallSignal?> {
        return getJson("chats/call_session").map { json ->
            PlannerJsonCodec.callSignalFromJson(json)
        }
    }

    suspend fun saveCallSignal(signal: CallSignal): Result<Unit> {
        return putJson("chats/call_session", PlannerJsonCodec.callSignalToJson(signal))
    }

    suspend fun markCallDelivered(callId: String, deliveredAt: Long): Result<Unit> {
        if (callId.isBlank()) return Result.success(Unit)
        val latest = fetchCallSignal().getOrNull() ?: return Result.success(Unit)
        if (latest.callId != callId || latest.status != CallSignalStatus.RINGING || latest.deliveredAt > 0L) {
            return Result.success(Unit)
        }
        val patch = JSONObject().apply {
            put("deliveredAt", deliveredAt)
        }
        return patchJson("chats/call_session", patch)
    }

    suspend fun putCallMediaPacket(callId: String, streamKey: String, payload: JSONObject): Result<Unit> {
        return putJson("chats/call_media/$callId/$streamKey", payload)
    }

    suspend fun fetchCallMediaPacket(callId: String, streamKey: String): Result<JSONObject?> {
        return getJson("chats/call_media/$callId/$streamKey")
    }

    suspend fun clearCallMedia(callId: String): Result<Unit> {
        if (callId.isBlank()) return Result.success(Unit)
        return deletePath("chats/call_media/$callId")
    }

    suspend fun fetchAuthConfig(): Result<AuthConfig?> {
        return getJson("auth/credentials_config").map { json ->
            PlannerJsonCodec.authConfigFromJson(json)
        }
    }

    suspend fun saveAuthConfig(config: AuthConfig): Result<Unit> {
        return putJson("auth/credentials_config", PlannerJsonCodec.authConfigToJson(config))
    }

    suspend fun fetchDeviceSessions(userName: String): Result<Map<String, DeviceSessionSlot>> {
        val slug = AuthCredentials.slugOf(userName)
        return getJson("auth/active_sessions/$slug", forceNetwork = true).map { json ->
            if (json == null) return@map emptyMap()
            val out = mutableMapOf<String, DeviceSessionSlot>()
            val keys = json.keys()
            while (keys.hasNext()) {
                val rawKey = keys.next()
                val slotObj = json.optJSONObject(rawKey) ?: continue
                val normSlot = DeviceSessionGuard.normalizeSlot(rawKey)
                val deviceId = slotObj.optString("deviceId", "").trim()
                val updatedAt = slotObj.optLong("updatedAt", 0L)
                if (deviceId.isNotBlank()) {
                    out[normSlot] = DeviceSessionSlot(
                        method = normSlot,
                        deviceId = deviceId,
                        updatedAt = updatedAt
                    )
                }
            }
            out
        }
    }

    suspend fun registerDeviceSession(
        userName: String,
        method: String,
        deviceId: String
    ): Result<Unit> {
        val slug = AuthCredentials.slugOf(userName)
        val slot = DeviceSessionGuard.normalizeSlot(method)
        val payload = JSONObject().apply {
            put("method", slot)
            put("deviceId", deviceId)
            put("updatedAt", System.currentTimeMillis())
        }
        return putJson("auth/active_sessions/$slug/$slot", payload)
    }

    suspend fun releaseDeviceSession(
        userName: String,
        method: String,
        deviceId: String
    ): Result<Unit> {
        val slug = AuthCredentials.slugOf(userName)
        val slot = DeviceSessionGuard.normalizeSlot(method)
        val existing = fetchDeviceSessions(userName).getOrNull()?.get(slot)
        if (existing != null && existing.deviceId.isNotBlank() && existing.deviceId != deviceId) {
            return Result.success(Unit)
        }
        return deletePath("auth/active_sessions/$slug/$slot")
    }

    suspend fun patchChatMessageTicks(
        updatesByIndex: Map<Int, ChatMessage>,
        updatedAt: Long
    ): Result<Unit> {
        if (updatesByIndex.isEmpty()) return Result.success(Unit)
        val patch = JSONObject()
        updatesByIndex.forEach { (idx, msg) ->
            patch.put("messages/$idx/sentToServer", true)
            patch.put("messages/$idx/delivered", msg.delivered || msg.seen)
            if (msg.deliveredAt > 0L) {
                patch.put("messages/$idx/deliveredAt", msg.deliveredAt)
            }
            patch.put("messages/$idx/seen", msg.seen)
        }
        patch.put("updatedAt", updatedAt)
        return patchJson("chats/shared_dual_chat", patch)
    }

    suspend fun saveFullBackup(syncId: String, userName: String, bundle: FullBackupBundle): Result<Unit> {
        val slug = AuthCredentials.slugOf(userName)
        val json = PlannerJsonCodec.fullBackupToJson(bundle)
        val latestRes = putJson("backups/$syncId/$slug/latest", json)
        if (latestRes.isSuccess) {
            val dateIso = PlannerFormatting.todayIso(bundle.exportedAt.takeIf { it > 0L } ?: System.currentTimeMillis())
            putJson("backups/$syncId/$slug/history/$dateIso", json)
        }
        return latestRes
    }

    suspend fun fetchFullBackup(syncId: String, userName: String): Result<FullBackupBundle?> {
        val path = "backups/$syncId/${AuthCredentials.slugOf(userName)}/latest"
        return getJson(path).map { json ->
            PlannerJsonCodec.fullBackupFromJson(json, userName)
        }
    }

    suspend fun saveAdminSystemBackup(syncId: String, bundle: AdminSystemBackupBundle): Result<Unit> {
        val json = PlannerJsonCodec.adminSystemBackupToJson(bundle)
        val latestRes = putJson("backups/$syncId/admin_system/latest", json)
        if (latestRes.isSuccess) {
            val dateIso = PlannerFormatting.todayIso(bundle.exportedAt.takeIf { it > 0L } ?: System.currentTimeMillis())
            putJson("backups/$syncId/admin_system/history/$dateIso", json)
        }
        return latestRes
    }

    suspend fun fetchAdminSystemBackup(syncId: String): Result<AdminSystemBackupBundle?> {
        return getJson("backups/$syncId/admin_system/latest").map { json ->
            PlannerJsonCodec.adminSystemBackupFromJson(json)
        }
    }

    suspend fun fetchAppUpdateGate(): Result<AppUpdateGateConfig?> {
        return getJson("app_config/version_gate", forceNetwork = true).map { json ->
            PlannerJsonCodec.appUpdateGateFromJson(json)
        }
    }

    suspend fun fetchLatestGithubReleaseGate(): Result<AppUpdateGateConfig?> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("https://api.github.com/repos/99696ry-droid/Aksara/releases/latest")
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Cache-Control", "no-cache")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "AKSARA-Android")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (response.code == 404) return@use null
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val body = response.body?.string()?.trim().orEmpty()
                if (body.isEmpty()) return@use null
                val json = JSONObject(body)
                val tag = json.optString("tag_name", "").trim()
                if (tag.isBlank()) return@use null
                val htmlUrl = json.optString("html_url", "").trim()
                    .ifBlank { AppUpdateGateConfig.DEFAULT_RELEASE_URL }
                var apkDownloadUrl = ""
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "").lowercase()
                        val dl = asset.optString("browser_download_url", "").trim()
                        if (name.endsWith(".apk") && dl.startsWith("https://")) {
                            apkDownloadUrl = dl
                            break
                        }
                    }
                }
                val notes = json.optString("body", "").trim().take(280)
                AppUpdateGateConfig(
                    latestVersionName = tag,
                    downloadUrl = apkDownloadUrl.ifBlank { htmlUrl },
                    message = notes,
                    forceUpdate = true
                )
            }
        }
    }
}
