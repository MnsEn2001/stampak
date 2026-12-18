package dev.orqen.stampak

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun panelColorFor(theme: CardTheme): Color = when (theme) {
    CardTheme.GLASS -> Color(0xD9141C28)
    CardTheme.PAPER -> Color(0xEAFBF5E8)
    CardTheme.INK -> Color(0xE80E1016)
}

private fun textColorFor(theme: CardTheme): Color = when (theme) {
    CardTheme.PAPER -> Color(0xFF231E17)
    else -> Color(0xFFFDF8EF)
}

private fun subTextColorFor(theme: CardTheme): Color = when (theme) {
    CardTheme.PAPER -> Color(0xB34A3E31)
    else -> Color(0xCCF5EFE4)
}

private fun backgroundBrush(theme: CardTheme, accent: Color): Brush = when (theme) {
    CardTheme.GLASS -> Brush.linearGradient(
        listOf(Color(0xFF1B2A3D), Color(0xFF0B1220), accent.copy(alpha = 0.38f))
    )
    CardTheme.PAPER -> Brush.linearGradient(
        listOf(Color(0xFFF2E8D4), Color(0xFFE2D0AF), accent.copy(alpha = 0.30f))
    )
    CardTheme.INK -> Brush.linearGradient(
        listOf(Color(0xFF22252D), Color(0xFF090B10), accent.copy(alpha = 0.22f))
    )
}

/**
 * ตัวอย่างแสตมป์ที่ผู้ใช้แก้ไขได้ทุกองค์ประกอบ
 * ขนาดการ์ดใช้สัดส่วน 4:5 และตัดขอบมุมมนแบบแสตมป์ภาพถ่าย
 */
@Composable
fun StampPreview(
    model: StampModel,
    photo: ImageBitmap?,
    modifier: Modifier = Modifier
) {
    val accent = Color(model.accentArgb.toInt())
    val textColor = textColorFor(model.cardTheme)
    val subTextColor = subTextColorFor(model.cardTheme)
    val panel = panelColorFor(model.cardTheme)
    val safeLat = MapCoordinates.clampLatitude(model.lat)
    val safeLng = MapCoordinates.wrapLongitude(model.lng)

    Box(
        modifier = modifier
            .aspectRatio(0.8f)
            .clip(RoundedCornerShape(26.dp))
            .background(backgroundBrush(model.cardTheme, accent))
    ) {
        if (photo != null) {
            Image(
                bitmap = photo,
                contentDescription = "รูปพื้นหลังของแสตมป์",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0x55000000),
                                Color(0x22000000),
                                Color(0x88000000)
                            )
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.28f), Color.Transparent),
                            radius = 900f
                        )
                    )
            )
        }

        if (model.mapVisible) {
            val mapHeight = model.mapSize.coerceIn(0.18f, 0.48f)
            val mapModifier = Modifier
                .align(if (model.mapDock == MapDock.TOP) Alignment.TopCenter else Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(mapHeight)
                .padding(12.dp)
                .clip(RoundedCornerShape(17.dp))
                .border(1.dp, accent.copy(alpha = 0.70f), RoundedCornerShape(17.dp))

            StampMap(
                lat = safeLat,
                lng = safeLng,
                zoom = model.zoom.coerceIn(MapCoordinates.MIN_ZOOM, MapCoordinates.MAX_ZOOM),
                style = model.mapStyle,
                accent = accent,
                interactive = false,
                modifier = mapModifier
            )
        }

        val contentAlignment = if (model.mapVisible && model.mapDock == MapDock.TOP) Alignment.BottomStart else Alignment.TopStart
        Column(
            modifier = Modifier
                .align(contentAlignment)
                .fillMaxWidth()
                .padding(16.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(panel)
                .border(1.dp, accent.copy(alpha = 0.36f), RoundedCornerShape(18.dp))
                .padding(horizontal = 15.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = "STAMPAK • STAMP CAMERA",
                    color = subTextColor,
                    fontSize = 9.sp,
                    letterSpacing = 1.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = model.timeText.ifBlank { "--:--" },
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            Text(
                text = model.title.ifBlank { "ไม่มีชื่อสถานที่" },
                color = textColor,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 27.sp,
                lineHeight = 30.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = model.place.ifBlank { "ระบุสถานที่" },
                color = subTextColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (model.caption.isNotBlank()) {
                Text(
                    text = model.caption,
                    color = textColor.copy(alpha = 0.88f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = model.dateText.ifBlank { "--.--.----" },
                    color = textColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${formatLatField(safeLat)}°, ${formatLngField(safeLng)}°",
                    color = accent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "${formatCoordinate(safeLat, true)}  •  ${formatCoordinate(safeLng, false)}  •  Z${model.zoom}",
                color = subTextColor,
                fontSize = 8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
