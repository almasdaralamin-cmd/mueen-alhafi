package com.example.data.assets

import android.content.Context
import com.example.data.model.DhikrItem
import com.example.data.model.HisnBook
import com.example.data.model.HisnCategory
import com.example.data.model.MindMapBranch
import com.example.data.model.MutashabihaEntry
import com.example.data.model.MutashabihaVerse
import com.example.data.model.MutashabihatBook
import com.example.data.model.NawawiBook
import com.example.data.model.NawawiHadith
import com.example.data.model.RecitationAyah
import com.example.data.model.RecitationPassage
import com.example.data.model.SurahMindMap
import com.example.data.model.SurahMindMapBook
import com.example.data.model.TafsirBook
import com.example.data.model.TafsirEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class IslamicAssetsRepository(private val context: Context) {

    @Volatile private var cachedHisn: HisnBook? = null
    @Volatile private var cachedNawawi: NawawiBook? = null
    @Volatile private var cachedMindMaps: SurahMindMapBook? = null
    @Volatile private var cachedMutashabihat: MutashabihatBook? = null
    @Volatile private var cachedTafsir: TafsirBook? = null
    @Volatile private var cachedPassages: List<RecitationPassage>? = null

    suspend fun loadHisnAlMuslim(): HisnBook = withContext(Dispatchers.IO) {
        cachedHisn?.let { return@withContext it }
        val raw = context.assets.open("data/hisn_almuslim.json").bufferedReader().use { it.readText() }
        parseHisnJson(raw).also { cachedHisn = it }
    }

    suspend fun loadNawawi40(): NawawiBook = withContext(Dispatchers.IO) {
        cachedNawawi?.let { return@withContext it }
        val raw = context.assets.open("data/nawawi_40.json").bufferedReader().use { it.readText() }
        parseNawawiJson(raw).also { cachedNawawi = it }
    }

    suspend fun loadSurahMindMaps(): SurahMindMapBook = withContext(Dispatchers.IO) {
        cachedMindMaps?.let { return@withContext it }
        val raw = context.assets.open("data/surah_mindmaps.json").bufferedReader().use { it.readText() }
        parseSurahMindMapsJson(raw).also { cachedMindMaps = it }
    }

    suspend fun loadMutashabihat(): MutashabihatBook = withContext(Dispatchers.IO) {
        cachedMutashabihat?.let { return@withContext it }
        val raw = context.assets.open("data/mutashabihat.json").bufferedReader().use { it.readText() }
        parseMutashabihatJson(raw).also { cachedMutashabihat = it }
    }

    suspend fun loadTafsirMuyassar(): TafsirBook = withContext(Dispatchers.IO) {
        cachedTafsir?.let { return@withContext it }
        val raw = context.assets.open("data/tafsir_muyassar.json").bufferedReader().use { it.readText() }
        parseTafsirJson(raw).also { cachedTafsir = it }
    }

    suspend fun loadRecitationPassages(): List<RecitationPassage> = withContext(Dispatchers.IO) {
        cachedPassages?.let { return@withContext it }
        val raw = context.assets.open("data/recitation_passages.json").bufferedReader().use { it.readText() }
        parseRecitationPassagesJson(raw).also { cachedPassages = it }
    }

    companion object {
        fun parseHisnJson(rawJson: String): HisnBook {
            val root = JSONObject(rawJson)
            val categoriesArray = root.getJSONArray("categories")
            val categories = buildList {
                for (i in 0 until categoriesArray.length()) {
                    val catObj = categoriesArray.getJSONObject(i)
                    val itemsArray = catObj.getJSONArray("items")
                    val items = buildList {
                        for (j in 0 until itemsArray.length()) {
                            val itemObj = itemsArray.getJSONObject(j)
                            add(
                                DhikrItem(
                                    id = itemObj.getString("id"),
                                    text = itemObj.getString("text"),
                                    repeat = itemObj.optInt("repeat", 1).coerceAtLeast(1),
                                    virtue = itemObj.optString("virtue", ""),
                                    sourceReference = itemObj.getString("source_reference")
                                )
                            )
                        }
                    }
                    add(
                        HisnCategory(
                            id = catObj.getString("id"),
                            title = catObj.getString("title"),
                            subtitle = catObj.optString("subtitle", ""),
                            items = items
                        )
                    )
                }
            }
            return HisnBook(
                bookTitle = root.getString("book_title"),
                author = root.getString("author"),
                categories = categories
            )
        }

        fun parseNawawiJson(rawJson: String): NawawiBook {
            val root = JSONObject(rawJson)
            val hadithsArray = root.getJSONArray("hadiths")
            val hadiths = buildList {
                for (i in 0 until hadithsArray.length()) {
                    val hObj = hadithsArray.getJSONObject(i)
                    add(
                        NawawiHadith(
                            number = hObj.getInt("number"),
                            title = hObj.getString("title"),
                            topic = hObj.getString("topic"),
                            narrator = hObj.getString("narrator"),
                            text = hObj.getString("text"),
                            sourceReference = hObj.getString("source_reference")
                        )
                    )
                }
            }
            return NawawiBook(
                bookTitle = root.getString("book_title"),
                author = root.getString("author"),
                hadiths = hadiths
            )
        }

        fun parseSurahMindMapsJson(rawJson: String): SurahMindMapBook {
            val root = JSONObject(rawJson)
            val arr = root.getJSONArray("surahs")
            val surahs = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val brArr = obj.optJSONArray("branches")
                    val branches = buildList {
                        if (brArr != null) {
                            for (j in 0 until brArr.length()) {
                                val b = brArr.getJSONObject(j)
                                add(
                                    MindMapBranch(
                                        title = b.getString("title"),
                                        ayahRange = b.getString("ayah_range"),
                                        summary = b.getString("summary")
                                    )
                                )
                            }
                        }
                    }
                    add(
                        SurahMindMap(
                            number = obj.getInt("number"),
                            name = obj.getString("name"),
                            ayahCount = obj.getInt("ayah_count"),
                            revelationType = obj.getString("revelation_type"),
                            isDetailed = obj.optBoolean("is_detailed", false),
                            mainTheme = obj.getString("main_theme"),
                            branches = branches,
                            sourceReference = obj.getString("source_reference"),
                            pageReference = obj.optString("page_reference", ""),
                            isVerified = obj.optBoolean("is_verified", false),
                            isHidden = obj.optBoolean("is_hidden", true)
                        )
                    )
                }
            }
            return SurahMindMapBook(
                title = root.getString("title"),
                surahCount = root.getInt("surah_count"),
                totalAyahs = root.getInt("total_ayahs"),
                surahs = surahs
            )
        }

        fun parseMutashabihatJson(rawJson: String): MutashabihatBook {
            val root = JSONObject(rawJson)
            val srcArr = root.getJSONArray("primary_sources")
            val sources = buildList {
                for (i in 0 until srcArr.length()) add(srcArr.getString(i))
            }
            val arr = root.getJSONArray("entries")
            val entries = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val vArr = obj.getJSONArray("verses")
                    val verses = buildList {
                        for (j in 0 until vArr.length()) {
                            val v = vArr.getJSONObject(j)
                            add(MutashabihaVerse(v.getString("ref"), v.getString("text")))
                        }
                    }
                    add(
                        MutashabihaEntry(
                            id = obj.getString("id"),
                            title = obj.getString("title"),
                            surahRefs = obj.getString("surah_refs"),
                            verses = verses,
                            rule = obj.getString("rule"),
                            sourceReference = obj.getString("source_reference"),
                            pageReference = obj.optString("page_reference", ""),
                            isVerified = obj.optBoolean("is_verified", false),
                            isHidden = obj.optBoolean("is_hidden", true)
                        )
                    )
                }
            }
            return MutashabihatBook(
                title = root.getString("title"),
                primarySources = sources,
                entries = entries
            )
        }

        fun parseTafsirJson(rawJson: String): TafsirBook {
            val root = JSONObject(rawJson)
            val arr = root.getJSONArray("entries")
            val entries = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        TafsirEntry(
                            id = obj.getString("id"),
                            surahNumber = obj.getInt("surah_number"),
                            surahName = obj.getString("surah_name"),
                            ayahRange = obj.getString("ayah_range"),
                            ayahSnippet = obj.getString("ayah_snippet"),
                            tafsir = obj.getString("tafsir"),
                            sourceReference = obj.getString("source_reference")
                        )
                    )
                }
            }
            return TafsirBook(
                bookTitle = root.getString("book_title"),
                publisher = root.getString("publisher"),
                entries = entries
            )
        }

        fun parseRecitationPassagesJson(rawJson: String): List<RecitationPassage> {
            val root = JSONObject(rawJson)
            val arr = root.getJSONArray("passages")
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val ayahArr = obj.getJSONArray("ayahs")
                    val ayahs = buildList {
                        for (j in 0 until ayahArr.length()) {
                            val a = ayahArr.getJSONObject(j)
                            add(RecitationAyah(a.getInt("number"), a.getString("text")))
                        }
                    }
                    add(
                        RecitationPassage(
                            surahNumber = obj.getInt("surah_number"),
                            surahName = obj.getString("surah_name"),
                            sourceReference = obj.getString("source_reference"),
                            ayahs = ayahs
                        )
                    )
                }
            }
        }
    }
}
