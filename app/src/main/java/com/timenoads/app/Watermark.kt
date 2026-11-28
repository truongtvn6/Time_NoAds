package com.timenoads.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.graphics.withTranslation
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.US)
private val WEEKDAY_FORMATTER = DateTimeFormatter.ofPattern("EEEE", Locale.forLanguageTag("vi"))

private const val ACCENT_YELLOW = 0xFFFFC107.toInt()
private const val SHADOW_COLOR = 0xB3000000.toInt()

fun drawWatermark(canvas: Canvas, width: Int, height: Int, data: WatermarkData) {
    if (width <= 0 || height <= 0) return

    val base = minOf(width, height).toFloat()
    val margin = base * 0.045f
    val maxWidth = (width - margin * 2f).coerceAtLeast(1f)
    val shadowRadius = base * 0.004f
    val shadowDy = base * 0.002f

    fun Paint.applyShadow() = setShadowLayer(shadowRadius, 0f, shadowDy, SHADOW_COLOR)

    val zdt = Instant.ofEpochMilli(data.timeMillis).atZone(ZoneId.systemDefault())
    val timeText = TIME_FORMATTER.format(zdt)
    val dateText = DATE_FORMATTER.format(zdt)
    val weekdayText = WEEKDAY_FORMATTER.format(zdt)

    val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = base * 0.032f
        applyShadow()
    }

    var cursorY = height - margin

    val loc = data.location
    if (data.showCoords && loc != null) {
        val coordsText = String.format(Locale.US, "%.5f, %.5f", loc.lat, loc.lng)
        val fm = metaPaint.fontMetrics
        val baselineY = cursorY - fm.descent
        canvas.drawText(coordsText, margin, baselineY, metaPaint)
        cursorY = baselineY + fm.ascent - base * 0.01f
    }

    val address = loc?.address?.takeIf { data.showAddress && it.isNotBlank() }
    if (address != null) {
        val addressLayout = StaticLayout.Builder
            .obtain(address, 0, address.length, metaPaint, maxWidth.toInt().coerceAtLeast(1))
            .setMaxLines(2)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setIncludePad(false)
            .build()
        val addressTopY = cursorY - addressLayout.height
        canvas.withTranslation(margin, addressTopY) {
            addressLayout.draw(this)
        }
        cursorY = addressTopY - base * 0.016f
    }

    val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = base * 0.115f
        typeface = Typeface.DEFAULT_BOLD
        applyShadow()
    }
    val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = base * 0.038f
        typeface = Typeface.DEFAULT_BOLD
        applyShadow()
    }
    val weekdayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = base * 0.034f
        applyShadow()
    }
    val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ACCENT_YELLOW
        applyShadow()
    }

    val timeBounds = Rect()
    timePaint.getTextBounds(timeText, 0, timeText.length, timeBounds)
    val timeVisualHeight = (timeBounds.bottom - timeBounds.top).toFloat().coerceAtLeast(1f)

    val dateFm = datePaint.fontMetrics
    val weekdayFm = weekdayPaint.fontMetrics
    val dateHeight = dateFm.descent - dateFm.ascent
    val weekdayHeight = weekdayFm.descent - weekdayFm.ascent
    val rightLineGap = base * 0.004f
    val rightHeight = dateHeight + rightLineGap + weekdayHeight

    val rowHeight = maxOf(timeVisualHeight, rightHeight)
    val rowTopY = (cursorY - rowHeight).coerceAtLeast(0f)
    val rowCenterY = rowTopY + rowHeight / 2f

    val timeBaselineY = rowCenterY - (timeBounds.top + timeBounds.bottom) / 2f
    val timeX = margin - timeBounds.left
    canvas.drawText(timeText, timeX, timeBaselineY, timePaint)

    val barGap = base * 0.022f
    val barWidth = (base * 0.009f).coerceAtLeast(2f)
    val barX = margin + timeBounds.width() + barGap
    canvas.drawRect(barX, rowTopY, barX + barWidth, rowTopY + rowHeight, barPaint)

    val rightX = barX + barWidth + barGap
    val rightTopY = rowCenterY - rightHeight / 2f
    val dateBaselineY = rightTopY - dateFm.ascent
    val weekdayBaselineY = rightTopY + dateHeight + rightLineGap - weekdayFm.ascent
    canvas.drawText(dateText, rightX, dateBaselineY, datePaint)
    canvas.drawText(weekdayText, rightX, weekdayBaselineY, weekdayPaint)
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun WatermarkPreview() {
    val sampleData = WatermarkData(
        timeMillis = 1795851300000L,
        location = LocationInfo(
            lat = 10.77689,
            lng = 106.70098,
            address = "72 Lê Thánh Tôn, Phường Bến Nghé, Quận 1, Thành phố Hồ Chí Minh, Việt Nam",
        ),
        showAddress = true,
        showCoords = true,
    )
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .background(ComposeColor(0xFF666666)),
    ) {
        drawIntoCanvas {
            drawWatermark(
                canvas = it.nativeCanvas,
                width = size.width.toInt(),
                height = size.height.toInt(),
                data = sampleData,
            )
        }
    }
}

