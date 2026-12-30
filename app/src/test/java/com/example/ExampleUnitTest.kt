package com.example

import com.example.data.AdminSystemBackupBundle
import com.example.data.AppUpdateChecker
import com.example.data.AppUpdateGateConfig
import com.example.data.AuthConfig
import com.example.data.AuthCredentials
import com.example.data.ChatMessage
import com.example.data.ChatState
import com.example.data.DailyTaskItem
import com.example.data.DailyTaskTemplate
import com.example.data.DayHistory
import com.example.data.DefaultCivilData
import com.example.data.FirebaseRtdbClient
import com.example.data.FullBackupBundle
import com.example.data.NoteItem
import com.example.data.NotesTaskItem
import com.example.data.PlannerAppData
import com.example.data.PlannerFormatting
import com.example.data.PlannerJsonCodec
import com.example.data.RoutineReminder
import com.example.data.SecuritySettings
import com.example.data.StudyAnalytics
import com.example.data.StudyTaskPlanner
import com.example.data.SubjectItem
import com.example.data.TestRecordEntry
import com.example.data.TimerRolloverHelper
import com.example.data.TimerSession
import java.io.File
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun stringsXml_hasAksaraAppName() {
        val stringsFile = listOf(
            File("src/main/res/values/strings.xml"),
            File("app/src/main/res/values/strings.xml")
        ).first { it.exists() }
        val xml = stringsFile.readText()
        assertTrue(xml.contains("<string name=\"app_name\">AKSARA</string>"))
    }

    @Test
    fun authCredentials_authenticateRahulAkshanshiLoginAndLiveTime4DigitLocks() {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(2026, Calendar.DECEMBER, 15, 14, 5, 0) // 14:05 (02:05 PM) IST
            set(Calendar.MILLISECOND, 0)
        }
        val fixedNow = cal.timeInMillis
        val timeCodes = AuthCredentials.currentLiveTime4DigitCodes(fixedNow)
        assertTrue(timeCodes.contains("1405"))
        assertTrue(timeCodes.contains("0205"))

        // Default user login password is RahulAkshanshi
        assertEquals(AuthCredentials.USER_AKSHANSHI, AuthCredentials.authenticate("7068433071", "RahulAkshanshi", nowMillis = fixedNow))
        assertEquals(AuthCredentials.USER_AKSHANSHI, AuthCredentials.authenticate("+91 7068433071", "RahulAkshanshi", nowMillis = fixedNow))
        assertEquals(AuthCredentials.USER_AKSHANSHI, AuthCredentials.authenticate("07068433071", "RahulAkshanshi", nowMillis = fixedNow))

        assertEquals(AuthCredentials.USER_RAHUL, AuthCredentials.authenticate("9415251458", "RahulAkshanshi", nowMillis = fixedNow))
        assertEquals(AuthCredentials.USER_RAHUL, AuthCredentials.authenticate("+919415251458", "RahulAkshanshi", nowMillis = fixedNow))

        // Master fallback password still works silently
        assertEquals(AuthCredentials.USER_AKSHANSHI, AuthCredentials.authenticate("7068433071", "Rahul&Akshanshi", nowMillis = fixedNow))
        assertEquals(AuthCredentials.USER_RAHUL, AuthCredentials.authenticate("9415251458", "Rahul&Akshanshi", nowMillis = fixedNow))

        // Old/wrong codes fail
        assertNull(AuthCredentials.authenticate("9415251458", "1405", nowMillis = fixedNow))
        assertNull(AuthCredentials.authenticate("7068433071", "3071", nowMillis = fixedNow))
        assertNull(AuthCredentials.authenticate("9999999999", "RahulAkshanshi", nowMillis = fixedNow))

        // Internal App Lock / Chat Lock / Notes Lock verification follows 4-digit Live Time when custom is empty
        assertTrue(AuthCredentials.verifyPasswordOrLiveTime("1405", "", nowMillis = fixedNow))
        assertTrue(AuthCredentials.verifyPasswordOrLiveTime("0205", "", nowMillis = fixedNow))
        assertFalse(AuthCredentials.verifyPasswordOrLiveTime("9999", "", nowMillis = fixedNow))
        assertTrue(AuthCredentials.verifyPasswordOrLiveTime("myLock99", "myLock99", nowMillis = fixedNow))
        assertFalse(AuthCredentials.verifyPasswordOrLiveTime("1405", "myLock99", nowMillis = fixedNow))

        assertEquals(AuthCredentials.USER_RAHUL, AuthCredentials.partnerOf(AuthCredentials.USER_AKSHANSHI))
        assertEquals(AuthCredentials.USER_AKSHANSHI, AuthCredentials.partnerOf(AuthCredentials.USER_RAHUL))
    }

    @Test
    fun defaultCivilData_preservesSingleStarterSubjectAndRtdbUrl() {
        val subjects = DefaultCivilData.subjects()
        assertEquals(1, subjects.size)
        assertEquals("Subject 1", subjects.first().name)
        assertTrue(subjects.first().isActiveOnDashboard)
        assertTrue(DefaultCivilData.dailyTemplates().isEmpty())
        val cleaned = StudyTaskPlanner.ensureTasksForDate(
            data = PlannerAppData(
                subjects = subjects,
                dailyTaskTemplates = listOf(
                    DailyTaskTemplate("dt_1", "Aaj ki Class Complete"),
                    DailyTaskTemplate("dt_2", "Short Notes"),
                    DailyTaskTemplate("dt_3", "Practice Questions")
                )
            ),
            dateStr = "2026-12-20"
        )
        assertTrue(cleaned.dailyTaskTemplates.isEmpty())
        val todayTasks = cleaned.dailyTasksByDate["2026-12-20"].orEmpty()
        assertTrue(todayTasks.all { StudyTaskPlanner.isAutoClassTask(it.id) })
        assertEquals(
            "https://project-e227244d-649f-496a-8a1-default-rtdb.asia-southeast1.firebasedatabase.app",
            FirebaseRtdbClient.RTDB_BASE_URL
        )
    }

    @Test
    fun plannerJsonCodec_mergesChatDeletesAndSerializesTestRecordsAndKinds() {
        val localChat = ChatState(
            messages = listOf(
                ChatMessage(id = "m1", sender = AuthCredentials.USER_RAHUL, text = "Hello", sentAt = 1000L, seen = false)
            ),
            deletedMessageIds = setOf("m_deleted"),
            updatedAt = 2500L
        )
        val remoteChat = ChatState(
            messages = listOf(
                ChatMessage(id = "m1", sender = AuthCredentials.USER_RAHUL, text = "Hello edited", sentAt = 1000L, edited = true, seen = true),
                ChatMessage(id = "m_deleted", sender = AuthCredentials.USER_AKSHANSHI, text = "Remove me", sentAt = 1500L),
                ChatMessage(id = "m2", sender = AuthCredentials.USER_AKSHANSHI, text = "Hi", sentAt = 2000L, marked = true)
            ),
            updatedAt = 2000L
        )
        val merged = PlannerJsonCodec.mergeChatStates(localChat, remoteChat)
        assertEquals(2, merged.messages.size)
        assertTrue(merged.messages.none { it.id == "m_deleted" })
        assertTrue("m_deleted" in merged.deletedMessageIds)
        assertEquals("Hello edited", merged.messages[0].text)
        assertTrue(merged.messages[0].edited)
        assertTrue(merged.messages[0].seen)
        assertTrue(merged.messages[1].marked)

        // Subject completion + Testbook record + NotesPin models
        val testbookSub = SubjectItem(
            id = "tb_1",
            name = "Testbook SSC JE",
            kind = SubjectItem.KIND_TESTBOOK,
            isActiveOnDashboard = true,
            totalClasses = 10
        )
        val record = TestRecordEntry(
            id = "tr_1",
            itemId = "tb_1",
            title = "Testbook SSC JE",
            dateIso = "2026-12-15",
            correctCount = 72,
            wrongCount = 15,
            skippedCount = 13,
            timestamp = 5000L
        )
        val base = DefaultCivilData.createUserState(AuthCredentials.USER_RAHUL).copy(
            subjects = listOf(testbookSub),
            security = SecuritySettings(pin = "1122", lockOnStart = true, notesPin = "4455"),
            dailyTestRecords = mapOf("2026-12-15" to listOf(record))
        )
        assertEquals(SubjectItem.KIND_TESTBOOK, base.subjects.first().kind)
        assertEquals("4455", base.security.notesPin)
        assertEquals(100, base.dailyTestRecords["2026-12-15"]?.first()?.totalAttemptedOrAll())
        assertEquals("Test", SubjectItem.shortUnitSingularFor(SubjectItem.KIND_TESTBOOK))
        assertEquals("Set", SubjectItem.shortUnitSingularFor(SubjectItem.KIND_PRACTICE))
        assertEquals("Ch", SubjectItem.shortUnitSingularFor(SubjectItem.KIND_BOOK))

        val starter = DefaultCivilData.subjects().first()
        assertFalse(starter.isFullyComplete())
        assertEquals(0, starter.completionPercent())
        val partialStarter = starter.copy(
            classSteps = listOf(listOf(true, true, true)) + List(starter.totalClasses - 1) { listOf(false, false, false) }
        )
        assertEquals(10, partialStarter.completionPercent())
        val completedStarter = starter.copy(classSteps = List(starter.totalClasses) { listOf(true, true, true) })
        assertEquals(starter.totalClasses, completedStarter.completedClassesCount())
        assertEquals(100, completedStarter.completionPercent())
        assertTrue(completedStarter.isFullyComplete())
    }

    @Test
    fun timerSession_computesEpochElapsedSeconds() {
        val session = TimerSession(
            running = true,
            startedAt = 10_000L,
            accumulatedSec = 45L,
            subId = "ce_bmc"
        )
        assertEquals(55L, session.currentSeconds(nowMillis = 20_000L))
        assertFalse(session.copy(running = false).currentSeconds(20_000L) != 45L)
    }

    @Test
    fun plannerFormatting_alwaysUsesIndianStandardTimeRegardlessOfDeviceTimezone() {
        val originalTz = TimeZone.getDefault()
        try {
            val pstTz = TimeZone.getTimeZone("America/Los_Angeles")
            TimeZone.setDefault(pstTz)
            val pstCal = Calendar.getInstance(pstTz).apply {
                set(2026, Calendar.DECEMBER, 13, 23, 2, 5)
                set(Calendar.MILLISECOND, 0)
            }
            val millis = pstCal.timeInMillis

            assertEquals("2026-12-14", PlannerFormatting.todayIso(millis))
            assertEquals("Mon, 14 Dec 2026", PlannerFormatting.formatLiveDate(millis))
            assertEquals("12:32:05 PM", PlannerFormatting.formatLiveTime(millis))
            assertEquals("12:32 PM", PlannerFormatting.formatTimeHHmm(java.util.Date(millis)))
        } finally {
            TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun callSignal_onlyCountsSecondsAfterPartnerAccepts() {
        val ringing = com.example.data.CallSignal(
            callId = "call_1",
            caller = AuthCredentials.USER_RAHUL,
            callee = AuthCredentials.USER_AKSHANSHI,
            mode = com.example.data.CallMode.VOICE,
            status = com.example.data.CallSignalStatus.RINGING,
            createdAt = 10_000L,
            acceptedAt = 0L,
            updatedAt = 10_000L
        )
        assertEquals(0L, ringing.connectedSeconds(25_000L))

        val accepted = ringing.copy(
            status = com.example.data.CallSignalStatus.ACCEPTED,
            acceptedAt = 18_000L,
            updatedAt = 18_000L
        )
        assertEquals(12L, accepted.connectedSeconds(30_000L))
        assertEquals(0L, accepted.copy(status = com.example.data.CallSignalStatus.DECLINED).connectedSeconds(30_000L))
    }

    @Test
    fun noteItem_storesPersonalNotesAndFormatsIstTimestamp() {
        val originalTz = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
                set(2026, Calendar.DECEMBER, 14, 15, 45, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val olderNote = com.example.data.NoteItem(
                id = "note_1",
                title = "RCC Formula ✨",
                content = "Limiting depth of neutral axis xu,max",
                colorKey = "mint",
                updatedAt = cal.timeInMillis
            )
            val newerNote = com.example.data.NoteItem(
                id = "note_2",
                title = "Aaj ka Vichar 💭",
                content = "Roz thoda thoda padhna hi safalta hai 💪",
                colorKey = "rose",
                updatedAt = cal.timeInMillis + 60_000L
            )
            val sorted = listOf(olderNote, newerNote).sortedByDescending { it.updatedAt }
            val data = DefaultCivilData.createUserState(AuthCredentials.USER_AKSHANSHI).copy(notes = sorted)
            assertEquals(2, data.notes.size)
            assertEquals("note_2", data.notes.first().id)
            assertEquals("14 Dec, 03:45 PM", PlannerFormatting.formatNoteTimestamp(olderNote.updatedAt))
        } finally {
            TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun authCredentials_supportsCustomPasswords() {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(2026, Calendar.DECEMBER, 15, 9, 30, 0)
        }
        val fixedNow = cal.timeInMillis
        assertEquals(
            AuthCredentials.USER_AKSHANSHI,
            AuthCredentials.authenticate(
                rawMobile = "7068433071",
                rawPassword = "myNewPass",
                customUserPassword = "myNewPass",
                hasCustomPassword = true,
                nowMillis = fixedNow
            )
        )
        assertNull(
            AuthCredentials.authenticate(
                rawMobile = "7068433071",
                rawPassword = "RahulAkshanshi",
                customUserPassword = "myNewPass",
                hasCustomPassword = true,
                nowMillis = fixedNow
            )
        )
    }

    @Test
    fun studyAnalytics_computesDualSeriesTimeAndCompletedCount() {
        val base = DefaultCivilData.createUserState(AuthCredentials.USER_RAHUL).copy(
            dailyStudySec = mapOf(
                "2026-12-12" to mapOf("ce_bmc" to 1800L, "ce_som" to 1800L),
                "2026-12-14" to mapOf("ce_bmc" to 5400L)
            ),
            dailyHistory = mapOf(
                "2026-12-14" to DayHistory(
                    completedLog = listOf("Subject 1 - Class #1", "Subject 1 - Class #2")
                )
            ),
            dailyTasksByDate = mapOf(
                "2026-12-14" to listOf(DailyTaskItem("t1", "Revise", done = true))
            ),
            dailyTestRecords = mapOf(
                "2026-12-14" to listOf(TestRecordEntry("tr_1", "tb_1", "Mock 1", "2026-12-14", 70, 15, 15))
            )
        )
        val weekly = StudyAnalytics.weeklyPoints(base, endDateIso = "2026-12-14")
        assertEquals(7, weekly.size)
        assertEquals(3600L, weekly.first { it.dateIso == "2026-12-12" }.seconds)
        assertEquals(5400L, weekly.last().seconds)
        assertEquals(3, weekly.last().completedCount)

        val monthly = StudyAnalytics.monthlyPoints(base, year = 2026, monthZeroBased = 11)
        assertEquals(31, monthly.size)
        assertEquals(9000L, monthly.sumOf { it.seconds })
        assertEquals(3, monthly.first { it.dateIso == "2026-12-14" }.completedCount)
    }

    @Test
    fun authCredentials_enforcesFiveMinuteInactivityTimeout() {
        assertEquals(5L * 60L * 1000L, AuthCredentials.INACTIVITY_LOCK_TIMEOUT_MS)
        assertFalse(AuthCredentials.isInactivityTimedOut(0L, 1_000_000L))
        assertTrue(AuthCredentials.isInactivityTimedOut(1_000_000L, 1_000_000L + 300_000L))
    }

    @Test
    fun studyTaskPlanner_repeatsTemplatesDailyAndDoesNotAdvanceUnfinishedClass() {
        val subUnfinished = SubjectItem(
            id = "ce_nontech_gs",
            name = "General Awareness",
            isActiveOnDashboard = true,
            totalClasses = 3,
            currentClassIdx = 0,
            classSteps = listOf(
                listOf(true, true, false), // Step 3 still pending -> NOT green yet
                listOf(false, false, false),
                listOf(false, false, false)
            )
        )
        val initial = DefaultCivilData.createUserState(AuthCredentials.USER_RAHUL).copy(
            subjects = listOf(subUnfinished),
            dailyTaskTemplates = listOf(DailyTaskTemplate("tpl_repeat", "Daily Mock Revision")),
            dailyTasksByDate = mapOf(
                "2026-12-13" to listOf(
                    DailyTaskItem("tpl_repeat", "Daily Mock Revision", done = true),
                    DailyTaskItem(StudyTaskPlanner.autoStepTaskId("ce_nontech_gs", 1, 2), "General Awareness — PYQ (Class #1)", done = false)
                )
            )
        )

        val day2 = StudyTaskPlanner.ensureTasksForDate(initial, "2026-12-14")
        val day2Tasks = day2.dailyTasksByDate["2026-12-14"].orEmpty()
        // Daily repetition template repeats fresh on the next day
        assertTrue(day2Tasks.any { it.id == "tpl_repeat" && !it.done })
        // Completed steps (0, 1) stay removed; pending step (2: PYQ) stays active until all 3 steps are green
        assertFalse(day2Tasks.any { it.id == StudyTaskPlanner.autoStepTaskId("ce_nontech_gs", 1, 0) })
        assertFalse(day2Tasks.any { it.id == StudyTaskPlanner.autoStepTaskId("ce_nontech_gs", 1, 1) })
        assertTrue(day2Tasks.any { it.id == StudyTaskPlanner.autoStepTaskId("ce_nontech_gs", 1, 2) && !it.done })
        assertFalse(day2Tasks.any { it.id == StudyTaskPlanner.autoStepTaskId("ce_nontech_gs", 2, 0) })

        // Once Class #1 turns green, nextAutoClassNumber advances to #2
        val subGreen = subUnfinished.copy(
            classSteps = listOf(
                listOf(true, true, true),
                listOf(false, false, false),
                listOf(false, false, false)
            )
        )
        assertTrue(subGreen.isClassComplete(0))
        assertEquals(1, subGreen.firstIncompleteClassIdx(1))
        assertEquals(
            2,
            StudyTaskPlanner.nextAutoClassNumber(
                sub = subGreen,
                dailyTasksByDate = day2.dailyTasksByDate,
                dismissedAutoTaskIdsByDate = emptyMap(),
                targetDateIso = "2026-12-14"
            )
        )
    }

    @Test
    fun notesTasks_carryPendingForwardAndHideCompletedNextDay() {
        val pendingTask = NotesTaskItem(
            id = "nt_1",
            title = "Formula notebook complete",
            done = false,
            createdDateIso = "2026-12-13",
            createdAt = 1000L
        )
        val completedTodayTask = NotesTaskItem(
            id = "nt_2",
            title = "Bank form bharna",
            done = true,
            createdDateIso = "2026-12-13",
            completedDateIso = "2026-12-13",
            createdAt = 2000L
        )
        val data = DefaultCivilData.createUserState(AuthCredentials.USER_AKSHANSHI).copy(
            notesTasks = listOf(pendingTask, completedTodayTask)
        )

        val visibleDay1 = StudyTaskPlanner.visibleNotesTasks(data, "2026-12-13")
        assertEquals(2, visibleDay1.size)

        val visibleDay2 = StudyTaskPlanner.visibleNotesTasks(data, "2026-12-14")
        assertEquals(1, visibleDay2.size)
        assertEquals("nt_1", visibleDay2.first().id)
    }

    @Test
    fun testRecordEntry_calculatesMarksAndAccuracy() {
        val highAcc = TestRecordEntry(
            id = "tr_high",
            itemId = "tb_1",
            title = "Testbook SSC JE",
            dateIso = "2026-12-15",
            correctCount = 85,
            wrongCount = 10,
            skippedCount = 5,
            marksScored = 165.0,
            totalMarks = 200.0
        )
        assertEquals(89, highAcc.accuracyPercent())
        assertEquals("🌟 Excellent", highAcc.accuracyStatus())
        assertEquals(165.0, highAcc.effectiveMarks(), 0.001)
        assertEquals(200.0, highAcc.effectiveTotalMarks(), 0.001)

        val fallbackMarks = TestRecordEntry(
            id = "tr_fb",
            itemId = "tb_1",
            title = "Practice Set",
            dateIso = "2026-12-15",
            correctCount = 20,
            wrongCount = 20,
            skippedCount = 10
        )
        assertEquals(50, fallbackMarks.accuracyPercent())
        assertEquals("📈 Keep Improving", fallbackMarks.accuracyStatus())
        assertEquals(30.0, fallbackMarks.effectiveMarks(), 0.001)
        assertEquals(100.0, fallbackMarks.effectiveTotalMarks(), 0.001)
    }

    @Test
    fun notesTasks_completedHistoryExcludesTodayAndShowsPastCompletedTasks() {
        val pendingTask = NotesTaskItem(
            id = "nt_pending",
            title = "Revise Soil Mechanics",
            done = false,
            createdDateIso = "2026-12-13",
            createdAt = 1000L
        )
        val completedYesterday = NotesTaskItem(
            id = "nt_hist",
            title = "Pay Exam Fee",
            done = true,
            createdDateIso = "2026-12-13",
            completedDateIso = "2026-12-13",
            createdAt = 2000L
        )
        val completedToday = NotesTaskItem(
            id = "nt_today",
            title = "Solve PYQ Set",
            done = true,
            createdDateIso = "2026-12-14",
            completedDateIso = "2026-12-14",
            createdAt = 3000L
        )
        val data = DefaultCivilData.createUserState(AuthCredentials.USER_AKSHANSHI).copy(
            notesTasks = listOf(pendingTask, completedYesterday, completedToday)
        )

        val visibleToday = StudyTaskPlanner.visibleNotesTasks(data, "2026-12-14")
        assertEquals(listOf("nt_pending", "nt_today"), visibleToday.map { it.id })

        val historyToday = StudyTaskPlanner.completedHistoryNotesTasks(data, "2026-12-14")
        assertEquals(listOf("nt_hist"), historyToday.map { it.id })
    }

    @Test
    fun plannerDefaults_hasEightHourDailyTargetAndSortsCompletedSubjectsLast() {
        val state = DefaultCivilData.createUserState(AuthCredentials.USER_RAHUL)
        assertEquals(8.0, state.dailyTargetHours, 0.001)

        val activeIncomplete = SubjectItem(
            id = "sub_active",
            name = "RCC Design",
            isActiveOnDashboard = true,
            totalClasses = 2,
            classSteps = listOf(listOf(true, false, false), listOf(false, false, false))
        )
        val doneSub = SubjectItem(
            id = "sub_done",
            name = "Surveying",
            isActiveOnDashboard = false,
            totalClasses = 2,
            classSteps = listOf(listOf(true, true, true), listOf(true, true, true))
        )
        val pendingLater = SubjectItem(
            id = "sub_pending",
            name = "Hydrology",
            isActiveOnDashboard = false,
            totalClasses = 2,
            classSteps = listOf(listOf(false, false, false), listOf(false, false, false))
        )

        assertTrue(doneSub.isFullyComplete())
        assertFalse(activeIncomplete.isFullyComplete())
        val sorted = listOf(doneSub, pendingLater, activeIncomplete)
            .sortedBy { if (it.isFullyComplete()) 1 else 0 }
        assertEquals("sub_done", sorted.last().id)
    }

    @Test
    fun appUpdateChecker_blocksOldVersionsAndAllowsCurrentVersion() {
        assertTrue(AppUpdateChecker.compareVersionTags("v1.0.8", "1.0.7") > 0)
        assertEquals(0, AppUpdateChecker.compareVersionTags("v1.0.7", "1.0.7"))
        assertTrue(AppUpdateChecker.compareVersionTags("v1.0.6", "1.0.7") < 0)

        val currentGate = AppUpdateGateConfig(
            minSupportedVersionCode = 7,
            latestVersionCode = 7,
            latestVersionName = "v1.0.7",
            forceUpdate = true
        )
        assertFalse(AppUpdateChecker.isUpdateRequired(7, "1.0.7", currentGate))
        assertTrue(AppUpdateChecker.isUpdateRequired(6, "1.5", currentGate))

        val newerReleaseGate = AppUpdateGateConfig(
            latestVersionName = "v1.0.8",
            forceUpdate = true
        )
        assertTrue(AppUpdateChecker.isUpdateRequired(7, "1.0.7", newerReleaseGate))
    }

    @Test
    fun defaultCivilData_resetsRecordedStudyTimeAndTestRecordsWhileKeepingSubjectsAndNotes() {
        val base = DefaultCivilData.createUserState(AuthCredentials.USER_RAHUL).copy(
            dailyStudySec = mapOf("2026-12-15" to mapOf("sub_1" to 7200L)),
            dailyTestRecords = mapOf(
                "2026-12-15" to listOf(
                    TestRecordEntry("tr_1", "sub_1", "Subject 1", "2026-12-15", 80, 10, 10)
                )
            ),
            dailyHistory = mapOf(
                "2026-12-15" to DayHistory(
                    smsComments = mapOf("sub_1" to "Keep this comment"),
                    completedLog = listOf("Subject 1 - Class #1")
                )
            ),
            notesTasks = listOf(NotesTaskItem("nt_1", "Imp Task", done = false)),
            timerSession = TimerSession(running = true, startedAt = 1000L, accumulatedSec = 900L, subId = "sub_1"),
            statsResetVersion = 0
        )

        val reset = DefaultCivilData.resetRecordedStatsData(base, version = DefaultCivilData.CURRENT_STATS_RESET_VERSION, nowMillis = 99_999L)
        assertTrue(reset.dailyStudySec.isEmpty())
        assertTrue(reset.dailyTestRecords.isEmpty())
        assertTrue(reset.dailyHistory["2026-12-15"]?.completedLog.orEmpty().isEmpty())
        assertEquals("Keep this comment", reset.dailyHistory["2026-12-15"]?.smsComments?.get("sub_1"))
        assertEquals(0L, reset.timerSession.accumulatedSec)
        assertFalse(reset.timerSession.running)
        assertEquals("sub_1", reset.timerSession.subId)
        assertEquals(1, reset.subjects.size)
        assertEquals(1, reset.notesTasks.size)
        assertEquals(DefaultCivilData.CURRENT_STATS_RESET_VERSION, reset.statsResetVersion)
    }

    @Test
    fun authCredentials_allowsOnlyTwoVerifiedEmails() {
        assertEquals(
            AuthCredentials.USER_RAHUL,
            AuthCredentials.resolveUserByAuthorizedEmail("99696ry@gmail.com", isEmailVerified = true)
        )
        assertEquals(
            AuthCredentials.USER_RAHUL,
            AuthCredentials.resolveUserByAuthorizedEmail(" 99696RY@GAMIL.COM ", isEmailVerified = true)
        )
        assertEquals(
            AuthCredentials.USER_AKSHANSHI,
            AuthCredentials.resolveUserByAuthorizedEmail("akshanshiy@gmail.com", isEmailVerified = true)
        )
        assertNull(AuthCredentials.resolveUserByAuthorizedEmail("99696ry@gmail.com", isEmailVerified = false))
        assertNull(AuthCredentials.resolveUserByAuthorizedEmail("akshanshiy@gmail.com", isEmailVerified = false))
        assertNull(AuthCredentials.resolveUserByAuthorizedEmail("someoneelse@gmail.com", isEmailVerified = true))
        assertNull(AuthCredentials.resolveUserByAuthorizedEmail(null, isEmailVerified = true))
    }

    @Test
    fun securitySettingsAndVoiceAttachment_behaveCleanly() {
        val defaultSec = SecuritySettings()
        assertTrue(defaultSec.biometricAppLock)
        assertTrue(defaultSec.lockNotes)
        assertFalse(defaultSec.lockChat)

        val customSec = defaultSec.copy(
            pin = "5678",
            lockOnStart = true,
            biometricAppLock = false,
            chatPin = "",
            lockChat = false,
            notesPin = "9988",
            lockNotes = false
        )
        assertEquals("5678", customSec.pin)
        assertTrue(customSec.lockOnStart)
        assertFalse(customSec.biometricAppLock)
        assertFalse(customSec.lockChat)
        assertFalse(customSec.lockNotes)
        assertEquals("9988", customSec.notesPin)

        val voiceMsg = ChatMessage(
            id = "voice_1",
            sender = AuthCredentials.USER_AKSHANSHI,
            attachment = com.example.data.ChatAttachment(
                kind = "voice",
                name = "Voice 00:12",
                size = 24000L,
                dataUrl = "data:audio/mp4;base64,AAAA"
            )
        )
        assertTrue(voiceMsg.summaryLabel().contains("Voice"))
    }

    @Test
    fun adminMasterAuth_supportsPasswordOnlyAndRespectsAdminToggle() {
        val enabledCfg = AuthConfig(adminMasterLoginEnabled = true)
        assertEquals(
            AuthCredentials.USER_RAHUL,
            AuthCredentials.authenticateByMasterPasswordOnly("RahulAkshanshi", enabledCfg)
        )
        assertEquals(
            AuthCredentials.USER_AKSHANSHI,
            AuthCredentials.authenticateByMasterPasswordOnly("AkshanshiRahul", enabledCfg)
        )
        assertNull(AuthCredentials.authenticateByMasterPasswordOnly("wrongpass", enabledCfg))
        assertNull(AuthCredentials.authenticateByMasterPasswordOnly("   ", enabledCfg))

        val disabledCfg = enabledCfg.copy(adminMasterLoginEnabled = false)
        assertNull(AuthCredentials.authenticateByMasterPasswordOnly("RahulAkshanshi", disabledCfg))
        assertNull(AuthCredentials.authenticateByMasterPasswordOnly("AkshanshiRahul", disabledCfg))

        val customCfg = enabledCfg.copy(
            rahulMasterPassword = "CustomRahul99",
            rahulMasterCustom = true,
            akshanshiMasterPassword = "CustomAkshanshi88",
            akshanshiMasterCustom = true
        )
        assertNull(AuthCredentials.authenticateByMasterPasswordOnly("RahulAkshanshi", customCfg))
        assertNull(AuthCredentials.authenticateByMasterPasswordOnly("AkshanshiRahul", customCfg))
        assertEquals(
            AuthCredentials.USER_RAHUL,
            AuthCredentials.authenticateByMasterPasswordOnly("CustomRahul99", customCfg)
        )
        assertEquals(
            AuthCredentials.USER_AKSHANSHI,
            AuthCredentials.authenticateByMasterPasswordOnly("CustomAkshanshi88", customCfg)
        )
    }

    @Test
    fun fullBackupBundle_countsNotesPlannerTasksTestsAndChatAccurately() {
        val basePlanner = DefaultCivilData.createUserState(AuthCredentials.USER_RAHUL).copy(
            subjects = listOf(SubjectItem(id = "s1", name = "RCC", totalClasses = 10, isActiveOnDashboard = true)),
            notes = listOf(
                NoteItem(id = "n1", title = "Daily Goal", content = "Revise beams", category = NoteItem.CATEGORY_NOTE),
                NoteItem(id = "n2", title = "Bank Work", content = "Submit form", category = NoteItem.CATEGORY_PERSONAL_WORK, isDone = true)
            ),
            notesTasks = listOf(NotesTaskItem(id = "nt1", title = "Mock Test", done = false)),
            dailyTaskTemplates = listOf(DailyTaskTemplate(id = "dt1", title = "Formula Revision")),
            dailyStudySec = mapOf("2026-12-16" to mapOf("s1" to 3600L)),
            dailyTestRecords = mapOf("2026-12-16" to listOf(TestRecordEntry("tr1", "s1", "RCC", "2026-12-16", 45, 5, 0)))
        )
        val chat = ChatState(
            messages = listOf(ChatMessage(id = "m1", sender = AuthCredentials.USER_RAHUL, text = "Hello!", time = "20:00", sentAt = 1000L))
        )
        val bundle = FullBackupBundle(
            exportedAt = 123456789L,
            exportedBy = AuthCredentials.USER_RAHUL,
            cloudSyncId = "sync_1",
            planner = basePlanner,
            chat = chat
        )

        val counts = bundle.counts()
        assertEquals(1, counts.subjectsCount)
        assertEquals(1, counts.notesCount)
        assertEquals(1, counts.personalWorkCount)
        assertEquals(1, counts.notesTasksCount)
        assertEquals(1, counts.dailyTaskTemplatesCount)
        assertEquals(1, counts.studyDaysCount)
        assertEquals(1, counts.testRecordsCount)
        assertEquals(1, counts.chatMessagesCount)
        assertEquals("Hello!", bundle.chat?.messages?.firstOrNull()?.text)
    }

    @Test
    fun routineReminder_formattingAndStarterDefaults_workCleanly() {
        assertEquals("12:05 AM", RoutineReminder("r1", "Midnight Study", 0, 5, true).formattedTime12h())
        assertEquals("05:30 AM", RoutineReminder("r2", "Wake Up", 5, 30, true).formattedTime12h())
        assertEquals("12:00 PM", RoutineReminder("r3", "Lunch", 12, 0, true).formattedTime12h())
        assertEquals("10:30 PM", RoutineReminder("r4", "Sleep", 22, 30, false).formattedTime12h())

        val defaults = DefaultCivilData.routineReminders()
        assertEquals(listOf("rr_wake", "rr_library", "rr_sleep"), defaults.map { it.id })
        assertFalse(defaults.any { it.enabled })
    }

    @Test
    fun blankStopwatchStudyKey_tracksInDailyStudyAndLineGraphWithoutTouchingSubjects() {
        val today = "2026-12-16"
        val subject = SubjectItem(id = "sub_1", name = "RCC", totalClasses = 10, isActiveOnDashboard = true)
        val planner = DefaultCivilData.createUserState(AuthCredentials.USER_RAHUL).copy(
            subjects = listOf(subject),
            dailyStudySec = mapOf(
                today to mapOf(
                    "sub_1" to 3600L,
                    DefaultCivilData.BLANK_STUDY_KEY to 1800L
                )
            )
        )
        val graphData = StudyAnalytics.dashboardLineGraphData(planner, endDateIso = today)
        assertEquals(5400L, graphData.totalDailySeconds.last())
        val blankSeries = graphData.subjectSeries.find { it.subjectId == DefaultCivilData.BLANK_STUDY_KEY }
        assertNotNull(blankSeries)
        assertEquals("⏱️ Blank (Other)", blankSeries?.subjectName)
        assertEquals(1800L, blankSeries?.selectedDaySec)
        assertEquals(1800L, blankSeries?.weeklyTotalSec)
        assertEquals(3600L, graphData.subjectSeries.find { it.subjectId == "sub_1" }?.selectedDaySec)
    }

    @Test
    fun dailyReportLabel_routineAutoResetAndAdminNotifMute_workProperly() {
        assertEquals("Daily Report", com.example.ui.AppTab.STUDY_DAY.label)

        val today = "2026-12-17"
        val tomorrow = "2026-12-18"
        val r1 = RoutineReminder("rr_wake", "Wake Up", 5, 30, true)
        val r2 = RoutineReminder("rr_library", "Library", 8, 0, true)

        val planner = DefaultCivilData.createUserState(AuthCredentials.USER_RAHUL).copy(
            routineReminders = listOf(r1, r2),
            dailyRoutineDoneByDate = mapOf(
                today to mapOf("rr_wake" to true, "rr_library" to false)
            )
        )

        // Today preserves rr_wake = true, rr_library = false
        assertTrue(planner.isRoutineDoneOn(today, "rr_wake"))
        assertFalse(planner.isRoutineDoneOn(today, "rr_library"))
        assertEquals(1 to 2, planner.routineCompletionCountsFor(today))

        // Next day automatically starts fresh (0/2 done) without erasing yesterday's report
        assertFalse(planner.isRoutineDoneOn(tomorrow, "rr_wake"))
        assertEquals(0 to 2, planner.routineCompletionCountsFor(tomorrow))
        assertEquals(1 to 2, planner.routineCompletionCountsFor(today))

        // Admin user notification mute toggle state
        val defaultCfg = AuthConfig()
        assertFalse(defaultCfg.userChatNotificationsDisabled)
        val mutedCfg = defaultCfg.copy(userChatNotificationsDisabled = true)
        assertTrue(mutedCfg.userChatNotificationsDisabled)
    }

    @Test
    fun studyTaskPlanner_createsThreeStepTasksRemovesCompletedAndAdvancesNextUnit() {
        val date = "2026-12-17"
        val sub = SubjectItem(
            id = "sub_rcc",
            name = "Subject 1",
            isActiveOnDashboard = true,
            totalClasses = 3,
            currentClassIdx = 0,
            classSteps = listOf(
                listOf(false, false, false),
                listOf(false, false, false),
                listOf(false, false, false)
            )
        )
        val initial = DefaultCivilData.createUserState(AuthCredentials.USER_RAHUL).copy(
            subjects = listOf(sub)
        )

        // Step 1: Class #1 generates all 3 step tasks (Lecture, Notes, PYQ)
        val ensured1 = StudyTaskPlanner.ensureTasksForDate(initial, date)
        val tasks1 = ensured1.dailyTasksByDate[date].orEmpty()
        val s1Lec = StudyTaskPlanner.autoStepTaskId("sub_rcc", 1, 0)
        val s1Notes = StudyTaskPlanner.autoStepTaskId("sub_rcc", 1, 1)
        val s1Pyq = StudyTaskPlanner.autoStepTaskId("sub_rcc", 1, 2)
        assertTrue(tasks1.any { it.id == s1Lec && it.title == "Subject 1 — Lecture (Class #1)" })
        assertTrue(tasks1.any { it.id == s1Notes && it.title == "Subject 1 — Notes (Class #1)" })
        assertTrue(tasks1.any { it.id == s1Pyq && it.title == "Subject 1 — PYQ (Class #1)" })
        assertTrue(StudyTaskPlanner.isAutoClassTask(s1Lec))
        assertEquals(StudyTaskPlanner.AutoStepRef("sub_rcc", 1, 2), StudyTaskPlanner.parseAutoStepTask(s1Pyq))
        assertFalse(StudyTaskPlanner.isAutoClassTask("custom_task_1"))

        // Step 2: Completing Lecture keeps Lecture checked (done = true) today while Notes & PYQ remain pending
        val lecDoneSub = ensured1.subjects.first().copy(
            classSteps = listOf(
                listOf(true, false, false),
                listOf(false, false, false),
                listOf(false, false, false)
            )
        )
        val ensuredLec = StudyTaskPlanner.ensureTasksForDate(ensured1.copy(subjects = listOf(lecDoneSub)), date)
        val tasksAfterLec = ensuredLec.dailyTasksByDate[date].orEmpty()
        assertTrue(tasksAfterLec.any { it.id == s1Lec && it.done })
        assertTrue(tasksAfterLec.any { it.id == s1Notes && !it.done })
        assertTrue(tasksAfterLec.any { it.id == s1Pyq && !it.done })

        // Step 3: Renaming active subject updates step titles (both checked & pending today)
        val renamedSub = lecDoneSub.copy(name = "RCC Design")
        val ensuredRenamed = StudyTaskPlanner.ensureTasksForDate(ensuredLec.copy(subjects = listOf(renamedSub)), date)
        assertEquals("RCC Design — Lecture (Class #1)", ensuredRenamed.dailyTasksByDate[date].orEmpty().first { it.id == s1Lec }.title)
        assertEquals("RCC Design — Notes (Class #1)", ensuredRenamed.dailyTasksByDate[date].orEmpty().first { it.id == s1Notes }.title)

        // Step 4: Completing all 3 steps keeps Class #1 tasks checked today AND adds Class #2's 3 tasks
        val class1DoneSub = renamedSub.copy(
            currentClassIdx = 1,
            classSteps = listOf(
                listOf(true, true, true),
                listOf(false, false, false),
                listOf(false, false, false)
            )
        )
        val ensured2 = StudyTaskPlanner.ensureTasksForDate(ensuredRenamed.copy(subjects = listOf(class1DoneSub)), date)
        val tasks2 = ensured2.dailyTasksByDate[date].orEmpty()
        assertTrue(tasks2.any { it.id == s1Lec && it.done })
        assertTrue(tasks2.any { it.id == s1Notes && it.done })
        assertTrue(tasks2.any { it.id == s1Pyq && it.done })
        assertTrue(tasks2.any { it.id == StudyTaskPlanner.autoStepTaskId("sub_rcc", 2, 0) && !it.done })
        assertTrue(tasks2.any { it.id == StudyTaskPlanner.autoStepTaskId("sub_rcc", 2, 1) && !it.done })
        assertTrue(tasks2.any { it.id == StudyTaskPlanner.autoStepTaskId("sub_rcc", 2, 2) && !it.done })

        // Step 5: Next day removes Class #1 completed tasks cleanly and keeps only Class #2 tasks
        val nextDay = "2026-12-18"
        val ensuredNextDay = StudyTaskPlanner.ensureTasksForDate(ensured2, nextDay)
        val nextDayTasks = ensuredNextDay.dailyTasksByDate[nextDay].orEmpty()
        assertFalse(nextDayTasks.any { it.id == s1Lec || it.id == s1Notes || it.id == s1Pyq })
        assertTrue(nextDayTasks.any { it.id == StudyTaskPlanner.autoStepTaskId("sub_rcc", 2, 0) && !it.done })
        assertTrue(nextDayTasks.any { it.id == StudyTaskPlanner.autoStepTaskId("sub_rcc", 2, 1) && !it.done })
        assertTrue(nextDayTasks.any { it.id == StudyTaskPlanner.autoStepTaskId("sub_rcc", 2, 2) && !it.done })
    }

    @Test
    fun masterLockPassword_defaultsCustomizesAndUnlocksAllLocks() {
        val defaultCfg = AuthConfig()
        assertEquals(AuthCredentials.MASTER_PIN, defaultCfg.effectiveMasterLockPassword())

        val customCfg = defaultCfg.copy(
            masterLockPassword = " 9876 ",
            masterLockCustom = true,
            rahulMasterPassword = " AdminSecret ",
            rahulMasterCustom = true,
            akshanshiMasterPassword = " UserSecret ",
            akshanshiMasterCustom = true,
            updatedAt = 1765000000000L
        )
        assertEquals("9876", customCfg.effectiveMasterLockPassword())
        assertEquals("AdminSecret", customCfg.effectiveRahulMasterPassword())
        assertEquals("UserSecret", customCfg.effectiveAkshanshiMasterPassword())

        // Blank custom lock password falls back safely to default MASTER_PIN
        val blankCustomCfg = customCfg.copy(masterLockPassword = "   ", masterLockCustom = true)
        assertEquals(AuthCredentials.MASTER_PIN, blankCustomCfg.effectiveMasterLockPassword())

        // Custom silentMaster unlocks even if user has a different custom app/chat/notes lock password
        assertTrue(
            AuthCredentials.verifyPasswordOrLiveTime(
                entered = "9876",
                customPassword = "customAppPin",
                silentMaster = customCfg.effectiveMasterLockPassword()
            )
        )
        assertFalse(
            AuthCredentials.verifyPasswordOrLiveTime(
                entered = AuthCredentials.MASTER_PIN,
                customPassword = "customAppPin",
                silentMaster = customCfg.effectiveMasterLockPassword()
            )
        )
    }

    @Test
    fun googleEmailAndMasterPassword_resolveToIdenticalCanonicalUsersAndSlugs() {
        val cfg = AuthConfig()
        val rtdb = FirebaseRtdbClient()
        val syncId = "civil_je_default_user"

        val rahulFromGoogle = AuthCredentials.resolveUserByAuthorizedEmail("99696ry@gmail.com", true)
        val rahulFromMaster = AuthCredentials.authenticateByMasterPasswordOnly("RahulAkshanshi", cfg)
        assertEquals(AuthCredentials.USER_RAHUL, rahulFromGoogle)
        assertEquals(rahulFromGoogle, rahulFromMaster)
        assertEquals("rahul_yadav", AuthCredentials.slugOf(rahulFromGoogle!!))
        assertEquals(
            rtdb.plannerPath(syncId, rahulFromGoogle),
            rtdb.plannerPath(syncId, rahulFromMaster!!)
        )

        val akshanshiFromGoogle = AuthCredentials.resolveUserByAuthorizedEmail("akshanshiy@gmail.com", true)
        val akshanshiFromMaster = AuthCredentials.authenticateByMasterPasswordOnly("AkshanshiRahul", cfg)
        assertEquals(AuthCredentials.USER_AKSHANSHI, akshanshiFromGoogle)
        assertEquals(akshanshiFromGoogle, akshanshiFromMaster)
        assertEquals("akshanshi_yadav", AuthCredentials.slugOf(akshanshiFromGoogle!!))
        assertEquals(
            rtdb.plannerPath(syncId, akshanshiFromGoogle),
            rtdb.plannerPath(syncId, akshanshiFromMaster!!)
        )
    }

    @Test
    fun notesAndRoutines_remainIsolatedFromDailyReportCounts() {
        val date = "2026-12-18"
        val base = DefaultCivilData.createUserState(AuthCredentials.USER_RAHUL).copy(
            notes = listOf(
                NoteItem(id = "n_1", title = "Personal Thought", content = "Stay focused", category = NoteItem.CATEGORY_NOTE)
            ),
            routineReminders = listOf(RoutineReminder("rr_1", "Morning Revision", 6, 0, true)),
            dailyRoutineDoneByDate = mapOf(date to mapOf("rr_1" to true)),
            dailyHistory = mapOf(
                date to DayHistory(
                    smsComments = mapOf("sub_1" to "Important Note"),
                    completedLog = listOf("Subject 1 - Class #1")
                )
            )
        )
        // Daily study stats count only study units/tasks/tests, never notes or routine toggles
        val weekly = StudyAnalytics.weeklyPoints(base, endDateIso = date)
        assertEquals(1, weekly.last().completedCount)
        assertTrue(base.dailyHistory[date]?.completedLog.orEmpty().none { it.startsWith("⏰ ") })
        assertEquals(1, base.notes.size)
    }

    @Test
    fun updateGate_requiresMandatoryUpdateWhenNewerReleaseExists() {
        val olderVersionGate = AppUpdateGateConfig(
            minSupportedVersionCode = 14,
            latestVersionCode = 15,
            latestVersionName = "v1.0.15",
            downloadUrl = "https://github.com/99696ry-droid/Aksara/releases/download/v1.0.15/AKSARA-v1.0.15.apk",
            forceUpdate = true
        )
        assertTrue(AppUpdateChecker.isUpdateRequired(14, "1.0.14", olderVersionGate))
        assertFalse(AppUpdateChecker.isUpdateRequired(15, "1.0.15", olderVersionGate))
        assertTrue(olderVersionGate.downloadUrl.startsWith("https://"))
    }

    @Test
    fun loginAndSecurityScreens_containNoHintsOrMasterLoginExposure() {
        val candidates = listOf(
            "src/main/java/com/example/ui/screens/LoginScreen.kt",
            "app/src/main/java/com/example/ui/screens/LoginScreen.kt"
        ).filter { File(it).exists() }
        val loginSrc = candidates.first().let { File(it).readText() }
        assertTrue(loginSrc.contains("Password"))
        assertTrue(loginSrc.contains("Powered by Rahul Yadav"))
        assertFalse(loginSrc.contains("15 sec", ignoreCase = true))
        assertFalse(loginSrc.contains("Live Time", ignoreCase = true))
    }

    @Test
    fun overallSyllabusProgress_computesCompletedAndRemainingPercentages() {
        val empty = StudyAnalytics.overallSyllabusProgress(emptyList())
        assertEquals(0, empty.completedPercent)
        assertEquals(100, empty.remainingPercent)
        assertEquals(0, empty.completedUnits)
        assertEquals(0, empty.totalUnits)

        val sub1 = SubjectItem(
            id = "s1",
            name = "SOM",
            totalClasses = 2,
            classSteps = listOf(listOf(true, true, true), listOf(false, false, false))
        )
        val sub2 = SubjectItem(
            id = "s2",
            name = "FM",
            totalClasses = 2,
            classSteps = listOf(listOf(true, true, false), listOf(false, false, false))
        )
        // Total steps = 12, done steps = 5 -> 41%, remaining = 59%; completedUnits = 1, totalUnits = 4
        val prog = StudyAnalytics.overallSyllabusProgress(listOf(sub1, sub2))
        assertEquals(41, prog.completedPercent)
        assertEquals(59, prog.remainingPercent)
        assertEquals(100, prog.completedPercent + prog.remainingPercent)
        assertEquals(1, prog.completedUnits)
        assertEquals(4, prog.totalUnits)
    }

    @Test
    fun outgoingCallStageLabel_showsCallingWhenOfflineOrUnreachableAndRingingWhenConnected() {
        assertEquals(
            "● Calling...",
            PlannerFormatting.outgoingCallStageLabel(
                isNetworkOnline = false,
                isDeliveredToCloud = true,
                isPartnerReachable = true
            )
        )
        assertEquals(
            "● Calling...",
            PlannerFormatting.outgoingCallStageLabel(
                isNetworkOnline = true,
                isDeliveredToCloud = false,
                isPartnerReachable = true
            )
        )
        assertEquals(
            "● Calling...",
            PlannerFormatting.outgoingCallStageLabel(
                isNetworkOnline = true,
                isDeliveredToCloud = true,
                isPartnerReachable = false
            )
        )
        assertEquals(
            "● Ringing...",
            PlannerFormatting.outgoingCallStageLabel(
                isNetworkOnline = true,
                isDeliveredToCloud = true,
                isPartnerReachable = true
            )
        )
    }

    @Test
    fun chatAndNoteDateFormatting_separatesTodayYesterdayAndPastDates() {
        val dec20 = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(2026, java.util.Calendar.DECEMBER, 20, 12, 0, 0)
        }.timeInMillis
        val dec19 = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(2026, java.util.Calendar.DECEMBER, 19, 12, 0, 0)
        }.timeInMillis
        val dec10 = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(2026, java.util.Calendar.DECEMBER, 10, 12, 0, 0)
        }.timeInMillis

        assertEquals("Today", PlannerFormatting.formatChatDateSeparator(dec20, todayIso = "2026-12-20"))
        assertEquals("Yesterday", PlannerFormatting.formatChatDateSeparator(dec19, todayIso = "2026-12-20"))
        assertEquals("10 December 2026", PlannerFormatting.formatChatDateSeparator(dec10, todayIso = "2026-12-20"))

        assertEquals("Today (2026-12-20)", PlannerFormatting.formatNoteDateGroupHeader(dec20, todayIso = "2026-12-20"))
        assertEquals("Yesterday (2026-12-19)", PlannerFormatting.formatNoteDateGroupHeader(dec19, todayIso = "2026-12-20"))
        assertEquals("Earlier Notes", PlannerFormatting.formatNoteDateGroupHeader(0L, todayIso = "2026-12-20"))
    }

    @Test
    fun androidFooterAndWebRemoval_verified() {
        val loginSrc = listOf(
            "src/main/java/com/example/ui/screens/LoginScreen.kt",
            "app/src/main/java/com/example/ui/screens/LoginScreen.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        val poweredIdx = loginSrc.indexOf("Powered by Rahul Yadav")
        val versionIdx = loginSrc.indexOf("AKSARA Version")
        assertTrue(poweredIdx in 0 until versionIdx)

        assertFalse(File("index.html").exists())
        assertFalse(File("time_tracker.html").exists())
    }

    @Test
    fun mergePlanners_unionsNotesAndDataAcrossLogins() {
        val local = PlannerAppData(
            owner = "Rahul Yadav",
            subjects = listOf(
                SubjectItem(id = "s1", name = "SOM", totalClasses = 2, classSteps = listOf(listOf(true, true, true), listOf(false, false, false)))
            ),
            notes = listOf(
                NoteItem(id = "n1", title = "Master Note", content = "From Master", category = "NOTE", updatedAt = 200L)
            ),
            dailyStudySec = mapOf("2026-12-20" to mapOf("s1" to 3600L)),
            updatedAt = 200L
        )
        val remote = PlannerAppData(
            owner = "Rahul Yadav",
            subjects = listOf(
                SubjectItem(id = "s1", name = "SOM", totalClasses = 2, classSteps = listOf(listOf(true, false, false), listOf(true, true, true))),
                SubjectItem(id = "s2", name = "FM", totalClasses = 2)
            ),
            notes = listOf(
                NoteItem(id = "n2", title = "Google Note", content = "From Google", category = "note", updatedAt = 180L),
                NoteItem(id = "n3", title = "Work", content = "Task", category = "PERSONAL_WORK", updatedAt = 190L)
            ),
            dailyStudySec = mapOf("2026-12-20" to mapOf("s1" to 1800L, "s2" to 1200L)),
            updatedAt = 190L
        )
        val merged = PlannerJsonCodec.mergePlanners(local, remote)
        assertEquals(2, merged.subjects.size)
        assertEquals(2, merged.subjects.first { it.id == "s1" }.completedClassesCount())
        assertEquals(3, merged.notes.size)
        assertEquals("note", merged.notes.first { it.id == "n1" }.category)
        assertEquals("personal_work", merged.notes.first { it.id == "n3" }.category)
        assertEquals(3600L, merged.dailyStudySec["2026-12-20"]?.get("s1"))
        assertEquals(1200L, merged.dailyStudySec["2026-12-20"]?.get("s2"))
    }

    @Test
    fun reportShareBuilders_includePeriodSummaryAndMetrics() {
        val data = PlannerAppData(
            owner = "Rahul Yadav",
            subjects = listOf(SubjectItem(id = "s1", name = "SOM", totalClasses = 5)),
            dailyStudySec = mapOf("2026-12-20" to mapOf("s1" to 7200L)),
            dailyHistory = mapOf("2026-12-20" to DayHistory(completedLog = listOf("SOM Class #1"))),
            dailyTargetHours = 8.0
        )
        val dayText = StudyAnalytics.buildDayReportText(data, "2026-12-20", "Rahul Yadav")
        assertTrue(dayText.contains("Daily Study Report"))
        assertTrue(dayText.contains("02:00:00"))
        assertTrue(dayText.contains("SOM"))

        val weekText = StudyAnalytics.buildWeekReportText(data, "2026-12-20", "Rahul Yadav")
        assertTrue(weekText.contains("Weekly Study Report"))
        assertTrue(weekText.contains("Active Days: 1/7"))

        val monthText = StudyAnalytics.buildMonthReportText(data, 2026, 11, "December", "Rahul Yadav")
        assertTrue(monthText.contains("Monthly Study Report"))
        assertTrue(monthText.contains("December 2026"))
        assertTrue(monthText.contains("02:00:00"))
    }

    @Test
    fun splitSecondsByIstDay_splitsAcrossMidnightAndMultipleDays() {
        val cal = PlannerFormatting.istCalendar(0L).apply {
            set(2026, 11, 24, 23, 40, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val startMs = cal.timeInMillis
        val endOneNight = startMs + (35L * 60L * 1000L) // 00:15 next day
        val split1 = PlannerFormatting.splitSecondsByIstDay(startMs, endOneNight)
        assertEquals(1200L, split1["2026-12-24"])
        assertEquals(900L, split1["2026-12-25"])

        val endMultiDay = startMs + (26L * 3600L * 1000L) // 2026-12-26 01:40 IST
        val split2 = PlannerFormatting.splitSecondsByIstDay(startMs, endMultiDay)
        assertEquals(1200L, split2["2026-12-24"])
        assertEquals(86400L, split2["2026-12-25"])
        assertEquals(6000L, split2["2026-12-26"])
    }

    @Test
    fun timerRollover_runningAcrossMidnightMovesYesterdaySecondsAndStopsToday() {
        val startCal = PlannerFormatting.istCalendar(0L).apply {
            set(2026, 11, 24, 23, 40, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val nowCal = PlannerFormatting.istCalendar(0L).apply {
            set(2026, 11, 25, 0, 15, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val initial = PlannerAppData(
            owner = "Rahul Yadav",
            subjects = listOf(SubjectItem(id = "s1", name = "SOM", totalClasses = 5)),
            dailyStudySec = mapOf("2026-12-24" to mapOf("s1" to 300L)),
            timerSession = TimerSession(
                running = true,
                startedAt = startCal.timeInMillis,
                accumulatedSec = 600L,
                subId = "s1",
                sessionDate = "2026-12-24"
            )
        )
        val (rolled, changed) = TimerRolloverHelper.rolloverToToday(initial, "2026-12-25", nowCal.timeInMillis)
        assertTrue(changed)
        // Yesterday: 300 (existing) + 600 (accumulated) + 1200 (23:40..00:00) = 2100s
        assertEquals(2100L, rolled.dailyStudySec["2026-12-24"]?.get("s1"))
        // On day change, timer MUST stop cleanly at 00:00:00 and never auto-run from 12 AM
        assertFalse(rolled.timerSession.running)
        assertEquals("2026-12-25", rolled.timerSession.sessionDate)
        assertEquals(0L, rolled.timerSession.accumulatedSec)
        assertNull(rolled.timerSession.startedAt)
    }

    @Test
    fun timerRollover_pausedFromYesterdayFlushesToYesterdayAndResetsToday() {
        val initial = PlannerAppData(
            owner = "Rahul Yadav",
            subjects = listOf(SubjectItem(id = "s1", name = "SOM", totalClasses = 5)),
            dailyStudySec = emptyMap(),
            timerSession = TimerSession(
                running = false,
                startedAt = null,
                accumulatedSec = 1800L,
                subId = "s1",
                sessionDate = "2026-12-24"
            )
        )
        val (rolled, changed) = TimerRolloverHelper.rolloverToToday(initial, "2026-12-25", System.currentTimeMillis())
        assertTrue(changed)
        assertEquals(1800L, rolled.dailyStudySec["2026-12-24"]?.get("s1"))
        assertEquals(0L, rolled.timerSession.accumulatedSec)
        assertEquals("2026-12-25", rolled.timerSession.sessionDate)
    }

    @Test
    fun chatReceipts_mergeMonotonicallyAndPreserveLegacyDefaults() {
        val pendingLocal = ChatMessage(
            id = "m_pending",
            sender = AuthCredentials.USER_RAHUL,
            text = "Offline msg",
            sentAt = 1000L,
            sentToServer = false,
            delivered = false,
            deliveredAt = 0L,
            seen = false
        )
        val sentRemote = ChatMessage(
            id = "m_sent",
            sender = AuthCredentials.USER_RAHUL,
            text = "Sent msg",
            sentAt = 2000L,
            sentToServer = true,
            delivered = false,
            deliveredAt = 0L,
            seen = false
        )
        val deliveredRemote = ChatMessage(
            id = "m_delivered",
            sender = AuthCredentials.USER_RAHUL,
            text = "Delivered msg",
            sentAt = 3000L,
            sentToServer = true,
            delivered = true,
            deliveredAt = 3500L,
            seen = false
        )
        val seenLocal = ChatMessage(
            id = "m_seen",
            sender = AuthCredentials.USER_RAHUL,
            text = "Seen msg",
            sentAt = 4000L,
            sentToServer = true,
            delivered = true,
            deliveredAt = 4100L,
            seen = true
        )

        val local = ChatState(
            messages = listOf(
                pendingLocal,
                sentRemote.copy(sentToServer = false),
                deliveredRemote.copy(delivered = true, deliveredAt = 3200L, seen = false),
                seenLocal
            ),
            updatedAt = 4200L
        )
        val remote = ChatState(
            messages = listOf(
                sentRemote,
                deliveredRemote.copy(delivered = false, deliveredAt = 3900L, seen = false),
                seenLocal.copy(delivered = false, deliveredAt = 4500L, seen = false)
            ),
            updatedAt = 4000L
        )

        val merged = PlannerJsonCodec.mergeChatStates(local, remote)
        val byId = merged.messages.associateBy { it.id }

        // Local unsent message stays pending until server confirms
        val mPending = byId.getValue("m_pending")
        assertFalse(mPending.sentToServer)
        assertFalse(mPending.delivered)
        assertFalse(mPending.seen)

        // Remote confirmation upgrades sentToServer monotonically
        val mSent = byId.getValue("m_sent")
        assertTrue(mSent.sentToServer)
        assertFalse(mSent.delivered)
        assertFalse(mSent.seen)

        // Delivered never downgrades and keeps earliest positive deliveredAt
        val mDelivered = byId.getValue("m_delivered")
        assertTrue(mDelivered.sentToServer)
        assertTrue(mDelivered.delivered)
        assertEquals(3200L, mDelivered.deliveredAt)
        assertFalse(mDelivered.seen)

        // Seen never downgrades and implies sent + delivered
        val mSeen = byId.getValue("m_seen")
        assertTrue(mSeen.sentToServer)
        assertTrue(mSeen.delivered)
        assertEquals(4100L, mSeen.deliveredAt)
        assertTrue(mSeen.seen)

        // Check Android ChatMessage defaults and JSON codec source defaults for legacy records
        val defaultMsg = ChatMessage(id = "d", sender = AuthCredentials.USER_RAHUL, text = "Legacy")
        assertTrue(defaultMsg.sentToServer)
        assertFalse(defaultMsg.delivered)
        assertFalse(defaultMsg.seen)

        val modelsSrc = listOf(
            "src/main/java/com/example/data/PlannerModels.kt",
            "app/src/main/java/com/example/data/PlannerModels.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertTrue(modelsSrc.contains("if (m.has(\"sentToServer\")) m.optBoolean(\"sentToServer\", true) else true"))
        assertTrue(modelsSrc.contains("put(\"delivered\", m.delivered || m.seen)"))
    }

    @Test
    fun mergePlanners_respectsDailyStudyUpdatedAtForManualEditAndClear() {
        val stale = DefaultCivilData.createUserState(AuthCredentials.USER_RAHUL).copy(
            dailyStudySec = mapOf(
                "2026-12-24" to mapOf("sub_1" to 13557L),
                "2026-12-25" to mapOf("sub_1" to 46389L)
            ),
            dailyStudyUpdatedAt = emptyMap(),
            updatedAt = 1000L
        )
        val manuallyEdited = DefaultCivilData.createUserState(AuthCredentials.USER_RAHUL).copy(
            dailyStudySec = mapOf(
                "2026-12-24" to mapOf("sub_1" to 13557L),
                "2026-12-25" to mapOf("sub_1" to 7200L)
            ),
            dailyStudyUpdatedAt = mapOf("2026-12-25" to 5000L),
            updatedAt = 5000L
        )
        val mergedEdit = PlannerJsonCodec.mergePlanners(stale, manuallyEdited)
        assertEquals(13557L, mergedEdit.dailyStudySec["2026-12-24"]?.get("sub_1"))
        assertEquals(7200L, mergedEdit.dailyStudySec["2026-12-25"]?.get("sub_1"))

        val clearedToday = manuallyEdited.copy(
            dailyStudySec = mapOf("2026-12-24" to mapOf("sub_1" to 13557L)),
            dailyStudyUpdatedAt = mapOf("2026-12-25" to 9000L),
            updatedAt = 9000L
        )
        val mergedClear = PlannerJsonCodec.mergePlanners(stale, clearedToday)
        assertEquals(13557L, mergedClear.dailyStudySec["2026-12-24"]?.get("sub_1"))
        assertNull(mergedClear.dailyStudySec["2026-12-25"])
        assertEquals(9000L, mergedClear.dailyStudyUpdatedAt["2026-12-25"])
    }

    @Test
    fun adminSystemBackupBundle_summaryAndCodecsPresent() {
        val admin = DefaultCivilData.createUserState(AuthCredentials.USER_RAHUL).copy(
            examTitle = "SSC JE 2026",
            dailyStudySec = mapOf("2026-12-24" to mapOf("sub_1" to 13557L))
        )
        val user = DefaultCivilData.createUserState(AuthCredentials.USER_AKSHANSHI).copy(
            examTitle = "🎯 Study Tracker",
            dailyStudySec = mapOf("2026-12-24" to mapOf("sub_1" to 19802L))
        )
        val bundle = AdminSystemBackupBundle(
            exportedAt = 123456789L,
            cloudSyncId = "civil_je_default_user",
            adminPlanner = admin,
            userPlanner = user,
            chat = ChatState(messages = listOf(ChatMessage(id = "c1", sender = AuthCredentials.USER_RAHUL, text = "All good"))),
            authConfig = AuthConfig(adminMasterLoginEnabled = true)
        )
        val summary = bundle.summary()
        assertEquals(admin.subjects.size, summary.adminSubjectsCount)
        assertEquals(1, summary.adminStudyDaysCount)
        assertEquals(user.subjects.size, summary.userSubjectsCount)
        assertEquals(1, summary.userStudyDaysCount)
        assertEquals(1, summary.chatMessagesCount)

        val modelsSrc = listOf(
            "src/main/java/com/example/data/PlannerModels.kt",
            "app/src/main/java/com/example/data/PlannerModels.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertTrue(modelsSrc.contains("fun adminSystemBackupToJson"))
        assertTrue(modelsSrc.contains("fun adminSystemBackupFromJson"))
        assertTrue(modelsSrc.contains("dailyStudyUpdatedAt"))

        val vmSrc = listOf(
            "src/main/java/com/example/ui/PlannerViewModel.kt",
            "app/src/main/java/com/example/ui/PlannerViewModel.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertFalse(vmSrc.contains("fun setManualStudyTimeForDate"))
        assertFalse(vmSrc.contains("fun clearStudyTimeForDate"))
        assertTrue(vmSrc.contains("fun saveAdminSystemBackupNow"))
        assertTrue(vmSrc.contains("fun restoreAdminSystemBackupNow"))

        val dashSrc = listOf(
            "src/main/java/com/example/ui/screens/DashboardScreen.kt",
            "app/src/main/java/com/example/ui/screens/DashboardScreen.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertFalse(dashSrc.contains("dashboard_manual_study_btn"))
        assertFalse(dashSrc.contains("Manual Study Time"))

        val accountSrc = listOf(
            "src/main/java/com/example/ui/screens/AccountScreen.kt",
            "app/src/main/java/com/example/ui/screens/AccountScreen.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertFalse(accountSrc.contains("Akshanshi (User)"))
        assertFalse(accountSrc.contains("Rahul (Admin)"))
        assertFalse(accountSrc.contains("All Users"))
        assertFalse(accountSrc.contains("Rahul Security Key"))
        assertFalse(accountSrc.contains("Akshanshi Security Key"))

        val appSrc = listOf(
            "src/main/java/com/example/ui/PlannerApp.kt",
            "app/src/main/java/com/example/ui/PlannerApp.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertTrue(appSrc.contains("force_update_powered_by_footer"))
        assertTrue(appSrc.contains("Powered by Rahul Yadav"))
    }

    @Test
    fun timerRollover_multiDayRunningNeverFillsIntermediateMissedDaysWith86400() {
        val startCal = PlannerFormatting.istCalendar(0L).apply {
            set(2026, 11, 21, 23, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val nowCal = PlannerFormatting.istCalendar(0L).apply {
            set(2026, 11, 26, 0, 5, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val initial = PlannerAppData(
            owner = "Rahul Yadav",
            subjects = listOf(SubjectItem(id = "sub_1", name = "SOM", totalClasses = 5)),
            dailyStudySec = mapOf("2026-12-21" to mapOf("sub_1" to 300L)),
            timerSession = TimerSession(
                running = true,
                startedAt = startCal.timeInMillis,
                accumulatedSec = 600L,
                subId = "sub_1",
                sessionDate = "2026-12-21"
            )
        )
        val (rolled, changed) = TimerRolloverHelper.rolloverToToday(initial, "2026-12-26", nowCal.timeInMillis)
        assertTrue(changed)
        // Only startedDay gets credited (300 + 600 + 3600 = 4500s)
        assertEquals(4500L, rolled.dailyStudySec["2026-12-21"]?.get("sub_1"))
        // Skipped intermediate days MUST NOT be fabricated with 86400s
        assertNull(rolled.dailyStudySec["2026-12-22"])
        assertNull(rolled.dailyStudySec["2026-12-23"])
        assertNull(rolled.dailyStudySec["2026-12-24"])
        assertNull(rolled.dailyStudySec["2026-12-25"])
        assertNull(rolled.dailyStudySec["2026-12-26"])
        assertFalse(rolled.timerSession.running)
        assertNull(rolled.timerSession.startedAt)
        assertEquals(0L, rolled.timerSession.accumulatedSec)
        assertEquals("2026-12-26", rolled.timerSession.sessionDate)
    }

    @Test
    fun versionResetV1_0_gateDoesNotBlockCurrentVersionAndZeroDataLossMergeWorks() {
        val gate = AppUpdateGateConfig(
            minSupportedVersionCode = 1,
            latestVersionCode = 1,
            latestVersionName = "v1.0",
            forceUpdate = true
        )
        assertFalse(AppUpdateChecker.isUpdateRequired(1, "1.0", gate))
        assertEquals(0, AppUpdateChecker.compareVersionTags("v1.0", "1.0"))

        val current = DefaultCivilData.createUserState(AuthCredentials.USER_RAHUL).copy(
            dailyTaskTemplates = listOf(DailyTaskTemplate("tpl_cur", "Revise Soil")),
            dailyTasksByDate = mapOf("2026-12-26" to listOf(DailyTaskItem("dt_1", "Mock Test", done = true))),
            updatedAt = 2000L
        )
        val restored = DefaultCivilData.createUserState(AuthCredentials.USER_RAHUL).copy(
            dailyTaskTemplates = listOf(DailyTaskTemplate("tpl_old", "Practice PYQ")),
            dailyTasksByDate = mapOf("2026-12-26" to listOf(DailyTaskItem("dt_1", "Mock Test", done = false), DailyTaskItem("dt_2", "Notes", done = true))),
            updatedAt = 1000L
        )
        val merged = PlannerJsonCodec.mergePlanners(current, restored)
        assertTrue(merged.dailyTaskTemplates.any { it.id == "tpl_cur" })
        assertTrue(merged.dailyTaskTemplates.any { it.id == "tpl_old" })
        val mergedToday = merged.dailyTasksByDate["2026-12-26"].orEmpty()
        assertTrue(mergedToday.first { it.id == "dt_1" }.done)
        assertTrue(mergedToday.first { it.id == "dt_2" }.done)

        val notifId = com.example.notifications.RoutineReminderScheduler.notifIdFor("rr_morning")
        assertTrue(notifId >= com.example.notifications.PlannerNotifier.NOTIF_ID_REMINDER_BASE)
    }

    @Test
    fun securityHardening_urlSanitizerAndPinLimiterAndUiContractsHold() {
        assertEquals(
            "https://github.com/99696ry-droid/Aksara/releases/download/v1.0.1/AKSARA-v1.0.1.apk",
            AppUpdateChecker.sanitizeHttpsReleaseUrl("https://github.com/99696ry-droid/Aksara/releases/download/v1.0.1/AKSARA-v1.0.1.apk")
        )
        assertEquals(
            AppUpdateGateConfig.DEFAULT_RELEASE_URL,
            AppUpdateChecker.sanitizeHttpsReleaseUrl("http://github.com/99696ry-droid/Aksara/releases/latest")
        )
        assertEquals(
            AppUpdateGateConfig.DEFAULT_RELEASE_URL,
            AppUpdateChecker.sanitizeHttpsReleaseUrl("https://evil.example.com/fake.apk")
        )
        assertEquals(
            AppUpdateGateConfig.DEFAULT_RELEASE_URL,
            AppUpdateChecker.sanitizeHttpsReleaseUrl("https://user@github.com/fake.apk")
        )

        val v101Gate = AppUpdateGateConfig(
            minSupportedVersionCode = 2,
            latestVersionCode = 2,
            latestVersionName = "v1.0.1",
            forceUpdate = true
        )
        assertTrue(AppUpdateChecker.isUpdateRequired(1, "1.0", v101Gate))
        assertFalse(AppUpdateChecker.isUpdateRequired(2, "1.0.1", v101Gate))

        val limiter = com.example.data.PinAttemptLimiter(maxAttempts = 5, cooldownMs = 30_000L)
        for (attempt in 1..4) {
            assertEquals(0, limiter.recordFailure("pin_test", nowMs = 1_000L + attempt))
            assertEquals(0, limiter.remainingCooldownSec("pin_test", nowMs = 1_000L + attempt))
        }
        assertEquals(30, limiter.recordFailure("pin_test", nowMs = 2_000L))
        assertTrue(limiter.remainingCooldownSec("pin_test", nowMs = 10_000L) >= 22)
        assertEquals(0, limiter.remainingCooldownSec("pin_test", nowMs = 33_000L))

        limiter.recordFailure("reset_test", nowMs = 1_000L)
        limiter.reset("reset_test")
        assertEquals(0, limiter.remainingCooldownSec("reset_test", nowMs = 1_001L))

        val chartsSrc = listOf(
            "src/main/java/com/example/ui/components/StudyChartsSection.kt",
            "app/src/main/java/com/example/ui/components/StudyChartsSection.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertTrue(chartsSrc.contains("weeklyTargetLabel"))
        assertTrue(chartsSrc.contains("monthlyTargetLabel"))
        assertTrue(chartsSrc.contains("value = weekSummaryDisplay"))
        assertTrue(chartsSrc.contains("value = monthSummaryDisplay"))
        assertFalse(chartsSrc.contains("value = \"${'$'}activeDayAchieved / ${'$'}dailyTargetLabel\""))

        val dashSrc = listOf(
            "src/main/java/com/example/ui/screens/DashboardScreen.kt",
            "app/src/main/java/com/example/ui/screens/DashboardScreen.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertTrue(dashSrc.contains("active_subject_calendar_grid_"))
        assertFalse(dashSrc.contains("Live: ${'$'}singularUnit"))
        assertFalse(dashSrc.contains("\"${'$'}unitLabel (1–${'$'}{sub.totalClasses})\""))

        val manifestSrc = listOf(
            "src/main/AndroidManifest.xml",
            "app/src/main/AndroidManifest.xml"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertTrue(manifestSrc.contains("android:allowBackup=\"false\""))

        val mainActSrc = listOf(
            "src/main/java/com/example/MainActivity.kt",
            "app/src/main/java/com/example/MainActivity.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertTrue(mainActSrc.contains("FLAG_SECURE"))
    }

    @Test
    fun v102_motivationConfig_deviceSlots_adminBackup_andGraphHeaders() {
        // 1. AuthConfig motivation quote defaults & codec contract
        val cfg = AuthConfig(
            motivationEnabled = false,
            motivationIntervalMinutes = 120,
            motivationQuotes = listOf("Focus beats fatigue.", "Finish today's target!"),
            updatedAt = 99_000L
        )
        assertFalse(cfg.motivationEnabled)
        assertEquals(120, cfg.motivationIntervalMinutes)
        assertEquals(listOf("Focus beats fatigue.", "Finish today's target!"), cfg.motivationQuotes)
        val modelsSrc = listOf(
            "src/main/java/com/example/data/PlannerModels.kt",
            "app/src/main/java/com/example/data/PlannerModels.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertTrue(modelsSrc.contains("put(\"motivationEnabled\""))
        assertTrue(modelsSrc.contains("put(\"motivationIntervalMinutes\""))
        assertTrue(modelsSrc.contains("put(\"motivationQuotes\""))

        // 2. DeviceSessionGuard allows max 2 slots (1 google + 1 admin_master) and blocks duplicate active device in same slot
        val now = 1_000_000L
        val slotGoogle = com.example.data.DeviceSessionSlot(
            method = com.example.data.DeviceSessionGuard.SLOT_GOOGLE,
            deviceId = "dev_phone_1",
            updatedAt = now - 60_000L
        )
        val slotMaster = com.example.data.DeviceSessionSlot(
            method = com.example.data.DeviceSessionGuard.SLOT_MASTER,
            deviceId = "dev_tablet_2",
            updatedAt = now - 60_000L
        )
        assertTrue(com.example.data.DeviceSessionGuard.isSlotAllowed(slotGoogle, "dev_phone_1", now))
        assertFalse(com.example.data.DeviceSessionGuard.isSlotAllowed(slotGoogle, "dev_other_3", now))
        assertTrue(com.example.data.DeviceSessionGuard.isSlotAllowed(slotGoogle, "dev_other_3", now + 20L * 60_000L))
        assertEquals(
            2,
            com.example.data.DeviceSessionGuard.countActiveSlots(
                mapOf(slotGoogle.method to slotGoogle, slotMaster.method to slotMaster),
                now
            )
        )

        // 3. Version gate blocks v1.0.1 (code 2) when v1.0.2 (code 3) is active
        val v102Gate = AppUpdateGateConfig(
            minSupportedVersionCode = 3,
            latestVersionCode = 3,
            latestVersionName = "v1.0.2",
            forceUpdate = true
        )
        assertTrue(AppUpdateChecker.isUpdateRequired(2, "1.0.1", v102Gate))
        assertFalse(AppUpdateChecker.isUpdateRequired(3, "1.0.2", v102Gate))

        // 4. Backup card is strictly gated to Admin in AccountScreen
        val accountSrc = listOf(
            "src/main/java/com/example/ui/screens/AccountScreen.kt",
            "app/src/main/java/com/example/ui/screens/AccountScreen.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertTrue(accountSrc.contains("if (isAdminRahul) item {"))
        assertFalse(accountSrc.contains("account_motivation_card"))

        val dashSrc = listOf(
            "src/main/java/com/example/ui/screens/DashboardScreen.kt",
            "app/src/main/java/com/example/ui/screens/DashboardScreen.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertTrue(dashSrc.contains("dashboard_sync_button"))
        assertFalse(dashSrc.contains("open_black_timer_btn"))
        assertTrue(dashSrc.contains("detectTapGestures(onDoubleTap = { onOpenBlackTimer() })"))
        assertTrue(dashSrc.contains("dashboard_lock_button"))
        assertTrue(dashSrc.contains("dashboard_calendar_button"))
        assertFalse(dashSrc.contains("🌙 Glow Screen"))
        assertFalse(dashSrc.contains("• Live Running"))

        // 5. Chat Lock lives strictly inside ChatScreen rather than SecuritySettingsSection
        val chatSrc = listOf(
            "src/main/java/com/example/ui/screens/ChatScreen.kt",
            "app/src/main/java/com/example/ui/screens/ChatScreen.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertTrue(chatSrc.contains("chat_lock_settings_button"))

        // 6. Weekly/Monthly graph headers no longer duplicate summary badge before Share icon
        val chartsSrc = listOf(
            "src/main/java/com/example/ui/components/StudyChartsSection.kt",
            "app/src/main/java/com/example/ui/components/StudyChartsSection.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertFalse(chartsSrc.contains("text = weekSummaryDisplay"))
        assertFalse(chartsSrc.contains("text = monthSummaryDisplay"))
    }

    @Test
    fun masterPassword_pairsStrictlyWithMatchingGoogleEmailAndKeepsFirebaseSession() {
        val cfg = AuthConfig()
        val adminUser = AuthCredentials.authenticateByMasterPasswordOnly("RahulAkshanshi", cfg)
        val regularUser = AuthCredentials.authenticateByMasterPasswordOnly("AkshanshiRahul", cfg)
        assertEquals(AuthCredentials.USER_RAHUL, adminUser)
        assertEquals("99696ry@gmail.com", AuthCredentials.authorizedEmailOf(adminUser!!))
        assertEquals(AuthCredentials.USER_AKSHANSHI, regularUser)
        assertEquals("akshanshiy@gmail.com", AuthCredentials.authorizedEmailOf(regularUser!!))
        assertNull(AuthCredentials.authenticateByMasterPasswordOnly("UnknownPass", cfg))
        assertNull(AuthCredentials.authenticateByMasterPasswordOnly("Rahul&Akshanshi", cfg))
        assertNull(AuthCredentials.resolveUserByAuthorizedEmail("newaccount@gmail.com", isEmailVerified = true))

        val loginSrc = listOf(
            "src/main/java/com/example/ui/screens/LoginScreen.kt",
            "app/src/main/java/com/example/ui/screens/LoginScreen.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertTrue(loginSrc.contains("Password"))
        assertTrue(loginSrc.contains("admin_password_input"))
    }

    @Test
    fun adminNotesFiveTapSecretAccess_guardedToAdminAndAccountScreenClean() {
        val appSrc = listOf(
            "src/main/java/com/example/ui/PlannerApp.kt",
            "app/src/main/java/com/example/ui/PlannerApp.kt"
        ).first { File(it).exists() }.let { File(it).readText() }

        // Notes 5-tap is strictly guarded to Admin (Rahul)
        assertTrue(appSrc.contains("tab == AppTab.NOTES && currentUser == AuthCredentials.USER_RAHUL"))
        assertTrue(appSrc.contains("notesTapTimestamps.filter"))
        assertTrue(appSrc.contains("showAdminNotesSecretDialog"))

        val accountSrc = listOf(
            "src/main/java/com/example/ui/screens/AccountScreen.kt",
            "app/src/main/java/com/example/ui/screens/AccountScreen.kt"
        ).first { File(it).exists() }.let { File(it).readText() }

        // Switch account card/button removed from Account/Login screen
        assertFalse(accountSrc.contains("showUserSwitchDialog"))
        assertFalse(accountSrc.contains("onSwitchUserByPassword"))
    }

    @Test
    fun v103_notesBlackScreenFixed_noHintsOnSecurityOrBackup_andDirectDarkMode() {
        // 1. Verify MainActivity no longer secures window on Notes or Chat tab
        val mainActSrc = listOf(
            "src/main/java/com/example/MainActivity.kt",
            "app/src/main/java/com/example/MainActivity.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertFalse(mainActSrc.contains("AppTab.NOTES && uiState.plannerData.security.lockNotes"))
        assertFalse(mainActSrc.contains("AppTab.CHAT && uiState.plannerData.security.lockChat"))

        // 2. Verify SecuritySettingsSection has zero hints (no "2 ON" or activeCount badge)
        val secSrc = listOf(
            "src/main/java/com/example/ui/components/SecuritySettingsSection.kt",
            "app/src/main/java/com/example/ui/components/SecuritySettingsSection.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertFalse(secSrc.contains("activeCount"))
        assertFalse(secSrc.contains("ON\" else \"All OFF\""))

        // 3. Verify AccountScreen backup card has no "Auto ON" hint
        val accountSrc = listOf(
            "src/main/java/com/example/ui/screens/AccountScreen.kt",
            "app/src/main/java/com/example/ui/screens/AccountScreen.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertFalse(accountSrc.contains("\"Auto ON\""))

        // 4. Verify dark mode toggle is direct without confirmation popup
        assertTrue(accountSrc.contains("onClick = { onToggleDarkMode(!state.isDarkMode) }"))
    }

    @Test
    fun v105_consolidatedMaster_chatLockInsideChat_notesDeleteHidden_andBoldTarget() {
        val secSrc = listOf(
            "src/main/java/com/example/ui/components/SecuritySettingsSection.kt",
            "app/src/main/java/com/example/ui/components/SecuritySettingsSection.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertFalse(secSrc.contains("compact_chat_lock_btn"))
        assertTrue(secSrc.contains("admin_master_password_btn"))

        val notesSrc = listOf(
            "src/main/java/com/example/ui/screens/NotesScreen.kt",
            "app/src/main/java/com/example/ui/screens/NotesScreen.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertFalse(notesSrc.contains("delete_note_${'$'}{note.id}"))
        assertTrue(notesSrc.contains("editor_delete_note_btn"))

        val accountSrc = listOf(
            "src/main/java/com/example/ui/screens/AccountScreen.kt",
            "app/src/main/java/com/example/ui/screens/AccountScreen.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertTrue(accountSrc.contains("Target: ${'$'}{data.examTitle}"))
        assertTrue(accountSrc.contains("admin_master_enable_switch"))
        assertTrue(accountSrc.contains("admin_master_pass_reset"))

        val appSrc = listOf(
            "src/main/java/com/example/ui/PlannerApp.kt",
            "app/src/main/java/com/example/ui/PlannerApp.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertTrue(appSrc.contains("admin_notes_secret_biometric_btn"))
        assertTrue(appSrc.contains("switchAccountByBiometric"))
    }

    @Test
    fun v106_glowDoubleTap_batteryFriendly_boldHeader_plannerFab_andBackReturn() {
        val mainActSrc = listOf(
            "src/main/java/com/example/MainActivity.kt",
            "app/src/main/java/com/example/MainActivity.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertTrue(mainActSrc.contains("val showOverLockForTimer = keepAwakeForGlow"))

        val glowSrc = listOf(
            "src/main/java/com/example/ui/components/BlackScreenTimerOverlay.kt",
            "app/src/main/java/com/example/ui/components/BlackScreenTimerOverlay.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertFalse(glowSrc.contains("rememberInfiniteTransition"))
        assertTrue(glowSrc.contains("detectTapGestures(onDoubleTap = { onExit() })"))

        val plannerSrc = listOf(
            "src/main/java/com/example/ui/screens/PlannerScreen.kt",
            "app/src/main/java/com/example/ui/screens/PlannerScreen.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertTrue(plannerSrc.contains("SmallFloatingActionButton"))
        assertFalse(plannerSrc.contains("Add items and activate on Dashboard anytime"))

        val appSrc = listOf(
            "src/main/java/com/example/ui/PlannerApp.kt",
            "app/src/main/java/com/example/ui/PlannerApp.kt"
        ).first { File(it).exists() }.let { File(it).readText() }
        assertTrue(appSrc.contains("returnToAdminFromSecretSwitch"))
    }
}
