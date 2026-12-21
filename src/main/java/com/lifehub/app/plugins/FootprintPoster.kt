package com.lifehub.app.plugins

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import java.io.ByteArrayOutputStream
import java.util.Locale

/** 足迹海报展示所需的统计快照，与存储层解耦，便于单测。 */
internal data class FootprintStats(
    val litProvinceCount: Int,
    val litCityCount: Int,
    val litCountyCount: Int,
    val totalProvinceCount: Int,
    val totalCityCount: Int,
    val totalCountyCount: Int,
    val progressRatio: Float,
    val fiveStarCount: Int,
    val reviewCount: Int,
    val recentRegion: String,
    val generatedDate: String,
)

/**
 * 用 Android Canvas 绘制一张足迹总结海报（PNG）。
 * 固定使用浅色主题，与导出的中国地图保持同一套配色，保证在深色/浅色宿主下都清晰。
 */
internal object FootprintPoster {

    private const val WIDTH = 1080
    private const val HEIGHT = 1440

    private val COLOR_BG = Color.rgb(243, 247, 245)
    private val COLOR_CARD = Color.WHITE
    private val COLOR_TITLE = Color.rgb(31, 61, 50)
    private val COLOR_BODY = Color.rgb(96, 115, 106)
    private val COLOR_ACCENT = Color.rgb(75, 155, 120)
    private val COLOR_ACCENT_SOFT = Color.rgb(216, 235, 226)
    private val COLOR_TRACK = Color.rgb(226, 238, 232)
    private val COLOR_LINE = Color.rgb(203, 220, 211)

    fun render(stats: FootprintStats): ByteArray {
        val bitmap = createBitmap(WIDTH, HEIGHT)
        val canvas = Canvas(bitmap)
        canvas.drawColor(COLOR_BG)

        drawHeader(canvas)
        drawProgressCard(canvas, stats)
        drawStatsRow(canvas, stats)
        drawRecentCard(canvas, stats)
        drawFooter(canvas, stats)

        return ByteArrayOutputStream().use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            bitmap.recycle()
            stream.toByteArray()
        }
    }

    private fun drawHeader(canvas: Canvas) {
        val dotPaint = fillPaint(COLOR_ACCENT_SOFT)
        canvas.drawCircle(948f, 150f, 190f, fillPaint(Color.rgb(234, 244, 239)))
        canvas.drawCircle(1020f, 70f, 110f, fillPaint(Color.rgb(225, 239, 232)))
        canvas.drawCircle(84f, 116f, 12f, dotPaint)

        canvas.drawText("旅迹 · LIFEHUB", 112f, 128f, textPaint(30f, COLOR_ACCENT, bold = true))
        canvas.drawText("我的旅行足迹", 72f, 232f, textPaint(72f, COLOR_TITLE, bold = true))
        canvas.drawText("一步一步，点亮中国", 72f, 292f, textPaint(32f, COLOR_BODY))
    }

    private fun drawProgressCard(canvas: Canvas, stats: FootprintStats) {
        val card = RectF(72f, 350f, 1008f, 760f)
        canvas.drawRoundRect(card, 40f, 40f, fillPaint(COLOR_CARD))
        canvas.drawRoundRect(card, 40f, 40f, strokePaint(COLOR_LINE, 2f))

        val percent = (stats.progressRatio.coerceIn(0f, 1f) * 100f)
        val percentText = if (percent >= 100f) {
            "100%"
        } else {
            String.format(Locale.US, "%.1f%%", percent)
        }
        canvas.drawText("全国点亮进度", 116f, 438f, textPaint(30f, COLOR_BODY))
        canvas.drawText(percentText, 112f, 566f, textPaint(108f, COLOR_TITLE, bold = true))

        val detail = if (stats.totalCountyCount > 0) {
            "已点亮 ${stats.litCountyCount} / ${stats.totalCountyCount} 个区县"
        } else {
            "已点亮 ${stats.litCountyCount} 个区县"
        }
        canvas.drawText(detail, 116f, 626f, textPaint(28f, COLOR_BODY))

        val track = RectF(116f, 668f, 964f, 694f)
        canvas.drawRoundRect(track, 13f, 13f, fillPaint(COLOR_TRACK))
        val ratio = stats.progressRatio.coerceIn(0f, 1f)
        if (ratio > 0f) {
            val fill = RectF(116f, 668f, 116f + 848f * ratio, 694f)
            canvas.drawRoundRect(fill, 13f, 13f, fillPaint(COLOR_ACCENT))
        }
        canvas.drawText(
            "全国共 ${stats.totalProvinceCount} 个省级、${stats.totalCityCount} 个地级区域",
            116f,
            734f,
            textPaint(24f, COLOR_BODY),
        )
    }

    private fun drawStatsRow(canvas: Canvas, stats: FootprintStats) {
        val items = listOf(
            "去过的省份" to stats.litProvinceCount.toString(),
            "去过的城市" to stats.litCityCount.toString(),
            "点亮的区县" to stats.litCountyCount.toString(),
            "五星地区" to stats.fiveStarCount.toString(),
        )
        val gap = 18f
        val totalWidth = 936f
        val cardWidth = (totalWidth - gap * (items.size - 1)) / items.size
        items.forEachIndexed { index, (label, value) ->
            val left = 72f + index * (cardWidth + gap)
            val rect = RectF(left, 796f, left + cardWidth, 976f)
            canvas.drawRoundRect(rect, 32f, 32f, fillPaint(COLOR_CARD))
            canvas.drawRoundRect(rect, 32f, 32f, strokePaint(COLOR_LINE, 2f))
            val center = rect.centerX()
            val valuePaint = textPaint(58f, COLOR_TITLE, bold = true).apply {
                textAlign = Paint.Align.CENTER
            }
            val labelPaint = textPaint(25f, COLOR_BODY).apply { textAlign = Paint.Align.CENTER }
            canvas.drawText(value, center, 886f, valuePaint)
            canvas.drawText(label, center, 936f, labelPaint)
        }
    }

    private fun drawRecentCard(canvas: Canvas, stats: FootprintStats) {
        val card = RectF(72f, 1012f, 1008f, 1228f)
        canvas.drawRoundRect(card, 40f, 40f, fillPaint(COLOR_CARD))
        canvas.drawRoundRect(card, 40f, 40f, strokePaint(COLOR_LINE, 2f))
        canvas.drawRoundRect(RectF(112f, 1052f, 120f, 1128f), 4f, 4f, fillPaint(COLOR_ACCENT))

        canvas.drawText("最近点亮", 144f, 1076f, textPaint(26f, COLOR_ACCENT, bold = true))
        val recent = stats.recentRegion.trim().ifBlank { "还没有点亮记录" }
        val display = if (recent.length <= 16) recent else recent.take(16) + "…"
        canvas.drawText(display, 144f, 1140f, textPaint(46f, COLOR_TITLE, bold = true))
        canvas.drawText(
            "旅行评论 ${stats.reviewCount} 条 · 继续记录下一段旅程",
            144f,
            1192f,
            textPaint(26f, COLOR_BODY),
        )
    }

    private fun drawFooter(canvas: Canvas, stats: FootprintStats) {
        canvas.drawRect(72f, 1290f, 1008f, 1292f, fillPaint(COLOR_LINE))
        canvas.drawText("生成日期 ${stats.generatedDate}", 72f, 1352f, textPaint(26f, COLOR_BODY))
        val rightPaint = textPaint(26f, COLOR_BODY).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("LifeHub · 旅迹", 1008f, 1352f, rightPaint)
        canvas.drawText("点亮过的每一处，都是生活的坐标。", 72f, 1400f, textPaint(24f, COLOR_BODY))
    }

    private fun fillPaint(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        this.color = color
    }

    private fun strokePaint(color: Int, width: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        this.color = color
    }

    private fun textPaint(size: Float, color: Int, bold: Boolean = false): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
}
