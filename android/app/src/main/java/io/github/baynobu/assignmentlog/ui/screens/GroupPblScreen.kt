package io.github.baynobu.assignmentlog.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.baynobu.assignmentlog.core.WorkMode
import io.github.baynobu.assignmentlog.ui.AppUiState
import io.github.baynobu.assignmentlog.ui.components.ArchiveModeBanner
import io.github.baynobu.assignmentlog.ui.components.TaskCard
import io.github.baynobu.assignmentlog.ui.theme.extendedColors

@Composable
fun GroupPblScreen(
    state: AppUiState,
    onToggleTaskDone: (Long, Boolean) -> Unit,
    onOpenTaskDetail: (Long) -> Unit,
    onQuickAddGroupTask: () -> Unit,
    onReturnToActiveSemester: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = extendedColors()
    val groupTasks = state.tasks.filter { it.task.workMode == WorkMode.GROUP_PBL }
    val grouped = groupTasks.groupBy {
        it.task.groupName?.trim()?.takeIf { name -> name.isNotEmpty() } ?: "Proyek Kelompok Lainnya"
    }.toList().sortedBy { it.first }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Kelompok / PBL",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = "${groupTasks.count { !it.task.isDone }} aktif · ${groupTasks.size} total tugas",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!state.isViewingArchive) {
                    Button(onClick = onQuickAddGroupTask) {
                        Icon(imageVector = Icons.Outlined.Add, contentDescription = null)
                        Text("Tugas PBL")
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

        if (grouped.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, extended.cardBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Belum ada tugas kelompok / PBL",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = "Ketik tag (PBL) saat Quick Add atau tekan tombol + Tugas PBL di atas agar tugas kolaboratif terpisah rapi dari tugas individu.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            grouped.forEach { (projectName, tasks) ->
                val done = tasks.count { it.task.isDone }
                item(key = "grp-$projectName") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = projectName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Text(
                            text = "$done/${tasks.size} selesai",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(tasks, key = { "ptask-${it.task.id}" }) { item ->
                    TaskCard(
                        item = item,
                        urgencyLevel = state.urgencyByTaskId[item.task.id]?.level,
                        onToggleDone = { checked -> onToggleTaskDone(item.task.id, checked) },
                        onClick = { onOpenTaskDetail(item.task.id) },
                        readOnly = state.isViewingArchive,
                    )
                }
            }
        }
    }
}
