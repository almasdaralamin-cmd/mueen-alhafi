package com.example.data.assets

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.example.data.model.MutashabihaEntry
import com.example.data.model.MutashabihaVerse
import com.example.data.model.RecitationAyah
import com.example.data.model.RecitationPassage
import com.example.data.model.SurahMeta
import com.example.data.model.TafsirEntry
import com.example.data.model.TafsirSource
import com.example.domain.ArabicFuzzyMatcher
import com.example.domain.AutoJumpMatch
import com.example.domain.AutoJumpMatcher
import com.example.domain.IndexedAyah
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Pure-Kotlin helper functions for cleaning HTML tafsir text (without WebView)
 * and filtering Quranic ayah-end marker tokens from `digital-khatt-v2.db`.
 */
object OfficialAssetParser {
    private val AYAH_MARKER_REGEX = Regex("[\u06DD\u06DE\u0660-\u06690-9]+")
    private val HTML_BR_OR_BLOCK_REGEX = Regex("(?i)</?(p|div|h1|h2|h3|h4|li|br)\\b[^>]*>")
    private val HTML_TAG_REGEX = Regex("<[^>]+>")
    private val MULTI_SPACE_REGEX = Regex("[ \\t\\r\\f]+")
    private val MULTI_NEWLINE_REGEX = Regex("\\n{3,}")

    /**
     * Returns true for pure ayah-number marker tokens such as `۝١` stored at the end of
     * each ayah in `digital-khatt-v2.db`. Does NOT alter real Quranic word text.
     */
    fun isAyahNumberMarker(token: String): Boolean {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) return true
        return trimmed.contains('\u06DD') || AYAH_MARKER_REGEX.matches(trimmed)
    }

    /**
     * Strips HTML tags from `ar-tafsir-muyassar.db` text into readable plain Arabic
     * paragraphs with zero WebView usage.
     */
    fun stripHtmlToPlainArabic(raw: String): String {
        if (!raw.contains('<')) return raw.trim()
        return raw
            .replace(HTML_BR_OR_BLOCK_REGEX, "\n")
            .replace(HTML_TAG_REGEX, "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(MULTI_SPACE_REGEX, " ")
            .lines()
            .joinToString("\n") { it.trim() }
            .replace(MULTI_NEWLINE_REGEX, "\n\n")
            .trim()
    }

    /**
     * Extracts structured headings ("تسمية السورة" and "من مقاصد السورة") when present in
     * the first ayah entry (`surah:1`) of `ar-tafsir-muyassar.db`. Returns null if absent.
     */
    fun extractSurahOverviewFromHtml(rawHtml: String): Pair<String, String>? {
        if (!rawHtml.contains("تسمية السورة") && !rawHtml.contains("من مقاصد السورة")) {
            return null
        }
        val plain = stripHtmlToPlainArabic(rawHtml)
        val lines = plain.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var naming = ""
        var objectives = ""
        var section = 0
        for (line in lines) {
            when {
                line.contains("تسمية السورة") -> {
                    section = 1
                    continue
                }
                line.contains("من مقاصد السورة") -> {
                    section = 2
                    continue
                }
                line.contains("التفسير") -> {
                    break
                }
            }
            if (section == 1) {
                naming = if (naming.isEmpty()) line else "$naming\n$line"
            } else if (section == 2) {
                objectives = if (objectives.isEmpty()) line else "$objectives\n$line"
            }
        }
        val cleanedNaming = naming.trim()
        val cleanedObjectives = objectives.trim()
        if (cleanedNaming.isEmpty() && cleanedObjectives.isEmpty()) return null
        return cleanedNaming to cleanedObjectives
    }
}

/**
 * Copies the three official SQLite databases from `app/src/main/assets/` into
 * `context.getDatabasePath(...)` on first run and reads directly from them,
 * alongside `assets/phrases.json` for Mutashabihat phrase cross-referencing.
 *
 * Strictly read-only: Quranic text in `digital-khatt-v2.db` is never modified.
 */
class VerifiedIslamicDatabase(private val context: Context) {

    companion object {
        const val QURAN_WORDS_DB = "digital-khatt-v2.db"
        const val TAFSIR_FILE_A = "ar-tafsir-muyassar.db"
        const val TAFSIR_FILE_B = "arabic-al-mukhtasar-in-interpreting-the-noble-quran.db"
        const val PHRASES_ASSET = "phrases.json"

        // Clean Arabic references shown in UI (no technical filenames exposed)
        const val QURAN_REF_LABEL = "المصحف الرقمي الموثّق (النص العثماني الكامل)"
        const val TAFSIR_A_REF_LABEL = "تفسير السور مع التسمية والمقاصد (مرجع محلي موثّق)"
        const val TAFSIR_B_REF_LABEL = "التفسير الميسّر للآيات (مرجع محلي موثّق)"
    }

    private val copyLock = Any()

    @Volatile private var quranDb: SQLiteDatabase? = null
    @Volatile private var tafsirADb: SQLiteDatabase? = null
    @Volatile private var tafsirBDb: SQLiteDatabase? = null
    @Volatile private var cachedPhraseEntries: List<MutashabihaEntry>? = null
    @Volatile private var cachedAyahIndex: List<IndexedAyah>? = null

    private fun ensureCopiedAndOpen(assetName: String): SQLiteDatabase {
        val dbFile: File = context.getDatabasePath(assetName)
        synchronized(copyLock) {
            dbFile.parentFile?.mkdirs()
            val expectedSize = runCatching {
                context.assets.openFd(assetName).use { it.length }
            }.getOrDefault(-1L)
            val needsCopy = !dbFile.exists() ||
                dbFile.length() == 0L ||
                (expectedSize > 0L && dbFile.length() != expectedSize)
            if (needsCopy) {
                val tmp = File(dbFile.parentFile, "$assetName.tmp")
                context.assets.open(assetName).use { input ->
                    FileOutputStream(tmp).use { output ->
                        input.copyTo(output, bufferSize = 32 * 1024)
                    }
                }
                if (dbFile.exists()) dbFile.delete()
                tmp.renameTo(dbFile)
            }
        }
        return SQLiteDatabase.openDatabase(
            dbFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        )
    }

    private fun getQuranDb(): SQLiteDatabase =
        quranDb?.takeIf { it.isOpen } ?: synchronized(copyLock) {
            quranDb?.takeIf { it.isOpen } ?: ensureCopiedAndOpen(QURAN_WORDS_DB).also { quranDb = it }
        }

    private fun getTafsirDb(source: TafsirSource): SQLiteDatabase = when (source) {
        TafsirSource.FILE_AR_TAFSIR_MUYASSAR ->
            tafsirADb?.takeIf { it.isOpen } ?: synchronized(copyLock) {
                tafsirADb?.takeIf { it.isOpen } ?: ensureCopiedAndOpen(TAFSIR_FILE_A).also { tafsirADb = it }
            }
        TafsirSource.FILE_ARABIC_AL_MUKHTASAR ->
            tafsirBDb?.takeIf { it.isOpen } ?: synchronized(copyLock) {
                tafsirBDb?.takeIf { it.isOpen } ?: ensureCopiedAndOpen(TAFSIR_FILE_B).also { tafsirBDb = it }
            }
    }

    /**
     * Loads any of the 114 surahs directly from `digital-khatt-v2.db` strictly as a hidden
     * reference passage for word-by-word recitation testing (never rendered as Mushaf pages).
     * Filters out ayah-number marker rows (`۝١`) without altering any Quranic word.
     */
    suspend fun loadSurahPassage(
        surahNumber: Int,
        surahName: String,
        fromAyah: Int = 1,
        toAyah: Int = Int.MAX_VALUE
    ): RecitationPassage = withContext(Dispatchers.IO) {
        val db = getQuranDb()
        val wordsByAyah = linkedMapOf<Int, MutableList<String>>()
        db.rawQuery(
            "SELECT ayah, word, text FROM words WHERE surah = ? AND ayah BETWEEN ? AND ? ORDER BY ayah ASC, word ASC",
            arrayOf(surahNumber.toString(), fromAyah.toString(), toAyah.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val ayah = cursor.getInt(0)
                val text = cursor.getString(2).orEmpty()
                if (!OfficialAssetParser.isAyahNumberMarker(text)) {
                    wordsByAyah.getOrPut(ayah) { mutableListOf() }.add(text)
                }
            }
        }
        val ayahs = wordsByAyah.map { (ayahNum, wordList) ->
            RecitationAyah(
                number = ayahNum,
                text = wordList.joinToString(" ")
            )
        }
        val startNum = ayahs.firstOrNull()?.number ?: fromAyah
        val endNum = ayahs.lastOrNull()?.number ?: toAyah
        RecitationPassage(
            surahNumber = surahNumber,
            surahName = surahName,
            sourceReference = "$QURAN_REF_LABEL — سورة $surahName ($surahNumber:$startNum-$endNum)",
            ayahs = ayahs
        )
    }

    /**
     * Reads verbatim ayah-level word spans (`from..to`, 1-based) from `digital-khatt-v2.db`.
     */
    private fun getWordSpanText(surah: Int, ayah: Int, fromWord: Int, toWord: Int): String {
        val db = getQuranDb()
        val parts = mutableListOf<String>()
        db.rawQuery(
            "SELECT text FROM words WHERE surah = ? AND ayah = ? AND word BETWEEN ? AND ? ORDER BY word ASC",
            arrayOf(surah.toString(), ayah.toString(), fromWord.toString(), toWord.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val token = cursor.getString(0).orEmpty()
                if (!OfficialAssetParser.isAyahNumberMarker(token)) {
                    parts.add(token)
                }
            }
        }
        return parts.joinToString(" ")
    }

    /**
     * Loads the Surah naming & main objectives ("تسمية السورة" و"من مقاصد السورة") directly
     * from `ar-tafsir-muyassar.db` (`surah:1`) for all 114 surahs.
     */
    suspend fun loadSurahOverview(surahNumber: Int): Pair<String, String>? =
        withContext(Dispatchers.IO) {
            val db = getTafsirDb(TafsirSource.FILE_AR_TAFSIR_MUYASSAR)
            db.rawQuery(
                "SELECT text FROM tafsir WHERE ayah_key = ? LIMIT 1",
                arrayOf("$surahNumber:1")
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    OfficialAssetParser.extractSurahOverviewFromHtml(cursor.getString(0).orEmpty())
                } else null
            }
        }

    /**
     * Loads tafsir entries for a specific surah (1..114) directly from the chosen official DB.
     */
    suspend fun loadTafsirForSurah(
        source: TafsirSource,
        surahMeta: SurahMeta
    ): List<TafsirEntry> = withContext(Dispatchers.IO) {
        val db = getTafsirDb(source)
        val refLabel = when (source) {
            TafsirSource.FILE_AR_TAFSIR_MUYASSAR -> TAFSIR_A_REF_LABEL
            TafsirSource.FILE_ARABIC_AL_MUKHTASAR -> TAFSIR_B_REF_LABEL
        }
        val entries = mutableListOf<TafsirEntry>()
        val prefix = "${surahMeta.number}:%"
        db.rawQuery(
            "SELECT ayah_key, from_ayah, to_ayah, text FROM tafsir WHERE ayah_key LIKE ? ORDER BY CAST(substr(ayah_key, instr(ayah_key, ':') + 1) AS INTEGER) ASC",
            arrayOf(prefix)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val ayahKey = cursor.getString(0).orEmpty()
                val fromKey = cursor.getString(1).orEmpty().ifBlank { ayahKey }
                val toKey = cursor.getString(2).orEmpty().ifBlank { ayahKey }
                val rawText = cursor.getString(3).orEmpty()
                val cleanText = OfficialAssetParser.stripHtmlToPlainArabic(rawText)
                if (cleanText.isBlank()) continue
                val ayahNum = ayahKey.substringAfter(':', "1")
                val rangeLabel = if (fromKey == toKey) ayahKey else "$fromKey — $toKey"
                entries.add(
                    TafsirEntry(
                        id = "${source.code}_$ayahKey",
                        surahNumber = surahMeta.number,
                        surahName = surahMeta.name,
                        ayahRange = rangeLabel,
                        ayahSnippet = "سورة ${surahMeta.name} — الآية $ayahNum ($ayahKey)",
                        tafsir = cleanText,
                        sourceReference = "$refLabel | الآية: $rangeLabel"
                    )
                )
            }
        }
        entries
    }

    /**
     * Searches across the chosen tafsir database by Arabic substring (`LIKE`).
     */
    suspend fun searchTafsir(
        source: TafsirSource,
        query: String,
        surahNames: Map<Int, String>,
        limit: Int = 60
    ): List<TafsirEntry> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext emptyList()
        val db = getTafsirDb(source)
        val refLabel = when (source) {
            TafsirSource.FILE_AR_TAFSIR_MUYASSAR -> TAFSIR_A_REF_LABEL
            TafsirSource.FILE_ARABIC_AL_MUKHTASAR -> TAFSIR_B_REF_LABEL
        }
        val results = mutableListOf<TafsirEntry>()
        db.rawQuery(
            "SELECT ayah_key, from_ayah, to_ayah, text FROM tafsir WHERE text LIKE ? LIMIT ?",
            arrayOf("%$cleanQuery%", limit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val ayahKey = cursor.getString(0).orEmpty()
                val fromKey = cursor.getString(1).orEmpty().ifBlank { ayahKey }
                val toKey = cursor.getString(2).orEmpty().ifBlank { ayahKey }
                val cleanText = OfficialAssetParser.stripHtmlToPlainArabic(cursor.getString(3).orEmpty())
                if (cleanText.isBlank()) continue
                val surahNum = ayahKey.substringBefore(':', "1").toIntOrNull() ?: 1
                val sName = surahNames[surahNum] ?: "سورة $surahNum"
                val rangeLabel = if (fromKey == toKey) ayahKey else "$fromKey — $toKey"
                results.add(
                    TafsirEntry(
                        id = "${source.code}_s_$ayahKey",
                        surahNumber = surahNum,
                        surahName = sName,
                        ayahRange = rangeLabel,
                        ayahSnippet = "سورة $sName — الآية $ayahKey",
                        tafsir = cleanText,
                        sourceReference = "$refLabel | الآية: $rangeLabel"
                    )
                )
            }
        }
        results
    }

    /**
     * Parses `assets/phrases.json` (814 phrase clusters) and resolves verbatim Quranic word
     * spans from `digital-khatt-v2.db` without adding any unverified scholarly commentary.
     */
    suspend fun loadPhrasesMutashabihat(
        surahNames: Map<Int, String>
    ): List<MutashabihaEntry> = withContext(Dispatchers.IO) {
        cachedPhraseEntries?.let { return@withContext it }
        val raw = context.assets.open(PHRASES_ASSET).bufferedReader().use { it.readText() }
        val root = JSONObject(raw)
        val keys = root.keys().asSequence().toList()
            .sortedByDescending { root.getJSONObject(it).optInt("ayahs", 0) }

        val entries = mutableListOf<MutashabihaEntry>()
        for (phraseId in keys) {
            val obj = root.getJSONObject(phraseId)
            val src = obj.optJSONObject("source") ?: continue
            val srcKey = src.optString("key", "")
            val srcFrom = src.optInt("from", 0)
            val srcTo = src.optInt("to", 0)
            val srcSurah = srcKey.substringBefore(':').toIntOrNull() ?: continue
            val srcAyah = srcKey.substringAfter(':').toIntOrNull() ?: continue
            if (srcFrom <= 0 || srcTo < srcFrom) continue

            val phraseText = getWordSpanText(srcSurah, srcAyah, srcFrom, srcTo)
            if (phraseText.isBlank()) continue

            val ayahMapObj = obj.optJSONObject("ayah") ?: continue
            val ayahKeys = ayahMapObj.keys().asSequence().toList()
                .sortedWith(compareBy(
                    { it.substringBefore(':').toIntOrNull() ?: 0 },
                    { it.substringAfter(':').toIntOrNull() ?: 0 }
                ))

            val verses = ayahKeys.mapNotNull { key ->
                val ranges = ayahMapObj.optJSONArray(key) ?: return@mapNotNull null
                if (ranges.length() == 0) return@mapNotNull null
                val firstRange = ranges.optJSONArray(0) ?: return@mapNotNull null
                val sNum = key.substringBefore(':').toIntOrNull() ?: return@mapNotNull null
                val aNum = key.substringAfter(':').toIntOrNull() ?: return@mapNotNull null
                val wFrom = firstRange.optInt(0, 0)
                val wTo = firstRange.optInt(1, 0)
                if (wFrom <= 0 || wTo < wFrom) return@mapNotNull null
                val spanText = getWordSpanText(sNum, aNum, wFrom, wTo)
                if (spanText.isBlank()) return@mapNotNull null
                val sName = surahNames[sNum] ?: "سورة $sNum"
                MutashabihaVerse(
                    ref = "سورة $sName — آية $aNum ($key)",
                    text = spanText
                )
            }
            if (verses.isEmpty()) continue

            val surahCount = obj.optInt("surahs", 0)
            val ayahCount = obj.optInt("ayahs", verses.size)
            val occurrenceCount = obj.optInt("count", ayahCount)
            val srcSurahName = surahNames[srcSurah] ?: "سورة $srcSurah"

            entries.add(
                MutashabihaEntry(
                    id = "phrase_$phraseId",
                    title = phraseText,
                    surahRefs = "$surahCount سورة • $ayahCount آية • $occurrenceCount موضع | المرجع الأساسي: $srcSurahName ($srcKey)",
                    verses = verses,
                    rule = "فهرس تكرار لفظي آلي موثّق ومرتبط مباشرة بالنص القرآني العثماني دون تعليق أو شرح مضاف.",
                    sourceReference = "فهرس المتشابهات اللفظية الموثّق | الآية المرجعية: سورة $srcSurahName ($srcKey)",
                    pageReference = srcKey,
                    isVerified = true,
                    isHidden = false
                )
            )
        }
        cachedPhraseEntries = entries
        entries
    }

    /**
     * Builds (once, lazily on IO) a normalized index of all 6,236 ayahs from `digital-khatt-v2.db`
     * for instant offline Auto-Jump voice detection.
     */
    private fun getOrBuildAyahIndex(): List<IndexedAyah> {
        cachedAyahIndex?.let { return it }
        synchronized(copyLock) {
            cachedAyahIndex?.let { return it }
            val db = getQuranDb()
            val wordsByKey = linkedMapOf<Pair<Int, Int>, MutableList<String>>()
            db.rawQuery(
                "SELECT surah, ayah, text FROM words ORDER BY surah ASC, ayah ASC, word ASC",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val s = cursor.getInt(0)
                    val a = cursor.getInt(1)
                    val txt = cursor.getString(2).orEmpty()
                    if (!OfficialAssetParser.isAyahNumberMarker(txt)) {
                        wordsByKey.getOrPut(s to a) { mutableListOf() }.add(txt)
                    }
                }
            }
            val built = wordsByKey.map { (key, wordList) ->
                val norm = ArabicFuzzyMatcher.normalizeArabic(wordList.joinToString(" "))
                IndexedAyah(
                    surahNumber = key.first,
                    ayahNumber = key.second,
                    normalizedText = norm,
                    tokens = norm.split(' ').filter { it.isNotEmpty() }
                )
            }
            cachedAyahIndex = built
            return built
        }
    }

    /**
     * Detects which Surah and Ayah a student began reciting (Auto-Jump) using 2+ spoken words.
     */
    suspend fun detectAyahBySpokenPhrase(
        spokenText: String,
        surahNames: Map<Int, String>
    ): AutoJumpMatch? = withContext(Dispatchers.Default) {
        val index = withContext(Dispatchers.IO) { getOrBuildAyahIndex() }
        AutoJumpMatcher.findBestMatch(
            spokenText = spokenText,
            index = index,
            surahNames = surahNames,
            minScore = 0.70
        )
    }

    /**
     * Loads a custom recitation passage containing only the student's weak/forgotten ayahs
     * for targeted "مراجعة أخطائي" practice sessions.
     */
    suspend fun loadSpecificAyahsPassage(
        title: String,
        targets: List<Pair<Int, Int>>,
        surahNames: Map<Int, String>
    ): RecitationPassage = withContext(Dispatchers.IO) {
        val db = getQuranDb()
        val ayahs = mutableListOf<RecitationAyah>()
        for ((surahNum, ayahNum) in targets.distinct().take(20)) {
            val words = mutableListOf<String>()
            db.rawQuery(
                "SELECT text FROM words WHERE surah = ? AND ayah = ? ORDER BY word ASC",
                arrayOf(surahNum.toString(), ayahNum.toString())
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val token = cursor.getString(0).orEmpty()
                    if (!OfficialAssetParser.isAyahNumberMarker(token)) {
                        words.add(token)
                    }
                }
            }
            if (words.isNotEmpty()) {
                ayahs.add(RecitationAyah(number = ayahNum, text = words.joinToString(" ")))
            }
        }
        val firstSurah = targets.firstOrNull()?.first ?: 1
        RecitationPassage(
            surahNumber = -1,
            surahName = title.ifBlank { surahNames[firstSurah] ?: "مراجعة أخطائي" },
            sourceReference = "$QURAN_REF_LABEL — مراجعة الآيات الضعيفة",
            ayahs = ayahs
        )
    }

    fun close() {
        synchronized(copyLock) {
            runCatching { quranDb?.close() }
            runCatching { tafsirADb?.close() }
            runCatching { tafsirBDb?.close() }
            quranDb = null
            tafsirADb = null
            tafsirBDb = null
        }
    }
}
