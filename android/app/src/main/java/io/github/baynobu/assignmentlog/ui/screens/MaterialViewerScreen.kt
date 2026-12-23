package io.github.baynobu.assignmentlog.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.baynobu.assignmentlog.core.MaterialKind
import io.github.baynobu.assignmentlog.data.db.CourseEntity
import io.github.baynobu.assignmentlog.data.db.MaterialEntity
import io.github.baynobu.assignmentlog.data.db.TaskWithDetails
import io.github.baynobu.assignmentlog.pdf.PdfStorageAndExtractor
import io.github.baynobu.assignmentlog.ui.components.ArchiveModeBanner
import io.github.baynobu.assignmentlog.ui.components.CourseBadge
import io.github.baynobu.assignmentlog.ui.components.MarkdownContentView
import io.github.baynobu.assignmentlog.ui.components.NeutralTag
import io.github.baynobu.assignmentlog.ui.util.ClipboardUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MaterialViewerScreen(
    material: MaterialEntity,
    course: CourseEntity?,
    tasks: List<TaskWithDetails>,
    isReadOnly: Boolean = false,
    semesterName: String = "",
    activeSemesterName: String? = null,
    onReturnToActiveSemester: () -> Unit = {},
    onBack: () -> Unit,
    onUpdateMaterial: (MaterialEntity) -> Unit,
    onDeleteMaterial: (Long) -> Unit,
    onLinkTask: (taskId: Long, materialId: Long) -> Unit,
    onUnlinkTask: (taskId: Long, materialId: Long) -> Unit,
    onExtractTaskWithAi: (MaterialEntity) -> Unit,
) {
    val context = LocalContext.current
    var showRawMarkdown by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showLinkDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val linkedTaskIds = remember(tasks, material.id) {
        tasks.filter { task -> task.materials.any { it.id == material.id } }
            .map { it.task.id }
            .toSet()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Viewer Materi") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Kembali",
                        )
                    }
                },
                actions = {
                    if (!isReadOnly) {
                        IconButton(onClick = { showEditDialog = true }) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Edit atau tempel Markdown",
                            )
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Hapus materi",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isReadOnly) {
                ArchiveModeBanner(
                    semesterName = semesterName,
                    activeSemesterName = activeSemesterName,
                    onReturnToActive = {
                        onReturnToActiveSemester()
                        onBack()
                    },
                )
            }

            Text(
                text = material.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                NeutralTag(text = "Minggu ${material.weekNumber}")
                NeutralTag(text = materialKindLabel(material.kind))
                if (course != null) {
                    CourseBadge(course = course)
                }
                NeutralTag(text = "${material.markdownContent.length} karakter")
                if (linkedTaskIds.isNotEmpty()) {
                    NeutralTag(text = "Terkait ${linkedTaskIds.size} tugas")
                }
            }

            if (!material.sourceUrl.isNullOrBlank()) {
                Text(
                    text = "Sumber: ${material.sourceUrl}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            // Primary action strip
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { ClipboardUtils.copyMaterialMarkdown(context, material) },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(" Copy Markdown")
                }

                if (!material.localFilePath.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = {
                            val intent = PdfStorageAndExtractor.createOpenPdfIntent(
                                context,
                                material.localFilePath,
                            )
                            if (intent == null) {
                                Toast.makeText(
                                    context,
                                    "File PDF lokal tidak ditemukan.",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            } else {
                                runCatching { context.startActivity(intent) }.onFailure {
                                    Toast.makeText(
                                        context,
                                        "Tidak ada aplikasi pembuka PDF di perangkat ini.",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PictureAsPdf,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(" Buka PDF")
                    }
                }

                if (!isReadOnly) {
                    OutlinedButton(onClick = { onExtractTaskWithAi(material) }) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(" Ekstrak Tugas (AI)")
                    }

                    OutlinedButton(onClick = { showLinkDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Link,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(" Kaitkan ke Tugas")
                    }
                }
            }

            // Preview vs Raw Markdown toggle
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showRawMarkdown,
                    onClick = { showRawMarkdown = false },
                    label = { Text("Tampilan Rapi") },
                )
                FilterChip(
                    selected = showRawMarkdown,
                    onClick = { showRawMarkdown = true },
                    label = { Text("Raw Markdown") },
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    if (showRawMarkdown) {
                        SelectionContainer {
                            Text(
                                text = material.markdownContent.ifBlank { "(Kosong)" },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                            )
                        }
                    } else {
                        MarkdownContentView(markdown = material.markdownContent)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showEditDialog) {
        var editTitle by remember(material.id) { mutableStateOf(material.title) }
        var editContent by remember(material.id) { mutableStateOf(material.markdownContent) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit / Tempel Markdown") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text("Judul materi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = editContent,
                        onValueChange = { editContent = it },
                        label = { Text("Isi Markdown / Teks") },
                        minLines = 6,
                        maxLines = 12,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateMaterial(
                            material.copy(
                                title = editTitle.trim().ifEmpty { material.title },
                                markdownContent = editContent.trim(),
                            )
                        )
                        showEditDialog = false
                    },
                    enabled = editTitle.isNotBlank(),
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Batal") }
            },
        )
    }

    if (showLinkDialog) {
        AlertDialog(
            onDismissRequest = { showLinkDialog = false },
            title = { Text("Kaitkan ke Tugas") },
            text = {
                if (tasks.isEmpty()) {
                    Text("Belum ada tugas. Buat tugas dulu di tab Log.")
                } else {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        tasks.forEach { item ->
                            val isLinked = linkedTaskIds.contains(item.task.id)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = isLinked,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            onLinkTask(item.task.id, material.id)
                                        } else {
                                            onUnlinkTask(item.task.id, material.id)
                                        }
                                    },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.task.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        text = "Minggu ${item.task.weekNumber}" +
                                            (item.course?.let { " · ${it.shortCode}" } ?: ""),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLinkDialog = false }) { Text("Selesai") }
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus Materi?") },
            text = {
                Text(
                    "Materi \"${material.title}\" (termasuk salinan PDF lokal bila ada) akan dihapus permanen."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteMaterial(material.id)
                        onBack()
                    },
                ) {
                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Batal") }
            },
        )
    }
}

fun materialKindLabel(kind: MaterialKind): String = when (kind) {
    MaterialKind.PDF -> "PDF"
    MaterialKind.WEB_URL -> "Web Modul"
    MaterialKind.LECTURER_INSIGHT -> "Insight Dosen"
    MaterialKind.RAW_TEXT -> "Teks / MD"
}
