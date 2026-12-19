package dev.orqen.stampak

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun GalleryScreen(
    settings: AppSettings,
    photos: List<PhotoRecord>,
    onPhotosChanged: () -> Unit,
    onEdit: (PhotoRecord) -> Unit,
    onImport: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var gridMode by remember { mutableStateOf(true) }
    var newestEdited by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<PhotoRecord?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val filtered = remember(photos, query, newestEdited) {
        val q = query.trim().lowercase(Locale.getDefault())
        photos.filter { record ->
            q.isBlank() || listOf(
                record.photoId,
                record.editable.title,
                record.editable.place,
                record.editable.caption,
                record.editable.note,
                record.editable.company,
                record.editable.employee,
                record.editable.jobDetail,
                record.editable.dateText
            ).any { it.lowercase(Locale.getDefault()).contains(q) }
        }.sortedByDescending { if (newestEdited) it.updatedAtMillis else it.createdAtMillis }
    }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("ค้นหาสถานที่ วันที่ หรือข้อความ") },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.padding(4.dp))
            Button(onClick = { gridMode = !gridMode }) { Text(if (gridMode) "รายการ" else "ตาราง") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            TextButton(onClick = { newestEdited = false }) { Text(if (!newestEdited) "● ตามเวลาถ่าย" else "ตามเวลาถ่าย") }
            TextButton(onClick = { newestEdited = true }) { Text(if (newestEdited) "● ตามเวลาแก้ไข" else "ตามเวลาแก้ไข") }
            TextButton(onClick = onImport) { Text("นำเข้าภาพ") }
        }
        message?.let { Text(it, color = Color(0xFFB45309), fontSize = 13.sp) }
        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("ยังไม่มีภาพที่บันทึกไว้")
            }
        } else if (gridMode) {
            LazyVerticalGrid(columns = GridCells.Adaptive(150.dp), modifier = Modifier.fillMaxSize()) {
                items(filtered, key = { it.photoId }) { record ->
                    GalleryTile(record, settings) { detail = record }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(filtered, key = { it.photoId }) { record ->
                    GalleryRow(record) { detail = record }
                }
            }
        }
    }

    detail?.let { record ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(record.photoId) },
            text = {
                Column {
                    StampPreview(
                        model = record.editable,
                        source = rememberThumb(record, 1200),
                        modifier = Modifier.fillMaxWidth().aspectRatio(0.75f),
                        language = settings.language
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(if (record.isEdited) "สถานะ: ข้อมูลผ่านการแก้ไข" else if (record.originalMetadata.source == PhotoSource.CAMERA) "สถานะ: ภาพถ่ายจาก Stampak (ยังไม่แก้ไข)" else "สถานะ: ภาพนำเข้า (ไม่ใช่ภาพถ่ายยืนยันจาก Stampak)", fontWeight = FontWeight.Bold)
                    Text("ข้อมูลจริง ณ เวลาบันทึก: ${formatTime(record.originalMetadata.capturedAtMillis)}")
                    Text("พิกัดจริง: ${record.originalMetadata.latitude?.let { String.format(Locale.US, "%.5f", it) } ?: "ไม่มี"} , ${record.originalMetadata.longitude?.let { String.format(Locale.US, "%.5f", it) } ?: "ไม่มี"}")
                    Text("แก้ไขล่าสุด: ${formatTime(record.updatedAtMillis)}")
                    Text("ประวัติ: ${record.editHistory.size} รายการ")
                    record.editHistory.takeLast(5).forEach {
                        Text("• ${formatTime(it.timestampMillis)} ${it.summary}", fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { detail = null; onEdit(record) }) { Text("แก้ไข") }
                    TextButton(onClick = {
                        scope.launch {
                            val copy = withContext(Dispatchers.IO) { PhotoRepository.duplicatePhoto(context, record) }
                            message = if (copy != null) "ทำสำเนาแล้ว" else "ทำสำเนาไม่สำเร็จ"
                            onPhotosChanged()
                            detail = null
                        }
                    }) { Text("ทำสำเนา") }
                    TextButton(onClick = {
                        scope.launch {
                            val result = shareRecord(context, record, settings)
                            message = result
                        }
                    }) { Text("แชร์") }
                    TextButton(onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { PhotoRepository.deletePhoto(context, record.photoId) }
                            detail = null
                            message = "ลบภาพแล้ว"
                            onPhotosChanged()
                        }
                    }) { Text("ลบ", color = Color(0xFFB91C1C)) }
                }
            },
            dismissButton = { TextButton(onClick = { detail = null }) { Text("ปิด") } }
        )
    }
}

private object ThumbCache {
    private val cache = object : android.util.LruCache<String, ImageBitmap>(24) {}
    fun get(key: String): ImageBitmap? = cache.get(key)
    fun put(key: String, bitmap: ImageBitmap) {
        cache.put(key, bitmap)
    }
}

@Composable
private fun rememberThumb(record: PhotoRecord, maxDimension: Int): ImageBitmap? {
    val key = "${record.photoId}:${record.updatedAtMillis}:$maxDimension"
    val bitmap by produceState<ImageBitmap?>(ThumbCache.get(key), key) {
        if (value == null) {
            val loaded = withContext(Dispatchers.IO) {
                PhotoRepository.loadOriginalBitmap(record, maxDimension)?.asImageBitmap()
            }
            if (loaded != null) ThumbCache.put(key, loaded)
            value = loaded
        }
    }
    return bitmap
}

@Composable
private fun GalleryTile(record: PhotoRecord, settings: AppSettings, onClick: () -> Unit) {
    Column(
        Modifier.padding(4.dp).background(Color(0xFF1F2937), RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(6.dp)
    ) {
        val thumb = rememberThumb(record, 480)
        if (thumb != null) {
            Image(
                bitmap = thumb,
                contentDescription = record.photoId,
                modifier = Modifier.fillMaxWidth().aspectRatio(0.75f),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(Modifier.fillMaxWidth().aspectRatio(0.75f).background(Color(0xFF374151)))
        }
        Text(record.editable.title.ifBlank { record.photoId }, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
        Text(if (record.isEdited) "ผ่านการแก้ไข" else "ต้นฉบับ", color = if (record.isEdited) Color(0xFFFFD166) else Color(0xFF93C5FD), fontSize = 11.sp)
    }
}

@Composable
private fun GalleryRow(record: PhotoRecord, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).background(Color(0xFF1F2937), RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val thumb = rememberThumb(record, 220)
        if (thumb != null) {
            Image(bitmap = thumb, contentDescription = record.photoId, modifier = Modifier.height(72.dp).aspectRatio(1f), contentScale = ContentScale.Crop)
        }
        Spacer(Modifier.padding(6.dp))
        Column(Modifier.weight(1f)) {
            Text(record.editable.title.ifBlank { record.editable.place.ifBlank { record.photoId } }, color = Color.White, fontWeight = FontWeight.Bold)
            Text("${record.editable.dateText} ${record.editable.timeText}", color = Color(0xFFD1D5DB), fontSize = 12.sp)
            Text(if (record.isEdited) "ข้อมูลผ่านการแก้ไข" else "ต้นฉบับ", color = if (record.isEdited) Color(0xFFFFD166) else Color(0xFF93C5FD), fontSize = 12.sp)
        }
    }
}

suspend fun renderRecordBitmap(
    context: Context,
    record: PhotoRecord,
    settings: AppSettings,
    language: AppLanguage,
    maxDimension: Int = 0
): Bitmap? {
    val loadSize = if (maxDimension > 0) maxDimension else when (settings.exportResolution) {
        ExportResolution.ORIGINAL, ExportResolution.K4K -> 4096
        ExportResolution.K2 -> 2560
        ExportResolution.FULL_HD -> 1920
    }
    val source = withContext(Dispatchers.IO) { PhotoRepository.loadOriginalBitmap(record, loadSize) } ?: return null
    return try {
        val (w, h) = PhotoRepository.scaledTargetSize(source.width, source.height, settings.exportResolution)
        withContext(Dispatchers.Default) {
            StampBitmapRenderer.render(context, record.editable, source, w, h, language)
        }
    } finally {
        // ภาพต้นฉบับที่ decode ไว้ใช้แค่เรนเดอร์รอบนี้ คืนหน่วยความจำทันที
        if (!source.isRecycled) source.recycle()
    }
}

suspend fun shareRecord(context: Context, record: PhotoRecord, settings: AppSettings): String {
    val bitmap = renderRecordBitmap(context, record, settings, settings.language)
        ?: return "ไม่พบภาพต้นฉบับ"
    return try {
        runCatching {
            val uri = withContext(Dispatchers.IO) {
                MediaUtils.writeShareFile(context, bitmap, settings.exportFormat, settings.exportQuality)
            }
            withContext(Dispatchers.Main) {
                MediaUtils.launchShare(context, uri, settings.exportFormat.mimeType)
            }
            "เปิดหน้าต่างแชร์แล้ว"
        }.getOrElse { "แชร์ไม่สำเร็จ: ${it.message}" }
    } finally {
        if (!bitmap.isRecycled) bitmap.recycle()
    }
}

private fun formatTime(millis: Long): String =
    SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(Date(millis))
