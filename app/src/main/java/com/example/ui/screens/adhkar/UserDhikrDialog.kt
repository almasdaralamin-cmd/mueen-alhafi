package com.example.ui.screens.adhkar

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.UserDhikrStatus
import com.example.data.model.UserDhikrUi
import com.example.data.model.UserDhikrVerification
import com.example.data.recitation.SafeExternalLinks

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserDhikrDialog(
    initial: UserDhikrUi? = null,
    onDismiss: () -> Unit,
    onSave: (
        text: String,
        bookName: String,
        hadithOrPage: String,
        reviewUrl: String,
        hadithGrade: String,
        gradedBy: String,
        userConfirmedReview: Boolean
    ) -> Unit
) {
    val context = LocalContext.current

    var text by remember(initial) { mutableStateOf(initial?.text.orEmpty()) }
    var bookName by remember(initial) { mutableStateOf(initial?.bookName.orEmpty()) }
    var hadithOrPage by remember(initial) { mutableStateOf(initial?.hadithOrPage.orEmpty()) }
    var reviewUrl by remember(initial) { mutableStateOf(initial?.reviewUrl.orEmpty()) }
    var hadithGrade by remember(initial) { mutableStateOf(initial?.hadithGrade.orEmpty()) }
    var gradedBy by remember(initial) { mutableStateOf(initial?.gradedBy.orEmpty()) }
    var userConfirmed by remember(initial) { mutableStateOf(initial?.userConfirmedReview ?: false) }

    val urlTrimmed = reviewUrl.trim()
    val urlInvalid = urlTrimmed.isNotEmpty() && !SafeExternalLinks.isAllowedDhikrReviewUrl(urlTrimmed)
    val previewStatus = UserDhikrVerification.evaluateStatus(
        text = text,
        bookName = bookName,
        hadithOrPage = hadithOrPage,
        reviewUrl = urlTrimmed,
        hadithGrade = hadithGrade,
        gradedBy = gradedBy,
        userConfirmedReview = userConfirmed
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initial == null) "إضافة ذكر للمسبحة" else "تعديل ومراجعة الذكر")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "الحالة الابتدائية \"قيد المراجعة\" ولا يدخل الذكر ورد الأذكار إلا إذا امتلأت الحقول كلها وكانت الدرجة (صحيح) أو (حسن) وأكدت مراجعة الرابط بنفسك. التطبيق لا يحكم على صحة الحديث.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("نص الذكر") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("user_dhikr_text_input")
                )

                OutlinedTextField(
                    value = bookName,
                    onValueChange = { bookName = it },
                    label = { Text("الكتاب") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("user_dhikr_book_input")
                )

                OutlinedTextField(
                    value = hadithOrPage,
                    onValueChange = { hadithOrPage = it },
                    label = { Text("رقم الحديث أو الصفحة") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("user_dhikr_ref_input")
                )

                OutlinedTextField(
                    value = reviewUrl,
                    onValueChange = { reviewUrl = it },
                    label = { Text("رابط المراجعة (https فقط)") },
                    placeholder = { Text("https://dorar.net/... أو shamela.ws أو sunnah.com") },
                    isError = urlInvalid,
                    supportingText = {
                        Text(
                            if (urlInvalid) {
                                "يُقبل فقط رابط https:// من النطاقات: dorar.net أو shamela.ws أو sunnah.com"
                            } else {
                                "المسموح: dorar.net، shamela.ws، sunnah.com (يُفتح في المتصفح الخارجي)"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("user_dhikr_url_input")
                )

                if (urlTrimmed.isNotEmpty() && !urlInvalid) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(urlTrimmed)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("user_dhikr_open_link_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = "فتح الرابط في المتصفح الخارجي",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("فتح الرابط للمراجعة في المتصفح الخارجي")
                    }
                }

                Text(
                    text = "درجة الحديث (بحسب المصدر):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("صحيح", "حسن", "ضعيف", "أخرى").forEach { grade ->
                        FilterChip(
                            selected = hadithGrade.trim() == grade,
                            onClick = { hadithGrade = grade },
                            label = { Text(grade) },
                            modifier = Modifier.testTag("user_dhikr_grade_$grade")
                        )
                    }
                }
                OutlinedTextField(
                    value = hadithGrade,
                    onValueChange = { hadithGrade = it },
                    label = { Text("درجة الحديث") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("user_dhikr_grade_input")
                )

                OutlinedTextField(
                    value = gradedBy,
                    onValueChange = { gradedBy = it },
                    label = { Text("اسم من حكم بها") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("user_dhikr_grader_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { userConfirmed = !userConfirmed }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = userConfirmed,
                        onCheckedChange = { userConfirmed = it },
                        modifier = Modifier.testTag("user_dhikr_confirm_checkbox")
                    )
                    Text(
                        text = "أؤكد أنني راجعت الرابط بنفسي",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (previewStatus == UserDhikrStatus.VERIFIED) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = if (previewStatus == UserDhikrStatus.VERIFIED) {
                            "الحالة المتوقعة: موثقة (بحسب ما أدخلته) — ستظهر مع عبارة: \"أضافه المستخدم، والتوثيق بحسب ما أدخله\"."
                        } else {
                            "الحالة المتوقعة: قيد المراجعة — ستُحفظ في قائمة منفصلة ولن تدخل ورد الأذكار."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        text,
                        bookName,
                        hadithOrPage,
                        urlTrimmed,
                        hadithGrade,
                        gradedBy,
                        userConfirmed
                    )
                },
                enabled = text.isNotBlank() && !urlInvalid,
                modifier = Modifier.testTag("user_dhikr_save_button")
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}
