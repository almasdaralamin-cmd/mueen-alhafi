package com.example.ui.screens.adhkar

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AppSettings
import com.example.data.model.HisnBook
import com.example.data.model.NawawiBook
import com.example.data.model.PersonWithStats
import com.example.data.model.UserDhikrUi
import com.example.ui.viewmodel.MainViewModel

@Composable
fun AdhkarScreen(
    viewModel: MainViewModel,
    settings: AppSettings,
    hisnBook: HisnBook?,
    nawawiBook: NawawiBook?,
    persons: List<PersonWithStats>,
    userDhikrs: List<UserDhikrUi>,
    remainingCounts: Map<String, Int>,
    memorizedByPerson: Map<Long, Set<Int>>,
    modifier: Modifier = Modifier
) {
    var selectedSubTab by remember { mutableIntStateOf(0) }
    val titles = listOf("حصن المسلم", "الأربعون النووية", "المسبحة")

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Text(
            text = "الأذكار والأربعون النووية",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
        )

        PrimaryTabRow(
            selectedTabIndex = selectedSubTab,
            modifier = Modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.background
        ) {
            titles.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedSubTab == idx,
                    onClick = { selectedSubTab = idx },
                    text = { Text(title, maxLines = 1) },
                    modifier = Modifier.testTag("adhkar_subtab_$idx")
                )
            }
        }

        when (selectedSubTab) {
            0 -> HisnSection(
                hisnBook = hisnBook,
                remainingCounts = remainingCounts,
                onDecrement = { id, repeat -> viewModel.decrementDhikr(id, repeat) },
                onResetItem = { id, repeat -> viewModel.resetDhikr(id, repeat) },
                onResetCategory = { catId -> viewModel.resetHisnCategory(catId) }
            )
            1 -> NawawiSection(
                nawawiBook = nawawiBook,
                persons = persons,
                activePersonId = settings.activePersonId,
                memorizedByPerson = memorizedByPerson,
                onSelectPerson = { viewModel.setActivePersonForNawawi(it) },
                onToggleMemorized = { personId, number, memorized ->
                    viewModel.toggleNawawiMemorized(personId, number, memorized)
                }
            )
            2 -> TasbeehSection(
                settings = settings,
                userDhikrs = userDhikrs,
                onIncrement = { viewModel.incrementTasbeeh(it) },
                onResetSession = { viewModel.resetTasbeehSession() },
                onSelectPhrase = { id, target -> viewModel.selectTasbeehPhrase(id, target) },
                onSetTarget = { viewModel.setTasbeehTarget(it) },
                onSetHaptics = { viewModel.setTasbeehHaptics(it) },
                onAddUserDhikr = { text, book, ref, url, grade, gradedBy, confirmed ->
                    viewModel.addUserDhikr(text, book, ref, url, grade, gradedBy, confirmed)
                },
                onUpdateUserDhikr = { id, text, book, ref, url, grade, gradedBy, confirmed ->
                    viewModel.updateUserDhikr(id, text, book, ref, url, grade, gradedBy, confirmed)
                },
                onDeleteUserDhikr = { viewModel.deleteUserDhikr(it) }
            )
        }
    }
}
