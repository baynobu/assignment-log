package io.github.baynobu.assignmentlog.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.baynobu.assignmentlog.core.ChecklistSource
import io.github.baynobu.assignmentlog.core.TaskType
import io.github.baynobu.assignmentlog.core.WorkMode
import io.github.baynobu.assignmentlog.data.db.CourseEntity
import io.github.baynobu.assignmentlog.ui.AiActionUiState
import io.github.baynobu.assignmentlog.ui.AiPreviewDraft
import io.github.baynobu.assignmentlog.ui.util.DateFormatters

@Composable
fun AiActionHostDialog(
    actionState: AiActionUiState,
    courses: List<CourseEntity>,
    totalWeeks: Int,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onConfirmExtractedTask: (
        materialId: Long,
        title: String,
        notes: String,
        courseId: Long?,
        weekNumber: Int,
        deadlineIso: String?,
        workMode: WorkMode,
        groupName: String?,
        taskType: TaskType,
        selectedCriteria: List<String>,
    ) -> Unit,
    onConfirmChecklistItems: (
        taskId: Long,
        selectedItems: List<String>,
        source: ChecklistSource,
        suggestedDeadlineIso: String?,
    ) -> Unit,
    onAppendStartGuideNotes: (taskId: Long, guideText: String) -> Unit,
) {
    if (actionState.isLoading) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text("Asisten AI (BYOK)")
                }
            },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                    Text(
                        text = actionState.loadingLabel.ifBlank { "Memproses permintaan AI..." },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) { Text("Batal") }
            },
        )
        return
    }

    val error = actionState.errorMessage
    if (error != null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Aksi AI Tidak Dapat Dijalankan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = error, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Semua fitur pencatatan offline tetap berjalan normal tanpa AI.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                if (actionState.errorIsConfigIssue) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenSettings()
                        },
                    ) {
                        Text("Buka Pengaturan AI")
                    }
                } else {
                    TextButton(onClick = onDismiss) { Text("Mengerti") }
                }
            },
            dismissButton = if (actionState.errorIsConfigIssue) {
                { TextButton(onClick = onDismiss) { Text("Tutup") } }
            } else {
                null
            },
        )
        return
    }

    when (val preview = actionState.pendingPreview) {
        null -> Unit
        is AiPreviewDraft.ExtractTaskFromMaterial -> ExtractTaskPreviewDialog(
            preview = preview,
            courses = courses,
            totalWeeks = totalWeeks,
            onDismiss = onDismiss,
            onConfirm = onConfirmExtractedTask,
        )

        is AiPreviewDraft.ExtractCriteriaForTask -> ChecklistPreviewDialog(
            title = "Preview Syarat Wajib (AI)",
            providerLabel = preview.providerLabel,
            truncated = preview.truncated,
            summary = preview.draft.summary,
            estimatedMinutes = null,
            items = preview.draft.criteria,
            suggestedDeadlineIso = preview.draft.deadlineIso,
            confirmLabel = "Simpan ke Checklist",
            onDismiss = onDismiss,
            onConfirm = { selected, applyDeadline ->
                onConfirmChecklistItems(
                    preview.taskId,
                    selected,
                    ChecklistSource.AI_CRITERIA,
                    if (applyDeadline) preview.draft.deadlineIso else null,
                )
            },
        )

        is AiPreviewDraft.BreakdownStepsForTask -> ChecklistPreviewDialog(
            title = "Preview Langkah Kerja (AI)",
            providerLabel = preview.providerLabel,
            truncated = preview.truncated,
            summary = preview.draft.summary,
            estimatedMinutes = preview.draft.estimatedMinutes,
            items = preview.draft.steps,
            suggestedDeadlineIso = null,
            confirmLabel = "Tambahkan Langkah",
            onDismiss = onDismiss,
            onConfirm = { selected, _ ->
                onConfirmChecklistItems(
                    preview.taskId,
                    selected,
                    ChecklistSource.AI_STEP,
                    null,
                )
            },
        )

        is AiPreviewDraft.StartGuideForTask -> StartGuidePreviewDialog(
            preview = preview,
            onDismiss = onDismiss,
            onAppendNotes = { text -> onAppendStartGuideNotes(preview.taskId, text) },
            onAddFocusToChecklist = { selected ->
                onConfirmChecklistItems(
                    preview.taskId,
                    selected,
                    ChecklistSource.AI_STEP,
                    null,
                )
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtractTaskPreviewDialog(
    preview: AiPreviewDraft.ExtractTaskFromMaterial,
    courses: List<CourseEntity>,
    totalWeeks: Int,
    onDismiss: () -> Unit,
    onConfirm: (
        materialId: Long,
        title: String,
        notes: String,
        courseId: Long?,
        weekNumber: Int,
        deadlineIso: String?,
        workMode: WorkMode,
        groupName: String?,
        taskType: TaskType,
        selectedCriteria: List<String>,
    ) -> Unit,
) {
    var title by remember(preview) { mutableStateOf(preview.draft.title) }
    var summary by remember(preview) { mutableStateOf(preview.draft.summary) }
    var workMode by remember(preview) { mutableStateOf(preview.draft.workMode) }
    var groupName by remember(preview) { mutableStateOf("") }
    var taskType by remember(preview) { mutableStateOf(preview.draft.taskType) }
    var courseId by remember(preview) { mutableStateOf(preview.defaultCourseId) }
    var weekNumber by remember(preview) {
        mutableIntStateOf(preview.defaultWeekNumber.coerceIn(1, totalWeeks))
    }
    var deadlineIso by remember(preview) { mutableStateOf(preview.draft.deadlineIso.orEmpty()) }
    val selectedMap = remember(preview) {
        mutableStateMapOf<Int, Boolean>().apply {
            preview.draft.criteria.indices.forEach { put(it, true) }
        }
    }

    val deadlineValid = deadlineIso.isBlank() || DateFormatters.isValidIsoDate(deadlineIso)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Preview Draf Tugas (AI)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AiPreviewMetaBanner(
                    providerLabel = preview.providerLabel,
                    truncated = preview.truncated,
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Judul Tugas") },
                    singleLine = true,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    WorkMode.entries.forEach { mode ->
                        FilterChip(
                            selected = workMode == mode,
                            onClick = { workMode = mode },
                            label = { Text(DateFormatters.workModeLabel(mode)) },
                        )
                    }
                }

                if (workMode == WorkMode.GROUP_PBL) {
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Nama Kelompok / Proyek (opsional)") },
                        singleLine = true,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TaskType.entries.forEach { type ->
                        FilterChip(
                            selected = taskType == type,
                            onClick = { taskType = type },
                            label = { Text(DateFormatters.taskTypeLabel(type)) },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Minggu ke-$weekNumber",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = { if (weekNumber > 1) weekNumber -= 1 },
                            enabled = weekNumber > 1,
                        ) { Text("-1") }
                        TextButton(
                            onClick = { if (weekNumber < totalWeeks) weekNumber += 1 },
                            enabled = weekNumber < totalWeeks,
                        ) { Text("+1") }
                    }
                }

                if (courses.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilterChip(
                            selected = courseId == null,
                            onClick = { courseId = null },
                            label = { Text("Tanpa Matkul") },
                        )
                        courses.forEach { course ->
                            FilterChip(
                                selected = courseId == course.id,
                                onClick = { courseId = course.id },
                                label = { Text(course.shortCode) },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = deadlineIso,
                    onValueChange = { deadlineIso = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Deadline ISO (opsional)") },
                    placeholder = { Text("YYYY-MM-DD (kosong = Tanpa DL)") },
                    isError = !deadlineValid,
                    singleLine = true,
                )

                OutlinedTextField(
                    value = summary,
                    onValueChange = { summary = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Ringkasan / Catatan") },
                    minLines = 2,
                    maxLines = 4,
                )

                if (preview.draft.criteria.isNotEmpty()) {
                    Text(
                        text = "Syarat Wajib yang Akan Ditambahkan (AI_CRITERIA):",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                    preview.draft.criteria.forEachIndexed { index, item ->
                        val checked = selectedMap[index] ?: true
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { selectedMap[index] = it },
                            )
                            Text(
                                text = item,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val chosenCriteria = preview.draft.criteria.filterIndexed { idx, _ ->
                        selectedMap[idx] == true
                    }
                    onConfirm(
                        preview.materialId,
                        title.trim(),
                        summary.trim(),
                        courseId,
                        weekNumber,
                        deadlineIso.trim().takeIf { it.isNotEmpty() },
                        workMode,
                        groupName.trim().takeIf { it.isNotEmpty() && workMode == WorkMode.GROUP_PBL },
                        taskType,
                        chosenCriteria,
                    )
                },
                enabled = title.isNotBlank() && deadlineValid,
            ) {
                Text("Simpan Tugas")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

@Composable
private fun ChecklistPreviewDialog(
    title: String,
    providerLabel: String,
    truncated: Boolean,
    summary: String,
    estimatedMinutes: Int?,
    items: List<String>,
    suggestedDeadlineIso: String?,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (selectedItems: List<String>, applySuggestedDeadline: Boolean) -> Unit,
) {
    val selectedMap = remember(items) {
        mutableStateMapOf<Int, Boolean>().apply {
            items.indices.forEach { put(it, true) }
        }
    }
    var applyDeadline by remember(suggestedDeadlineIso) {
        mutableStateOf(!suggestedDeadlineIso.isNullOrBlank())
    }
    val selectedCount = items.indices.count { selectedMap[it] == true }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AiPreviewMetaBanner(
                    providerLabel = providerLabel,
                    truncated = truncated,
                    extraBadge = estimatedMinutes?.let { "Estimasi ~$it menit" },
                )

                if (summary.isNotBlank()) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (!suggestedDeadlineIso.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = applyDeadline,
                            onCheckedChange = { applyDeadline = it },
                        )
                        Text(
                            text = "Terapkan saran deadline: $suggestedDeadlineIso (bila tugas belum punya DL)",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Text(
                    text = "Pilih item yang ingin ditambahkan ($selectedCount/${items.size}):",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )

                items.forEachIndexed { idx, text ->
                    val checked = selectedMap[idx] ?: true
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { selectedMap[idx] = it },
                        )
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val chosen = items.filterIndexed { idx, _ -> selectedMap[idx] == true }
                    onConfirm(chosen, applyDeadline)
                },
                enabled = selectedCount > 0 || (!suggestedDeadlineIso.isNullOrBlank() && applyDeadline),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

@Composable
private fun StartGuidePreviewDialog(
    preview: AiPreviewDraft.StartGuideForTask,
    onDismiss: () -> Unit,
    onAppendNotes: (String) -> Unit,
    onAddFocusToChecklist: (List<String>) -> Unit,
) {
    val draft = preview.draft
    val selectedFocus = remember(preview) {
        mutableStateMapOf<Int, Boolean>().apply {
            draft.checklistFocus.indices.forEach { put(it, true) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mulai dari Mana? (AI)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AiPreviewMetaBanner(
                    providerLabel = preview.providerLabel,
                    truncated = preview.truncated,
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Langkah Pertama (10–15 Menit)",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = draft.firstStep,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                if (draft.strategy.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Strategi Pengerjaan",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = draft.strategy,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                if (draft.checklistFocus.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Fokus Utama (centang untuk jadikan checklist):",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                        draft.checklistFocus.forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = selectedFocus[idx] ?: true,
                                    onCheckedChange = { selectedFocus[idx] = it },
                                )
                                Text(
                                    text = item,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                if (draft.pitfalls.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Hindari Kesalahan Ini",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.error,
                        )
                        draft.pitfalls.forEach { pitfall ->
                            Text(
                                text = "• $pitfall",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val chosenFocus = draft.checklistFocus.filterIndexed { idx, _ ->
                    selectedFocus[idx] == true
                }
                if (chosenFocus.isNotEmpty()) {
                    TextButton(onClick = { onAddFocusToChecklist(chosenFocus) }) {
                        Text("+ Checklist")
                    }
                }
                TextButton(
                    onClick = {
                        val formatted = buildString {
                            append("[Panduan Mulai AI]\n")
                            append("Langkah awal: ${draft.firstStep}\n")
                            if (draft.strategy.isNotBlank()) {
                                append("Strategi: ${draft.strategy}\n")
                            }
                            if (draft.pitfalls.isNotEmpty()) {
                                append("Hindari: ${draft.pitfalls.joinToString("; ")}")
                            }
                        }.trim()
                        onAppendNotes(formatted)
                    },
                ) {
                    Text("Simpan ke Catatan")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiPreviewMetaBanner(
    providerLabel: String,
    truncated: Boolean,
    extraBadge: String? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            NeutralTag(text = providerLabel)
            if (extraBadge != null) {
                NeutralTag(text = extraBadge)
            }
        }
        if (truncated) {
            Text(
                text = "Catatan: sebagian materi dipotong otomatis agar sesuai batas konteks provider.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
    }
}
