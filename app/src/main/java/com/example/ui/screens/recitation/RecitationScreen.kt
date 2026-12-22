package com.example.ui.screens.recitation

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.AppSettings
import com.example.data.model.PersonWithStats
import com.example.data.model.RecitationPassage
import com.example.data.model.SurahMeta
import com.example.data.recitation.AndroidSpeechRecitationManager
import com.example.data.recitation.MockRecognizer
import com.example.domain.AutoJumpMatch
import com.example.domain.RecitationSessionState
import com.example.domain.RecitationWord
import com.example.ui.theme.AmiriFontFamily

private data class AyahGroup(
    val key: String,
    val ayahNumber: Int,
    val words: List<RecitationWord>
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecitationScreen(
    settings: AppSettings,
    persons: List<PersonWithStats>,
    surahList: List<SurahMeta>,
    activePassage: RecitationPassage?,
    isLoadingPassage: Boolean,
    pendingAutoJumpAyah: Int?,
    onConsumeAutoJumpAyah: () -> Unit,
    onSelectSurah: (Int) -> Unit,
    onAutoJumpVoice: suspend (String) -> AutoJumpMatch?,
    onReviewMistakes: (PersonWithStats) -> Unit,
    onSaveSessionToPerson: (PersonWithStats, RecitationSessionState) -> Unit,
    modifier: Modifier = Modifier,
    recitationViewModel: RecitationViewModel = viewModel()
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val recognizer = remember { MockRecognizer() }

    val session by recitationViewModel.sessionState.collectAsStateWithLifecycle()
    val fromAyah by recitationViewModel.fromAyah.collectAsStateWithLifecycle()
    val toAyah by recitationViewModel.toAyah.collectAsStateWithLifecycle()
    val isListening by recitationViewModel.isListening.collectAsStateWithLifecycle()
    val showFirstLetterHint by recitationViewModel.showFirstLetterHint.collectAsStateWithLifecycle()
    val showSimulatorControls by recitationViewModel.showSimulatorControls.collectAsStateWithLifecycle()
    val autoJumpMode by recitationViewModel.autoJumpMode.collectAsStateWithLifecycle()
    val sessionSaved by recitationViewModel.sessionSaved.collectAsStateWithLifecycle()

    var selectedPersonId by remember(persons, settings.activePersonId) {
        mutableStateOf(
            when {
                persons.any { it.id == settings.activePersonId } -> settings.activePersonId
                persons.isNotEmpty() -> persons.first().id
                else -> -1L
            }
        )
    }
    val selectedPerson = persons.firstOrNull { it.id == selectedPersonId }
    val latestSelectedPerson by rememberUpdatedState(selectedPerson)
    val latestSessionSaved by rememberUpdatedState(sessionSaved)
    val latestAutoJumpCallback by rememberUpdatedState(onAutoJumpVoice)

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showSurahPicker by remember { mutableStateOf(false) }
    var showPersonPicker by remember { mutableStateOf(false) }
    var showRangeDialog by remember { mutableStateOf(false) }
    var showTajweedDialog by remember { mutableStateOf(false) }
    var showSummaryDialog by remember { mutableStateOf(false) }
    var peekingAyahKey by remember { mutableStateOf<String?>(null) }
    var micNotice by remember { mutableStateOf<String?>(null) }

    // Bind passage (handles long surahs 1..20, Auto-Jump start ayah, and Review Mistakes mode)
    LaunchedEffect(activePassage, pendingAutoJumpAyah) {
        if (activePassage != null) {
            recitationViewModel.bindPassage(activePassage, pendingAutoJumpAyah)
            if (pendingAutoJumpAyah != null) {
                onConsumeAutoJumpAyah()
            }
        }
    }

    // Crisp haptic pulses on reveal, mistake, or completion
    LaunchedEffect(Unit) {
        recitationViewModel.hapticEvents.collect { event ->
            when (event) {
                RecitationHapticEvent.WORD_REVEALED ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                RecitationHapticEvent.MISTAKE_LOGGED ->
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                RecitationHapticEvent.SESSION_COMPLETE ->
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    val speechManager = remember(context) {
        AndroidSpeechRecitationManager(
            context = context,
            onPartialTranscript = { rawPartial ->
                recitationViewModel.onPartialTranscript(rawPartial, latestAutoJumpCallback)
            },
            onFinalTokens = { rawFinal, _ ->
                recitationViewModel.onFinalTranscript(rawFinal, latestAutoJumpCallback)
            },
            onListeningStateChanged = { listening ->
                recitationViewModel.setListening(listening)
            },
            onStatusMessage = { msg ->
                micNotice = msg
            }
        )
    }

    DisposableEffect(speechManager) {
        onDispose { speechManager.destroy() }
    }

    LaunchedEffect(session.isComplete) {
        if (session.isComplete && session.words.isNotEmpty() && !autoJumpMode) {
            if (isListening) speechManager.stopListening()
            val person = latestSelectedPerson
            if (person != null && !latestSessionSaved) {
                onSaveSessionToPerson(person, session)
                recitationViewModel.markSaved()
            }
            showSummaryDialog = true
        }
    }

    LaunchedEffect(activePassage?.surahNumber, fromAyah, toAyah) {
        if (isListening && !autoJumpMode) speechManager.stopListening()
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micNotice = null
            speechManager.startListening()
        } else {
            recitationViewModel.setListening(false)
            micNotice = "تم رفض إذن الميكروفون. يمكنك تفعيل وضع المحاكاة من القائمة."
        }
    }

    fun toggleMicrophone() {
        if (isListening) {
            speechManager.stopListening()
            return
        }
        if (activePassage == null) {
            recitationViewModel.enableAutoJumpMode()
        }
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            micNotice = null
            speechManager.startListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun finishAndSummarize() {
        if (isListening) speechManager.stopListening()
        val person = selectedPerson
        if (person != null && session.revealedIndices.isNotEmpty() && !sessionSaved) {
            onSaveSessionToPerson(person, session)
            recitationViewModel.markSaved()
        }
        showSummaryDialog = true
    }

    val ayahGroups = remember(session.words) {
        if (session.isReviewMistakesMode) {
            session.words
                .groupBy { it.labelPrefix + it.ayahNumber }
                .map { (k, list) -> AyahGroup(key = k, ayahNumber = list.first().ayahNumber, words = list) }
        } else {
            session.words
                .groupBy { it.ayahNumber }
                .map { (num, list) -> AyahGroup(key = "$num", ayahNumber = num, words = list) }
        }
    }

    val listState = rememberLazyListState()
    val currentAyahListIndex = remember(ayahGroups, session.currentAyahKey) {
        ayahGroups.indexOfFirst {
            if (session.isReviewMistakesMode) it.key == session.currentAyahKey
            else it.ayahNumber == session.currentAyahNumber
        }.coerceAtLeast(0)
    }

    LaunchedEffect(currentAyahListIndex, ayahGroups.size) {
        if (ayahGroups.isNotEmpty()) {
            listState.animateScrollToItem(currentAyahListIndex)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "mic_pulse")
    val micPulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 720),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mic_pulse_scale"
    )

    // Strictly 3 clean elements: (1) compact 1-line top bar, (2) wide LazyColumn, (3) simple bottom bar
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // 1. Compact single-line top bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier
                        .height(36.dp)
                        .clickable(enabled = persons.isNotEmpty()) { showPersonPicker = true }
                        .testTag("recitation_person_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Person,
                            contentDescription = "الطالب",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = selectedPerson?.name ?: "طالب",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Text(
                    text = when {
                        autoJumpMode -> "استمع لاكتشاف السورة..."
                        activePassage?.surahNumber == -1 -> activePassage.surahName
                        activePassage != null -> "سورة ${activePassage.surahName}"
                        else -> "اختر سورة"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (autoJumpMode) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showSurahPicker = true }
                        .padding(vertical = 8.dp)
                        .testTag("open_surah_picker_button")
                )

                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                    modifier = Modifier
                        .height(34.dp)
                        .clickable(enabled = activePassage != null && activePassage.surahNumber != -1) {
                            showRangeDialog = true
                        }
                        .testTag("edit_ayah_range_chip")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (activePassage?.surahNumber == -1) {
                                "${ayahGroups.size} آيات"
                            } else {
                                "$fromAyah - $toAyah"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1
                        )
                    }
                }

                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.testTag("recitation_overflow_button")
                    ) {
                        Icon(
                            Icons.Outlined.MoreVert,
                            contentDescription = "المزيد من الخيارات",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(if (autoJumpMode) "إلغاء الاكتشاف التلقائي" else "اكتشاف السورة بالصوت")
                            },
                            leadingIcon = {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
                            },
                            onClick = {
                                showOverflowMenu = false
                                if (autoJumpMode) {
                                    recitationViewModel.disableAutoJumpMode()
                                } else {
                                    recitationViewModel.enableAutoJumpMode()
                                    if (!isListening) toggleMicrophone()
                                }
                            }
                        )
                        if (selectedPerson != null && selectedPerson.unresolvedForgettingCount > 0) {
                            DropdownMenuItem(
                                text = { Text("مراجعة أخطائي (${selectedPerson.unresolvedForgettingCount})") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.History, contentDescription = null)
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    if (isListening) speechManager.stopListening()
                                    onReviewMistakes(selectedPerson)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(if (showFirstLetterHint) "إخفاء الحرف الأول" else "تلميح الحرف الأول")
                            },
                            leadingIcon = {
                                Icon(Icons.Outlined.Visibility, contentDescription = null)
                            },
                            onClick = {
                                recitationViewModel.toggleFirstLetterHint()
                                showOverflowMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(if (showSimulatorControls) "إخفاء وضع المحاكاة" else "وضع المحاكاة")
                            },
                            leadingIcon = {
                                Icon(Icons.Outlined.SkipNext, contentDescription = null)
                            },
                            onClick = {
                                recitationViewModel.toggleSimulatorControls()
                                showOverflowMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("تنبيه التجويد") },
                            leadingIcon = {
                                Icon(Icons.Outlined.WarningAmber, contentDescription = null)
                            },
                            onClick = {
                                showTajweedDialog = true
                                showOverflowMenu = false
                            }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("إعادة الضبط") },
                            leadingIcon = {
                                Icon(Icons.Outlined.Refresh, contentDescription = null)
                            },
                            onClick = {
                                if (isListening) speechManager.stopListening()
                                recitationViewModel.disableAutoJumpMode()
                                recitationViewModel.resetSession()
                                micNotice = null
                                showOverflowMenu = false
                            }
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // 2. Spacious hidden-words LazyColumn (~80% of screen) with press-and-hold temporary ayah peek
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                isLoadingPassage -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
                autoJumpMode -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "ابدأ التلاوة من أي آية للانتقال إليها تلقائياً",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                ayahGroups.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        OutlinedButton(onClick = { showSurahPicker = true }) {
                            Text("اختر سورة للبدء")
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("recitation_words_list"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        items(
                            items = ayahGroups,
                            key = { it.key }
                        ) { group ->
                            AyahWordsRow(
                                group = group,
                                session = session,
                                showFirstLetterHint = showFirstLetterHint,
                                isPeeking = peekingAyahKey == group.key,
                                onPeekChanged = { peeking ->
                                    if (peeking) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        peekingAyahKey = group.key
                                    } else if (peekingAyahKey == group.key) {
                                        peekingAyahKey = null
                                    }
                                }
                            )
                        }
                    }
                }
            }

            if (!micNotice.isNullOrBlank() && (
                    micNotice!!.contains("رفض") ||
                        micNotice!!.contains("غير متاحة") ||
                        micNotice!!.contains("إذن")
                    )
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = micNotice.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Optional compact simulator strip (hidden unless toggled via overflow menu)
        AnimatedVisibility(visible = showSimulatorControls) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = {
                            recognizer.simulateNextWord(session)?.let {
                                recitationViewModel.onSimulatedInput(it)
                            }
                        },
                        enabled = !session.isComplete,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("mock_next_word_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text("نطق كلمة", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            recognizer.simulateSkipOneWord(session)?.let {
                                recitationViewModel.onSimulatedInput(it)
                            }
                        },
                        enabled = !session.isComplete,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("mock_skip_word_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text("تخطي كلمة", maxLines = 1)
                    }
                }
            }
        }

        // 3. Simple bottom control bar: Hint | Circular Mic | Finish
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FilledTonalButton(
                    onClick = { recitationViewModel.onHintClicked() },
                    enabled = !session.isComplete && !autoJumpMode,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("recitation_hint_button")
                ) {
                    Icon(
                        Icons.Outlined.Lightbulb,
                        contentDescription = "تلميح",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("تلميح", style = MaterialTheme.typography.labelLarge)
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(74.dp)
                ) {
                    if (isListening) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f),
                            modifier = Modifier
                                .size(70.dp)
                                .scale(micPulseScale)
                        ) {}
                    }
                    Button(
                        onClick = { toggleMicrophone() },
                        enabled = !session.isComplete || isListening || autoJumpMode,
                        shape = CircleShape,
                        contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isListening) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary
                        ),
                        border = BorderStroke(
                            width = 2.dp,
                            color = if (isListening) MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                            else MaterialTheme.colorScheme.secondary
                        ),
                        modifier = Modifier
                            .size(64.dp)
                            .testTag("live_mic_button")
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                            contentDescription = if (isListening) "إيقاف الميكروفون" else "تشغيل الميكروفون",
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = { finishAndSummarize() },
                    enabled = session.words.isNotEmpty() && !autoJumpMode,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("save_recitation_result_button")
                ) {
                    Icon(
                        Icons.Outlined.CheckCircle,
                        contentDescription = "إنهاء",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "إنهاء",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    if (showTajweedDialog) {
        AlertDialog(
            onDismissRequest = { showTajweedDialog = false },
            icon = {
                Icon(
                    Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary
                )
            },
            title = { Text("تنبيه التجويد") },
            text = {
                Text(
                    "هذا المحرك يختبر قوة الحفظ وتذكّر الكلمات فقط، ولا يُغني عن التلقي والمشافهة لتصحيح أحكام التجويد ومخارج الحروف.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = { showTajweedDialog = false }) { Text("حسناً") }
            }
        )
    }

    if (showSummaryDialog) {
        RecitationSummaryDialog(
            session = session,
            studentName = selectedPerson?.name,
            wasSaved = sessionSaved,
            onDismiss = { showSummaryDialog = false },
            onReset = {
                showSummaryDialog = false
                recitationViewModel.resetSession()
            }
        )
    }

    if (showPersonPicker) {
        AlertDialog(
            onDismissRequest = { showPersonPicker = false },
            title = { Text("اختر الطالب") },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((persons.size * 54).coerceIn(100, 320).dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(persons, key = { it.id }) { p ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (p.id == selectedPersonId) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedPersonId = p.id
                                    showPersonPicker = false
                                }
                        ) {
                            Text(
                                text = p.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (p.id == selectedPersonId) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPersonPicker = false }) { Text("إغلاق") }
            }
        )
    }

    if (showRangeDialog && activePassage != null && activePassage.surahNumber != -1) {
        val minNum = activePassage.ayahs.first().number
        val maxNum = activePassage.ayahs.last().number
        var fromInput by remember(fromAyah) { mutableStateOf(fromAyah.toString()) }
        var toInput by remember(toAyah) { mutableStateOf(toAyah.toString()) }

        AlertDialog(
            onDismissRequest = { showRangeDialog = false },
            title = { Text("نطاق الآيات — سورة ${activePassage.surahName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "المتاح: من آية $minNum إلى آية $maxNum",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = fromInput,
                            onValueChange = { fromInput = it.filter(Char::isDigit) },
                            label = { Text("من آية") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = toInput,
                            onValueChange = { toInput = it.filter(Char::isDigit) },
                            label = { Text("إلى آية") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val f = fromInput.toIntOrNull() ?: minNum
                    val t = toInput.toIntOrNull() ?: maxNum
                    recitationViewModel.updateRange(f, t)
                    showRangeDialog = false
                }) { Text("تطبيق") }
            },
            dismissButton = {
                TextButton(onClick = { showRangeDialog = false }) { Text("إلغاء") }
            }
        )
    }

    if (showSurahPicker) {
        RecitationSurahPickerDialog(
            surahList = surahList,
            currentSurahNumber = activePassage?.surahNumber ?: 1,
            onDismiss = { showSurahPicker = false },
            onSelectSurah = { num ->
                showSurahPicker = false
                recitationViewModel.disableAutoJumpMode()
                onSelectSurah(num)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AyahWordsRow(
    group: AyahGroup,
    session: RecitationSessionState,
    showFirstLetterHint: Boolean,
    isPeeking: Boolean,
    onPeekChanged: (Boolean) -> Unit
) {
    // Press-and-hold gesture reveals the ayah temporarily after 250ms and hides it immediately on release/cancel
    val peekModifier = Modifier.pointerInput(group.key) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            val releasedEarly = withTimeoutOrNull(250L) {
                waitForUpOrCancellation()
                true
            } ?: false
            if (!releasedEarly) {
                onPeekChanged(true)
                try {
                    waitForUpOrCancellation()
                } finally {
                    onPeekChanged(false)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(peekModifier),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = if (isPeeking) MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)
            else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
            border = BorderStroke(
                width = if (isPeeking) 1.2.dp else 0.75.dp,
                color = MaterialTheme.colorScheme.secondary.copy(alpha = if (isPeeking) 0.9f else 0.5f)
            )
        ) {
            Text(
                text = "﴿${group.ayahNumber}﴾",
                fontFamily = AmiriFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            group.words.forEach { w ->
                val isRevealed = session.revealedIndices.contains(w.index)
                val showWord = isRevealed || isPeeking
                val isMissed = session.hintedIndices.contains(w.index) ||
                    session.skippedIndices.contains(w.index)
                val isCursor = !session.isComplete && session.cursorIndex == w.index

                val hiddenPlaceholder = when {
                    isCursor && showFirstLetterHint && w.normalizedText.isNotEmpty() ->
                        "${w.normalizedText.first()}•••"
                    else -> "••••"
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = when {
                        isPeeking && !isRevealed -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                        isMissed -> MaterialTheme.colorScheme.tertiaryContainer
                        isRevealed -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                        isCursor -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        else -> MaterialTheme.colorScheme.surface
                    },
                    border = when {
                        isCursor -> BorderStroke(1.8.dp, MaterialTheme.colorScheme.secondary)
                        isPeeking && !isRevealed -> BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f))
                        isRevealed -> BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                        else -> BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant)
                    }
                ) {
                    Text(
                        text = if (showWord) w.displayText else hiddenPlaceholder,
                        fontFamily = if (showWord || (isCursor && showFirstLetterHint)) AmiriFontFamily
                        else MaterialTheme.typography.bodyMedium.fontFamily,
                        fontSize = if (showWord) 21.sp else 16.sp,
                        color = when {
                            isPeeking && !isRevealed -> MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            isMissed -> MaterialTheme.colorScheme.onTertiaryContainer
                            isRevealed -> MaterialTheme.colorScheme.primary
                            isCursor -> MaterialTheme.colorScheme.onSecondaryContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RecitationSummaryDialog(
    session: RecitationSessionState,
    studentName: String?,
    wasSaved: Boolean,
    onDismiss: () -> Unit,
    onReset: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                if (session.isReviewMistakesMode) "ملخص ${session.surahName}"
                else "ملخص التسميع — سورة ${session.surahName}"
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("نسبة الدقة:", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${session.accuracyPercent}%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("الكلمات المكشوفة:", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${session.revealedIndices.size} / ${session.words.size}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("مواضع النسيان والتردد:", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${session.mistakes.size}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (session.mistakes.isEmpty()) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error
                    )
                }

                if (session.mistakes.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        session.mistakes.take(8).forEach { m ->
                            Text(
                                text = "• آية ${m.ayahNumber}: ${m.expectedWord} (${m.mistakeType})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (session.mistakes.size > 8) {
                            Text(
                                text = "… و${session.mistakes.size - 8} موضع آخر",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (wasSaved && !studentName.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "تم حفظ النتيجة في ملف $studentName.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("تم") }
        },
        dismissButton = {
            TextButton(onClick = onReset) { Text("إعادة التسميع") }
        }
    )
}

@Composable
private fun RecitationSurahPickerDialog(
    surahList: List<SurahMeta>,
    currentSurahNumber: Int,
    onDismiss: () -> Unit,
    onSelectSurah: (Int) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(surahList, query) {
        val q = query.trim()
        if (q.isEmpty()) surahList
        else surahList.filter { it.name.contains(q) || it.number.toString() == q }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("اختر السورة (1 - 114)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("ابحث باسم السورة أو رقمها...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filtered, key = { it.number }) { meta ->
                        val isSelected = meta.number == currentSurahNumber
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectSurah(meta.number) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${meta.number}. سورة ${meta.name}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${meta.ayahCount} آية",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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
