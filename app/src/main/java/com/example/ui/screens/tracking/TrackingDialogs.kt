package com.example.ui.screens.tracking

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.model.CertificateType
import com.example.data.model.PersonCategory
import com.example.data.model.PersonWithStats

@Composable
fun HalqahSettingsDialog(
    initialTeacherName: String,
    initialHalqahName: String,
    onDismiss: () -> Unit,
    onSave: (teacherName: String, halqahName: String) -> Unit
) {
    var teacherName by remember(initialTeacherName) { mutableStateOf(initialTeacherName) }
    var halqahName by remember(initialHalqahName) { mutableStateOf(initialHalqahName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إعدادات الحلقة والمشرف", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "تُستخدم هذه البيانات افتراضياً في ترويسة تقارير PDF وشهادات التقدير دون إنترنت.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = halqahName,
                    onValueChange = { halqahName = it },
                    label = { Text("اسم الحلقة") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("halqah_name_input")
                )
                OutlinedTextField(
                    value = teacherName,
                    onValueChange = { teacherName = it },
                    label = { Text("اسم المعلم / المشرف") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("teacher_name_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(teacherName, halqahName) },
                modifier = Modifier.testTag("save_halqah_settings_button")
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun PersonEditorDialog(
    existing: PersonWithStats?,
    onDismiss: () -> Unit,
    onSave: (name: String, category: PersonCategory, memTarget: Int, revTarget: Int) -> Unit
) {
    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var category by remember(existing) { mutableStateOf(existing?.category ?: PersonCategory.STUDENT) }
    var memTarget by remember(existing) { mutableStateOf((existing?.dailyMemTarget ?: 1).toString()) }
    var revTarget by remember(existing) { mutableStateOf((existing?.dailyRevTarget ?: 2).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (existing == null) "إضافة شخص جديد" else "تعديل بيانات الشخص",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("الاسم الكامل") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("person_name_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "الفئة",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PersonCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.labelAr) }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = memTarget,
                        onValueChange = { memTarget = it.filter(Char::isDigit).take(3) },
                        label = { Text("هدف الحفظ") },
                        suffix = { Text("ص") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = revTarget,
                        onValueChange = { revTarget = it.filter(Char::isDigit).take(3) },
                        label = { Text("هدف المراجعة") },
                        suffix = { Text("ص") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val m = memTarget.toIntOrNull() ?: 0
                    val r = revTarget.toIntOrNull() ?: 0
                    onSave(name, category, m, r)
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("save_person_button")
            ) {
                Text(if (existing == null) "إضافة" else "حفظ التعديلات")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun LogProgressDialog(
    person: PersonWithStats,
    onDismiss: () -> Unit,
    onSave: (memPages: Int, revPages: Int, notes: String) -> Unit
) {
    var memPages by remember { mutableStateOf(person.dailyMemTarget.coerceAtLeast(1).toString()) }
    var revPages by remember { mutableStateOf(person.dailyRevTarget.coerceAtLeast(1).toString()) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تسجيل إنجاز اليوم", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "للطالب / الشخص: ${person.name}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = memPages,
                        onValueChange = { memPages = it.filter(Char::isDigit).take(3) },
                        label = { Text("صفحات الحفظ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("log_mem_input")
                    )
                    OutlinedTextField(
                        value = revPages,
                        onValueChange = { revPages = it.filter(Char::isDigit).take(3) },
                        label = { Text("صفحات المراجعة") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("log_rev_input")
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات (اختياري)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        memPages.toIntOrNull() ?: 0,
                        revPages.toIntOrNull() ?: 0,
                        notes
                    )
                },
                modifier = Modifier.testTag("save_progress_button")
            ) {
                Text("تسجيل")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun ForgettingPointsDialog(
    person: PersonWithStats,
    onDismiss: () -> Unit,
    onAddPoint: (location: String, mistakeType: String) -> Unit,
    onToggleResolved: (id: Long, resolved: Boolean) -> Unit,
    onDeletePoint: (id: Long) -> Unit
) {
    var location by remember { mutableStateOf("") }
    var mistakeType by remember { mutableStateOf("نسيان") }
    val types = listOf("نسيان", "تردد", "متشابه")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("مواضع النسيان — ${person.name}", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("الموضع (مثال: سورة الملك - آية 12)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("forgetting_location_input")
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    types.forEach { t ->
                        FilterChip(
                            selected = mistakeType == t,
                            onClick = { mistakeType = t },
                            label = { Text(t) }
                        )
                    }
                }
                Button(
                    onClick = {
                        onAddPoint(location, mistakeType)
                        location = ""
                    },
                    enabled = location.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("إضافة موضع")
                }

                HorizontalDivider()

                if (person.forgettingPoints.isEmpty()) {
                    Text(
                        "لا توجد مواضع نسيان مسجلة حتى الآن.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(person.forgettingPoints, key = { it.id }) { point ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onToggleResolved(point.id, !point.resolved) }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { onToggleResolved(point.id, !point.resolved) }
                                    ) {
                                        Icon(
                                            imageVector = if (point.resolved) Icons.Outlined.CheckCircle
                                            else Icons.Outlined.RadioButtonUnchecked,
                                            contentDescription = "تبديل حالة الإتقان",
                                            tint = if (point.resolved) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.tertiary
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = point.locationText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            textDecoration = if (point.resolved) TextDecoration.LineThrough else TextDecoration.None
                                        )
                                        Text(
                                            text = if (point.resolved) "${point.mistakeType} • تمت معالجته" else point.mistakeType,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onDeletePoint(point.id) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = "حذف الموضع",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

@Composable
fun CertificateDialog(
    person: PersonWithStats,
    defaultTeacherName: String,
    onDismiss: () -> Unit,
    onExport: (
        studentName: String,
        teacherName: String,
        certType: CertificateType,
        achievedPortion: String,
        printInsteadOfShare: Boolean
    ) -> Unit
) {
    var studentName by remember(person) { mutableStateOf(person.name) }
    var teacherName by remember(defaultTeacherName) { mutableStateOf(defaultTeacherName) }
    var certType by remember { mutableStateOf(CertificateType.COMPLETION) }
    var portion by remember { mutableStateOf("جزء عمّ") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Outlined.WorkspacePremium,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Text("إصدار شهادة PDF", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
                ) {
                    Text(
                        "تولّد شهادة أفقية مزخرفة بإطار إسلامي، تتضمن اسم الطالب والمقدار المحفوظ ونسبة الإتقان (${person.masteryPercent}%) وتوقيع المعلم.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp),
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }

                OutlinedTextField(
                    value = studentName,
                    onValueChange = { studentName = it },
                    label = { Text("اسم الطالب (قابل للتعديل)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cert_student_name_input")
                )
                OutlinedTextField(
                    value = teacherName,
                    onValueChange = { teacherName = it },
                    label = { Text("اسم المعلم / المشرف") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cert_teacher_name_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("نوع الشهادة", style = MaterialTheme.typography.labelMedium)
                    CertificateType.entries.forEach { type ->
                        FilterChip(
                            selected = certType == type,
                            onClick = { certType = type },
                            label = { Text(type.labelAr, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                OutlinedTextField(
                    value = portion,
                    onValueChange = { portion = it },
                    label = { Text("المقدار المُنجز (سورة / جزء)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cert_portion_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onExport(studentName, teacherName, certType, portion, true)
                        },
                        enabled = studentName.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("print_certificate_button")
                    ) {
                        Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("طباعة")
                    }
                    Button(
                        onClick = {
                            onExport(studentName, teacherName, certType, portion, false)
                        },
                        enabled = studentName.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_certificate_button")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("مشاركة")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

@Composable
fun ConfirmDeletePersonDialog(
    person: PersonWithStats,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تأكيد الحذف", style = MaterialTheme.typography.titleLarge) },
        text = {
            Text("هل تريد حذف \"${person.name}\" وجميع سجلات المتابعة ومواضع النسيان المرتبطة به؟")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("حذف")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
