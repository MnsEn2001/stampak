package dev.orqen.stampak

import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            StampakTheme {
                StampakApp()
            }
        }
    }
}

@Composable
private fun StampakTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Color(0xFF1F2937),
            onPrimary = Color.White,
            background = Color(0xFFF4F0E8),
            surface = Color(0xFFFFFBF4),
            onSurface = Color(0xFF1F2937),
            onBackground = Color(0xFF1F2937)
        ),
        content = content
    )
}

@Composable
private fun StampakApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var model by remember { mutableStateOf(ModelStore.load(context)) }
    var photo by remember { mutableStateOf<ImageBitmap?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(model) {
        ModelStore.save(context, model)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (success && file != null) {
            scope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    MediaUtils.loadSampledBitmapFromFile(file, 1800)
                }
                if (decoded != null) {
                    photo = decoded.asImageBitmap()
                    statusMessage = "อัปเดตรูปพื้นหลังจากกล้องแล้ว"
                } else {
                    statusMessage = "อ่านรูปที่ถ่ายไม่ได้ ลองถ่ายใหม่อีกครั้ง"
                }
                file.delete()
            }
        } else {
            file?.delete()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                val decoded = withContext(Dispatchers.IO) {
                    runCatching { MediaUtils.loadSampledBitmap(context, uri, 1800) }.getOrNull()
                }
                busy = false
                if (decoded != null) {
                    photo = decoded.asImageBitmap()
                    statusMessage = "อัปเดตรูปพื้นหลังจากแกลเลอรีแล้ว"
                } else {
                    statusMessage = "เปิดรูปนี้ไม่ได้ ลองเลือกรูปอื่น"
                }
            }
        }
    }

    fun renderStamp(currentModel: StampModel, currentPhoto: ImageBitmap?): Bitmap =
        StampBitmapRenderer.render(context.applicationContext, currentModel, currentPhoto?.asAndroidBitmap())

    StampEditorScreen(
        model = model,
        photo = photo,
        statusMessage = statusMessage,
        busy = busy,
        onModelChange = { model = it },
        onTakePhoto = {
            runCatching { MediaUtils.createCameraTarget(context) }
                .onSuccess { (file, uri) ->
                    pendingCameraFile = file
                    cameraLauncher.launch(uri)
                }
                .onFailure { statusMessage = "เปิดกล้องไม่สำเร็จ: ${it.message ?: "ไม่ทราบสาเหตุ"}" }
        },
        onPickPhoto = {
            runCatching { galleryLauncher.launch("image/*") }
                .onFailure { statusMessage = "เปิดแกลเลอรีไม่สำเร็จ: ${it.message ?: "ไม่ทราบสาเหตุ"}" }
        },
        onClearPhoto = {
            photo = null
            statusMessage = "ลบรูปพื้นหลังแล้ว กลับไปใช้พื้นหลังสีตามธีม"
        },
        onSave = {
            val lat = parseLatitude(model.latText)
            val lng = parseLongitude(model.lngText)
            if (lat == null || lng == null) {
                statusMessage = "แก้พิกัดให้ถูกต้องก่อนบันทึกภาพ"
            } else if (!busy) {
                val snapshotModel = model.copy(lat = lat, lng = lng)
                val snapshotPhoto = photo
                scope.launch {
                    busy = true
                    val outcome = withContext(Dispatchers.IO) {
                        runCatching {
                            val output = renderStamp(snapshotModel, snapshotPhoto)
                            try {
                                MediaUtils.saveBitmapToGallery(context.applicationContext, output)
                            } finally {
                                output.recycle()
                            }
                        }
                    }
                    busy = false
                    statusMessage = outcome.getOrElse {
                        "บันทึกไม่สำเร็จ: ${it.message ?: "ไม่ทราบสาเหตุ"}"
                    }
                }
            }
        },
        onShare = {
            val lat = parseLatitude(model.latText)
            val lng = parseLongitude(model.lngText)
            if (lat == null || lng == null) {
                statusMessage = "แก้พิกัดให้ถูกต้องก่อนแชร์"
            } else if (!busy) {
                val snapshotModel = model.copy(lat = lat, lng = lng)
                val snapshotPhoto = photo
                scope.launch {
                    busy = true
                    val outcome = withContext(Dispatchers.IO) {
                        runCatching {
                            val output = renderStamp(snapshotModel, snapshotPhoto)
                            try {
                                MediaUtils.writeShareFile(context.applicationContext, output)
                            } finally {
                                output.recycle()
                            }
                        }
                    }
                    busy = false
                    outcome.onSuccess { uri ->
                        runCatching { MediaUtils.launchShare(context, uri) }
                            .onFailure { statusMessage = "เปิดหน้าจอแชร์ไม่สำเร็จ: ${it.message ?: "ไม่ทราบสาเหตุ"}" }
                    }.onFailure {
                        statusMessage = "เตรียมภาพแชร์ไม่สำเร็จ: ${it.message ?: "ไม่ทราบสาเหตุ"}"
                    }
                }
            }
        }
    )
}
