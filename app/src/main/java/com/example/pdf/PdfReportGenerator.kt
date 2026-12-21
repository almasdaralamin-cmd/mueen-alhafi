package com.example.pdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.PersonWithStats
import com.example.domain.MasteryCalculator
import java.io.File
import java.io.FileOutputStream

/**
 * Generates an offline, RTL-formatted A4 PDF report summarizing all tracked students/family members.
 */
object PdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 28f

    private val EMERALD_DARK = Color.rgb(15, 81, 50)
    private val EMERALD_SOFT = Color.rgb(216, 239, 227)
    private val GOLD = Color.rgb(176, 137, 42)
    private val PARCHMENT = Color.rgb(252, 250, 245)
    private val INK_DARK = Color.rgb(26, 33, 29)
    private val INK_MUTED = Color.rgb(78, 93, 85)
    private val ROW_ALT = Color.rgb(244, 241, 234)
    private val BORDER_LIGHT = Color.rgb(209, 203, 189)

    data class ReportPagePlan(
        val pageNumber: Int,
        val totalPages: Int,
        val rows: List<PersonWithStats>,
        val averageMastery: Int,
        val totalTodayMem: Int,
        val totalUnresolvedForgetting: Int,
        val teacherName: String,
        val halqahName: String
    )

    /**
     * Pure Kotlin pagination and summary calculator — deterministically testable on JVM.
     */
    fun buildReportPlan(
        teacherName: String,
        halqahName: String,
        persons: List<PersonWithStats>
    ): List<ReportPagePlan> {
        val effectiveTeacher = teacherName.trim().ifBlank { "المشرف العام" }
        val effectiveHalqah = halqahName.trim().ifBlank { "حلقة مُعين الحافظ" }
        val avgMastery = if (persons.isEmpty()) 0 else persons.map { it.masteryPercent }.average().toInt()
        val totalTodayMem = persons.sumOf { it.todayMemDone }
        val totalUnresolved = persons.sumOf { it.unresolvedForgettingCount }

        val rowsPerFirstPage = 13
        val rowsPerNextPage = 20

        val chunks = mutableListOf<List<PersonWithStats>>()
        if (persons.isEmpty()) {
            chunks.add(emptyList())
        } else {
            val firstEnd = minOf(rowsPerFirstPage, persons.size)
            chunks.add(persons.subList(0, firstEnd))
            var idx = firstEnd
            while (idx < persons.size) {
                val end = minOf(idx + rowsPerNextPage, persons.size)
                chunks.add(persons.subList(idx, end))
                idx = end
            }
        }
        return chunks.mapIndexed { idx, chunk ->
            ReportPagePlan(
                pageNumber = idx + 1,
                totalPages = chunks.size,
                rows = chunk,
                averageMastery = avgMastery,
                totalTodayMem = totalTodayMem,
                totalUnresolvedForgetting = totalUnresolved,
                teacherName = effectiveTeacher,
                halqahName = effectiveHalqah
            )
        }
    }

    fun generateReport(
        context: Context,
        teacherName: String,
        halqahName: String,
        persons: List<PersonWithStats>,
        outputDir: File = File(context.cacheDir, "reports"),
        nowMillis: Long = System.currentTimeMillis()
    ): File {
        if (!outputDir.exists()) outputDir.mkdirs()
        val outputFile = File(outputDir, "mueen_report_${nowMillis}.pdf")

        val bodyFont = loadFontSafe(context, R.font.tajawal)
        val displayFont = loadFontSafe(context, R.font.amiri)
        val dateText = MasteryCalculator.formatArabicDate(nowMillis)
        val plan = buildReportPlan(teacherName, halqahName, persons)

        val pdf = PdfDocument()
        try {
            val tableRight = PAGE_WIDTH - MARGIN
            val tableLeft = MARGIN
            val contentWidth = tableRight - tableLeft

            val colWidths = floatArrayOf(116f, 60f, 60f, 52f, 56f, contentWidth - 344f)
            val headers = arrayOf("الاسم", "الحفظ", "المراجعة", "الإتقان", "السلسلة", "مواضع النسيان")

            plan.forEach { pagePlan ->
                val pageIndex = pagePlan.pageNumber - 1
                val chunk = pagePlan.rows
                val effectiveTeacher = pagePlan.teacherName
                val effectiveHalqah = pagePlan.halqahName
                val totalPagesCount = pagePlan.totalPages
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pagePlan.pageNumber).create()
                val page = pdf.startPage(pageInfo)
                val canvas = page.canvas

                // Background
                canvas.drawColor(PARCHMENT)

                // Outer subtle border
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = GOLD
                    style = Paint.Style.STROKE
                    strokeWidth = 1.2f
                }
                canvas.drawRect(14f, 14f, PAGE_WIDTH - 14f, PAGE_HEIGHT - 14f, borderPaint)

                var y = if (pageIndex == 0) {
                    drawFirstPageHeader(
                        canvas = canvas,
                        displayFont = displayFont,
                        bodyFont = bodyFont,
                        halqahName = effectiveHalqah,
                        teacherName = effectiveTeacher,
                        dateText = dateText,
                        persons = persons
                    )
                } else {
                    drawContinuationHeader(
                        canvas = canvas,
                        displayFont = displayFont,
                        halqahName = effectiveHalqah,
                        pageNumber = pageIndex + 1
                    )
                }

                // Table header
                y = drawTableHeader(canvas, bodyFont, tableRight, tableLeft, y, colWidths, headers)

                if (chunk.isEmpty()) {
                    val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = INK_MUTED
                        textSize = 11f
                        typeface = bodyFont
                        textAlign = Paint.Align.CENTER
                    }
                    canvas.drawText(
                        "لا يوجد أشخاص مسجلون حالياً في الحلقة.",
                        PAGE_WIDTH / 2f,
                        y + 28f,
                        emptyPaint
                    )
                } else {
                    chunk.forEachIndexed { rowIdx, person ->
                        val rowHeight = 36f
                        val bgPaint = Paint().apply {
                            color = if (rowIdx % 2 == 1) ROW_ALT else Color.WHITE
                            style = Paint.Style.FILL
                        }
                        canvas.drawRect(tableLeft, y, tableRight, y + rowHeight, bgPaint)

                        val linePaint = Paint().apply {
                            color = BORDER_LIGHT
                            strokeWidth = 0.6f
                        }
                        canvas.drawLine(tableLeft, y + rowHeight, tableRight, y + rowHeight, linePaint)

                        val unresolvedSummary = person.forgettingPoints
                            .filter { !it.resolved }
                            .joinToString("، ") { it.locationText }
                            .ifBlank { "لا توجد مواضع" }

                        val values = arrayOf(
                            "${person.name} (${person.category.labelAr})",
                            "${person.todayMemDone}/${person.dailyMemTarget} ص",
                            "${person.todayRevDone}/${person.dailyRevTarget} ص",
                            "${person.masteryPercent}%",
                            "${person.streakDays} يوم",
                            truncate(unresolvedSummary, 34)
                        )

                        var cellRight = tableRight
                        for (c in values.indices) {
                            val w = colWidths[c]
                            val cellLeft = cellRight - w
                            val isMastery = c == 3
                            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = if (isMastery) EMERALD_DARK else INK_DARK
                                textSize = if (c == 0) 9.2f else 8.8f
                                typeface = Typeface.create(bodyFont, if (isMastery || c == 0) Typeface.BOLD else Typeface.NORMAL)
                                textAlign = if (c == 0 || c == 5) Paint.Align.RIGHT else Paint.Align.CENTER
                            }
                            val textX = if (c == 0 || c == 5) cellRight - 6f else (cellLeft + cellRight) / 2f
                            canvas.drawText(truncate(values[c], if (c == 0) 24 else 36), textX, y + 22f, textPaint)

                            // Vertical separator
                            if (c < values.lastIndex) {
                                canvas.drawLine(cellLeft, y, cellLeft, y + rowHeight, linePaint)
                            }
                            cellRight = cellLeft
                        }
                        y += rowHeight
                    }
                }

                // Footer
                drawFooter(canvas, bodyFont, dateText, pageIndex + 1, totalPagesCount)
                pdf.finishPage(page)
            }

            FileOutputStream(outputFile).use { fos ->
                pdf.writeTo(fos)
            }
        } finally {
            pdf.close()
        }

        return outputFile
    }

    private fun drawFirstPageHeader(
        canvas: Canvas,
        displayFont: Typeface,
        bodyFont: Typeface,
        halqahName: String,
        teacherName: String,
        dateText: String,
        persons: List<PersonWithStats>
    ): Float {
        // Emerald Banner
        val bannerRect = RectF(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, 128f)
        val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = EMERALD_DARK
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(bannerRect, 10f, 10f, bannerPaint)

        // Gold accent strip
        val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD }
        canvas.drawRect(MARGIN + 18f, 120f, PAGE_WIDTH - MARGIN - 18f, 123f, goldPaint)

        // Decorative star left
        drawEightPointStar(canvas, MARGIN + 40f, 76f, 20f, GOLD, alpha = 80)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 22f
            typeface = Typeface.create(displayFont, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("تقرير متابعة الحفظ والمراجعة", PAGE_WIDTH - MARGIN - 20f, 64f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(225, 238, 230)
            textSize = 11f
            typeface = bodyFont
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("$halqahName  |  المعلم / المشرف: $teacherName", PAGE_WIDTH - MARGIN - 20f, 88f, subPaint)
        canvas.drawText("تاريخ التقرير: $dateText  —  صادر عن تطبيق مُعين الحافظ", PAGE_WIDTH - MARGIN - 20f, 108f, subPaint)

        // KPI Summary Cards
        val avgMastery = if (persons.isEmpty()) 0 else persons.map { it.masteryPercent }.average().toInt()
        val totalTodayMem = persons.sumOf { it.todayMemDone }
        val totalUnresolved = persons.sumOf { it.unresolvedForgettingCount }

        val kpis = listOf(
            "عدد الأشخاص" to "${persons.size}",
            "متوسط الإتقان" to "$avgMastery%",
            "صفحات الحفظ اليوم" to "$totalTodayMem",
            "مواضع للمراجعة" to "$totalUnresolved"
        )

        val gap = 10f
        val totalW = PAGE_WIDTH - 2 * MARGIN
        val cardW = (totalW - gap * 3) / 4f
        val cardTop = 142f
        val cardBottom = 198f

        kpis.forEachIndexed { idx, (label, value) ->
            val right = PAGE_WIDTH - MARGIN - idx * (cardW + gap)
            val left = right - cardW
            val rect = RectF(left, cardTop, right, cardBottom)
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 1) EMERALD_SOFT else Color.WHITE
            }
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = BORDER_LIGHT
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            canvas.drawRoundRect(rect, 8f, 8f, bg)
            canvas.drawRoundRect(rect, 8f, 8f, stroke)

            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = EMERALD_DARK
                textSize = 18f
                typeface = Typeface.create(bodyFont, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = INK_MUTED
                textSize = 9f
                typeface = bodyFont
                textAlign = Paint.Align.CENTER
            }
            val cx = (left + right) / 2f
            canvas.drawText(value, cx, cardTop + 28f, valuePaint)
            canvas.drawText(label, cx, cardTop + 46f, labelPaint)
        }

        return 216f
    }

    private fun drawContinuationHeader(
        canvas: Canvas,
        displayFont: Typeface,
        halqahName: String,
        pageNumber: Int
    ): Float {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = EMERALD_DARK
            textSize = 13f
            typeface = Typeface.create(displayFont, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("تابع تقرير: $halqahName (صفحة $pageNumber)", PAGE_WIDTH - MARGIN, 48f, paint)
        return 62f
    }

    private fun drawTableHeader(
        canvas: Canvas,
        bodyFont: Typeface,
        tableRight: Float,
        tableLeft: Float,
        y: Float,
        colWidths: FloatArray,
        headers: Array<String>
    ): Float {
        val headerHeight = 28f
        val bg = Paint().apply { color = EMERALD_DARK }
        canvas.drawRect(tableLeft, y, tableRight, y + headerHeight, bg)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(bodyFont, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        var cellRight = tableRight
        for (i in headers.indices) {
            val w = colWidths[i]
            val cx = cellRight - w / 2f
            canvas.drawText(headers[i], cx, y + 18f, textPaint)
            cellRight -= w
        }
        return y + headerHeight
    }

    private fun drawFooter(
        canvas: Canvas,
        bodyFont: Typeface,
        dateText: String,
        pageNumber: Int,
        totalPages: Int
    ) {
        val linePaint = Paint().apply {
            color = BORDER_LIGHT
            strokeWidth = 0.7f
        }
        canvas.drawLine(MARGIN, PAGE_HEIGHT - 36f, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 36f, linePaint)

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK_MUTED
            textSize = 8.5f
            typeface = bodyFont
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("مُعين الحافظ — تقرير محلي (Offline)  |  $dateText", PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 22f, footerPaint)

        val pagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK_MUTED
            textSize = 8.5f
            typeface = bodyFont
            textAlign = Paint.Align.LEFT
        }
        canvas.drawText("صفحة $pageNumber من $totalPages", MARGIN, PAGE_HEIGHT - 22f, pagePaint)
    }

    internal fun drawEightPointStar(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        color: Int,
        alpha: Int = 255
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.alpha = alpha
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }
        val half = radius * 0.72f
        canvas.drawRect(cx - half, cy - half, cx + half, cy + half, paint)
        canvas.save()
        canvas.rotate(45f, cx, cy)
        canvas.drawRect(cx - half, cy - half, cx + half, cy + half, paint)
        canvas.restore()
        val inner = Path().apply {
            addCircle(cx, cy, radius * 0.25f, Path.Direction.CW)
        }
        canvas.drawPath(inner, paint)
    }

    private fun truncate(text: String, maxLen: Int): String =
        if (text.length <= maxLen) text else text.take(maxLen - 1) + "…"

    internal fun loadFontSafe(context: Context, fontRes: Int): Typeface =
        runCatching { ResourcesCompat.getFont(context, fontRes) }.getOrNull() ?: Typeface.DEFAULT
}
