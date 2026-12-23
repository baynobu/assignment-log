package io.github.baynobu.assignmentlog.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.baynobu.assignmentlog.BuildConfig
import io.github.baynobu.assignmentlog.ai.AiProviderId
import io.github.baynobu.assignmentlog.ai.RECOMMENDED_GEMINI_MODELS
import io.github.baynobu.assignmentlog.core.MilestoneKind
import io.github.baynobu.assignmentlog.data.db.SemesterEntity
import io.github.baynobu.assignmentlog.data.db.SemesterSummaryRow
import io.github.baynobu.assignmentlog.data.prefs.ThemeMode
import io.github.baynobu.assignmentlog.notifications.AlarmScheduler
import io.github.baynobu.assignmentlog.ui.AiConnectionTestState
import io.github.baynobu.assignmentlog.ui.AppUiState
import io.github.baynobu.assignmentlog.ui.components.CreateSemesterDialog
import io.github.baynobu.assignmentlog.ui.components.EditSemesterDialog
import io.github.baynobu.assignmentlog.ui.components.NeutralTag
import io.github.baynobu.assignmentlog.ui.components.suggestNextSemesterName
import io.github.baynobu.assignmentlog.ui.theme.PresetCourseColors
import io.github.baynobu.assignmentlog.ui.theme.extendedColors
import io.github.baynobu.assignmentlog.ui.theme.parseCourseColor
import io.github.baynobu.assignmentlog.ui.util.DateFormatters

private const val GITHUB_REPO_URL = "https://github.com/baynobu/assignment-log"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: AppUiState,
    aiTestState: AiConnectionTestState,
    onBack: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleBentoExpanded: (Boolean) -> Unit,
    onReopenOnboarding: () -> Unit,
    onCreateSemester: (
        name: String,
        startDateIso: String,
        totalWeeks: Int,
        setActive: Boolean,
        archivePreviousActive: Boolean,
        seedDefaultMilestones: Boolean,
    ) -> Unit,
    onUpdateSemester: (SemesterEntity) -> Unit,
    onSelectViewedSemester: (Long) -> Unit,
    onSetActiveSemester: (Long) -> Unit,
    onArchiveSemester: (Long) -> Unit,
    onDeleteSemester: (Long) -> Unit,
    onSaveNotificationSettings: (
        digestEnabled: Boolean,
        digestHour: Int,
        digestMinute: Int,
        unscheduledEnabled: Boolean,
        weeklyDay: Int,
    ) -> Unit,
    onRescheduleReminders: () -> Unit,
    onSaveAiConfig: (
        provider: AiProviderId,
        geminiModel: String,
        ollamaBaseUrl: String,
        ollamaModel: String,
    ) -> Unit,
    onSaveGeminiApiKey: (String) -> Boolean,
    onClearGeminiApiKey: () -> Unit,
    onTestAiConnection: (
        provider: AiProviderId,
        geminiModel: String,
        ollamaBaseUrl: String,
        ollamaModel: String,
    ) -> Unit,
    onClearAiTestState: () -> Unit,
    onSaveCourse: (id: Long, name: String, shortCode: String, colorHex: String) -> Unit,
    onToggleCourseArchived: (Long, Boolean) -> Unit,
    onSaveMilestone: (weekNumber: Int, label: String, kind: MilestoneKind) -> Unit,
    onDeleteMilestone: (Long) -> Unit,
) {
    val context = LocalContext.current
    val extended = extendedColors()
    var notifStatusRefreshTick by remember { mutableIntStateOf(0) }
    val notifStatus = remember(notifStatusRefreshTick, state.tasks.size, state.semesterConfig) {
        AlarmScheduler.getNotificationStatus(context)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        notifStatusRefreshTick += 1
        onRescheduleReminders()
    }

    var digestEnabled by remember(state.semesterConfig) {
        mutableStateOf(state.semesterConfig.digestEnabled)
    }
    var digestHourText by remember(state.semesterConfig) {
        mutableStateOf(state.semesterConfig.digestHour.toString().padStart(2, '0'))
    }
    var digestMinuteText by remember(state.semesterConfig) {
        mutableStateOf(state.semesterConfig.digestMinute.toString().padStart(2, '0'))
    }
    var unscheduledEnabled by remember(state.semesterConfig) {
        mutableStateOf(state.semesterConfig.unscheduledReminderEnabled)
    }
    var weeklyDay by remember(state.semesterConfig) {
        mutableIntStateOf(state.semesterConfig.weeklyUnscheduledDay)
    }

    val parsedDigestHour = digestHourText.toIntOrNull()
    val parsedDigestMinute = digestMinuteText.toIntOrNull()
    val digestTimeValid = parsedDigestHour != null && parsedDigestHour in 0..23 &&
        parsedDigestMinute != null && parsedDigestMinute in 0..59

    var selectedAiProvider by remember(state.semesterConfig) {
        mutableStateOf(state.semesterConfig.aiProvider)
    }
    var geminiModelText by remember(state.semesterConfig) {
        mutableStateOf(state.semesterConfig.geminiModel)
    }
    var geminiApiKeyInput by remember { mutableStateOf("") }
    var showGeminiKeyPlain by remember { mutableStateOf(false) }
    var keyActionMessage by remember { mutableStateOf<String?>(null) }
    var ollamaBaseUrlText by remember(state.semesterConfig) {
        mutableStateOf(state.semesterConfig.ollamaBaseUrl)
    }
    var ollamaModelText by remember(state.semesterConfig) {
        mutableStateOf(state.semesterConfig.ollamaModel)
    }

    var showAddCourseDialog by remember { mutableStateOf(false) }
    var showAddMilestoneDialog by remember { mutableStateOf(false) }
    var showCreateSemesterDialog by remember { mutableStateOf(false) }
    var editingSemester by remember { mutableStateOf<SemesterEntity?>(null) }
    var deletingSemesterRow by remember { mutableStateOf<SemesterSummaryRow?>(null) }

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
            // Appearance & Theme section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, extended.cardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Tampilan & Tema",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val themeOptions = listOf(
                            Triple(ThemeMode.SYSTEM, Icons.Outlined.SettingsBrightness, DateFormatters.themeModeLabel(ThemeMode.SYSTEM)),
                            Triple(ThemeMode.LIGHT, Icons.Outlined.LightMode, DateFormatters.themeModeLabel(ThemeMode.LIGHT)),
                            Triple(ThemeMode.DARK, Icons.Outlined.DarkMode, DateFormatters.themeModeLabel(ThemeMode.DARK)),
                        )
                        themeOptions.forEach { (mode, icon, label) ->
                            FilterChip(
                                selected = state.semesterConfig.themeMode == mode,
                                onClick = { onSelectThemeMode(mode) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                label = { Text(label) },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Ringkasan Bento di Beranda",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = "Tampilkan 4 kartu ringkasan warna-warni di atas daftar log.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.semesterConfig.bentoExpanded,
                            onCheckedChange = onToggleBentoExpanded,
                        )
                    }

                    OutlinedButton(onClick = onReopenOnboarding) {
                        Text("Lihat Layar Sambutan (Onboarding)")
                    }
                }
            }

            // Multi-Semester Management section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, extended.cardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "Kelola Semester",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                        TextButton(onClick = { showCreateSemesterDialog = true }) {
                            Icon(imageVector = Icons.Outlined.Add, contentDescription = null)
                            Text("Baru")
                        }
                    }

                    Text(
                        text = "Tepat 1 semester berstatus Aktif (target notifikasi offline, Share Sheet WA & Widget). Semester arsip tetap bisa dibuka dalam mode baca-saja.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    val canArchiveOrDelete = state.semesterSummaries.size > 1
                    state.semesterSummaries.forEach { row ->
                        val sem = row.semester
                        val isViewed = state.viewedSemester?.id == sem.id
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (sem.isActive) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                },
                            ),
                            border = BorderStroke(
                                width = if (sem.isActive) 1.5.dp else 1.dp,
                                color = if (sem.isActive) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                } else {
                                    extended.cardBorder
                                },
                            ),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = sem.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        )
                                        Text(
                                            text = "Mulai ${DateFormatters.formatShortDate(sem.startDateIso)} · ${sem.totalWeeks} minggu",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (sem.isActive) {
                                            NeutralTag(text = "Aktif")
                                        } else if (sem.isArchived) {
                                            NeutralTag(text = "Arsip")
                                        }
                                        if (isViewed && !sem.isActive) {
                                            NeutralTag(text = "Dibuka")
                                        }
                                    }
                                }

                                Text(
                                    text = "${row.completedTasks}/${row.totalTasks} tugas selesai · ${row.groupPblTasks} PBL · ${row.courseCount} matkul · ${row.materialCount} materi",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    OutlinedButton(onClick = { editingSemester = sem }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Text(" Edit")
                                    }
                                    if (!isViewed) {
                                        OutlinedButton(onClick = { onSelectViewedSemester(sem.id) }) {
                                            Text("Lihat")
                                        }
                                    }
                                    if (!sem.isActive) {
                                        Button(onClick = { onSetActiveSemester(sem.id) }) {
                                            Text("Jadikan Aktif")
                                        }
                                    }
                                    if (!sem.isArchived && canArchiveOrDelete) {
                                        OutlinedButton(onClick = { onArchiveSemester(sem.id) }) {
                                            Text("Arsipkan")
                                        }
                                    }
                                    if (canArchiveOrDelete) {
                                        TextButton(onClick = { deletingSemesterRow = row }) {
                                            Text("Hapus", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Courses section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Daftar Mata Kuliah",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = state.semesterConfig.semesterLabel +
                                    if (state.isViewingArchive) " · Mode Arsip (hanya-baca)" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!state.isViewingArchive) {
                            TextButton(onClick = { showAddCourseDialog = true }) {
                                Icon(imageVector = Icons.Outlined.Add, contentDescription = null)
                                Text("Tambah")
                            }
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
                                if (!state.isViewingArchive) {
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
            }

            // Milestones section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Milestone Semester",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = state.semesterConfig.semesterLabel +
                                    if (state.isViewingArchive) " · Mode Arsip (hanya-baca)" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!state.isViewingArchive) {
                            TextButton(onClick = { showAddMilestoneDialog = true }) {
                                Icon(imageVector = Icons.Outlined.Add, contentDescription = null)
                                Text("Tambah")
                            }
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
                            if (!state.isViewingArchive) {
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
            }

            // Offline Notifications section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, extended.cardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Notifikasi Offline (AlarmManager)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                    }

                    Text(
                        text = buildString {
                            append("Izin Notifikasi: ${if (notifStatus.notificationsAllowed) "Aktif" else "Belum diizinkan"}")
                            append(" · Exact Alarm: ${if (notifStatus.exactAlarmsAllowed) "Tepat waktu" else "Fallback inexact"}")
                            append(" · Terjadwal: ${notifStatus.scheduledCount}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!notifStatus.notificationsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            OutlinedButton(
                                onClick = {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                            ) {
                                Text("Izinkan Notifikasi")
                            }
                        }
                        if (!notifStatus.exactAlarmsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                        context.startActivity(intent)
                                    }
                                },
                            ) {
                                Text("Atur Exact Alarm")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                onRescheduleReminders()
                                notifStatusRefreshTick += 1
                            },
                        ) {
                            Text("Jadwalkan Ulang")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Daily Digest Pagi",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = "Ringkasan tugas aktif & H-3/H-1/H-0 secara lokal.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = digestEnabled, onCheckedChange = { digestEnabled = it })
                    }

                    if (digestEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = digestHourText,
                                onValueChange = { digestHourText = it.take(2) },
                                modifier = Modifier.weight(1f),
                                label = { Text("Jam (00–23)") },
                                isError = parsedDigestHour == null || parsedDigestHour !in 0..23,
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = digestMinuteText,
                                onValueChange = { digestMinuteText = it.take(2) },
                                modifier = Modifier.weight(1f),
                                label = { Text("Menit (00–59)") },
                                isError = parsedDigestMinute == null || parsedDigestMinute !in 0..59,
                                singleLine = true,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pengingat Tugas Tanpa DL",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = "Ingatkan mingguan pukul 19:00 agar tugas tanpa deadline tidak terlupa.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = unscheduledEnabled, onCheckedChange = { unscheduledEnabled = it })
                    }

                    if (unscheduledEnabled) {
                        val dayLabels = listOf(
                            1 to "Sen",
                            2 to "Sel",
                            3 to "Rab",
                            4 to "Kam",
                            5 to "Jum",
                            6 to "Sab",
                            7 to "Min",
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            dayLabels.forEach { (isoDay, label) ->
                                FilterChip(
                                    selected = weeklyDay == isoDay,
                                    onClick = { weeklyDay = isoDay },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val hour = parsedDigestHour ?: state.semesterConfig.digestHour
                            val minute = parsedDigestMinute ?: state.semesterConfig.digestMinute
                            onSaveNotificationSettings(
                                digestEnabled,
                                hour.coerceIn(0, 23),
                                minute.coerceIn(0, 59),
                                unscheduledEnabled,
                                weeklyDay,
                            )
                            notifStatusRefreshTick += 1
                        },
                        enabled = !digestEnabled || digestTimeValid,
                    ) {
                        Text("Simpan Pengaturan Notifikasi")
                    }

                    Text(
                        text = "Tips HP Xiaomi/Samsung/Oppo/Vivo: kecualikan assignment-log dari Battery Optimization agar alarm tetap menyala pasca-restart HP.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // AI Provider (BYOK) section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, extended.cardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "AI Provider (BYOK)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val providerOptions = listOf(
                            AiProviderId.NONE to "Nonaktif (Offline)",
                            AiProviderId.GEMINI to "Gemini API (Free Tier)",
                            AiProviderId.OLLAMA to "Ollama Lokal",
                        )
                        providerOptions.forEach { (id, label) ->
                            FilterChip(
                                selected = selectedAiProvider == id,
                                onClick = {
                                    selectedAiProvider = id
                                    onClearAiTestState()
                                },
                                label = { Text(label) },
                            )
                        }
                    }

                    when (selectedAiProvider) {
                        AiProviderId.NONE -> {
                            Text(
                                text = "Mode Offline Penuh aktif. Tidak ada API key atau permintaan jaringan AI yang dikirim; seluruh pencatatan tugas, minggu 1–17, materi, dan alarm tetap berjalan 100% lokal.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = {
                                    onSaveAiConfig(
                                        AiProviderId.NONE,
                                        geminiModelText,
                                        ollamaBaseUrlText,
                                        ollamaModelText,
                                    )
                                },
                            ) {
                                Text("Simpan Mode Offline")
                            }
                        }

                        AiProviderId.GEMINI -> {
                            Text(
                                text = state.geminiApiKeyMasked?.let {
                                    "API key tersimpan terenkripsi di Android Keystore: $it"
                                } ?: "Belum ada API key Gemini tersimpan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.geminiApiKeyMasked != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )

                            OutlinedTextField(
                                value = geminiApiKeyInput,
                                onValueChange = {
                                    geminiApiKeyInput = it
                                    keyActionMessage = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Gemini API Key (Google AI Studio)") },
                                placeholder = { Text("Tempel API key AIza...") },
                                singleLine = true,
                                visualTransformation = if (showGeminiKeyPlain) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    IconButton(onClick = { showGeminiKeyPlain = !showGeminiKeyPlain }) {
                                        Icon(
                                            imageVector = if (showGeminiKeyPlain) {
                                                Icons.Outlined.VisibilityOff
                                            } else {
                                                Icons.Outlined.Visibility
                                            },
                                            contentDescription = if (showGeminiKeyPlain) "Sembunyikan key" else "Tampilkan key",
                                        )
                                    }
                                },
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val ok = onSaveGeminiApiKey(geminiApiKeyInput)
                                        keyActionMessage = if (ok) {
                                            geminiApiKeyInput = ""
                                            "API key berhasil dienkripsi & disimpan ke Android Keystore."
                                        } else {
                                            "Gagal menyimpan API key ke Android Keystore."
                                        }
                                    },
                                    enabled = geminiApiKeyInput.isNotBlank(),
                                ) {
                                    Text("Simpan API Key")
                                }
                                if (state.geminiApiKeyMasked != null) {
                                    TextButton(
                                        onClick = {
                                            onClearGeminiApiKey()
                                            geminiApiKeyInput = ""
                                            keyActionMessage = "API key dihapus dari perangkat."
                                        },
                                    ) {
                                        Text("Hapus Key", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }

                            keyActionMessage?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }

                            Text(
                                text = "Model Flash / Flash-Lite Disarankan:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                RECOMMENDED_GEMINI_MODELS.forEach { preset ->
                                    FilterChip(
                                        selected = geminiModelText.equals(preset, ignoreCase = true),
                                        onClick = { geminiModelText = preset },
                                        label = { Text(preset) },
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = geminiModelText,
                                onValueChange = { geminiModelText = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Nama Model Gemini") },
                                singleLine = true,
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Button(
                                    onClick = {
                                        if (geminiApiKeyInput.isNotBlank()) {
                                            onSaveGeminiApiKey(geminiApiKeyInput)
                                            geminiApiKeyInput = ""
                                        }
                                        onSaveAiConfig(
                                            AiProviderId.GEMINI,
                                            geminiModelText,
                                            ollamaBaseUrlText,
                                            ollamaModelText,
                                        )
                                    },
                                ) {
                                    Text("Simpan Konfigurasi AI")
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (geminiApiKeyInput.isNotBlank()) {
                                            onSaveGeminiApiKey(geminiApiKeyInput)
                                            geminiApiKeyInput = ""
                                        }
                                        onSaveAiConfig(
                                            AiProviderId.GEMINI,
                                            geminiModelText,
                                            ollamaBaseUrlText,
                                            ollamaModelText,
                                        )
                                        onTestAiConnection(
                                            AiProviderId.GEMINI,
                                            geminiModelText,
                                            ollamaBaseUrlText,
                                            ollamaModelText,
                                        )
                                    },
                                    enabled = aiTestState !is AiConnectionTestState.Testing,
                                ) {
                                    if (aiTestState is AiConnectionTestState.Testing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                        )
                                        Text(" Menguji...")
                                    } else {
                                        Text("Tes Koneksi")
                                    }
                                }
                            }

                            AiConnectionStatusBanner(aiTestState)

                            Text(
                                text = "Catatan Privasi: API key hanya disimpan terenkripsi di Android Keystore perangkat ini dan hanya dikirim ke endpoint resmi Gemini. Kuota Free Tier Google AI Studio terpisah dari Google AI Pro dan dapat digunakan penyedia untuk evaluasi layanan—hindari mengirim data pribadi sensitif.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        AiProviderId.OLLAMA -> {
                            OutlinedTextField(
                                value = ollamaBaseUrlText,
                                onValueChange = { ollamaBaseUrlText = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Base URL Ollama") },
                                placeholder = { Text("https://ollama.tailnet.ts.net atau http://127.0.0.1:11434") },
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = ollamaModelText,
                                onValueChange = { ollamaModelText = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Nama Model Ollama") },
                                placeholder = { Text("gemma3:1b") },
                                singleLine = true,
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Button(
                                    onClick = {
                                        onSaveAiConfig(
                                            AiProviderId.OLLAMA,
                                            geminiModelText,
                                            ollamaBaseUrlText,
                                            ollamaModelText,
                                        )
                                    },
                                ) {
                                    Text("Simpan Konfigurasi AI")
                                }
                                OutlinedButton(
                                    onClick = {
                                        onSaveAiConfig(
                                            AiProviderId.OLLAMA,
                                            geminiModelText,
                                            ollamaBaseUrlText,
                                            ollamaModelText,
                                        )
                                        onTestAiConnection(
                                            AiProviderId.OLLAMA,
                                            geminiModelText,
                                            ollamaBaseUrlText,
                                            ollamaModelText,
                                        )
                                    },
                                    enabled = aiTestState !is AiConnectionTestState.Testing,
                                ) {
                                    if (aiTestState is AiConnectionTestState.Testing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                        )
                                        Text(" Menguji...")
                                    } else {
                                        Text("Tes Koneksi")
                                    }
                                }
                            }

                            AiConnectionStatusBanner(aiTestState)

                            Text(
                                text = "Keamanan Jaringan: HTTP cleartext global tetap nonaktif. Gunakan HTTPS (mis. Tailscale Serve / reverse proxy) atau hubungkan laptop via USB `adb reverse tcp:11434 tcp:11434` lalu pakai `http://127.0.0.1:11434`. Konteks otomatis dipotong ke ~8.000 karakter agar aman bagi model 1B–3B.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            // Tentang & Open Source
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                ),
                border = BorderStroke(1.dp, extended.cardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Tentang & Open Source",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                    Text(
                        text = "assignment-log v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE}) · Lisensi MIT",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    )
                    Text(
                        text = "Mode: Local-First & Offline · Rust Core JNI: ${if (state.isNativeRustReady) "Aktif" else "Fallback JVM"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Tanpa akun, tanpa iklan, dan tanpa analytics/Firebase. Semua tugas dan materi tersimpan lokal di perangkatmu.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse(GITHUB_REPO_URL),
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text("  Buka Repositori GitHub")
                    }
                }
            }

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

    if (showCreateSemesterDialog) {
        CreateSemesterDialog(
            suggestedName = suggestNextSemesterName(state.semesterSummaries.map { it.semester.name }),
            onDismiss = { showCreateSemesterDialog = false },
            onCreate = { name, startIso, weeks, setActive, archivePrev, seedMilestones ->
                onCreateSemester(name, startIso, weeks, setActive, archivePrev, seedMilestones)
                showCreateSemesterDialog = false
            },
        )
    }

    val targetEdit = editingSemester
    if (targetEdit != null) {
        EditSemesterDialog(
            semester = targetEdit,
            onDismiss = { editingSemester = null },
            onSave = { updated ->
                onUpdateSemester(updated)
                editingSemester = null
            },
        )
    }

    val targetDelete = deletingSemesterRow
    if (targetDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingSemesterRow = null },
            title = { Text("Hapus ${targetDelete.semester.name}?") },
            text = {
                Text(
                    "Seluruh data di ${targetDelete.semester.name} akan dihapus permanen: " +
                        "${targetDelete.totalTasks} tugas (beserta checklist), " +
                        "${targetDelete.courseCount} mata kuliah, dan " +
                        "${targetDelete.materialCount} materi (termasuk file PDF lokal)."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSemester(targetDelete.semester.id)
                        deletingSemesterRow = null
                    },
                ) {
                    Text("Hapus Permanen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingSemesterRow = null }) { Text("Batal") }
            },
        )
    }
}

@Composable
private fun AiConnectionStatusBanner(status: AiConnectionTestState) {
    when (status) {
        AiConnectionTestState.Idle, AiConnectionTestState.Testing -> Unit
        is AiConnectionTestState.Success -> {
            Text(
                text = "✓ ${status.message}",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        is AiConnectionTestState.Error -> {
            Text(
                text = "✗ ${status.message}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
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
