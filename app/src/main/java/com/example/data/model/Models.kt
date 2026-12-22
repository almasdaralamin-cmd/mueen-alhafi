package com.example.data.model

import androidx.annotation.StringRes
import com.example.R

enum class MainTab(val route: String, @StringRes val labelRes: Int) {
    TRACKING("tracking", R.string.nav_tracking),
    RECITATION("recitation", R.string.nav_recitation),
    MAPS("maps", R.string.nav_maps),
    ADHKAR("adhkar", R.string.nav_adhkar),
    LIBRARY("library", R.string.nav_library)
}

enum class PersonCategory(val code: String, val labelAr: String) {
    PERSONAL("PERSONAL", "شخصي"),
    STUDENT("STUDENT", "طالب"),
    CHILD("CHILD", "ابن");

    companion object {
        fun fromCode(code: String): PersonCategory =
            entries.firstOrNull { it.code == code } ?: STUDENT
    }
}

enum class CertificateType(val labelAr: String, val subtitleAr: String) {
    COMPLETION("شهادة إتمام حفظ", "تُمنح إشادةً بإتمام حفظ القدر المحدد من كتاب الله تعالى"),
    APPRECIATION("شهادة شكر وتقدير", "تُمنح تقديراً للجد والمثابرة والانتظام في حلقة القرآن الكريم")
}

data class PersonWithStats(
    val id: Long,
    val name: String,
    val category: PersonCategory,
    val dailyMemTarget: Int,
    val dailyRevTarget: Int,
    val todayMemDone: Int,
    val todayRevDone: Int,
    val totalMemPages: Int,
    val totalRevPages: Int,
    val streakDays: Int,
    val masteryPercent: Int,
    val unresolvedForgettingCount: Int,
    val forgettingPoints: List<ForgettingPointUi>,
    val nawawiMemorizedCount: Int
)

data class ForgettingPointUi(
    val id: Long,
    val personId: Long,
    val locationText: String,
    val mistakeType: String,
    val resolved: Boolean,
    val createdAt: Long
)

data class DhikrItem(
    val id: String,
    val text: String,
    val repeat: Int,
    val virtue: String,
    val sourceReference: String
)

data class HisnCategory(
    val id: String,
    val title: String,
    val subtitle: String,
    val items: List<DhikrItem>
)

data class HisnBook(
    val bookTitle: String,
    val author: String,
    val categories: List<HisnCategory>
)

data class NawawiHadith(
    val number: Int,
    val title: String,
    val topic: String,
    val narrator: String,
    val text: String,
    val sourceReference: String
)

data class NawawiBook(
    val bookTitle: String,
    val author: String,
    val hadiths: List<NawawiHadith>
)

data class TasbeehPhrase(
    val id: String,
    val text: String,
    val defaultTarget: Int,
    val sourceReference: String
) {
    companion object {
        val defaultPhrases = listOf(
            TasbeehPhrase(
                id = "subhanallah",
                text = "سُبْحَانَ اللَّهِ",
                defaultTarget = 33,
                sourceReference = "رواه مسلم (597) | الأذكار بعد السلام من الصلاة."
            ),
            TasbeehPhrase(
                id = "alhamdulillah",
                text = "الْحَمْدُ لِلَّهِ",
                defaultTarget = 33,
                sourceReference = "رواه مسلم (597) | الأذكار بعد السلام من الصلاة."
            ),
            TasbeehPhrase(
                id = "allahuakbar",
                text = "اللَّهُ أَكْبَرُ",
                defaultTarget = 34,
                sourceReference = "رواه البخاري (3705) ومسلم (2727) | التسبيح عند النوم وبعد الصلاة."
            ),
            TasbeehPhrase(
                id = "subhanallah_wabihamdihi",
                text = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ",
                defaultTarget = 100,
                sourceReference = "رواه مسلم (2692) والبخاري (6405)."
            ),
            TasbeehPhrase(
                id = "istighfar",
                text = "أَسْتَغْفِرُ اللَّهَ وَأَتُوبُ إِلَيْهِ",
                defaultTarget = 100,
                sourceReference = "رواه البخاري (6307) ومسلم (2702)."
            ),
            TasbeehPhrase(
                id = "la_ilaha_illallah",
                text = "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ",
                defaultTarget = 100,
                sourceReference = "رواه البخاري (3293) ومسلم (2691)."
            ),
            TasbeehPhrase(
                id = "salawat",
                text = "اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ",
                defaultTarget = 100,
                sourceReference = "رواه مسلم (408) في فضل الصلاة على النبي ﷺ."
            )
        )
    }
}

data class AppSettings(
    val teacherName: String = "",
    val halqahName: String = "",
    val activePersonId: Long = -1L,
    val tasbeehDailyCount: Int = 0,
    val tasbeehLifetimeCount: Long = 0L,
    val tasbeehLastEpochDay: Long = 0L,
    val tasbeehSelectedPhraseId: String = TasbeehPhrase.defaultPhrases.first().id,
    val tasbeehCurrentSessionCount: Int = 0,
    val tasbeehTargetCount: Int = 33,
    val tasbeehHapticsEnabled: Boolean = true
)

data class MindMapBranch(
    val title: String,
    val ayahRange: String,
    val summary: String
)

data class SurahMindMap(
    val number: Int,
    val name: String,
    val ayahCount: Int,
    val revelationType: String,
    val isDetailed: Boolean,
    val mainTheme: String,
    val branches: List<MindMapBranch>,
    val sourceReference: String,
    val pageReference: String = "",
    val isVerified: Boolean = false,
    val isHidden: Boolean = true
)

data class SurahMindMapBook(
    val title: String,
    val surahCount: Int,
    val totalAyahs: Int,
    val surahs: List<SurahMindMap>
)

data class MutashabihaVerse(
    val ref: String,
    val text: String
)

data class MutashabihaEntry(
    val id: String,
    val title: String,
    val surahRefs: String,
    val verses: List<MutashabihaVerse>,
    val rule: String,
    val sourceReference: String,
    val pageReference: String = "",
    val isVerified: Boolean = false,
    val isHidden: Boolean = true
)

data class MutashabihatBook(
    val title: String,
    val primarySources: List<String>,
    val entries: List<MutashabihaEntry>
)

data class TafsirEntry(
    val id: String,
    val surahNumber: Int,
    val surahName: String,
    val ayahRange: String,
    val ayahSnippet: String,
    val tafsir: String,
    val sourceReference: String
)

data class TafsirBook(
    val bookTitle: String,
    val publisher: String,
    val entries: List<TafsirEntry>
)

enum class TafsirSource(val code: String, val labelAr: String, val fileName: String) {
    FILE_AR_TAFSIR_MUYASSAR(
        code = "ar_muyassar_file",
        labelAr = "ar-tafsir-muyassar.db (مع مقاصد السور)",
        fileName = "ar-tafsir-muyassar.db"
    ),
    FILE_ARABIC_AL_MUKHTASAR(
        code = "arabic_mukhtasar_file",
        labelAr = "arabic-al-mukhtasar.db (نص مباشر)",
        fileName = "arabic-al-mukhtasar-in-interpreting-the-noble-quran.db"
    )
}

data class SurahMeta(
    val number: Int,
    val name: String,
    val ayahCount: Int,
    val revelationType: String
)

data class RecitationAyah(
    val number: Int,
    val text: String
)

data class RecitationPassage(
    val surahNumber: Int,
    val surahName: String,
    val sourceReference: String,
    val ayahs: List<RecitationAyah>
)

data class FavoriteBookUi(
    val id: Long,
    val title: String,
    val author: String,
    val url: String,
    val sourceReference: String
)

enum class UserDhikrStatus(val code: String, val labelAr: String) {
    PENDING_REVIEW("PENDING_REVIEW", "قيد المراجعة"),
    VERIFIED("VERIFIED", "موثقة");

    companion object {
        fun fromCode(code: String): UserDhikrStatus =
            entries.firstOrNull { it.code == code } ?: PENDING_REVIEW
    }
}

data class UserDhikrUi(
    val id: Long,
    val text: String,
    val bookName: String,
    val hadithOrPage: String,
    val reviewUrl: String,
    val hadithGrade: String,
    val gradedBy: String,
    val userConfirmedReview: Boolean,
    val status: UserDhikrStatus
) {
    val isEligibleForWird: Boolean get() = status == UserDhikrStatus.VERIFIED
    val displayNote: String get() = "أضافه المستخدم، والتوثيق بحسب ما أدخله"
}

object UserDhikrVerification {
    private val ACCEPTED_GRADES = setOf("صحيح", "حسن")

    /**
     * Evaluates strictly according to user-entered fields without judging authenticity:
     * becomes VERIFIED ONLY when all fields are non-blank, the review URL is an HTTPS link
     * on dorar.net / shamela.ws / sunnah.com, the grade is exactly "صحيح" or "حسن",
     * and the user explicitly confirmed reviewing the link themselves.
     */
    fun evaluateStatus(
        text: String,
        bookName: String,
        hadithOrPage: String,
        reviewUrl: String,
        hadithGrade: String,
        gradedBy: String,
        userConfirmedReview: Boolean
    ): UserDhikrStatus {
        val allFilled = text.isNotBlank() &&
            bookName.isNotBlank() &&
            hadithOrPage.isNotBlank() &&
            reviewUrl.isNotBlank() &&
            hadithGrade.isNotBlank() &&
            gradedBy.isNotBlank()
        val urlAllowed = com.example.data.recitation.SafeExternalLinks.isAllowedDhikrReviewUrl(reviewUrl)
        val gradeAccepted = hadithGrade.trim() in ACCEPTED_GRADES
        return if (allFilled && urlAllowed && gradeAccepted && userConfirmedReview) {
            UserDhikrStatus.VERIFIED
        } else {
            UserDhikrStatus.PENDING_REVIEW
        }
    }
}


