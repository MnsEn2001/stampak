package dev.orqen.stampak

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Composable
fun CameraScreen(
    settings: AppSettings,
    templates: List<StampTemplate>,
    onCaptured: (PhotoRecord) -> Unit,
    onOpenGallery: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenEditor: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val provider = remember { LocationProvider(context) }
    var location by remember { mutableStateOf(LocationState()) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var askedPermission by rememberSaveable { mutableStateOf(false) }
    var hasCamera by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var hasLocation by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasCamera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasLocation = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
    LaunchedEffect(Unit) {
        if (!askedPermission && (!hasCamera || !hasLocation)) {
            askedPermission = true
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.CAMERA,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }
    DisposableEffect(provider, hasLocation) {
        val active = hasLocation
        if (active) {
            provider.start { location = it }
        } else {
            location = LocationState(gpsStatus = GpsStatus.PERMISSION_REQUIRED)
        }
        onDispose {
            if (active) provider.stop()
        }
    }
    DisposableEffect(provider) {
        onDispose { provider.close() }
    }
    // เมื่อผู้ใช้กลับมาจากหน้าตั้งค่าสิทธิ์ ให้ตรวจสถานะสิทธิ์อีกครั้งและขอผูกกล้องทันที
    val lifecycle = lifecycleOwner.lifecycle
    DisposableEffect(lifecycle) {
        val observer = object : androidx.lifecycle.LifecycleEventObserver {
            override fun onStateChanged(source: androidx.lifecycle.LifecycleOwner, event: androidx.lifecycle.Lifecycle.Event) {
                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    val grantedCamera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    val grantedLocation = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    if (grantedCamera != hasCamera) hasCamera = grantedCamera
                    if (grantedLocation != hasLocation) hasLocation = grantedLocation
                }
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(settings.timePattern) {
        val showsSeconds = settings.timePattern == TimePattern.H24_HMS || settings.timePattern == TimePattern.H12_HMS
        while (true) {
            val current = System.currentTimeMillis()
            // ไม่แสดงวินาที: ปัดเวลาเป็นต้นนาที ค่า state จึงไม่เปลี่ยนถ้าไม่ข้ามนาที
            now = if (showsSeconds) current else current - (current % 60_000L)
            delay(if (showsSeconds) 1_000L else 5_000L)
        }
    }

    val template = remember(settings.defaultTemplateId, templates) {
        templates.firstOrNull { it.id == settings.defaultTemplateId } ?: TemplateCatalog.builtIns.first()
    }
    val photoNumber = remember { PhotoRepository.newPhotoId() }
    val metadata = OriginalMetadata(
        capturedAtMillis = now,
        timezoneId = TimeZone.getDefault().id,
        latitude = location.latitude,
        longitude = location.longitude,
        accuracyMeters = location.accuracyMeters,
        altitudeMeters = location.altitudeMeters,
        headingDegrees = location.headingDegrees,
        address = location.address,
        source = PhotoSource.CAMERA
    )
    val previewModel = remember(metadata, settings, template, settings.language) {
        StampFormat.buildModelFromMetadata(
            metadata = metadata,
            settings = settings,
            language = settings.language,
            template = template.visuals,
            photoNumber = photoNumber
        )
    }

    var lensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashOn by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(0f) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraControl by remember { mutableStateOf<CameraControl?>(null) }
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(previewView) {
        previewView.setOnTouchListener { _, event ->
            if (event.action == android.view.MotionEvent.ACTION_UP && cameraControl != null) {
                runCatching {
                    val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                    cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                }
            }
            true
        }
        onDispose { previewView.setOnTouchListener(null) }
    }

    // ผูกกล้องครั้งเดียวต่อการเปลี่ยนเลนส์ ไม่ผูกใหม่ทุกเฟรมหรือทุกวินาที
    LaunchedEffect(hasCamera, lensFacing, settings.cameraQuality) {
        if (!hasCamera) {
            imageCapture = null
            cameraControl = null
            return@LaunchedEffect
        }
        runCatching {
            val cameraProvider = awaitCameraProvider(context)
            withContext(Dispatchers.Main.immediate) {
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val capture = ImageCapture.Builder()
                    .apply {
                        when (settings.cameraQuality) {
                            CameraQuality.STANDARD -> setTargetResolution(android.util.Size(1280, 960))
                            CameraQuality.HIGH -> setTargetResolution(android.util.Size(1920, 1440))
                            CameraQuality.MAX -> Unit
                        }
                    }
                    .build()
                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.Builder().requireLensFacing(lensFacing).build(),
                    preview,
                    capture
                )
                imageCapture = capture
                cameraControl = camera.cameraControl
                camera.cameraControl.enableTorch(torchOn)
                camera.cameraControl.setLinearZoom(zoom.coerceIn(0f, 1f))
                capture.flashMode = if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
            }
        }.onFailure { status = "เปิดกล้องไม่สำเร็จ: ${it.message}" }
    }

    LaunchedEffect(flashOn) {
        runCatching {
            imageCapture?.flashMode = if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        }
    }

    LaunchedEffect(torchOn) {
        runCatching { cameraControl?.enableTorch(torchOn) }
    }

    LaunchedEffect(zoom) {
        runCatching { cameraControl?.setLinearZoom(zoom.coerceIn(0f, 1f)) }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (hasCamera) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { previewView }
            )
            StampPreview(
                model = previewModel,
                source = null,
                modifier = Modifier.fillMaxSize(),
                language = settings.language,
                transparentBackground = true
            )
        } else {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("ต้องอนุญาตสิทธิ์กล้องเพื่อถ่ายภาพ", color = Color.White)
                TextButton(onClick = {
                    permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION))
                }) { Text("อนุญาตสิทธิ์") }
            }
        }

        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(150.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xB3000000), Color.Transparent)
                    )
                )
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(220.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0xCC000000))
                    )
                )
        )
        Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(16.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_stampak_logo),
                        contentDescription = "Stampak logo",
                        modifier = Modifier.size(26.dp)
                    )
                    Column {
                    Text(
                        text = "STAMPAK",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.2.sp
                    )
                    Text(
                        text = if (settings.language == AppLanguage.TH) "กล้องถ่ายภาพ" else "CAMERA",
                        color = Color(0xFFFFC7AD),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.3.sp
                    )
                }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onOpenGallery) { Text("แกลเลอรี", color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, fontWeight = FontWeight.Medium) }
                    TextButton(onClick = onOpenEditor) { Text("แก้ไข", color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, fontWeight = FontWeight.Medium) }
                    TextButton(onClick = onOpenSettings) { Text("ตั้งค่า", color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, fontWeight = FontWeight.Medium) }
                }
            }
            Text(
                text = location.statusText(settings.language) + " · " + location.addressStatus.text(settings.language),
                color = Color.White,
                fontSize = 13.sp,
                modifier = Modifier.background(Color(0xAA111827), RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 5.dp)
            )
            status?.let {
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xB3000000))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(it, color = Color(0xFFFFD166), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Slider(
                value = zoom,
                onValueChange = { zoom = it },
                modifier = Modifier.fillMaxWidth(0.6f),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                )
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = {
                    lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                }) { Text("สลับกล้อง", color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, fontWeight = FontWeight.Medium) }
                TextButton(onClick = { flashOn = !flashOn }) { Text(if (flashOn) "แฟลชเปิด" else "แฟลชปิด", color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, fontWeight = FontWeight.Medium) }
                Button(
                    onClick = {
                        if (busy || imageCapture == null) return@Button
                        busy = true
                        status = null
                        val capturedAt = System.currentTimeMillis()
                        val locSnapshot = location
                        val target = MediaUtils.createCameraTarget(context)
                        val options = ImageCapture.OutputFileOptions.Builder(target.first).build()
                        imageCapture?.takePicture(
                            options,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    scope.launch {
                                        val record = withContext(Dispatchers.IO) {
                                            PhotoRepository.createFromCamera(
                                                context = context,
                                                capturedFile = target.first,
                                                location = locSnapshot,
                                                capturedAtMillis = capturedAt,
                                                settings = settings,
                                                template = template,
                                                language = settings.language
                                            )
                                        }
                                        target.first.delete()
                                        busy = false
                                        if (record != null) onCaptured(record) else status = "บันทึกภาพไม่สำเร็จ"
                                    }
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    target.first.delete()
                                    busy = false
                                    status = "ถ่ายภาพไม่สำเร็จ: ${exception.message}"
                                }
                            }
                        )
                    },
                    modifier = Modifier.size(78.dp).clip(CircleShape),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White)
                ) { Text(if (busy) "…" else "ถ่าย", color = Color(0xFF141830), fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                TextButton(onClick = { torchOn = !torchOn }) {
                    Text(if (torchOn) "ไฟฉายเปิด" else "ไฟฉายปิด", color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                TextButton(onClick = onOpenGallery) { Text("รูป", color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, fontWeight = FontWeight.Medium) }
            }
        }
    }
}

/** รอ ProcessCameraProvider โดยไม่บล็อก Main Thread */
private suspend fun awaitCameraProvider(context: android.content.Context): ProcessCameraProvider =
    suspendCancellableCoroutine { continuation ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                try {
                    val provider = future.get()
                    if (continuation.isActive) continuation.resume(provider)
                } catch (error: Throwable) {
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }
