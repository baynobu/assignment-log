package io.github.baynobu.assignmentlog.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.baynobu.assignmentlog.core.SemesterStatus
import io.github.baynobu.assignmentlog.core.WorkMode
import io.github.baynobu.assignmentlog.data.db.TaskWithDetails
import io.github.baynobu.assignmentlog.ui.AppUiState
import io.github.baynobu.assignmentlog.ui.LogFilter
import io.github.baynobu.assignmentlog.ui.components.ArchiveModeBanner
import io.github.baynobu.assignmentlog.ui.components.TaskCard
import io.github.baynobu.assignmentlog.ui.matchesLogFilter
import io.github.baynobu.assignmentlog.ui.theme.GradientPalette
import io.github.baynobu.assignmentlog.ui.theme.extendedColors
import io.github.baynobu.assignmentlog.ui.util.DateFormatters

@Composable
fun LogScreen(
    state: AppUiState,
    onSelectFilter: (LogFilter) -> Unit,
    onToggleBentoExpanded: (Boolean) -> Unit,
    onToggleQuickTheme: () -> Unit,
    onToggleTaskDone: (Long, Boolean) -> Unit,
    onOpenTaskDetail: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSemesterSwitcher: () -> Unit,
    onReturnToActiveSemester: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = extendedColors()

    val filteredTasks = state.tasks.filter { item ->
        matchesLogFilter(
            item = item,
            filter = state.selectedFilter,
            urgencyLevel = state.urgencyByTaskId[item.task.id]?.level,
        )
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

    val counts = state.summaryCounts

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Clean Open Header (Artboard 2 adaptation)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = DateFormatters.formatTodayDisplay(state.todayIso),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenSemesterSwitcher),
                        shape = RoundedCornerShape(14.dp),
                        color = if (state.isViewingArchive) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(1.dp, extended.cardBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = state.semesterConfig.semesterLabel,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                                color = if (state.isViewingArchive) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowDown,
                                contentDescription = "Ganti semester",
                                tint = if (state.isViewingArchive) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Text(
                        text = "${counts.activeCount} tugas aktif · $weekLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularHeaderActionButton(
                        onClick = onToggleQuickTheme,
                        borderColor = extended.cardBorder,
                    ) {
                        Icon(
                            imageVector = if (extended.isDark) {
                                Icons.Outlined.LightMode
                            } else {
                                Icons.Outlined.DarkMode
                            },
                            contentDescription = "Ganti tema terang atau gelap",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    CircularHeaderActionButton(
                        onClick = onOpenSettings,
                        borderColor = extended.cardBorder,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Pengaturan",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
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

        // 2. Indigo-Violet Gradient Hero Card (Fokus Sekarang / Status Semester)
        item {
            HeroFocusCard(
                topPriorityTask = state.priorityTasks.firstOrNull(),
                extraUrgentCount = (state.priorityTasks.size - 1).coerceAtLeast(0),
                urgencyLevel = state.priorityTasks.firstOrNull()?.let {
                    state.urgencyByTaskId[it.task.id]?.level
                },
                weekLabel = weekLabel,
                milestoneText = milestoneText,
                totalTaskCount = state.tasks.size,
                activeTaskCount = counts.activeCount,
                semesterLabel = state.semesterConfig.semesterLabel,
                palette = extended.heroGradient,
                onOpenTaskDetail = onOpenTaskDetail,
            )
        }

        // 3. Collapsible Staggered 2x2 Bento Summary Grid (Artboard 2)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Ringkasan Semester",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    TextButton(
                        onClick = { onToggleBentoExpanded(!state.semesterConfig.bentoExpanded) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = if (state.semesterConfig.bentoExpanded) "Sembunyikan" else "Tampilkan",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Icon(
                            imageVector = if (state.semesterConfig.bentoExpanded) {
                                Icons.Outlined.ExpandLess
                            } else {
                                Icons.Outlined.ExpandMore
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                AnimatedVisibility(visible = state.semesterConfig.bentoExpanded) {
                    fun toggleBentoFilter(target: LogFilter) {
                        onSelectFilter(if (state.selectedFilter == target) LogFilter.ALL else target)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Left column: 130dp Mint + 106dp Coral (total 248dp)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            BentoMetricCard(
                                count = counts.doneCount,
                                title = "Selesai",
                                subtitle = "Tugas tuntas",
                                palette = extended.bentoMint,
                                height = 130.dp,
                                isSelected = state.selectedFilter == LogFilter.DONE,
                                onClick = { toggleBentoFilter(LogFilter.DONE) },
                            )
                            BentoMetricCard(
                                count = counts.groupActiveCount,
                                title = "Kelompok / PBL",
                                subtitle = "Kolaborasi aktif",
                                palette = extended.bentoCoral,
                                height = 106.dp,
                                isSelected = state.selectedFilter == LogFilter.GROUP_PBL,
                                onClick = { toggleBentoFilter(LogFilter.GROUP_PBL) },
                            )
                        }

                        // Right column: 106dp Amber + 130dp Sky (total 248dp)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            BentoMetricCard(
                                count = counts.urgentCount,
                                title = "Deadline Dekat",
                                subtitle = "Hari ini & H-3",
                                palette = extended.bentoAmber,
                                height = 106.dp,
                                isSelected = state.selectedFilter == LogFilter.URGENT,
                                onClick = { toggleBentoFilter(LogFilter.URGENT) },
                            )
                            BentoMetricCard(
                                count = counts.activeCount,
                                title = "Tugas Aktif",
                                subtitle = "${counts.unscheduledActiveCount} tanpa DL",
                                palette = extended.bentoSky,
                                height = 130.dp,
                                isSelected = state.selectedFilter == LogFilter.ACTIVE,
                                onClick = { toggleBentoFilter(LogFilter.ACTIVE) },
                            )
                        }
                    }
                }
            }
        }

        // 4. Filter chips (synced with Bento cards)
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val filters = listOf(
                    LogFilter.ALL to "Semua",
                    LogFilter.ACTIVE to "Belum Selesai",
                    LogFilter.URGENT to "Deadline Dekat",
                    LogFilter.INDIVIDUAL to "Individu",
                    LogFilter.GROUP_PBL to "Kelompok",
                    LogFilter.DONE to "Selesai",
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

        // 5. Daily Log List (Option A clean TaskCard)
        if (groupedByDate.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    border = BorderStroke(1.dp, extended.cardBorder),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (state.tasks.isEmpty()) {
                                "Belum ada log tugas"
                            } else {
                                "Tidak ada tugas pada filter ini"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = if (state.tasks.isEmpty()) {
                                "Tekan tombol + di kanan bawah untuk mencatat tugas pertama dalam < 10 detik. 100% offline."
                            } else {
                                "Pilih filter \"Semua\" atau ketuk kembali kartu Bento yang aktif untuk melihat seluruh tugas."
                            },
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
                        readOnly = state.isViewingArchive,
                    )
                }
            }
        }
    }
}

@Composable
private fun CircularHeaderActionButton(
    onClick: () -> Unit,
    borderColor: Color,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun HeroFocusCard(
    topPriorityTask: TaskWithDetails?,
    extraUrgentCount: Int,
    urgencyLevel: io.github.baynobu.assignmentlog.core.UrgencyLevel?,
    weekLabel: String,
    milestoneText: String?,
    totalTaskCount: Int,
    activeTaskCount: Int,
    semesterLabel: String,
    palette: GradientPalette,
    onOpenTaskDetail: (Long) -> Unit,
) {
    val brush = Brush.linearGradient(colors = listOf(palette.start, palette.end))
    val shape = RoundedCornerShape(24.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(brush)
            .then(
                if (topPriorityTask != null) {
                    Modifier.clickable { onOpenTaskDetail(topPriorityTask.task.id) }
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        if (topPriorityTask != null) {
            val task = topPriorityTask.task
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            text = "Fokus Sekarang",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = palette.onGradient,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.pillBg,
                    ) {
                        Text(
                            text = DateFormatters.formatDeadlineBadge(task.deadlineEpochMs, urgencyLevel),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.onGradient,
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = palette.onGradient,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = listOfNotNull(
                        topPriorityTask.course?.shortCode,
                        if (task.workMode == WorkMode.GROUP_PBL) {
                            task.groupName?.takeIf { it.isNotBlank() } ?: "Kelompok PBL"
                        } else {
                            "Individu"
                        },
                        "Minggu ${task.weekNumber}",
                    ).joinToString(" · ")
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.onGradient.copy(alpha = 0.86f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val leftInfo = when {
                        topPriorityTask.totalChecklistCount > 0 ->
                            "Checklist ${topPriorityTask.doneChecklistCount}/${topPriorityTask.totalChecklistCount}"
                        milestoneText != null -> milestoneText
                        else -> weekLabel
                    }
                    Text(
                        text = leftInfo,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.onGradient.copy(alpha = 0.85f),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (extraUrgentCount > 0) {
                                "+$extraUrgentCount mendesak lainnya"
                            } else {
                                "Buka detail"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = palette.onGradient,
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = palette.onGradient,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        } else {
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
                            text = weekLabel,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = palette.onGradient,
                        )
                    }
                    if (milestoneText != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.pillBg,
                        ) {
                            Text(
                                text = milestoneText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.onGradient,
                            )
                        }
                    }
                }
                Text(
                    text = if (totalTaskCount == 0) {
                        "Siap memulai $semesterLabel"
                    } else {
                        "Semua deadline dekat aman"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = palette.onGradient,
                )
                Text(
                    text = if (activeTaskCount == 0) {
                        "Belum ada tugas aktif. Tekan + untuk mencatat tugas pertama dalam < 10 detik."
                    } else {
                        "$activeTaskCount tugas aktif belum punya deadline mendesak (H-3)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.onGradient.copy(alpha = 0.88f),
                )
            }
        }
    }
}

@Composable
private fun BentoMetricCard(
    count: Int,
    title: String,
    subtitle: String,
    palette: GradientPalette,
    height: Dp,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    val brush = Brush.linearGradient(colors = listOf(palette.start, palette.end))

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(brush)
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = 2.5.dp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                        shape = shape,
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        if (isSelected) {
            Surface(
                modifier = Modifier.align(Alignment.TopEnd),
                shape = RoundedCornerShape(8.dp),
                color = palette.pillBg,
            ) {
                Text(
                    text = "Aktif",
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.onGradient,
                )
            }
        }

        Column(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                ),
                color = palette.onGradient,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = palette.onGradient,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = palette.onGradient.copy(alpha = 0.86f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
