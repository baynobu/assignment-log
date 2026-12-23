package io.github.baynobu.assignmentlog.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.baynobu.assignmentlog.core.MaterialKind
import io.github.baynobu.assignmentlog.ui.AppUiState
import io.github.baynobu.assignmentlog.ui.components.ArchiveModeBanner
import io.github.baynobu.assignmentlog.ui.components.TaskCard
import io.github.baynobu.assignmentlog.ui.theme.extendedColors
import io.github.baynobu.assignmentlog.ui.util.ClipboardUtils
import io.github.baynobu.assignmentlog.ui.util.DateFormatters

@Composable
fun WeekTimelineScreen(
    state: AppUiState,
    onSelectWeek: (Int) -> Unit,
    onToggleTaskDone: (Long, Boolean) -> Unit,
    onOpenTaskDetail: (Long) -> Unit,
    onOpenMaterial: (Long) -> Unit,
    onAddInsight: (title: String, content: String, weekNumber: Int) -> Unit,
    onOpenSemesterSwitcher: () -> Unit,
    onReturnToActiveSemester: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val extended = extendedColors()
    var showInsightDialog by remember { mutableStateOf(false) }

    val totalWeeks = state.semesterConfig.totalWeeks
    val selectedWeek = state.selectedWeek.coerceIn(1, totalWeeks)
    val currentWeek = state.weekPlan?.currentWeek
    val weeksByNumber = remember(state.weekPlan) {
        state.weekPlan?.weeks?.associateBy { it.weekNumber }.orEmpty()
    }
    val selectedWeekRange = weeksByNumber[selectedWeek]
    val weekMilestones = state.milestones.filter { it.weekNumber == selectedWeek }

    val weekTasks = state.tasks
        .filter { it.task.weekNumber == selectedWeek }
        .sortedWith(
            compareBy<io.github.baynobu.assignmentlog.data.db.TaskWithDetails> { it.task.isDone }
                .thenBy { it.task.deadlineEpochMs == null }
                .thenBy { it.task.deadlineEpochMs ?: Long.MAX_VALUE }
        )
    val doneCount = weekTasks.count { it.task.isDone }

    val weekInsights = state.materials.filter {
        it.weekNumber == selectedWeek && it.kind == MaterialKind.LECTURER_INSIGHT
    }
    val weekMaterials = state.materials.filter {
        it.weekNumber == selectedWeek && it.kind != MaterialKind.LECTURER_INSIGHT
    }

    val capsuleRowState = rememberLazyListState()
    LaunchedEffect(selectedWeek) {
        val targetIndex = (selectedWeek - 2).coerceIn(0, (totalWeeks - 1).coerceAtLeast(0))
        capsuleRowState.animateScrollToItem(targetIndex)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header + Jump to active week
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenSemesterSwitcher),
                ) {
                    Text(
                        text = "${state.semesterConfig.semesterLabel} ▾",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Timeline 1–$totalWeeks Minggu",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (currentWeek != null && currentWeek != selectedWeek) {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectWeek(currentWeek) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Today,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "Minggu $currentWeek",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
        }

        if (state.isViewingArchive) {
            item {
                ArchiveModeBanner(
                    semesterName = state.semesterConfig.semesterLabel,
                    activeSemesterName = state.activeSemester?.name,
                    onReturnToActive = onReturnToActiveSemester,
                )
            }
        }

        // Artboard 3 Vertical Capsule Week Selector
        item {
            val activeCapsuleBrush = Brush.verticalGradient(
                colors = listOf(extended.heroGradient.start, extended.heroGradient.end),
            )
            LazyRow(
                state = capsuleRowState,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items((1..totalWeeks).toList(), key = { "week-cap-$it" }) { week ->
                    val isSelected = week == selectedWeek
                    val isCurrent = currentWeek == week
                    val hasMilestone = state.milestones.any { it.weekNumber == week }
                    val range = weeksByNumber[week]
                    val shortStart = range?.let { DateFormatters.formatShortDate(it.startDateIso) }

                    val shape = RoundedCornerShape(32.dp)
                    val textColor = when {
                        isSelected -> extended.heroGradient.onGradient
                        isCurrent -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    val subTextColor = when {
                        isSelected -> extended.heroGradient.onGradient.copy(alpha = 0.82f)
                        isCurrent -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Box(
                        modifier = Modifier
                            .width(64.dp)
                            .height(92.dp)
                            .clip(shape)
                            .then(
                                when {
                                    isSelected -> Modifier.background(activeCapsuleBrush)
                                    isCurrent -> Modifier
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                        .border(1.5.dp, MaterialTheme.colorScheme.primary, shape)
                                    else -> Modifier
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(1.dp, extended.cardBorder, shape)
                                }
                            )
                            .clickable { onSelectWeek(week) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = if (isCurrent) "AKTIF" else "MGG",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = subTextColor,
                            )
                            Text(
                                text = week.toString(),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                                color = textColor,
                            )
                            if (shortStart != null) {
                                Text(
                                    text = shortStart,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = subTextColor,
                                    maxLines = 1,
                                )
                            }
                            if (hasMilestone) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) Color.White else MaterialTheme.colorScheme.tertiary
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Week Summary Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, extended.cardBorder),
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
                        Column {
                            Text(
                                text = "Minggu ke-$selectedWeek",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                            selectedWeekRange?.let { range ->
                                Text(
                                    text = DateFormatters.formatWeekRange(range.startDateIso, range.endDateIso),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = "$doneCount/${weekTasks.size} selesai",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }

                    if (weekTasks.isNotEmpty()) {
                        LinearProgressIndicator(
                            progress = { doneCount.toFloat() / weekTasks.size.toFloat() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            strokeCap = StrokeCap.Round,
                        )
                    }

                    if (weekMilestones.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            weekMilestones.forEach { m ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Flag,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = m.label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Daftar Tugas Minggu $selectedWeek",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
        }

        if (weekTasks.isEmpty()) {
            item {
                Text(
                    text = "Belum ada tugas di Minggu ke-$selectedWeek.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(weekTasks, key = { "wtask-${it.task.id}" }) { item ->
                TaskCard(
                    item = item,
                    urgencyLevel = state.urgencyByTaskId[item.task.id]?.level,
                    onToggleDone = { checked -> onToggleTaskDone(item.task.id, checked) },
                    onClick = { onOpenTaskDetail(item.task.id) },
                    readOnly = state.isViewingArchive,
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Catatan / Insight Dosen",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
                if (!state.isViewingArchive) {
                    TextButton(onClick = { showInsightDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text("Tambah Insight")
                    }
                }
            }
        }

        if (weekInsights.isEmpty()) {
            item {
                Text(
                    text = "Simpan poin penting dari dosen di minggu ini agar mudah dibaca ulang offline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(weekInsights, key = { "insight-${it.id}" }) { insight ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenMaterial(insight.id) },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, extended.cardBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lightbulb,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = insight.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            if (insight.markdownContent.isNotBlank()) {
                                Text(
                                    text = insight.markdownContent,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section 3: Materi Minggu Ini (PDF, Web Modul, Raw Text)
        item {
            Text(
                text = "Materi Minggu $selectedWeek (${weekMaterials.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        if (weekMaterials.isEmpty()) {
            item {
                Text(
                    text = "Belum ada PDF atau modul web di Minggu ke-$selectedWeek. Tambah lewat tab Materi atau Share dari WA.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(weekMaterials, key = { "wmat-${it.id}" }) { mat ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenMaterial(mat.id) },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, extended.cardBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = mat.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = materialKindLabel(mat.kind),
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
                    }
                }
            }
        }
    }

    if (showInsightDialog) {
        AddInsightDialog(
            weekNumber = selectedWeek,
            onDismiss = { showInsightDialog = false },
            onSave = { title, content ->
                onAddInsight(title, content, selectedWeek)
                showInsightDialog = false
            },
        )
    }
}

@Composable
fun AddInsightDialog(
    weekNumber: Int,
    onDismiss: () -> Unit,
    onSave: (title: String, content: String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat Insight Dosen (M$weekNumber)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Judul singkat") },
                    placeholder = { Text("Misal: Kriteria penilaian UTS") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Poin catatan / arahan dosen") },
                    minLines = 3,
                    maxLines = 5,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(title, content) },
                enabled = title.isNotBlank() || content.isNotBlank(),
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        },
    )
}
