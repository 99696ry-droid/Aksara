package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import com.example.data.StudyAnalytics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import com.example.data.CallMode
import com.example.data.CallSignal
import com.example.data.DayHistory
import com.example.data.PlannerAppData
import com.example.data.PlannerFormatting
import com.example.data.StudyTaskPlanner
import com.example.data.SubjectItem
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessBorder
import com.example.ui.theme.WaCallStageCard
import com.example.ui.theme.WaCallStageDark

private object DataUrlBitmapCache {
    val cache = LruCache<String, ImageBitmap>(24)
}

@Composable
fun rememberDataUrlBitmap(dataUrl: String?): ImageBitmap? {
    return remember(dataUrl) {
        if (dataUrl.isNullOrBlank()) return@remember null
        val cacheKey = "${dataUrl.length}_${dataUrl.hashCode()}"
        DataUrlBitmapCache.cache.get(cacheKey)?.let { return@remember it }
        runCatching {
            val base64Part = (if (dataUrl.contains(",")) dataUrl.substringAfter(",") else dataUrl).trim()
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 1440 || bounds.outHeight / sample > 1440) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()?.also { bmp ->
                DataUrlBitmapCache.cache.put(cacheKey, bmp)
            }
        }.getOrNull()
    }
}

@Composable
fun UserAvatar(
    photoDataUrl: String,
    size: Dp,
    fallbackEmoji: String = "👷",
    fallbackText: String? = null,
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    textColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    borderColor: Color? = null,
    borderWidth: Dp = 1.5.dp,
    modifier: Modifier = Modifier
) {
    val bmp = rememberDataUrlBitmap(photoDataUrl)
    val baseModifier = modifier
        .size(size)
        .clip(CircleShape)
        .background(backgroundColor)
        .let { m ->
            if (borderColor != null) m.border(borderWidth, borderColor, CircleShape) else m
        }
    Box(
        modifier = baseModifier,
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = "Profile photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (!fallbackText.isNullOrBlank()) {
            Text(
                text = fallbackText,
                color = textColor,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.42f).sp
            )
        } else {
            Text(text = fallbackEmoji, fontSize = (size.value * 0.48f).sp)
        }
    }
}

@Composable
fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmLabel: String = "Confirm",
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun SimpleTextInputDialog(
    title: String,
    label: String,
    initialValue: String,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    confirmLabel: String = "Confirm Save",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                placeholder = { if (placeholder.isNotBlank()) Text(placeholder) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(value) }) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubjectEditorDialog(
    existing: SubjectItem?,
    onSave: (name: String, priority: String, totalClasses: Int, kind: String) -> Unit,
    onReset: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var priority by remember(existing) { mutableStateOf(existing?.priority ?: "HIGH") }
    var kind by remember(existing) { mutableStateOf(existing?.kind ?: SubjectItem.KIND_SUBJECT) }
    var classesText by remember(existing) { mutableStateOf((existing?.totalClasses ?: 20).toString()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val kindOptions = remember {
        listOf(
            SubjectItem.KIND_SUBJECT to "📘 Subject",
            SubjectItem.KIND_PRACTICE to "✍️ Practice",
            SubjectItem.KIND_BOOK to "📖 Book",
            SubjectItem.KIND_TESTBOOK to "📝 Testbook"
        )
    }

    if (showResetConfirm && onReset != null) {
        ConfirmActionDialog(
            title = "↺ Reset Item?",
            message = "All completed progress, revisions, and saved study time for ${existing?.name ?: "this item"} will be reset to 0.",
            confirmLabel = "Yes, Reset",
            isDestructive = true,
            onConfirm = {
                showResetConfirm = false
                onReset()
            },
            onDismiss = { showResetConfirm = false }
        )
        return
    }

    if (showDeleteConfirm && onDelete != null) {
        ConfirmActionDialog(
            title = "⚠️ Confirm Delete",
            message = "Are you sure you want to delete ${existing?.name ?: "this item"}?",
            confirmLabel = "Yes, Delete",
            isDestructive = true,
            onConfirm = {
                showDeleteConfirm = false
                onDelete()
            },
            onDismiss = { showDeleteConfirm = false }
        )
        return
    }

    val unitCountLabel = "Total ${SubjectItem.unitLabelFor(kind)}"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (existing == null) "➕ Add Planner Item" else "✏️ Edit: ${existing.name}",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Category / Type", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    kindOptions.forEach { (k, label) ->
                        val selected = kind == k
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .clickable { kind = k }
                                .testTag("subject_kind_${k.lowercase()}")
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("subject_name_input")
                )

                Text("Priority", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("HIGH", "MEDIUM", "LOW").forEach { p ->
                        val selected = priority == p
                        OutlinedButton(
                            onClick = { priority = p },
                            colors = if (selected) {
                                ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            } else ButtonDefaults.outlinedButtonColors(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(p, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                OutlinedTextField(
                    value = classesText,
                    onValueChange = { classesText = it.filter { ch -> ch.isDigit() } },
                    label = { Text(unitCountLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("subject_total_units_input")
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (existing != null && onReset != null) {
                    OutlinedButton(
                        onClick = { showResetConfirm = true }
                    ) {
                        Text("↺ Reset", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (existing != null && onDelete != null) {
                    Button(
                        onClick = { showDeleteConfirm = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("🗑️")
                    }
                }
                Button(
                    onClick = {
                        val total = classesText.toIntOrNull()?.coerceIn(1, 500) ?: 10
                        if (name.isNotBlank()) {
                            onSave(name, priority, total, kind)
                        }
                    },
                    modifier = Modifier.testTag("subject_editor_save_btn")
                ) {
                    Text(if (existing == null) "Add" else "Save")
                }
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun TestScoreRecordDialog(
    itemTitle: String,
    unitNumber: Int = 0,
    onSave: (correctCount: Int, wrongCount: Int, skippedCount: Int, marksScored: Double, totalMarks: Double) -> Unit,
    onDismiss: () -> Unit
) {
    var correctText by remember { mutableStateOf("") }
    var wrongText by remember { mutableStateOf("") }
    var skippedText by remember { mutableStateOf("") }
    var marksText by remember { mutableStateOf("") }
    var totalMarksText by remember { mutableStateOf("") }

    val cVal = correctText.toIntOrNull() ?: 0
    val wVal = wrongText.toIntOrNull() ?: 0
    val attempted = cVal + wVal
    val previewAcc = if (attempted > 0) ((cVal * 100.0) / attempted).toInt().coerceIn(0, 100) else 0
    val unitLabel = if (unitNumber > 0) " (Test #$unitNumber)" else ""

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "📝 Test Score$unitLabel — $itemTitle",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = correctText,
                        onValueChange = { correctText = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text("✅ Correct") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).testTag("test_score_correct_input")
                    )
                    OutlinedTextField(
                        value = wrongText,
                        onValueChange = { wrongText = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text("❌ Wrong") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).testTag("test_score_wrong_input")
                    )
                    OutlinedTextField(
                        value = skippedText,
                        onValueChange = { skippedText = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text("⏭️ Skipped") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).testTag("test_score_skipped_input")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = marksText,
                        onValueChange = { raw ->
                            marksText = raw.filter { it.isDigit() || it == '.' || it == '-' }.take(7)
                        },
                        label = { Text("🏆 Marks Scored") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("test_score_marks_input")
                    )
                    OutlinedTextField(
                        value = totalMarksText,
                        onValueChange = { raw ->
                            totalMarksText = raw.filter { it.isDigit() || it == '.' }.take(6)
                        },
                        label = { Text("Total Marks") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("test_score_total_marks_input")
                    )
                }
                if (attempted > 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "🎯 Live Accuracy: $previewAcc% ($cVal/$attempted attempted)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val s = skippedText.toIntOrNull() ?: 0
                    val marks = marksText.toDoubleOrNull() ?: ((cVal * 2.0) - (wVal * 0.5))
                    val totMarks = totalMarksText.toDoubleOrNull() ?: ((cVal + wVal + s) * 2.0)
                    onSave(cVal, wVal, s, marks, totMarks)
                },
                enabled = correctText.isNotBlank() || wrongText.isNotBlank() || skippedText.isNotBlank() || marksText.isNotBlank(),
                modifier = Modifier.testTag("test_score_save_btn")
            ) {
                Text("Save Score")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun SecurityLockDialog(
    title: String = "🔒 App Security Lock",
    subtitle: String = "",
    allowBiometric: Boolean = true,
    onBiometricUnlocked: (() -> Unit)? = null,
    onVerify: (String) -> Boolean,
    onCancel: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val canBiometric = remember(context, allowBiometric, onBiometricUnlocked) {
        allowBiometric && onBiometricUnlocked != null && BiometricHelper.canAuthenticate(context)
    }
    var pinInput by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }
    var biometricError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(canBiometric) {
        if (canBiometric && onBiometricUnlocked != null) {
            BiometricHelper.authenticate(
                context = context,
                title = title,
                subtitle = "",
                negativeButtonText = "Password",
                onSuccess = onBiometricUnlocked,
                onError = { msg -> biometricError = msg }
            )
        }
    }

    Dialog(onDismissRequest = { onCancel?.invoke() }) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (canBiometric && onBiometricUnlocked != null) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            biometricError = null
                            BiometricHelper.authenticate(
                                context = context,
                                title = title,
                                subtitle = "",
                                negativeButtonText = "Password",
                                onSuccess = onBiometricUnlocked,
                                onError = { msg -> biometricError = msg }
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("security_biometric_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fingerprint,
                            contentDescription = "Unlock with Fingerprint",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Fingerprint Unlock", fontWeight = FontWeight.Bold)
                    }
                    if (!biometricError.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = biometricError.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 11.5.sp
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { raw ->
                        pinInput = raw
                        showError = false
                    },
                    label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("security_pin_input")
                )
                if (showError) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Incorrect password! Please enter the right password.",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    if (onCancel != null) {
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Back")
                        }
                    }
                    Button(
                        onClick = {
                            if (pinInput.trim().isEmpty() || !onVerify(pinInput)) {
                                showError = true
                            }
                        },
                        enabled = pinInput.trim().isNotEmpty(),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("security_unlock_button")
                    ) {
                        Text("🔓 Unlock")
                    }
                }
            }
        }
    }
}

@Composable
fun DateDetailDialog(
    dateStr: String,
    data: PlannerAppData,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("📊 Daily Report — $dateStr", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DateDetailContent(dateStr = dateStr, data = data)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    val reportText = StudyAnalytics.buildDayReportText(
                        data = data,
                        dateIso = dateStr,
                        ownerName = data.profile.name.ifBlank { data.owner }
                    )
                    sharePlainTextReport(context, "Share Daily Study Report", reportText)
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("day_report_share_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Share")
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
fun DateDetailContent(
    dateStr: String,
    data: PlannerAppData
) {
    val daySecs = data.dailyStudySec[dateStr] ?: emptyMap()
    val hist = data.dailyHistory[dateStr] ?: DayHistory()
    val testRecords = data.dailyTestRecords[dateStr].orEmpty()
    val dayTasks = remember(dateStr, data) {
        data.dailyTasksByDate[dateStr]
            ?: if (dateStr == PlannerFormatting.todayIso()) {
                StudyTaskPlanner.ensureTasksForDate(data, dateStr).dailyTasksByDate[dateStr].orEmpty()
            } else {
                emptyList()
            }
    }
    val doneTasksCount = dayTasks.count { it.done }
    val totalDaySec = daySecs.values.sum()
    val filteredCompleted = remember(hist.completedLog) {
        hist.completedLog.filterNot { it.startsWith("⏰ ") }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "⏱️ Total Study Time ($dateStr): ${PlannerFormatting.formatHMS(totalDaySec)}",
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(10.dp)
        )
    }

    // Daily Test / Question Practice Records
    if (testRecords.isNotEmpty()) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("date_detail_test_records_card")
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "📝 Question / Testbook Records",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                testRecords.forEach { rec ->
                    val unitTag = if (rec.unitNumber > 0) " • Test #${rec.unitNumber}" else ""
                    val mScored = String.format(java.util.Locale.US, "%.1f", rec.effectiveMarks()).removeSuffix(".0")
                    val mTotal = String.format(java.util.Locale.US, "%.1f", rec.effectiveTotalMarks()).removeSuffix(".0")
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${rec.title}$unitTag",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "🏆 $mScored/$mTotal • ${rec.accuracyPercent()}%",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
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
                                        text = "✅ Correct: ${rec.correctCount}",
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 3.dp)
                                    )
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "❌ Wrong: ${rec.wrongCount}",
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 3.dp)
                                    )
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "⏭️ Skipped: ${rec.skippedCount}",
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Daily Tasks breakdown in Study Day popup
    Surface(
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("date_detail_tasks_card")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "☑️ Daily Tasks",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                if (dayTasks.isNotEmpty()) {
                    val allDone = doneTasksCount == dayTasks.size
                    Surface(
                        color = if (allDone) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape
                    ) {
                        Text(
                            text = "$doneTasksCount / ${dayTasks.size} Done",
                            color = if (allDone) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (dayTasks.isEmpty()) {
                Text(
                    text = "No daily task records for this date.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                dayTasks.forEach { task ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (task.done) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.background,
                        border = BorderStroke(
                            1.dp,
                            if (task.done) StatusSuccessBorder else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (task.done) "✓" else "○",
                                    color = if (task.done) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = task.title,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (task.done) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                                    textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None
                                )
                            }
                            Surface(
                                color = if (task.done) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = if (task.done) "Done" else "Pending",
                                    color = if (task.done) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    Text(
        text = if (filteredCompleted.isNotEmpty()) {
            "✅ Completed Items: ${filteredCompleted.joinToString(", ")}"
        } else {
            "✅ Completed Items: No records for this date."
        },
        fontSize = 12.sp,
        color = if (filteredCompleted.isNotEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    )

    val activeOrLogged = data.subjects.filter { sub ->
        val sec = daySecs[sub.id] ?: 0L
        sec > 0L || sub.isActiveOnDashboard
    }

    val blankSec = (daySecs[com.example.data.DefaultCivilData.BLANK_STUDY_KEY] ?: 0L).coerceAtLeast(0L)
    if (blankSec > 0L) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text("⏱️ Blank (Other Study)", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 13.sp)
                Text(
                    "⏱️ Saved Timer: ${PlannerFormatting.formatHMS(blankSec)}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }

    if (activeOrLogged.isEmpty() && blankSec <= 0L) {
        Text("No study records found for this date.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        activeOrLogged.forEach { sub ->
            val sec = daySecs[sub.id] ?: 0L
            Surface(
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(sub.name, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 13.sp)
                    Text(
                        "⏱️ Timer: ${PlannerFormatting.formatHMS(sec)} • ${SubjectItem.unitLabelFor(sub.kind)}: ${sub.completedClassesCount()}/${sub.totalClasses}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun WhatsAppReportPreviewDialog(
    initialReport: String,
    onShare: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var reportText by remember(initialReport) { mutableStateOf(initialReport) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("📤 Share Report WhatsApp", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer) },
        text = {
            OutlinedTextField(
                value = reportText,
                onValueChange = { reportText = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 280.dp),
                textStyle = MaterialTheme.typography.bodySmall
            )
        },
        confirmButton = {
            Button(
                onClick = { onShare(reportText) },
                colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess)
            ) {
                Text("Confirm & Share")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun PhotoPreviewDialog(
    dataUrl: String,
    onChangePhoto: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val bmp = rememberDataUrlBitmap(dataUrl)
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("🖼️ Photo Preview", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.height(10.dp))
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = "Full photo preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                } else {
                    Text("Image preview unavailable")
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (onChangePhoto != null) {
                        Button(onClick = onChangePhoto) {
                            Text("📷 Change DP")
                        }
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                }
            }
        }
    }
}

@Composable
fun IncomingCallDialog(
    signal: CallSignal,
    callerPhoto: String = "",
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val isVideo = signal.mode == CallMode.VIDEO
    Dialog(onDismissRequest = {}) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = WaCallStageDark,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("incoming_call_dialog")
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                UserAvatar(
                    photoDataUrl = callerPhoto,
                    size = 72.dp,
                    fallbackEmoji = if (isVideo) "📹" else "📞",
                    backgroundColor = WaCallStageCard,
                    textColor = Color.White,
                    borderColor = StatusSuccess
                )
                Text(
                    text = if (isVideo) "📹 Incoming Video Call" else "📞 Incoming Voice Call",
                    color = StatusSuccess,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = signal.caller.ifBlank { "AKSARA" },
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 20.sp
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onDecline,
                        colors = ButtonDefaults.buttonColors(containerColor = StatusDanger),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("incoming_call_decline_button")
                    ) {
                        Text("✕ Decline", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Button(
                        onClick = onAccept,
                        colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("incoming_call_accept_button")
                    ) {
                        Text("✓ Answer", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
