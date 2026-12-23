package io.github.baynobu.assignmentlog.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.baynobu.assignmentlog.data.prefs.ThemeMode
import io.github.baynobu.assignmentlog.ui.theme.extendedColors
import io.github.baynobu.assignmentlog.ui.util.DateFormatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    initialSemesterLabel: String,
    initialSemesterStartIso: String,
    initialTotalWeeks: Int,
    currentThemeMode: ThemeMode,
    isManualPreview: Boolean,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSkip: () -> Unit,
    onFinish: (semesterLabel: String, semesterStartIso: String, totalWeeks: Int) -> Unit,
) {
    val extended = extendedColors()
    var step by remember { mutableIntStateOf(0) }

    var semesterLabel by remember(initialSemesterLabel) { mutableStateOf(initialSemesterLabel) }
    var semesterStartIso by remember(initialSemesterStartIso) { mutableStateOf(initialSemesterStartIso) }
    var totalWeeksText by remember(initialTotalWeeks) { mutableStateOf(initialTotalWeeks.toString()) }

    val startValid = DateFormatters.isValidIsoDate(semesterStartIso)
    val parsedWeeks = totalWeeksText.toIntOrNull()
    val weeksValid = parsedWeeks != null && parsedWeeks in 1..52

    val heroBrush = Brush.verticalGradient(
        colors = listOf(
            extended.heroGradient.start,
            extended.heroGradient.end,
        ),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(heroBrush),
    ) {
        // Top gradient hero illustration (Artboard 1 split proportion, 100% vector Compose)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.42f)
                .statusBarsPadding(),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.10f),
                    radius = size.minDimension * 0.48f,
                    center = Offset(size.width * 0.16f, size.height * 0.25f),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = size.minDimension * 0.36f,
                    center = Offset(size.width * 0.86f, size.height * 0.72f),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.14f),
                    radius = size.minDimension * 0.12f,
                    center = Offset(size.width * 0.78f, size.height * 0.22f),
                )
            }

            TextButton(
                onClick = onSkip,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(
                    text = if (isManualPreview) "Tutup" else "Lewati",
                    color = extended.heroGradient.onGradient.copy(alpha = 0.92f),
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Stylized floating task & semester cards
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HeroMiniPillCard(
                        icon = Icons.Outlined.CalendarMonth,
                        title = "Minggu 1–17",
                        subtitle = "UTS · PBL · UAS",
                        accent = extended.bentoAmber.start,
                        modifier = Modifier.rotate(-2.5f),
                    )
                    HeroMiniPillCard(
                        icon = Icons.Outlined.Group,
                        title = "Individu & PBL",
                        subtitle = "Terpisah rapi",
                        accent = extended.bentoCoral.start,
                        modifier = Modifier.rotate(2.5f),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White.copy(alpha = 0.18f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(extended.bentoMint.start),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Bolt,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "assignment-log",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                                color = Color.White,
                            )
                            Text(
                                text = "100% Offline · Cepat < 1 detik · BYOK AI",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.88f),
                            )
                        }
                    }
                }
            }
        }

        // Bottom rounded sheet
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.58f),
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Step indicator pills
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(2) { idx ->
                        val active = step == idx
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (active) 28.dp else 8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                                    }
                                ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                AnimatedContent(
                    targetState = step,
                    label = "onboarding_step",
                    modifier = Modifier.fillMaxWidth(),
                ) { currentStep ->
                    if (currentStep == 0) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text(
                                text = "Kelola Tugas Kuliah Lebih Hidup & Tenang",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Catat tugas < 10 detik dari aplikasi atau Share WhatsApp, pantau timeline Minggu 1–17, dan simpan modul Markdown 100% offline.",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Pilih Tampilan (Preview Langsung)",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    val themeOptions = listOf(
                                        Triple(ThemeMode.SYSTEM, "Ikuti Sistem", Icons.Outlined.SettingsBrightness),
                                        Triple(ThemeMode.LIGHT, "Terang", Icons.Outlined.LightMode),
                                        Triple(ThemeMode.DARK, "Gelap", Icons.Outlined.DarkMode),
                                    )
                                    themeOptions.forEach { (mode, label, icon) ->
                                        FilterChip(
                                            selected = currentThemeMode == mode,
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
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Button(
                                onClick = { step = 1 },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            ) {
                                Text(
                                    text = "Atur Semester Awal",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Siapkan Semester Aktif",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Kamu selalu bisa mengubah jadwal semester, mata kuliah, dan milestone kapan saja di Pengaturan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            OutlinedTextField(
                                value = semesterLabel,
                                onValueChange = { semesterLabel = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Nama Semester") },
                                placeholder = { Text("Semester 6") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedTextField(
                                    value = semesterStartIso,
                                    onValueChange = { semesterStartIso = it },
                                    modifier = Modifier.weight(1.45f),
                                    label = { Text("Mulai Minggu 1 (ISO)") },
                                    placeholder = { Text("2027-02-08") },
                                    isError = !startValid,
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                )
                                OutlinedTextField(
                                    value = totalWeeksText,
                                    onValueChange = { totalWeeksText = it.take(2) },
                                    modifier = Modifier.weight(0.75f),
                                    label = { Text("Minggu") },
                                    isError = !weeksValid,
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                )
                            }

                            FilterChip(
                                selected = semesterStartIso == DateFormatters.currentMondayIso(),
                                onClick = { semesterStartIso = DateFormatters.currentMondayIso() },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                label = {
                                    Text("Gunakan Senin Minggu Ini (${DateFormatters.currentMondayIso()})")
                                },
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { step = 0 },
                                    modifier = Modifier
                                        .weight(0.38f)
                                        .height(52.dp),
                                    shape = RoundedCornerShape(16.dp),
                                ) {
                                    Text("Kembali")
                                }
                                Button(
                                    onClick = {
                                        if (startValid && parsedWeeks != null && semesterLabel.isNotBlank()) {
                                            onFinish(
                                                semesterLabel.trim(),
                                                semesterStartIso.trim(),
                                                parsedWeeks,
                                            )
                                        }
                                    },
                                    enabled = startValid && weeksValid && semesterLabel.isNotBlank(),
                                    modifier = Modifier
                                        .weight(0.62f)
                                        .height(52.dp),
                                    shape = RoundedCornerShape(16.dp),
                                ) {
                                    Text(
                                        text = "Mulai Catat Tugas",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun HeroMiniPillCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = Color.White.copy(alpha = 0.20f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.84f),
                )
            }
        }
    }
}
