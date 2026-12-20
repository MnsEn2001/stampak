package dev.orqen.stampak

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val context = LocalContext.current
            val initialSettings = remember(context) { AppPreferences.loadSettings(context) }
            StampakTheme(darkTheme = initialSettings.darkTheme) {
                StampakApp()
            }
        }
    }
}

private enum class AppTab { CAMERA, GALLERY, TEMPLATES, SETTINGS }

private val AppTab.label: String
    get() = when (this) {
        AppTab.CAMERA -> "กล้อง"
        AppTab.GALLERY -> "แกลเลอรี"
        AppTab.TEMPLATES -> "เทมเพลต"
        AppTab.SETTINGS -> "ตั้งค่า"
    }

private val AppTab.iconRes: Int
    get() = when (this) {
        AppTab.CAMERA -> R.drawable.ic_tab_camera
        AppTab.GALLERY -> R.drawable.ic_tab_gallery
        AppTab.TEMPLATES -> R.drawable.ic_tab_templates
        AppTab.SETTINGS -> R.drawable.ic_tab_settings
    }

private val AppTab.subtitle: String
    get() = when (this) {
        AppTab.CAMERA -> "ถ่ายภาพพร้อมแสตมป์"
        AppTab.GALLERY -> "จัดการและค้นหาภาพที่บันทึกไว้"
        AppTab.TEMPLATES -> "เลือกสไตล์แสตมป์ให้เหมาะกับงาน"
        AppTab.SETTINGS -> "ปรับการแสดงผล การบันทึก และการส่งออก"
    }

@Composable
private fun StampakApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(AppTab.CAMERA) }
    val initialPrefs = remember(context) {
        AppPreferences.loadSettings(context) to AppPreferences.loadTemplates(context)
    }
    var settings by remember { mutableStateOf(initialPrefs.first) }
    var templates by remember { mutableStateOf(initialPrefs.second) }
    var photos by remember { mutableStateOf<List<PhotoRecord>>(emptyList()) }
    LaunchedEffect(Unit) {
        photos = withContext(Dispatchers.IO) {
            runCatching { PhotoRepository.listPhotos(context.applicationContext) }.getOrDefault(emptyList())
        }
    }
    var editingRecord by remember { mutableStateOf<PhotoRecord?>(null) }
    var pickerMessage by remember { mutableStateOf<String?>(null) }

    fun saveSettings(updated: AppSettings) {
        settings = updated
        AppPreferences.saveSettings(context, updated)
    }

    fun reloadPhotos() {
        val appContext = context.applicationContext
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching { PhotoRepository.listPhotos(appContext) }.getOrDefault(emptyList())
            }
            photos = loaded
        }
    }

    fun reloadTemplates() {
        val appContext = context.applicationContext
        scope.launch {
            templates = withContext(Dispatchers.IO) {
                runCatching { AppPreferences.loadTemplates(appContext) }.getOrDefault(TemplateCatalog.builtIns)
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val record = withContext(Dispatchers.IO) {
                    runCatching {
                        PhotoRepository.importPhoto(
                            context = context.applicationContext,
                            uri = uri,
                            settings = settings,
                            template = AppPreferences.defaultTemplate(context, settings),
                            language = settings.language
                        )
                    }.getOrNull()
                }
                if (record != null) {
                    pickerMessage = "นำเข้าภาพจากเครื่องแล้ว ภาพนำเข้าจะไม่ถูกระบุว่าเป็นภาพที่ยืนยันผ่าน Stampak"
                    reloadPhotos()
                    editingRecord = record
                } else {
                    pickerMessage = "นำเข้าภาพไม่สำเร็จ ลองเลือกรูปอื่น"
                }
            }
        }
    }

    val isThai = settings.language == AppLanguage.TH
    val sampleModel = remember(settings.language, settings.datePattern, settings.timePattern, settings.yearEra) {
        StampFormat.withTimestamp(
            model = StampModel(
                title = if (isThai) "กรุงเทพมหานคร" else "Bangkok",
                place = if (isThai) "ประเทศไทย" else "Thailand",
                caption = if (isThai) "ตัวอย่างรูปแบบแสตมป์" else "Stamp template preview",
                // พิกัดเดโมสำหรับภาพตัวอย่างเท่านั้น ไม่ถูกบันทึกลงเทมเพลตหรือภาพจริง
                latText = "13.75633",
                lngText = "100.50177",
                lat = 13.75633,
                lng = 100.50177,
                zoom = 12
            ),
            millis = System.currentTimeMillis(),
            language = settings.language,
            datePattern = settings.datePattern,
            timePattern = settings.timePattern,
            yearEra = settings.yearEra,
            timezoneId = java.util.TimeZone.getDefault().id
        )
    }

    val showMainTopBar = editingRecord == null && tab != AppTab.CAMERA
    Scaffold(
        topBar = {
            if (showMainTopBar) {
                StampakTopBar(title = tab.label, subtitle = tab.subtitle)
            }
        },
        bottomBar = {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                NavigationBar {
                    AppTab.values().forEach { item ->
                        val selected = tab == item && editingRecord == null
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                editingRecord = null
                                tab = item
                            },
                            icon = {
                                Icon(
                                    painter = painterResource(item.iconRes),
                                    contentDescription = item.label,
                                    modifier = Modifier.size(23.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            val record = editingRecord
            if (record != null) {
                RecordEditorScreen(
                    record = record,
                    settings = settings,
                    onBack = {
                        editingRecord = null
                        reloadPhotos()
                    },
                    onSaved = { updated ->
                        editingRecord = updated
                        reloadPhotos()
                    }
                )
            } else {
                when (tab) {
                    AppTab.CAMERA -> CameraScreen(
                        settings = settings,
                        templates = templates,
                        onCaptured = {
                            reloadPhotos()
                            tab = AppTab.GALLERY
                        },
                        onOpenGallery = { tab = AppTab.GALLERY },
                        onOpenSettings = { tab = AppTab.SETTINGS },
                        onOpenEditor = { tab = AppTab.GALLERY }
                    )

                    AppTab.GALLERY -> Column(Modifier.fillMaxSize()) {
                        pickerMessage?.let { message ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(message, modifier = Modifier.weight(1f))
                                TextButton(onClick = { pickerMessage = null }) { Text("ปิด") }
                            }
                        }
                        GalleryScreen(
                            settings = settings,
                            photos = photos,
                            onPhotosChanged = { reloadPhotos() },
                            onEdit = { selected -> editingRecord = selected },
                            onImport = { importLauncher.launch("image/*") }
                        )
                    }

                    AppTab.TEMPLATES -> TemplatesScreen(
                        settings = settings,
                        templates = templates,
                        sampleModel = sampleModel,
                        onTemplatesChanged = { reloadTemplates() },
                        onSettingsChanged = { saveSettings(it) }
                    )

                    AppTab.SETTINGS -> SettingsScreen(
                        settings = settings,
                        templates = templates,
                        onSettingsChanged = { saveSettings(it) }
                    )
                }
            }
        }
    }
}

/**
 * หน้าแก้ไขภาพที่บันทึกไว้: ใช้ originalImagePath เป็นแหล่งภาพเสมอ
 * และบันทึกเฉพาะ editable metadata ส่วนข้อมูลจริง ณ เวลาถ่ายไม่ถูกแก้ไข
 */
@Composable
private fun RecordEditorScreen(
    record: PhotoRecord,
    settings: AppSettings,
    onBack: () -> Unit,
    onSaved: (PhotoRecord) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var model by remember(record.photoId) { mutableStateOf(record.editable) }
    var photo by remember(record.photoId) { mutableStateOf<ImageBitmap?>(null) }
    var status by remember(record.photoId) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val uploadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null && !busy) {
            scope.launch {
                busy = true
                status = "กำลังอัปโหลดรูป..."
                val outcome = withContext(Dispatchers.IO) {
                    runCatching {
                        val imported = PhotoRepository.importPhoto(
                            context = context.applicationContext,
                            uri = uri,
                            settings = settings,
                            template = AppPreferences.defaultTemplate(
                                context.applicationContext,
                                settings
                            ),
                            language = settings.language
                        ) ?: return@runCatching null
                        val fresh = imported.editable
                        val carryModel = model.copy(
                            photoNumber = fresh.photoNumber,
                            dateText = fresh.dateText,
                            timeText = fresh.timeText,
                            weekdayText = fresh.weekdayText,
                            timestampMillis = fresh.timestampMillis,
                            timezoneId = fresh.timezoneId,
                            latText = fresh.latText,
                            lngText = fresh.lngText,
                            lat = fresh.lat,
                            lng = fresh.lng,
                            accuracyMeters = fresh.accuracyMeters,
                            altitudeMeters = fresh.altitudeMeters,
                            addressCountry = fresh.addressCountry,
                            addressProvince = fresh.addressProvince,
                            addressDistrict = fresh.addressDistrict,
                            addressSubdistrict = fresh.addressSubdistrict,
                            addressStreet = fresh.addressStreet,
                            addressPostal = fresh.addressPostal,
                            addressPlaceName = fresh.addressPlaceName
                        )
                        PhotoRepository.saveEdits(
                            context = context.applicationContext,
                            record = imported,
                            updatedEditable = carryModel,
                            action = "upload",
                            summary = "อัปโหลดรูปใหม่เพื่อแก้ไข",
                            templateId = imported.watermarkTemplateId
                        )
                    }
                }
                busy = false
                outcome.onSuccess { saved ->
                    if (saved != null) {
                        status = "อัปโหลดรูปใหม่แล้ว"
                        onSaved(saved)
                    } else {
                        status = "อัปโหลดรูปไม่สำเร็จ ลองเลือกรูปอื่น"
                    }
                }.onFailure {
                    status = "อัปโหลดรูปไม่สำเร็จ: ${it.message ?: "ไม่ทราบสาเหตุ"}"
                }
            }
        }
    }

    LaunchedEffect(record.photoId) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                PhotoRepository.loadOriginalBitmap(record, 1600)?.asImageBitmap()
            }.getOrNull()
        }
        photo = loaded
        if (loaded == null) status = "เปิดภาพต้นฉบับไม่ได้"
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(enabled = !busy, onClick = onBack) { Text("ย้อนกลับ") }
            Text(
                text = when {
                    record.originalMetadata.source == PhotoSource.IMPORTED -> "ภาพนำเข้า • ไม่ใช่ภาพยืนยันจาก Stampak"
                    record.isEdited -> "แก้ไขแล้ว • เก็บข้อมูลต้นฉบับไว้"
                    else -> "ข้อมูลจริง ณ เวลาที่บันทึกภาพ"
                },
                modifier = Modifier.weight(1f)
            )
            if (record.isEdited) {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            val restored = withContext(Dispatchers.IO) {
                                runCatching { PhotoRepository.restoreOriginal(context.applicationContext, record) }.getOrNull()
                            }
                            busy = false
                            if (restored != null) {
                                model = restored.editable
                                status = "คืนค่าข้อมูลจริงทั้งหมดแล้ว"
                                onSaved(restored)
                            } else {
                                status = "คืนค่าข้อมูลต้นฉบับไม่สำเร็จ"
                            }
                        }
                    }
                ) { Text("คืนค่าต้นฉบับ") }
            }
        }

        StampEditorScreen(
            model = model,
            photo = photo,
            statusMessage = status,
            busy = busy,
            language = settings.language,
            preferCurrentLocation = record.originalMetadata.source == PhotoSource.IMPORTED,
            onModelChange = { model = it },
            onTakePhoto = {
                status = "ภาพที่บันทึกแล้วจะไม่ถูกเขียนทับ ใช้การนำเข้าภาพใหม่หากต้องการเปลี่ยนภาพต้นฉบับ"
            },
            onPickPhoto = {
                if (!busy) {
                    status = null
                    uploadLauncher.launch("image/*")
                }
            },
            onClearPhoto = {
                status = "ไม่ลบภาพต้นฉบับจากการแก้ไขตราประทับ"
            },
            onSave = {
                val lat = parseLatitude(model.latText)
                val lng = parseLongitude(model.lngText)
                if (lat == null || lng == null) {
                    status = "แก้พิกัดให้ถูกต้องก่อนบันทึกภาพ"
                } else if (!busy) {
                    val snapshot = model.copy(lat = lat, lng = lng)
                    scope.launch {
                        busy = true
                        val outcome = withContext(Dispatchers.IO) {
                            runCatching {
                                val saved = PhotoRepository.saveEdits(
                                    context = context.applicationContext,
                                    record = record,
                                    updatedEditable = snapshot,
                                    action = "edit_export",
                                    summary = "แก้ไขข้อมูลแสตมป์และส่งออกภาพใหม่จากภาพต้นฉบับ",
                                    templateId = settings.defaultTemplateId.takeIf { record.watermarkTemplateId != it }
                                )
                                val original = PhotoRepository.loadOriginalBitmap(record, 3200)
                                val (outW, outH) = if (original != null) {
                                    PhotoRepository.scaledTargetSize(original.width, original.height, settings.exportResolution)
                                } else {
                                    1200 to 1600
                                }
                                val output = StampBitmapRenderer.render(
                                    context = context.applicationContext,
                                    model = snapshot,
                                    source = original,
                                    width = outW,
                                    height = outH,
                                    language = settings.language
                                )
                                try {
                                    val exported = MediaUtils.writeExportFile(
                                        context = context.applicationContext,
                                        bitmap = output,
                                        format = settings.exportFormat,
                                        quality = settings.exportQuality,
                                        baseName = "stampak_${saved.photoId}"
                                    )
                                    MediaUtils.saveBitmapToGallery(
                                        context = context.applicationContext,
                                        bitmap = output,
                                        format = settings.exportFormat,
                                        quality = settings.exportQuality,
                                        displayName = exported.nameWithoutExtension + "_gallery"
                                    )
                                    PhotoRepository.setExportedPath(context.applicationContext, saved, exported.absolutePath)
                                } finally {
                                    output.recycle()
                                    original?.recycle()
                                }
                            }
                        }
                        busy = false
                        outcome.onSuccess { saved ->
                            onSaved(saved)
                            status = "บันทึกการแก้ไขและส่งภาพใหม่ลงคลังภาพแล้ว"
                        }.onFailure {
                            status = "บันทึกไม่สำเร็จ: ${it.message ?: "ไม่ทราบสาเหตุ"}"
                        }
                    }
                }
            },
            onShare = {
                val lat = parseLatitude(model.latText)
                val lng = parseLongitude(model.lngText)
                if (lat == null || lng == null) {
                    status = "แก้พิกัดให้ถูกต้องก่อนแชร์"
                } else if (!busy) {
                    val snapshot = model.copy(lat = lat, lng = lng)
                    scope.launch {
                        busy = true
                        val outcome = withContext(Dispatchers.IO) {
                            runCatching {
                                val original = PhotoRepository.loadOriginalBitmap(record, 3200)
                                val (outW, outH) = if (original != null) {
                                    PhotoRepository.scaledTargetSize(original.width, original.height, settings.exportResolution)
                                } else {
                                    1200 to 1600
                                }
                                val output = StampBitmapRenderer.render(
                                    context = context.applicationContext,
                                    model = snapshot,
                                    source = original,
                                    width = outW,
                                    height = outH,
                                    language = settings.language
                                )
                                try {
                                    MediaUtils.writeShareFile(
                                        context = context.applicationContext,
                                        bitmap = output,
                                        format = settings.exportFormat,
                                        quality = settings.exportQuality
                                    )
                                } finally {
                                    output.recycle()
                                    original?.recycle()
                                }
                            }
                        }
                        busy = false
                        outcome.onSuccess { uri ->
                            runCatching { MediaUtils.launchShare(context, uri, settings.exportFormat.mimeType) }
                                .onFailure {
                                    status = "เปิดหน้าจอแชร์ไม่สำเร็จ: ${it.message ?: "ไม่ทราบสาเหตุ"}"
                                }
                        }.onFailure {
                            status = "เตรียมภาพแชร์ไม่สำเร็จ: ${it.message ?: "ไม่ทราบสาเหตุ"}"
                        }
                    }
                }
            }
        )
    }
}
