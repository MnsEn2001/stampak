package dev.orqen.stampak

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        text = "ค้นหาสถานที่ วันที่ หรือข้อความ",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                singleLine = true,
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        Text(
                            text = "ล้าง",
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { query = "" }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else null,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { gridMode = !gridMode },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = if (gridMode) "รายการ" else "ตาราง",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GalleryFilterPill(text = "ตามเวลาถ่าย", selected = !newestEdited) { newestEdited = false }
            GalleryFilterPill(text = "ตามเวลาแก้ไข", selected = newestEdited) { newestEdited = true }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when {
                    photos.isEmpty() -> "ยังไม่มีภาพในคลัง"
                    query.isBlank() -> "ภาพทั้งหมด ${photos.size} ภาพ • เรียงตาม${if (newestEdited) "เวลาแก้ไข" else "เวลาถ่าย"}"
                    else -> "พบ ${filtered.size} จาก ${photos.size} ภาพ"
                },
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            TextButton(
                onClick = onImport,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "+ นำเข้าภาพ",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        message?.let {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        if (filtered.isEmpty()) {
            val hasPhotos = photos.isNotEmpty()
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (hasPhotos) "ไม่พบภาพที่ตรงกับคำค้น" else "ยังไม่มีภาพที่บันทึกไว้",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (hasPhotos) {
                            "ลองค้นหาด้วยชื่อสถานที่ วันที่ หรือข้อความอื่น"
                        } else {
                            "ภาพที่ถ่ายหรือนำเข้าจะแสดงที่นี่"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    if (hasPhotos) {
                        OutlinedButton(onClick = { query = "" }, shape = RoundedCornerShape(50)) {
                            Text("ล้างคำค้น")
                        }
                    } else {
                        Button(onClick = onImport, shape = RoundedCornerShape(12.dp)) {
                            Text("นำเข้าภาพ")
                        }
                    }
                }
            }
        } else if (gridMode) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.photoId }) { record ->
                    GalleryTile(record, settings) { detail = record }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.photoId }) { record ->
                    GalleryRow(record) { detail = record }
                }
            }
        }
    }

    detail?.let { record ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = {
                Text(
                    text = record.photoId,
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StampPreview(
                        model = record.editable,
                        source = rememberThumb(record, 1200),
                        modifier = Modifier.fillMaxWidth().aspectRatio(0.75f),
                        language = settings.language
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (record.isEdited) "สถานะ: ข้อมูลผ่านการแก้ไข" else if (record.originalMetadata.source == PhotoSource.CAMERA) "สถานะ: ภาพถ่ายจาก Stampak (ยังไม่แก้ไข)" else "สถานะ: ภาพนำเข้า (ไม่ใช่ภาพถ่ายยืนยันจาก Stampak)",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text("ข้อมูลจริง ณ เวลาบันทึก: ${formatTime(record.originalMetadata.capturedAtMillis)}", style = MaterialTheme.typography.bodySmall)
                    Text("พิกัดจริง: ${record.originalMetadata.latitude?.let { String.format(Locale.US, "%.5f", it) } ?: "ไม่มี"} , ${record.originalMetadata.longitude?.let { String.format(Locale.US, "%.5f", it) } ?: "ไม่มี"}", style = MaterialTheme.typography.bodySmall)
                    Text("แก้ไขล่าสุด: ${formatTime(record.updatedAtMillis)}", style = MaterialTheme.typography.bodySmall)
                    Text("ประวัติ: ${record.editHistory.size} รายการ", style = MaterialTheme.typography.bodySmall)
                    record.editHistory.takeLast(5).forEach {
                        Text(
                            text = "• ${formatTime(it.timestampMillis)} ${it.summary}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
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
                    }
                    Row {
                        TextButton(onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { PhotoRepository.deletePhoto(context, record.photoId) }
                                detail = null
                                message = "ลบภาพแล้ว"
                                onPhotosChanged()
                            }
                        }) { Text("ลบภาพ", color = MaterialTheme.colorScheme.error) }
                        TextButton(onClick = { detail = null }) { Text("ปิด") }
                    }
                }
            }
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
private fun GalleryFilterPill(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = text,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun GalleryTile(record: PhotoRecord, settings: AppSettings, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val imageShape = RoundedCornerShape(11.dp)
    val thumb = rememberThumb(record, 480)
    Column(
        modifier = Modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(6.dp)
    ) {
        if (thumb != null) {
            Image(
                bitmap = thumb,
                contentDescription = record.photoId,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f)
                    .clip(imageShape),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f)
                    .clip(imageShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = record.editable.title.ifBlank { record.photoId },
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(
                    if (record.isEdited) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.tertiaryContainer
                )
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = if (record.isEdited) "ผ่านการแก้ไข" else "ต้นฉบับ",
                color = if (record.isEdited) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onTertiaryContainer,
                style = MaterialTheme.typography.labelSmall
            )
        }
        Spacer(Modifier.height(2.dp))
    }
}

@Composable
private fun GalleryRow(record: PhotoRecord, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val thumb = rememberThumb(record, 220)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (thumb != null) {
            Image(
                bitmap = thumb,
                contentDescription = record.photoId,
                modifier = Modifier
                    .size(68.dp)
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                Modifier
                    .size(68.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = record.editable.title.ifBlank {
                    record.editable.place.ifBlank { record.photoId }
                },
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${record.editable.dateText} ${record.editable.timeText}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = if (record.isEdited) "ข้อมูลผ่านการแก้ไข" else "ต้นฉบับ",
                color = if (record.isEdited) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.tertiary,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold
            )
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
