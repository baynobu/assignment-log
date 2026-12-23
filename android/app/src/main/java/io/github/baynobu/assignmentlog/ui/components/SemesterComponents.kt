package io.github.baynobu.assignmentlog.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.baynobu.assignmentlog.data.db.SemesterEntity
import io.github.baynobu.assignmentlog.data.db.SemesterSummaryRow
import io.github.baynobu.assignmentlog.ui.theme.extendedColors
import io.github.baynobu.assignmentlog.ui.util.DateFormatters

@Composable
fun ArchiveModeBanner(
    semesterName: String,
    activeSemesterName: String?,
    onReturnToActive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Inventory2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Mode Arsip: $semesterName (hanya-baca)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = activeSemesterName?.let {
                        "Alarm, Share WA & Widget tetap mengikuti $it."
                    } ?: "PDF & Copy Markdown tetap bisa diakses offline.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = onReturnToActive) {
                Text(
                    text = "Kembali ke Aktif",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SemesterSwitcherSheet(
    summaries: List<SemesterSummaryRow>,
    viewedSemesterId: Long?,
    onSelectSemester: (Long) -> Unit,
    onCreateNewSemester: () -> Unit,
    onManageInSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val extended = extendedColors()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activeRow = summaries.firstOrNull { it.semester.isActive }
    val otherRows = summaries.filter { !it.semester.isActive }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Pilih Semester",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                )
                Text(
                    text = "Notifikasi offline, Share Sheet WA, dan Widget selalu menargetkan Semester Aktif.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (activeRow != null) {
                val isSelected = activeRow.semester.id == viewedSemesterId
                val palette = extended.heroGradient
                val shape = RoundedCornerShape(20.dp)
                val brush = Brush.linearGradient(listOf(palette.start, palette.end))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(brush)
                        .then(
                            if (isSelected) {
                                Modifier.border(2.dp, palette.onGradient.copy(alpha = 0.7f), shape)
                            } else {
                                Modifier
                            }
                        )
                        .clickable {
                            onSelectSemester(activeRow.semester.id)
                            onDismiss()
                        }
                        .padding(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = palette.pillBg,
                            ) {
                                Text(
                                    text = "SEMESTER AKTIF",
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = palette.onGradient,
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = "Sedang dibuka",
                                    tint = palette.onGradient,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        Text(
                            text = activeRow.semester.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = palette.onGradient,
                        )
                        Text(
                            text = "Mulai ${DateFormatters.formatShortDate(activeRow.semester.startDateIso)} · ${activeRow.semester.totalWeeks} minggu",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onGradient.copy(alpha = 0.88f),
                        )
                        Text(
                            text = "${activeRow.completedTasks}/${activeRow.totalTasks} tugas selesai · ${activeRow.courseCount} matkul · ${activeRow.materialCount} materi",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.onGradient.copy(alpha = 0.88f),
                        )
                    }
                }
            }

            if (otherRows.isNotEmpty()) {
                Text(
                    text = "Riwayat & Arsip (Mode Baca-Saja)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                otherRows.forEach { row ->
                    val isSelected = row.semester.id == viewedSemesterId
                    val progress = if (row.totalTasks > 0) {
                        row.completedTasks.toFloat() / row.totalTasks.toFloat()
                    } else {
                        0f
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectSemester(row.semester.id)
                                onDismiss()
                            },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                        ),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                extended.cardBorder
                            },
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = row.semester.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                NeutralTag(
                                    text = if (row.semester.isArchived) "Arsip" else "Nonaktif",
                                )
                            }
                            Text(
                                text = "Mulai ${DateFormatters.formatShortDate(row.semester.startDateIso)} · ${row.semester.totalWeeks} minggu",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${row.completedTasks}/${row.totalTasks} tugas selesai · ${row.groupPblTasks} PBL · ${row.courseCount} matkul · ${row.materialCount} materi",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (row.totalTasks > 0) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(CircleShape),
                                    strokeCap = StrokeCap.Round,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = {
                        onDismiss()
                        onCreateNewSemester()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(" Semester Baru")
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onManageInSettings()
                    },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(" Kelola")
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

fun suggestNextSemesterName(existingNames: List<String>): String {
    val maxNumber = existingNames.mapNotNull { name ->
        Regex("""(\d+)""").find(name)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }.maxOrNull()
    return if (maxNumber != null && maxNumber in 1..20) {
        "Semester ${maxNumber + 1}"
    } else {
        "Semester Baru"
    }
}

@Composable
fun CreateSemesterDialog(
    suggestedName: String,
    defaultStartIso: String = DateFormatters.currentMondayIso(),
    onDismiss: () -> Unit,
    onCreate: (
        name: String,
        startDateIso: String,
        totalWeeks: Int,
        setActive: Boolean,
        archivePreviousActive: Boolean,
        seedDefaultMilestones: Boolean,
    ) -> Unit,
) {
    var name by remember(suggestedName) { mutableStateOf(suggestedName) }
    var startIso by remember(defaultStartIso) { mutableStateOf(defaultStartIso) }
    var totalWeeksText by remember { mutableStateOf("17") }
    var setActive by remember { mutableStateOf(true) }
    var archivePreviousActive by remember { mutableStateOf(true) }
    var seedDefaultMilestones by remember { mutableStateOf(true) }

    val startValid = DateFormatters.isValidIsoDate(startIso)
    val parsedWeeks = totalWeeksText.toIntOrNull()
    val weeksValid = parsedWeeks != null && parsedWeeks in 1..52

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buat Semester Baru") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Semester") },
                    placeholder = { Text("Misal: Semester 7") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = startIso,
                        onValueChange = { startIso = it },
                        label = { Text("Mulai M1 (ISO)") },
                        placeholder = { Text("2027-08-30") },
                        isError = !startValid,
                        singleLine = true,
                        modifier = Modifier.weight(1.4f),
                    )
                    OutlinedTextField(
                        value = totalWeeksText,
                        onValueChange = { totalWeeksText = it },
                        label = { Text("Minggu") },
                        isError = !weeksValid,
                        singleLine = true,
                        modifier = Modifier.weight(0.8f),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { setActive = !setActive },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = setActive, onCheckedChange = { setActive = it })
                    Text(
                        text = "Jadikan Semester Aktif sekarang",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                if (setActive) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { archivePreviousActive = !archivePreviousActive },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = archivePreviousActive,
                            onCheckedChange = { archivePreviousActive = it },
                        )
                        Text(
                            text = "Arsipkan semester aktif sebelumnya",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { seedDefaultMilestones = !seedDefaultMilestones },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = seedDefaultMilestones,
                        onCheckedChange = { seedDefaultMilestones = it },
                    )
                    Text(
                        text = "Seed milestone default (UTS M8, PBL M16, UAS M17)",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (parsedWeeks != null) {
                        onCreate(
                            name.trim(),
                            startIso.trim(),
                            parsedWeeks,
                            setActive,
                            setActive && archivePreviousActive,
                            seedDefaultMilestones,
                        )
                    }
                },
                enabled = name.isNotBlank() && startValid && weeksValid,
            ) {
                Text("Buat")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

@Composable
fun EditSemesterDialog(
    semester: SemesterEntity,
    onDismiss: () -> Unit,
    onSave: (SemesterEntity) -> Unit,
) {
    var name by remember(semester.id) { mutableStateOf(semester.name) }
    var startIso by remember(semester.id) { mutableStateOf(semester.startDateIso) }
    var totalWeeksText by remember(semester.id) { mutableStateOf(semester.totalWeeks.toString()) }

    val startValid = DateFormatters.isValidIsoDate(startIso)
    val parsedWeeks = totalWeeksText.toIntOrNull()
    val weeksValid = parsedWeeks != null && parsedWeeks in 1..52

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Semester") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Semester") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = startIso,
                        onValueChange = { startIso = it },
                        label = { Text("Mulai M1 (ISO)") },
                        isError = !startValid,
                        singleLine = true,
                        modifier = Modifier.weight(1.4f),
                    )
                    OutlinedTextField(
                        value = totalWeeksText,
                        onValueChange = { totalWeeksText = it },
                        label = { Text("Minggu") },
                        isError = !weeksValid,
                        singleLine = true,
                        modifier = Modifier.weight(0.8f),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (parsedWeeks != null) {
                        onSave(
                            semester.copy(
                                name = name.trim(),
                                startDateIso = startIso.trim(),
                                totalWeeks = parsedWeeks,
                            )
                        )
                    }
                },
                enabled = name.isNotBlank() && startValid && weeksValid,
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}
