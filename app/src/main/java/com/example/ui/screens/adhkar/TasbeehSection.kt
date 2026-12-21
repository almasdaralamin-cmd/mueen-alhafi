package com.example.ui.screens.adhkar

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
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppSettings
import com.example.data.model.TasbeehPhrase
import com.example.ui.components.SourceReferenceBanner
import com.example.ui.theme.AmiriFontFamily
import kotlinx.coroutines.delay

@Composable
fun TasbeehSection(
    settings: AppSettings,
    onIncrement: (phraseId: String) -> Unit,
    onResetSession: () -> Unit,
    onSelectPhrase: (phraseId: String, defaultTarget: Int) -> Unit,
    onSetTarget: (Int) -> Unit,
    onSetHaptics: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val phrases = TasbeehPhrase.defaultPhrases
    val selectedPhrase = phrases.firstOrNull { it.id == settings.tasbeehSelectedPhraseId } ?: phrases.first()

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Phrase picker chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(phrases, key = { it.id }) { phrase ->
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
                // Inner delicate gold ring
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

        Spacer(Modifier.height(16.dp))

        SourceReferenceBanner(
            sourceReference = selectedPhrase.sourceReference,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}
