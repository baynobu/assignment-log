package io.github.baynobu.assignmentlog.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.baynobu.assignmentlog.core.MaterialKind
import io.github.baynobu.assignmentlog.data.db.CourseEntity
import io.github.baynobu.assignmentlog.network.WebModuleFetcher
import io.github.baynobu.assignmentlog.pdf.ImportedPdfResult
import io.github.baynobu.assignmentlog.pdf.PdfStorageAndExtractor
import io.github.baynobu.assignmentlog.ui.AppUiState
import io.github.baynobu.assignmentlog.ui.components.ArchiveModeBanner
import io.github.baynobu.assignmentlog.ui.components.CourseBadge
import io.github.baynobu.assignmentlog.ui.components.NeutralTag
import io.github.baynobu.assignmentlog.ui.theme.extendedColors
import io.github.baynobu.assignmentlog.ui.util.ClipboardUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MaterialsScreen(
    state: AppUiState,
    onOpenMaterial: (Long) -> Unit,
    onSaveMaterial: (
        title: String,
        courseId: Long?,
        weekNumber: Int,
        kind: MaterialKind,
        sourceUrl: String?,
        localFilePath: String?,
        markdownContent: String,
    ) -> Unit,
    onDeleteMaterial: (Long) -> Unit,
    onReturnToActiveSemester: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val extended = extendedColors()
    val scope = rememberCoroutineScope()

    var selectedKind by remember { mutableStateOf<MaterialKind?>(null) }
    var selectedCourseId by remember { mutableStateOf<Long?>(null) }

    var showWebUrlDialog by remember { mutableStateOf(false) }
    var showInsightDialog by remember { mutableStateOf(false) }
    var importingPdf by remember { mutableStateOf(false) }
    var pendingPdfResult by remember { mutableStateOf<ImportedPdfResult?>(null) }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        importingPdf = true
        scope.launch {
            val result = PdfStorageAndExtractor.importFromUri(context, uri)
            importingPdf = false
            result.onSuccess { imported ->
                pendingPdfResult = imported
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    err.message ?: "Gagal mengimpor file PDF",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    val coursesById = remember(state.allCourses) {
        state.allCourses.associateBy { it.id }
    }

    val filteredMaterials = remember(state.materials, selectedKind, selectedCourseId) {
        state.materials.filter { mat ->
            (selectedKind == null || mat.kind == selectedKind) &&
                (selectedCourseId == null || mat.courseId == selectedCourseId)
        }
    }

    val defaultWeek = state.weekPlan?.focusWeek ?: state.selectedWeek

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Materi & Insight",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = "${state.materials.size} materi tersimpan offline · siap Copy Markdown",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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

        // 3 quick-add material actions per 03-ui-wireflow.md (hidden in read-only archive mode)
        if (!state.isViewingArchive) {
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(onClick = { showWebUrlDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Language,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(" URL Modul")
                    }
                    OutlinedButton(
                        onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                        enabled = !importingPdf,
                    ) {
                        if (importingPdf) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                            Text(" Mengimpor...")
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.PictureAsPdf,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(" Pilih PDF")
                        }
                    }
                    OutlinedButton(onClick = { showInsightDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Lightbulb,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(" Insight / Teks")
                    }
                }
            }
        }

        // Kind filters
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedKind == null,
                        onClick = { selectedKind = null },
                        label = { Text("Semua") },
                    )
                }
                items(MaterialKind.entries) { kind ->
                    FilterChip(
                        selected = selectedKind == kind,
                        onClick = { selectedKind = if (selectedKind == kind) null else kind },
                        label = { Text(materialKindLabel(kind)) },
                    )
                }
            }
        }

        // Course filter strip (only when courses exist)
        if (state.activeCourses.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedCourseId == null,
                            onClick = { selectedCourseId = null },
                            label = { Text("Semua Matkul") },
                        )
                    }
                    items(state.activeCourses, key = { "cf-${it.id}" }) { course ->
                        FilterChip(
                            selected = selectedCourseId == course.id,
                            onClick = {
                                selectedCourseId = if (selectedCourseId == course.id) null else course.id
                            },
                            label = { Text(course.shortCode) },
                        )
                    }
                }
            }
        }

        if (filteredMaterials.isEmpty()) {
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
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (state.materials.isEmpty()) {
                                "Belum ada materi tersimpan"
                            } else {
                                "Tidak ada materi untuk filter ini"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = "Tempel URL GitBook/Codelabs, pilih PDF lokal, atau Share langsung dari WhatsApp & browser agar tersimpan offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(filteredMaterials, key = { "mat-${it.id}" }) { material ->
                val course = material.courseId?.let { coursesById[it] }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenMaterial(material.id) },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, extended.cardBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                NeutralTag(text = "Minggu ${material.weekNumber}")
                                NeutralTag(text = materialKindLabel(material.kind))
                                if (course != null) {
                                    CourseBadge(course = course)
                                }
                            }
                            Text(
                                text = material.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (material.markdownContent.isNotBlank()) {
                                Text(
                                    text = material.markdownContent.replace('\n', ' '),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = { ClipboardUtils.copyMaterialMarkdown(context, material) },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = "Copy Markdown",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            if (!state.isViewingArchive) {
                                IconButton(onClick = { onDeleteMaterial(material.id) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Hapus materi",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWebUrlDialog) {
        ImportWebUrlDialog(
            defaultWeek = defaultWeek,
            totalWeeks = state.semesterConfig.totalWeeks,
            courses = state.activeCourses,
            onDismiss = { showWebUrlDialog = false },
            onSave = { title, courseId, week, url, markdown ->
                onSaveMaterial(
                    title,
                    courseId,
                    week,
                    MaterialKind.WEB_URL,
                    url,
                    null,
                    markdown,
                )
                showWebUrlDialog = false
            },
        )
    }

    val pdfData = pendingPdfResult
    if (pdfData != null) {
        SaveImportedPdfDialog(
            imported = pdfData,
            defaultWeek = defaultWeek,
            totalWeeks = state.semesterConfig.totalWeeks,
            courses = state.activeCourses,
            onDismiss = {
                PdfStorageAndExtractor.deleteLocalPdfIfExists(pdfData.localFilePath)
                pendingPdfResult = null
            },
            onSave = { title, courseId, week, markdown ->
                onSaveMaterial(
                    title,
                    courseId,
                    week,
                    MaterialKind.PDF,
                    null,
                    pdfData.localFilePath,
                    markdown,
                )
                pendingPdfResult = null
            },
        )
    }

    if (showInsightDialog) {
        AddManualMaterialDialog(
            defaultWeek = defaultWeek,
            totalWeeks = state.semesterConfig.totalWeeks,
            courses = state.activeCourses,
            onDismiss = { showInsightDialog = false },
            onSave = { title, courseId, week, kind, content ->
                onSaveMaterial(
                    title,
                    courseId,
                    week,
                    kind,
                    null,
                    null,
                    content,
                )
                showInsightDialog = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImportWebUrlDialog(
    defaultWeek: Int,
    totalWeeks: Int,
    courses: List<CourseEntity>,
    onDismiss: () -> Unit,
    onSave: (title: String, courseId: Long?, week: Int, sourceUrl: String, markdown: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var urlInput by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var markdown by remember { mutableStateOf("") }
    var resolvedUrl by remember { mutableStateOf<String?>(null) }
    var courseId by remember { mutableStateOf<Long?>(null) }
    var weekNumber by remember { mutableIntStateOf(defaultWeek.coerceIn(1, totalWeeks)) }

    var isFetching by remember { mutableStateOf(false) }
    var warningMessage by remember { mutableStateOf<String?>(null) }
    var showManualFallback by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Impor URL Modul → Markdown") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("URL Modul (HTTPS)") },
                    placeholder = { Text("https://docs.kampus.ac.id/modul-3") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    onClick = {
                        isFetching = true
                        warningMessage = null
                        scope.launch {
                            val res = WebModuleFetcher.fetchAsMarkdown(urlInput)
                            isFetching = false
                            res.onSuccess { fetched ->
                                resolvedUrl = fetched.sourceUrl
                                if (title.isBlank()) title = fetched.title
                                markdown = fetched.markdown
                                showManualFallback = true
                                if (fetched.looksLikeEmptyJsPage) {
                                    warningMessage =
                                        "Halaman tampak dirender lewat JavaScript sehingga konten statis minim. Silakan tempel teks/Markdown manual di kotak bawah."
                                }
                            }.onFailure { err ->
                                showManualFallback = true
                                warningMessage = (err.message ?: "Gagal mengambil halaman web.") +
                                    " Kamu tetap bisa menempel teks/Markdown secara manual di bawah."
                            }
                        }
                    },
                    enabled = urlInput.isNotBlank() && !isFetching,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (isFetching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Text(" Mengambil & Konversi...")
                    } else {
                        Text("Ambil & Konversi ke Markdown")
                    }
                }

                if (warningMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Text(
                            text = warningMessage.orEmpty(),
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }

                WeekAndCoursePickerRow(
                    weekNumber = weekNumber,
                    totalWeeks = totalWeeks,
                    onWeekChange = { weekNumber = it },
                    courses = courses,
                    selectedCourseId = courseId,
                    onCourseChange = { courseId = it },
                )

                if (showManualFallback || markdown.isNotBlank() || title.isNotBlank()) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Judul Modul") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = markdown,
                        onValueChange = { markdown = it },
                        label = { Text("Hasil / Tempel Markdown Manual") },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    TextButton(onClick = { showManualFallback = true }) {
                        Text("Atau tempel teks/Markdown manual tanpa fetch")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val finalUrl = resolvedUrl ?: urlInput.trim()
                    val finalTitle = title.trim().ifEmpty { "Modul Web Minggu $weekNumber" }
                    onSave(finalTitle, courseId, weekNumber, finalUrl, markdown)
                },
                enabled = (title.isNotBlank() || markdown.isNotBlank()) && urlInput.isNotBlank(),
            ) {
                Text("Simpan Offline")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

@Composable
private fun SaveImportedPdfDialog(
    imported: ImportedPdfResult,
    defaultWeek: Int,
    totalWeeks: Int,
    courses: List<CourseEntity>,
    onDismiss: () -> Unit,
    onSave: (title: String, courseId: Long?, week: Int, markdown: String) -> Unit,
) {
    var title by remember(imported) { mutableStateOf(imported.displayTitle) }
    var markdown by remember(imported) { mutableStateOf(imported.extractedMarkdown) }
    var courseId by remember { mutableStateOf<Long?>(null) }
    var weekNumber by remember { mutableIntStateOf(defaultWeek.coerceIn(1, totalWeeks)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Simpan PDF Offline") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (imported.hasExtractedText) {
                        "PDF disalin ke penyimpanan lokal (${imported.pageCount} halaman, teks berhasil diekstrak)."
                    } else {
                        "PDF disalin ke penyimpanan lokal (${imported.pageCount} halaman). Teks otomatis minim (kemungkinan PDF scan); kamu bisa langsung membuka PDF offline atau tambah catatan di bawah."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Judul PDF") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                WeekAndCoursePickerRow(
                    weekNumber = weekNumber,
                    totalWeeks = totalWeeks,
                    onWeekChange = { weekNumber = it },
                    courses = courses,
                    selectedCourseId = courseId,
                    onCourseChange = { courseId = it },
                )
                OutlinedTextField(
                    value = markdown,
                    onValueChange = { markdown = it },
                    label = { Text("Preview Teks / Markdown") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(title, courseId, weekNumber, markdown) },
                enabled = title.isNotBlank(),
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
private fun AddManualMaterialDialog(
    defaultWeek: Int,
    totalWeeks: Int,
    courses: List<CourseEntity>,
    onDismiss: () -> Unit,
    onSave: (title: String, courseId: Long?, week: Int, kind: MaterialKind, content: String) -> Unit,
) {
    var kind by remember { mutableStateOf(MaterialKind.LECTURER_INSIGHT) }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var courseId by remember { mutableStateOf<Long?>(null) }
    var weekNumber by remember { mutableIntStateOf(defaultWeek.coerceIn(1, totalWeeks)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat Insight / Teks Materi") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = kind == MaterialKind.LECTURER_INSIGHT,
                        onClick = { kind = MaterialKind.LECTURER_INSIGHT },
                        label = { Text("Insight Dosen") },
                    )
                    FilterChip(
                        selected = kind == MaterialKind.RAW_TEXT,
                        onClick = { kind = MaterialKind.RAW_TEXT },
                        label = { Text("Teks / MD") },
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Judul") },
                    placeholder = { Text("Misal: Kriteria Penilaian UTS / Ringkasan Bab 3") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                WeekAndCoursePickerRow(
                    weekNumber = weekNumber,
                    totalWeeks = totalWeeks,
                    onWeekChange = { weekNumber = it },
                    courses = courses,
                    selectedCourseId = courseId,
                    onCourseChange = { courseId = it },
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Isi Catatan / Markdown") },
                    minLines = 4,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        title.trim().ifEmpty { content.trim().take(48) },
                        courseId,
                        weekNumber,
                        kind,
                        content,
                    )
                },
                enabled = title.isNotBlank() || content.isNotBlank(),
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeekAndCoursePickerRow(
    weekNumber: Int,
    totalWeeks: Int,
    onWeekChange: (Int) -> Unit,
    courses: List<CourseEntity>,
    selectedCourseId: Long?,
    onCourseChange: (Long?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Minggu ke-$weekNumber",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { if (weekNumber > 1) onWeekChange(weekNumber - 1) },
                    enabled = weekNumber > 1,
                ) { Text("-1") }
                TextButton(
                    onClick = { if (weekNumber < totalWeeks) onWeekChange(weekNumber + 1) },
                    enabled = weekNumber < totalWeeks,
                ) { Text("+1") }
            }
        }
        if (courses.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = selectedCourseId == null,
                    onClick = { onCourseChange(null) },
                    label = { Text("Umum") },
                )
                courses.forEach { course ->
                    FilterChip(
                        selected = selectedCourseId == course.id,
                        onClick = { onCourseChange(course.id) },
                        label = { Text(course.shortCode) },
                    )
                }
            }
        }
    }
}
