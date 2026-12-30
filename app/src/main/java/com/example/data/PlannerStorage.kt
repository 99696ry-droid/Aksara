package com.example.data

import android.content.Context
import java.util.UUID
import org.json.JSONObject

class PlannerStorage(context: Context) {
    private val prefs = context.getSharedPreferences("civil_je_planner_prefs", Context.MODE_PRIVATE)
    private val sessionPrefs = context.getSharedPreferences("dual_user_session_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_ACTIVE_SESSION = "dual_user_active_session_v1"
        private const val KEY_DEVICE_ID = "dual_user_device_id_v1"
        private const val KEY_CLOUD_SYNC_ID = "civilJeCloudSyncId"
        private const val KEY_CHAT_STATE = "dual_user_planner_chat_v5"
        private const val DEFAULT_CLOUD_SYNC_ID = "civil_je_default_user"
    }

    fun getOrCreateDeviceId(): String {
        val existing = sessionPrefs.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() }
        if (existing != null) return existing
        val created = "dev_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        sessionPrefs.edit().putString(KEY_DEVICE_ID, created).commit()
        return created
    }

    fun getActiveSessionUser(): String? {
        val saved = sessionPrefs.getString(KEY_ACTIVE_SESSION, null)
            ?: prefs.getString(KEY_ACTIVE_SESSION, null)?.also { legacyUser ->
                // Migrate legacy session into isolated sessionPrefs once
                sessionPrefs.edit().putString(KEY_ACTIVE_SESSION, legacyUser).commit()
            }
        return if (saved == AuthCredentials.USER_RAHUL || saved == AuthCredentials.USER_AKSHANSHI) {
            saved
        } else {
            null
        }
    }

    fun saveActiveSessionUser(userName: String?) {
        if (userName == null) {
            sessionPrefs.edit().remove(KEY_ACTIVE_SESSION).commit()
            prefs.edit().remove(KEY_ACTIVE_SESSION).commit()
        } else {
            sessionPrefs.edit().putString(KEY_ACTIVE_SESSION, userName).commit()
        }
    }

    fun getActiveSessionMethod(): String {
        return sessionPrefs.getString("dual_user_active_session_method_v1", "google") ?: "google"
    }

    fun saveActiveSessionMethod(method: String?) {
        if (method == null) {
            sessionPrefs.edit().remove("dual_user_active_session_method_v1").commit()
        } else {
            sessionPrefs.edit().putString("dual_user_active_session_method_v1", method).commit()
        }
    }

    fun loadLastCloudBackupAt(userName: String): Long {
        return prefs.getLong("last_cloud_backup_ms_${AuthCredentials.slugOf(userName)}", 0L)
    }

    fun saveLastCloudBackupAt(userName: String, millis: Long) {
        prefs.edit().putLong("last_cloud_backup_ms_${AuthCredentials.slugOf(userName)}", millis).apply()
    }

    fun saveLocalAutoBackupSnapshot(userName: String, bundle: FullBackupBundle) {
        val slug = AuthCredentials.slugOf(userName)
        val jsonStr = PlannerJsonCodec.fullBackupToJson(bundle).toString()
        prefs.edit()
            .putString("auto_backup_snapshot_v1_$slug", jsonStr)
            .putLong("auto_backup_snapshot_ts_v1_$slug", bundle.exportedAt)
            .commit()
    }

    fun loadLocalAutoBackupSnapshot(userName: String): FullBackupBundle? {
        val slug = AuthCredentials.slugOf(userName)
        val raw = prefs.getString("auto_backup_snapshot_v1_$slug", null) ?: return null
        return runCatching {
            PlannerJsonCodec.fullBackupFromJson(JSONObject(raw), userName)
        }.getOrNull()
    }

    fun isPendingCloudBackup(userName: String): Boolean {
        val slug = AuthCredentials.slugOf(userName)
        return prefs.getBoolean("pending_cloud_backup_v1_$slug", false)
    }

    fun setPendingCloudBackup(userName: String, pending: Boolean) {
        val slug = AuthCredentials.slugOf(userName)
        prefs.edit().putBoolean("pending_cloud_backup_v1_$slug", pending).commit()
    }

    fun isPendingPlannerPush(userName: String): Boolean {
        val slug = AuthCredentials.slugOf(userName)
        return prefs.getBoolean("pending_planner_push_v1_$slug", false)
    }

    fun setPendingPlannerPush(userName: String, pending: Boolean) {
        val slug = AuthCredentials.slugOf(userName)
        prefs.edit().putBoolean("pending_planner_push_v1_$slug", pending).commit()
    }

    fun isPendingAuthConfigPush(): Boolean {
        return prefs.getBoolean("pending_auth_config_push_v1", false)
    }

    fun setPendingAuthConfigPush(pending: Boolean) {
        prefs.edit().putBoolean("pending_auth_config_push_v1", pending).commit()
    }

    fun getCloudSyncId(): String = DEFAULT_CLOUD_SYNC_ID

    fun saveCloudSyncId(raw: String): String {
        prefs.edit().putString(KEY_CLOUD_SYNC_ID, DEFAULT_CLOUD_SYNC_ID).commit()
        return DEFAULT_CLOUD_SYNC_ID
    }

    private fun userStorageKey(userName: String): String {
        return "civilJePlannerV6_user_${AuthCredentials.slugOf(userName)}"
    }

    fun hasSavedUserPlanner(userName: String): Boolean {
        return prefs.contains(userStorageKey(userName))
    }

    fun loadUserPlanner(userName: String): PlannerAppData {
        val rawStr = prefs.getString(userStorageKey(userName), null) ?: return DefaultCivilData.createUserState(userName)
        return runCatching {
            PlannerJsonCodec.plannerFromJson(JSONObject(rawStr), userName)
        }.getOrElse {
            DefaultCivilData.createUserState(userName)
        }
    }

    fun saveUserPlanner(userName: String, data: PlannerAppData) {
        val json = PlannerJsonCodec.plannerToJson(data).toString()
        prefs.edit().putString(userStorageKey(userName), json).commit()
    }

    fun loadChatState(): ChatState {
        val rawStr = prefs.getString(KEY_CHAT_STATE, null) ?: return ChatState()
        return runCatching {
            PlannerJsonCodec.chatFromJson(JSONObject(rawStr))
        }.getOrElse {
            ChatState()
        }
    }

    fun saveChatState(state: ChatState) {
        val json = PlannerJsonCodec.chatToJson(state).toString()
        prefs.edit().putString(KEY_CHAT_STATE, json).commit()
    }

    fun loadPartnerPhoto(partnerName: String): String {
        val key = "partner_photo_${AuthCredentials.slugOf(partnerName)}"
        return prefs.getString(key, "") ?: ""
    }

    fun savePartnerPhoto(partnerName: String, photoDataUrl: String) {
        val key = "partner_photo_${AuthCredentials.slugOf(partnerName)}"
        prefs.edit().putString(key, photoDataUrl).apply()
    }

    fun loadAuthConfig(): AuthConfig {
        val rawStr = prefs.getString("dual_user_auth_config_v1", null) ?: return AuthConfig()
        return runCatching {
            PlannerJsonCodec.authConfigFromJson(JSONObject(rawStr)) ?: AuthConfig()
        }.getOrElse { AuthConfig() }
    }

    fun saveAuthConfig(config: AuthConfig) {
        val json = PlannerJsonCodec.authConfigToJson(config).toString()
        prefs.edit().putString("dual_user_auth_config_v1", json).commit()
    }

    fun loadLastActivityAt(): Long {
        return sessionPrefs.getLong("dual_user_last_activity_ms_v1", 0L)
    }

    fun saveLastActivityAt(millis: Long) {
        sessionPrefs.edit().putLong("dual_user_last_activity_ms_v1", millis).apply()
    }

    fun loadDarkMode(): Boolean {
        return sessionPrefs.getBoolean("aksara_dark_mode_v1", false)
    }

    fun saveDarkMode(enabled: Boolean) {
        sessionPrefs.edit().putBoolean("aksara_dark_mode_v1", enabled).apply()
    }

    fun saveRequiredUpdateGate(gate: AppUpdateGateConfig) {
        val json = PlannerJsonCodec.appUpdateGateToJson(gate).toString()
        sessionPrefs.edit().putString("aksara_required_update_gate_v1", json).commit()
    }

    fun loadRequiredUpdateGate(): AppUpdateGateConfig? {
        val raw = sessionPrefs.getString("aksara_required_update_gate_v1", null) ?: return null
        return runCatching {
            PlannerJsonCodec.appUpdateGateFromJson(JSONObject(raw))
        }.getOrNull()
    }

    fun clearRequiredUpdateGate() {
        sessionPrefs.edit().remove("aksara_required_update_gate_v1").commit()
    }

    fun loadNotifiedMessageIds(): Set<String> {
        val raw = sessionPrefs.getString("aksara_notified_msg_ids_v1", null).orEmpty()
        if (raw.isBlank()) return emptySet()
        return raw.split(",").filter { it.isNotBlank() }.toSet()
    }

    fun saveNotifiedMessageIds(ids: Set<String>) {
        val trimmed = if (ids.size > 250) ids.toList().takeLast(250) else ids.toList()
        sessionPrefs.edit().putString("aksara_notified_msg_ids_v1", trimmed.joinToString(",")).commit()
    }

    fun loadNotifiedCallIds(): Set<String> {
        val raw = sessionPrefs.getString("aksara_notified_call_ids_v1", null).orEmpty()
        if (raw.isBlank()) return emptySet()
        return raw.split(",").filter { it.isNotBlank() }.toSet()
    }

    fun saveNotifiedCallIds(ids: Set<String>) {
        val trimmed = if (ids.size > 50) ids.toList().takeLast(50) else ids.toList()
        sessionPrefs.edit().putString("aksara_notified_call_ids_v1", trimmed.joinToString(",")).commit()
    }

    fun clearNotifiedTracking() {
        sessionPrefs.edit()
            .remove("aksara_notified_msg_ids_v1")
            .remove("aksara_notified_call_ids_v1")
            .commit()
    }

    fun loadLastTargetNotifiedDate(userName: String): String {
        return sessionPrefs.getString("aksara_target_notified_${AuthCredentials.slugOf(userName)}", "") ?: ""
    }

    fun saveLastTargetNotifiedDate(userName: String, dateIso: String) {
        sessionPrefs.edit()
            .putString("aksara_target_notified_${AuthCredentials.slugOf(userName)}", dateIso)
            .apply()
    }

    fun loadLastMotivationNotifiedAt(): Long {
        return sessionPrefs.getLong("aksara_last_motivation_ms_v1", 0L)
    }

    fun saveLastMotivationNotifiedAt(millis: Long) {
        sessionPrefs.edit().putLong("aksara_last_motivation_ms_v1", millis).apply()
    }

    fun loadLastMotivationQuoteIndex(): Int {
        return sessionPrefs.getInt("aksara_last_motivation_idx_v1", 0)
    }

    fun saveLastMotivationQuoteIndex(index: Int) {
        sessionPrefs.edit().putInt("aksara_last_motivation_idx_v1", index).apply()
    }

    fun cleanupLegacyUnusedPrefs() {
        if (sessionPrefs.getBoolean("aksara_storage_cleanup_v102", false)) return
        val editor = prefs.edit()
        val obsoletePrefixes = listOf(
            "civilJePlannerV1_", "civilJePlannerV2_", "civilJePlannerV3_",
            "civilJePlannerV4_", "civilJePlannerV5_", "dual_user_planner_chat_v1",
            "dual_user_planner_chat_v2", "dual_user_planner_chat_v3", "dual_user_planner_chat_v4",
            "legacy_web_", "temp_upload_", "pdf_cache_", "screenshot_cache_"
        )
        prefs.all.keys.forEach { key ->
            if (obsoletePrefixes.any { prefix -> key.startsWith(prefix) }) {
                editor.remove(key)
            }
        }
        editor.apply()
        sessionPrefs.edit().putBoolean("aksara_storage_cleanup_v102", true).apply()
    }
}
