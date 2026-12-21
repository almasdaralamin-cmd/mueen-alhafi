package com.example.pdf

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.R
import com.example.data.model.CertificateType
import com.example.domain.MasteryCalculator
import java.io.File
import java.io.FileOutputStream

/**
 * Generates an ornate landscape A4 Islamic certificate PDF offline using PdfDocument.
 */
object CertificatePdfGenerator {

    private const val PAGE_WIDTH = 842
    private const val PAGE_HEIGHT = 595

    private val PARCHMENT = Color.rgb(252, 249, 242)
    private val EMERALD_DARK = Color.rgb(15, 81, 50)
    private val EMERALD_SOFT = Color.rgb(220, 240, 229)
    private val GOLD = Color.rgb(176, 137, 42)
    private val GOLD_LIGHT = Color.rgb(218, 187, 102)
    private val INK_DARK = Color.rgb(26, 33, 29)
    private val INK_MUTED = Color.rgb(80, 92, 85)

    data class CertificateSpec(
        val studentName: String,
        val teacherName: String,
        val halqahName: String,
        val certificateType: CertificateType,
        val achievedPortion: String,
        val masteryPercent: Int,
        val dateText: String
    )

    fun buildCertificateSpec(
        studentName: String,
        teacherName: String,
        halqahName: String,
        certificateType: CertificateType,
        achievedPortion: String,
        masteryPercent: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): CertificateSpec = CertificateSpec(
        studentName = studentName.trim().ifBlank { "الطالب المكرم" },
        teacherName = teacherName.trim().ifBlank { "المعلم / المشرف" },
        halqahName = halqahName.trim().ifBlank { "حلقة مُعين الحافظ" },
        certificateType = certificateType,
        achievedPortion = achievedPortion.trim().ifBlank { "الورد المقرر" },
        masteryPercent = masteryPercent.coerceIn(0, 100),
        dateText = MasteryCalculator.formatArabicDate(nowMillis)
    )

    fun generateCertificate(
        context: Context,
        studentName: String,
        teacherName: String,
        halqahName: String,
        certificateType: CertificateType,
        achievedPortion: String,
        masteryPercent: Int,
        outputDir: File = File(context.cacheDir, "certificates"),
        nowMillis: Long = System.currentTimeMillis()
    ): File {
        if (!outputDir.exists()) outputDir.mkdirs()
        val outputFile = File(outputDir, "mueen_certificate_${nowMillis}.pdf")

        val displayFont = PdfReportGenerator.loadFontSafe(context, R.font.amiri)
        val bodyFont = PdfReportGenerator.loadFontSafe(context, R.font.tajawal)
        val spec = buildCertificateSpec(
            studentName = studentName,
            teacherName = teacherName,
            halqahName = halqahName,
            certificateType = certificateType,
            achievedPortion = achievedPortion,
            masteryPercent = masteryPercent,
            nowMillis = nowMillis
        )
        val dateText = spec.dateText
        val safeStudent = spec.studentName
        val safeTeacher = spec.teacherName
        val safeHalqah = spec.halqahName
        val safePortion = spec.achievedPortion
        val safeMastery = spec.masteryPercent

        val pdf = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas

            // Warm parchment backdrop
            canvas.drawColor(PARCHMENT)

            // Outer emerald border
            val outerStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = EMERALD_DARK
                style = Paint.Style.STROKE
                strokeWidth = 10f
            }
            canvas.drawRect(22f, 22f, PAGE_WIDTH - 22f, PAGE_HEIGHT - 22f, outerStroke)

            // Middle antique gold frame
            val goldStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = GOLD
                style = Paint.Style.STROKE
                strokeWidth = 2.6f
            }
            canvas.drawRect(36f, 36f, PAGE_WIDTH - 36f, PAGE_HEIGHT - 36f, goldStroke)

            // Inner delicate emerald frame
            val innerStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = EMERALD_DARK
                style = Paint.Style.STROKE
                strokeWidth = 1.2f
            }
            canvas.drawRect(44f, 44f, PAGE_WIDTH - 44f, PAGE_HEIGHT - 44f, innerStroke)

            // Four corner Islamic Rub el Hizb rosettes
            val corners = listOf(
                62f to 62f,
                (PAGE_WIDTH - 62f) to 62f,
                62f to (PAGE_HEIGHT - 62f),
                (PAGE_WIDTH - 62f) to (PAGE_HEIGHT - 62f)
            )
            corners.forEach { (cx, cy) ->
                val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PARCHMENT }
                canvas.drawCircle(cx, cy, 24f, badgeBg)
                PdfReportGenerator.drawEightPointStar(canvas, cx, cy, 18f, GOLD)
            }

            // Subtle geometric watermark star behind student name
            PdfReportGenerator.drawEightPointStar(
                canvas,
                PAGE_WIDTH / 2f,
                PAGE_HEIGHT / 2f,
                140f,
                GOLD_LIGHT,
                alpha = 32
            )

            val centerX = PAGE_WIDTH / 2f

            // Bismillah line
            val bismillahPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = EMERALD_DARK
                textSize = 18f
                typeface = Typeface.create(displayFont, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("بِسْمِ اللَّهِ الرَّحْمَنِ الرَّحِيمِ", centerX, 108f, bismillahPaint)

            // Halqah badge
            val halqahPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = INK_MUTED
                textSize = 13f
                typeface = bodyFont
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(safeHalqah, centerX, 134f, halqahPaint)

            // Certificate main title ribbon
            val ribbonRect = RectF(centerX - 210f, 150f, centerX + 210f, 206f)
            val ribbonBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = EMERALD_DARK }
            canvas.drawRoundRect(ribbonRect, 28f, 28f, ribbonBg)
            val ribbonBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = GOLD
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }
            canvas.drawRoundRect(ribbonRect, 28f, 28f, ribbonBorder)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 27f
                typeface = Typeface.create(displayFont, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(certificateType.labelAr, centerX, 187f, titlePaint)

            // Intro text
            val introPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = INK_DARK
                textSize = 15f
                typeface = bodyFont
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("تشهد إدارة الحلقة بأن الطالب / الابن", centerX, 244f, introPaint)

            // Student name
            val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = EMERALD_DARK
                textSize = 36f
                typeface = Typeface.create(displayFont, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(safeStudent, centerX, 294f, namePaint)

            // Gold underline under student name
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = GOLD
                strokeWidth = 1.8f
            }
            canvas.drawLine(centerX - 180f, 308f, centerX + 180f, 308f, linePaint)

            // Description & achieved portion
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = INK_DARK
                textSize = 14.5f
                typeface = bodyFont
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(certificateType.subtitleAr, centerX, 342f, bodyPaint)

            val portionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = GOLD
                textSize = 20f
                typeface = Typeface.create(displayFont, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("المقدار المُنجز: $safePortion", centerX, 376f, portionPaint)

            // Mastery pill
            val pillRect = RectF(centerX - 105f, 396f, centerX + 105f, 430f)
            val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = EMERALD_SOFT }
            canvas.drawRoundRect(pillRect, 17f, 17f, pillBg)
            val pillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = EMERALD_DARK
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            canvas.drawRoundRect(pillRect, 17f, 17f, pillStroke)

            val masteryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = EMERALD_DARK
                textSize = 13.5f
                typeface = Typeface.create(bodyFont, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("درجة الإتقان: $safeMastery%", centerX, 418f, masteryPaint)

            // Closing blessing
            val blessPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = INK_MUTED
                textSize = 12.5f
                typeface = bodyFont
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("سائلين الله له دوام التوفيق والثبات والبركة في القرآن الكريم", centerX, 456f, blessPaint)

            // Signature & date row
            val sigLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = INK_MUTED
                textSize = 12f
                typeface = bodyFont
                textAlign = Paint.Align.CENTER
            }
            val sigValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = EMERALD_DARK
                textSize = 15f
                typeface = Typeface.create(displayFont, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }

            // Right block: Teacher signature
            val sigX = PAGE_WIDTH - 190f
            canvas.drawText("توقيع المعلم / المشرف", sigX, 492f, sigLabelPaint)
            canvas.drawText(safeTeacher, sigX, 514f, sigValuePaint)
            canvas.drawLine(sigX - 90f, 526f, sigX + 90f, 526f, linePaint)

            // Left block: Date
            val dateX = 190f
            canvas.drawText("تاريخ الإصدار", dateX, 492f, sigLabelPaint)
            canvas.drawText(dateText, dateX, 514f, sigValuePaint)
            canvas.drawLine(dateX - 80f, 526f, dateX + 80f, 526f, linePaint)

            // Center seal
            PdfReportGenerator.drawEightPointStar(canvas, centerX, 506f, 22f, GOLD)
            val sealPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = EMERALD_DARK
                textSize = 8f
                typeface = Typeface.create(bodyFont, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("مُعين", centerX, 509f, sealPaint)

            pdf.finishPage(page)

            FileOutputStream(outputFile).use { fos ->
                pdf.writeTo(fos)
            }
        } finally {
            pdf.close()
        }

        return outputFile
    }
}
