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
        val unit = min(w, h) / 1000f
        val pad = 28f * unit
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

        if (model.mapVisible) {
            val size = (w * model.mapSize.coerceIn(0.18f, 0.6f)).coerceAtMost(w * 0.6f)
            val left = when (model.mapCorner) {
                MapCorner.BOTTOM_RIGHT, MapCorner.TOP_RIGHT -> w - pad - size
                else -> pad
            }
            val top = when (model.mapCorner) {
                MapCorner.TOP_RIGHT, MapCorner.TOP_LEFT -> pad + 70f * unit
                else -> h - pad - size
            }
            drawMap(
                context = context,
                canvas = canvas,
                model = model,
                rect = RectF(left, top, left + size, top + size),
                unit = unit,
                language = language,
                cacheOnlyMap = cacheOnlyMap
            )
        }

        val dockLeft = pad
        val dockTop = if (model.infoDock == InfoDock.TOP_LEFT) pad + 70f * unit else h * 0.48f
        val dockWidth = w - pad * 2f - if (model.mapVisible && model.mapCorner in listOf(MapCorner.BOTTOM_RIGHT, MapCorner.TOP_RIGHT)) {
            w * model.mapSize.coerceIn(0.18f, 0.6f) + pad * 0.6f
        } else 0f
        val box = RectF(dockLeft, dockTop, max(dockLeft + 260f * unit, dockLeft + dockWidth), h - pad)
        if (model.showPanelBackground) {
            val alpha = (model.panelOpacity.coerceIn(0f, 1f) * 255).toInt()
            val panel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = backgroundColor(model.cardTheme, alpha)
            }
            canvas.drawRoundRect(box, 22f * unit, 22f * unit, panel)
        }

        var y = dockTop + 58f * unit
        val left = dockLeft + 22f * unit
        val maxTextWidth = (box.width() - 44f * unit).coerceAtLeast(120f * unit)

        if (model.showTime && model.timeText.isNotBlank()) {
            val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = 82f * unit * model.fontScale.coerceIn(0.6f, 1.6f)
                typeface = Typeface.create(typefaceFor(model.font), Typeface.BOLD)
                alpha = (model.opacity.coerceIn(0.2f, 1f) * 255).toInt()
            }
            val time = fitText(model.timeText, timePaint, maxTextWidth)
            canvas.drawText(time, left, y, timePaint)
            val timeWidth = timePaint.measureText(time)
            val dividerX = left + timeWidth + 18f * unit
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                strokeWidth = 5f * unit
                style = Paint.Style.STROKE
            }
            canvas.drawLine(dividerX, y - 68f * unit, dividerX, y + 10f * unit, dividerPaint)
            var dy = y - 38f * unit
            val datePaint = textPaintFor(textPaint, 34f * unit * model.fontScale.coerceIn(0.7f, 1.4f), Typeface.BOLD, model.opacity)
            if (model.showDate && model.dateText.isNotBlank()) {
                val date = fitText(model.dateText, datePaint, (left + maxTextWidth - dividerX - 22f * unit).coerceAtLeast(80f * unit))
                canvas.drawText(date, dividerX + 22f * unit, dy, datePaint)
            }
            if (model.weekdayText.isNotBlank()) {
                dy += 34f * unit
                val weekdayPaint = textPaintFor(textPaint, 26f * unit * model.fontScale.coerceIn(0.7f, 1.4f), Typeface.NORMAL, model.opacity)
                canvas.drawText(fitText(model.weekdayText, weekdayPaint, maxTextWidth), dividerX + 22f * unit, dy, weekdayPaint)
            }
            y += 44f * unit
        }

        val linePaint = textPaintFor(textPaint, 27f * unit * model.fontScale.coerceIn(0.7f, 1.4f), Typeface.NORMAL, model.opacity)
        val boldPaint = textPaintFor(textPaint, 30f * unit * model.fontScale.coerceIn(0.7f, 1.4f), Typeface.BOLD, model.opacity)

        fun line(text: String, bold: Boolean = false, color: Int? = null) {
            if (text.isBlank() || y > box.bottom - 18f * unit) return
            val paint = if (bold) boldPaint else linePaint
            if (color != null) paint.color = color else paint.color = textColor
            canvas.drawText(fitText(text, paint, maxTextWidth), left, y, paint)
            y += if (bold) 38f * unit else 33f * unit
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
            textSize = 30f * unit
            typeface = Typeface.create(typefaceFor(model.font), Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
            alpha = (model.opacity.coerceIn(0.2f, 1f) * 255).toInt()
        }
        if (model.showLogo) {
            canvas.drawText("STAMPAK", w - pad, pad + 28f * unit, brandPaint)
        }
        if (model.showPhotoNumber && model.photoNumber.isNotBlank()) {
            val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = 22f * unit
                typeface = typefaceFor(model.font)
                alpha = (model.opacity.coerceIn(0.2f, 1f) * 255).toInt()
            }
            canvas.save()
            canvas.rotate(90f, w - 22f * unit, h - pad - 120f * unit)
            canvas.drawText(model.photoNumber, w - 22f * unit, h - pad - 120f * unit, numberPaint)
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
            for (tx in minTileX..maxTileX) {
                for (ty in minTileY..maxTileY) {
                    if (ty < 0 || ty >= tiles) continue
                    val wrappedX = ((tx % tiles) + tiles) % tiles
                    val tile = if (cacheOnlyMap) {
                        repository.loadFromCache(zoom, wrappedX, ty, model.mapLayer)
                    } else {
                        repository.loadBlocking(zoom, wrappedX, ty, model.mapLayer, 2500)
                    }
                    val bmp: Bitmap = tile?.asAndroidBitmap() ?: continue
                    loadedAny = true
                    val dst = RectF(
                        rect.left + (tx * 256.0 - viewLeft).toFloat(),
                        rect.top + (ty * 256.0 - viewTop).toFloat(),
                        rect.left + ((tx + 1) * 256.0 - viewLeft).toFloat(),
                        rect.top + ((ty + 1) * 256.0 - viewTop).toFloat()
                    )
                    canvas.drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                    if (model.mapLayer == MapLayer.HYBRID) {
                        // ชื่อสถานที่ซ้อนทับจากชั้นถนนของผู้ให้บริการเดียวกัน
                        val labels = if (cacheOnlyMap) {
                            repository.loadFromCache(zoom, wrappedX, ty, MapLayer.STREET)
                        } else {
                            repository.loadBlocking(zoom, wrappedX, ty, MapLayer.STREET, 1500)
                        }
                        labels?.let { canvas.drawBitmap(it.asAndroidBitmap(), null, dst, null) }
                    }
                }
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
            canvas.drawCircle(cx, cy, 9f * unit, pin)
            val pinStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 2.5f * unit
            }
            canvas.drawCircle(cx, cy, 9f * unit, pinStroke)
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
                textSize = 24f * unit
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(msg, rect.centerX(), rect.centerY() + 8f * unit, p)
        }

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 5f * unit
        }
        canvas.drawRect(rect, border)
        val attr = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 255, 255)
            textSize = 16f * unit
        }
        canvas.drawText(
            MapTileRepository.attribution(model.mapLayer),
            rect.left + 8f * unit,
            rect.bottom - 7f * unit,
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

    private fun fitText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) end--
        return text.substring(0, end) + "…"
    }
}
