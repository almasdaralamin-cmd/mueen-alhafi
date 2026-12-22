package com.example.ui.screens.adhkar

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppSettings
import com.example.data.model.TasbeehPhrase
import com.example.data.model.UserDhikrStatus
import com.example.data.model.UserDhikrUi
import com.example.data.recitation.SafeExternalLinks
import com.example.ui.components.SourceReferenceBanner
import com.example.ui.theme.AmiriFontFamily
import kotlinx.coroutines.delay

@Composable
fun TasbeehSection(
    settings: AppSettings,
    userDhikrs: List<UserDhikrUi>,
    onIncrement: (phraseId: String) -> Unit,
    onResetSession: () -> Unit,
    onSelectPhrase: (phraseId: String, defaultTarget: Int) -> Unit,
    onSetTarget: (Int) -> Unit,
    onSetHaptics: (Boolean) -> Unit,
    onAddUserDhikr: (
        text: String,
        bookName: String,
        hadithOrPage: String,
        reviewUrl: String,
        hadithGrade: String,
        gradedBy: String,
        userConfirmedReview: Boolean
    ) -> Unit,
    onUpdateUserDhikr: (
        id: Long,
        text: String,
        bookName: String,
        hadithOrPage: String,
        reviewUrl: String,
        hadithGrade: String,
        gradedBy: String,
        userConfirmedReview: Boolean
    ) -> Unit,
    onDeleteUserDhikr: (Long) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var showAddDialog by remember { mutableStateOf(false) }
    var editingDhikr by remember { mutableStateOf<UserDhikrUi?>(null) }

    val verifiedUserDhikrs = remember(userDhikrs) {
        userDhikrs.filter { it.status == UserDhikrStatus.VERIFIED }
    }
    val pendingUserDhikrs = remember(userDhikrs) {
        userDhikrs.filter { it.status == UserDhikrStatus.PENDING_REVIEW }
    }

    // Only VERIFIED user-added dhikrs enter the Tasbeeh wird alongside default phrases
    val userPhrases = remember(verifiedUserDhikrs) {
        verifiedUserDhikrs.map { d ->
            TasbeehPhrase(
                id = "user_${d.id}",
                text = d.text,
                defaultTarget = 33,
                sourceReference = "${d.bookName} — ${d.hadithOrPage} | الدرجة: ${d.hadithGrade} (${d.gradedBy})"
            )
        }
    }
    val allWirdPhrases = remember(userPhrases) {
        TasbeehPhrase.defaultPhrases + userPhrases
    }
    val selectedPhrase = allWirdPhrases.firstOrNull { it.id == settings.tasbeehSelectedPhraseId }
        ?: allWirdPhrases.first()
    val activeUserDhikr = remember(selectedPhrase, verifiedUserDhikrs) {
        if (selectedPhrase.id.startsWith("user_")) {
            val id = selectedPhrase.id.removePrefix("user_").toLongOrNull()
            verifiedUserDhikrs.firstOrNull { it.id == id }
        } else null
    }

    var pulseTrigger by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pulseTrigger) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "tasbeeh_pulse"
    )
    LaunchedEffect(pulseTrigger) {
        if (pulseTrigger) {
            delay(85L)
            pulseTrigger = false
        }
    }

    val target = settings.tasbeehTargetCount.coerceAtLeast(1)
    val sessionCount = settings.tasbeehCurrentSessionCount
    val progress by animateFloatAsState(
        targetValue = ((sessionCount % target).toFloat() / target).let {
            if (sessionCount > 0 && sessionCount % target == 0) 1f else it
        },
        label = "tasbeeh_ring_progress"
    )

    val ringColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.primaryContainer
    val goldAccent = MaterialTheme.colorScheme.secondary

    fun openSafeUrl(rawUrl: String) {
        if (!SafeExternalLinks.isAllowedDhikrReviewUrl(rawUrl)) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Add Dhikr button row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ورد الأذكار (${allWirdPhrases.size})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilledTonalButton(
                onClick = { showAddDialog = true },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("add_dhikr_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("إضافة ذكر")
            }
        }

        // Phrase picker chips (default + VERIFIED user-added only)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(allWirdPhrases, key = { it.id }) { phrase ->
                FilterChip(
                    selected = phrase.id == selectedPhrase.id,
                    onClick = { onSelectPhrase(phrase.id, phrase.defaultTarget) },
                    label = { Text(phrase.text, maxLines = 1) }
                )
            }
        }

        // Daily & Lifetime persisted totals
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${settings.tasbeehDailyCount}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "إجمالي اليوم",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${settings.tasbeehLifetimeCount}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "الإجمالي التراكمي",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Active phrase display
        Text(
            text = selectedPhrase.text,
            fontFamily = AmiriFontFamily,
            fontSize = 26.sp,
            lineHeight = 38.sp,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        )

        // Required verbatim attribution beneath user-added verified dhikr
        if (activeUserDhikr != null) {
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .testTag("user_dhikr_attribution_note")
            ) {
                Text(
                    text = activeUserDhikr.displayNote,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        // Large Interactive Counter Ring
        Box(
            modifier = Modifier
                .size(236.dp)
                .scale(scale)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    pulseTrigger = true
                    if (settings.tasbeehHapticsEnabled) {
                        val isCycleDone = (sessionCount + 1) % target == 0
                        haptic.performHapticFeedback(
                            if (isCycleDone) HapticFeedbackType.LongPress
                            else HapticFeedbackType.TextHandleMove
                        )
                    }
                    onIncrement(selectedPhrase.id)
                }
                .testTag("tasbeeh_tap_circle"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 14.dp.toPx()
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = strokeWidth)
                )
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                drawCircle(
                    color = goldAccent.copy(alpha = 0.35f),
                    radius = size.minDimension / 2f - strokeWidth * 1.45f,
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.size(182.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "$sessionCount",
                        fontSize = 54.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "الهدف: $target",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "اضغط للتسبيح",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Target selector
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(33, 34, 99, 100).forEach { goal ->
                FilterChip(
                    selected = settings.tasbeehTargetCount == goal,
                    onClick = { onSetTarget(goal) },
                    label = { Text("$goal") }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Reset + Haptics toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onResetSession,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("tasbeeh_reset_button")
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("تصفير الجلسة")
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Outlined.Vibration,
                    contentDescription = "الاهتزاز",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text("اهتزاز", style = MaterialTheme.typography.labelMedium)
                Switch(
                    checked = settings.tasbeehHapticsEnabled,
                    onCheckedChange = onSetHaptics
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        SourceReferenceBanner(
            sourceReference = selectedPhrase.sourceReference,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        // Separate list of VERIFIED user-added dhikrs (manage/edit/open link)
        if (verifiedUserDhikrs.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "أذكار مضافة وموثّقة (${verifiedUserDhikrs.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                verifiedUserDhikrs.forEach { item ->
                    UserDhikrCard(
                        item = item,
                        onOpenLink = { openSafeUrl(item.reviewUrl) },
                        onEdit = { editingDhikr = item },
                        onDelete = { onDeleteUserDhikr(item.id) }
                    )
                }
            }
        }

        // Separate list of PENDING_REVIEW user-added dhikrs (NOT included in wird!)
        if (pendingUserDhikrs.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("pending_user_dhikrs_section"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Outlined.HourglassTop,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "قائمة منفصلة: قيد المراجعة (${pendingUserDhikrs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                Text(
                    text = "هذه الأذكار لا تدخل ورد الأذكار ولا المسبحة حتى تكتمل بياناتها وتُراجع من المستخدم.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                pendingUserDhikrs.forEach { item ->
                    UserDhikrCard(
                        item = item,
                        onOpenLink = { openSafeUrl(item.reviewUrl) },
                        onEdit = { editingDhikr = item },
                        onDelete = { onDeleteUserDhikr(item.id) }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        UserDhikrDialog(
            initial = null,
            onDismiss = { showAddDialog = false },
            onSave = { text, book, ref, url, grade, gradedBy, confirmed ->
                onAddUserDhikr(text, book, ref, url, grade, gradedBy, confirmed)
                showAddDialog = false
            }
        )
    }

    editingDhikr?.let { targetDhikr ->
        UserDhikrDialog(
            initial = targetDhikr,
            onDismiss = { editingDhikr = null },
            onSave = { text, book, ref, url, grade, gradedBy, confirmed ->
                onUpdateUserDhikr(targetDhikr.id, text, book, ref, url, grade, gradedBy, confirmed)
                editingDhikr = null
            }
        )
    }
}

@Composable
private fun UserDhikrCard(
    item: UserDhikrUi,
    onOpenLink: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isVerified = item.status == UserDhikrStatus.VERIFIED
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("user_dhikr_card_${item.id}"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isVerified) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isVerified) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        text = item.status.labelAr,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isVerified) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                    )
                }
                Row {
                    if (SafeExternalLinks.isAllowedDhikrReviewUrl(item.reviewUrl)) {
                        IconButton(onClick = onOpenLink) {
                            Icon(
                                Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = "فتح الرابط في المتصفح",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(onClick = onEdit) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = "تعديل الذكر",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = "حذف الذكر",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Text(
                text = item.text,
                fontFamily = AmiriFontFamily,
                fontSize = 18.sp,
                lineHeight = 28.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = "الكتاب: ${item.bookName.ifBlank { "غير محدد" }} • الرقم/الصفحة: ${item.hadithOrPage.ifBlank { "غير محدد" }} • الدرجة: ${item.hadithGrade.ifBlank { "غير محددة" }} • الحكم: ${item.gradedBy.ifBlank { "غير محدد" }}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isVerified) {
                Text(
                    text = item.displayNote,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}
