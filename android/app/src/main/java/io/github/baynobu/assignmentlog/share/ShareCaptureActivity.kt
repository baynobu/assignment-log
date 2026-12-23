package io.github.baynobu.assignmentlog.share

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.baynobu.assignmentlog.AssignmentLogApp
import io.github.baynobu.assignmentlog.core.KnownCourseDto
import io.github.baynobu.assignmentlog.core.MaterialKind
import io.github.baynobu.assignmentlog.core.QuickParseRequestDto
import io.github.baynobu.assignmentlog.core.RustCoreBridge
import io.github.baynobu.assignmentlog.core.TaskType
import io.github.baynobu.assignmentlog.core.WeekPlanRequestDto
import io.github.baynobu.assignmentlog.core.WorkMode
import io.github.baynobu.assignmentlog.data.db.AssignmentDatabase
import io.github.baynobu.assignmentlog.data.db.CourseEntity
import io.github.baynobu.assignmentlog.data.db.SemesterEntity
import io.github.baynobu.assignmentlog.data.prefs.SemesterConfig
import io.github.baynobu.assignmentlog.network.WebModuleFetcher
import io.github.baynobu.assignmentlog.pdf.ImportedPdfResult
import io.github.baynobu.assignmentlog.pdf.PdfStorageAndExtractor
import io.github.baynobu.assignmentlog.ui.screens.WeekAndCoursePickerRow
import io.github.baynobu.assignmentlog.ui.theme.AssignmentLogTheme
import io.github.baynobu.assignmentlog.ui.theme.resolveIsDarkTheme
import io.github.baynobu.assignmentlog.ui.util.DateFormatters
import kotlinx.coroutines.launch

private sealed interface IncomingShare {
    data class Pdf(val uri: Uri, val subject: String?) : IncomingShare
    data class WebUrl(val url: String, val fullText: String, val subject: String?) : IncomingShare
    data class PlainText(val text: String, val subject: String?) : IncomingShare
}

private enum class CaptureMode(val label: String) {
    TASK("Tugas"),
    WEB_MODULE("Modul Web"),
    PDF_MATERIAL("Materi PDF"),
    INSIGHT("Insight Dosen"),
}

class ShareCaptureActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val incoming = parseShareIntent(intent)
        if (incoming == null) {
            Toast.makeText(this, "Format konten share tidak didukung", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val app = application as AssignmentLogApp
        setContent {
            val prefsConfig by app.repository.semesterConfig.collectAsStateWithLifecycle(
                initialValue = SemesterConfig(),
            )
            AssignmentLogTheme(darkTheme = resolveIsDarkTheme(prefsConfig.themeMode)) {
                ShareCaptureScreen(
                    incoming = incoming,
                    app = app,
                    onDone = { message ->
                        Toast.makeText(this@ShareCaptureActivity, message, Toast.LENGTH_SHORT).show()
                        finish()
                    },
                    onCancel = { finish() },
                )
            }
        }
    }

    private fun parseShareIntent(intent: Intent?): IncomingShare? {
        if (intent?.action != Intent.ACTION_SEND) return null
        val type = intent.type.orEmpty().lowercase()
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()?.takeIf { it.isNotEmpty() }

        if (type == "application/pdf") {
            val streamUri = extractStreamUri(intent) ?: return null
            return IncomingShare.Pdf(uri = streamUri, subject = subject)
        }

        if (type.startsWith("text/")) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            if (text.isBlank()) return null
            val detectedUrl = WebModuleFetcher.extractFirstHttpUrl(text)
            return if (detectedUrl != null) {
                IncomingShare.WebUrl(url = detectedUrl, fullText = text, subject = subject)
            } else {
                IncomingShare.PlainText(text = text, subject = subject)
            }
        }

        return null
    }

    @Suppress("DEPRECATION")
    private fun extractStreamUri(intent: Intent): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ShareCaptureScreen(
    incoming: IncomingShare,
    app: AssignmentLogApp,
    onDone: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeSemester by remember {
        mutableStateOf(
            SemesterEntity(
                id = AssignmentDatabase.DEFAULT_SEMESTER_ID,
                name = AssignmentDatabase.DEFAULT_SEMESTER_NAME,
                startDateIso = AssignmentDatabase.DEFAULT_SEMESTER_START_ISO,
                totalWeeks = AssignmentDatabase.DEFAULT_SEMESTER_TOTAL_WEEKS,
                isActive = true,
                isArchived = false,
                createdAtEpochMs = 0L,
            )
        )
    }
    var courses by remember { mutableStateOf<List<CourseEntity>>(emptyList()) }
    var isLoadingInit by remember { mutableStateOf(true) }

    val availableModes = remember(incoming) {
        when (incoming) {
            is IncomingShare.Pdf -> listOf(CaptureMode.PDF_MATERIAL)
            is IncomingShare.WebUrl -> listOf(CaptureMode.WEB_MODULE, CaptureMode.TASK, CaptureMode.INSIGHT)
            is IncomingShare.PlainText -> listOf(CaptureMode.TASK, CaptureMode.INSIGHT)
        }
    }
    var mode by remember(incoming) { mutableStateOf(availableModes.first()) }

    var title by remember { mutableStateOf("") }
    var notesOrMarkdown by remember { mutableStateOf("") }
    var sourceUrl by remember {
        mutableStateOf((incoming as? IncomingShare.WebUrl)?.url.orEmpty())
    }
    var courseId by remember { mutableStateOf<Long?>(null) }
    var weekNumber by remember { mutableIntStateOf(1) }
    var deadlineIso by remember { mutableStateOf("") }
    var workMode by remember { mutableStateOf(WorkMode.INDIVIDUAL) }
    var groupName by remember { mutableStateOf("") }
    var taskType by remember { mutableStateOf(TaskType.OTHER) }
    var alsoCreateTaskForPdf by remember { mutableStateOf(false) }

    var importedPdf by remember { mutableStateOf<ImportedPdfResult?>(null) }
    var pdfSavedSuccessfully by remember { mutableStateOf(false) }
    var isFetchingWeb by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            if (!pdfSavedSuccessfully) {
                PdfStorageAndExtractor.deleteLocalPdfIfExists(importedPdf?.localFilePath)
            }
        }
    }

    LaunchedEffect(incoming) {
        val loadedSemester = app.repository.ensureSemestersInitialized()
        val loadedCourses = app.repository.getActiveCoursesSnapshot(loadedSemester.id)
        activeSemester = loadedSemester
        courses = loadedCourses

        val todayIso = DateFormatters.todayIso()
        val weekPlan = RustCoreBridge.computeWeekPlan(
            WeekPlanRequestDto(
                semesterStartIso = loadedSemester.startDateIso,
                todayIso = todayIso,
                totalWeeks = loadedSemester.totalWeeks,
            )
        ).getOrNull()
        val focusWeek = (weekPlan?.focusWeek ?: 1).coerceIn(1, loadedSemester.totalWeeks)
        weekNumber = focusWeek

        when (incoming) {
            is IncomingShare.Pdf -> {
                val res = PdfStorageAndExtractor.importFromUri(context, incoming.uri)
                res.onSuccess { pdf ->
                    importedPdf = pdf
                    title = incoming.subject ?: pdf.displayTitle
                    notesOrMarkdown = pdf.extractedMarkdown
                    statusBanner = if (pdf.hasExtractedText) {
                        "PDF disalin offline (${pdf.pageCount} hal) & teks berhasil diekstrak."
                    } else {
                        "PDF disalin offline (${pdf.pageCount} hal). Teks minim (PDF scan), tetap bisa dibuka offline."
                    }
                }.onFailure { err ->
                    statusBanner = err.message ?: "Gagal membaca file PDF yang dibagikan."
                }
            }

            is IncomingShare.WebUrl -> {
                title = incoming.subject ?: ""
                notesOrMarkdown = incoming.fullText
                val parsed = RustCoreBridge.parseQuickInput(
                    QuickParseRequestDto(
                        rawText = incoming.fullText,
                        todayIso = todayIso,
                        semesterStartIso = loadedSemester.startDateIso,
                        totalWeeks = loadedSemester.totalWeeks,
                        knownCourses = loadedCourses.map {
                            KnownCourseDto(it.id, it.name, it.shortCode)
                        },
                    )
                ).getOrNull()
                if (parsed != null) {
                    courseId = parsed.matchedCourseId
                    weekNumber = (parsed.weekNumber ?: focusWeek).coerceIn(1, loadedSemester.totalWeeks)
                    workMode = parsed.workMode
                    taskType = parsed.taskType
                    deadlineIso = parsed.deadlineIso.orEmpty()
                }
            }

            is IncomingShare.PlainText -> {
                notesOrMarkdown = incoming.text
                val parsed = RustCoreBridge.parseQuickInput(
                    QuickParseRequestDto(
                        rawText = incoming.text,
                        todayIso = todayIso,
                        semesterStartIso = loadedSemester.startDateIso,
                        totalWeeks = loadedSemester.totalWeeks,
                        knownCourses = loadedCourses.map {
                            KnownCourseDto(it.id, it.name, it.shortCode)
                        },
                    )
                ).getOrNull()
                if (parsed != null) {
                    title = parsed.cleanTitle
                    courseId = parsed.matchedCourseId
                    weekNumber = (parsed.weekNumber ?: focusWeek).coerceIn(1, loadedSemester.totalWeeks)
                    workMode = parsed.workMode
                    taskType = parsed.taskType
                    deadlineIso = parsed.deadlineIso.orEmpty()
                } else {
                    title = incoming.subject ?: incoming.text.lines().firstOrNull().orEmpty().take(80)
                }
            }
        }
        isLoadingInit = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Simpan ke assignment-log")
                        Text(
                            text = "Semester Aktif: ${activeSemester.name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(imageVector = Icons.Outlined.Close, contentDescription = "Tutup")
                    }
                },
            )
        },
    ) { innerPadding ->
        if (isLoadingInit) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(12.dp))
                Text("Memproses konten dari share...")
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (availableModes.size > 1) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        availableModes.forEach { m ->
                            FilterChip(
                                selected = mode == m,
                                onClick = { mode = m },
                                label = { Text(m.label) },
                            )
                        }
                    }
                }

                if (statusBanner != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = statusBanner.orEmpty(),
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }

                if (mode == CaptureMode.WEB_MODULE) {
                    OutlinedTextField(
                        value = sourceUrl,
                        onValueChange = { sourceUrl = it },
                        label = { Text("URL Modul") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = {
                            isFetchingWeb = true
                            statusBanner = null
                            scope.launch {
                                val res = WebModuleFetcher.fetchAsMarkdown(sourceUrl)
                                isFetchingWeb = false
                                res.onSuccess { fetched ->
                                    sourceUrl = fetched.sourceUrl
                                    title = fetched.title
                                    notesOrMarkdown = fetched.markdown
                                    statusBanner = if (fetched.looksLikeEmptyJsPage) {
                                        "Halaman tampak berbasis JavaScript. Tempel teks/Markdown manual di kotak bawah bila konten kosong."
                                    } else {
                                        "Berhasil dikonversi (${fetched.charCount} karakter Markdown siap offline)."
                                    }
                                }.onFailure { err ->
                                    statusBanner = (err.message ?: "Gagal mengambil halaman web.") +
                                        " Kamu tetap bisa menyimpan teks/Markdown manual di bawah."
                                }
                            }
                        },
                        enabled = sourceUrl.isNotBlank() && !isFetchingWeb,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (isFetchingWeb) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                            Text(" Mengonversi HTML → Markdown...")
                        } else {
                            Text("Ambil & Konversi URL → Markdown")
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = {
                        Text(
                            when (mode) {
                                CaptureMode.TASK -> "Judul Tugas"
                                CaptureMode.WEB_MODULE -> "Judul Modul"
                                CaptureMode.PDF_MATERIAL -> "Judul PDF"
                                CaptureMode.INSIGHT -> "Judul Insight Dosen"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                WeekAndCoursePickerRow(
                    weekNumber = weekNumber,
                    totalWeeks = activeSemester.totalWeeks,
                    onWeekChange = { weekNumber = it },
                    courses = courses,
                    selectedCourseId = courseId,
                    onCourseChange = { courseId = it },
                )

                if (mode == CaptureMode.TASK) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WorkMode.entries.forEach { wm ->
                            FilterChip(
                                selected = workMode == wm,
                                onClick = { workMode = wm },
                                label = { Text(DateFormatters.workModeLabel(wm)) },
                            )
                        }
                    }
                    if (workMode == WorkMode.GROUP_PBL) {
                        OutlinedTextField(
                            value = groupName,
                            onValueChange = { groupName = it },
                            label = { Text("Nama Proyek / Kelompok PBL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    OutlinedTextField(
                        value = deadlineIso,
                        onValueChange = { deadlineIso = it },
                        label = { Text("Deadline (YYYY-MM-DD, opsional)") },
                        placeholder = { Text("Kosong = Tanpa DL") },
                        isError = deadlineIso.isNotBlank() && !DateFormatters.isValidIsoDate(deadlineIso),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (mode == CaptureMode.PDF_MATERIAL && importedPdf != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = alsoCreateTaskForPdf,
                            onCheckedChange = { alsoCreateTaskForPdf = it },
                        )
                        Text(
                            text = "Sekaligus buat tugas baru & kaitkan PDF ini",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                OutlinedTextField(
                    value = notesOrMarkdown,
                    onValueChange = { notesOrMarkdown = it },
                    label = {
                        Text(
                            if (mode == CaptureMode.TASK) {
                                "Catatan / Teks WA Asli"
                            } else {
                                "Konten Markdown / Teks Offline"
                            }
                        )
                    },
                    minLines = 4,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth(),
                )

                val canSave = !isSaving && when (mode) {
                    CaptureMode.TASK -> title.isNotBlank() &&
                        (deadlineIso.isBlank() || DateFormatters.isValidIsoDate(deadlineIso))
                    CaptureMode.PDF_MATERIAL -> importedPdf != null && title.isNotBlank()
                    CaptureMode.WEB_MODULE -> sourceUrl.isNotBlank()
                    CaptureMode.INSIGHT -> title.isNotBlank() || notesOrMarkdown.isNotBlank()
                }

                Button(
                    onClick = {
                        isSaving = true
                        scope.launch {
                            val todayIso = DateFormatters.todayIso()
                            val targetSemesterId = activeSemester.id
                            when (mode) {
                                CaptureMode.TASK -> {
                                    app.repository.createTask(
                                        semesterId = targetSemesterId,
                                        title = title.trim(),
                                        notes = notesOrMarkdown.trim(),
                                        courseId = courseId,
                                        weekNumber = weekNumber,
                                        assignedDate = todayIso,
                                        deadlineEpochMs = DateFormatters.isoDateToEndOfDayEpochMs(deadlineIso),
                                        workMode = workMode,
                                        groupName = groupName,
                                        taskType = taskType,
                                    )
                                    onDone("Tugas tersimpan ke ${activeSemester.name}")
                                }

                                CaptureMode.WEB_MODULE -> {
                                    app.repository.saveMaterial(
                                        semesterId = targetSemesterId,
                                        title = title.trim().ifEmpty { "Modul Web Minggu $weekNumber" },
                                        courseId = courseId,
                                        weekNumber = weekNumber,
                                        kind = MaterialKind.WEB_URL,
                                        sourceUrl = sourceUrl.trim(),
                                        markdownContent = notesOrMarkdown.trim(),
                                    )
                                    onDone("Modul web tersimpan offline")
                                }

                                CaptureMode.PDF_MATERIAL -> {
                                    val pdf = importedPdf ?: return@launch
                                    val linkedTaskId = if (alsoCreateTaskForPdf) {
                                        app.repository.createTask(
                                            semesterId = targetSemesterId,
                                            title = title.trim(),
                                            notes = "Lampiran PDF dari Share Sheet.",
                                            courseId = courseId,
                                            weekNumber = weekNumber,
                                            assignedDate = todayIso,
                                            deadlineEpochMs = null,
                                            workMode = WorkMode.INDIVIDUAL,
                                            groupName = null,
                                            taskType = TaskType.OTHER,
                                        )
                                    } else {
                                        null
                                    }
                                    app.repository.saveMaterial(
                                        semesterId = targetSemesterId,
                                        title = title.trim(),
                                        courseId = courseId,
                                        weekNumber = weekNumber,
                                        kind = MaterialKind.PDF,
                                        localFilePath = pdf.localFilePath,
                                        markdownContent = notesOrMarkdown.trim(),
                                        linkToTaskId = linkedTaskId,
                                    )
                                    pdfSavedSuccessfully = true
                                    onDone(
                                        if (linkedTaskId != null) {
                                            "PDF & tugas baru tersimpan ke ${activeSemester.name}"
                                        } else {
                                            "PDF tersimpan offline di tab Materi"
                                        }
                                    )
                                }

                                CaptureMode.INSIGHT -> {
                                    app.repository.addLecturerInsight(
                                        semesterId = targetSemesterId,
                                        title = title.trim().ifEmpty {
                                            notesOrMarkdown.trim().take(48)
                                        },
                                        content = notesOrMarkdown.trim(),
                                        weekNumber = weekNumber,
                                        courseId = courseId,
                                    )
                                    onDone("Insight dosen tersimpan offline")
                                }
                            }
                        }
                    },
                    enabled = canSave,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (isSaving) "Menyimpan..." else "Simpan & Kembali",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
