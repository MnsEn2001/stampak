package dev.orqen.stampak

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * วาดตราประทับลงภาพใหม่ทุกครั้งจากภาพต้นฉบับและข้อมูลที่แก้ไข
 * ไม่มีการลบหรือเขียนทับภาพเดิม และไม่มีการใช้ภาพแผนที่ตัวอย่าง
 */
object StampBitmapRenderer {
    fun render(
        context: Context,
        model: StampModel,
        source: Bitmap?,
        width: Int,
        height: Int,
        language: AppLanguage = AppLanguage.TH,
        cacheOnlyMap: Boolean = false
    ): Bitmap {
        val safeW = width.coerceAtLeast(1)
        val safeH = height.coerceAtLeast(1)
        val output = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        if (source != null) {
            canvas.drawBitmap(
                source,
                null,
                RectF(0f, 0f, safeW.toFloat(), safeH.toFloat()),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
        }
        drawStamp(context, canvas, model, safeW.toFloat(), safeH.toFloat(), language, cacheOnlyMap)
        return output
    }

    fun renderOverlay(
        context: Context,
        model: StampModel,
        base: Bitmap?,
        language: AppLanguage = AppLanguage.TH
    ): Bitmap {
        val w = base?.width ?: 1200
        val h = base?.height ?: 1600
        return render(context, model, base, w, h, language)
    }

    private fun drawStamp(
        context: Context,
        canvas: Canvas,
        model: StampModel,
        w: Float,
        h: Float,
        language: AppLanguage,
        cacheOnlyMap: Boolean
    ) {
        val layout = StampLayoutCalculator.compute(model, w, h, language)
        val unit = layout.unit
        val pad = layout.pad
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = typefaceFor(model.font)
        }
        val accent = Color.rgb(
            Color.red(model.accentArgb.toInt()),
            Color.green(model.accentArgb.toInt()),
            Color.blue(model.accentArgb.toInt())
        )
        val textColor = model.customTextColor?.let { it.toInt() } ?: Color.WHITE
        textPaint.color = textColor

        layout.mapBox?.let { mapBox ->
            drawMap(
                context = context,
                canvas = canvas,
                model = model,
                rect = RectF(mapBox.left, mapBox.top, mapBox.right, mapBox.bottom),
                unit = unit,
                language = language,
                cacheOnlyMap = cacheOnlyMap
            )
        }

        val box = RectF(
            layout.dockBox.left,
            layout.dockBox.top,
            layout.dockBox.right,
            layout.dockBox.bottom
        )
        if (model.showPanelBackground) {
            val panelAlpha = (model.panelOpacity.coerceIn(0f, 1f) * 255).toInt()
            val panel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = backgroundColor(model.cardTheme, panelAlpha)
            }
            val radius = StampMetrics.PANEL_RADIUS * unit
            canvas.drawRoundRect(box, radius, radius, panel)
            // เส้นขอบบางโทนสีแบรนด์ + แถบเน้นด้านบน ให้แผงข้อมูลดูตั้งใจและอ่านง่ายขึ้น
            val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                style = Paint.Style.STROKE
                strokeWidth = 2.5f * unit
                alpha = 120
            }
            canvas.drawRoundRect(box, radius, radius, border)
            val stripe = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                alpha = 220
            }
            // แถบเน้นสีแบรนด์วางชิดขอบซ้ายในระยะขอบนอกเนื้อหา ไม่ทับตัวอักษร
            val stripeInset = 4f * unit
            val stripeHeight = (box.height() * 0.34f).coerceAtLeast(36f * unit)
            canvas.drawRoundRect(
                RectF(
                    box.left + stripeInset,
                    box.top + stripeInset * 2f,
                    box.left + stripeInset + 3f * unit,
                    box.top + stripeInset * 2f + stripeHeight
                ),
                1.5f * unit,
                1.5f * unit,
                stripe
            )
        }

        val fitScale = layout.fitScale
        val hasHeader = layout.hasHeader
        val headerBaselineY = layout.headerBaselineY
        var y = layout.dockBox.top + layout.headerAdvance
        val left = layout.contentLeft
        val maxTextWidth = layout.maxTextWidth

        if (hasHeader) {
            val hasDate = model.showDate && model.dateText.isNotBlank()
            val hasWeekday = model.weekdayText.isNotBlank()
            val hasRightHeader = hasDate || hasWeekday
            val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = StampMetrics.TIME_SIZE * unit * fitScale
                typeface = Typeface.create(typefaceFor(model.font), Typeface.BOLD)
                alpha = (model.opacity.coerceIn(0.2f, 1f) * 255).toInt()
            }
            val timeCap = maxTextWidth * if (hasRightHeader) 0.56f else 1f
            timePaint.textSize = fittedTextSize(model.timeText, timePaint, timeCap, 0.58f)
            val time = fitText(model.timeText, timePaint, timeCap)
            canvas.drawText(time, left, headerBaselineY, timePaint)
            val dividerX = if (hasRightHeader) {
                left + maxTextWidth * 0.585f
            } else {
                left + timePaint.measureText(time) + 12f * unit * fitScale
            }
            val dividerTop = headerBaselineY - timePaint.textSize * 0.82f
            val dividerBottom = headerBaselineY + timePaint.textSize * 0.06f
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                strokeWidth = 4f * unit * fitScale
                style = Paint.Style.STROKE
            }
            canvas.drawLine(dividerX, dividerTop, dividerX, dividerBottom, dividerPaint)
            if (hasRightHeader) {
                val rightX = left + maxTextWidth * 0.60f
                val rightWidth = (left + maxTextWidth - rightX).coerceAtLeast(60f * unit * fitScale)
                val datePaint = textPaintFor(
                    textPaint,
                    StampMetrics.DATE_SIZE * unit * fitScale,
                    Typeface.BOLD,
                    model.opacity
                )
                val weekdayPaint = textPaintFor(
                    textPaint,
                    StampMetrics.WEEKDAY_SIZE * unit * fitScale,
                    Typeface.NORMAL,
                    model.opacity
                )
                val dateText = if (hasDate) {
                    datePaint.textSize = fittedTextSize(model.dateText, datePaint, rightWidth, 0.42f)
                    fitText(model.dateText, datePaint, rightWidth)
                } else {
                    ""
                }
                val weekdayText = if (hasWeekday) {
                    weekdayPaint.textSize = fittedTextSize(model.weekdayText, weekdayPaint, rightWidth, 0.42f)
                    fitText(model.weekdayText, weekdayPaint, rightWidth)
                } else {
                    ""
                }
                // จัดกึ่งกลางแนวตั้งของบล็อกวันที่/วันในสัปดาห์ให้ตรงกับหัวเวลา
                val centerY = (dividerTop + dividerBottom) / 2f
                if (hasDate && hasWeekday) {
                    val dateCap = datePaint.textSize * 0.72f
                    val weekdayCap = weekdayPaint.textSize * 0.72f
                    val gap = datePaint.textSize * 0.28f
                    val blockTop = centerY - (dateCap + gap + weekdayCap) / 2f
                    canvas.drawText(dateText, rightX, blockTop + dateCap, datePaint)
                    canvas.drawText(weekdayText, rightX, blockTop + dateCap + gap + weekdayCap, weekdayPaint)
                } else if (hasDate) {
                    canvas.drawText(dateText, rightX, centerY + datePaint.textSize * 0.36f, datePaint)
                } else if (hasWeekday) {
                    canvas.drawText(weekdayText, rightX, centerY + weekdayPaint.textSize * 0.36f, weekdayPaint)
                }
            }
        }

        val linePaint = textPaintFor(
            textPaint,
            StampMetrics.BODY_SIZE * unit * fitScale,
            Typeface.NORMAL,
            model.opacity
        )
        val boldPaint = textPaintFor(
            textPaint,
            StampMetrics.TITLE_SIZE * unit * fitScale,
            Typeface.BOLD,
            model.opacity
        )

        fun line(text: String, bold: Boolean = false, color: Int? = null) {
            if (text.isBlank() || y > box.bottom - 10f * unit * fitScale) return
            val paint = if (bold) boldPaint else linePaint
            paint.color = color ?: textColor
            drawFittedText(canvas, text, paint, maxTextWidth, left, y - paint.ascent())
            y += (if (bold) StampMetrics.TITLE_ADVANCE else StampMetrics.BODY_ADVANCE) * unit * fitScale
        }

        if (model.showTitle) line(model.title, bold = true, color = accent)
        if (model.showPlace) line(model.place)
        if (model.showCaption) line(model.caption)
        if (model.showCompany) line(model.company)
        if (model.showEmployee) line(model.employee)
        if (model.showJobDetail) line(model.jobDetail)
        if (model.showNote) line(model.note)
        if (model.showAddress) {
            StampFormat.addressLines(model).forEach { line(it) }
        }
        if (model.showCoordinates && model.hasCoordinates) {
            val lat = model.latText.trim()
            val lng = model.lngText.trim()
            line("${if (language == AppLanguage.TH) "พิกัด" else "GPS"}: $lat, $lng")
        }
        if (model.showAltitude) {
            model.altitudeMeters?.let { line(String.format(java.util.Locale.US, "Alt %.1f m", it)) }
        }
        if (model.showAccuracy) {
            model.accuracyMeters?.let { line(String.format(java.util.Locale.US, "±%.1f m", it)) }
        }

        // แบรนด์และหมายเลขภาพมุมขวาบน/ขอบขวา
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = StampMetrics.BRAND_SIZE * unit
            typeface = Typeface.create(typefaceFor(model.font), Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
            alpha = (model.opacity.coerceIn(0.2f, 1f) * 255).toInt()
        }
        if (model.showLogo) {
            val box = layout.brandBox
            if (box != null) {
                val gap = StampMetrics.BRAND_GAP * unit
                val maxWordWidth = (box.width - box.height - gap).coerceAtLeast(0f)
                brandPaint.textSize = fittedTextSize("STAMPAK", brandPaint, maxWordWidth, 0.7f)
                val wordWidth = brandPaint.measureText("STAMPAK")
                val logoRight = box.right - wordWidth - gap
                val logoLeft = logoRight - box.height
                val logo = context.getDrawable(R.drawable.ic_stampak_logo)?.mutate()
                if (logo != null && logoLeft >= box.left - 0.5f) {
                    logo.alpha = (model.opacity.coerceIn(0.2f, 1f) * 255).toInt()
                    logo.setBounds(
                        logoLeft.toInt(),
                        box.top.toInt(),
                        logoRight.toInt(),
                        box.bottom.toInt()
                    )
                    logo.draw(canvas)
                }
                canvas.drawText(
                    "STAMPAK",
                    box.right,
                    box.top + StampMetrics.BRAND_BASELINE * unit,
                    brandPaint
                )
            }
        }
        if (model.showPhotoNumber && model.photoNumber.isNotBlank()) {
            val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = StampMetrics.PHOTO_NUMBER_SIZE * unit
                typeface = typefaceFor(model.font)
                alpha = (model.opacity.coerceIn(0.2f, 1f) * 255).toInt()
            }
            val numberX = w - StampMetrics.PHOTO_NUMBER_EDGE * unit
            val numberY = h - pad - StampMetrics.PHOTO_NUMBER_TOP_OFFSET * unit
            canvas.save()
            canvas.rotate(90f, numberX, numberY)
            canvas.drawText(model.photoNumber, numberX, numberY, numberPaint)
            canvas.restore()
        }
    }

    private fun drawMap(
        context: Context,
        canvas: Canvas,
        model: StampModel,
        rect: RectF,
        unit: Float,
        language: AppLanguage,
        cacheOnlyMap: Boolean
    ) {
        val bg = Paint().apply {
            color = when (model.mapLayer) {
                MapLayer.STREET -> 0xFFE7E3D8.toInt()
                MapLayer.SATELLITE, MapLayer.HYBRID -> 0xFF1B2A32.toInt()
            }
        }
        canvas.drawRect(rect, bg)
        val zoom = model.zoom.coerceIn(3, 18)
        val hasCoords = model.hasCoordinates
        var loadedAny = false

        if (hasCoords) {
            val lat = model.lat.coerceIn(-85.0511, 85.0511)
            val lng = model.lng
            val tiles = 1 shl zoom
            val world = 256.0 * tiles
            val centerX = (lng + 180.0) / 360.0 * world
            val sinLat = kotlin.math.sin(Math.toRadians(lat))
            val centerY = (0.5 - kotlin.math.ln((1 + sinLat) / (1 - sinLat)) / (4 * Math.PI)) * world
            val viewLeft = centerX - rect.width() / 2.0
            val viewTop = centerY - rect.height() / 2.0
            val minTileX = kotlin.math.floor(viewLeft / 256.0).toInt()
            val maxTileX = kotlin.math.floor((viewLeft + rect.width()) / 256.0).toInt()
            val minTileY = kotlin.math.floor(viewTop / 256.0).toInt()
            val maxTileY = kotlin.math.floor((viewTop + rect.height()) / 256.0).toInt()

            canvas.save()
            canvas.clipRect(rect)
            val repository = MapTileRepository(context)
            val visibleTiles = ArrayList<Pair<Int, Int>>()
            for (tx in minTileX..maxTileX) {
                for (ty in minTileY..maxTileY) {
                    if (ty in 0 until tiles) visibleTiles.add(tx to ty)
                }
            }
            if (!cacheOnlyMap && visibleTiles.isNotEmpty()) {
                val coords = visibleTiles.map { (tx, ty) ->
                    TileCoord(
                        layer = model.mapLayer,
                        z = zoom,
                        x = ((tx % tiles) + tiles) % tiles,
                        y = ty
                    )
                }
                repository.preloadBlocking(coords, 12_000)
            }
            for ((tx, ty) in visibleTiles) {
                val wrappedX = ((tx % tiles) + tiles) % tiles
                val tile = repository.loadFromCache(zoom, wrappedX, ty, model.mapLayer)
                val bmp: Bitmap = tile?.asAndroidBitmap() ?: continue
                loadedAny = true
                val dst = RectF(
                    rect.left + (tx * 256.0 - viewLeft).toFloat(),
                    rect.top + (ty * 256.0 - viewTop).toFloat(),
                    rect.left + ((tx + 1) * 256.0 - viewLeft).toFloat(),
                    rect.top + ((ty + 1) * 256.0 - viewTop).toFloat()
                )
                canvas.drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            }
            val cx = rect.centerX()
            val cy = rect.centerY()
            if (model.showHeadingCone && model.headingDegrees != null) {
                val cone = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(110, 255, 214, 102)
                    style = Paint.Style.FILL
                }
                val radius = rect.width() * 0.28f
                canvas.drawArc(
                    RectF(cx - radius, cy - radius, cx + radius, cy + radius),
                    (model.headingDegrees - 90f) - 24f,
                    48f,
                    true,
                    cone
                )
            }
            val pin = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = model.pinColorArgb.toInt() }
            canvas.drawCircle(cx, cy, 7.5f * unit, pin)
            val pinStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 2f * unit
            }
            canvas.drawCircle(cx, cy, 7.5f * unit, pinStroke)
            canvas.restore()
        }

        if (!loadedAny) {
            val msg = when {
                !hasCoords -> if (language == AppLanguage.TH) "ไม่มีพิกัด" else "No location"
                language == AppLanguage.TH -> "แผนที่ออฟไลน์"
                else -> "Map offline"
            }
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 20f * unit
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(msg, rect.centerX(), rect.centerY() + 7f * unit, p)
        }

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3.5f * unit
        }
        canvas.drawRect(rect, border)
        val attr = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(245, 255, 255, 255)
            textSize = 13f * unit
        }
        val attrText = MapTileRepository.attribution(model.mapLayer)
        val attrWidth = attr.measureText(attrText)
        val attrBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(150, 8, 14, 26)
        }
        canvas.drawRoundRect(
            RectF(
                rect.left + 3f * unit,
                rect.bottom - 20f * unit,
                (rect.left + attrWidth + 12f * unit).coerceAtMost(rect.right - 3f * unit),
                rect.bottom - 3f * unit
            ),
            4f * unit,
            4f * unit,
            attrBg
        )
        canvas.drawText(
            attrText,
            rect.left + 6f * unit,
            rect.bottom - 5f * unit,
            attr
        )
    }

    private fun typefaceFor(font: StampFont): Typeface = when (font) {
        StampFont.SANS -> Typeface.SANS_SERIF
        StampFont.SERIF -> Typeface.SERIF
        StampFont.MONO -> Typeface.MONOSPACE
    }

    private fun backgroundColor(theme: CardTheme, alpha: Int): Int = when (theme) {
        CardTheme.GLASS -> Color.argb(alpha, 17, 24, 39)
        CardTheme.PAPER -> Color.argb(alpha, 66, 48, 32)
        CardTheme.INK -> Color.argb(alpha, 0, 0, 0)
    }

    private fun textPaintFor(base: Paint, size: Float, style: Int, opacity: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = base.color
            textSize = size
            typeface = Typeface.create(base.typeface, style)
            alpha = (opacity.coerceIn(0.2f, 1f) * 255).toInt()
        }

    private fun fittedTextSize(text: String, paint: Paint, maxWidth: Float, minScale: Float): Float {
        val baseSize = paint.textSize
        if (text.isBlank() || maxWidth <= 0f) return baseSize
        val width = paint.measureText(text)
        if (width <= maxWidth || width <= 0f) return baseSize
        val scaled = baseSize * maxWidth / width
        return maxOf(baseSize * minScale, scaled).coerceAtMost(baseSize)
    }

    private fun drawFittedText(
        canvas: Canvas,
        text: String,
        paint: Paint,
        maxWidth: Float,
        x: Float,
        baseline: Float,
        minScale: Float = 0.72f
    ) {
        if (text.isBlank()) return
        val originalSize = paint.textSize
        paint.textSize = fittedTextSize(text, paint, maxWidth, minScale)
        canvas.drawText(fitText(text, paint, maxWidth), x, baseline, paint)
        paint.textSize = originalSize
    }

    private fun fitText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) end--
        return text.substring(0, end) + "…"
    }
}
