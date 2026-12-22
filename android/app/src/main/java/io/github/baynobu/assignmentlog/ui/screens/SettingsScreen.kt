package io.github.baynobu.assignmentlog.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.baynobu.assignmentlog.core.MilestoneKind
import io.github.baynobu.assignmentlog.ui.AppUiState
import io.github.baynobu.assignmentlog.ui.theme.PresetCourseColors
import io.github.baynobu.assignmentlog.ui.theme.parseCourseColor
import io.github.baynobu.assignmentlog.ui.util.DateFormatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: AppUiState,
    onBack: () -> Unit,
    onSaveSemester: (label: String, startIso: String, totalWeeks: Int) -> Unit,
    onSaveCourse: (id: Long, name: String, shortCode: String, colorHex: String) -> Unit,
    onToggleCourseArchived: (Long, Boolean) -> Unit,
    onSaveMilestone: (weekNumber: Int, label: String, kind: MilestoneKind) -> Unit,
    onDeleteMilestone: (Long) -> Unit,
) {
    var semesterLabel by remember(state.semesterConfig) {
        mutableStateOf(state.semesterConfig.semesterLabel)
    }
    var semesterStartIso by remember(state.semesterConfig) {
        mutableStateOf(state.semesterConfig.semesterStartIso)
    }
    var totalWeeksText by remember(state.semesterConfig) {
        mutableStateOf(state.semesterConfig.totalWeeks.toString())
    }

    var showAddCourseDialog by remember { mutableStateOf(false) }
    var showAddMilestoneDialog by remember { mutableStateOf(false) }

    val startValid = DateFormatters.isValidIsoDate(semesterStartIso)
    val parsedWeeks = totalWeeksText.toIntOrNull()
    val weeksValid = parsedWeeks != null && parsedWeeks in 1..52

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Pengaturan Semester & Matkul") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Kembali",
                        )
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Semester configuration
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Konfigurasi Semester",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    OutlinedTextField(
                        value = semesterLabel,
                        onValueChange = { semesterLabel = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Nama Semester") },
                        singleLine = true,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = semesterStartIso,
                            onValueChange = { semesterStartIso = it },
                            modifier = Modifier.weight(1.4f),
                            label = { Text("Mulai Minggu 1 (ISO)") },
                            placeholder = { Text("2027-02-08") },
                            isError = !startValid,
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = totalWeeksText,
                            onValueChange = { totalWeeksText = it },
                            modifier = Modifier.weight(0.8f),
                            label = { Text("Minggu") },
                            isError = !weeksValid,
                            singleLine = true,
                        )
                    }
                    Button(
                        onClick = {
                            if (startValid && parsedWeeks != null) {
                                onSaveSemester(semesterLabel, semesterStartIso, parsedWeeks)
                            }
                        },
                        enabled = startValid && weeksValid && semesterLabel.isNotBlank(),
                    ) {
                        Text("Simpan Semester")
                    }
                }
            }

            // Courses section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Daftar Mata Kuliah",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        TextButton(onClick = { showAddCourseDialog = true }) {
                            Icon(imageVector = Icons.Outlined.Add, contentDescription = null)
                            Text("Tambah")
                        }
                    }

                    if (state.allCourses.isEmpty()) {
                        Text(
                            text = "Tambahkan kode matkul (mis. ML, PCDVK, BI) agar Quick Parser otomatis mengenali matkul saat kamu mengetik tugas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        state.allCourses.forEach { course ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(parseCourseColor(course.colorHex)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${course.shortCode} · ${course.name}",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = if (course.isArchived) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                    if (course.isArchived) {
                                        Text(
                                            text = "Diarsipkan",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onToggleCourseArchived(course.id, !course.isArchived) },
                                ) {
                                    Icon(
                                        imageVector = if (course.isArchived) {
                                            Icons.Outlined.Unarchive
                                        } else {
                                            Icons.Outlined.Archive
                                        },
                                        contentDescription = if (course.isArchived) "Aktifkan" else "Arsipkan",
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Milestones section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Milestone Semester",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        TextButton(onClick = { showAddMilestoneDialog = true }) {
                            Icon(imageVector = Icons.Outlined.Add, contentDescription = null)
                            Text("Tambah")
                        }
                    }

                    state.milestones.forEach { milestone ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Minggu ${milestone.weekNumber} · ${milestone.label}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Text(
                                    text = DateFormatters.milestoneKindLabel(milestone.kind),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onDeleteMilestone(milestone.id) }) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Hapus milestone",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // Diagnostics / About footer
            Text(
                text = "assignment-log v0.1.0 (Local-First · Offline) · Rust Core JNI: ${if (state.isNativeRustReady) "Aktif" else "Fallback JVM"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showAddCourseDialog) {
        AddCourseDialog(
            onDismiss = { showAddCourseDialog = false },
            onSave = { name, code, hex ->
                onSaveCourse(0, name, code, hex)
                showAddCourseDialog = false
            },
        )
    }

    if (showAddMilestoneDialog) {
        AddMilestoneDialog(
            totalWeeks = state.semesterConfig.totalWeeks,
            onDismiss = { showAddMilestoneDialog = false },
            onSave = { week, label, kind ->
                onSaveMilestone(week, label, kind)
                showAddMilestoneDialog = false
            },
        )
    }
}

@Composable
private fun AddCourseDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, shortCode: String, colorHex: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var shortCode by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(PresetCourseColors.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Mata Kuliah") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Mata Kuliah") },
                    placeholder = { Text("Misal: Machine Learning") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = shortCode,
                    onValueChange = { shortCode = it },
                    label = { Text("Kode Singkat") },
                    placeholder = { Text("Misal: ML / PCDVK / BI") },
                    singleLine = true,
                )
                Text(
                    text = "Warna Label",
                    style = MaterialTheme.typography.labelMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PresetCourseColors.forEach { hex ->
                        val isSelected = selectedColor == hex
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(parseCourseColor(hex))
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                    },
                                    shape = CircleShape,
                                )
                                .clickable { selectedColor = hex },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, shortCode, selectedColor) },
                enabled = name.isNotBlank() && shortCode.isNotBlank(),
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

@Composable
private fun AddMilestoneDialog(
    totalWeeks: Int,
    onDismiss: () -> Unit,
    onSave: (weekNumber: Int, label: String, kind: MilestoneKind) -> Unit,
) {
    var weekText by remember { mutableStateOf("8") }
    var label by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(MilestoneKind.CUSTOM) }
    val weekVal = weekText.toIntOrNull()
    val validWeek = weekVal != null && weekVal in 1..totalWeeks

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Milestone") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = weekText,
                    onValueChange = { weekText = it },
                    label = { Text("Minggu ke- (1–$totalWeeks)") },
                    isError = !validWeek,
                    singleLine = true,
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label Milestone") },
                    placeholder = { Text("Misal: Sidang Proposal PBL") },
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MilestoneKind.entries.forEach { k ->
                        FilterChip(
                            selected = kind == k,
                            onClick = { kind = k },
                            label = { Text(DateFormatters.milestoneKindLabel(k)) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (weekVal != null) onSave(weekVal, label, kind)
                },
                enabled = validWeek && label.isNotBlank(),
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}
