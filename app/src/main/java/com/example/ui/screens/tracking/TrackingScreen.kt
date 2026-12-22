package com.example.ui.screens.tracking

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppSettings
import com.example.data.model.PersonCategory
import com.example.data.model.PersonWithStats
import com.example.ui.components.MetricPill
import com.example.ui.components.SanctuaryEmptyState
import com.example.ui.components.SanctuaryHeroBanner
import com.example.ui.viewmodel.MainViewModel

@Composable
fun TrackingScreen(
    viewModel: MainViewModel,
    settings: AppSettings,
    persons: List<PersonWithStats>,
    isGeneratingPdf: Boolean,
    onReviewMistakes: (PersonWithStats) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var showHalqahDialog by remember { mutableStateOf(false) }
    var showAddPersonDialog by remember { mutableStateOf(false) }
    var editingPerson by remember { mutableStateOf<PersonWithStats?>(null) }
    var loggingPerson by remember { mutableStateOf<PersonWithStats?>(null) }
    var forgettingPersonId by remember { mutableStateOf<Long?>(null) }
    var certificatePerson by remember { mutableStateOf<PersonWithStats?>(null) }
    var deletingPerson by remember { mutableStateOf<PersonWithStats?>(null) }

    val forgettingPerson = persons.firstOrNull { it.id == forgettingPersonId }
    val avgMastery = if (persons.isEmpty()) 0 else persons.map { it.masteryPercent }.average().toInt()
    val totalTodayMem = persons.sumOf { it.todayMemDone }
    val totalUnresolved = persons.sumOf { it.unresolvedForgettingCount }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddPersonDialog = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = "إضافة شخص") },
                text = { Text("إضافة شخص") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_person_fab")
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    SanctuaryHeroBanner(
                        title = settings.halqahName.ifBlank { "حلقة مُعين الحافظ" },
                        subtitle = if (settings.teacherName.isNotBlank()) {
                            "المعلم / المشرف: ${settings.teacherName}"
                        } else {
                            "اضبط اسم المعلم والحلقة لإدراجها في تقارير PDF وشهادات التقدير"
                        },
                        trailingBadge = "يعمل دون إنترنت (Offline)"
                    )
                }

                // Action Row: Settings + Comprehensive PDF Report Export
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { viewModel.exportAndShareComprehensiveReport(context) },
                            enabled = !isGeneratingPdf,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_pdf_report_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            )
                        ) {
                            if (isGeneratingPdf) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onSecondary
                                )
                            } else {
                                Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(19.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("تصدير تقرير PDF")
                        }

                        OutlinedButton(
                            onClick = { showHalqahDialog = true },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("halqah_settings_button")
                        ) {
                            Icon(Icons.Outlined.Settings, contentDescription = "إعدادات الحلقة", modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("إعدادات الحلقة")
                        }
                    }
                }

                // KPI Summary Row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricPill(
                            label = "الأشخاص",
                            value = "${persons.size}",
                            icon = Icons.Outlined.Groups,
                            tint = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier.weight(1f)
                        )
                        MetricPill(
                            label = "الإتقان",
                            value = "$avgMastery%",
                            icon = Icons.Outlined.TrendingUp,
                            tint = MaterialTheme.colorScheme.secondary,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.weight(1f)
                        )
                        MetricPill(
                            label = "حفظ اليوم",
                            value = "$totalTodayMem ص",
                            icon = Icons.Outlined.MenuBook,
                            tint = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.weight(1f)
                        )
                        MetricPill(
                            label = "مواضع نسيان",
                            value = "$totalUnresolved",
                            icon = Icons.Outlined.BookmarkBorder,
                            tint = MaterialTheme.colorScheme.tertiary,
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "قائمة المتابعة (${persons.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "محفوظ محلياً",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (persons.isEmpty()) {
                    item {
                        SanctuaryEmptyState(
                            title = "ابدأ بإضافة أول شخص للمتابعة",
                            description = "أضف نفسك أو طلابك أو أبناءك لتسجيل الحفظ والمراجعة وحساب الإتقان وإصدار شهادات التقدير.",
                            icon = Icons.Outlined.Groups,
                            action = {
                                Button(onClick = { showAddPersonDialog = true }) {
                                    Icon(Icons.Filled.Add, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("إضافة شخص")
                                }
                            }
                        )
                    }
                } else {
                    items(persons, key = { it.id }) { person ->
                        PersonTrackingCard(
                            person = person,
                            onLogProgress = { loggingPerson = person },
                            onManageForgetting = { forgettingPersonId = person.id },
                            onReviewMistakes = { onReviewMistakes(person) },
                            onIssueCertificate = { certificatePerson = person },
                            onEdit = { editingPerson = person },
                            onDelete = { deletingPerson = person }
                        )
                    }
                }
            }
        }
    }

    if (showHalqahDialog) {
        HalqahSettingsDialog(
            initialTeacherName = settings.teacherName,
            initialHalqahName = settings.halqahName,
            onDismiss = { showHalqahDialog = false },
            onSave = { teacher, halqah ->
                viewModel.saveHalqahSettings(teacher, halqah)
                showHalqahDialog = false
            }
        )
    }

    if (showAddPersonDialog) {
        PersonEditorDialog(
            existing = null,
            onDismiss = { showAddPersonDialog = false },
            onSave = { name, cat, mem, rev ->
                viewModel.addPerson(name, cat, mem, rev)
                showAddPersonDialog = false
            }
        )
    }

    editingPerson?.let { p ->
        PersonEditorDialog(
            existing = p,
            onDismiss = { editingPerson = null },
            onSave = { name, cat, mem, rev ->
                viewModel.updatePerson(p.id, name, cat, mem, rev)
                editingPerson = null
            }
        )
    }

    loggingPerson?.let { p ->
        LogProgressDialog(
            person = p,
            onDismiss = { loggingPerson = null },
            onSave = { mem, rev, notes ->
                viewModel.logDailyProgress(p.id, mem, rev, notes)
                loggingPerson = null
            }
        )
    }

    forgettingPerson?.let { p ->
        ForgettingPointsDialog(
            person = p,
            onDismiss = { forgettingPersonId = null },
            onAddPoint = { loc, type -> viewModel.addForgettingPoint(p.id, loc, type) },
            onToggleResolved = { id, resolved -> viewModel.toggleForgettingResolved(id, resolved) },
            onDeletePoint = { id -> viewModel.deleteForgettingPoint(id) }
        )
    }

    certificatePerson?.let { p ->
        CertificateDialog(
            person = p,
            defaultTeacherName = settings.teacherName,
            onDismiss = { certificatePerson = null },
            onExport = { studentName, teacherName, certType, portion, printInstead ->
                viewModel.generateAndHandleCertificate(
                    context = context,
                    studentName = studentName,
                    teacherName = teacherName,
                    certificateType = certType,
                    achievedPortion = portion,
                    masteryPercent = p.masteryPercent,
                    printInsteadOfShare = printInstead
                )
                certificatePerson = null
            }
        )
    }

    deletingPerson?.let { p ->
        ConfirmDeletePersonDialog(
            person = p,
            onDismiss = { deletingPerson = null },
            onConfirm = {
                viewModel.deletePerson(p)
                deletingPerson = null
            }
        )
    }
}

@Composable
private fun PersonTrackingCard(
    person: PersonWithStats,
    onLogProgress: () -> Unit,
    onManageForgetting: () -> Unit,
    onReviewMistakes: () -> Unit,
    onIssueCertificate: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val memProgress by animateFloatAsState(
        targetValue = if (person.dailyMemTarget > 0) {
            (person.todayMemDone.toFloat() / person.dailyMemTarget).coerceIn(0f, 1f)
        } else 0f,
        label = "mem_progress"
    )
    val revProgress by animateFloatAsState(
        targetValue = if (person.dailyRevTarget > 0) {
            (person.todayRevDone.toFloat() / person.dailyRevTarget).coerceIn(0f, 1f)
        } else 0f,
        label = "rev_progress"
    )

    val categoryColor = when (person.category) {
        PersonCategory.PERSONAL -> MaterialTheme.colorScheme.secondary
        PersonCategory.STUDENT -> MaterialTheme.colorScheme.primary
        PersonCategory.CHILD -> MaterialTheme.colorScheme.tertiary
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("person_card_${person.id}"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = person.name.take(1),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = person.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = categoryColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = person.category.labelAr,
                                style = MaterialTheme.typography.labelSmall,
                                color = categoryColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocalFireDepartment,
                                contentDescription = "الاستمرارية",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "${person.streakDays} يوم",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Mastery badge
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (person.masteryPercent >= 80) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${person.masteryPercent}%",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (person.masteryPercent >= 80) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "إتقان",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Progress Bars
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ProgressRow(
                    label = "الحفظ اليومي",
                    value = "${person.todayMemDone} / ${person.dailyMemTarget} صفحات",
                    progress = memProgress,
                    color = MaterialTheme.colorScheme.primary
                )
                ProgressRow(
                    label = "المراجعة اليومية",
                    value = "${person.todayRevDone} / ${person.dailyRevTarget} صفحات",
                    progress = revProgress,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            // Extra Stats Line
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "الأربعون النووية: ${person.nawawiMemorizedCount}/42",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "مواضع النسيان: ${person.unresolvedForgettingCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (person.unresolvedForgettingCount > 0) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Action Controls (minimum 48.dp touch targets!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onLogProgress,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(Icons.Outlined.PlaylistAddCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("إنجاز", maxLines = 1)
                }

                OutlinedButton(
                    onClick = onManageForgetting,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("النسيان", maxLines = 1)
                }

                FilledTonalButton(
                    onClick = onIssueCertificate,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("issue_cert_button_${person.id}"),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(Icons.Outlined.WorkspacePremium, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("شهادة", maxLines = 1)
                }
            }

            if (person.unresolvedForgettingCount > 0) {
                OutlinedButton(
                    onClick = onReviewMistakes,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("review_mistakes_button_${person.id}"),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f))
                ) {
                    Icon(
                        Icons.Outlined.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "مراجعة أخطائي (${person.unresolvedForgettingCount})",
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "الإجمالي: ${person.totalMemPages} حفظ • ${person.totalRevPages} مراجعة",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = "تعديل بيانات ${person.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = "حذف ${person.name}",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ProgressRow(
    label: String,
    value: String,
    progress: Float,
    color: androidx.compose.ui.graphics.Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(value, style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(50)),
            color = color,
            trackColor = color.copy(alpha = 0.14f)
        )
    }
}
