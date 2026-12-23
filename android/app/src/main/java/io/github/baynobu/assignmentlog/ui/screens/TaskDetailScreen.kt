package io.github.baynobu.assignmentlog.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.baynobu.assignmentlog.ai.AiProviderId
import io.github.baynobu.assignmentlog.core.ChecklistSource
import io.github.baynobu.assignmentlog.core.TaskType
import io.github.baynobu.assignmentlog.core.WorkMode
import io.github.baynobu.assignmentlog.data.db.CourseEntity
import io.github.baynobu.assignmentlog.data.db.MaterialEntity
import io.github.baynobu.assignmentlog.data.db.TaskEntity
import io.github.baynobu.assignmentlog.data.db.TaskWithDetails
import io.github.baynobu.assignmentlog.ui.components.ArchiveModeBanner
import io.github.baynobu.assignmentlog.ui.components.NeutralTag
import io.github.baynobu.assignmentlog.ui.util.ClipboardUtils
import io.github.baynobu.assignmentlog.ui.util.DateFormatters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskDetailScreen(
    taskWithDetails: TaskWithDetails,
    courses: List<CourseEntity>,
    allMaterials: List<MaterialEntity>,
    totalWeeks: Int,
    activeAiProvider: AiProviderId,
    isReadOnly: Boolean = false,
    semesterName: String = "",
    activeSemesterName: String? = null,
    onReturnToActiveSemester: () -> Unit = {},
    onBack: () -> Unit,
    onSaveTask: (TaskEntity) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onAddChecklistItem: (Long, String) -> Unit,
    onToggleChecklistItem: (Long, Boolean) -> Unit,
    onDeleteChecklistItem: (Long) -> Unit,
    onOpenMaterial: (Long) -> Unit,
    onLinkMaterial: (taskId: Long, materialId: Long) -> Unit,
    onUnlinkMaterial: (taskId: Long, materialId: Long) -> Unit,
    onAiBreakdownSteps: (TaskWithDetails) -> Unit,
    onAiExtractCriteria: (TaskWithDetails) -> Unit,
    onAiStartGuide: (TaskWithDetails) -> Unit,
) {
    val context = LocalContext.current
    val task = taskWithDetails.task
    var title by remember(task.id) { mutableStateOf(task.title) }
    var notes by remember(task.id) { mutableStateOf(task.notes) }
    var courseId by remember(task.id) { mutableStateOf(task.courseId) }
    var weekNumber by remember(task.id) { mutableIntStateOf(task.weekNumber) }
    var assignedDate by remember(task.id) { mutableStateOf(task.assignedDate) }
    var deadlineIso by remember(task.id) {
        mutableStateOf(DateFormatters.epochMsToIsoDate(task.deadlineEpochMs))
    }
    var workMode by remember(task.id) { mutableStateOf(task.workMode) }
    var groupName by remember(task.id) { mutableStateOf(task.groupName.orEmpty()) }
    var taskType by remember(task.id) { mutableStateOf(task.taskType) }

    var newChecklistText by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showLinkMaterialDialog by remember { mutableStateOf(false) }

    val assignedValid = DateFormatters.isValidIsoDate(assignedDate)
    val deadlineValid = deadlineIso.isBlank() || DateFormatters.isValidIsoDate(deadlineIso)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Detail Tugas") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Kembali",
                        )
                    }
                },
                actions = {
                    if (!isReadOnly) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Hapus tugas",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (isReadOnly) {
                ArchiveModeBanner(
                    semesterName = semesterName,
                    activeSemesterName = activeSemesterName,
                    onReturnToActive = {
                        onReturnToActiveSemester()
                        onBack()
                    },
                )
            }

            OutlinedTextField(
                value = title,
                onValueChange = { if (!isReadOnly) title = it },
                readOnly = isReadOnly,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Judul tugas") },
            )

            // WorkMode toggle
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WorkMode.entries.forEach { mode ->
                    FilterChip(
                        selected = workMode == mode,
                        onClick = { if (!isReadOnly) workMode = mode },
                        enabled = !isReadOnly,
                        label = { Text(DateFormatters.workModeLabel(mode)) },
                    )
                }
            }

            if (workMode == WorkMode.GROUP_PBL) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { if (!isReadOnly) groupName = it },
                    readOnly = isReadOnly,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Nama Proyek / Kelompok PBL") },
                    singleLine = true,
                )
            }

            // Week stepper
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Minggu ke-$weekNumber (dari $totalWeeks)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                if (!isReadOnly) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            }

            // Course selector
            if (courses.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Mata Kuliah",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = courseId == null,
                            onClick = { if (!isReadOnly) courseId = null },
                            enabled = !isReadOnly,
                            label = { Text("Tanpa Matkul") },
                        )
                        courses.forEach { course ->
                            FilterChip(
                                selected = courseId == course.id,
                                onClick = { if (!isReadOnly) courseId = course.id },
                                enabled = !isReadOnly,
                                label = { Text("${course.shortCode} · ${course.name}") },
                            )
                        }
                    }
                }
            }

            // Dates
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = assignedDate,
                    onValueChange = { if (!isReadOnly) assignedDate = it },
                    readOnly = isReadOnly,
                    modifier = Modifier.weight(1f),
                    label = { Text("Tgl Masuk") },
                    isError = !assignedValid,
                    singleLine = true,
                )
                OutlinedTextField(
                    value = deadlineIso,
                    onValueChange = { if (!isReadOnly) deadlineIso = it },
                    readOnly = isReadOnly,
                    modifier = Modifier.weight(1f),
                    label = { Text("Deadline (ISO)") },
                    placeholder = { Text("Kosong = Tanpa DL") },
                    isError = !deadlineValid,
                    singleLine = true,
                )
            }
            if (!isReadOnly && deadlineIso.isNotBlank()) {
                TextButton(onClick = { deadlineIso = "" }) {
                    Text("Hapus Deadline (jadikan Tanpa DL)")
                }
            }

            // TaskType selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Tipe Tugas",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TaskType.entries.forEach { type ->
                        FilterChip(
                            selected = taskType == type,
                            onClick = { if (!isReadOnly) taskType = type },
                            enabled = !isReadOnly,
                            label = { Text(DateFormatters.taskTypeLabel(type)) },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { if (!isReadOnly) notes = it },
                readOnly = isReadOnly,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Catatan / detail / link pengumpulan") },
                minLines = 3,
                maxLines = 6,
            )

            if (!isReadOnly) {
                Button(
                    onClick = {
                        onSaveTask(
                            task.copy(
                                title = title.trim(),
                                notes = notes.trim(),
                                courseId = courseId,
                                weekNumber = weekNumber,
                                assignedDate = assignedDate.trim(),
                                deadlineEpochMs = DateFormatters.isoDateToEndOfDayEpochMs(deadlineIso),
                                workMode = workMode,
                                groupName = groupName.trim().takeIf { it.isNotEmpty() && workMode == WorkMode.GROUP_PBL },
                                taskType = taskType,
                            )
                        )
                        onBack()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = title.isNotBlank() && assignedValid && deadlineValid,
                ) {
                    Text("Simpan Perubahan")
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // Checklist section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                ),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Checklist Syarat & Sub-Tugas",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "${taskWithDetails.doneChecklistCount}/${taskWithDetails.totalChecklistCount}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    if (taskWithDetails.totalChecklistCount > 0) {
                        val progress = taskWithDetails.doneChecklistCount.toFloat() /
                            taskWithDetails.totalChecklistCount.toFloat()
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    taskWithDetails.sortedChecklist.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = item.isDone,
                                onCheckedChange = if (isReadOnly) null else { checked -> onToggleChecklistItem(item.id, checked) },
                                enabled = !isReadOnly,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None,
                                    ),
                                    color = if (item.isDone) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                                if (item.source != ChecklistSource.MANUAL) {
                                    Text(
                                        text = when (item.source) {
                                            ChecklistSource.AI_CRITERIA -> "Syarat AI"
                                            ChecklistSource.AI_STEP -> "Langkah AI"
                                            ChecklistSource.MANUAL -> ""
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            if (!isReadOnly) {
                                IconButton(onClick = { onDeleteChecklistItem(item.id) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Hapus checklist",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    if (!isReadOnly) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = newChecklistText,
                                onValueChange = { newChecklistText = it },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text("Tambah syarat / langkah kerja...") },
                                singleLine = true,
                            )
                            IconButton(
                                onClick = {
                                    if (newChecklistText.isNotBlank()) {
                                        onAddChecklistItem(task.id, newChecklistText)
                                        newChecklistText = ""
                                    }
                                },
                                enabled = newChecklistText.isNotBlank(),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = "Tambah item checklist",
                                )
                            }
                        }
                    }
                }
            }

            // Linked materials section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                ),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Materi Terkait (${taskWithDetails.materials.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                        if (!isReadOnly) {
                            TextButton(onClick = { showLinkMaterialDialog = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.Link,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(" Lampirkan")
                            }
                        }
                    }

                    if (taskWithDetails.materials.isEmpty()) {
                        Text(
                            text = "Belum ada materi/modul yang dikaitkan ke tugas ini.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        taskWithDetails.materials.forEach { mat ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenMaterial(mat.id) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mat.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    )
                                    Text(
                                        text = "${materialKindLabel(mat.kind)} · Minggu ${mat.weekNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { ClipboardUtils.copyMaterialMarkdown(context, mat) },
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = "Copy Markdown",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                if (!isReadOnly) {
                                    IconButton(
                                        onClick = { onUnlinkMaterial(task.id, mat.id) },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.LinkOff,
                                            contentDescription = "Lepas tautan materi",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Contextual AI Assistant Panel (hidden in read-only archive mode)
            if (!isReadOnly) {
                Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                ),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Asisten AI Kontekstual",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                        NeutralTag(
                            text = when (activeAiProvider) {
                                AiProviderId.NONE -> "Offline"
                                AiProviderId.GEMINI -> "Gemini BYOK"
                                AiProviderId.OLLAMA -> "Ollama"
                            },
                        )
                    }

                    Text(
                        text = "Semua hasil AI ditampilkan di Modal Preview Draft untuk kamu pilih & setujui sebelum disimpan.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    val hasContextForCriteria = task.notes.isNotBlank() ||
                        taskWithDetails.materials.any { it.markdownContent.isNotBlank() }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(onClick = { onAiBreakdownSteps(taskWithDetails) }) {
                            Text("Pecah Jadi Langkah")
                        }
                        OutlinedButton(
                            onClick = { onAiExtractCriteria(taskWithDetails) },
                            enabled = hasContextForCriteria,
                        ) {
                            Text("Ekstrak Syarat")
                        }
                        OutlinedButton(onClick = { onAiStartGuide(taskWithDetails) }) {
                            Text("Mulai dari Mana?")
                        }
                    }

                    if (!hasContextForCriteria) {
                        Text(
                            text = "Tip: isi catatan atau lampirkan materi untuk mengaktifkan tombol Ekstrak Syarat.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showLinkMaterialDialog) {
        val linkedIds = taskWithDetails.materials.map { it.id }.toSet()
        AlertDialog(
            onDismissRequest = { showLinkMaterialDialog = false },
            title = { Text("Lampirkan Materi ke Tugas") },
            text = {
                if (allMaterials.isEmpty()) {
                    Text("Belum ada materi tersimpan. Tambahkan materi di tab Materi terlebih dahulu.")
                } else {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        allMaterials.forEach { mat ->
                            val isLinked = linkedIds.contains(mat.id)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = isLinked,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            onLinkMaterial(task.id, mat.id)
                                        } else {
                                            onUnlinkMaterial(task.id, mat.id)
                                        }
                                    },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mat.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        text = "${materialKindLabel(mat.kind)} · Minggu ${mat.weekNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLinkMaterialDialog = false }) { Text("Selesai") }
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus Tugas?") },
            text = { Text("Tugas \"${task.title}\" beserta seluruh item checklist-nya akan dihapus permanen.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteTask(task.id)
                        onBack()
                    },
                ) {
                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Batal")
                }
            },
        )
    }
}
