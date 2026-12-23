package io.github.baynobu.assignmentlog.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.baynobu.assignmentlog.core.SemesterStatus
import io.github.baynobu.assignmentlog.core.WorkMode
import io.github.baynobu.assignmentlog.ui.AppUiState
import io.github.baynobu.assignmentlog.ui.LogFilter
import io.github.baynobu.assignmentlog.ui.components.PriorityTaskCard
import io.github.baynobu.assignmentlog.ui.components.TaskCard
import io.github.baynobu.assignmentlog.ui.util.DateFormatters

@Composable
fun LogScreen(
    state: AppUiState,
    onSelectFilter: (LogFilter) -> Unit,
    onToggleTaskDone: (Long, Boolean) -> Unit,
    onOpenTaskDetail: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val filteredTasks = state.tasks.filter { item ->
        when (state.selectedFilter) {
            LogFilter.ALL -> true
            LogFilter.ACTIVE -> !item.task.isDone
            LogFilter.INDIVIDUAL -> item.task.workMode == WorkMode.INDIVIDUAL
            LogFilter.GROUP_PBL -> item.task.workMode == WorkMode.GROUP_PBL
        }
    }
    val groupedByDate = filteredTasks.groupBy { it.task.assignedDate }
        .toList()
        .sortedByDescending { it.first }

    val weekLabel = when (state.weekPlan?.semesterStatus) {
        SemesterStatus.ACTIVE -> "Minggu ke-${state.weekPlan.currentWeek}"
        SemesterStatus.BEFORE_SEMESTER -> "Pra-Semester"
        SemesterStatus.AFTER_SEMESTER -> "Semester Selesai"
        null -> "Minggu ke-${state.selectedWeek}"
    }

    val milestoneText = state.weekPlan?.nextMilestone?.let { next ->
        val days = state.weekPlan.daysUntilNextMilestone ?: 0L
        if (days == 0L) {
            "${next.label} · Minggu ini"
        } else {
            "${next.label} · $days hari lagi"
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = state.semesterConfig.semesterLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = weekLabel,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (milestoneText != null) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = milestoneText,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Pengaturan",
                        )
                    }
                }
            }
        }

        if (state.priorityTasks.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Prioritas & Deadline Dekat",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(state.priorityTasks, key = { "prio-${it.task.id}" }) { item ->
                            PriorityTaskCard(
                                item = item,
                                urgencyLevel = state.urgencyByTaskId[item.task.id]?.level,
                                onClick = { onOpenTaskDetail(item.task.id) },
                            )
                        }
                    }
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val filters = listOf(
                    LogFilter.ALL to "Semua",
                    LogFilter.ACTIVE to "Belum Selesai",
                    LogFilter.INDIVIDUAL to "Individu",
                    LogFilter.GROUP_PBL to "Kelompok",
                )
                items(filters) { (filter, label) ->
                    FilterChip(
                        selected = state.selectedFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(label) },
                    )
                }
            }
        }

        if (groupedByDate.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Belum ada log tugas",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = "Tekan tombol + di kanan bawah untuk mencatat tugas pertama dalam < 10 detik. 100% offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            groupedByDate.forEach { (dateIso, dayTasks) ->
                item(key = "header-$dateIso") {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = DateFormatters.formatAssignedDateHeader(dateIso, state.todayIso),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                items(dayTasks, key = { "task-${it.task.id}" }) { item ->
                    TaskCard(
                        item = item,
                        urgencyLevel = state.urgencyByTaskId[item.task.id]?.level,
                        onToggleDone = { checked -> onToggleTaskDone(item.task.id, checked) },
                        onClick = { onOpenTaskDetail(item.task.id) },
                    )
                }
            }
        }
    }
}
