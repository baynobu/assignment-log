package io.github.baynobu.assignmentlog.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.baynobu.assignmentlog.core.QuickParseResponseDto
import io.github.baynobu.assignmentlog.core.TaskType
import io.github.baynobu.assignmentlog.core.WorkMode
import io.github.baynobu.assignmentlog.data.db.CourseEntity
import io.github.baynobu.assignmentlog.ui.util.DateFormatters
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickAddSheet(
    defaultWorkMode: WorkMode,
    defaultWeek: Int,
    totalWeeks: Int,
    courses: List<CourseEntity>,
    onPreviewParse: (String) -> QuickParseResponseDto?,
    onDismiss: () -> Unit,
    onSaveTask: (
        title: String,
        notes: String,
        courseId: Long?,
        weekNumber: Int,
        deadlineIso: String?,
        workMode: WorkMode,
        groupName: String?,
        taskType: TaskType,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var rawText by remember { mutableStateOf("") }
    var showMoreDetails by remember { mutableStateOf(defaultWorkMode == WorkMode.GROUP_PBL) }

    var overrideWorkMode by remember {
        mutableStateOf<WorkMode?>(
            if (defaultWorkMode == WorkMode.GROUP_PBL) WorkMode.GROUP_PBL else null
        )
    }
    var overrideCourseId by remember { mutableStateOf<Long?>(null) }
    var courseCleared by remember { mutableStateOf(false) }
    var overrideWeek by remember { mutableStateOf<Int?>(null) }
    var overrideTaskType by remember { mutableStateOf<TaskType?>(null) }
    var overrideDeadlineIso by remember { mutableStateOf<String?>(null) }
    var deadlineCleared by remember { mutableStateOf(false) }

    var groupName by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var customDeadlineText by remember { mutableStateOf("") }

    val parsed = remember(rawText, courses) { onPreviewParse(rawText) }

    val effectiveTitle = parsed?.cleanTitle?.takeIf { it.isNotBlank() } ?: rawText.trim()
    val effectiveWorkMode = overrideWorkMode ?: parsed?.workMode ?: defaultWorkMode
    val effectiveCourseId = when {
        courseCleared -> null
        overrideCourseId != null -> overrideCourseId
        else -> parsed?.matchedCourseId
    }
    val effectiveWeek = (overrideWeek ?: parsed?.weekNumber ?: defaultWeek).coerceIn(1, totalWeeks)
    val effectiveTaskType = overrideTaskType ?: parsed?.taskType ?: TaskType.OTHER
    val effectiveDeadlineIso = when {
        deadlineCleared -> null
        !overrideDeadlineIso.isNullOrBlank() -> overrideDeadlineIso
        else -> parsed?.deadlineIso
    }

    val matchedCourse = courses.firstOrNull { it.id == effectiveCourseId }
    val today = remember { LocalDate.now() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Catat Tugas Cepat",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )

            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Tulis cepat (otomatis deteksi PBL, DL, matkul, minggu)") },
                placeholder = { Text("Contoh: (PBL) Review 2 jurnal ML DL 2 Sep minggu 1") },
                singleLine = false,
                maxLines = 3,
            )

            // Live Rust parser preview chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (parsed != null) {
                        "Preview Parser · Judul: \"$effectiveTitle\""
                    } else {
                        "Preview Atribut Tugas"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = effectiveWorkMode == WorkMode.GROUP_PBL,
                        onClick = {
                            overrideWorkMode = if (effectiveWorkMode == WorkMode.GROUP_PBL) {
                                WorkMode.INDIVIDUAL
                            } else {
                                WorkMode.GROUP_PBL
                            }
                        },
                        label = {
                            Text(
                                if (effectiveWorkMode == WorkMode.GROUP_PBL) "Kelompok / PBL" else "Individu"
                            )
                        },
                    )

                    FilterChip(
                        selected = matchedCourse != null,
                        onClick = { showMoreDetails = true },
                        label = { Text(matchedCourse?.shortCode ?: "Tanpa Matkul") },
                    )

                    FilterChip(
                        selected = true,
                        onClick = {
                            val next = if (effectiveWeek >= totalWeeks) 1 else effectiveWeek + 1
                            overrideWeek = next
                        },
                        label = { Text("Minggu $effectiveWeek") },
                    )

                    FilterChip(
                        selected = effectiveTaskType != TaskType.OTHER,
                        onClick = { showMoreDetails = true },
                        label = { Text(DateFormatters.taskTypeLabel(effectiveTaskType)) },
                    )

                    FilterChip(
                        selected = !effectiveDeadlineIso.isNullOrBlank(),
                        onClick = { showMoreDetails = true },
                        label = {
                            Text(
                                if (!effectiveDeadlineIso.isNullOrBlank()) {
                                    "DL ${DateFormatters.formatShortDate(effectiveDeadlineIso)}"
                                } else {
                                    "Tanpa DL"
                                }
                            )
                        },
                    )
                }
            }

            if (effectiveWorkMode == WorkMode.GROUP_PBL) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Nama Proyek / Kelompok PBL (opsional)") },
                    placeholder = { Text("Misal: PBL Prediksi Harga Rumah") },
                    singleLine = true,
                )
            }

            TextButton(
                onClick = { showMoreDetails = !showMoreDetails },
                modifier = Modifier.align(Alignment.Start),
            ) {
                Text(if (showMoreDetails) "Sembunyikan detail lainnya" else "Detail lainnya (Matkul, DL, Tipe, Catatan)")
                Icon(
                    imageVector = if (showMoreDetails) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                )
            }

            AnimatedVisibility(visible = showMoreDetails) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (courses.isNotEmpty()) {
                        Text(
                            text = "Mata Kuliah",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilterChip(
                                selected = effectiveCourseId == null,
                                onClick = {
                                    courseCleared = true
                                    overrideCourseId = null
                                },
                                label = { Text("Tidak ada") },
                            )
                            courses.forEach { course ->
                                FilterChip(
                                    selected = effectiveCourseId == course.id,
                                    onClick = {
                                        courseCleared = false
                                        overrideCourseId = course.id
                                    },
                                    label = { Text(course.shortCode) },
                                )
                            }
                        }
                    }

                    Text(
                        text = "Preset Deadline",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = effectiveDeadlineIso == null,
                            onClick = {
                                deadlineCleared = true
                                overrideDeadlineIso = null
                                customDeadlineText = ""
                            },
                            label = { Text("Tanpa DL") },
                        )
                        val presets = listOf(
                            "Hari Ini" to today.toString(),
                            "Besok" to today.plusDays(1).toString(),
                            "+3 Hari" to today.plusDays(3).toString(),
                            "+7 Hari" to today.plusDays(7).toString(),
                        )
                        presets.forEach { (label, iso) ->
                            FilterChip(
                                selected = effectiveDeadlineIso == iso,
                                onClick = {
                                    deadlineCleared = false
                                    overrideDeadlineIso = iso
                                    customDeadlineText = iso
                                },
                                label = { Text(label) },
                            )
                        }
                    }

                    OutlinedTextField(
                        value = customDeadlineText,
                        onValueChange = { input ->
                            customDeadlineText = input
                            if (input.isBlank()) {
                                deadlineCleared = false
                                overrideDeadlineIso = null
                            } else if (DateFormatters.isValidIsoDate(input)) {
                                deadlineCleared = false
                                overrideDeadlineIso = input.trim()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Deadline manual (YYYY-MM-DD)") },
                        placeholder = { Text("2027-02-20") },
                        isError = customDeadlineText.isNotBlank() && !DateFormatters.isValidIsoDate(customDeadlineText),
                        singleLine = true,
                    )

                    Text(
                        text = "Tipe Tugas",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TaskType.entries.forEach { type ->
                            FilterChip(
                                selected = effectiveTaskType == type,
                                onClick = { overrideTaskType = type },
                                label = { Text(DateFormatters.taskTypeLabel(type)) },
                            )
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Catatan tambahan (opsional)") },
                        maxLines = 3,
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Batal")
                }
                Button(
                    onClick = {
                        onSaveTask(
                            effectiveTitle,
                            notes,
                            effectiveCourseId,
                            effectiveWeek,
                            effectiveDeadlineIso,
                            effectiveWorkMode,
                            groupName.takeIf { it.isNotBlank() },
                            effectiveTaskType,
                        )
                        onDismiss()
                    },
                    enabled = effectiveTitle.isNotBlank(),
                ) {
                    Text("Simpan Tugas")
                }
            }
        }
    }
}
