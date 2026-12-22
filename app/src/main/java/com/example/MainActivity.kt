package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.MainTab
import com.example.ui.screens.adhkar.AdhkarScreen
import com.example.ui.screens.library.LibraryScreen
import com.example.ui.screens.maps.MapsAndMutashabihatScreen
import com.example.ui.screens.recitation.RecitationScreen
import com.example.ui.screens.tracking.TrackingScreen
import com.example.ui.theme.MueenAlHafizTheme
import com.example.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MueenAlHafizTheme {
                MueenAppRoot()
            }
        }
    }
}

private data class NavTabVisual(
    val tab: MainTab,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val navItems = listOf(
    NavTabVisual(MainTab.TRACKING, Icons.Filled.Groups, Icons.Outlined.Groups),
    NavTabVisual(MainTab.RECITATION, Icons.Filled.Mic, Icons.Outlined.Mic),
    NavTabVisual(MainTab.MAPS, Icons.Filled.AccountTree, Icons.Outlined.AccountTree),
    NavTabVisual(MainTab.ADHKAR, Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook),
    NavTabVisual(MainTab.LIBRARY, Icons.Filled.LocalLibrary, Icons.Outlined.LocalLibrary)
)

@Composable
private fun MueenAppRoot(viewModel: MainViewModel = viewModel()) {
    var currentTab by rememberSaveable { mutableStateOf(MainTab.TRACKING) }
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val persons by viewModel.persons.collectAsStateWithLifecycle()
    val hisnBook by viewModel.hisnBook.collectAsStateWithLifecycle()
    val nawawiBook by viewModel.nawawiBook.collectAsStateWithLifecycle()
    val mindMapBook by viewModel.mindMapBook.collectAsStateWithLifecycle()
    val mutashabihatBook by viewModel.mutashabihatBook.collectAsStateWithLifecycle()
    val tafsirBook by viewModel.tafsirBook.collectAsStateWithLifecycle()
    val surahList by viewModel.surahList.collectAsStateWithLifecycle()
    val activeRecitationPassage by viewModel.activeRecitationPassage.collectAsStateWithLifecycle()
    val isLoadingRecitationPassage by viewModel.isLoadingRecitationPassage.collectAsStateWithLifecycle()
    val pendingAutoJumpAyah by viewModel.pendingAutoJumpAyah.collectAsStateWithLifecycle()
    val activeSurahOverview by viewModel.activeSurahOverview.collectAsStateWithLifecycle()
    val officialPhrases by viewModel.officialPhrases.collectAsStateWithLifecycle()
    val isLoadingPhrases by viewModel.isLoadingPhrases.collectAsStateWithLifecycle()
    val selectedTafsirSource by viewModel.selectedTafsirSource.collectAsStateWithLifecycle()
    val selectedTafsirSurah by viewModel.selectedTafsirSurah.collectAsStateWithLifecycle()
    val tafsirEntries by viewModel.tafsirEntries.collectAsStateWithLifecycle()
    val isLoadingTafsir by viewModel.isLoadingTafsir.collectAsStateWithLifecycle()
    val favoriteBooks by viewModel.favoriteBooks.collectAsStateWithLifecycle()
    val userDhikrs by viewModel.userDhikrs.collectAsStateWithLifecycle()
    val remainingCounts by viewModel.dhikrRemainingCounts.collectAsStateWithLifecycle()
    val memorizedByPerson by viewModel.memorizedHadithsByPerson.collectAsStateWithLifecycle()
    val isGeneratingPdf by viewModel.isGeneratingPdf.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (currentTab != MainTab.TRACKING) {
        BackHandler { currentTab = MainTab.TRACKING }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        navItems.forEach { item ->
                            val selected = currentTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = item.tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.tab.labelRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_${item.tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        navItems.forEach { item ->
                            val selected = currentTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = item.tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.tab.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag("rail_${item.tab.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentTab) {
                        MainTab.TRACKING -> TrackingScreen(
                            viewModel = viewModel,
                            settings = settings,
                            persons = persons,
                            isGeneratingPdf = isGeneratingPdf,
                            onReviewMistakes = { person ->
                                viewModel.loadWeakAyahsForPerson(person) {
                                    currentTab = MainTab.RECITATION
                                }
                            }
                        )
                        MainTab.RECITATION -> RecitationScreen(
                            settings = settings,
                            persons = persons,
                            surahList = surahList,
                            activePassage = activeRecitationPassage,
                            isLoadingPassage = isLoadingRecitationPassage,
                            pendingAutoJumpAyah = pendingAutoJumpAyah,
                            onConsumeAutoJumpAyah = { viewModel.clearPendingAutoJumpAyah() },
                            onSelectSurah = { viewModel.loadRecitationSurah(it) },
                            onAutoJumpVoice = { spoken -> viewModel.detectAndJumpByVoice(spoken) },
                            onReviewMistakes = { person -> viewModel.loadWeakAyahsForPerson(person) },
                            onSaveSessionToPerson = { person, session ->
                                viewModel.saveRecitationToPerson(person, session)
                            }
                        )
                        MainTab.MAPS -> MapsAndMutashabihatScreen(
                            surahList = surahList,
                            surahOverviews = activeSurahOverview,
                            onRequestSurahOverview = { viewModel.loadSurahOverview(it) },
                            officialPhrases = officialPhrases,
                            isLoadingPhrases = isLoadingPhrases
                        )
                        MainTab.ADHKAR -> AdhkarScreen(
                            viewModel = viewModel,
                            settings = settings,
                            hisnBook = hisnBook,
                            nawawiBook = nawawiBook,
                            persons = persons,
                            userDhikrs = userDhikrs,
                            remainingCounts = remainingCounts,
                            memorizedByPerson = memorizedByPerson
                        )
                        MainTab.LIBRARY -> LibraryScreen(
                            surahList = surahList,
                            selectedSource = selectedTafsirSource,
                            selectedSurahNumber = selectedTafsirSurah,
                            tafsirEntries = tafsirEntries,
                            isLoadingTafsir = isLoadingTafsir,
                            onSelectSource = { viewModel.selectTafsirSource(it) },
                            onSelectSurah = { viewModel.loadTafsirForSurah(it) },
                            onSearchTafsir = { viewModel.searchOfficialTafsir(it) },
                            favoriteBooks = favoriteBooks,
                            onAddFavoriteBook = { title, author, url ->
                                viewModel.addFavoriteBook(title, author, url)
                            },
                            onDeleteFavoriteBook = { viewModel.deleteFavoriteBook(it) }
                        )
                    }
                }
            }
        }
    }
}
