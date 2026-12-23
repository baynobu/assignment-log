package io.github.baynobu.assignmentlog.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.baynobu.assignmentlog.core.TaskType
import io.github.baynobu.assignmentlog.core.UrgencyLevel
import io.github.baynobu.assignmentlog.core.WorkMode
import io.github.baynobu.assignmentlog.data.db.CourseEntity
import io.github.baynobu.assignmentlog.data.db.TaskWithDetails
import io.github.baynobu.assignmentlog.ui.theme.extendedColors
import io.github.baynobu.assignmentlog.ui.theme.parseCourseColor
import io.github.baynobu.assignmentlog.ui.util.DateFormatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskCard(
    item: TaskWithDetails,
    urgencyLevel: UrgencyLevel?,
    onToggleDone: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
) {
    val task = item.task
    val extended = extendedColors()
    val cardAlpha = if (task.isDone) 0.65f else 1f
    val borderColor = when {
        task.isDone -> extended.cardBorder.copy(alpha = 0.7f)
        urgencyLevel == UrgencyLevel.OVERDUE -> MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
        else -> extended.cardBorder
    }

    val baseAccentColor = when {
        !task.isDone && urgencyLevel == UrgencyLevel.OVERDUE -> MaterialTheme.colorScheme.error
        item.course != null -> parseCourseColor(item.course.colorHex)
        task.workMode == WorkMode.GROUP_PBL -> extended.bentoCoral.start
        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
    }
    val accentBarColor = if (task.isDone) baseAccentColor.copy(alpha = 0.32f) else baseAccentColor

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (extended.isDark) 0.dp else 1.5.dp,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.Top,
        ) {
            // Option A vibrant left accent strip
            Box(
                modifier = Modifier
                    .width(4.5.dp)
                    .fillMaxHeight()
                    .background(accentBarColor),
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 6.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Checkbox(
                    checked = task.isDone,
                    onCheckedChange = if (readOnly) null else onToggleDone,
                    enabled = !readOnly,
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = if (task.isDone) TextDecoration.LineThrough else TextDecoration.None,
                        ),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = cardAlpha),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (task.workMode == WorkMode.GROUP_PBL && !task.groupName.isNullOrBlank()) {
                        Text(
                            text = task.groupName,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        item.course?.let { CourseBadge(course = it) }

                        if (task.workMode == WorkMode.GROUP_PBL) {
                            PblBadge()
                        }

                        DeadlineBadge(
                            deadlineEpochMs = task.deadlineEpochMs,
                            urgencyLevel = if (task.isDone) UrgencyLevel.COMPLETED else urgencyLevel,
                        )

                        NeutralTag(text = "M${task.weekNumber}")

                        if (task.taskType != TaskType.OTHER) {
                            NeutralTag(text = DateFormatters.taskTypeLabel(task.taskType))
                        }

                        if (item.totalChecklistCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Checklist,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "${item.doneChecklistCount}/${item.totalChecklistCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CourseBadge(course: CourseEntity) {
    val accent = parseCourseColor(course.colorHex)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.14f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = course.shortCode,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = accent,
            )
        }
    }
}

@Composable
fun PblBadge() {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Group,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                text = "PBL",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
fun DeadlineBadge(
    deadlineEpochMs: Long?,
    urgencyLevel: UrgencyLevel?,
) {
    val label = DateFormatters.formatDeadlineBadge(deadlineEpochMs, urgencyLevel)
    val (bg, fg) = when {
        urgencyLevel == UrgencyLevel.COMPLETED ->
            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        deadlineEpochMs == null ->
            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        urgencyLevel == UrgencyLevel.OVERDUE ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        urgencyLevel == UrgencyLevel.DUE_TODAY || urgencyLevel == UrgencyLevel.DUE_SOON ->
            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        else ->
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = fg,
        )
    }
}

@Composable
fun NeutralTag(text: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
