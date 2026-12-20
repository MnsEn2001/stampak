package dev.orqen.stampak

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Preview เดียวกับภาพส่งออก: วาดจาก StampModel และภาพต้นฉบับด้วยตัวเรนเดอร์กลาง
 * หาก source เป็น null จะได้ภาพตราประทับพื้นหลังโปร่งใสสำหรับซ้อนบนกล้อง
 */
@Composable
fun StampPreview(
    model: StampModel,
    modifier: Modifier = Modifier,
    source: ImageBitmap? = null,
    language: AppLanguage = AppLanguage.TH,
    transparentBackground: Boolean = false,
    previewQuality: Float = 1f
) {
    val context = LocalContext.current
    var rendered by remember { mutableStateOf<ImageBitmap?>(null) }
    val quality = previewQuality.coerceIn(0.35f, 1f)
    LaunchedEffect(model, source, language, quality) {
        // หน่วงสั้น ๆ เพื่อรวมการเปลี่ยนแปลงที่ถี่เกินไปให้เรนเดอร์ครั้งเดียว
        delay(120)
        currentCoroutineContext().ensureActive()
        val rawW = (source?.width ?: 1200).coerceAtLeast(1)
        val rawH = (source?.height ?: 1600).coerceAtLeast(1)
        val scale = minOf(1f, 720f * quality / rawW, 960f * quality / rawH)
        val targetW = (rawW * scale).toInt().coerceAtLeast(1)
        val targetH = (rawH * scale).toInt().coerceAtLeast(1)

        suspend fun draw(networkMap: Boolean): ImageBitmap? = withContext(Dispatchers.Default) {
            runCatching {
                StampBitmapRenderer.render(
                    context = context,
                    model = model,
                    source = source?.asAndroidBitmap(),
                    width = targetW,
                    height = targetH,
                    language = language,
                    cacheOnlyMap = !networkMap
                ).asImageBitmap()
            }.getOrNull()
        }

        // รอบแรกใช้กระเบื้องในแคชก่อนเพื่อให้เห็นภาพทันที
        rendered = draw(networkMap = false)
        currentCoroutineContext().ensureActive()

        if (model.mapVisible && model.hasCoordinates) {
            val repository = MapTileRepository(context)
            val zoom = model.zoom.coerceIn(3, 18)
            // ตรวจกระเบื้องรอบจุดเป็นกริด 3×3 ไม่ใช่แค่แผ่นกลาง
            // เพื่อไม่ให้ขอบแผนที่ขาดค้างเมื่อเลื่อนหรือซูม และโหลดล่วงหน้าครบก่อนวาดซ้ำ
            val neighborhood = MapCoordinates.tileWindow(
                lat = model.lat,
                lng = model.lng,
                zoom = zoom,
                layer = model.mapLayer,
                radius = 1
            )
            fun hasMissingTiles(): Boolean = neighborhood.any { tile ->
                repository.cached(tile.z, tile.x, tile.y, tile.layer) == null
            }
            if (hasMissingTiles()) {
                var attempt = 0
                while (attempt < 3) {
                    withContext(Dispatchers.Default) {
                        runCatching { repository.preloadBlocking(neighborhood, timeoutMillis = 4_500) }
                    }
                    currentCoroutineContext().ensureActive()
                    val bitmap = draw(networkMap = true)
                    currentCoroutineContext().ensureActive()
                    if (bitmap != null) rendered = bitmap
                    if (!hasMissingTiles()) break
                    attempt++
                    if (attempt < 3) delay(750)
                }
            }
        }
    }
    Box(modifier.then(if (transparentBackground) Modifier else Modifier.background(Color(0xFF1B1F3B)))) {
        rendered?.let { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = "ตัวอย่างตราประทับ Stampak",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }
    }
}
