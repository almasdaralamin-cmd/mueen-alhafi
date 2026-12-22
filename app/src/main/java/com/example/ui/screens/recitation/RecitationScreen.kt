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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.model.AppSettings
import com.example.data.model.PersonWithStats
import com.example.data.model.RecitationPassage
import com.example.data.model.SurahMeta
import com.example.data.recitation.AndroidSpeechRecitationManager
import com.example.data.recitation.MockRecognizer
import com.example.domain.ArabicFuzzyMatcher
import com.example.domain.RecitationSessionState
import com.example.ui.components.SourceReferenceBanner
import com.example.ui.theme.AmiriFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecitationScreen(
    settings: AppSettings,
    persons: List<PersonWithStats>,
    surahList: List<SurahMeta>,
    activePassage: RecitationPassage?,
    isLoadingPassage: Boolean,
    onSelectSurah: (Int) -> Unit,
    onSaveSessionToPerson: (PersonWithStats, RecitationSessionState) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val recognizer = remember { MockRecognizer() }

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

    val selectedPassage = activePassage
    var showSurahPicker by remember { mutableStateOf(false) }

    var fromAyah by remember(selectedPassage?.surahNumber) {
        mutableIntStateOf(selectedPassage?.ayahs?.firstOrNull()?.number ?: 1)
    }
    var toAyah by remember(selectedPassage?.surahNumber) {
        mutableIntStateOf(selectedPassage?.ayahs?.lastOrNull()?.number ?: 1)
    }

    var session by remember(selectedPassage, fromAyah, toAyah) {
        mutableStateOf(
            if (selectedPassage != null && selectedPassage.ayahs.isNotEmpty()) {
                ArabicFuzzyMatcher.createSession(
                    surahName = selectedPassage.surahName,
                    ayahs = selectedPassage.ayahs,
                    fromAyah = fromAyah,
                    toAyah = toAyah
                )
            } else {
                ArabicFuzzyMatcher.createSession("", emptyList(), 1, 1)
            }
        )
    }
    val latestSession by rememberUpdatedState(session)

    var isListening by remember { mutableStateOf(false) }
    var liveTranscript by remember { mutableStateOf("") }
    var speechStatus by remember { mutableStateOf("اضغط على زر الميكروفون للتسميع المباشر بمحرك الجهاز (ar-SA).") }
    var sessionSaved by remember(selectedPassage, fromAyah, toAyah) { mutableStateOf(false) }
    val latestSessionSaved by rememberUpdatedState(sessionSaved)

    var spokenInput by remember { mutableStateOf("") }
    var showSimulatorPanel by remember { mutableStateOf(false) }

    var utteranceStartCursor by remember(selectedPassage, fromAyah, toAyah) { mutableIntStateOf(0) }
    val latestUtteranceStartCursor by rememberUpdatedState(utteranceStartCursor)

    // Built-in Android SpeechRecognizer controller (ar-SA, continuous, partial + final)
    val speechManager = remember(context) {
        AndroidSpeechRecitationManager(
            context = context,
            onPartialTranscript = { rawPartial ->
                liveTranscript = rawPartial
                if (!latestSession.isComplete) {
                    val updated = ArabicFuzzyMatcher.processPartialResult(
                        state = latestSession,
                        partialTranscript = rawPartial,
                        similarityThreshold = 0.72,
                        windowSize = 3,
                        stabilityThreshold = 2
                    )
                    session = updated
                }
            },
            onFinalTokens = { rawFinal, _ ->
                liveTranscript = rawFinal
                if (!latestSession.isComplete) {
                    val updated = ArabicFuzzyMatcher.processFinalFallback(
                        state = latestSession,
                        finalTranscript = rawFinal,
                        utteranceStartCursor = latestUtteranceStartCursor
                    )
                    session = updated
                    utteranceStartCursor = updated.cursorIndex
                } else {
                    utteranceStartCursor = latestSession.cursorIndex
                }
            },
            onListeningStateChanged = { listening ->
                isListening = listening
                if (listening) {
                    utteranceStartCursor = latestSession.cursorIndex
                }
            },
            onStatusMessage = { msg ->
                speechStatus = msg
            }
        )
    }

    // Cleanly release microphone when leaving the Recitation screen
    DisposableEffect(speechManager) {
        onDispose { speechManager.destroy() }
    }

    // Auto-stop mic & auto-save mistakes to the selected person when passage completes!
    LaunchedEffect(session.isComplete) {
        if (session.isComplete && session.words.isNotEmpty()) {
            if (isListening) {
                speechManager.stopListening()
            }
            speechStatus = "أتممت المقطع بنجاح! الدقة: ${session.accuracyPercent}%"
            val person = latestSelectedPerson
            if (person != null && !latestSessionSaved) {
                onSaveSessionToPerson(person, session)
                sessionSaved = true
            }
        }
    }

    // Stop listening when switching passage/range
    LaunchedEffect(selectedPassage, fromAyah, toAyah) {
        if (isListening) speechManager.stopListening()
        liveTranscript = ""
    }

    // Runtime RECORD_AUDIO permission launcher
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            speechManager.startListening()
        } else {
            isListening = false
            speechStatus = "تم رفض إذن الميكروفون — يمكنك منحه من إعدادات التطبيق أو استخدام وضع المحاكاة أدناه."
        }
    }

    fun toggleMicrophone() {
        if (isListening) {
            speechManager.stopListening()
            speechStatus = "تم إيقاف الميكروفون مؤقتاً."
            return
        }
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            speechManager.startListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(selectedPassage) {
        if (selectedPassage != null) {
            fromAyah = selectedPassage.ayahs.first().number
            toAyah = selectedPassage.ayahs.last().number
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "mic_pulse")
    val micPulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mic_pulse_scale"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "التسميع واختبار الحفظ",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary
            )

            // MANDATORY Scholarly Disclaimer Banner
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recitation_disclaimer_banner"),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Outlined.WarningAmber,
                        contentDescription = "تنبيه علمي",
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    Text(
                        text = "تنبيه: هذا المحرك يختبر قوة الحفظ وتذكر الكلمات فقط، ولا يُغني عن التلقي والمشافهة لتصحيح أحكام التجويد ومخارج الحروف",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }

            // Verified Local Database Reference Notice (All 114 Surahs)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recitation_scope_notice"),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.Security,
                        contentDescription = "توثيق محلي",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "المرجع النصي المخفي: digital-khatt-v2.db (جميع السور الـ 114 — دون عرض صفحات المصحف). يعمل التسميع بمحرك الجهاز (SpeechRecognizer) فقط دون أي مفاتيح أو خوادم خارجية.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            // Person Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "الطالب / الشخص المرتبط بالتسميع:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (persons.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ) {
                        Text(
                            text = "أضف شخصاً في تبويب \"المتابعة\" لحفظ أخطاء التسميع ومواضع النسيان في ملفه تلقائياً.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(persons, key = { it.id }) { p ->
                            FilterChip(
                                selected = p.id == selectedPersonId,
                                onClick = { selectedPersonId = p.id },
                                label = { Text(p.name) }
                            )
                        }
                    }
                }
            }

            // Passage & Ayah Range Selector (All 114 Surahs from digital-khatt-v2.db)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "اختر السورة (1 - 114) والمقطع:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(
                        onClick = { showSurahPicker = true },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("open_surah_picker_button")
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (selectedPassage != null) "${selectedPassage.surahNumber}. سورة ${selectedPassage.surahName}"
                            else "اختيار سورة"
                        )
                    }
                }
                val quickSurahs = remember(surahList) {
                    surahList.filter { it.number in listOf(1, 2, 18, 36, 55, 67, 103, 108, 109, 110, 112, 113, 114) }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(quickSurahs, key = { it.number }) { meta ->
                        FilterChip(
                            selected = meta.number == selectedPassage?.surahNumber,
                            onClick = { onSelectSurah(meta.number) },
                            label = { Text("${meta.number}. ${meta.name}") },
                            modifier = Modifier.testTag("recite_surah_${meta.number}")
                        )
                    }
                }
            }

            if (isLoadingPassage) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("جاري قراءة السورة من digital-khatt-v2.db...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            if (selectedPassage != null && selectedPassage.ayahs.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("من آية:", style = MaterialTheme.typography.labelSmall)
                        FilterChip(
                            selected = true,
                            onClick = {
                                fromAyah = if (fromAyah < toAyah) fromAyah + 1 else selectedPassage.ayahs.first().number
                            },
                            label = { Text("$fromAyah") }
                        )
                        Text("إلى آية:", style = MaterialTheme.typography.labelSmall)
                        FilterChip(
                            selected = true,
                            onClick = {
                                val max = selectedPassage.ayahs.last().number
                                toAyah = if (toAyah > fromAyah) toAyah - 1 else max
                            },
                            label = { Text("$toAyah") }
                        )
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = {
                            if (isListening) speechManager.stopListening()
                            liveTranscript = ""
                            session = ArabicFuzzyMatcher.createSession(
                                selectedPassage.surahName,
                                selectedPassage.ayahs,
                                fromAyah,
                                toAyah
                            )
                            sessionSaved = false
                            utteranceStartCursor = 0
                            speechStatus = "تمت إعادة تعيين المقطع — اضغط الميكروفون للبدء."
                        }) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إعادة")
                        }
                    }
                }

                // PRIMARY Live Microphone Card (Android built-in SpeechRecognizer ar-SA)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = if (isListening) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = if (isListening) 1.5.dp else 1.dp,
                        color = if (isListening) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isListening) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                        modifier = Modifier
                                            .size(64.dp)
                                            .scale(micPulseScale)
                                    ) {}
                                }
                                Button(
                                    onClick = { toggleMicrophone() },
                                    enabled = !session.isComplete || isListening,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(0.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isListening) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier
                                        .size(56.dp)
                                        .testTag("live_mic_button")
                                ) {
                                    Icon(
                                        imageVector = if (isListening) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                                        contentDescription = if (isListening) "إيقاف الميكروفون" else "تشغيل الميكروفون",
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isListening) {
                                        Icon(
                                            Icons.Outlined.GraphicEq,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Text(
                                        text = if (isListening) "جاري التسميع المباشر (ar-SA)"
                                        else "ابدأ التسميع بالميكروفون",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = speechStatus,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (liveTranscript.isNotBlank()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                            ) {
                                Text(
                                    text = "المسموع: $liveTranscript",
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 16.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { toggleMicrophone() },
                                enabled = !session.isComplete || isListening,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isListening) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("toggle_mic_label_button")
                            ) {
                                Icon(
                                    if (isListening) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (isListening) "إيقاف الميكروفون" else "تشغيل الميكروفون")
                            }

                            FilledTonalButton(
                                onClick = { session = ArabicFuzzyMatcher.applyHint(session) },
                                enabled = !session.isComplete,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("recitation_hint_button")
                            ) {
                                Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("تلميح")
                            }
                        }
                    }
                }

                // Live Accuracy & Progress
                val progress = if (session.words.isNotEmpty()) {
                    session.cursorIndex.toFloat() / session.words.size
                } else 0f
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "التقدم: ${session.cursorIndex} / ${session.words.size} كلمة",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "الدقة: ${session.accuracyPercent}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(50))
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "نسبة الكلمات التي كُشفت في وقتها (نتائج جزئية ثابتة):",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.testTag("on_time_reveal_badge")
                            ) {
                                Text(
                                    text = "${session.onTimeRevealPercent}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (session.lastFeedback.isNotBlank()) {
                            Text(
                                text = session.lastFeedback,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Progressive Reveal Words Board (Hidden words with Ayah numbers only!)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val groupedByAyah = session.words.groupBy { it.ayahNumber }
                        groupedByAyah.forEach { (ayahNum, words) ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = "آية ﴿$ayahNum﴾",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    words.forEach { w ->
                                        val isRevealed = session.revealedIndices.contains(w.index)
                                        val isMissed = session.hintedIndices.contains(w.index) ||
                                            session.skippedIndices.contains(w.index)
                                        val isCursor = !session.isComplete && session.cursorIndex == w.index

                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = when {
                                                isMissed -> MaterialTheme.colorScheme.tertiaryContainer
                                                isRevealed -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                                isCursor -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                                                else -> MaterialTheme.colorScheme.surfaceVariant
                                            },
                                            border = if (isCursor) BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary) else null
                                        ) {
                                            Text(
                                                text = if (isRevealed) w.displayText else "••••",
                                                fontFamily = if (isRevealed) AmiriFontFamily else MaterialTheme.typography.bodyMedium.fontFamily,
                                                fontSize = if (isRevealed) 18.sp else 14.sp,
                                                color = when {
                                                    isMissed -> MaterialTheme.colorScheme.onTertiaryContainer
                                                    isRevealed -> MaterialTheme.colorScheme.primary
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SourceReferenceBanner(sourceReference = selectedPassage.sourceReference)
                    }
                }

                // Save Result to Person Profile (Manual save for mid-session stop)
                Button(
                    onClick = {
                        if (selectedPerson != null) {
                            onSaveSessionToPerson(selectedPerson, session)
                            sessionSaved = true
                        }
                    },
                    enabled = selectedPerson != null && session.revealedIndices.isNotEmpty() && !sessionSaved,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_recitation_result_button")
                ) {
                    Icon(
                        if (sessionSaved) Icons.Outlined.CheckCircle else Icons.Outlined.Save,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (sessionSaved) "تم الحفظ تلقائياً في ملف ${selectedPerson?.name ?: ""}"
                        else "إنهاء وحفظ النتيجة في سجل مواضع النسيان"
                    )
                }

                // SECONDARY Collapsible Simulator Panel (Airplane Mode / Manual Input)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "وضع المحاكاة المحلي (خيار ثانوي / وضع الطيران)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { showSimulatorPanel = !showSimulatorPanel }) {
                                Icon(
                                    if (showSimulatorPanel) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = "إظهار أو إخفاء وضع المحاكاة"
                                )
                            }
                        }

                        AnimatedVisibility(visible = showSimulatorPanel) {
                            Column(
                                modifier = Modifier.padding(top = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = recognizer.engineName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = spokenInput,
                                        onValueChange = { spokenInput = it },
                                        label = { Text("إدخال نص يدوي...") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("recitation_spoken_input")
                                    )
                                    Button(
                                        onClick = {
                                            if (spokenInput.isNotBlank()) {
                                                session = ArabicFuzzyMatcher.processSpokenInput(session, spokenInput)
                                                spokenInput = ""
                                            }
                                        },
                                        enabled = !session.isComplete && spokenInput.isNotBlank(),
                                        modifier = Modifier
                                            .height(50.dp)
                                            .testTag("recitation_check_button")
                                    ) {
                                        Text("تحقق")
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            recognizer.simulateNextWord(session)?.let {
                                                session = ArabicFuzzyMatcher.processSpokenInput(session, it)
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
                                                session = ArabicFuzzyMatcher.processSpokenInput(session, it)
                                            }
                                        },
                                        enabled = !session.isComplete,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("mock_skip_word_button"),
                                        contentPadding = PaddingValues(horizontal = 8.dp)
                                    ) {
                                        Icon(Icons.Outlined.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text("قفز كلمة", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSurahPicker) {
        var surahQuery by remember { mutableStateOf("") }
        val filteredSurahs = remember(surahList, surahQuery) {
            val q = surahQuery.trim()
            if (q.isEmpty()) surahList
            else surahList.filter { it.name.contains(q) || it.number.toString() == q }
        }
        AlertDialog(
            onDismissRequest = { showSurahPicker = false },
            title = { Text("اختيار سورة للتسميع (1 - 114)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = surahQuery,
                        onValueChange = { surahQuery = it },
                        placeholder = { Text("ابحث بالاسم أو الرقم...") },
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
                        items(filteredSurahs, key = { it.number }) { meta ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (meta.number == selectedPassage?.surahNumber) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectSurah(meta.number)
                                        showSurahPicker = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${meta.number}. سورة ${meta.name}",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "${meta.ayahCount} آية • ${meta.revelationType}",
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
                TextButton(onClick = { showSurahPicker = false }) { Text("إغلاق") }
            }
        )
    }
}
