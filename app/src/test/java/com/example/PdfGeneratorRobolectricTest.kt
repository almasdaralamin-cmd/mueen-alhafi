package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.assets.IslamicAssetsRepository
import com.example.data.model.CertificateType
import com.example.data.model.ForgettingPointUi
import com.example.data.model.PersonCategory
import com.example.data.model.PersonWithStats
import com.example.pdf.CertificatePdfGenerator
import com.example.pdf.PdfReportGenerator
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfGeneratorRobolectricTest {

    @Test
    fun `hisn and nawawi assets have 100 percent documented source references`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = IslamicAssetsRepository(context)

        val hisn = repo.loadHisnAlMuslim()
        assertTrue(hisn.categories.isNotEmpty())
        val allDhikr = hisn.categories.flatMap { it.items }
        assertTrue(allDhikr.isNotEmpty())
        allDhikr.forEach { item ->
            assertTrue("Missing source_reference on Hisn item ${item.id}", item.sourceReference.isNotBlank())
            assertTrue("Empty text on Hisn item ${item.id}", item.text.isNotBlank())
        }

        val nawawi = repo.loadNawawi40()
        assertEquals(42, nawawi.hadiths.size)
        nawawi.hadiths.forEach { h ->
            assertTrue("Missing source_reference on Hadith #${h.number}", h.sourceReference.isNotBlank())
            assertTrue("Empty text on Hadith #${h.number}", h.text.isNotBlank())
        }
    }

    @Test
    fun `comprehensive report plan paginates accurately and computes summary kpis`() {
        val people = (1..16).map { i ->
            PersonWithStats(
                id = i.toLong(),
                name = "الطالب $i",
                category = PersonCategory.STUDENT,
                dailyMemTarget = 2,
                dailyRevTarget = 4,
                todayMemDone = 2,
                todayRevDone = 3,
                totalMemPages = 20 + i,
                totalRevPages = 40 + i,
                streakDays = i,
                masteryPercent = 80,
                unresolvedForgettingCount = if (i % 4 == 0) 1 else 0,
                forgettingPoints = if (i % 4 == 0) {
                    listOf(ForgettingPointUi(i.toLong(), i.toLong(), "سورة البقرة - آية 25", "نسيان", false, 0L))
                } else emptyList(),
                nawawiMemorizedCount = 5
            )
        }

        val pages = PdfReportGenerator.buildReportPlan(
            teacherName = "الأستاذ عبد الله",
            halqahName = "حلقة الفجر",
            persons = people
        )

        assertEquals(2, pages.size)
        assertEquals(13, pages[0].rows.size)
        assertEquals(3, pages[1].rows.size)
        assertEquals(80, pages[0].averageMastery)
        assertEquals(32, pages[0].totalTodayMem)
        assertEquals(4, pages[0].totalUnresolvedForgetting)
        assertEquals("الأستاذ عبد الله", pages[0].teacherName)
        assertEquals("حلقة الفجر", pages[0].halqahName)
    }

    @Test
    fun `empty report plan uses safe defaults`() {
        val pages = PdfReportGenerator.buildReportPlan(
            teacherName = "   ",
            halqahName = "",
            persons = emptyList()
        )
        assertEquals(1, pages.size)
        assertTrue(pages[0].rows.isEmpty())
        assertEquals(0, pages[0].averageMastery)
        assertEquals("المشرف العام", pages[0].teacherName)
        assertEquals("حلقة مُعين الحافظ", pages[0].halqahName)
    }

    @Test
    fun `certificate spec clamps mastery and applies safe Arabic defaults`() {
        val spec = CertificatePdfGenerator.buildCertificateSpec(
            studentName = "  أحمد محمد  ",
            teacherName = "",
            halqahName = "حلقة النور",
            certificateType = CertificateType.COMPLETION,
            achievedPortion = "",
            masteryPercent = 135,
            nowMillis = 1700000000000L
        )
        assertEquals("أحمد محمد", spec.studentName)
        assertEquals("المعلم / المشرف", spec.teacherName)
        assertEquals("حلقة النور", spec.halqahName)
        assertEquals("الورد المقرر", spec.achievedPortion)
        assertEquals(100, spec.masteryPercent)
        assertEquals(CertificateType.COMPLETION, spec.certificateType)
    }
}
