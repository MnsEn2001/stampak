package dev.orqen.stampak

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

private const val TILE_DP = 256f

private fun tileBaseColor(style: MapStyle): Color = when (style) {
    MapStyle.STANDARD -> Color(0xFFE7E3D8)
    MapStyle.NIGHT -> Color(0xFF182233)
    MapStyle.RETRO -> Color(0xFFEADCC2)
}

private fun tileGridColor(style: MapStyle): Color = when (style) {
    MapStyle.STANDARD -> Color(0xFFCBC6B9)
    MapStyle.NIGHT -> Color(0xFF2E3D55)
    MapStyle.RETRO -> Color(0xFFC8B18C)
}

private fun styleColorFilter(style: MapStyle): ColorFilter? = when (style) {
    MapStyle.STANDARD -> null
    MapStyle.NIGHT -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.234456f, 0.22308f, 0.022464f, 0f, 0f,
                0.080301f, 0.472555f, 0.027144f, 0f, 0f,
                0.113529f, 0.381095f, 0.325376f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
    MapStyle.RETRO -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.726312f, 0.30316f, 0.030528f, 0f, 0f,
                0.080088f, 0.83284f, 0.027072f, 0f, 0f,
                0.066456f, 0.22308f, 0.490464f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
}

/**
 * แผนที่แบบเลือกพิกัดได้: แตะเพื่อย้ายหมุด ลากเพื่อเลื่อน และซูมด้วยปุ่มหรือการหุบนิ้ว
 * หมุดอยู่กึ่งกลางเสมอ พิกัดที่ส่งกลับจึงตรงกับจุดกึ่งกลางแผนที่
 */
@Composable
fun StampMap(
    lat: Double,
    lng: Double,
    zoom: Int,
    style: MapStyle,
    accent: Color,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    onPick: (Double, Double) -> Unit = { _, _ -> },
    onZoomChange: (Int) -> Unit = {}
) {
    val context = LocalContext.current.applicationContext
    val repository = remember(context) { MapTileRepository(context) }
    val density = LocalDensity.current.density
    val tilePx = TILE_DP * density
    val tiles = remember { mutableStateMapOf<String, ImageBitmap>() }
    var viewport by remember { mutableStateOf(IntSize.Zero) }

    val currentLat by rememberUpdatedState(lat)
    val currentLng by rememberUpdatedState(lng)
    val currentZoom by rememberUpdatedState(zoom)
    val currentPick by rememberUpdatedState(onPick)
    val currentZoomChange by rememberUpdatedState(onZoomChange)
    val safeLat = MapCoordinates.clampLatitude(lat)
    val safeLng = MapCoordinates.wrapLongitude(lng)
    val safeZoom = zoom.coerceIn(MapCoordinates.MIN_ZOOM, MapCoordinates.MAX_ZOOM)

    val centerWorld = remember(safeLat, safeLng, safeZoom, tilePx) {
        val point = MapCoordinates.toWorldPixel(safeLat, safeLng, safeZoom, tilePx.roundToInt())
        Offset(point.first.toFloat(), point.second.toFloat())
    }

    val visibleTiles = remember(safeLat, safeLng, safeZoom, viewport, tilePx) {
        if (viewport.width <= 0 || viewport.height <= 0) {
            emptyList()
        } else {
            val n = 1 shl safeZoom
            val minX = floor((centerWorld.x - viewport.width / 2f) / tilePx).toInt()
            val maxX = floor((centerWorld.x + viewport.width / 2f) / tilePx).toInt()
            val minY = floor((centerWorld.y - viewport.height / 2f) / tilePx).toInt()
            val maxY = floor((centerWorld.y + viewport.height / 2f) / tilePx).toInt()
            buildList {
                for (ty in minY..maxY) {
                    if (ty !in 0 until n) continue
                    for (tx in minX..maxX) {
                        add(Triple(safeZoom, Math.floorMod(tx, n), ty))
                    }
                }
            }
        }
    }

    LaunchedEffect(visibleTiles, repository) {
        for ((z, x, y) in visibleTiles) {
            val key = "$z/$x/$y"
            if (tiles.containsKey(key)) continue
            repository.request(z, x, y) { bitmap ->
                if (bitmap != null) tiles[key] = bitmap
            }
        }
    }

    val filter = remember(style) { styleColorFilter(style) }
    val baseColor = tileBaseColor(style)
    val gridColor = tileGridColor(style)

    Box(modifier = modifier.onSizeChanged { viewport = it }) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(baseColor)
            val originX = centerWorld.x - size.width / 2f
            val originY = centerWorld.y - size.height / 2f
            val n = 1 shl safeZoom
            val minTileX = floor(originX / tilePx).toInt()
            val maxTileX = floor((originX + size.width) / tilePx).toInt()
            val minTileY = floor(originY / tilePx).toInt()
            val maxTileY = floor((originY + size.height) / tilePx).toInt()

            for (ty in minTileY..maxTileY) {
                if (ty !in 0 until n) continue
                for (tx in minTileX..maxTileX) {
                    val left = tx * tilePx - originX
                    val top = ty * tilePx - originY
                    val wrappedX = Math.floorMod(tx, n)
                    val bitmap = tiles["$safeZoom/$wrappedX/$ty"]
                    if (bitmap != null) {
                        drawImage(
                            image = bitmap,
                            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                            dstSize = IntSize(tilePx.roundToInt(), tilePx.roundToInt()),
                            colorFilter = filter,
                            filterQuality = FilterQuality.Low
                        )
                    } else {
                        drawRect(baseColor, topLeft = Offset(left, top), size = Size(tilePx, tilePx))
                        drawRect(
                            color = gridColor,
                            topLeft = Offset(left, top),
                            size = Size(tilePx, tilePx),
                            style = Stroke(width = density)
                        )
                    }
                }
            }

            if (style == MapStyle.NIGHT) {
                drawRect(Color(0x22000000))
            }
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(Color(0x33000000), radius = 16.dp.toPx() + 3f, center = Offset(center.x, center.y + 3f))
            drawCircle(accent, radius = 13.dp.toPx(), center = center)
            drawCircle(Color.White, radius = 13.dp.toPx(), center = center, style = Stroke(width = 2.5.dp.toPx()))
            drawCircle(Color.White, radius = 4.dp.toPx(), center = center)
            if (interactive && safeZoom >= 15) {
                val stepPx = (tilePx / 64f)
                drawLine(Color.White.copy(alpha = 0.55f), center, center + Offset(stepPx, 0f), strokeWidth = 1f)
            }
        }

        if (interactive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(repository, tilePx) {
                        detectTapGestures { position ->
                            val z = currentZoom.coerceIn(MapCoordinates.MIN_ZOOM, MapCoordinates.MAX_ZOOM)
                            val point = MapCoordinates.toWorldPixel(
                                MapCoordinates.clampLatitude(currentLat),
                                MapCoordinates.wrapLongitude(currentLng),
                                z,
                                tilePx.roundToInt()
                            )
                            val cx = point.first - size.width / 2f + position.x
                            val cy = point.second - size.height / 2f + position.y
                            val picked = MapCoordinates.fromWorldPixel(
                                cx, cy, z, tilePx.roundToInt()
                            )
                            currentPick(
                                MapCoordinates.clampLatitude(picked.first),
                                MapCoordinates.wrapLongitude(picked.second)
                            )
                        }
                    }
                    .pointerInput(repository, tilePx) {
                        var zoomAccumulator = 0f
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            val z = currentZoom.coerceIn(MapCoordinates.MIN_ZOOM, MapCoordinates.MAX_ZOOM)
                            val zoomTiles = (1 shl z) * tilePx
                            val point = MapCoordinates.toWorldPixel(
                                MapCoordinates.clampLatitude(currentLat),
                                MapCoordinates.wrapLongitude(currentLng),
                                z,
                                tilePx.roundToInt()
                            )
                            val centerX = point.first.toFloat() - pan.x
                            val centerY = point.second.toFloat() - pan.y
                            if (abs(pan.x) > 0.01f || abs(pan.y) > 0.01f) {
                                val moved = MapCoordinates.fromWorldPixel(
                                    centerX.toDouble(), centerY.toDouble(), z, tilePx.roundToInt()
                                )
                                currentPick(
                                    MapCoordinates.clampLatitude(moved.first),
                                    MapCoordinates.wrapLongitude(moved.second)
                                )
                            }
                            if (abs(zoomTiles) > 0f) {
                                zoomAccumulator += gestureZoom - 1f
                                if (abs(zoomAccumulator) >= 0.65f) {
                                    val step = if (zoomAccumulator > 0f) 1 else -1
                                    zoomAccumulator -= step * 0.65f
                                    currentZoomChange((currentZoom + step).coerceIn(MapCoordinates.MIN_ZOOM, MapCoordinates.MAX_ZOOM))
                                }
                            }
                        }
                    }
            )
        }

        if (interactive) {
            MapBadge(
                text = "แตะเพื่อเลือกพิกัด • ลากเพื่อเลื่อน",
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp).zIndex(2f)
            )
            Column(
                modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).zIndex(2f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MapControlButton("＋") {
                    currentZoomChange((currentZoom + 1).coerceIn(MapCoordinates.MIN_ZOOM, MapCoordinates.MAX_ZOOM))
                }
                MapControlButton("－") {
                    currentZoomChange((currentZoom - 1).coerceIn(MapCoordinates.MIN_ZOOM, MapCoordinates.MAX_ZOOM))
                }
            }
        } else if (safeZoom < 2) {
            MapBadge(
                text = "พิกัด ${formatLatField(lat)}, ${formatLngField(lng)}",
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).zIndex(2f)
            )
        }
        MapBadge(
            text = "© OpenStreetMap contributors",
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).zIndex(2f)
        )
    }
}

@Composable
private fun BoxScope.MapBadge(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xB0182230))
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(
            text = text,
            color = Color(0xFFF7F3EA),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun MapControlButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color(0xE6FFFFFF))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = Color(0xFF1E293B), fontSize = 19.sp, fontWeight = FontWeight.Bold)
    }
}
