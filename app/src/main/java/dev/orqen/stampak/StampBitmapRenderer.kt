package dev.orqen.stampak

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlin.math.floor
import kotlin.math.max

/** วาดแสตมป์เป็น Bitmap ขนาด 1200 x 1500 สำหรับบันทึกและแชร์โดยไม่ต้องจับภาพหน้าจอ */
object StampBitmapRenderer {
    const val WIDTH = 1200
    const val HEIGHT = 1500

    fun render(context: Context, model: StampModel, photo: Bitmap?): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val accent = model.accentArgb.toInt()
        val paper = model.cardTheme == CardTheme.PAPER
        val textColor = if (paper) 0xFF231E17.toInt() else 0xFFFDF8EF.toInt()
        val subColor = if (paper) 0xB34A3E31.toInt() else 0xCCF5EFE4.toInt()
        val panelColor = when (model.cardTheme) {
            CardTheme.GLASS -> 0xD9141C28.toInt()
            CardTheme.PAPER -> 0xEAFBF5E8.toInt()
            CardTheme.INK -> 0xE80E1016.toInt()
        }

        canvas.save()
        val outer = Path().apply {
            addRoundRect(RectF(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat()), 78f, 78f, Path.Direction.CW)
        }
        canvas.clipPath(outer)
        drawBackground(canvas, model, accent, photo)

        val safeLat = MapCoordinates.clampLatitude(model.lat)
        val safeLng = MapCoordinates.wrapLongitude(model.lng)
        val zoom = model.zoom.coerceIn(MapCoordinates.MIN_ZOOM, MapCoordinates.MAX_ZOOM)

        val mapHeight = (HEIGHT * model.mapSize.coerceIn(0.18f, 0.48f)).toFloat() - 30f
        val mapRect = RectF(
            34f,
            if (model.mapDock == MapDock.TOP) 36f else HEIGHT - 36f - mapHeight,
            WIDTH - 34f,
            if (model.mapDock == MapDock.TOP) 36f + mapHeight else HEIGHT - 36f
        )

        val panelWidth = WIDTH - 96f
        val innerWidth = (panelWidth - 84f).toInt()
        val titlePaint = textPaint(textColor, 76f, serif = true, bold = true)
        val placePaint = textPaint(subColor, 31f, bold = false)
        val captionPaint = textPaint(withAlpha(textColor, 224), 34f, bold = false)
        val datePaint = textPaint(textColor, 31f, bold = true)
        val coordPaint = textPaint(accent, 25f, bold = true)
        val coordSubPaint = textPaint(subColor, 22f, bold = false)
        val headerPaint = textPaint(subColor, 24f, bold = true)
        val timePaint = textPaint(accent, 32f, bold = true)

        val titleLayout = multiLineLayout(model.title.ifBlank { "ไม่มีชื่อสถานที่" }, titlePaint, innerWidth, 2)
        val captionLayout = if (model.caption.isNotBlank()) {
            multiLineLayout(model.caption, captionPaint, innerWidth, 2)
        } else null
        val captionHeight = captionLayout?.height ?: 0
        val panelHeight = 30f + 34f + 18f + titleLayout.height + 12f + 38f + 10f +
            captionHeight + 18f + 36f + 10f + 30f + 6f + 26f + 32f
        val panelTop = if (model.mapVisible && model.mapDock == MapDock.TOP) {
            HEIGHT - 44f - panelHeight
        } else 44f
        val panelRect = RectF(48f, panelTop, 48f + panelWidth, panelTop + panelHeight)

        if (model.mapVisible) {
            drawMap(canvas, context, mapRect, safeLat, safeLng, zoom, model.mapStyle, accent)
        }

        val panelFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = panelColor }
        canvas.drawRoundRect(panelRect, 52f, 52f, panelFill)
        val panelStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accent, 92)
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        canvas.drawRoundRect(panelRect, 52f, 52f, panelStroke)

        var y = panelRect.top + 30f
        val left = panelRect.left + 42f
        val right = panelRect.right - 42f

        canvas.drawCircle(left + 9f, y + 16f, 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent })
        canvas.drawText("STAMPAK • STAMP CAMERA", left + 30f, y + 25f, headerPaint)
        timePaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(model.timeText.ifBlank { "--:--" }, right, y + 26f, timePaint)
        timePaint.textAlign = Paint.Align.LEFT
        y += 34f + 18f

        canvas.save()
        canvas.translate(left, y)
        titleLayout.draw(canvas)
        canvas.restore()
        y += titleLayout.height + 12f

        drawEllipsized(canvas, model.place.ifBlank { "ระบุสถานที่" }, placePaint, innerWidth.toFloat(), left, y + 27f)
        y += 38f + 10f

        if (captionLayout != null) {
            canvas.save()
            canvas.translate(left, y)
            captionLayout.draw(canvas)
            canvas.restore()
            y += captionLayout.height
        }
        y += 18f

        canvas.drawText(model.dateText.ifBlank { "--.--.----" }, left, y + 27f, datePaint)
        y += 36f + 10f

        canvas.drawText(
            "${formatLatField(safeLat)}°, ${formatLngField(safeLng)}°  •  Z$zoom",
            left,
            y + 23f,
            coordPaint
        )
        y += 30f + 6f
        drawEllipsized(
            canvas,
            "${formatCoordinate(safeLat, true)}  •  ${formatCoordinate(safeLng, false)}",
            coordSubPaint,
            innerWidth.toFloat(),
            left,
            y + 21f
        )

        canvas.restore()
        return bitmap
    }

    private fun drawBackground(canvas: Canvas, model: StampModel, accent: Int, photo: Bitmap?) {
        val colors = when (model.cardTheme) {
            CardTheme.GLASS -> intArrayOf(0xFF1B2A3D.toInt(), 0xFF0B1220.toInt(), blend(accent, 0xFF0B1220.toInt(), 0.38f))
            CardTheme.PAPER -> intArrayOf(0xFFF2E8D4.toInt(), 0xFFE2D0AF.toInt(), blend(accent, 0xFFE2D0AF.toInt(), 0.30f))
            CardTheme.INK -> intArrayOf(0xFF22252D.toInt(), 0xFF090B10.toInt(), blend(accent, 0xFF090B10.toInt(), 0.22f))
        }
        val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, WIDTH * 0.85f, HEIGHT.toFloat(), colors, null, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), backgroundPaint)

        if (photo != null) {
            val src = Rect(0, 0, photo.width, photo.height)
            val scale = max(WIDTH / photo.width.toFloat(), HEIGHT / photo.height.toFloat())
            val drawW = photo.width * scale
            val drawH = photo.height * scale
            val dst = RectF((WIDTH - drawW) / 2f, (HEIGHT - drawH) / 2f, (WIDTH + drawW) / 2f, (HEIGHT + drawH) / 2f)
            val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(photo, src, dst, photoPaint)
            val shade = Paint().apply {
                shader = LinearGradient(
                    0f, 0f, 0f, HEIGHT.toFloat(),
                    intArrayOf(0x55000000, 0x22000000, 0x88000000.toInt()),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), shade)
        } else {
            val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    WIDTH * 0.5f, HEIGHT * 0.30f, WIDTH * 0.8f,
                    withAlpha(accent, 70), withAlpha(accent, 0), Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), glow)
        }
    }

    private fun drawMap(
        canvas: Canvas,
        context: Context,
        rect: RectF,
        lat: Double,
        lng: Double,
        zoom: Int,
        mapStyle: MapStyle,
        accent: Int
    ) {
        val repository = MapTileRepository(context)
        val tileSize = 512
        val center = MapCoordinates.toWorldPixel(lat, lng, zoom, tileSize)
        val originX = center.first - rect.width() / 2.0
        val originY = center.second - rect.height() / 2.0
        val n = 1 shl zoom
        val minX = floor(originX / tileSize).toInt()
        val maxX = floor((originX + rect.width()) / tileSize).toInt()
        val minY = floor(originY / tileSize).toInt()
        val maxY = floor((originY + rect.height()) / tileSize).toInt()

        canvas.save()
        val clip = Path().apply {
            addRoundRect(rect, 42f, 42f, Path.Direction.CW)
        }
        canvas.clipPath(clip)
        val baseColor = when (mapStyle) {
            MapStyle.STANDARD -> 0xFFE7E3D8.toInt()
            MapStyle.NIGHT -> 0xFF182233.toInt()
            MapStyle.RETRO -> 0xFFEADCC2.toInt()
        }
        val gridColor = when (mapStyle) {
            MapStyle.STANDARD -> 0xFFCBC6B9.toInt()
            MapStyle.NIGHT -> 0xFF2E3D55.toInt()
            MapStyle.RETRO -> 0xFFC8B18C.toInt()
        }
        canvas.drawRect(rect, Paint().apply { color = baseColor })
        val nightMatrix = ColorMatrix().apply {
            setSaturation(0.35f)
            postConcat(ColorMatrix().apply { setScale(0.48f, 0.58f, 0.82f, 1f) })
        }
        val retroMatrix = ColorMatrix().apply {
            setSaturation(0.60f)
            postConcat(ColorMatrix().apply { setScale(1.06f, 0.94f, 0.78f, 1f) })
        }
        val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = when (mapStyle) {
                MapStyle.STANDARD -> null
                MapStyle.NIGHT -> ColorMatrixColorFilter(nightMatrix)
                MapStyle.RETRO -> ColorMatrixColorFilter(retroMatrix)
            }
        }
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gridColor
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        for (ty in minY..maxY) {
            if (ty !in 0 until n) continue
            for (tx in minX..maxX) {
                val left = rect.left + (tx * tileSize - originX).toFloat()
                val top = rect.top + (ty * tileSize - originY).toFloat()
                val wrappedX = Math.floorMod(tx, n)
                val tile = repository.cached(zoom, wrappedX, ty)?.asAndroidBitmap()
                val dst = RectF(left, top, left + tileSize, top + tileSize)
                if (tile != null) {
                    canvas.drawBitmap(tile, null, dst, tilePaint)
                } else {
                    canvas.drawRect(dst, Paint().apply { color = baseColor })
                    canvas.drawRect(dst, gridPaint)
                }
            }
        }
        if (mapStyle == MapStyle.NIGHT) {
            canvas.drawRect(rect, Paint().apply { color = 0x22000000 })
        }

        val centerX = rect.centerX()
        val centerY = rect.centerY()
        canvas.drawCircle(centerX, centerY + 5f, 43f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33000000 })
        canvas.drawCircle(centerX, centerY, 35f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent })
        canvas.drawCircle(
            centerX, centerY, 35f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 6f
            }
        )
        canvas.drawCircle(centerX, centerY, 11f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })

        val attribution = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCCFFFFFF.toInt()
            textSize = 20f
            textAlign = Paint.Align.RIGHT
            setShadowLayer(3f, 0f, 1f, 0x99000000.toInt())
        }
        canvas.drawText("© OpenStreetMap contributors", rect.right - 18f, rect.bottom - 14f, attribution)
        canvas.restore()

        canvas.drawRoundRect(
            rect, 42f, 42f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(accent, 180)
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
        )
    }

    private fun textPaint(color: Int, size: Float, bold: Boolean = false, serif: Boolean = false): TextPaint {
        val family = if (serif) Typeface.SERIF else Typeface.SANS_SERIF
        val style = if (bold) Typeface.BOLD else Typeface.NORMAL
        return TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = Typeface.create(family, style)
        }
    }

    private fun multiLineLayout(text: String, paint: TextPaint, width: Int, maxLines: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(0f, 1.05f)
            .setIncludePad(false)
            .build()

    private fun drawEllipsized(
        canvas: Canvas,
        text: String,
        paint: Paint,
        maxWidth: Float,
        x: Float,
        baseline: Float
    ) {
        val shown = TextUtils.ellipsize(text, TextPaint(paint), maxWidth, TextUtils.TruncateAt.END).toString()
        canvas.drawText(shown, x, baseline, paint)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)

    private fun blend(foreground: Int, background: Int, amount: Float): Int {
        val a = amount.coerceIn(0f, 1f)
        return Color.argb(
            255,
            (Color.red(foreground) * a + Color.red(background) * (1 - a)).toInt(),
            (Color.green(foreground) * a + Color.green(background) * (1 - a)).toInt(),
            (Color.blue(foreground) * a + Color.blue(background) * (1 - a)).toInt()
        )
    }
}
