package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.StudyAnalytics
import com.example.data.SubjectItem
import com.example.data.TestRecordEntry
import com.example.ui.PlannerFilter
import com.example.ui.PlannerUiState
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.SubjectEditorDialog
import com.example.ui.components.TestScoreRecordDialog
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessBorder
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningBorder
import java.util.Locale

private data class PlannerConfirmRequest(
    val title: String,
    val message: String,
    val confirmLabel: String = "Confirm",
    val isDestructive: Boolean = false,
    val action: () -> Unit
)

@Composable
fun PlannerScreen(
    state: PlannerUiState,
    onSetFilter: (PlannerFilter) -> Unit,
    onAddSubject: (String, String, Int, String) -> Unit,
    onEditSubject: (String, String, String, Int, String?) -> Unit,
    onResetSubject: (String) -> Unit,
    onDeleteSubject: (String) -> Unit,
    onToggleDashboardActive: (String) -> Unit,
    onTogglePlannerClassComplete: (String, Int) -> Unit,
    onLogTestRecord: (subId: String, correct: Int, wrong: Int, skipped: Int, unitNumber: Int, marksScored: Double, totalMarks: Double) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editingSubject by remember { mutableStateOf<SubjectItem?>(null) }
    var pendingClassToggle by remember { mutableStateOf<Triple<SubjectItem, Int, Boolean>?>(null) }
    var scoreDialogTarget by remember { mutableStateOf<Pair<SubjectItem, Int>?>(null) }
    var pendingConfirm by remember { mutableStateOf<PlannerConfirmRequest?>(null) }
    var selectedKindFilter by remember { mutableStateOf<String?>(null) }

    val subjects = state.plannerData.subjects
    val totalSubjects = subjects.size
    val completedCount = subjects.count { it.isFullyComplete() }
    val pendingCount = (totalSubjects - completedCount).coerceAtLeast(0)
    val overallProgress = remember(subjects) { StudyAnalytics.overallSyllabusProgress(subjects) }
    val allTestRecords = remember(state.plannerData.dailyTestRecords) {
        state.plannerData.dailyTestRecords.values.flatten().sortedByDescending { it.timestamp }
    }
    val testRecordsBySubId = remember(allTestRecords) {
        allTestRecords.groupBy { it.itemId }
    }

    val filtered = remember(subjects, state.plannerFilter, selectedKindFilter) {
        val byCompletion = when (state.plannerFilter) {
            PlannerFilter.ALL -> subjects
            PlannerFilter.COMPLETED -> subjects.filter { it.isFullyComplete() }
            PlannerFilter.NON_COMPLETED -> subjects.filter { !it.isFullyComplete() }
        }
        val byKind = if (selectedKindFilter == null) byCompletion else byCompletion.filter { it.kind == selectedKindFilter }
        byKind.sortedBy { if (it.isFullyComplete()) 1 else 0 }
    }

    val isDark = LocalIsDarkTheme.current
    val headerBrush = remember(isDark) {
        val colors = if (isDark) {
            listOf(Color(0xFF1A251E), Color(0xFF131B16))
        } else {
            listOf(Color(0xFFF6F9F4), Color(0xFFEAF2E7))
        }
        Brush.linearGradient(colors)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerBrush)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "📚 Study Planner",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.5.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                "Add items and activate on Dashboard anytime",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { showAddDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(9.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 36.dp)
                                .testTag("planner_add_item_btn")
                        ) {
                            Text("+ Add", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatTile(
                            label = "Total Items",
                            count = totalSubjects,
                            bg = MaterialTheme.colorScheme.background,
                            textColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            label = "Completed",
                            count = completedCount,
                            bg = MaterialTheme.colorScheme.secondaryContainer,
                            textColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            label = "Remaining",
                            count = pendingCount,
                            bg = if (isDark) Color(0xFF2D2317) else Color(0xFFFFF3DF),
                            textColor = if (isDark) Color(0xFFF6CE87) else Color(0xFF8C5300),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("planner_overall_progress")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "📊 Overall Progress (${overallProgress.completedUnits}/${overallProgress.totalUnits} units)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "${overallProgress.completedPercent}% Done",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = StatusSuccess
                                )
                                Text(
                                    text = "• ${overallProgress.remainingPercent}% Left",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusWarning
                                )
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PlannerFilter.entries.forEach { filter ->
                            val selected = state.plannerFilter == filter
                            Surface(
                                shape = CircleShape,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSetFilter(filter) }
                                    .testTag("planner_filter_${filter.name.lowercase()}")
                            ) {
                                Text(
                                    text = filter.label,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    // Kind Filter Chips (Subject / Practice / Book / Testbook)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val kindTabs = listOf(
                            null to "All Types",
                            SubjectItem.KIND_SUBJECT to "📘 Subject",
                            SubjectItem.KIND_PRACTICE to "✍️ Practice",
                            SubjectItem.KIND_BOOK to "📖 Book",
                            SubjectItem.KIND_TESTBOOK to "📝 Testbook"
                        )
                        kindTabs.forEach { (kindKey, label) ->
                            val picked = selectedKindFilter == kindKey
                            Surface(
                                shape = CircleShape,
                                color = if (picked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { selectedKindFilter = kindKey }
                                    .testTag("planner_kind_filter_${kindKey?.lowercase() ?: "all"}")
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (picked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "No items found in this filter.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            itemsIndexed(filtered, key = { _, item -> item.id }) { idx, sub ->
                val itemTests = testRecordsBySubId[sub.id].orEmpty()
                MasterSubjectCard(
                    serialNumber = idx + 1,
                    sub = sub,
                    itemTests = itemTests,
                    onToggleActive = {
                        if (sub.isFullyComplete() && !sub.isActiveOnDashboard) {
                            onToggleDashboardActive(sub.id)
                        } else {
                            val willAdd = !sub.isActiveOnDashboard
                            pendingConfirm = PlannerConfirmRequest(
                                title = if (willAdd) "➕ Activate on Dashboard?" else "➖ Remove from Dashboard?",
                                message = "${if (willAdd) "Activate" else "Remove"} \"${sub.name}\" on Dashboard?"
                            ) { onToggleDashboardActive(sub.id) }
                        }
                    },
                    onEdit = { editingSubject = sub },
                    onLogScore = {
                        scoreDialogTarget = sub to (sub.currentClassIdx + 1)
                    },
                    onClassTap = { idx ->
                        val steps = sub.classSteps.getOrNull(idx) ?: listOf(false, false, false)
                        val currentlyDone = steps[0] && steps[1] && steps[2]
                        pendingClassToggle = Triple(sub, idx, !currentlyDone)
                    }
                )
            }
        }
    }

    if (showAddDialog) {
        SubjectEditorDialog(
            existing = null,
            onSave = { name, prio, total, kind ->
                showAddDialog = false
                pendingConfirm = PlannerConfirmRequest(
                    title = "➕ Add New Item?",
                    message = "Add \"$name\" ($prio, $total ${SubjectItem.unitLabelFor(kind)}) to Planner?"
                ) { onAddSubject(name, prio, total, kind) }
            },
            onDismiss = { showAddDialog = false }
        )
    }

    editingSubject?.let { sub ->
        SubjectEditorDialog(
            existing = sub,
            onSave = { name, prio, total, kind ->
                editingSubject = null
                pendingConfirm = PlannerConfirmRequest(
                    title = "✏️ Save Changes?",
                    message = "Update \"$name\" ($prio, $total ${SubjectItem.unitLabelFor(kind)})?"
                ) { onEditSubject(sub.id, name, prio, total, kind) }
            },
            onReset = {
                onResetSubject(sub.id)
                editingSubject = null
            },
            onDelete = {
                onDeleteSubject(sub.id)
                editingSubject = null
            },
            onDismiss = { editingSubject = null }
        )
    }

    pendingClassToggle?.let { (sub, idx, willComplete) ->
        val unitName = SubjectItem.shortUnitSingularFor(sub.kind)
        ConfirmActionDialog(
            title = "📘 Update $unitName #${idx + 1}?",
            message = "Mark ${sub.name} $unitName #${idx + 1} as ${if (willComplete) "Complete" else "Pending"}?",
            confirmLabel = if (willComplete) "Mark Complete" else "Mark Pending",
            onConfirm = {
                onTogglePlannerClassComplete(sub.id, idx)
                pendingClassToggle = null
                if (willComplete && (sub.kind == SubjectItem.KIND_TESTBOOK || sub.kind == SubjectItem.KIND_PRACTICE)) {
                    scoreDialogTarget = sub to (idx + 1)
                }
            },
            onDismiss = { pendingClassToggle = null }
        )
    }

    scoreDialogTarget?.let { (sub, unitNum) ->
        TestScoreRecordDialog(
            itemTitle = sub.name,
            unitNumber = unitNum,
            onSave = { correct, wrong, skipped, marksScored, totalMarks ->
                scoreDialogTarget = null
                val mStr = String.format(Locale.US, "%.1f", marksScored).removeSuffix(".0")
                val tStr = String.format(Locale.US, "%.1f", totalMarks).removeSuffix(".0")
                val att = (correct + wrong).coerceAtLeast(1)
                val acc = ((correct * 100.0) / att).toInt().coerceIn(0, 100)
                pendingConfirm = PlannerConfirmRequest(
                    title = "📝 Save Test Score?",
                    message = "${sub.name} (Test #$unitNum):\n🏆 Marks: $mStr/$tStr | 🎯 Accuracy: $acc%\n✅ Correct: $correct | ❌ Wrong: $wrong | ⏭️ Skipped: $skipped",
                    confirmLabel = "Yes, Save"
                ) {
                    onLogTestRecord(sub.id, correct, wrong, skipped, unitNum, marksScored, totalMarks)
                }
            },
            onDismiss = { scoreDialogTarget = null }
        )
    }

    pendingConfirm?.let { req ->
        ConfirmActionDialog(
            title = req.title,
            message = req.message,
            confirmLabel = req.confirmLabel,
            isDestructive = req.isDestructive,
            onConfirm = {
                val act = req.action
                pendingConfirm = null
                act()
            },
            onDismiss = { pendingConfirm = null }
        )
    }
}

@Composable
private fun StatTile(
    label: String,
    count: Int,
    bg: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(count.toString(), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = textColor)
            Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MasterSubjectCard(
    serialNumber: Int,
    sub: SubjectItem,
    itemTests: List<TestRecordEntry>,
    onToggleActive: () -> Unit,
    onEdit: () -> Unit,
    onLogScore: () -> Unit,
    onClassTap: (Int) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val doneCount = sub.completedClassesCount()
    val fullDone = sub.isFullyComplete()
    val subjectPct = sub.completionPercent()
    val unitLabel = SubjectItem.unitLabelFor(sub.kind)
    val supportsTestScore = sub.kind == SubjectItem.KIND_TESTBOOK || sub.kind == SubjectItem.KIND_PRACTICE

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (fullDone) StatusSuccessBorder else MaterialTheme.colorScheme.outlineVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Surface(
                        color = if (fullDone) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "#$serialNumber",
                            color = if (fullDone) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        sub.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = CircleShape
                    ) {
                        Text(
                            SubjectItem.badgeFor(sub.kind),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    val prioBg = when (sub.priority.uppercase(Locale.US)) {
                        "HIGH" -> if (isDark) Color(0xFF332418) else Color(0xFFFFEED9)
                        "MEDIUM" -> if (isDark) Color(0xFF1D2E25) else Color(0xFFE6F2EA)
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    val prioText = when (sub.priority.uppercase(Locale.US)) {
                        "HIGH" -> if (isDark) Color(0xFFF7C785) else Color(0xFF935000)
                        "MEDIUM" -> if (isDark) Color(0xFF95D5B2) else Color(0xFF1B4332)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        color = prioBg,
                        shape = CircleShape
                    ) {
                        Text(
                            sub.priority,
                            color = prioText,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (supportsTestScore) {
                        OutlinedButton(
                            onClick = onLogScore,
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("planner_log_score_${sub.id}")
                        ) {
                            Text("📝 Score", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Button(
                        onClick = onToggleActive,
                        enabled = !fullDone || sub.isActiveOnDashboard,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when {
                                fullDone -> MaterialTheme.colorScheme.secondaryContainer
                                sub.isActiveOnDashboard -> StatusSuccess
                                else -> MaterialTheme.colorScheme.primary
                            }
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = when {
                                fullDone -> "✓ 100%"
                                sub.isActiveOnDashboard -> "✓ Active"
                                else -> "+ Add"
                            },
                            color = when {
                                fullDone -> MaterialTheme.colorScheme.onSecondaryContainer
                                sub.isActiveOnDashboard -> Color.White
                                else -> MaterialTheme.colorScheme.onPrimary
                            },
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit ${sub.name}",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "$unitLabel ($doneCount/${sub.totalClasses}) • $subjectPct%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                val statusBg = when {
                    fullDone -> MaterialTheme.colorScheme.secondaryContainer
                    isDark -> Color(0xFF2D2317)
                    else -> Color(0xFFFFF3DF)
                }
                val statusText = when {
                    fullDone -> MaterialTheme.colorScheme.onSecondaryContainer
                    isDark -> Color(0xFFF6CE87)
                    else -> Color(0xFF8C5300)
                }
                Surface(
                    color = statusBg,
                    shape = CircleShape
                ) {
                    Text(
                        if (fullDone) "DONE" else "REMAINING",
                        color = statusText,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((subjectPct / 100f).coerceIn(0f, 1f))
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(if (fullDone) StatusSuccess else MaterialTheme.colorScheme.primary)
                )
            }

            if (supportsTestScore) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "📝 Separate Test / Practice Track • ${itemTests.size} score(s) recorded",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            } else {
                val stepLabels = SubjectItem.stepShortLabelsFor(sub.kind)
                Text(
                    text = "3-Step Track: ${stepLabels.joinToString("  •  ")}",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (itemTests.isNotEmpty()) {
                val sumC = itemTests.sumOf { it.correctCount }
                val sumW = itemTests.sumOf { it.wrongCount }
                val sumS = itemTests.sumOf { it.skippedCount }
                val latest = itemTests.first()
                val att = (sumC + sumW).coerceAtLeast(1)
                val overallAcc = ((sumC * 100.0) / att).toInt().coerceIn(0, 100)
                val mScored = String.format(Locale.US, "%.1f", latest.effectiveMarks()).removeSuffix(".0")
                val mTotal = String.format(Locale.US, "%.1f", latest.effectiveTotalMarks()).removeSuffix(".0")
                val accColor = when {
                    overallAcc >= 80 -> StatusSuccess
                    overallAcc >= 55 -> StatusWarning
                    else -> StatusDanger
                }
                val accBadgeText = when {
                    overallAcc >= 85 -> "🌟 Excellent"
                    overallAcc >= 70 -> "✅ Good Accuracy"
                    overallAcc >= 50 -> "📈 Keep Improving"
                    else -> "⚠️ Needs Focus"
                }

                Surface(
                    color = MaterialTheme.colorScheme.background,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("planner_test_analytics_${sub.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "🏆 Marks: $mScored/$mTotal${if (latest.unitNumber > 0) " (Test #${latest.unitNumber})" else ""}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Surface(
                                color = accColor.copy(alpha = 0.16f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, accColor.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "$overallAcc% • $accBadgeText",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { (overallAcc / 100f).coerceIn(0f, 1f) },
                            color = accColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(CircleShape)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "✅ Correct: $sumC",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "❌ Wrong: $sumW",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "⏭️ Skipped: $sumS",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                (0 until sub.totalClasses).chunked(8).forEach { rowIndices ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        rowIndices.forEach { i ->
                            val st = sub.classSteps.getOrNull(i) ?: listOf(false, false, false)
                            val cDone = st.count { it }
                            val bg = when {
                                cDone == 3 -> MaterialTheme.colorScheme.secondaryContainer
                                cDone > 0 -> MaterialTheme.colorScheme.tertiaryContainer
                                isDark -> Color(0xFF23252A)
                                else -> Color(0xFFF4EFE7)
                            }
                            val border = when {
                                cDone == 3 -> StatusSuccessBorder
                                cDone > 0 -> StatusWarningBorder
                                isDark -> Color(0xFF3E424B)
                                else -> Color(0xFFD6CCBE)
                            }
                            val tc = when {
                                cDone == 3 -> MaterialTheme.colorScheme.onSecondaryContainer
                                cDone > 0 -> MaterialTheme.colorScheme.onTertiaryContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = bg,
                                border = BorderStroke(1.dp, border),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onClassTap(i) }
                            ) {
                                Text(
                                    text = "${i + 1}",
                                    color = tc,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 3.dp)
                                )
                            }
                        }
                        repeat(8 - rowIndices.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
