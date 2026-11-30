package dev.andre.nutritionist.android.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import dev.andre.nutritionist.presentation.export.DiaryReportDocument
import dev.andre.nutritionist.presentation.export.ReportChart
import dev.andre.nutritionist.presentation.export.ReportColumn
import dev.andre.nutritionist.presentation.export.ReportTable
import dev.andre.nutritionist.presentation.export.ReportTile
import java.io.OutputStream

private const val PAGE_WIDTH = 595
private const val PAGE_HEIGHT = 842
private const val MARGIN = 40f
private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2
private const val CONTENT_BOTTOM = PAGE_HEIGHT - MARGIN - 14f

private val INK = Color.rgb(24, 29, 36)
private val MUTED = Color.rgb(108, 117, 128)
private val ACCENT = Color.rgb(12, 150, 105)
private val BAR = Color.rgb(170, 180, 192)
private val PANEL = Color.rgb(241, 245, 244)
private val LINE = Color.rgb(222, 227, 232)

/** Печатает отчёт на листах A4: сводка, график калорий и таблицы по дням. */
object DiaryReportPdf {

    fun write(report: DiaryReportDocument, output: OutputStream) {
        val pdf = PdfDocument()
        try {
            ReportPages(pdf).draw(report)
            pdf.writeTo(output)
        } finally {
            pdf.close()
        }
    }
}

private class ReportPages(private val pdf: PdfDocument) {
    // mutable by design: открытый лист, его номер и высота, до которой он заполнен
    private var page: PdfDocument.Page? = null
    private var number = 0
    private var y = MARGIN

    private val canvas: Canvas get() = checkNotNull(page) { "A page must be open" }.canvas

    private val title = text(22f, INK, bold = true)
    private val heading = text(13f, INK, bold = true)
    private val subtitle = text(10.5f, MUTED)
    private val tileValue = text(14f, INK, bold = true)
    private val small = text(8f, MUTED)
    private val cell = text(8.5f, INK)
    private val columnTitle = text(8f, MUTED, bold = true)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    fun draw(report: DiaryReportDocument) {
        startPage()
        header(report)
        tiles(report.tiles)
        chart(report.chart)
        report.tables.forEach(::table)
        paragraph(report.footer)
        finishPage()
    }

    private fun header(report: DiaryReportDocument) {
        box(MARGIN, y, MARGIN + 36f, y + 4f, ACCENT, radius = 2f)
        y += 30f
        canvas.drawText(report.title, MARGIN, y, title)
        y += 18f
        canvas.drawText(fit(report.subtitle, subtitle, CONTENT_WIDTH), MARGIN, y, subtitle)
        y += 16f
    }

    private fun tiles(tiles: List<ReportTile>) {
        val gap = 8f
        val width = (CONTENT_WIDTH - gap * (TILES_IN_ROW - 1)) / TILES_IN_ROW
        tiles.chunked(TILES_IN_ROW).forEach { row ->
            ensure(TILE_HEIGHT)
            row.forEachIndexed { index, tile ->
                val left = MARGIN + index * (width + gap)
                box(left, y, left + width, y + TILE_HEIGHT, PANEL, radius = 8f)
                canvas.drawText(fit(tile.label, small, width - 16f), left + 8f, y + 14f, small)
                canvas.drawText(fit(tile.value, tileValue, width - 16f), left + 8f, y + 33f, tileValue)
                canvas.drawText(fit(tile.note, small, width - 16f), left + 8f, y + 47f, small)
            }
            y += TILE_HEIGHT + gap
        }
        y += 10f
    }

    private fun chart(chart: ReportChart) {
        if (chart.bars.isEmpty()) return
        ensure(CHART_HEIGHT + 58f)
        y += 12f
        canvas.drawText(chart.title, MARGIN, y, heading)
        y += 12f
        if (chart.caption.isNotEmpty()) canvas.drawText(chart.caption, MARGIN, y, small)
        y += 14f
        val bottom = y + CHART_HEIGHT
        val slot = CONTENT_WIDTH / maxOf(chart.bars.size, MIN_CHART_SLOTS)
        val labelled = chart.bars.size <= MAX_LABELLED_BARS
        val centered = Paint(small).apply { textAlign = Paint.Align.CENTER }
        chart.bars.forEachIndexed { index, bar ->
            val center = MARGIN + slot * index + slot / 2
            val top = bottom - (CHART_HEIGHT - 12f) * bar.fraction.coerceIn(0f, 1f)
            if (bar.fraction > 0f) {
                box(center - slot * 0.32f, top, center + slot * 0.32f, bottom, if (bar.isWithinGoal) ACCENT else BAR, 2f)
            }
            if (labelled) canvas.drawText(bar.valueLabel, center, top - 3f, centered)
            canvas.drawText(bar.label, center, bottom + 11f, centered)
        }
        canvas.drawLine(MARGIN, bottom, MARGIN + CONTENT_WIDTH, bottom, stroke(LINE))
        chart.targetFraction?.let { target ->
            val level = bottom - (CHART_HEIGHT - 12f) * target
            val dashed = stroke(ACCENT).apply { pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f) }
            canvas.drawLine(MARGIN, level, MARGIN + CONTENT_WIDTH, level, dashed)
        }
        y = bottom + 24f
    }

    private fun table(table: ReportTable) {
        if (table.rows.isEmpty()) return
        val total = table.columns.sumOf { it.weight.toDouble() }.toFloat()
        val widths = table.columns.map { CONTENT_WIDTH * it.weight / total }
        val rows = table.rows.map { row -> wrapped(row, table.columns, widths) }
        // Заголовок таблицы не остаётся внизу листа без первой строки.
        ensure(TABLE_HEAD_HEIGHT + rowHeight(rows.first()))
        tableHead(table, widths, isContinued = false)
        rows.forEach { row ->
            val height = rowHeight(row)
            if (ensure(height)) tableHead(table, widths, isContinued = true)
            var left = MARGIN // mutable by design: левый край очередной ячейки
            row.forEachIndexed { index, lines ->
                lines.forEachIndexed { line, value ->
                    drawCell(value, table.columns[index], left, widths[index], y + 11f + line * LINE_HEIGHT, cell)
                }
                left += widths[index]
            }
            y += height
            canvas.drawLine(MARGIN, y, MARGIN + CONTENT_WIDTH, y, stroke(LINE))
        }
        y += 8f
    }

    private fun tableHead(table: ReportTable, widths: List<Float>, isContinued: Boolean) {
        y += 14f
        val name = if (isContinued) "${table.title} (продолжение)" else table.title
        canvas.drawText(name, MARGIN, y, heading)
        y += 12f
        if (table.summary.isNotEmpty() && !isContinued) canvas.drawText(table.summary, MARGIN, y, small)
        y += 6f
        box(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 15f, PANEL, radius = 3f)
        var left = MARGIN // mutable by design: левый край очередной колонки
        table.columns.forEachIndexed { index, column ->
            drawCell(column.title, column, left, widths[index], y + 10.5f, columnTitle)
            left += widths[index]
        }
        y += 15f
    }

    private fun paragraph(value: String) {
        val lines = wrap(value, small, CONTENT_WIDTH, maxLines = 3)
        ensure(lines.size * LINE_HEIGHT + 12f)
        y += 12f
        lines.forEach {
            canvas.drawText(it, MARGIN, y, small)
            y += LINE_HEIGHT
        }
    }

    private fun wrapped(row: List<String>, columns: List<ReportColumn>, widths: List<Float>): List<List<String>> =
        row.mapIndexed { index, value ->
            val width = widths[index] - CELL_PADDING * 2
            if (columns[index].isNumeric) listOf(fit(value, cell, width)) else wrap(value, cell, width, maxLines = 3)
        }

    private fun rowHeight(row: List<List<String>>): Float = row.maxOf { it.size } * LINE_HEIGHT + 5f

    private fun drawCell(value: String, column: ReportColumn, left: Float, width: Float, baseline: Float, paint: Paint) {
        if (column.isNumeric) {
            val right = Paint(paint).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText(value, left + width - CELL_PADDING, baseline, right)
        } else {
            canvas.drawText(value, left + CELL_PADDING, baseline, paint)
        }
    }

    /** Переносит по словам; не поместившееся в последнюю строку обрезается многоточием. */
    private fun wrap(value: String, paint: Paint, width: Float, maxLines: Int): List<String> {
        val lines = mutableListOf<String>()
        var rest = value.trim() // mutable by design: ещё не напечатанный остаток
        while (rest.isNotEmpty() && lines.size < maxLines - 1) {
            val fits = paint.breakText(rest, true, width, null).coerceAtLeast(1)
            if (fits >= rest.length) break
            val space = rest.lastIndexOf(' ', fits)
            val cut = if (space > 0) space else fits
            lines.add(rest.substring(0, cut).trimEnd())
            rest = rest.substring(cut).trimStart()
        }
        lines.add(fit(rest, paint, width))
        return lines
    }

    private fun fit(value: String, paint: Paint, width: Float): String {
        if (paint.measureText(value) <= width) return value
        val fits = paint.breakText(value, true, width - paint.measureText("…"), null)
        return value.take(fits).trimEnd() + "…"
    }

    /** true — места не хватило и начат новый лист. */
    private fun ensure(height: Float): Boolean {
        if (y + height <= CONTENT_BOTTOM) return false
        finishPage()
        startPage()
        return true
    }

    private fun startPage() {
        number += 1
        page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, number).create())
        y = MARGIN
    }

    private fun finishPage() {
        val open = page ?: return
        val right = Paint(small).apply { textAlign = Paint.Align.RIGHT }
        open.canvas.drawText(number.toString(), PAGE_WIDTH - MARGIN, PAGE_HEIGHT - MARGIN / 2, right)
        pdf.finishPage(open)
        page = null
    }

    private fun box(left: Float, top: Float, right: Float, bottom: Float, color: Int, radius: Float) {
        fill.color = color
        canvas.drawRoundRect(RectF(left, top, right, bottom), radius, radius, fill)
    }

    private fun stroke(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = 0.8f
    }

    private fun text(size: Float, color: Int, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private companion object {
        const val TILES_IN_ROW = 3
        const val TILE_HEIGHT = 56f
        const val CHART_HEIGHT = 112f
        const val MIN_CHART_SLOTS = 10
        const val MAX_LABELLED_BARS = 14
        const val TABLE_HEAD_HEIGHT = 47f
        const val LINE_HEIGHT = 11f
        const val CELL_PADDING = 3f
    }
}
