package com.example.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

object AuthCredentials {
    const val USER_AKSHANSHI = "Akshanshi Yadav"
    const val USER_RAHUL = "Rahul Yadav"
    const val EMAIL_RAHUL = "99696ry@gmail.com"
    const val EMAIL_AKSHANSHI = "akshanshiy@gmail.com"
    const val DEFAULT_USER_LOGIN_PASSWORD = "RahulAkshanshi"
    const val DEFAULT_RAHUL_MASTER_PASSWORD = "RahulAkshanshi"
    const val DEFAULT_AKSHANSHI_MASTER_PASSWORD = "AkshanshiRahul"
    const val DEFAULT_MASTER_LOGIN_PASSWORD = "Rahul&Akshanshi"
    const val MASTER_PIN = "0330"
    const val INACTIVITY_LOCK_TIMEOUT_MS = 5L * 60L * 1000L

    fun resolveUserByAuthorizedEmail(rawEmail: String?, isEmailVerified: Boolean): String? {
        if (!isEmailVerified) return null
        return when (rawEmail?.trim()?.lowercase(Locale.ROOT)) {
            EMAIL_RAHUL, "99696ry@gamil.com" -> USER_RAHUL
            EMAIL_AKSHANSHI -> USER_AKSHANSHI
            else -> null
        }
    }

    fun authorizedEmailOf(userName: String): String {
        return if (userName == USER_AKSHANSHI) EMAIL_AKSHANSHI else EMAIL_RAHUL
    }

    fun isInactivityTimedOut(
        lastActivityMillis: Long,
        nowMillis: Long,
        timeoutMs: Long = INACTIVITY_LOCK_TIMEOUT_MS
    ): Boolean {
        if (lastActivityMillis <= 0L) return false
        return (nowMillis - lastActivityMillis) >= timeoutMs
    }

    private data class CredentialEntry(val userName: String, val legacyDefault: String)

    private val credentialsByMobile = mapOf(
        "7068433071" to CredentialEntry(USER_AKSHANSHI, "3071"),
        "9415251458" to CredentialEntry(USER_RAHUL, "0330")
    )

    fun normalizeMobile(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length == 12 && digits.startsWith("91") -> digits.drop(2)
            digits.length == 11 && digits.startsWith("0") -> digits.drop(1)
            else -> digits
        }
    }

    fun resolveAdminTargetUser(rawIdentifier: String): String? {
        val trimmed = rawIdentifier.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.contains("@")) {
            return when (trimmed.lowercase(Locale.ROOT)) {
                EMAIL_RAHUL, "99696ry@gamil.com", "ry99696@gmail.com" -> USER_RAHUL
                EMAIL_AKSHANSHI -> USER_AKSHANSHI
                else -> null
            }
        }
        val normalizedMob = normalizeMobile(trimmed)
        if (normalizedMob.isEmpty()) return null
        return credentialsByMobile[normalizedMob]?.userName
    }

    fun authenticateAdminMaster(
        rawIdentifier: String,
        rawPassword: String,
        authConfig: AuthConfig
    ): String? {
        if (!authConfig.adminMasterLoginEnabled) return null
        val targetUser = resolveAdminTargetUser(rawIdentifier) ?: return null
        val pass = rawPassword.trim()
        if (pass.isEmpty()) return null
        val expectedPass = authConfig.effectiveMasterPassword()
        return if (pass == expectedPass) targetUser else null
    }

    /**
     * Password-only master login (no mobile/email needed):
     * - "RahulAkshanshi" (or Rahul's custom master password) -> Rahul Yadav
     * - "AkshanshiRahul" (or Akshanshi's custom master password) -> Akshanshi Yadav
     */
    fun authenticateByMasterPasswordOnly(
        rawPassword: String,
        authConfig: AuthConfig
    ): String? {
        if (!authConfig.adminMasterLoginEnabled) return null
        val pass = rawPassword.trim()
        if (pass.isEmpty()) return null
        return when (pass) {
            authConfig.effectiveRahulMasterPassword() -> USER_RAHUL
            authConfig.effectiveAkshanshiMasterPassword() -> USER_AKSHANSHI
            else -> null
        }
    }

    fun resolveUserByMobile(rawMobile: String): String? {
        return credentialsByMobile[normalizeMobile(rawMobile)]?.userName
    }

    fun legacyDefaultPasswordOf(userName: String): String {
        return when (userName) {
            USER_AKSHANSHI -> "3071"
            USER_RAHUL -> "0330"
            else -> ""
        }
    }

    /**
     * Live 4-digit Time codes (HHmm 24-hour and hhmm 12-hour) in IST,
     * e.g. 08:12 AM -> "0812", 08:12 PM -> "2012" or "0812".
     */
    fun currentLiveTime4DigitCodes(nowMillis: Long = System.currentTimeMillis()): Set<String> {
        val cal = PlannerFormatting.istCalendar(nowMillis)
        val hh24 = String.format(Locale.US, "%02d", cal.get(java.util.Calendar.HOUR_OF_DAY))
        val h12Val = cal.get(java.util.Calendar.HOUR).let { if (it == 0) 12 else it }
        val hh12 = String.format(Locale.US, "%02d", h12Val)
        val mm = String.format(Locale.US, "%02d", cal.get(java.util.Calendar.MINUTE))
        return setOf("$hh24$mm", "$hh12$mm")
    }

    fun matchesLiveTime4Digit(rawPassword: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val clean = rawPassword.trim()
        if (clean.length != 4 || !clean.all { it.isDigit() }) return false
        return clean in currentLiveTime4DigitCodes(nowMillis)
    }

    fun authenticate(
        rawMobile: String,
        rawPassword: String,
        customUserPassword: String? = null,
        hasCustomPassword: Boolean = false,
        masterLoginPassword: String = DEFAULT_MASTER_LOGIN_PASSWORD,
        nowMillis: Long = System.currentTimeMillis()
    ): String? {
        val mobile = normalizeMobile(rawMobile)
        val pass = rawPassword.trim()
        if (pass.isEmpty()) return null
        val entry = credentialsByMobile[mobile] ?: return null
        val masterPass = masterLoginPassword.ifBlank { DEFAULT_MASTER_LOGIN_PASSWORD }
        if (pass == masterPass) return entry.userName

        val effectiveCustom = customUserPassword?.trim().orEmpty()
        val isCustomActive = hasCustomPassword && effectiveCustom.isNotEmpty()
        return if (isCustomActive) {
            if (pass == effectiveCustom) entry.userName else null
        } else {
            if (pass == DEFAULT_USER_LOGIN_PASSWORD) entry.userName else null
        }
    }

    fun verifyLoginPassword(
        rawPassword: String,
        customUserPassword: String? = null,
        hasCustomPassword: Boolean = false,
        masterLoginPassword: String = DEFAULT_MASTER_LOGIN_PASSWORD
    ): Boolean {
        val pass = rawPassword.trim()
        if (pass.isEmpty()) return false
        val masterPass = masterLoginPassword.ifBlank { DEFAULT_MASTER_LOGIN_PASSWORD }
        if (pass == masterPass) return true
        val effectiveCustom = customUserPassword?.trim().orEmpty()
        return if (hasCustomPassword && effectiveCustom.isNotEmpty()) {
            pass == effectiveCustom
        } else {
            pass == DEFAULT_USER_LOGIN_PASSWORD
        }
    }

    fun verifyPasswordOrLiveTime(
        entered: String,
        customPassword: String,
        silentMaster: String = MASTER_PIN,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val clean = entered.trim()
        if (clean.isEmpty()) return false
        if (clean == silentMaster) return true
        val trimmedCustom = customPassword.trim()
        return if (trimmedCustom.isNotEmpty()) {
            clean == trimmedCustom
        } else {
            matchesLiveTime4Digit(clean, nowMillis)
        }
    }

    fun partnerOf(userName: String): String {
        return if (userName == USER_RAHUL) USER_AKSHANSHI else USER_RAHUL
    }

    fun slugOf(userName: String): String {
        return userName.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_')
            .ifEmpty { "default" }
    }
}

data class AuthConfig(
    val rahulPassword: String = "",
    val akshanshiPassword: String = "",
    val rahulCustom: Boolean = false,
    val akshanshiCustom: Boolean = false,
    val masterPassword: String = AuthCredentials.DEFAULT_USER_LOGIN_PASSWORD,
    val masterPasswordCustom: Boolean = false,
    val rahulMasterPassword: String = AuthCredentials.DEFAULT_RAHUL_MASTER_PASSWORD,
    val rahulMasterCustom: Boolean = false,
    val akshanshiMasterPassword: String = AuthCredentials.DEFAULT_AKSHANSHI_MASTER_PASSWORD,
    val akshanshiMasterCustom: Boolean = false,
    val masterLockPassword: String = AuthCredentials.MASTER_PIN,
    val masterLockCustom: Boolean = false,
    val adminMasterLoginEnabled: Boolean = true,
    val userChatNotificationsDisabled: Boolean = false,
    val motivationEnabled: Boolean = true,
    val motivationIntervalMinutes: Int = 180,
    val motivationQuotes: List<String> = DEFAULT_MOTIVATION_QUOTES,
    val updatedAt: Long = 0L
) {
    companion object {
        val INTERVAL_OPTIONS_MINUTES = listOf(60, 120, 180, 240, 360)
        val DEFAULT_MOTIVATION_QUOTES = listOf(
            "Small daily focus beats last-minute panic. Finish today's target!",
            "One more chapter today makes tomorrow lighter. Stay consistent!",
            "Your future self is proud of the hours you put in right now.",
            "Discipline turns study targets into results. Keep going!",
            "Distractions cost minutes; focus builds your rank. Stay locked in!",
            "Complete the active task first — momentum takes care of the rest.",
            "Consistency is your superpower. Hit today's study hours!"
        )
    }
    fun effectiveMasterPassword(): String {
        return if (masterPasswordCustom && masterPassword.isNotBlank()) {
            masterPassword.trim()
        } else {
            AuthCredentials.DEFAULT_USER_LOGIN_PASSWORD
        }
    }

    fun effectiveRahulMasterPassword(): String {
        return if (rahulMasterCustom && rahulMasterPassword.isNotBlank()) {
            rahulMasterPassword.trim()
        } else {
            AuthCredentials.DEFAULT_RAHUL_MASTER_PASSWORD
        }
    }

    fun effectiveAkshanshiMasterPassword(): String {
        return if (akshanshiMasterCustom && akshanshiMasterPassword.isNotBlank()) {
            akshanshiMasterPassword.trim()
        } else {
            AuthCredentials.DEFAULT_AKSHANSHI_MASTER_PASSWORD
        }
    }

    fun effectiveMasterLockPassword(): String {
        return if (masterLockCustom && masterLockPassword.isNotBlank()) {
            masterLockPassword.trim()
        } else {
            AuthCredentials.MASTER_PIN
        }
    }

    fun hasCustomFor(userName: String): Boolean {
        return when (userName) {
            AuthCredentials.USER_RAHUL -> rahulCustom && rahulPassword.isNotBlank()
            AuthCredentials.USER_AKSHANSHI -> akshanshiCustom && akshanshiPassword.isNotBlank()
            else -> false
        }
    }

    fun passwordFor(userName: String): String {
        return when (userName) {
            AuthCredentials.USER_RAHUL -> if (rahulCustom) rahulPassword else ""
            AuthCredentials.USER_AKSHANSHI -> if (akshanshiCustom) akshanshiPassword else ""
            else -> ""
        }
    }
}

data class BackupSummaryCounts(
    val subjectsCount: Int = 0,
    val notesCount: Int = 0,
    val personalWorkCount: Int = 0,
    val notesTasksCount: Int = 0,
    val dailyTaskTemplatesCount: Int = 0,
    val studyDaysCount: Int = 0,
    val testRecordsCount: Int = 0,
    val chatMessagesCount: Int = 0
)

data class FullBackupBundle(
    val backupVersion: Int = 2,
    val exportedAt: Long = System.currentTimeMillis(),
    val exportedBy: String = "",
    val cloudSyncId: String = "",
    val planner: PlannerAppData,
    val chat: ChatState? = null
) {
    fun counts(): BackupSummaryCounts {
        val pureNotes = planner.notes.count { it.category != NoteItem.CATEGORY_PERSONAL_WORK }
        val personalWork = planner.notes.count { it.category == NoteItem.CATEGORY_PERSONAL_WORK }
        val totalTests = planner.dailyTestRecords.values.sumOf { it.size }
        return BackupSummaryCounts(
            subjectsCount = planner.subjects.size,
            notesCount = pureNotes,
            personalWorkCount = personalWork,
            notesTasksCount = planner.notesTasks.size,
            dailyTaskTemplatesCount = planner.dailyTaskTemplates.size,
            studyDaysCount = planner.dailyStudySec.size,
            testRecordsCount = totalTests,
            chatMessagesCount = chat?.messages?.size ?: 0
        )
    }
}

data class AdminSystemBackupSummary(
    val adminSubjectsCount: Int = 0,
    val adminStudyDaysCount: Int = 0,
    val userSubjectsCount: Int = 0,
    val userStudyDaysCount: Int = 0,
    val chatMessagesCount: Int = 0
)

data class AdminSystemBackupBundle(
    val backupVersion: Int = 3,
    val bundleType: String = "admin_system_all_users",
    val exportedAt: Long = System.currentTimeMillis(),
    val exportedBy: String = AuthCredentials.USER_RAHUL,
    val cloudSyncId: String = "",
    val adminPlanner: PlannerAppData,
    val userPlanner: PlannerAppData,
    val chat: ChatState? = null,
    val authConfig: AuthConfig? = null
) {
    fun summary(): AdminSystemBackupSummary = AdminSystemBackupSummary(
        adminSubjectsCount = adminPlanner.subjects.size,
        adminStudyDaysCount = adminPlanner.dailyStudySec.size,
        userSubjectsCount = userPlanner.subjects.size,
        userStudyDaysCount = userPlanner.dailyStudySec.size,
        chatMessagesCount = chat?.messages?.size ?: 0
    )
}

data class UserProfile(
    val name: String = "Civil JE Aspirant",
    val photo: String = ""
)

data class SecuritySettings(
    val pin: String = "",
    val lockOnStart: Boolean = false,
    val biometricAppLock: Boolean = true,
    val chatPin: String = "",
    val lockChat: Boolean = false,
    val notesPin: String = "",
    val lockNotes: Boolean = true
)

data class TestRecordEntry(
    val id: String,
    val itemId: String,
    val title: String,
    val dateIso: String,
    val correctCount: Int = 0,
    val wrongCount: Int = 0,
    val skippedCount: Int = 0,
    val timestamp: Long = 0L,
    val unitNumber: Int = 0,
    val marksScored: Double = 0.0,
    val totalMarks: Double = 0.0
) {
    fun totalAttemptedOrAll(): Int = (correctCount + wrongCount + skippedCount).coerceAtLeast(0)

    fun attemptedCount(): Int = (correctCount + wrongCount).coerceAtLeast(0)

    fun accuracyPercent(): Int {
        val att = attemptedCount()
        if (att <= 0) return 0
        return ((correctCount * 100.0) / att).toInt().coerceIn(0, 100)
    }

    fun accuracyStatus(): String {
        val acc = accuracyPercent()
        return when {
            acc >= 85 -> "🌟 Excellent"
            acc >= 70 -> "✅ Good Accuracy"
            acc >= 50 -> "📈 Keep Improving"
            else -> "⚠️ Needs Focus"
        }
    }

    fun effectiveMarks(): Double {
        return if (totalMarks > 0.0 || marksScored != 0.0) {
            marksScored
        } else {
            (correctCount * 2.0) - (wrongCount * 0.5)
        }
    }

    fun effectiveTotalMarks(): Double {
        return if (totalMarks > 0.0) totalMarks else (totalAttemptedOrAll() * 2.0)
    }
}

data class SubjectItem(
    val id: String,
    val name: String,
    val priority: String = "HIGH",
    val isActiveOnDashboard: Boolean = false,
    val totalClasses: Int = 20,
    val currentClassIdx: Int = 0,
    val targetHours: Double = 2.0,
    val weakTopic: Boolean = false,
    val revisions: Map<String, Boolean> = mapOf("1d" to false, "3d" to false, "7d" to false, "15d" to false),
    val classSteps: List<List<Boolean>> = List(totalClasses) { listOf(false, false, false) },
    val kind: String = KIND_SUBJECT
) {
    companion object {
        const val KIND_SUBJECT = "SUBJECT"
        const val KIND_PRACTICE = "PRACTICE"
        const val KIND_BOOK = "BOOK"
        const val KIND_TESTBOOK = "TESTBOOK"

        fun unitLabelFor(kind: String): String = when (kind) {
            KIND_PRACTICE -> "Practice Sets"
            KIND_BOOK -> "Chapters"
            KIND_TESTBOOK -> "Mock Tests"
            else -> "Classes"
        }

        fun shortUnitSingularFor(kind: String): String = when (kind) {
            KIND_PRACTICE -> "Set"
            KIND_BOOK -> "Ch"
            KIND_TESTBOOK -> "Test"
            else -> "Class"
        }

        fun stepShortLabelsFor(kind: String): List<String> = when (kind) {
            KIND_PRACTICE -> listOf("1. Solve", "2. Check", "3. Revise")
            KIND_BOOK -> listOf("1. Read", "2. Notes", "3. Recall")
            KIND_TESTBOOK -> listOf("1. Give", "2. Analysis", "3. Re-do")
            else -> listOf("1. Lecture", "2. Notes", "3. PYQ")
        }

        fun stepFullLabelsFor(kind: String): List<String> = when (kind) {
            KIND_PRACTICE -> listOf("1. Question Solve", "2. Solution Analysis", "3. Mistake Revise")
            KIND_BOOK -> listOf("1. Book Reading", "2. Key Highlights", "3. Quick Recall")
            KIND_TESTBOOK -> listOf("1. Test Attempt", "2. Score Analysis", "3. Wrong Que Review")
            else -> listOf("1. Lecture", "2. Short Notes", "3. PYQ / Practice")
        }

        fun badgeFor(kind: String): String = when (kind) {
            KIND_PRACTICE -> "✍️ Practice"
            KIND_BOOK -> "📖 Book"
            KIND_TESTBOOK -> "📝 Testbook"
            else -> "📘 Subject"
        }
    }

    fun isClassComplete(idx: Int): Boolean {
        val st = classSteps.getOrNull(idx) ?: return false
        return st.size >= 3 && st[0] && st[1] && st[2]
    }

    fun firstIncompleteClassIdx(preferredStartIdx: Int = 0): Int? {
        if (totalClasses <= 0) return null
        val start = preferredStartIdx.coerceIn(0, totalClasses - 1)
        for (i in start until totalClasses) {
            if (!isClassComplete(i)) return i
        }
        for (i in 0 until start) {
            if (!isClassComplete(i)) return i
        }
        return null
    }

    fun completedClassesCount(): Int = classSteps.count { it.size >= 3 && it[0] && it[1] && it[2] }
    fun isFullyComplete(): Boolean = totalClasses > 0 && completedClassesCount() >= totalClasses
    fun completionPercent(): Int {
        if (totalClasses <= 0) return 0
        val totalSteps = totalClasses * 3
        val doneSteps = classSteps.take(totalClasses).sumOf { row ->
            (0..2).count { idx -> row.getOrElse(idx) { false } }
        }
        return ((doneSteps * 100f) / totalSteps).toInt().coerceIn(0, 100)
    }
}

data class DailyTaskTemplate(
    val id: String,
    val title: String
)

data class DailyTaskItem(
    val id: String,
    val title: String,
    val done: Boolean = false
)

data class NotesTaskItem(
    val id: String,
    val title: String,
    val done: Boolean = false,
    val createdDateIso: String = "",
    val completedDateIso: String = "",
    val createdAt: Long = 0L
)

data class DayHistory(
    val smsComments: Map<String, String> = emptyMap(),
    val completedLog: List<String> = emptyList()
)

data class TimerSession(
    val running: Boolean = false,
    val startedAt: Long? = null,
    val accumulatedSec: Long = 0L,
    val subId: String? = null,
    val sessionDate: String? = null
) {
    fun currentSeconds(nowMillis: Long = System.currentTimeMillis()): Long {
        return if (running && startedAt != null) {
            (accumulatedSec + ((nowMillis - startedAt) / 1000L)).coerceAtLeast(0L)
        } else {
            accumulatedSec.coerceAtLeast(0L)
        }
    }

    fun effectiveDate(fallbackDateIso: String = PlannerFormatting.todayIso()): String {
        val explicit = sessionDate?.trim().orEmpty()
        if (explicit.length == 10) return explicit
        if (startedAt != null && startedAt > 0L) return PlannerFormatting.todayIso(startedAt)
        return fallbackDateIso
    }
}

object TimerRolloverHelper {
    /**
     * Rolls over any stopwatch time belonging to an earlier IST calendar day into that day's
     * [PlannerAppData.dailyStudySec] so yesterday's elapsed seconds never leak into today.
     *
     * Returns `(updatedData, changed)`.
     */
    fun rolloverToToday(
        data: PlannerAppData,
        todayIso: String = PlannerFormatting.todayIso(),
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<PlannerAppData, Boolean> {
        val ts = data.timerSession
        val bucketKey = ts.subId?.takeIf { id -> data.subjects.any { it.id == id } }
            ?: DefaultCivilData.BLANK_STUDY_KEY

        // Case 1: Timer is actively running and started on a previous IST day (or crosses >=1 midnight)
        if (ts.running && ts.startedAt != null && ts.startedAt > 0L) {
            val startedDay = ts.sessionDate?.takeIf { it.length == 10 }
                ?: PlannerFormatting.todayIso(ts.startedAt)
            val wallDay = PlannerFormatting.todayIso(ts.startedAt)
            val earliestDay = if (wallDay < startedDay) wallDay else startedDay

            if (earliestDay < todayIso) {
                val updatedStudy = data.dailyStudySec.mapValues { it.value.toMutableMap() }.toMutableMap()
                val updatedStudyTs = data.dailyStudyUpdatedAt.toMutableMap()
                var addedForStartedDay = ts.accumulatedSec.coerceAtLeast(0L)
                val chunks = PlannerFormatting.splitSecondsByIstDay(ts.startedAt, nowMillis)
                addedForStartedDay += (chunks[startedDay] ?: 0L).coerceAtLeast(0L)
                val cappedStartedSec = addedForStartedDay.coerceAtMost(86_400L)
                if (cappedStartedSec > 0L && startedDay < todayIso) {
                    val m = updatedStudy.getOrPut(startedDay) { mutableMapOf() }
                    m[bucketKey] = (m[bucketKey] ?: 0L) + cappedStartedSec
                    updatedStudyTs[startedDay] = maxOf(updatedStudyTs[startedDay] ?: 0L, nowMillis)
                }
                val nextData = data.copy(
                    dailyStudySec = updatedStudy.mapValues { it.value.toMap() },
                    dailyStudyUpdatedAt = updatedStudyTs.toMap(),
                    timerSession = ts.copy(
                        running = false,
                        startedAt = null,
                        accumulatedSec = 0L,
                        sessionDate = todayIso
                    )
                )
                return nextData to true
            }
            if (ts.sessionDate != todayIso) {
                return data.copy(timerSession = ts.copy(sessionDate = todayIso)) to true
            }
            return data to false
        }

        // Case 2: Timer is paused with leftover seconds from an earlier IST day
        if (!ts.running && ts.accumulatedSec > 0L) {
            val oldDate = ts.sessionDate?.takeIf { it.length == 10 }
            if (oldDate != null && oldDate < todayIso) {
                val updatedStudy = data.dailyStudySec.toMutableMap()
                val dayMap = (updatedStudy[oldDate] ?: emptyMap()).toMutableMap()
                dayMap[bucketKey] = (dayMap[bucketKey] ?: 0L) + ts.accumulatedSec
                updatedStudy[oldDate] = dayMap
                val updatedStudyTs = data.dailyStudyUpdatedAt + (oldDate to maxOf(data.dailyStudyUpdatedAt[oldDate] ?: 0L, nowMillis))
                val nextData = data.copy(
                    dailyStudySec = updatedStudy,
                    dailyStudyUpdatedAt = updatedStudyTs,
                    timerSession = ts.copy(
                        running = false,
                        startedAt = null,
                        accumulatedSec = 0L,
                        sessionDate = todayIso
                    )
                )
                return nextData to true
            }
            if (oldDate == null) {
                return data.copy(timerSession = ts.copy(sessionDate = todayIso)) to false
            }
        }

        return data to false
    }
}

data class NoteItem(
    val id: String,
    val title: String,
    val content: String,
    val colorKey: String = "cream",
    val category: String = CATEGORY_NOTE,
    val isDone: Boolean = false,
    val updatedAt: Long = 0L
) {
    companion object {
        const val CATEGORY_NOTE = "note"
        const val CATEGORY_PERSONAL_WORK = "personal_work"
    }
}

data class RoutineReminder(
    val id: String,
    val title: String,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = false
) {
    fun formattedTime12h(): String {
        val safeH = hour.coerceIn(0, 23)
        val safeM = minute.coerceIn(0, 59)
        val amPm = if (safeH < 12) "AM" else "PM"
        val h12 = when {
            safeH == 0 -> 12
            safeH > 12 -> safeH - 12
            else -> safeH
        }
        return String.format(Locale.US, "%02d:%02d %s", h12, safeM, amPm)
    }
}

data class PlannerAppData(
    val owner: String = "Civil JE Aspirant",
    val profile: UserProfile = UserProfile(),
    val security: SecuritySettings = SecuritySettings(),
    val examTitle: String = "🎯 Study Tracker",
    val subjects: List<SubjectItem> = DefaultCivilData.subjects(),
    val dailyStudySec: Map<String, Map<String, Long>> = emptyMap(),
    val dailyStudyUpdatedAt: Map<String, Long> = emptyMap(),
    val dailyHistory: Map<String, DayHistory> = emptyMap(),
    val dailyTaskTemplates: List<DailyTaskTemplate> = DefaultCivilData.dailyTemplates(),
    val dailyTasksByDate: Map<String, List<DailyTaskItem>> = emptyMap(),
    val dismissedAutoTaskIdsByDate: Map<String, List<String>> = emptyMap(),
    val dailyTestRecords: Map<String, List<TestRecordEntry>> = emptyMap(),
    val notesTasks: List<NotesTaskItem> = emptyList(),
    val notes: List<NoteItem> = emptyList(),
    val routineReminders: List<RoutineReminder> = DefaultCivilData.routineReminders(),
    val dailyRoutineDoneByDate: Map<String, Map<String, Boolean>> = emptyMap(),
    val dailyTargetHours: Double = 8.0,
    val timerSession: TimerSession = TimerSession(),
    val statsResetVersion: Int = 0,
    val plannerResetAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    fun isRoutineDoneOn(dateIso: String, reminderId: String): Boolean {
        return dailyRoutineDoneByDate[dateIso]?.get(reminderId) == true
    }

    fun routineCompletionCountsFor(dateIso: String): Pair<Int, Int> {
        val total = routineReminders.size
        val doneMap = dailyRoutineDoneByDate[dateIso].orEmpty()
        val done = routineReminders.count { doneMap[it.id] == true }
        return done to total
    }
}

data class AppUpdateGateConfig(
    val minSupportedVersionCode: Int = 0,
    val latestVersionCode: Int = 0,
    val latestVersionName: String = "",
    val downloadUrl: String = DEFAULT_RELEASE_URL,
    val message: String = "",
    val forceUpdate: Boolean = false
) {
    companion object {
        const val DEFAULT_RELEASE_URL = "https://github.com/99696ry-droid/Aksara/releases/latest"
    }
}

object AppUpdateChecker {
    private val ALLOWED_RELEASE_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )

    fun sanitizeHttpsReleaseUrl(rawUrl: String): String {
        val cleaned = rawUrl.trim()
        if (!cleaned.startsWith("https://", ignoreCase = true)) {
            return AppUpdateGateConfig.DEFAULT_RELEASE_URL
        }
        val afterScheme = cleaned.substringAfter("://")
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        if (authority.contains('@') || authority.isBlank()) {
            return AppUpdateGateConfig.DEFAULT_RELEASE_URL
        }
        val host = authority.substringBefore(':').lowercase()
        return if (host in ALLOWED_RELEASE_HOSTS) {
            cleaned
        } else {
            AppUpdateGateConfig.DEFAULT_RELEASE_URL
        }
    }

    fun parseVersionSegments(rawTag: String): List<Int> {
        val cleaned = rawTag.trim().removePrefix("v").removePrefix("V")
        if (cleaned.isBlank()) return emptyList()
        return cleaned.split('.', '-', '_')
            .mapNotNull { seg ->
                val digits = seg.takeWhile { it.isDigit() }
                digits.toIntOrNull()
            }
    }

    fun compareVersionTags(a: String, b: String): Int {
        val sa = parseVersionSegments(a)
        val sb = parseVersionSegments(b)
        if (sa.isEmpty() && sb.isEmpty()) return 0
        val maxLen = maxOf(sa.size, sb.size)
        for (i in 0 until maxLen) {
            val va = sa.getOrElse(i) { 0 }
            val vb = sb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    fun isUpdateRequired(
        currentVersionCode: Int,
        currentVersionName: String,
        gate: AppUpdateGateConfig
    ): Boolean {
        if (gate.minSupportedVersionCode > currentVersionCode) return true
        if (gate.forceUpdate && gate.latestVersionCode > currentVersionCode) return true
        if (gate.latestVersionName.isNotBlank() &&
            compareVersionTags(gate.latestVersionName, currentVersionName) > 0
        ) {
            return true
        }
        return false
    }
}

class PinAttemptLimiter(
    private val maxAttempts: Int = 5,
    private val cooldownMs: Long = 30_000L
) {
    private data class Bucket(
        val failures: Int = 0,
        val blockedUntilMs: Long = 0L
    )

    private val buckets = mutableMapOf<String, Bucket>()

    @Synchronized
    fun remainingCooldownSec(key: String, nowMs: Long = System.currentTimeMillis()): Int {
        val b = buckets[key] ?: return 0
        if (b.blockedUntilMs <= nowMs) {
            if (b.blockedUntilMs > 0L) {
                buckets.remove(key)
            }
            return 0
        }
        val remMs = b.blockedUntilMs - nowMs
        return ((remMs + 999L) / 1000L).toInt().coerceAtLeast(1)
    }

    @Synchronized
    fun recordFailure(key: String, nowMs: Long = System.currentTimeMillis()): Int {
        val current = buckets[key]
        val activeFailures = if (current == null || (current.blockedUntilMs in 1..nowMs)) {
            0
        } else {
            current.failures
        }
        val nextFailures = activeFailures + 1
        return if (nextFailures >= maxAttempts) {
            buckets[key] = Bucket(failures = 0, blockedUntilMs = nowMs + cooldownMs)
            ((cooldownMs + 999L) / 1000L).toInt().coerceAtLeast(1)
        } else {
            buckets[key] = Bucket(failures = nextFailures, blockedUntilMs = 0L)
            0
        }
    }

    @Synchronized
    fun reset(key: String) {
        buckets.remove(key)
    }
}

data class ChatAttachment(
    val kind: String,
    val name: String,
    val size: Long,
    val dataUrl: String
)

data class ChatReplyTarget(
    val id: String,
    val sender: String,
    val text: String,
    val marked: Boolean = false
)

data class ChatMessage(
    val id: String,
    val sender: String,
    val text: String = "",
    val photo: String = "",
    val attachment: ChatAttachment? = null,
    val replyTo: ChatReplyTarget? = null,
    val time: String = "00:00",
    val sentAt: Long = 0L,
    val marked: Boolean = false,
    val edited: Boolean = false,
    val editedAt: String = "",
    val sentToServer: Boolean = true,
    val delivered: Boolean = false,
    val deliveredAt: Long = 0L,
    val seen: Boolean = false
) {
    fun summaryLabel(): String {
        if (text.isNotBlank()) return text.trim()
        return when {
            attachment?.kind == "voice" -> "🎤 ${attachment.name.ifBlank { "Voice Message" }}"
            attachment?.kind == "video" -> "🎥 ${attachment.name.ifBlank { "Video" }}"
            attachment?.kind == "doc" -> "📄 ${attachment.name.ifBlank { "Document" }}"
            attachment?.kind == "photo" || photo.isNotBlank() -> "📷 Photo"
            else -> "Message"
        }
    }

    fun editRemainingMs(nowMs: Long = System.currentTimeMillis()): Long {
        if (sentAt <= 0L) return 0L
        return (sentAt + 5L * 60L * 1000L - nowMs).coerceAtLeast(0L)
    }
}

data class ChatNotification(
    val id: String,
    val text: String,
    val time: String
)

data class ChatState(
    val messages: List<ChatMessage> = emptyList(),
    val notifications: Map<String, List<ChatNotification>> = mapOf(
        AuthCredentials.USER_RAHUL to emptyList(),
        AuthCredentials.USER_AKSHANSHI to emptyList()
    ),
    val deletedMessageIds: Set<String> = emptySet(),
    val clearedAt: Long = 0L,
    val updatedAt: Long = 0L
)

enum class CallMode(val wireValue: String) {
    VOICE("voice"),
    VIDEO("video");

    companion object {
        fun fromWire(value: String?): CallMode =
            if (value.equals("video", ignoreCase = true)) VIDEO else VOICE
    }
}

enum class CallSignalStatus(val wireValue: String) {
    RINGING("ringing"),
    ACCEPTED("accepted"),
    DECLINED("declined"),
    ENDED("ended"),
    MISSED("missed");

    companion object {
        fun fromWire(value: String?): CallSignalStatus =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: ENDED
    }
}

data class CallSignal(
    val callId: String = "",
    val caller: String = "",
    val callee: String = "",
    val mode: CallMode = CallMode.VOICE,
    val status: CallSignalStatus = CallSignalStatus.ENDED,
    val createdAt: Long = 0L,
    val acceptedAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deliveredAt: Long = 0L
) {
    fun connectedSeconds(nowMillis: Long = System.currentTimeMillis()): Long {
        if (status != CallSignalStatus.ACCEPTED || acceptedAt <= 0L) return 0L
        return ((nowMillis - acceptedAt) / 1000L).coerceAtLeast(0L)
    }
}

object DefaultCivilData {
    const val CURRENT_STATS_RESET_VERSION = 7
    const val BLANK_STUDY_KEY = "blank_other"

    fun subjects(): List<SubjectItem> = listOf(
        SubjectItem(
            id = "sub_1",
            name = "Subject 1",
            priority = "HIGH",
            isActiveOnDashboard = true,
            totalClasses = 10,
            currentClassIdx = 0,
            targetHours = 2.0,
            weakTopic = false,
            revisions = mapOf("1d" to false, "3d" to false, "7d" to false, "15d" to false),
            classSteps = List(10) { listOf(false, false, false) }
        )
    )

    fun dailyTemplates(): List<DailyTaskTemplate> = emptyList()

    fun routineReminders(): List<RoutineReminder> = listOf(
        RoutineReminder("rr_wake", "🌅 Wake Up", 5, 30, enabled = false),
        RoutineReminder("rr_library", "📚 Go to Library", 8, 0, enabled = false),
        RoutineReminder("rr_sleep", "🌙 Sleep Time", 22, 30, enabled = false)
    )

    fun createUserState(userName: String): PlannerAppData {
        val safeOwner = userName.ifBlank { "Civil JE Aspirant" }
        return PlannerAppData(
            owner = safeOwner,
            profile = UserProfile(name = safeOwner, photo = ""),
            security = SecuritySettings(pin = "", lockOnStart = false),
            examTitle = "🎯 Study Tracker",
            subjects = subjects(),
            dailyTaskTemplates = dailyTemplates(),
            routineReminders = routineReminders(),
            statsResetVersion = CURRENT_STATS_RESET_VERSION,
            plannerResetAt = 0L,
            updatedAt = 0L
        )
    }

    fun resetRecordedStatsData(
        existing: PlannerAppData,
        version: Int = CURRENT_STATS_RESET_VERSION,
        nowMillis: Long = System.currentTimeMillis()
    ): PlannerAppData {
        val cleanedHistory = existing.dailyHistory
            .mapValues { (_, hist) -> hist.copy(completedLog = emptyList()) }
            .filterValues { it.smsComments.isNotEmpty() }
        return existing.copy(
            dailyStudySec = emptyMap(),
            dailyTestRecords = emptyMap(),
            dailyHistory = cleanedHistory,
            timerSession = TimerSession(subId = existing.timerSession.subId),
            statsResetVersion = version,
            updatedAt = maxOf(existing.updatedAt + 1L, nowMillis)
        )
    }

    fun resetStudyData(existing: PlannerAppData, resetAt: Long = System.currentTimeMillis()): PlannerAppData {
        return existing.copy(
            subjects = subjects(),
            dailyStudySec = emptyMap(),
            dailyHistory = emptyMap(),
            dailyTaskTemplates = dailyTemplates(),
            dailyTasksByDate = emptyMap(),
            dismissedAutoTaskIdsByDate = emptyMap(),
            dailyTestRecords = emptyMap(),
            notes = emptyList(),
            timerSession = TimerSession(),
            statsResetVersion = CURRENT_STATS_RESET_VERSION,
            plannerResetAt = resetAt,
            updatedAt = resetAt
        )
    }

    fun resetSingleSubject(existing: PlannerAppData, subId: String): PlannerAppData {
        val nextSubjects = existing.subjects.map { sub ->
            if (sub.id != subId) sub else {
                sub.copy(
                    currentClassIdx = 0,
                    weakTopic = false,
                    revisions = mapOf("1d" to false, "3d" to false, "7d" to false, "15d" to false),
                    classSteps = List(sub.totalClasses) { listOf(false, false, false) }
                )
            }
        }
        val nextDailyStudySec = existing.dailyStudySec.mapValues { (_, subMap) ->
            subMap - subId
        }.filterValues { it.isNotEmpty() }

        val targetName = existing.subjects.find { it.id == subId }?.name.orEmpty()
        val nextDailyHistory = existing.dailyHistory.mapValues { (_, hist) ->
            val filteredComments = hist.smsComments - subId
            val filteredLog = if (targetName.isBlank()) {
                hist.completedLog
            } else {
                hist.completedLog.filterNot { it.startsWith("$targetName - ") || it.startsWith("$targetName [") }
            }
            hist.copy(smsComments = filteredComments, completedLog = filteredLog)
        }

        val prefix = "auto_cls_${subId}_"
        val nextDailyTasks = existing.dailyTasksByDate.mapValues { (_, items) ->
            items.filterNot { it.id.startsWith(prefix) }
        }
        val nextDismissed = existing.dismissedAutoTaskIdsByDate.mapValues { (_, ids) ->
            ids.filterNot { it.startsWith(prefix) }
        }.filterValues { it.isNotEmpty() }

        val nextTimer = if (existing.timerSession.subId == subId) {
            TimerSession(subId = subId)
        } else {
            existing.timerSession
        }

        return existing.copy(
            subjects = nextSubjects,
            dailyStudySec = nextDailyStudySec,
            dailyHistory = nextDailyHistory,
            dailyTasksByDate = nextDailyTasks,
            dismissedAutoTaskIdsByDate = nextDismissed,
            timerSession = nextTimer
        )
    }
}

object PlannerFormatting {
    val IST_TIMEZONE: java.util.TimeZone = java.util.TimeZone.getTimeZone("Asia/Kolkata")
    private val IN_LOCALE: Locale = Locale.forLanguageTag("en-IN")

    fun istCalendar(millis: Long = System.currentTimeMillis()): java.util.Calendar {
        return java.util.Calendar.getInstance(IST_TIMEZONE).apply {
            timeInMillis = millis
        }
    }

    fun todayIso(nowMillis: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = IST_TIMEZONE
        }
        return sdf.format(Date(nowMillis))
    }

    /** Returns exact epoch millis of the next IST midnight (00:00:00.000) strictly after [epochMillis]. */
    fun startOfNextIstDayMillis(epochMillis: Long): Long {
        val cal = istCalendar(epochMillis).apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
            add(java.util.Calendar.DAY_OF_MONTH, 1)
        }
        return cal.timeInMillis
    }

    /**
     * Splits elapsed seconds in `[startMillis, endMillis]` across IST calendar days (`yyyy-MM-dd`).
     * Ensures yesterday's study time never leaks into a new day across midnight.
     */
    fun splitSecondsByIstDay(startMillis: Long, endMillis: Long): Map<String, Long> {
        if (endMillis <= startMillis) return emptyMap()
        val result = LinkedHashMap<String, Long>()
        var cursor = startMillis
        var guard = 0
        while (cursor < endMillis && guard < 366) {
            val nextMidnight = startOfNextIstDayMillis(cursor)
            val segmentEnd = minOf(endMillis, nextMidnight)
            val sec = ((segmentEnd - cursor) / 1000L).coerceAtLeast(0L)
            if (sec > 0L) {
                val dateIso = todayIso(cursor)
                result[dateIso] = (result[dateIso] ?: 0L) + sec
            }
            if (nextMidnight <= cursor) break
            cursor = nextMidnight
            guard++
        }
        return result
    }

    fun formatLiveDate(millis: Long): String {
        val sdf = SimpleDateFormat("EEE, dd MMM yyyy", IN_LOCALE).apply {
            timeZone = IST_TIMEZONE
        }
        return sdf.format(Date(millis))
    }

    fun formatLiveTime(millis: Long): String {
        val sdf = SimpleDateFormat("hh:mm:ss a", Locale.US).apply {
            timeZone = IST_TIMEZONE
        }
        return sdf.format(Date(millis))
    }

    fun formatHMS(seconds: Long): String {
        val total = seconds.coerceAtLeast(0L)
        val h = total / 3600L
        val m = (total % 3600L) / 60L
        val s = total % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    fun formatTimeHHmm(date: Date = Date()): String {
        return SimpleDateFormat("hh:mm a", Locale.US).apply {
            timeZone = IST_TIMEZONE
        }.format(date)
    }

    fun formatCallDuration(seconds: Long): String {
        val m = seconds / 60L
        val s = seconds % 60L
        return String.format(Locale.US, "%02d:%02d", m, s)
    }

    fun formatNoteTimestamp(millis: Long): String {
        if (millis <= 0L) return ""
        return SimpleDateFormat("dd MMM, hh:mm a", Locale.US).apply {
            timeZone = IST_TIMEZONE
        }.format(Date(millis))
    }

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }

    fun outgoingCallStageLabel(
        isNetworkOnline: Boolean,
        isDeliveredToCloud: Boolean,
        isPartnerReachable: Boolean
    ): String {
        return if (isNetworkOnline && isDeliveredToCloud && isPartnerReachable) {
            "● Ringing..."
        } else {
            "● Calling..."
        }
    }

    private fun yesterdayIsoFor(todayIso: String): String {
        val parts = todayIso.split("-")
        if (parts.size != 3) return ""
        val y = parts[0].toIntOrNull() ?: return ""
        val m = (parts[1].toIntOrNull() ?: return "") - 1
        val d = parts[2].toIntOrNull() ?: return ""
        val cal = istCalendar().apply {
            set(y, m.coerceIn(0, 11), d.coerceIn(1, 31), 12, 0, 0)
            add(java.util.Calendar.DAY_OF_MONTH, -1)
        }
        return todayIso(cal.timeInMillis)
    }

    fun formatChatDateSeparator(
        sentAtMillis: Long,
        todayIso: String = todayIso()
    ): String {
        if (sentAtMillis <= 0L) return "Today"
        val dateIso = todayIso(sentAtMillis)
        if (dateIso == todayIso) return "Today"
        if (dateIso == yesterdayIsoFor(todayIso)) return "Yesterday"
        return SimpleDateFormat("dd MMMM yyyy", Locale.US).apply {
            timeZone = IST_TIMEZONE
        }.format(Date(sentAtMillis))
    }

    fun formatNoteDateGroupHeader(
        updatedAtMillis: Long,
        todayIso: String = todayIso()
    ): String {
        if (updatedAtMillis <= 0L) return "Earlier Notes"
        val dateIso = todayIso(updatedAtMillis)
        return when (dateIso) {
            todayIso -> "Today ($dateIso)"
            yesterdayIsoFor(todayIso) -> "Yesterday ($dateIso)"
            else -> formatLiveDate(updatedAtMillis)
        }
    }
}

object PlannerJsonCodec {
    fun plannerToJson(data: PlannerAppData): JSONObject {
        return JSONObject().apply {
            put("owner", data.owner)
            put("profile", JSONObject().apply {
                put("name", data.profile.name)
                put("photo", data.profile.photo)
            })
            put("security", JSONObject().apply {
                put("pin", data.security.pin)
                put("lockOnStart", data.security.lockOnStart)
                put("biometricAppLock", data.security.biometricAppLock)
                put("chatPin", data.security.chatPin)
                put("lockChat", data.security.lockChat)
                put("notesPin", data.security.notesPin)
                put("lockNotes", data.security.lockNotes)
            })
            put("examTitle", data.examTitle)
            put("subjects", JSONArray().apply {
                data.subjects.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("name", s.name)
                        put("priority", s.priority)
                        put("isActiveOnDashboard", s.isActiveOnDashboard)
                        put("totalClasses", s.totalClasses)
                        put("currentClassIdx", s.currentClassIdx)
                        put("targetHours", s.targetHours)
                        put("weakTopic", s.weakTopic)
                        put("kind", s.kind)
                        put("revisions", JSONObject().apply {
                            listOf("1d", "3d", "7d", "15d").forEach { rk ->
                                put(rk, s.revisions[rk] == true)
                            }
                        })
                        put("classSteps", JSONArray().apply {
                            s.classSteps.forEach { steps ->
                                put(JSONArray().apply {
                                    put(steps.getOrElse(0) { false })
                                    put(steps.getOrElse(1) { false })
                                    put(steps.getOrElse(2) { false })
                                })
                            }
                        })
                    })
                }
            })
            put("dailyStudySec", JSONObject().apply {
                data.dailyStudySec.forEach { (dateKey, subMap) ->
                    put(dateKey, JSONObject().apply {
                        subMap.forEach { (subId, sec) -> put(subId, sec) }
                    })
                }
            })
            if (data.dailyStudyUpdatedAt.isNotEmpty()) {
                put("dailyStudyUpdatedAt", JSONObject().apply {
                    data.dailyStudyUpdatedAt.forEach { (dateKey, ts) -> put(dateKey, ts) }
                })
            }
            put("dailyHistory", JSONObject().apply {
                data.dailyHistory.forEach { (dateKey, hist) ->
                    put(dateKey, JSONObject().apply {
                        put("smsComments", JSONObject().apply {
                            hist.smsComments.forEach { (k, v) -> put(k, v) }
                        })
                        put("completedLog", JSONArray().apply {
                            hist.completedLog.forEach { put(it) }
                        })
                    })
                }
            })
            put("dailyTaskTemplates", JSONArray().apply {
                data.dailyTaskTemplates.forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id)
                        put("title", t.title)
                    })
                }
            })
            put("dailyTasksByDate", JSONObject().apply {
                data.dailyTasksByDate.forEach { (dateKey, items) ->
                    put(dateKey, JSONArray().apply {
                        items.forEach { item ->
                            put(JSONObject().apply {
                                put("id", item.id)
                                put("title", item.title)
                                put("done", item.done)
                            })
                        }
                    })
                }
            })
            put("dismissedAutoTaskIdsByDate", JSONObject().apply {
                data.dismissedAutoTaskIdsByDate.forEach { (dateKey, ids) ->
                    put(dateKey, JSONArray().apply {
                        ids.forEach { put(it) }
                    })
                }
            })
            put("dailyTestRecords", JSONObject().apply {
                data.dailyTestRecords.forEach { (dateKey, records) ->
                    put(dateKey, JSONArray().apply {
                        records.forEach { r ->
                            put(JSONObject().apply {
                                put("id", r.id)
                                put("itemId", r.itemId)
                                put("title", r.title)
                                put("dateIso", r.dateIso)
                                put("correctCount", r.correctCount)
                                put("wrongCount", r.wrongCount)
                                put("skippedCount", r.skippedCount)
                                put("timestamp", r.timestamp)
                                put("unitNumber", r.unitNumber)
                                put("marksScored", r.marksScored)
                                put("totalMarks", r.totalMarks)
                            })
                        }
                    })
                }
            })
            put("notesTasks", JSONArray().apply {
                data.notesTasks.forEach { nt ->
                    put(JSONObject().apply {
                        put("id", nt.id)
                        put("title", nt.title)
                        put("done", nt.done)
                        put("createdDateIso", nt.createdDateIso)
                        put("completedDateIso", nt.completedDateIso)
                        put("createdAt", nt.createdAt)
                    })
                }
            })
            put("notes", JSONArray().apply {
                data.notes.forEach { n ->
                    put(JSONObject().apply {
                        put("id", n.id)
                        put("title", n.title)
                        put("content", n.content)
                        put("colorKey", n.colorKey)
                        put("category", n.category)
                        put("isDone", n.isDone)
                        put("updatedAt", n.updatedAt)
                    })
                }
            })
            put("routineReminders", JSONArray().apply {
                data.routineReminders.forEach { rr ->
                    put(JSONObject().apply {
                        put("id", rr.id)
                        put("title", rr.title)
                        put("hour", rr.hour)
                        put("minute", rr.minute)
                        put("enabled", rr.enabled)
                    })
                }
            })
            put("dailyRoutineDoneByDate", JSONObject().apply {
                data.dailyRoutineDoneByDate.forEach { (dateKey, doneMap) ->
                    put(dateKey, JSONObject().apply {
                        doneMap.forEach { (rid, isDone) -> put(rid, isDone) }
                    })
                }
            })
            put("dailyTargetHours", data.dailyTargetHours)
            put("timerSession", JSONObject().apply {
                put("running", data.timerSession.running)
                put("startedAt", data.timerSession.startedAt ?: JSONObject.NULL)
                put("accumulatedSec", data.timerSession.accumulatedSec)
                put("subId", data.timerSession.subId ?: JSONObject.NULL)
                put("sessionDate", data.timerSession.sessionDate ?: JSONObject.NULL)
            })
            put("statsResetVersion", data.statsResetVersion)
            put("plannerResetAt", data.plannerResetAt)
            put("updatedAt", data.updatedAt)
        }
    }

    fun plannerFromJson(raw: JSONObject?, userName: String): PlannerAppData {
        if (raw == null) return DefaultCivilData.createUserState(userName)
        val owner = raw.optString("owner").ifBlank { userName.ifBlank { "Civil JE Aspirant" } }
        val profileObj = raw.optJSONObject("profile")
        val profile = UserProfile(
            name = profileObj?.optString("name")?.ifBlank { owner } ?: owner,
            photo = profileObj?.optString("photo") ?: ""
        )
        val secObj = raw.optJSONObject("security")
        val security = SecuritySettings(
            pin = secObj?.optString("pin") ?: "",
            lockOnStart = secObj?.optBoolean("lockOnStart", false) ?: false,
            biometricAppLock = secObj?.optBoolean("biometricAppLock", true) ?: true,
            chatPin = secObj?.optString("chatPin") ?: "",
            lockChat = secObj?.optBoolean("lockChat", false) ?: false,
            notesPin = secObj?.optString("notesPin") ?: "",
            lockNotes = secObj?.optBoolean("lockNotes", true) ?: true
        )
        val examTitle = raw.optString("examTitle").ifBlank { "🎯 Study Tracker" }

        val subsArray = raw.optJSONArray("subjects")
        val subjects = if (subsArray != null && subsArray.length() > 0) {
            buildList {
                for (i in 0 until subsArray.length()) {
                    val s = subsArray.optJSONObject(i) ?: continue
                    val total = s.optInt("totalClasses", 10).coerceAtLeast(1)
                    val stepsArr = s.optJSONArray("classSteps")
                    val classSteps = List(total) { idx ->
                        val row = stepsArr?.optJSONArray(idx)
                        if (row != null) {
                            listOf(row.optBoolean(0, false), row.optBoolean(1, false), row.optBoolean(2, false))
                        } else {
                            listOf(false, false, false)
                        }
                    }
                    val revObj = s.optJSONObject("revisions")
                    val revisions = mapOf(
                        "1d" to (revObj?.optBoolean("1d", false) ?: false),
                        "3d" to (revObj?.optBoolean("3d", false) ?: false),
                        "7d" to (revObj?.optBoolean("7d", false) ?: false),
                        "15d" to (revObj?.optBoolean("15d", false) ?: false)
                    )
                    add(
                        SubjectItem(
                            id = s.optString("id").ifBlank { "sub_$i" },
                            name = s.optString("name").ifBlank { "Subject ${i + 1}" },
                            priority = s.optString("priority").ifBlank { "HIGH" },
                            isActiveOnDashboard = s.optBoolean("isActiveOnDashboard", false),
                            totalClasses = total,
                            currentClassIdx = s.optInt("currentClassIdx", 0).coerceIn(0, total - 1),
                            targetHours = s.optDouble("targetHours", 2.0).let { if (it.isNaN() || it <= 0) 2.0 else it },
                            weakTopic = s.optBoolean("weakTopic", false),
                            revisions = revisions,
                            classSteps = classSteps,
                            kind = s.optString("kind").ifBlank { SubjectItem.KIND_SUBJECT }
                        )
                    )
                }
            }.ifEmpty { DefaultCivilData.subjects() }
        } else {
            DefaultCivilData.subjects()
        }

        val dailyStudySec = mutableMapOf<String, Map<String, Long>>()
        raw.optJSONObject("dailyStudySec")?.let { secRoot ->
            secRoot.keys().forEach { dateKey ->
                val dayObj = secRoot.optJSONObject(dateKey)
                if (dayObj != null) {
                    val m = mutableMapOf<String, Long>()
                    dayObj.keys().forEach { subId -> m[subId] = dayObj.optLong(subId, 0L) }
                    dailyStudySec[dateKey] = m
                }
            }
        }

        val dailyStudyUpdatedAt = mutableMapOf<String, Long>()
        raw.optJSONObject("dailyStudyUpdatedAt")?.let { tsRoot ->
            tsRoot.keys().forEach { dateKey ->
                val ts = tsRoot.optLong(dateKey, 0L)
                if (ts > 0L) dailyStudyUpdatedAt[dateKey] = ts
            }
        }

        val dailyHistory = mutableMapOf<String, DayHistory>()
        raw.optJSONObject("dailyHistory")?.let { histRoot ->
            histRoot.keys().forEach { dateKey ->
                val hObj = histRoot.optJSONObject(dateKey)
                if (hObj != null) {
                    val smsMap = mutableMapOf<String, String>()
                    hObj.optJSONObject("smsComments")?.let { smsObj ->
                        smsObj.keys().forEach { k -> smsMap[k] = smsObj.optString(k, "") }
                    }
                    val logList = mutableListOf<String>()
                    hObj.optJSONArray("completedLog")?.let { logArr ->
                        for (i in 0 until logArr.length()) {
                            logArr.optString(i).takeIf { it.isNotBlank() }?.let { logList.add(it) }
                        }
                    }
                    dailyHistory[dateKey] = DayHistory(smsMap, logList)
                }
            }
        }

        val tplArr = raw.optJSONArray("dailyTaskTemplates")
        val templates = if (tplArr != null && tplArr.length() > 0) {
            buildList {
                for (i in 0 until tplArr.length()) {
                    val tObj = tplArr.optJSONObject(i) ?: continue
                    add(
                        DailyTaskTemplate(
                            id = tObj.optString("id").ifBlank { "dt_$i" },
                            title = tObj.optString("title").ifBlank { "Task ${i + 1}" }
                        )
                    )
                }
            }.ifEmpty { DefaultCivilData.dailyTemplates() }
        } else {
            DefaultCivilData.dailyTemplates()
        }

        val tasksByDate = mutableMapOf<String, List<DailyTaskItem>>()
        raw.optJSONObject("dailyTasksByDate")?.let { tRoot ->
            tRoot.keys().forEach { dateKey ->
                val arr = tRoot.optJSONArray(dateKey)
                if (arr != null) {
                    val list = mutableListOf<DailyTaskItem>()
                    for (i in 0 until arr.length()) {
                        val itemObj = arr.optJSONObject(i) ?: continue
                        list.add(
                            DailyTaskItem(
                                id = itemObj.optString("id").ifBlank { "dt_$i" },
                                title = itemObj.optString("title"),
                                done = itemObj.optBoolean("done", false)
                            )
                        )
                    }
                    tasksByDate[dateKey] = list
                }
            }
        }

        val dismissedByDate = mutableMapOf<String, List<String>>()
        raw.optJSONObject("dismissedAutoTaskIdsByDate")?.let { dRoot ->
            dRoot.keys().forEach { dateKey ->
                val arr = dRoot.optJSONArray(dateKey)
                if (arr != null) {
                    val ids = mutableListOf<String>()
                    for (i in 0 until arr.length()) {
                        arr.optString(i).takeIf { it.isNotBlank() }?.let { ids.add(it) }
                    }
                    if (ids.isNotEmpty()) dismissedByDate[dateKey] = ids
                }
            }
        }

        val dailyTestRecords = mutableMapOf<String, List<TestRecordEntry>>()
        raw.optJSONObject("dailyTestRecords")?.let { trRoot ->
            trRoot.keys().forEach { dateKey ->
                val arr = trRoot.optJSONArray(dateKey)
                if (arr != null) {
                    val recs = mutableListOf<TestRecordEntry>()
                    for (i in 0 until arr.length()) {
                        val rObj = arr.optJSONObject(i) ?: continue
                        recs.add(
                            TestRecordEntry(
                                id = rObj.optString("id").ifBlank { "tr_$i" },
                                itemId = rObj.optString("itemId"),
                                title = rObj.optString("title"),
                                dateIso = rObj.optString("dateIso").ifBlank { dateKey },
                                correctCount = rObj.optInt("correctCount", 0).coerceAtLeast(0),
                                wrongCount = rObj.optInt("wrongCount", 0).coerceAtLeast(0),
                                skippedCount = rObj.optInt("skippedCount", 0).coerceAtLeast(0),
                                timestamp = rObj.optLong("timestamp", 0L),
                                unitNumber = rObj.optInt("unitNumber", 0).coerceAtLeast(0),
                                marksScored = rObj.optDouble("marksScored", 0.0).let { if (it.isNaN()) 0.0 else it },
                                totalMarks = rObj.optDouble("totalMarks", 0.0).let { if (it.isNaN() || it < 0.0) 0.0 else it }
                            )
                        )
                    }
                    if (recs.isNotEmpty()) dailyTestRecords[dateKey] = recs
                }
            }
        }

        val notesTasksArr = raw.optJSONArray("notesTasks")
        val notesTasks = buildList {
            if (notesTasksArr != null) {
                for (i in 0 until notesTasksArr.length()) {
                    val ntObj = notesTasksArr.optJSONObject(i) ?: continue
                    val title = ntObj.optString("title", "").trim()
                    if (title.isBlank()) continue
                    add(
                        NotesTaskItem(
                            id = ntObj.optString("id").ifBlank { "nt_$i" },
                            title = title,
                            done = ntObj.optBoolean("done", false),
                            createdDateIso = ntObj.optString("createdDateIso", ""),
                            completedDateIso = ntObj.optString("completedDateIso", ""),
                            createdAt = ntObj.optLong("createdAt", 0L)
                        )
                    )
                }
            }
        }

        val notesArr = raw.optJSONArray("notes")
        val notes = buildList {
            if (notesArr != null) {
                for (i in 0 until notesArr.length()) {
                    val nObj = notesArr.optJSONObject(i) ?: continue
                    val title = nObj.optString("title", "").trim()
                    val content = nObj.optString("content", "").trim()
                    if (title.isBlank() && content.isBlank()) continue
                    add(
                        NoteItem(
                            id = nObj.optString("id").ifBlank { "note_$i" },
                            title = title.ifBlank { "Note ${i + 1}" },
                            content = content,
                            colorKey = nObj.optString("colorKey").ifBlank { "cream" },
                            category = nObj.optString("category")
                                .trim()
                                .lowercase(Locale.US)
                                .let { if (it == NoteItem.CATEGORY_PERSONAL_WORK) NoteItem.CATEGORY_PERSONAL_WORK else NoteItem.CATEGORY_NOTE },
                            isDone = nObj.optBoolean("isDone", false),
                            updatedAt = nObj.optLong("updatedAt", 0L)
                        )
                    )
                }
            }
        }.sortedByDescending { it.updatedAt }

        val tsObj = raw.optJSONObject("timerSession")
        val timerSession = TimerSession(
            running = tsObj?.optBoolean("running", false) ?: false,
            startedAt = if (tsObj != null && !tsObj.isNull("startedAt")) tsObj.optLong("startedAt") else null,
            accumulatedSec = tsObj?.optLong("accumulatedSec", 0L) ?: 0L,
            subId = if (tsObj != null && !tsObj.isNull("subId")) tsObj.optString("subId").ifBlank { null } else null,
            sessionDate = if (tsObj != null && !tsObj.isNull("sessionDate")) tsObj.optString("sessionDate").ifBlank { null } else null
        )

        val dailyTargetHrs = raw.optDouble("dailyTargetHours", 8.0)
            .let { if (it.isNaN() || it <= 0.0) 8.0 else it.coerceIn(0.5, 24.0) }

        val routineReminders = if (raw.has("routineReminders")) {
            val rrArr = raw.optJSONArray("routineReminders")
            buildList {
                if (rrArr != null) {
                    for (i in 0 until rrArr.length()) {
                        val rObj = rrArr.optJSONObject(i) ?: continue
                        val title = rObj.optString("title", "").trim()
                        if (title.isBlank()) continue
                        add(
                            RoutineReminder(
                                id = rObj.optString("id").ifBlank { "rr_$i" },
                                title = title,
                                hour = rObj.optInt("hour", 8).coerceIn(0, 23),
                                minute = rObj.optInt("minute", 0).coerceIn(0, 59),
                                enabled = rObj.optBoolean("enabled", false)
                            )
                        )
                    }
                }
            }
        } else {
            DefaultCivilData.routineReminders()
        }

        val dailyRoutineDoneByDate = mutableMapOf<String, Map<String, Boolean>>()
        raw.optJSONObject("dailyRoutineDoneByDate")?.let { drRoot ->
            drRoot.keys().forEach { dateKey ->
                val dayObj = drRoot.optJSONObject(dateKey)
                if (dayObj != null) {
                    val m = mutableMapOf<String, Boolean>()
                    dayObj.keys().forEach { rid ->
                        if (dayObj.optBoolean(rid, false)) {
                            m[rid] = true
                        }
                    }
                    if (m.isNotEmpty()) {
                        dailyRoutineDoneByDate[dateKey] = m
                    }
                }
            }
        }

        return PlannerAppData(
            owner = userName.ifBlank { owner },
            profile = profile,
            security = security,
            examTitle = examTitle,
            subjects = subjects,
            dailyStudySec = dailyStudySec,
            dailyStudyUpdatedAt = dailyStudyUpdatedAt,
            dailyHistory = dailyHistory,
            dailyTaskTemplates = templates,
            dailyTasksByDate = tasksByDate,
            dismissedAutoTaskIdsByDate = dismissedByDate,
            dailyTestRecords = dailyTestRecords,
            notesTasks = notesTasks,
            notes = notes,
            routineReminders = routineReminders,
            dailyRoutineDoneByDate = dailyRoutineDoneByDate,
            dailyTargetHours = dailyTargetHrs,
            timerSession = timerSession,
            statsResetVersion = raw.optInt("statsResetVersion", 0),
            plannerResetAt = raw.optLong("plannerResetAt", 0L),
            updatedAt = raw.optLong("updatedAt", 0L)
        )
    }

    fun chatToJson(state: ChatState): JSONObject {
        return JSONObject().apply {
            put("messages", JSONArray().apply {
                state.messages.forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id)
                        put("sender", m.sender)
                        put("text", m.text)
                        put("photo", m.photo)
                        if (m.attachment != null) {
                            put("attachment", JSONObject().apply {
                                put("kind", m.attachment.kind)
                                put("name", m.attachment.name)
                                put("size", m.attachment.size)
                                put("dataUrl", m.attachment.dataUrl)
                            })
                        } else {
                            put("attachment", JSONObject.NULL)
                        }
                        if (m.replyTo != null) {
                            put("replyTo", JSONObject().apply {
                                put("id", m.replyTo.id)
                                put("sender", m.replyTo.sender)
                                put("text", m.replyTo.text)
                                put("marked", m.replyTo.marked)
                            })
                        } else {
                            put("replyTo", JSONObject.NULL)
                        }
                        put("time", m.time)
                        put("sentAt", m.sentAt)
                        put("marked", m.marked)
                        put("edited", m.edited)
                        put("editedAt", m.editedAt)
                        put("sentToServer", m.sentToServer)
                        put("delivered", m.delivered || m.seen)
                        put("deliveredAt", m.deliveredAt)
                        put("seen", m.seen)
                    })
                }
            })
            put("notifications", JSONObject().apply {
                listOf(AuthCredentials.USER_RAHUL, AuthCredentials.USER_AKSHANSHI).forEach { user ->
                    put(user, JSONArray().apply {
                        (state.notifications[user] ?: emptyList()).forEach { n ->
                            put(JSONObject().apply {
                                put("id", n.id)
                                put("text", n.text)
                                put("time", n.time)
                            })
                        }
                    })
                }
            })
            put("deletedIds", JSONArray().apply {
                state.deletedMessageIds.forEach { put(it) }
            })
            put("clearedAt", state.clearedAt)
            put("updatedAt", state.updatedAt)
        }
    }

    fun chatFromJson(raw: JSONObject?): ChatState {
        if (raw == null) return ChatState()
        val deletedIds = mutableSetOf<String>()
        raw.optJSONArray("deletedIds")?.let { dArr ->
            for (i in 0 until dArr.length()) {
                dArr.optString(i).takeIf { it.isNotBlank() }?.let { deletedIds.add(it) }
            }
        }
        val msgArr = raw.optJSONArray("messages")
        val messages = buildList {
            if (msgArr != null) {
                for (i in 0 until msgArr.length()) {
                    val m = msgArr.optJSONObject(i) ?: continue
                    val id = m.optString("id").ifBlank { "legacy_$i" }
                    if (id in deletedIds) continue
                    val attObj = m.optJSONObject("attachment")
                    val attachment = if (attObj != null) {
                        ChatAttachment(
                            kind = attObj.optString("kind", "doc"),
                            name = attObj.optString("name", "file"),
                            size = attObj.optLong("size", 0L),
                            dataUrl = attObj.optString("dataUrl", "")
                        ).takeIf { it.dataUrl.isNotBlank() }
                    } else null

                    val repObj = m.optJSONObject("replyTo")
                    val replyTo = if (repObj != null) {
                        ChatReplyTarget(
                            id = repObj.optString("id", ""),
                            sender = repObj.optString("sender", "User"),
                            text = repObj.optString("text", ""),
                            marked = repObj.optBoolean("marked", false)
                        )
                    } else null

                    add(
                        ChatMessage(
                            id = id,
                            sender = m.optString("sender").ifBlank { "User" },
                            text = m.optString("text", ""),
                            photo = m.optString("photo", ""),
                            attachment = attachment,
                            replyTo = replyTo,
                            time = m.optString("time").ifBlank { "00:00" },
                            sentAt = m.optLong("sentAt", 0L),
                            marked = m.optBoolean("marked", false),
                            edited = m.optBoolean("edited", false),
                            editedAt = m.optString("editedAt", ""),
                            sentToServer = if (m.has("sentToServer")) m.optBoolean("sentToServer", true) else true,
                            delivered = m.optBoolean("delivered", false) || m.optBoolean("seen", false),
                            deliveredAt = m.optLong("deliveredAt", 0L),
                            seen = m.optBoolean("seen", false)
                        )
                    )
                }
            }
        }

        val notifObj = raw.optJSONObject("notifications")
        val notifMap = mapOf(
            AuthCredentials.USER_RAHUL to parseNotifications(notifObj?.optJSONArray(AuthCredentials.USER_RAHUL)),
            AuthCredentials.USER_AKSHANSHI to parseNotifications(notifObj?.optJSONArray(AuthCredentials.USER_AKSHANSHI))
        )

        return ChatState(
            messages = messages,
            notifications = notifMap,
            deletedMessageIds = deletedIds,
            clearedAt = raw.optLong("clearedAt", 0L),
            updatedAt = raw.optLong("updatedAt", 0L)
        )
    }

    private fun parseNotifications(arr: JSONArray?): List<ChatNotification> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val n = arr.optJSONObject(i) ?: continue
                add(
                    ChatNotification(
                        id = n.optString("id").ifBlank { "${i}_${n.optString("time")}" },
                        text = n.optString("text", ""),
                        time = n.optString("time", "")
                    )
                )
            }
        }
    }

    fun mergePlanners(local: PlannerAppData, remote: PlannerAppData): PlannerAppData {
        // Respect hard reset boundaries first
        if (remote.plannerResetAt > local.plannerResetAt) return remote
        if (local.plannerResetAt > remote.plannerResetAt) return local
        if (remote.statsResetVersion > local.statsResetVersion) return remote
        if (local.statsResetVersion > remote.statsResetVersion) return local

        val localIsNewer = local.updatedAt >= remote.updatedAt
        val primary = if (localIsNewer) local else remote
        val secondary = if (localIsNewer) remote else local

        // Merge subjects preserving primary serial order, appending any unique items from secondary
        val mergedSubjectsMap = LinkedHashMap<String, SubjectItem>()
        primary.subjects.forEach { mergedSubjectsMap[it.id] = it }
        secondary.subjects.forEach { s ->
            val existing = mergedSubjectsMap[s.id]
            if (existing == null) {
                mergedSubjectsMap[s.id] = s
            } else {
                // Keep richer classSteps/revisions union so completed progress is never lost on login switch
                val maxLen = maxOf(existing.totalClasses, s.totalClasses, existing.classSteps.size, s.classSteps.size)
                val mergedSteps = (0 until maxLen).map { idx ->
                    val a = existing.classSteps.getOrNull(idx)
                    val b = s.classSteps.getOrNull(idx)
                    listOf(
                        (a?.getOrElse(0) { false } == true) || (b?.getOrElse(0) { false } == true),
                        (a?.getOrElse(1) { false } == true) || (b?.getOrElse(1) { false } == true),
                        (a?.getOrElse(2) { false } == true) || (b?.getOrElse(2) { false } == true)
                    )
                }
                val mergedRev = linkedMapOf<String, Boolean>()
                (existing.revisions.keys + s.revisions.keys).forEach { k ->
                    mergedRev[k] = (existing.revisions[k] == true) || (s.revisions[k] == true)
                }
                mergedSubjectsMap[s.id] = existing.copy(
                    totalClasses = maxOf(existing.totalClasses, s.totalClasses),
                    classSteps = mergedSteps,
                    revisions = mergedRev
                )
            }
        }

        // Merge notes by id keeping newest updatedAt & normalized category
        val notesById = LinkedHashMap<String, NoteItem>()
        (primary.notes + secondary.notes).forEach { rawNote ->
            val normalizedCat = if (rawNote.category.trim().lowercase(Locale.US) == NoteItem.CATEGORY_PERSONAL_WORK) {
                NoteItem.CATEGORY_PERSONAL_WORK
            } else {
                NoteItem.CATEGORY_NOTE
            }
            val n = rawNote.copy(category = normalizedCat)
            val prev = notesById[n.id]
            if (prev == null || n.updatedAt > prev.updatedAt || (n.updatedAt == prev.updatedAt && n.content.length > prev.content.length)) {
                notesById[n.id] = n
            }
        }
        val mergedNotes = notesById.values.sortedByDescending { it.updatedAt }

        // Merge notesTasks by id
        val tasksById = LinkedHashMap<String, NotesTaskItem>()
        (primary.notesTasks + secondary.notesTasks).forEach { t ->
            val prev = tasksById[t.id]
            if (prev == null) {
                tasksById[t.id] = t
            } else {
                tasksById[t.id] = prev.copy(
                    done = prev.done || t.done,
                    completedDateIso = prev.completedDateIso.ifBlank { t.completedDateIso }
                )
            }
        }

        // Merge dailyStudySec: honor explicit manual edit/clear timestamp if newer; otherwise max per date & bucket
        val mergedStudy = LinkedHashMap<String, Map<String, Long>>()
        val mergedStudyUpdatedAt = LinkedHashMap<String, Long>()
        val allStudyDates = (
            primary.dailyStudySec.keys +
                secondary.dailyStudySec.keys +
                primary.dailyStudyUpdatedAt.keys +
                secondary.dailyStudyUpdatedAt.keys
            ).sorted()
        allStudyDates.forEach { d ->
            val t1 = primary.dailyStudyUpdatedAt[d] ?: 0L
            val t2 = secondary.dailyStudyUpdatedAt[d] ?: 0L
            val m1 = primary.dailyStudySec[d].orEmpty()
            val m2 = secondary.dailyStudySec[d].orEmpty()
            if (t1 > 0L || t2 > 0L) {
                val chosenMap = if (t1 >= t2) m1 else m2
                if (chosenMap.isNotEmpty()) {
                    mergedStudy[d] = chosenMap
                }
                mergedStudyUpdatedAt[d] = maxOf(t1, t2)
            } else {
                val inner = LinkedHashMap<String, Long>()
                (m1.keys + m2.keys).forEach { subId ->
                    inner[subId] = maxOf(m1[subId] ?: 0L, m2[subId] ?: 0L)
                }
                if (inner.isNotEmpty()) {
                    mergedStudy[d] = inner
                }
            }
        }

        // Merge dailyHistory unioning completedLog & smsComments
        val mergedHistory = LinkedHashMap<String, DayHistory>()
        val allHistDates = (primary.dailyHistory.keys + secondary.dailyHistory.keys).sorted()
        allHistDates.forEach { d ->
            val h1 = primary.dailyHistory[d]
            val h2 = secondary.dailyHistory[d]
            val mergedSms = LinkedHashMap<String, String>()
            h2?.smsComments?.forEach { (k, v) -> if (v.isNotBlank()) mergedSms[k] = v }
            h1?.smsComments?.forEach { (k, v) -> if (v.isNotBlank()) mergedSms[k] = v }
            val mergedLog = ((h1?.completedLog ?: emptyList()) + (h2?.completedLog ?: emptyList())).distinct()
            mergedHistory[d] = DayHistory(smsComments = mergedSms, completedLog = mergedLog)
        }

        // Merge dailyTestRecords by id per date
        val mergedTests = LinkedHashMap<String, List<TestRecordEntry>>()
        val allTestDates = (primary.dailyTestRecords.keys + secondary.dailyTestRecords.keys).sorted()
        allTestDates.forEach { d ->
            val tById = LinkedHashMap<String, TestRecordEntry>()
            (primary.dailyTestRecords[d].orEmpty() + secondary.dailyTestRecords[d].orEmpty()).forEach { rec ->
                val prev = tById[rec.id]
                if (prev == null || rec.timestamp > prev.timestamp) tById[rec.id] = rec
            }
            mergedTests[d] = tById.values.sortedByDescending { it.timestamp }
        }

        // Merge routine reminders keeping primary metadata & unioning unique items
        val routinesById = LinkedHashMap<String, RoutineReminder>()
        primary.routineReminders.forEach { routinesById[it.id] = it }
        secondary.routineReminders.forEach { r -> if (!routinesById.containsKey(r.id)) routinesById[r.id] = r }

        // Merge dailyRoutineDoneByDate (OR)
        val mergedRoutineDone = LinkedHashMap<String, Map<String, Boolean>>()
        val allRoutineDates = (primary.dailyRoutineDoneByDate.keys + secondary.dailyRoutineDoneByDate.keys).sorted()
        allRoutineDates.forEach { d ->
            val r1 = primary.dailyRoutineDoneByDate[d].orEmpty()
            val r2 = secondary.dailyRoutineDoneByDate[d].orEmpty()
            val inner = LinkedHashMap<String, Boolean>()
            (r1.keys + r2.keys).forEach { rid ->
                inner[rid] = (r1[rid] == true) || (r2[rid] == true)
            }
            mergedRoutineDone[d] = inner
        }

        // Merge dailyTaskTemplates by id
        val templatesById = LinkedHashMap<String, DailyTaskTemplate>()
        (primary.dailyTaskTemplates + secondary.dailyTaskTemplates).forEach { tpl ->
            if (!templatesById.containsKey(tpl.id)) {
                templatesById[tpl.id] = tpl
            }
        }

        // Merge dailyTasksByDate by date and task id (OR done flag so completed tasks are never lost)
        val mergedDailyTasks = LinkedHashMap<String, List<DailyTaskItem>>()
        val allTaskDates = (primary.dailyTasksByDate.keys + secondary.dailyTasksByDate.keys).sorted()
        allTaskDates.forEach { d ->
            val byTaskId = LinkedHashMap<String, DailyTaskItem>()
            (primary.dailyTasksByDate[d].orEmpty() + secondary.dailyTasksByDate[d].orEmpty()).forEach { t ->
                val prev = byTaskId[t.id]
                if (prev == null) {
                    byTaskId[t.id] = t
                } else {
                    byTaskId[t.id] = prev.copy(
                        title = prev.title.ifBlank { t.title },
                        done = prev.done || t.done
                    )
                }
            }
            if (byTaskId.isNotEmpty()) {
                mergedDailyTasks[d] = byTaskId.values.toList()
            }
        }

        // Merge dismissedAutoTaskIdsByDate (union per date)
        val mergedDismissed = LinkedHashMap<String, List<String>>()
        val allDismissDates = (primary.dismissedAutoTaskIdsByDate.keys + secondary.dismissedAutoTaskIdsByDate.keys).sorted()
        allDismissDates.forEach { d ->
            val union = (primary.dismissedAutoTaskIdsByDate[d].orEmpty() + secondary.dismissedAutoTaskIdsByDate[d].orEmpty()).distinct()
            if (union.isNotEmpty()) mergedDismissed[d] = union
        }

        val mergedProfile = primary.profile.copy(
            name = primary.profile.name.ifBlank { secondary.profile.name },
            photo = primary.profile.photo.ifBlank { secondary.profile.photo }
        )

        val mergedUpdatedAt = maxOf(local.updatedAt, remote.updatedAt, System.currentTimeMillis())
        return primary.copy(
            profile = mergedProfile,
            subjects = mergedSubjectsMap.values.toList(),
            dailyTaskTemplates = templatesById.values.toList(),
            dailyTasksByDate = mergedDailyTasks,
            dismissedAutoTaskIdsByDate = mergedDismissed,
            notes = mergedNotes,
            notesTasks = tasksById.values.sortedByDescending { it.createdAt },
            dailyStudySec = mergedStudy,
            dailyStudyUpdatedAt = mergedStudyUpdatedAt,
            dailyHistory = mergedHistory,
            dailyTestRecords = mergedTests,
            routineReminders = routinesById.values.toList(),
            dailyRoutineDoneByDate = mergedRoutineDone,
            updatedAt = mergedUpdatedAt
        )
    }

    fun mergeChatStates(localState: ChatState, remoteState: ChatState): ChatState {
        val effectiveClearedAt = maxOf(localState.clearedAt, remoteState.clearedAt)
        val mergedDeletedIds = localState.deletedMessageIds + remoteState.deletedMessageIds
        val byId = linkedMapOf<String, ChatMessage>()
        val addMsg: (ChatMessage) -> Unit = { m ->
            if ((effectiveClearedAt > 0L && m.sentAt <= effectiveClearedAt) || m.id in mergedDeletedIds) {
                // Skip messages deleted individually or sent before/at latest chat reset
            } else {
                val existing = byId[m.id]
                if (existing == null) {
                    byId[m.id] = m
                } else {
                    byId[m.id] = existing.copy(
                        sender = m.sender.ifBlank { existing.sender },
                        text = when {
                            m.edited -> m.text
                            existing.edited -> existing.text
                            else -> m.text.ifBlank { existing.text }
                        },
                        photo = m.photo.ifBlank { existing.photo },
                        attachment = m.attachment ?: existing.attachment,
                        replyTo = m.replyTo ?: existing.replyTo,
                        time = m.time.ifBlank { existing.time },
                        sentAt = if (existing.sentAt > 0L) existing.sentAt else m.sentAt,
                        marked = m.marked,
                        edited = existing.edited || m.edited,
                        editedAt = m.editedAt.ifBlank { existing.editedAt },
                        sentToServer = existing.sentToServer || m.sentToServer || existing.delivered || m.delivered || existing.seen || m.seen,
                        delivered = existing.delivered || m.delivered || existing.seen || m.seen,
                        deliveredAt = when {
                            existing.deliveredAt > 0L && m.deliveredAt > 0L -> minOf(existing.deliveredAt, m.deliveredAt)
                            existing.deliveredAt > 0L -> existing.deliveredAt
                            else -> m.deliveredAt
                        },
                        seen = existing.seen || m.seen
                    )
                }
            }
        }
        localState.messages.forEach(addMsg)
        remoteState.messages.forEach(addMsg)

        fun mergeNotifs(a: List<ChatNotification>?, b: List<ChatNotification>?): List<ChatNotification> {
            val seen = HashSet<String>()
            val out = mutableListOf<ChatNotification>()
            (a.orEmpty() + b.orEmpty()).forEach { n ->
                if (seen.add(n.id)) out.add(n)
            }
            return out.take(50)
        }

        val mergedNotifications = when {
            localState.clearedAt > remoteState.clearedAt -> localState.notifications
            remoteState.clearedAt > localState.clearedAt -> remoteState.notifications
            else -> mapOf(
                AuthCredentials.USER_RAHUL to mergeNotifs(
                    remoteState.notifications[AuthCredentials.USER_RAHUL],
                    localState.notifications[AuthCredentials.USER_RAHUL]
                ),
                AuthCredentials.USER_AKSHANSHI to mergeNotifs(
                    remoteState.notifications[AuthCredentials.USER_AKSHANSHI],
                    localState.notifications[AuthCredentials.USER_AKSHANSHI]
                )
            )
        }

        return ChatState(
            messages = byId.values.toList(),
            notifications = mergedNotifications,
            deletedMessageIds = mergedDeletedIds,
            clearedAt = effectiveClearedAt,
            updatedAt = maxOf(localState.updatedAt, remoteState.updatedAt)
        )
    }

    fun callSignalToJson(signal: CallSignal): JSONObject {
        return JSONObject().apply {
            put("callId", signal.callId)
            put("caller", signal.caller)
            put("callee", signal.callee)
            put("mode", signal.mode.wireValue)
            put("status", signal.status.wireValue)
            put("createdAt", signal.createdAt)
            put("acceptedAt", signal.acceptedAt)
            put("updatedAt", signal.updatedAt)
            put("deliveredAt", signal.deliveredAt)
        }
    }

    fun callSignalFromJson(raw: JSONObject?): CallSignal? {
        if (raw == null) return null
        val callId = raw.optString("callId").trim()
        val caller = raw.optString("caller").trim()
        val callee = raw.optString("callee").trim()
        if (callId.isBlank() || caller.isBlank() || callee.isBlank()) return null
        return CallSignal(
            callId = callId,
            caller = caller,
            callee = callee,
            mode = CallMode.fromWire(raw.optString("mode")),
            status = CallSignalStatus.fromWire(raw.optString("status")),
            createdAt = raw.optLong("createdAt", 0L),
            acceptedAt = raw.optLong("acceptedAt", 0L),
            updatedAt = raw.optLong("updatedAt", 0L),
            deliveredAt = raw.optLong("deliveredAt", 0L)
        )
    }

    fun authConfigToJson(config: AuthConfig): JSONObject {
        return JSONObject().apply {
            put("rahulPassword", config.rahulPassword)
            put("akshanshiPassword", config.akshanshiPassword)
            put("rahulCustom", config.rahulCustom)
            put("akshanshiCustom", config.akshanshiCustom)
            put("masterPassword", config.masterPassword)
            put("masterPasswordCustom", config.masterPasswordCustom)
            put("rahulMasterPassword", config.rahulMasterPassword)
            put("rahulMasterCustom", config.rahulMasterCustom)
            put("akshanshiMasterPassword", config.akshanshiMasterPassword)
            put("akshanshiMasterCustom", config.akshanshiMasterCustom)
            put("masterLockPassword", config.masterLockPassword)
            put("masterLockCustom", config.masterLockCustom)
            put("adminMasterLoginEnabled", config.adminMasterLoginEnabled)
            put("userChatNotificationsDisabled", config.userChatNotificationsDisabled)
            put("motivationEnabled", config.motivationEnabled)
            put("motivationIntervalMinutes", config.motivationIntervalMinutes.coerceIn(30, 1440))
            put("motivationQuotes", JSONArray().apply {
                config.motivationQuotes.filter { it.isNotBlank() }.take(30).forEach { put(it.trim()) }
            })
            put("updatedAt", config.updatedAt)
        }
    }

    fun authConfigFromJson(raw: JSONObject?): AuthConfig? {
        if (raw == null) return null
        val rahulRaw = raw.optString("rahulPassword", "").trim()
        val akshanshiRaw = raw.optString("akshanshiPassword", "").trim()
        val rahulCustom = if (raw.has("rahulCustom")) {
            raw.optBoolean("rahulCustom", false) && rahulRaw.isNotEmpty()
        } else {
            rahulRaw.isNotEmpty() && rahulRaw != AuthCredentials.legacyDefaultPasswordOf(AuthCredentials.USER_RAHUL)
        }
        val akshanshiCustom = if (raw.has("akshanshiCustom")) {
            raw.optBoolean("akshanshiCustom", false) && akshanshiRaw.isNotEmpty()
        } else {
            akshanshiRaw.isNotEmpty() && akshanshiRaw != AuthCredentials.legacyDefaultPasswordOf(AuthCredentials.USER_AKSHANSHI)
        }
        val rawMaster = raw.optString("masterPassword", "").trim()
        val masterCustom = raw.optBoolean("masterPasswordCustom", false) && rawMaster.isNotEmpty()
        val resolvedMaster = if (masterCustom) rawMaster else AuthCredentials.DEFAULT_USER_LOGIN_PASSWORD

        val rawRahulMaster = raw.optString("rahulMasterPassword", "").trim()
        val rahulMasterCustom = raw.optBoolean("rahulMasterCustom", false) && rawRahulMaster.isNotEmpty()
        val resolvedRahulMaster = if (rahulMasterCustom) rawRahulMaster else AuthCredentials.DEFAULT_RAHUL_MASTER_PASSWORD

        val rawAkshanshiMaster = raw.optString("akshanshiMasterPassword", "").trim()
        val akshanshiMasterCustom = raw.optBoolean("akshanshiMasterCustom", false) && rawAkshanshiMaster.isNotEmpty()
        val resolvedAkshanshiMaster = if (akshanshiMasterCustom) rawAkshanshiMaster else AuthCredentials.DEFAULT_AKSHANSHI_MASTER_PASSWORD

        val rawMasterLock = raw.optString("masterLockPassword", "").trim()
        val masterLockCustom = raw.optBoolean("masterLockCustom", false) && rawMasterLock.isNotEmpty()
        val resolvedMasterLock = if (masterLockCustom) rawMasterLock else AuthCredentials.MASTER_PIN

        val parsedQuotes = buildList {
            val arr = raw.optJSONArray("motivationQuotes")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val q = arr.optString(i, "").trim()
                    if (q.isNotEmpty()) add(q)
                }
            }
        }.ifEmpty { AuthConfig.DEFAULT_MOTIVATION_QUOTES }

        return AuthConfig(
            rahulPassword = if (rahulCustom) rahulRaw else "",
            akshanshiPassword = if (akshanshiCustom) akshanshiRaw else "",
            rahulCustom = rahulCustom,
            akshanshiCustom = akshanshiCustom,
            masterPassword = resolvedMaster,
            masterPasswordCustom = masterCustom,
            rahulMasterPassword = resolvedRahulMaster,
            rahulMasterCustom = rahulMasterCustom,
            akshanshiMasterPassword = resolvedAkshanshiMaster,
            akshanshiMasterCustom = akshanshiMasterCustom,
            masterLockPassword = resolvedMasterLock,
            masterLockCustom = masterLockCustom,
            adminMasterLoginEnabled = raw.optBoolean("adminMasterLoginEnabled", true),
            userChatNotificationsDisabled = raw.optBoolean("userChatNotificationsDisabled", false),
            motivationEnabled = raw.optBoolean("motivationEnabled", true),
            motivationIntervalMinutes = raw.optInt("motivationIntervalMinutes", 180).coerceIn(30, 1440),
            motivationQuotes = parsedQuotes,
            updatedAt = raw.optLong("updatedAt", 0L)
        )
    }

    fun fullBackupToJson(bundle: FullBackupBundle): JSONObject {
        return JSONObject().apply {
            put("backupVersion", bundle.backupVersion)
            put("exportedAt", bundle.exportedAt)
            put("exportedBy", bundle.exportedBy)
            put("cloudSyncId", bundle.cloudSyncId)
            put("planner", plannerToJson(bundle.planner))
            if (bundle.chat != null) {
                put("chat", chatToJson(bundle.chat))
            }
        }
    }

    fun fullBackupFromJson(raw: JSONObject?, fallbackUser: String): FullBackupBundle? {
        if (raw == null) return null
        val plannerObj = raw.optJSONObject("planner")
        return if (plannerObj != null) {
            val chatObj = raw.optJSONObject("chat")
            FullBackupBundle(
                backupVersion = raw.optInt("backupVersion", 2),
                exportedAt = raw.optLong("exportedAt", 0L),
                exportedBy = raw.optString("exportedBy", fallbackUser).ifBlank { fallbackUser },
                cloudSyncId = raw.optString("cloudSyncId", ""),
                planner = plannerFromJson(plannerObj, fallbackUser),
                chat = chatObj?.let { chatFromJson(it) }
            )
        } else if (raw.has("subjects") || raw.has("notes") || raw.has("notesTasks") || raw.has("dailyStudySec")) {
            // Backwards compatible with legacy planner-only JSON exports
            FullBackupBundle(
                backupVersion = 1,
                exportedAt = raw.optLong("updatedAt", 0L),
                exportedBy = raw.optString("owner", fallbackUser).ifBlank { fallbackUser },
                planner = plannerFromJson(raw, fallbackUser),
                chat = null
            )
        } else {
            null
        }
    }

    fun adminSystemBackupToJson(bundle: AdminSystemBackupBundle): JSONObject {
        return JSONObject().apply {
            put("backupVersion", bundle.backupVersion)
            put("bundleType", bundle.bundleType)
            put("exportedAt", bundle.exportedAt)
            put("exportedBy", bundle.exportedBy)
            put("cloudSyncId", bundle.cloudSyncId)
            put("planner", plannerToJson(bundle.adminPlanner))
            put("adminPlanner", plannerToJson(bundle.adminPlanner))
            put("userPlanner", plannerToJson(bundle.userPlanner))
            if (bundle.chat != null) {
                put("chat", chatToJson(bundle.chat))
            }
            if (bundle.authConfig != null) {
                put("authConfig", authConfigToJson(bundle.authConfig))
            }
        }
    }

    fun adminSystemBackupFromJson(raw: JSONObject?): AdminSystemBackupBundle? {
        if (raw == null) return null
        val adminObj = raw.optJSONObject("adminPlanner")
        val userObj = raw.optJSONObject("userPlanner")
        if (adminObj == null || userObj == null) return null
        val chatObj = raw.optJSONObject("chat")
        val authObj = raw.optJSONObject("authConfig")
        return AdminSystemBackupBundle(
            backupVersion = raw.optInt("backupVersion", 3),
            bundleType = raw.optString("bundleType", "admin_system_all_users"),
            exportedAt = raw.optLong("exportedAt", 0L),
            exportedBy = raw.optString("exportedBy", AuthCredentials.USER_RAHUL).ifBlank { AuthCredentials.USER_RAHUL },
            cloudSyncId = raw.optString("cloudSyncId", ""),
            adminPlanner = plannerFromJson(adminObj, AuthCredentials.USER_RAHUL).copy(owner = AuthCredentials.USER_RAHUL),
            userPlanner = plannerFromJson(userObj, AuthCredentials.USER_AKSHANSHI).copy(owner = AuthCredentials.USER_AKSHANSHI),
            chat = chatObj?.let { chatFromJson(it) },
            authConfig = authObj?.let { authConfigFromJson(it) }
        )
    }

    fun appUpdateGateToJson(gate: AppUpdateGateConfig): JSONObject {
        return JSONObject().apply {
            put("minSupportedVersionCode", gate.minSupportedVersionCode)
            put("latestVersionCode", gate.latestVersionCode)
            put("latestVersionName", gate.latestVersionName)
            put("downloadUrl", gate.downloadUrl)
            put("message", gate.message)
            put("forceUpdate", gate.forceUpdate)
        }
    }

    fun appUpdateGateFromJson(raw: JSONObject?): AppUpdateGateConfig? {
        if (raw == null) return null
        return AppUpdateGateConfig(
            minSupportedVersionCode = raw.optInt("minSupportedVersionCode", 0),
            latestVersionCode = raw.optInt("latestVersionCode", 0),
            latestVersionName = raw.optString("latestVersionName", "").trim(),
            downloadUrl = raw.optString("downloadUrl", "").trim().ifBlank { AppUpdateGateConfig.DEFAULT_RELEASE_URL },
            message = raw.optString("message", "").trim(),
            forceUpdate = raw.optBoolean("forceUpdate", false)
        )
    }
}

data class StudyChartPoint(
    val label: String,
    val dateIso: String,
    val seconds: Long,
    val completedCount: Int = 0
)

data class SubjectStudySeries(
    val subjectId: String,
    val subjectName: String,
    val isActiveOnDashboard: Boolean,
    val completedClasses: Int,
    val totalClasses: Int,
    val selectedDaySec: Long,
    val weeklyTotalSec: Long,
    val dailySeconds: List<Long>
)

data class DashboardLineGraphData(
    val dateLabels: List<String>,
    val dateIsos: List<String>,
    val totalDailySeconds: List<Long>,
    val subjectSeries: List<SubjectStudySeries>
)

data class OverallSyllabusProgress(
    val completedPercent: Int,
    val remainingPercent: Int,
    val completedUnits: Int,
    val totalUnits: Int
)

object StudyAnalytics {
    fun overallSyllabusProgress(subjects: List<SubjectItem>): OverallSyllabusProgress {
        if (subjects.isEmpty()) {
            return OverallSyllabusProgress(
                completedPercent = 0,
                remainingPercent = 100,
                completedUnits = 0,
                totalUnits = 0
            )
        }
        val totalSteps = subjects.sumOf { (it.totalClasses * 3).coerceAtLeast(0) }
        val doneSteps = subjects.sumOf { sub ->
            sub.classSteps.take(sub.totalClasses).sumOf { row ->
                (0..2).count { idx -> row.getOrElse(idx) { false } }
            }
        }
        val completedUnits = subjects.sumOf { it.completedClassesCount() }
        val totalUnits = subjects.sumOf { it.totalClasses.coerceAtLeast(0) }
        val completedPct = if (totalSteps > 0) ((doneSteps * 100.0) / totalSteps).toInt().coerceIn(0, 100) else 0
        val remainingPct = (100 - completedPct).coerceIn(0, 100)
        return OverallSyllabusProgress(
            completedPercent = completedPct,
            remainingPercent = remainingPct,
            completedUnits = completedUnits,
            totalUnits = totalUnits
        )
    }

    fun completedUnitsForDate(data: PlannerAppData, dateIso: String): Int {
        val logCount = (data.dailyHistory[dateIso]?.completedLog ?: emptyList())
            .count { !it.startsWith("Task Done:") }
        val testCount = (data.dailyTestRecords[dateIso] ?: emptyList()).size
        return logCount + testCount
    }

    fun weeklyPoints(data: PlannerAppData, endDateIso: String = PlannerFormatting.todayIso()): List<StudyChartPoint> {
        val endCal = parseIsoDate(endDateIso) ?: PlannerFormatting.istCalendar()
        val dayFmt = SimpleDateFormat("EEE", Locale.US).apply {
            timeZone = PlannerFormatting.IST_TIMEZONE
        }
        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = PlannerFormatting.IST_TIMEZONE
        }
        return buildList {
            for (offset in -6..0) {
                val cal = (endCal.clone() as java.util.Calendar).apply {
                    add(java.util.Calendar.DAY_OF_MONTH, offset)
                }
                val iso = isoFmt.format(cal.time)
                val sec = (data.dailyStudySec[iso] ?: emptyMap()).values.sum().coerceAtLeast(0L)
                val doneCount = completedUnitsForDate(data, iso)
                add(
                    StudyChartPoint(
                        label = dayFmt.format(cal.time),
                        dateIso = iso,
                        seconds = sec,
                        completedCount = doneCount
                    )
                )
            }
        }
    }

    fun monthlyPoints(data: PlannerAppData, year: Int, monthZeroBased: Int): List<StudyChartPoint> {
        val monthCal = PlannerFormatting.istCalendar().apply {
            set(java.util.Calendar.YEAR, year)
            set(java.util.Calendar.MONTH, monthZeroBased.coerceIn(0, 11))
            set(java.util.Calendar.DAY_OF_MONTH, 1)
        }
        val daysInMonth = monthCal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
        return buildList {
            for (day in 1..daysInMonth) {
                val iso = String.format(Locale.US, "%04d-%02d-%02d", year, monthZeroBased + 1, day)
                val sec = (data.dailyStudySec[iso] ?: emptyMap()).values.sum().coerceAtLeast(0L)
                val doneCount = completedUnitsForDate(data, iso)
                add(
                    StudyChartPoint(
                        label = day.toString(),
                        dateIso = iso,
                        seconds = sec,
                        completedCount = doneCount
                    )
                )
            }
        }
    }

    fun dashboardLineGraphData(
        data: PlannerAppData,
        endDateIso: String = PlannerFormatting.todayIso()
    ): DashboardLineGraphData {
        val week = weeklyPoints(data, endDateIso)
        val dateLabels = week.map { it.label }
        val dateIsos = week.map { it.dateIso }

        val activeSubjects = data.subjects.filter { it.isActiveOnDashboard }
        val targetSubjects = if (activeSubjects.isNotEmpty()) {
            activeSubjects
        } else {
            val studiedIds = dateIsos.flatMap { iso ->
                data.dailyStudySec[iso]?.filterValues { it > 0L }?.keys.orEmpty()
            }.toSet()
            val studied = data.subjects.filter { it.id in studiedIds }
            if (studied.isNotEmpty()) studied else data.subjects.take(4)
        }

        val baseSeries = targetSubjects.map { sub ->
            val dailySecs = dateIsos.map { iso ->
                (data.dailyStudySec[iso]?.get(sub.id) ?: 0L).coerceAtLeast(0L)
            }
            SubjectStudySeries(
                subjectId = sub.id,
                subjectName = sub.name,
                isActiveOnDashboard = sub.isActiveOnDashboard,
                completedClasses = sub.completedClassesCount(),
                totalClasses = sub.totalClasses,
                selectedDaySec = (data.dailyStudySec[endDateIso]?.get(sub.id) ?: 0L).coerceAtLeast(0L),
                weeklyTotalSec = dailySecs.sum(),
                dailySeconds = dailySecs
            )
        }

        val blankDailySecs = dateIsos.map { iso ->
            (data.dailyStudySec[iso]?.get(DefaultCivilData.BLANK_STUDY_KEY) ?: 0L).coerceAtLeast(0L)
        }
        val blankWeeklySum = blankDailySecs.sum()
        val series = if (blankWeeklySum > 0L) {
            baseSeries + SubjectStudySeries(
                subjectId = DefaultCivilData.BLANK_STUDY_KEY,
                subjectName = "⏱️ Blank (Other)",
                isActiveOnDashboard = false,
                completedClasses = 0,
                totalClasses = 0,
                selectedDaySec = (data.dailyStudySec[endDateIso]?.get(DefaultCivilData.BLANK_STUDY_KEY) ?: 0L).coerceAtLeast(0L),
                weeklyTotalSec = blankWeeklySum,
                dailySeconds = blankDailySecs
            )
        } else {
            baseSeries
        }

        return DashboardLineGraphData(
            dateLabels = dateLabels,
            dateIsos = dateIsos,
            totalDailySeconds = week.map { it.seconds },
            subjectSeries = series
        )
    }

    private fun parseIsoDate(dateIso: String): java.util.Calendar? {
        val parts = dateIso.split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull()?.minus(1) ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        return PlannerFormatting.istCalendar().apply {
            set(y, m.coerceIn(0, 11), d.coerceIn(1, 31), 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
    }

    fun buildDayReportText(data: PlannerAppData, dateIso: String, ownerName: String = data.owner): String {
        val secMap = data.dailyStudySec[dateIso].orEmpty()
        val totalSec = secMap.values.sum()
        val subNames = data.subjects.associate { it.id to it.name }
        val hist = data.dailyHistory[dateIso]
        val completedLog = (hist?.completedLog ?: emptyList()).filter { !it.startsWith("⏰ ") }
        val tests = data.dailyTestRecords[dateIso].orEmpty()
        val (routineDone, routineTotal) = data.routineCompletionCountsFor(dateIso)

        val sb = StringBuilder()
        sb.appendLine("📊 *AKSARA Daily Study Report*")
        sb.appendLine("👤 $ownerName")
        sb.appendLine("📅 Date: $dateIso")
        sb.appendLine("⏱️ Total Studied: ${PlannerFormatting.formatHMS(totalSec)}")
        sb.appendLine("🎯 Daily Target: ${formatTargetHours(data.dailyTargetHours)}")
        if (routineTotal > 0) {
            sb.appendLine("⏰ Routines Done: $routineDone/$routineTotal")
        }
        if (secMap.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("📚 *Subject Breakdown:*")
            secMap.entries.sortedByDescending { it.value }.forEach { (sid, sec) ->
                if (sec > 0L) {
                    val label = if (sid == DefaultCivilData.BLANK_STUDY_KEY) "No Subject" else (subNames[sid] ?: sid)
                    sb.appendLine("• $label: ${PlannerFormatting.formatHMS(sec)}")
                }
            }
        }
        if (completedLog.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("✅ *Completed (${completedLog.size}):*")
            completedLog.take(15).forEach { sb.appendLine("• $it") }
            if (completedLog.size > 15) sb.appendLine("• +${completedLog.size - 15} more")
        }
        if (tests.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("🏆 *Test Scores:*")
            tests.forEach { t ->
                sb.appendLine("• ${t.title}: ✅${t.correctCount} ❌${t.wrongCount} ⏭️${t.skippedCount} (${t.accuracyPercent()}%)")
            }
        }
        sb.appendLine()
        sb.append("— Shared via AKSARA")
        return sb.toString()
    }

    fun buildWeekReportText(data: PlannerAppData, endDateIso: String, ownerName: String = data.owner): String {
        val points = weeklyPoints(data, endDateIso)
        val totalSec = points.sumOf { it.seconds }
        val totalDone = points.sumOf { it.completedCount }
        val activeDays = points.count { it.seconds > 0L || it.completedCount > 0 }
        val avgSec = if (activeDays > 0) totalSec / activeDays else 0L
        val startIso = points.firstOrNull()?.dateIso ?: endDateIso
        val lastIso = points.lastOrNull()?.dateIso ?: endDateIso

        val sb = StringBuilder()
        sb.appendLine("📊 *AKSARA Weekly Study Report*")
        sb.appendLine("👤 $ownerName")
        sb.appendLine("🗓️ Range: $startIso to $lastIso")
        sb.appendLine("⏱️ Total Time: ${PlannerFormatting.formatHMS(totalSec)}")
        sb.appendLine("📈 Active Days: $activeDays/7 | Avg: ${PlannerFormatting.formatHMS(avgSec)}/day")
        sb.appendLine("✅ Completed Items: $totalDone")
        sb.appendLine()
        sb.appendLine("📅 *Day-by-Day:*")
        points.forEach { pt ->
            sb.appendLine("• ${pt.label} (${pt.dateIso.takeLast(2)}): ${PlannerFormatting.formatHMS(pt.seconds)} | ${pt.completedCount} done")
        }
        sb.appendLine()
        sb.append("— Shared via AKSARA")
        return sb.toString()
    }

    fun buildMonthReportText(
        data: PlannerAppData,
        year: Int,
        monthZeroBased: Int,
        monthTitle: String,
        ownerName: String = data.owner
    ): String {
        val points = monthlyPoints(data, year, monthZeroBased)
        val totalSec = points.sumOf { it.seconds }
        val totalDone = points.sumOf { it.completedCount }
        val activeDays = points.count { it.seconds > 0L || it.completedCount > 0 }
        val avgSec = if (activeDays > 0) totalSec / activeDays else 0L
        val bestDay = points.maxByOrNull { it.seconds }
        val bestComp = points.maxByOrNull { it.completedCount }

        val sb = StringBuilder()
        sb.appendLine("📊 *AKSARA Monthly Study Report*")
        sb.appendLine("👤 $ownerName")
        sb.appendLine("🗓️ Month: $monthTitle $year")
        sb.appendLine("⏱️ Total Time: ${PlannerFormatting.formatHMS(totalSec)}")
        sb.appendLine("📈 Active Days: $activeDays/${points.size} | Avg: ${PlannerFormatting.formatHMS(avgSec)}/day")
        sb.appendLine("✅ Completed Items: $totalDone")
        if (bestDay != null && bestDay.seconds > 0L) {
            sb.appendLine("🏅 Best Study Day: ${bestDay.dateIso} (${PlannerFormatting.formatHMS(bestDay.seconds)})")
        }
        if (bestComp != null && bestComp.completedCount > 0) {
            sb.appendLine("🎯 Best Completion Day: ${bestComp.dateIso} (${bestComp.completedCount} items)")
        }
        val activeList = points.filter { it.seconds > 0L || it.completedCount > 0 }
        if (activeList.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("📅 *Active Days Summary:*")
            activeList.take(31).forEach { pt ->
                sb.appendLine("• ${pt.dateIso.takeLast(2)}: ${PlannerFormatting.formatHMS(pt.seconds)} | ${pt.completedCount} done")
            }
        }
        sb.appendLine()
        sb.append("— Shared via AKSARA")
        return sb.toString()
    }

    private fun formatTargetHours(hours: Double): String {
        return if (hours % 1.0 == 0.0) "${hours.toInt()}h" else String.format(Locale.US, "%.1fh", hours)
    }
}

object StudyTaskPlanner {
    private const val AUTO_PREFIX = "auto_cls_"
    private const val AUTO_STEP_PREFIX = "auto_step_"

    data class AutoStepRef(
        val subjectId: String,
        val classNumber: Int,
        val stepIdx: Int
    )

    fun autoTaskId(subjectId: String, classNumber: Int): String = "$AUTO_PREFIX${subjectId}_$classNumber"

    fun autoStepTaskId(subjectId: String, classNumber: Int, stepIdx: Int): String =
        "$AUTO_STEP_PREFIX${subjectId}_${classNumber}_$stepIdx"

    fun isAutoClassTask(taskId: String): Boolean =
        taskId.startsWith(AUTO_PREFIX) || taskId.startsWith(AUTO_STEP_PREFIX)

    fun parseAutoClassTask(taskId: String): Pair<String, Int>? {
        if (!taskId.startsWith(AUTO_PREFIX)) return null
        val rest = taskId.removePrefix(AUTO_PREFIX)
        val lastUnderscore = rest.lastIndexOf('_')
        if (lastUnderscore <= 0) return null
        val subId = rest.substring(0, lastUnderscore)
        val classNum = rest.substring(lastUnderscore + 1).toIntOrNull() ?: return null
        if (classNum <= 0) return null
        return subId to classNum
    }

    fun parseAutoStepTask(taskId: String): AutoStepRef? {
        if (!taskId.startsWith(AUTO_STEP_PREFIX)) return null
        val rest = taskId.removePrefix(AUTO_STEP_PREFIX)
        val lastUnderscore = rest.lastIndexOf('_')
        if (lastUnderscore <= 0) return null
        val stepIdx = rest.substring(lastUnderscore + 1).toIntOrNull() ?: return null
        if (stepIdx !in 0..2) return null
        val subAndClass = rest.substring(0, lastUnderscore)
        val prevUnderscore = subAndClass.lastIndexOf('_')
        if (prevUnderscore <= 0) return null
        val subId = subAndClass.substring(0, prevUnderscore)
        val classNum = subAndClass.substring(prevUnderscore + 1).toIntOrNull() ?: return null
        if (classNum <= 0) return null
        return AutoStepRef(subjectId = subId, classNumber = classNum, stepIdx = stepIdx)
    }

    fun isClassComplete(sub: SubjectItem, zeroBasedIdx: Int): Boolean {
        val steps = sub.classSteps.getOrNull(zeroBasedIdx) ?: return false
        return steps.size >= 3 && steps[0] && steps[1] && steps[2]
    }

    fun nextAutoClassNumber(
        sub: SubjectItem,
        dailyTasksByDate: Map<String, List<DailyTaskItem>>,
        dismissedAutoTaskIdsByDate: Map<String, List<String>>,
        targetDateIso: String
    ): Int? {
        if (sub.totalClasses <= 0 || sub.isFullyComplete()) return null

        // Never advance to next class until the current active class is fully green (all 3 steps done)
        val cIdx = sub.currentClassIdx.coerceIn(0, sub.totalClasses - 1)
        if (!isClassComplete(sub, cIdx)) {
            return cIdx + 1
        }
        val nextIncompleteIdx = sub.firstIncompleteClassIdx(cIdx + 1) ?: return null
        return nextIncompleteIdx + 1
    }

    fun visibleNotesTasks(data: PlannerAppData, dateStr: String): List<NotesTaskItem> {
        return data.notesTasks.filter { task ->
            !task.done || task.completedDateIso.isBlank() || task.completedDateIso == dateStr
        }
    }

    fun completedHistoryNotesTasks(data: PlannerAppData, dateStr: String): List<NotesTaskItem> {
        return data.notesTasks
            .filter { it.done && it.completedDateIso.isNotBlank() && it.completedDateIso != dateStr }
            .sortedWith(compareByDescending<NotesTaskItem> { it.completedDateIso }.thenByDescending { it.createdAt })
    }

    fun ensureTasksForDate(data: PlannerAppData, dateStr: String): PlannerAppData {
        val hasExistingDate = data.dailyTasksByDate.containsKey(dateStr)
        val currentTasks = (data.dailyTasksByDate[dateStr] ?: emptyList()).toMutableList()
        var changed = !hasExistingDate

        // Purge legacy starter static templates so Dashboard shows only Auto tasks
        val legacyStaticIds = setOf("dt_1", "dt_2", "dt_3")
        val cleanedTemplates = data.dailyTaskTemplates.filterNot { it.id in legacyStaticIds }
        if (cleanedTemplates.size != data.dailyTaskTemplates.size) {
            changed = true
        }
        if (currentTasks.removeAll { it.id in legacyStaticIds }) {
            changed = true
        }

        // Keep any custom daily repetition templates if present
        cleanedTemplates.forEach { tpl ->
            if (currentTasks.none { it.id == tpl.id }) {
                currentTasks.add(DailyTaskItem(id = tpl.id, title = tpl.title, done = false))
                changed = true
            }
        }

        // Clean up any legacy single-task entries for active classes now replaced by 3-step tasks
        if (currentTasks.removeAll { it.id.startsWith(AUTO_PREFIX) }) {
            changed = true
        }

        val dismissedForDate = (data.dismissedAutoTaskIdsByDate[dateStr] ?: emptyList()).toSet()
        val subjectById = data.subjects.associateBy { it.id }
        val activeSubs = data.subjects.filter { it.isActiveOnDashboard && !it.isFullyComplete() }
        val activeSubById = activeSubs.associateBy { it.id }
        val targetIdxBySubId = activeSubs.associateNotNull { sub ->
            val targetClassNum = nextAutoClassNumber(
                sub = sub,
                dailyTasksByDate = data.dailyTasksByDate,
                dismissedAutoTaskIdsByDate = data.dismissedAutoTaskIdsByDate,
                targetDateIso = dateStr
            )
            if (targetClassNum != null) sub.id to (targetClassNum - 1) else null
        }

        // Sync existing auto-step tasks for this date:
        // - Keep completed steps checked (done = true) on today's list; they disappear automatically on tomorrow's fresh list.
        // - Remove uncompleted steps if the subject is deleted/inactive or switched to another active unit.
        val iterator = currentTasks.listIterator()
        while (iterator.hasNext()) {
            val item = iterator.next()
            if (!item.id.startsWith(AUTO_STEP_PREFIX)) continue
            val ref = parseAutoStepTask(item.id)
            if (ref == null) {
                iterator.remove()
                changed = true
                continue
            }
            val sub = subjectById[ref.subjectId]
            if (sub == null) {
                iterator.remove()
                changed = true
                continue
            }
            val classZeroIdx = ref.classNumber - 1
            val isStepDone = classZeroIdx in 0 until sub.totalClasses &&
                (sub.classSteps.getOrNull(classZeroIdx)?.getOrElse(ref.stepIdx) { false } == true)

            val unitName = SubjectItem.shortUnitSingularFor(sub.kind)
            val stepLabels = SubjectItem.stepShortLabelsFor(sub.kind)
            val cleanStep = stepLabels[ref.stepIdx].substringAfter(". ").trim()
            val expectedTitle = "${sub.name} — $cleanStep ($unitName #${ref.classNumber})"

            if (isStepDone) {
                if (!item.done || item.title != expectedTitle) {
                    iterator.set(item.copy(done = true, title = expectedTitle))
                    changed = true
                }
            } else {
                val isActiveTarget = activeSubById.containsKey(ref.subjectId) &&
                    targetIdxBySubId[ref.subjectId] == classZeroIdx
                if (!isActiveTarget) {
                    iterator.remove()
                    changed = true
                } else if (item.done || item.title != expectedTitle) {
                    iterator.set(item.copy(done = false, title = expectedTitle))
                    changed = true
                }
            }
        }

        // Add the 3 uncompleted step tasks (Lecture, Notes, PYQ / kind-specific) for each active subject's current unit
        activeSubs.forEach { sub ->
            val targetIdx = targetIdxBySubId[sub.id] ?: return@forEach
            val classNum = targetIdx + 1
            val unitName = SubjectItem.shortUnitSingularFor(sub.kind)
            val stepLabels = SubjectItem.stepShortLabelsFor(sub.kind)
            val steps = sub.classSteps.getOrNull(targetIdx) ?: listOf(false, false, false)

            for (stepIdx in 0..2) {
                val stepDone = steps.getOrElse(stepIdx) { false }
                if (stepDone) continue
                val taskId = autoStepTaskId(sub.id, classNum, stepIdx)
                if (dismissedForDate.contains(taskId)) continue
                val cleanStep = stepLabels[stepIdx].substringAfter(". ").trim()
                val expectedTitle = "${sub.name} — $cleanStep ($unitName #$classNum)"
                val existingIdx = currentTasks.indexOfFirst { it.id == taskId }
                if (existingIdx < 0) {
                    currentTasks.add(DailyTaskItem(id = taskId, title = expectedTitle, done = false))
                    changed = true
                } else if (currentTasks[existingIdx].title != expectedTitle) {
                    currentTasks[existingIdx] = currentTasks[existingIdx].copy(title = expectedTitle)
                    changed = true
                }
            }
        }

        return if (!changed) {
            data
        } else {
            data.copy(
                dailyTaskTemplates = cleanedTemplates,
                dailyTasksByDate = data.dailyTasksByDate + (dateStr to currentTasks)
            )
        }
    }

    private inline fun <T, K : Any, V> Iterable<T>.associateNotNull(transform: (T) -> Pair<K, V>?): Map<K, V> {
        val out = LinkedHashMap<K, V>()
        for (item in this) {
            val pair = transform(item) ?: continue
            out[pair.first] = pair.second
        }
        return out
    }
}

data class DeviceSessionSlot(
    val method: String = DeviceSessionGuard.SLOT_GOOGLE,
    val deviceId: String = "",
    val updatedAt: Long = 0L
)

object DeviceSessionGuard {
    const val SLOT_GOOGLE = "google"
    const val SLOT_MASTER = "admin_master"
    const val SESSION_TTL_MS = 15L * 60L * 1000L

    fun normalizeSlot(method: String): String {
        val m = method.trim().lowercase(Locale.ROOT)
        return if (m.contains("master")) SLOT_MASTER else SLOT_GOOGLE
    }

    fun isSlotAllowed(
        existing: DeviceSessionSlot?,
        incomingDeviceId: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (existing == null || existing.deviceId.isBlank()) return true
        if (existing.deviceId == incomingDeviceId) return true
        return (nowMs - existing.updatedAt) > SESSION_TTL_MS
    }

    fun countActiveSlots(
        slots: Map<String, DeviceSessionSlot>,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        return slots.values.count { it.deviceId.isNotBlank() && (nowMs - it.updatedAt) <= SESSION_TTL_MS }
    }
}
