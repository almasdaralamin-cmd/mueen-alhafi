package com.example.ui.screens.adhkar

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.NawawiBook
import com.example.data.model.NawawiHadith
import com.example.data.model.PersonWithStats
import com.example.ui.components.SourceReferenceBanner
import com.example.ui.theme.AmiriFontFamily

@Composable
fun NawawiSection(
    nawawiBook: NawawiBook?,
    persons: List<PersonWithStats>,
    activePersonId: Long,
    memorizedByPerson: Map<Long, Set<Int>>,
    onSelectPerson: (Long) -> Unit,
    onToggleMemorized: (personId: Long, hadithNumber: Int, memorized: Boolean) -> Unit
) {
    if (nawawiBook == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("جاري تحميل الأربعين النووية...", style = MaterialTheme.typography.bodyLarge)
        }
        return
    }

    var searchQuery by remember { mutableStateOf("") }
    // Default personal profile ID 0L when no person added yet
    val effectivePersonId = when {
        persons.any { it.id == activePersonId } -> activePersonId
        persons.isNotEmpty() -> persons.first().id
        else -> 0L
    }
    val memorizedSet = memorizedByPerson[effectivePersonId].orEmpty()

    val filteredHadiths = remember(nawawiBook, searchQuery) {
        if (searchQuery.isBlank()) nawawiBook.hadiths
        else nawawiBook.hadiths.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.topic.contains(searchQuery, ignoreCase = true) ||
                it.text.contains(searchQuery, ignoreCase = true) ||
                it.number.toString() == searchQuery.trim()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Student switcher (links memorization progress to a tracked student!)
        if (persons.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(persons, key = { it.id }) { p ->
                    FilterChip(
                        selected = p.id == effectivePersonId,
                        onClick = { onSelectPerson(p.id) },
                        label = { Text("${p.name} (${memorizedByPerson[p.id]?.size ?: 0})") }
                    )
                }
            }
        }

        // Progress Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = nawawiBook.author,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${memorizedSet.size} / ${nawawiBook.hadiths.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = {
                        if (nawawiBook.hadiths.isNotEmpty()) memorizedSet.size.toFloat() / nawawiBook.hadiths.size
                        else 0f
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(50))
                )
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("ابحث في الأحاديث أو الموضوع أو الرقم...") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "بحث") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("nawawi_search_input")
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(filteredHadiths, key = { it.number }) { hadith ->
                val isMemorized = memorizedSet.contains(hadith.number)
                NawawiHadithCard(
                    hadith = hadith,
                    isMemorized = isMemorized,
                    onToggleMemorized = {
                        onToggleMemorized(effectivePersonId, hadith.number, !isMemorized)
                    }
                )
            }
        }
    }
}

@Composable
private fun NawawiHadithCard(
    hadith: NawawiHadith,
    isMemorized: Boolean,
    onToggleMemorized: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("nawawi_card_${hadith.number}"),
        shape = RoundedCornerShape(18.dp),
        color = if (isMemorized) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isMemorized) 1.2.dp else 1.dp,
            color = if (isMemorized) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = "${hadith.number}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = hadith.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${hadith.topic} • ${hadith.narrator}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            Text(
                text = hadith.text,
                fontFamily = AmiriFontFamily,
                fontSize = 19.sp,
                lineHeight = 33.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FilledTonalButton(
                    onClick = onToggleMemorized,
                    colors = if (isMemorized) {
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        ButtonDefaults.filledTonalButtonColors()
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("nawawi_toggle_${hadith.number}")
                ) {
                    Icon(
                        imageVector = if (isMemorized) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isMemorized) "تم الحفظ ✓" else "وضع علامة: تم الحفظ")
                }
            }

            // Mandatory documented source citation beneath every hadith
            SourceReferenceBanner(sourceReference = hadith.sourceReference)
        }
    }
}
