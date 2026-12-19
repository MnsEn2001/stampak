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
    transparentBackground: Boolean = false
) {
    val context = LocalContext.current
    var rendered by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(model, source, language) {
        // หน่วงสั้น ๆ เพื่อรวมการเปลี่ยนแปลงที่ถี่เกินไปให้เรนเดอร์ครั้งเดียว
        delay(150)
        currentCoroutineContext().ensureActive()
        val rawW = (source?.width ?: 1200).coerceAtLeast(1)
        val rawH = (source?.height ?: 1600).coerceAtLeast(1)
        val scale = minOf(1f, 720f / rawW, 960f / rawH)
        val targetW = (rawW * scale).toInt().coerceAtLeast(1)
        val targetH = (rawH * scale).toInt().coerceAtLeast(1)
        val bitmap = withContext(Dispatchers.Default) {
            runCatching {
                StampBitmapRenderer.render(
                    context = context,
                    model = model,
                    source = source?.asAndroidBitmap(),
                    width = targetW,
                    height = targetH,
                    language = language,
                    cacheOnlyMap = source == null
                ).asImageBitmap()
            }.getOrNull()
        }
        currentCoroutineContext().ensureActive()
        rendered = bitmap
    }
    Box(modifier.then(if (transparentBackground) Modifier else Modifier.background(Color(0xFF111827)))) {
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
