package com.example.ui.screens.adhkar

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DhikrItem
import com.example.data.model.HisnBook
import com.example.ui.components.SourceReferenceBanner
import com.example.ui.theme.AmiriFontFamily

@Composable
fun HisnSection(
    hisnBook: HisnBook?,
    remainingCounts: Map<String, Int>,
    onDecrement: (String, Int) -> Unit,
    onResetItem: (String, Int) -> Unit,
    onResetCategory: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    if (hisnBook == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("جاري تحميل حصن المسلم...", style = MaterialTheme.typography.bodyLarge)
        }
        return
    }

    var selectedCategoryId by remember(hisnBook) {
        mutableStateOf(hisnBook.categories.firstOrNull()?.id ?: "")
    }
    val selectedCategory = hisnBook.categories.firstOrNull { it.id == selectedCategoryId }
        ?: hisnBook.categories.first()

    val completedCount = selectedCategory.items.count { (remainingCounts[it.id] ?: it.repeat) == 0 }
    val progress = if (selectedCategory.items.isNotEmpty()) {
        completedCount.toFloat() / selectedCategory.items.size
    } else 0f

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(hisnBook.categories, key = { it.id }) { cat ->
                FilterChip(
                    selected = cat.id == selectedCategory.id,
                    onClick = { selectedCategoryId = cat.id },
                    label = { Text(cat.title) },
                    modifier = Modifier.testTag("hisn_cat_${cat.id}")
                )
            }
        }

        // Category Header + Progress
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedCategory.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "المُنجز: $completedCount من ${selectedCategory.items.size} • ${hisnBook.bookTitle}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { onResetCategory(selectedCategory.id) }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إعادة")
                    }
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(selectedCategory.items, key = { it.id }) { dhikr ->
                val remaining = remainingCounts[dhikr.id] ?: dhikr.repeat
                DhikrInteractiveCard(
                    dhikr = dhikr,
                    remaining = remaining,
                    onTapCount = {
                        if (remaining > 0) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDecrement(dhikr.id, dhikr.repeat)
                        }
                    },
                    onReset = { onResetItem(dhikr.id, dhikr.repeat) }
                )
            }
        }
    }
}

@Composable
private fun DhikrInteractiveCard(
    dhikr: DhikrItem,
    remaining: Int,
    onTapCount: () -> Unit,
    onReset: () -> Unit
) {
    val isDone = remaining == 0
    val cardColor by animateColorAsState(
        targetValue = if (isDone) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.surface,
        label = "dhikr_card_color"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onTapCount)
            .testTag("dhikr_card_${dhikr.id}"),
        shape = RoundedCornerShape(18.dp),
        color = cardColor,
        border = BorderStroke(
            width = if (isDone) 1.2.dp else 1.dp,
            color = if (isDone) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = dhikr.text,
                fontFamily = AmiriFontFamily,
                fontSize = 20.sp,
                lineHeight = 34.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (dhikr.virtue.isNotBlank()) {
                Text(
                    text = dhikr.virtue,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Counter Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isDone) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isDone) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = "تم",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "اكتمل الذكر",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text(
                                text = "المتبقي: $remaining / ${dhikr.repeat}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                IconButton(onClick = onReset) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "إعادة عداد الذكر",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Mandatory documented source citation beneath every dhikr
            SourceReferenceBanner(sourceReference = dhikr.sourceReference)
        }
    }
}
