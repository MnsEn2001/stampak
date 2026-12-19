package dev.orqen.stampak

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TILE_SIZE = 256.0

/**
 * แผนที่ขนาดเล็กสำหรับแสดงบนภาพและใช้เลือกพิกัด
 *
 * เมื่อ interactive = true ผู้ใช้แตะเพื่อย้ายหมุดไปตำแหน่งที่แตะ ลากแผนที่ และซูมด้วยปุ่มหรือการหุบนิ้วได้
 * หมุดจะอยู่กึ่งกลางแผนที่เสมอเพื่อให้การลากแม่นยำบนหน้าจอสัมผัส
 */
@Composable
fun StampMap(
    latitude: Double?,
    longitude: Double?,
    zoom: Int,
    layer: MapLayer,
    style: MapStyle,
    modifier: Modifier = Modifier,
    headingDegrees: Float? = null,
    showHeadingCone: Boolean = true,
    accentArgb: Long = 0xFFF4A261,
    pinColorArgb: Long = 0xFFE53935,
    interactive: Boolean = false,
    language: AppLanguage = AppLanguage.TH,
    showBorder: Boolean = true,
    onPick: ((Double, Double) -> Unit)? = null
) {
    val context = LocalContext.current
    val repository = remember(context) { MapTileRepository(context) }
    val hasCoordinates = latitude != null && longitude != null
    val safeLat = MapCoordinates.clampLatitude(latitude ?: 0.0)
    val safeLng = MapCoordinates.wrapLongitude(longitude ?: 0.0)

    var centerLat by remember { mutableStateOf(safeLat) }
    var centerLng by remember { mutableStateOf(safeLng) }
    var zoomLevel by remember { mutableStateOf(zoom.coerceIn(MapCoordinates.MIN_ZOOM, MapCoordinates.MAX_ZOOM)) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val tileImages = remember { mutableStateMapOf<String, ImageBitmap>() }
    val failedTiles = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(safeLat, safeLng) {
        centerLat = safeLat
        centerLng = safeLng
    }
    LaunchedEffect(zoom) {
        zoomLevel = zoom.coerceIn(MapCoordinates.MIN_ZOOM, MapCoordinates.MAX_ZOOM)
    }
    LaunchedEffect(layer, zoomLevel) {
        while (true) {
            delay(4_000)
            if (failedTiles.isNotEmpty()) failedTiles.clear()
        }
    }

    val accent = Color(accentArgb)
    val pinColor = Color(pinColorArgb)

    val gestureModifier = if (interactive && hasCoordinates) {
        Modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { offset ->
                        val width = canvasSize.width.toDouble()
                        val height = canvasSize.height.toDouble()
                        if (width > 0 && height > 0) {
                            val center = MapCoordinates.toWorldPixel(centerLat, centerLng, zoomLevel)
                            val worldX = center.first + (offset.x - width / 2.0)
                            val worldY = center.second + (offset.y - height / 2.0)
                            val picked = MapCoordinates.fromWorldPixel(worldX, worldY, zoomLevel)
                            centerLat = picked.first
                            centerLng = picked.second
                            onPick?.invoke(picked.first, picked.second)
                        }
                    },
                    onDoubleTap = {
                        zoomLevel = (zoomLevel + 1).coerceAtMost(MapCoordinates.MAX_ZOOM)
                    }
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    val width = canvasSize.width.toDouble()
                    val height = canvasSize.height.toDouble()
                    if (width <= 0 || height <= 0) return@detectTransformGestures
                    var newZoom = zoomLevel
                    if (zoomChange > 1f) {
                        val delta = log2(zoomChange.toDouble())
                        newZoom = (zoomLevel + delta).roundToInt().coerceIn(MapCoordinates.MIN_ZOOM, MapCoordinates.MAX_ZOOM)
                    } else if (zoomChange < 1f) {
                        val delta = log2(zoomChange.toDouble())
                        newZoom = (zoomLevel + delta).roundToInt().coerceIn(MapCoordinates.MIN_ZOOM, MapCoordinates.MAX_ZOOM)
                    }
                    if (newZoom != zoomLevel) zoomLevel = newZoom
                    if (pan.x != 0f || pan.y != 0f) {
                        val center = MapCoordinates.toWorldPixel(centerLat, centerLng, zoomLevel)
                        val moved = MapCoordinates.fromWorldPixel(
                            center.first - pan.x,
                            center.second - pan.y,
                            zoomLevel
                        )
                        centerLat = MapCoordinates.clampLatitude(moved.first)
                        centerLng = MapCoordinates.wrapLongitude(moved.second)
                        onPick?.invoke(centerLat, centerLng)
                    }
                }
            }
    } else {
        Modifier
    }

    Box(modifier = modifier.clip(RoundedCornerShape(10.dp))) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasSize = it }
                .then(gestureModifier)
        ) {
            val fallbackColor = Color(MapTileRepository.baseColor(layer, style))
            drawRect(fallbackColor)

            if (!hasCoordinates) {
                drawNoCoordinates(language, fallbackColor)
                return@Canvas
            }

            val centerWorld = MapCoordinates.toWorldPixel(centerLat, centerLng, zoomLevel)
            val left = centerWorld.first - size.width / 2.0
            val top = centerWorld.second - size.height / 2.0
            val n = 1 shl zoomLevel

            val minTileX = floor(left / TILE_SIZE).toInt() - 1
            val maxTileX = floor((left + size.width) / TILE_SIZE).toInt() + 1
            val minTileY = floor(top / TILE_SIZE).toInt() - 1
            val maxTileY = floor((top + size.height) / TILE_SIZE).toInt() + 1
            val tileSizePx = TILE_SIZE.toInt()

            for (ty in minTileY..maxTileY) {
                if (ty !in 0 until n) continue
                for (tx in minTileX..maxTileX) {
                    val wrappedX = ((tx % n) + n) % n
                    val key = "${layer.name}/$zoomLevel/$wrappedX/$ty"
                    var image = tileImages[key]
                    if (image == null) {
                        val cached = repository.cached(zoomLevel, wrappedX, ty, layer)
                        if (cached != null) {
                            tileImages[key] = cached
                            image = cached
                        }
                    }
                    val x = (tx * TILE_SIZE - left).toFloat()
                    val y = (ty * TILE_SIZE - top).toFloat()
                    if (image != null) {
                        drawImage(
                            image = image,
                            dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
                            dstSize = IntSize(tileSizePx, tileSizePx),
                            filterQuality = FilterQuality.Medium
                        )
                    } else {
                        drawRect(
                            color = fallbackColor,
                            topLeft = Offset(x, y),
                            size = Size(TILE_SIZE.toFloat(), TILE_SIZE.toFloat())
                        )
                        if (failedTiles[key] != true) {
                            repository.request(zoomLevel, wrappedX, ty, layer) { loaded ->
                                if (loaded != null) {
                                    tileImages[key] = loaded
                                } else {
                                    failedTiles[key] = true
                                }
                            }
                        }
                    }
                }
            }

            if (layer == MapLayer.STREET) {
                when (style) {
                    MapStyle.NIGHT -> drawRect(Color(0x66101828))
                    MapStyle.RETRO -> drawRect(Color(0x33D9A066))
                    MapStyle.STANDARD -> Unit
                }
            }

            // กรวยแสดงทิศทางกล้อง
            if (showHeadingCone && headingDegrees != null) {
                val unit = kotlin.math.min(size.width, size.height)
                val radius = unit * 0.42f
                val heading = headingDegrees.toDouble()
                val spread = 26.0
                val leftRad = Math.toRadians(heading - spread - 90.0)
                val rightRad = Math.toRadians(heading + spread - 90.0)
                val path = Path().apply {
                    moveTo(size.width / 2f, size.height / 2f)
                    lineTo(
                        size.width / 2f + cos(leftRad).toFloat() * radius,
                        size.height / 2f + sin(leftRad).toFloat() * radius
                    )
                    lineTo(
                        size.width / 2f + cos(rightRad).toFloat() * radius,
                        size.height / 2f + sin(rightRad).toFloat() * radius
                    )
                    close()
                }
                drawPath(path, color = accent.copy(alpha = 0.38f))
                val tipRad = Math.toRadians(heading - 90.0)
                drawLine(
                    color = accent.copy(alpha = 0.9f),
                    start = Offset(size.width / 2f, size.height / 2f),
                    end = Offset(
                        size.width / 2f + cos(tipRad).toFloat() * radius * 0.85f,
                        size.height / 2f + sin(tipRad).toFloat() * radius * 0.85f
                    ),
                    strokeWidth = 2.5.dp.toPx()
                )
            }

            // หมุดกึ่งกลาง
            val unit = kotlin.math.min(size.width, size.height)
            val pinRadius = (unit * 0.055f).coerceIn(6f, 26f)
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(Color.Black.copy(alpha = 0.28f), radius = pinRadius * 1.7f, center = center + Offset(0f, pinRadius * 0.18f))
            drawCircle(Color.White, radius = pinRadius * 1.45f, center = center)
            drawCircle(pinColor, radius = pinRadius, center = center)
            drawCircle(Color.White.copy(alpha = 0.9f), radius = pinRadius * 0.32f, center = center)

            // attribution
            val attribution = MapTileRepository.attribution(layer)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = 9.sp.toPx()
                typeface = android.graphics.Typeface.DEFAULT
                setShadowLayer(2f, 0f, 1f, android.graphics.Color.BLACK)
            }
            val textWidth = textPaint.measureText(attribution)
            val padding = 4.sp.toPx()
            drawRect(
                color = Color.Black.copy(alpha = 0.48f),
                topLeft = Offset(0f, size.height - textPaint.textSize - padding * 2f),
                size = Size(textWidth + padding * 2f, textPaint.textSize + padding * 2f)
            )
            drawContext.canvas.nativeCanvas.drawText(
                attribution,
                padding,
                size.height - padding * 1.1f,
                textPaint
            )

            if (showBorder) {
                drawRect(
                    color = Color.White.copy(alpha = 0.90f),
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }
        }

        if (interactive && hasCoordinates) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                MapZoomButton("+") {
                    zoomLevel = (zoomLevel + 1).coerceAtMost(MapCoordinates.MAX_ZOOM)
                }
                Spacer(Modifier.height(6.dp))
                MapZoomButton("−") {
                    zoomLevel = (zoomLevel - 1).coerceAtLeast(MapCoordinates.MIN_ZOOM)
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNoCoordinates(
    language: AppLanguage,
    fallbackColor: Color
) {
    val gridColor = Color.White.copy(alpha = 0.08f)
    val step = 28.dp.toPx()
    var x = 0f
    while (x < size.width) {
        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += step
    }
    var y = 0f
    while (y < size.height) {
        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += step
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 12.sp.toPx()
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        setShadowLayer(3f, 0f, 1f, android.graphics.Color.BLACK)
    }
    val text = if (language == AppLanguage.TH) "ยังไม่มีพิกัด" else "No coordinates"
    drawContext.canvas.nativeCanvas.drawText(
        text,
        size.width / 2f,
        size.height / 2f + paint.textSize / 3f,
        paint
    )
    drawRect(
        color = fallbackColor.copy(alpha = 0.35f),
        style = Stroke(width = 2.dp.toPx())
    )
}

@Composable
private fun MapZoomButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xCC111827))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )
    }
}

/** ข้อความสรุปพิกัดสำหรับแสดงในหน้าแก้ไข */
fun formatPickedCoordinate(latitude: Double, longitude: Double): String =
    String.format(Locale.US, "%.6f, %.6f", latitude, longitude)
