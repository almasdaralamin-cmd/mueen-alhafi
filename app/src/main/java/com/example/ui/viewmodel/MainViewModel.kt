package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.assets.IslamicAssetsRepository
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferencesRepository
import com.example.data.model.AppSettings
import com.example.data.model.CertificateType
import com.example.data.model.FavoriteBookUi
import com.example.data.model.HisnBook
import com.example.data.model.MutashabihatBook
import com.example.data.model.NawawiBook
import com.example.data.model.PersonCategory
import com.example.data.model.PersonWithStats
import com.example.data.model.RecitationPassage
import com.example.data.model.SurahMindMapBook
import com.example.data.model.TafsirBook
import com.example.data.recitation.ProxyConfig
import com.example.data.repository.MueenRepository
import com.example.domain.RecitationSessionState
import com.example.pdf.CertificatePdfGenerator
import com.example.pdf.PdfReportGenerator
import com.example.pdf.PdfShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = MueenRepository(
        database = AppDatabase.getInstance(application),
        preferences = AppPreferencesRepository(application),
        assetsRepository = IslamicAssetsRepository(application)
    )

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AppSettings()
        )

    val persons: StateFlow<List<PersonWithStats>> = repository.personsWithStatsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val memorizedHadithsByPerson: StateFlow<Map<Long, Set<Int>>> =
        repository.memorizedHadithsByPersonFlow
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyMap()
            )

    val favoriteBooks: StateFlow<List<FavoriteBookUi>> = repository.favoriteBooksFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _hisnBook = MutableStateFlow<HisnBook?>(null)
    val hisnBook: StateFlow<HisnBook?> = _hisnBook.asStateFlow()

    private val _nawawiBook = MutableStateFlow<NawawiBook?>(null)
    val nawawiBook: StateFlow<NawawiBook?> = _nawawiBook.asStateFlow()

    private val _mindMapBook = MutableStateFlow<SurahMindMapBook?>(null)
    val mindMapBook: StateFlow<SurahMindMapBook?> = _mindMapBook.asStateFlow()

    private val _mutashabihatBook = MutableStateFlow<MutashabihatBook?>(null)
    val mutashabihatBook: StateFlow<MutashabihatBook?> = _mutashabihatBook.asStateFlow()

    private val _tafsirBook = MutableStateFlow<TafsirBook?>(null)
    val tafsirBook: StateFlow<TafsirBook?> = _tafsirBook.asStateFlow()

    private val _recitationPassages = MutableStateFlow<List<RecitationPassage>>(emptyList())
    val recitationPassages: StateFlow<List<RecitationPassage>> = _recitationPassages.asStateFlow()

    private val _dhikrRemainingCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val dhikrRemainingCounts: StateFlow<Map<String, Int>> = _dhikrRemainingCounts.asStateFlow()

    private val _isGeneratingPdf = MutableStateFlow(false)
    val isGeneratingPdf: StateFlow<Boolean> = _isGeneratingPdf.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        loadIslamicAssets()
    }

    private fun loadIslamicAssets() {
        viewModelScope.launch {
            runCatching {
                val hisn = repository.loadHisnAlMuslim()
                val nawawi = repository.loadNawawi40()
                val mindMaps = repository.loadSurahMindMaps()
                val mutashabihat = repository.loadMutashabihat()
                val tafsir = repository.loadTafsirMuyassar()
                val passages = repository.loadRecitationPassages()

                _hisnBook.value = hisn
                _nawawiBook.value = nawawi
                _mindMapBook.value = mindMaps
                _mutashabihatBook.value = mutashabihat
                _tafsirBook.value = tafsir
                _recitationPassages.value = passages

                val initialCounts = buildMap {
                    hisn.categories.forEach { cat ->
                        cat.items.forEach { item -> put(item.id, item.repeat) }
                    }
                }
                _dhikrRemainingCounts.value = initialCounts
            }.onFailure {
                _messages.tryEmit("تعذر تحميل بعض ملفات البيانات الموثقة المحلية.")
            }
        }
    }

    fun decrementDhikr(dhikrId: String, defaultRepeat: Int) {
        val current = _dhikrRemainingCounts.value[dhikrId] ?: defaultRepeat
        if (current > 0) {
            _dhikrRemainingCounts.value = _dhikrRemainingCounts.value + (dhikrId to (current - 1))
        }
    }

    fun resetDhikr(dhikrId: String, defaultRepeat: Int) {
        _dhikrRemainingCounts.value = _dhikrRemainingCounts.value + (dhikrId to defaultRepeat)
    }

    fun resetHisnCategory(categoryId: String) {
        val category = _hisnBook.value?.categories?.firstOrNull { it.id == categoryId } ?: return
        val updated = _dhikrRemainingCounts.value.toMutableMap()
        category.items.forEach { updated[it.id] = it.repeat }
        _dhikrRemainingCounts.value = updated
        _messages.tryEmit("تمت إعادة تعيين عدادات ${category.title}.")
    }

    fun addPerson(name: String, category: PersonCategory, memTarget: Int, revTarget: Int) {
        if (name.isBlank()) {
            _messages.tryEmit("يرجى إدخال اسم الطالب أو الشخص.")
            return
        }
        viewModelScope.launch {
            val id = repository.addPerson(name, category, memTarget, revTarget)
            if (settings.value.activePersonId <= 0L) {
                repository.setActivePersonId(id)
            }
            _messages.tryEmit("تمت إضافة \"$name\" بنجاح.")
        }
    }

    fun updatePerson(id: Long, name: String, category: PersonCategory, memTarget: Int, revTarget: Int) {
        if (name.isBlank()) {
            _messages.tryEmit("يرجى إدخال اسم صحيح.")
            return
        }
        viewModelScope.launch {
            repository.updatePerson(id, name, category, memTarget, revTarget)
            _messages.tryEmit("تم تحديث بيانات \"$name\".")
        }
    }

    fun deletePerson(person: PersonWithStats) {
        viewModelScope.launch {
            repository.deletePerson(person.id)
            _messages.tryEmit("تم حذف \"${person.name}\" من القائمة.")
        }
    }

    fun logDailyProgress(personId: Long, memPages: Int, revPages: Int, notes: String) {
        viewModelScope.launch {
            repository.logDailyProgress(personId, memPages, revPages, notes)
            _messages.tryEmit("تم تسجيل إنجاز اليوم وحساب الإتقان.")
        }
    }

    fun saveRecitationToPerson(person: PersonWithStats, session: RecitationSessionState) {
        viewModelScope.launch {
            val savedMistakes = repository.recordRecitationSession(person.id, session)
            _messages.tryEmit(
                "تم حفظ تسميع سورة ${session.surahName} لـ \"${person.name}\" (الدقة ${session.accuracyPercent}% • $savedMistakes مواضع نسيان مسجلة)."
            )
        }
    }

    fun addForgettingPoint(personId: Long, location: String, mistakeType: String) {
        if (location.isBlank()) {
            _messages.tryEmit("يرجى تحديد موضع النسيان (السورة والآية).")
            return
        }
        viewModelScope.launch {
            repository.addForgettingPoint(personId, location, mistakeType)
            _messages.tryEmit("تم حفظ موضع النسيان للمراجعة.")
        }
    }

    fun toggleForgettingResolved(id: Long, resolved: Boolean) {
        viewModelScope.launch { repository.toggleForgettingResolved(id, resolved) }
    }

    fun deleteForgettingPoint(id: Long) {
        viewModelScope.launch { repository.deleteForgettingPoint(id) }
    }

    fun saveHalqahSettings(teacherName: String, halqahName: String) {
        viewModelScope.launch {
            repository.saveHalqahSettings(teacherName, halqahName)
            _messages.tryEmit("تم حفظ إعدادات الحلقة والمشرف.")
        }
    }

    fun saveRecitationProxyUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isNotEmpty() && !ProxyConfig.isValidHttpsUrl(trimmed)) {
            _messages.tryEmit("يرجى إدخال رابط HTTPS آمن وصحيح (مثال: https://example.com).")
            return
        }
        viewModelScope.launch {
            repository.saveRecitationProxyUrl(trimmed)
            _messages.tryEmit("تم حفظ عنوان الخادم الوسيط بأمان.")
        }
    }

    fun addFavoriteBook(title: String, author: String, url: String) {
        if (title.isBlank()) {
            _messages.tryEmit("يرجى إدخال عنوان الكتاب.")
            return
        }
        if (!ProxyConfig.isValidHttpsUrl(url)) {
            _messages.tryEmit("يُسمح فقط بحفظ الروابط الآمنة التي تبدأ بـ https://.")
            return
        }
        viewModelScope.launch {
            repository.addFavoriteBook(
                title = title,
                author = author.ifBlank { "مرجع شرعي" },
                url = url,
                sourceReference = "رابط محفوظ محلياً (${url.trim()}) — يُفتح خارجياً عبر متصفح النظام."
            )
            _messages.tryEmit("تم حفظ \"$title\" في المفضلة.")
        }
    }

    fun deleteFavoriteBook(id: Long) {
        viewModelScope.launch {
            repository.deleteFavoriteBook(id)
            _messages.tryEmit("تم حذف الكتاب من المفضلة.")
        }
    }

    fun setActivePersonForNawawi(personId: Long) {
        viewModelScope.launch { repository.setActivePersonId(personId) }
    }

    fun toggleNawawiMemorized(personId: Long, hadithNumber: Int, memorized: Boolean) {
        viewModelScope.launch { repository.setNawawiMemorized(personId, hadithNumber, memorized) }
    }

    fun incrementTasbeeh(phraseId: String) {
        viewModelScope.launch { repository.incrementTasbeeh(phraseId) }
    }

    fun resetTasbeehSession() {
        viewModelScope.launch { repository.resetTasbeehSession() }
    }

    fun selectTasbeehPhrase(phraseId: String, defaultTarget: Int) {
        viewModelScope.launch { repository.selectTasbeehPhrase(phraseId, defaultTarget) }
    }

    fun setTasbeehTarget(target: Int) {
        viewModelScope.launch { repository.setTasbeehTarget(target) }
    }

    fun setTasbeehHaptics(enabled: Boolean) {
        viewModelScope.launch { repository.setTasbeehHaptics(enabled) }
    }

    fun exportAndShareComprehensiveReport(context: Context) {
        if (_isGeneratingPdf.value) return
        viewModelScope.launch {
            _isGeneratingPdf.value = true
            try {
                val pdfFile = withContext(Dispatchers.IO) {
                    PdfReportGenerator.generateReport(
                        context = context,
                        teacherName = settings.value.teacherName,
                        halqahName = settings.value.halqahName,
                        persons = persons.value
                    )
                }
                PdfShareHelper.sharePdf(context, pdfFile, "تقرير متابعة الحلقة — مُعين الحافظ")
                _messages.tryEmit("تم إنشاء التقرير الشامل بنجاح.")
            } catch (e: Exception) {
                _messages.tryEmit("تعذر إنشاء ملف PDF: ${e.localizedMessage ?: "خطأ غير متوقع"}")
            } finally {
                _isGeneratingPdf.value = false
            }
        }
    }

    fun generateAndHandleCertificate(
        context: Context,
        studentName: String,
        teacherName: String,
        certificateType: CertificateType,
        achievedPortion: String,
        masteryPercent: Int,
        printInsteadOfShare: Boolean
    ) {
        if (_isGeneratingPdf.value) return
        viewModelScope.launch {
            _isGeneratingPdf.value = true
            try {
                val pdfFile = withContext(Dispatchers.IO) {
                    CertificatePdfGenerator.generateCertificate(
                        context = context,
                        studentName = studentName,
                        teacherName = teacherName,
                        halqahName = settings.value.halqahName,
                        certificateType = certificateType,
                        achievedPortion = achievedPortion,
                        masteryPercent = masteryPercent
                    )
                }
                if (printInsteadOfShare) {
                    PdfShareHelper.printPdf(context, pdfFile, "شهادة ${studentName.trim()}")
                } else {
                    PdfShareHelper.sharePdf(context, pdfFile, "${certificateType.labelAr} - ${studentName.trim()}")
                }
                _messages.tryEmit("تم إصدار الشهادة بنجاح.")
            } catch (e: Exception) {
                _messages.tryEmit("تعذر إصدار الشهادة: ${e.localizedMessage ?: "خطأ غير متوقع"}")
            } finally {
                _isGeneratingPdf.value = false
            }
        }
    }
}
