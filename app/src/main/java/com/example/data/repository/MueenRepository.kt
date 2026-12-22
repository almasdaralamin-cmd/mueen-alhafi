package com.example.data.repository

import com.example.data.assets.IslamicAssetsRepository
import com.example.data.assets.VerifiedIslamicDatabase
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferencesRepository
import com.example.data.local.DailyProgressLogEntity
import com.example.data.local.FavoriteBookEntity
import com.example.data.local.ForgettingPointEntity
import com.example.data.local.NawawiMemorizationEntity
import com.example.data.local.PersonEntity
import com.example.data.local.TasbeehLogEntity
import com.example.data.local.UserDhikrEntity
import com.example.data.model.AppSettings
import com.example.data.model.FavoriteBookUi
import com.example.data.model.ForgettingPointUi
import com.example.data.model.HisnBook
import com.example.data.model.MutashabihaEntry
import com.example.data.model.MutashabihatBook
import com.example.data.model.NawawiBook
import com.example.data.model.PersonCategory
import com.example.data.model.PersonWithStats
import com.example.data.model.RecitationPassage
import com.example.data.model.SurahMeta
import com.example.data.model.SurahMindMapBook
import com.example.data.model.TafsirBook
import com.example.data.model.TafsirEntry
import com.example.data.model.TafsirSource
import com.example.data.model.UserDhikrStatus
import com.example.data.model.UserDhikrUi
import com.example.data.model.UserDhikrVerification
import com.example.domain.MasteryCalculator
import com.example.domain.RecitationSessionState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

data class RecitationForgettingRecord(
    val locationText: String,
    val mistakeType: String
)

object RecitationResultAggregator {
    /**
     * Converts unique recitation mistakes (hints/skips/hesitations) into concise
     * forgetting-point entries linked to the recited Surah and Ayah numbers.
     */
    fun buildForgettingEntries(session: RecitationSessionState): List<RecitationForgettingRecord> {
        return session.mistakes
            .distinctBy { it.wordIndex to it.mistakeType }
            .take(12)
            .map { mistake ->
                RecitationForgettingRecord(
                    locationText = "سورة ${session.surahName} - آية ${mistake.ayahNumber} (${mistake.expectedWord})",
                    mistakeType = mistake.mistakeType
                )
            }
    }

    /**
     * Adjusts a person's daily mastery score based on a completed recitation session accuracy.
     */
    fun computeSessionMasteryImpact(
        currentMastery: Int,
        sessionAccuracy: Int
    ): Int {
        val safeCurrent = currentMastery.coerceIn(0, 100)
        val safeSession = sessionAccuracy.coerceIn(0, 100)
        if (safeCurrent == 0) return safeSession
        return ((safeCurrent * 0.6) + (safeSession * 0.4)).toInt().coerceIn(0, 100)
    }
}

class MueenRepository(
    private val database: AppDatabase,
    private val preferences: AppPreferencesRepository,
    private val assetsRepository: IslamicAssetsRepository,
    private val officialDb: VerifiedIslamicDatabase
) {
    private val personDao = database.personDao()
    private val dailyProgressDao = database.dailyProgressDao()
    private val forgettingDao = database.forgettingPointDao()
    private val nawawiDao = database.nawawiMemorizationDao()
    private val tasbeehDao = database.tasbeehDao()
    private val favoriteBookDao = database.favoriteBookDao()
    private val userDhikrDao = database.userDhikrDao()

    val settingsFlow: Flow<AppSettings> = preferences.settingsFlow

    val userDhikrsFlow: Flow<List<UserDhikrUi>> =
        userDhikrDao.observeAll().map { list ->
            list.map {
                UserDhikrUi(
                    id = it.id,
                    text = it.text,
                    bookName = it.bookName,
                    hadithOrPage = it.hadithOrPage,
                    reviewUrl = it.reviewUrl,
                    hadithGrade = it.hadithGrade,
                    gradedBy = it.gradedBy,
                    userConfirmedReview = it.userConfirmedReview,
                    status = UserDhikrStatus.fromCode(it.statusCode)
                )
            }
        }

    val favoriteBooksFlow: Flow<List<FavoriteBookUi>> =
        favoriteBookDao.observeAll().map { list ->
            list.map {
                FavoriteBookUi(
                    id = it.id,
                    title = it.title,
                    author = it.author,
                    url = it.url,
                    sourceReference = it.sourceReference
                )
            }
        }

    val personsWithStatsFlow: Flow<List<PersonWithStats>> = combine(
        personDao.observeAll(),
        dailyProgressDao.observeByDay(MasteryCalculator.currentEpochDay()),
        forgettingDao.observeAll(),
        nawawiDao.observeAllMemorized()
    ) { persons, todayLogs, forgettingPoints, nawawiMemorized ->
        val logsByPerson = todayLogs.groupBy { it.personId }
        val forgettingByPerson = forgettingPoints.groupBy { it.personId }
        val nawawiByPerson = nawawiMemorized.groupBy { it.personId }

        persons.map { p ->
            val pLogs = logsByPerson[p.id].orEmpty()
            val todayMem = pLogs.sumOf { it.memorizedPages }
            val todayRev = pLogs.sumOf { it.reviewedPages }
            val pForgetting = forgettingByPerson[p.id].orEmpty().map {
                ForgettingPointUi(
                    id = it.id,
                    personId = it.personId,
                    locationText = it.locationText,
                    mistakeType = it.mistakeType,
                    resolved = it.resolved,
                    createdAt = it.createdAt
                )
            }
            val unresolvedCount = pForgetting.count { !it.resolved }
            val mastery = MasteryCalculator.calculateMasteryPercent(
                memDone = todayMem,
                memTarget = p.dailyMemTarget,
                revDone = todayRev,
                revTarget = p.dailyRevTarget,
                unresolvedForgettingCount = unresolvedCount
            )
            PersonWithStats(
                id = p.id,
                name = p.name,
                category = PersonCategory.fromCode(p.categoryCode),
                dailyMemTarget = p.dailyMemTarget,
                dailyRevTarget = p.dailyRevTarget,
                todayMemDone = todayMem,
                todayRevDone = todayRev,
                totalMemPages = p.totalMemPages,
                totalRevPages = p.totalRevPages,
                streakDays = p.streakDays,
                masteryPercent = mastery,
                unresolvedForgettingCount = unresolvedCount,
                forgettingPoints = pForgetting,
                nawawiMemorizedCount = nawawiByPerson[p.id].orEmpty().size
            )
        }
    }

    val memorizedHadithsByPersonFlow: Flow<Map<Long, Set<Int>>> =
        nawawiDao.observeAllMemorized().combine(personDao.observeAll()) { memorized, _ ->
            memorized.groupBy({ it.personId }, { it.hadithNumber }).mapValues { it.value.toSet() }
        }

    suspend fun loadHisnAlMuslim(): HisnBook = assetsRepository.loadHisnAlMuslim()
    suspend fun loadNawawi40(): NawawiBook = assetsRepository.loadNawawi40()
    suspend fun loadSurahMindMaps(): SurahMindMapBook = assetsRepository.loadSurahMindMaps()
    suspend fun loadMutashabihat(): MutashabihatBook = assetsRepository.loadMutashabihat()
    suspend fun loadTafsirMuyassar(): TafsirBook = assetsRepository.loadTafsirMuyassar()
    suspend fun loadRecitationPassages(): List<RecitationPassage> = assetsRepository.loadRecitationPassages()

    suspend fun loadOfficialSurahPassage(
        surahNumber: Int,
        surahName: String,
        fromAyah: Int = 1,
        toAyah: Int = Int.MAX_VALUE
    ): RecitationPassage = officialDb.loadSurahPassage(surahNumber, surahName, fromAyah, toAyah)

    suspend fun loadOfficialSurahOverview(surahNumber: Int): Pair<String, String>? =
        officialDb.loadSurahOverview(surahNumber)

    suspend fun loadOfficialTafsirForSurah(source: TafsirSource, surahMeta: SurahMeta): List<TafsirEntry> =
        officialDb.loadTafsirForSurah(source, surahMeta)

    suspend fun searchOfficialTafsir(
        source: TafsirSource,
        query: String,
        surahNames: Map<Int, String>
    ): List<TafsirEntry> = officialDb.searchTafsir(source, query, surahNames)

    suspend fun loadOfficialPhrasesMutashabihat(
        surahNames: Map<Int, String>
    ): List<MutashabihaEntry> = officialDb.loadPhrasesMutashabihat(surahNames)

    suspend fun detectAyahBySpokenPhrase(
        spokenText: String,
        surahNames: Map<Int, String>
    ) = officialDb.detectAyahBySpokenPhrase(spokenText, surahNames)

    suspend fun loadWeakAyahsPassage(
        title: String,
        targets: List<Pair<Int, Int>>,
        surahNames: Map<Int, String>
    ): RecitationPassage = officialDb.loadSpecificAyahsPassage(title, targets, surahNames)

    suspend fun addPerson(
        name: String,
        category: PersonCategory,
        dailyMemTarget: Int,
        dailyRevTarget: Int
    ): Long = personDao.insert(
        PersonEntity(
            name = name.trim(),
            categoryCode = category.code,
            dailyMemTarget = dailyMemTarget.coerceAtLeast(0),
            dailyRevTarget = dailyRevTarget.coerceAtLeast(0)
        )
    )

    suspend fun updatePerson(
        id: Long,
        name: String,
        category: PersonCategory,
        dailyMemTarget: Int,
        dailyRevTarget: Int
    ) {
        val existing = personDao.getById(id) ?: return
        personDao.update(
            existing.copy(
                name = name.trim(),
                categoryCode = category.code,
                dailyMemTarget = dailyMemTarget.coerceAtLeast(0),
                dailyRevTarget = dailyRevTarget.coerceAtLeast(0)
            )
        )
    }

    suspend fun deletePerson(id: Long) {
        personDao.deleteById(id)
    }

    suspend fun logDailyProgress(
        personId: Long,
        memorizedPages: Int,
        reviewedPages: Int,
        notes: String
    ) {
        val person = personDao.getById(personId) ?: return
        val today = MasteryCalculator.currentEpochDay()
        val safeMem = memorizedPages.coerceAtLeast(0)
        val safeRev = reviewedPages.coerceAtLeast(0)

        dailyProgressDao.insert(
            DailyProgressLogEntity(
                personId = personId,
                dateEpochDay = today,
                memorizedPages = safeMem,
                reviewedPages = safeRev,
                notes = notes.trim()
            )
        )

        val newStreak = if (safeMem > 0 || safeRev > 0) {
            MasteryCalculator.calculateUpdatedStreak(
                currentStreak = person.streakDays,
                lastActivityEpochDay = person.lastActivityEpochDay,
                todayEpochDay = today
            )
        } else {
            person.streakDays
        }

        personDao.update(
            person.copy(
                totalMemPages = person.totalMemPages + safeMem,
                totalRevPages = person.totalRevPages + safeRev,
                streakDays = newStreak,
                lastActivityEpochDay = if (safeMem > 0 || safeRev > 0) today else person.lastActivityEpochDay
            )
        )
    }

    /**
     * Records a completed recitation session into the selected person's forgetting points
     * and logs 1 review page so streak and mastery percentage update automatically.
     */
    suspend fun recordRecitationSession(personId: Long, session: RecitationSessionState): Int {
        val entries = RecitationResultAggregator.buildForgettingEntries(session)
        entries.forEach { entry ->
            forgettingDao.insert(
                ForgettingPointEntity(
                    personId = personId,
                    locationText = entry.locationText,
                    mistakeType = entry.mistakeType
                )
            )
        }
        logDailyProgress(
            personId = personId,
            memorizedPages = 0,
            reviewedPages = 1,
            notes = "تسميع سورة ${session.surahName} — الدقة ${session.accuracyPercent}%"
        )
        return entries.size
    }

    suspend fun addForgettingPoint(personId: Long, locationText: String, mistakeType: String) {
        forgettingDao.insert(
            ForgettingPointEntity(
                personId = personId,
                locationText = locationText.trim(),
                mistakeType = mistakeType.trim()
            )
        )
    }

    suspend fun toggleForgettingResolved(id: Long, resolved: Boolean) {
        forgettingDao.setResolved(id, resolved)
    }

    suspend fun deleteForgettingPoint(id: Long) {
        forgettingDao.deleteById(id)
    }

    suspend fun setNawawiMemorized(personId: Long, hadithNumber: Int, memorized: Boolean) {
        nawawiDao.upsert(
            NawawiMemorizationEntity(
                hadithNumber = hadithNumber,
                personId = personId,
                isMemorized = memorized
            )
        )
    }

    suspend fun addFavoriteBook(title: String, author: String, url: String, sourceReference: String) {
        favoriteBookDao.insert(
            FavoriteBookEntity(
                title = title.trim(),
                author = author.trim(),
                url = url.trim(),
                sourceReference = sourceReference.trim().ifBlank { "رابط خارجي محفوظ بواسطة المستخدم (HTTPS)." }
            )
        )
    }

    suspend fun deleteFavoriteBook(id: Long) {
        favoriteBookDao.deleteById(id)
    }

    suspend fun addUserDhikr(
        text: String,
        bookName: String,
        hadithOrPage: String,
        reviewUrl: String,
        hadithGrade: String,
        gradedBy: String,
        userConfirmedReview: Boolean
    ): UserDhikrStatus {
        val status = UserDhikrVerification.evaluateStatus(
            text = text,
            bookName = bookName,
            hadithOrPage = hadithOrPage,
            reviewUrl = reviewUrl,
            hadithGrade = hadithGrade,
            gradedBy = gradedBy,
            userConfirmedReview = userConfirmedReview
        )
        userDhikrDao.insert(
            UserDhikrEntity(
                text = text.trim(),
                bookName = bookName.trim(),
                hadithOrPage = hadithOrPage.trim(),
                reviewUrl = reviewUrl.trim(),
                hadithGrade = hadithGrade.trim(),
                gradedBy = gradedBy.trim(),
                userConfirmedReview = userConfirmedReview,
                statusCode = status.code
            )
        )
        return status
    }

    suspend fun updateUserDhikr(
        id: Long,
        text: String,
        bookName: String,
        hadithOrPage: String,
        reviewUrl: String,
        hadithGrade: String,
        gradedBy: String,
        userConfirmedReview: Boolean
    ): UserDhikrStatus {
        val status = UserDhikrVerification.evaluateStatus(
            text = text,
            bookName = bookName,
            hadithOrPage = hadithOrPage,
            reviewUrl = reviewUrl,
            hadithGrade = hadithGrade,
            gradedBy = gradedBy,
            userConfirmedReview = userConfirmedReview
        )
        userDhikrDao.update(
            UserDhikrEntity(
                id = id,
                text = text.trim(),
                bookName = bookName.trim(),
                hadithOrPage = hadithOrPage.trim(),
                reviewUrl = reviewUrl.trim(),
                hadithGrade = hadithGrade.trim(),
                gradedBy = gradedBy.trim(),
                userConfirmedReview = userConfirmedReview,
                statusCode = status.code
            )
        )
        return status
    }

    suspend fun deleteUserDhikr(id: Long) {
        userDhikrDao.deleteById(id)
    }

    suspend fun saveHalqahSettings(teacherName: String, halqahName: String) {
        preferences.saveHalqahSettings(teacherName, halqahName)
    }

    suspend fun setActivePersonId(personId: Long) {
        preferences.setActivePersonId(personId)
    }

    suspend fun incrementTasbeeh(phraseId: String) {
        preferences.incrementTasbeeh()
        val today = MasteryCalculator.currentEpochDay()
        val existing = tasbeehDao.getTodayRecord(phraseId, today)
        tasbeehDao.upsert(
            TasbeehLogEntity(
                id = existing?.id ?: 0L,
                phraseId = phraseId,
                dateEpochDay = today,
                count = (existing?.count ?: 0) + 1
            )
        )
    }

    suspend fun resetTasbeehSession() = preferences.resetTasbeehSession()

    suspend fun selectTasbeehPhrase(phraseId: String, defaultTarget: Int) =
        preferences.selectTasbeehPhrase(phraseId, defaultTarget)

    suspend fun setTasbeehTarget(target: Int) = preferences.setTasbeehTarget(target)

    suspend fun setTasbeehHaptics(enabled: Boolean) = preferences.setTasbeehHaptics(enabled)
}
