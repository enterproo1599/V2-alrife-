package com.example.services

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.model.AssetRecord
import com.example.domain.model.ChainageEngine
import com.example.domain.model.CompanyProgressSummary
import com.example.domain.model.DigitPreference
import com.example.domain.model.ProjectRecord
import com.example.domain.model.WorkItemSpec
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates native A4 Landscape (842x595 pt) Arabic RTL Engineering Executive Progress PDF Reports
 * using embedded Cairo/Amiri fonts and sharing safely via FileProvider.
 */
object PdfReportExporter {

    fun exportExecutivePdf(
        context: Context,
        project: ProjectRecord,
        assets: List<AssetRecord>,
        summaries: List<CompanyProgressSummary>,
        overallPercent: Double,
        workItems: List<WorkItemSpec>,
        digitPref: DigitPreference,
        footerNote: String = ""
    ): Uri {
        val pageWidth = 842
        val pageHeight = 595
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val cairoFont = runCatching { ResourcesCompat.getFont(context, R.font.cairo) }.getOrNull() ?: Typeface.DEFAULT
        val amiriFont = runCatching { ResourcesCompat.getFont(context, R.font.amiri) }.getOrNull() ?: Typeface.SERIF

        drawExecutivePage(
            canvas = canvas,
            w = pageWidth.toFloat(),
            h = pageHeight.toFloat(),
            cairo = cairoFont,
            amiri = amiriFont,
            project = project,
            assets = assets,
            summaries = summaries,
            overallPercent = overallPercent,
            workItems = workItems.ifEmpty { ChainageEngine.DEFAULT_ROAD_WORK_ITEMS }.take(6),
            digitPref = digitPref,
            footerNote = footerNote
        )
        doc.finishPage(page)

        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val fileName = "Executive_Progress_${System.currentTimeMillis()}.pdf"
        val outFile = File(reportsDir, fileName)
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()

        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }

    private fun drawExecutivePage(
        canvas: Canvas,
        w: Float,
        h: Float,
        cairo: Typeface,
        amiri: Typeface,
        project: ProjectRecord,
        assets: List<AssetRecord>,
        summaries: List<CompanyProgressSummary>,
        overallPercent: Double,
        workItems: List<WorkItemSpec>,
        digitPref: DigitPreference,
        footerNote: String
    ) {
        val bgPaint = Paint().apply { color = Color.parseColor("#FFFFFF") }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Header banner
        val headerPaint = Paint().apply { color = Color.parseColor("#0F172A") }
        canvas.drawRect(24f, 20f, w - 24f, 108f, headerPaint)
        val goldLine = Paint().apply {
            color = Color.parseColor("#D4A344")
            strokeWidth = 3f
        }
        canvas.drawLine(24f, 108f, w - 24f, 108f, goldLine)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FDE68A")
            typeface = Typeface.create(amiri, Typeface.BOLD)
            textSize = 18f
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(cairo, Typeface.NORMAL)
            textSize = 12f
            textAlign = Paint.Align.CENTER
        }
        val sidePaintRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FDE68A")
            typeface = Typeface.create(cairo, Typeface.BOLD)
            textSize = 11f
            textAlign = Paint.Align.RIGHT
        }
        val sidePaintLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            typeface = Typeface.create(cairo, Typeface.BOLD)
            textSize = 11f
            textAlign = Paint.Align.LEFT
        }

        val today = SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date())
        canvas.drawText("الموقف التنفيذي الموزون: ${project.name}", w / 2f, 52f, titlePaint)
        canvas.drawText("حتى تاريخ: ${ChainageEngine.formatDigits(today, digitPref)}  |  عدد الأصول: ${assets.size}", w / 2f, 74f, subPaint)
        canvas.drawText("الاستشاري: ${project.consultantName}", w - 38f, 94f, sidePaintRight)
        canvas.drawText("الجهة المالكة: ${project.clientName}", 38f, 94f, sidePaintLeft)

        // KPI Summary Bar
        val kpiBg = Paint().apply { color = Color.parseColor("#F8F6F1") }
        val kpiBorder = Paint().apply {
            color = Color.parseColor("#D4A344")
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        val kpiRect = RectF(24f, 120f, w - 24f, 162f)
        canvas.drawRoundRect(kpiRect, 10f, 10f, kpiBg)
        canvas.drawRoundRect(kpiRect, 10f, 10f, kpiBorder)

        val totalTargetKm = assets.sumOf { it.targetLengthM } / 1000.0
        val kpiText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            typeface = Typeface.create(cairo, Typeface.BOLD)
            textSize = 13f
            textAlign = Paint.Align.CENTER
        }
        val kpiLine = "إجمالي الطول المستهدف: ${ChainageEngine.formatDigits("%.2f".format(Locale.US, totalTargetKm), digitPref)} كم   •   " +
            "النسبة الإجمالية الموزونة: ${ChainageEngine.formatDigits("%.2f%%".format(Locale.US, overallPercent), digitPref)}   •   " +
            "عدد الشركات: ${ChainageEngine.formatDigits(summaries.size.toString(), digitPref)}"
        canvas.drawText(kpiLine, w / 2f, 146f, kpiText)

        // Table Header
        val startY = 178f
        val rowH = 30f
        val leftX = 24f
        val rightX = w - 24f
        val tableW = rightX - leftX

        val colWidths = mutableListOf(90f, 130f, 80f) // % weighted | company | target m
        val remW = tableW - colWidths.sum()
        val perItemW = if (workItems.isNotEmpty()) remW / workItems.size else remW
        workItems.forEach { _ -> colWidths.add(perItemW) }

        val thPaint = Paint().apply { color = Color.parseColor("#1E293B") }
        val thText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FDE68A")
            typeface = Typeface.create(cairo, Typeface.BOLD)
            textSize = 10.5f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawRect(leftX, startY, rightX, startY + rowH, thPaint)

        // Columns drawn Right-to-Left visually: Company | Target M | Work Items... | Weighted %
        var cursorR = rightX
        val cols = listOf(
            "الشركة" to 130f,
            "المستهدف (م)" to 80f
        ) + workItems.map { it.labelAr.take(14) to perItemW } + listOf(
            "الإجمالي الموزون" to 90f
        )
        for ((title, cw) in cols) {
            val cx = cursorR - cw / 2f
            canvas.drawText(title, cx, startY + 19f, thText)
            cursorR -= cw
        }

        // Data Rows
        val cellPaintEven = Paint().apply { color = Color.parseColor("#FFFFFF") }
        val cellPaintOdd = Paint().apply { color = Color.parseColor("#F8FAFC") }
        val gridPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val cellText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            typeface = Typeface.create(cairo, Typeface.NORMAL)
            textSize = 10.5f
            textAlign = Paint.Align.CENTER
        }
        val cellBold = Paint(cellText).apply {
            typeface = Typeface.create(cairo, Typeface.BOLD)
            color = Color.parseColor("#059669")
        }

        var y = startY + rowH
        summaries.take(10).forEachIndexed { idx, s ->
            canvas.drawRect(leftX, y, rightX, y + rowH, if (idx % 2 == 0) cellPaintEven else cellPaintOdd)
            canvas.drawRect(leftX, y, rightX, y + rowH, gridPaint)
            var r = rightX
            val rowVals = listOf(
                s.companyName to 130f,
                ChainageEngine.formatDigits(s.totalTargetMeters.toString(), digitPref) to 80f
            ) + workItems.map { item ->
                val cov = s.coveredByWorkItemMeters[item.key] ?: 0L
                ChainageEngine.formatDigits("${cov}م", digitPref) to perItemW
            } + listOf(
                ChainageEngine.formatDigits("%.2f%%".format(Locale.US, s.weightedPercent), digitPref) to 90f
            )
            rowVals.forEachIndexed { ci, (v, cw) ->
                canvas.drawLine(r - cw, y, r - cw, y + rowH, gridPaint)
                canvas.drawText(v, r - cw / 2f, y + 19f, if (ci == rowVals.lastIndex) cellBold else cellText)
                r -= cw
            }
            y += rowH
        }

        // Footer Branding & Note
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            typeface = Typeface.create(cairo, Typeface.BOLD)
            textSize = 10.5f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawLine(24f, h - 42f, w - 24f, h - 42f, goldLine)
        val noteSuffix = if (footerNote.isNotBlank()) "  •  $footerNote" else ""
        canvas.drawText(
            "${project.engineerCredit}  •  هاتف: ${ChainageEngine.formatDigits(project.contactPhone, digitPref)}$noteSuffix",
            w / 2f,
            h - 22f,
            footerPaint
        )
    }
}
