package dev.orqen.stampak

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.util.TimeZone
import kotlin.math.roundToInt

private val InkColor = Color(0xFF1F2937)
private val MutedInk = Color(0xFF6B655B)
private val PaperBackground = Color(0xFFF4F0E8)
private val SoftPanel = Color(0xFFFFFBF4)
private val LineSoft = Color(0xFFE2DACB)
private val FieldContainer = Color(0xFFFFFDF8)
private val FieldBorder = Color(0xFF9A9082)
private val ErrorInk = Color(0xFFB0493A)

/** สีช่องกรอกที่การันตีความต่างจากพื้นหลังกระดาษ ไม่ขึ้นกับธีมมืด/สว่างของระบบ */
@Composable
private fun editorFieldColors(): TextFieldColors = TextFieldDefaults.outlinedTextFieldColors(
    focusedTextColor = InkColor,
    unfocusedTextColor = InkColor,
    disabledTextColor = MutedInk,
    errorTextColor = InkColor,
    focusedContainerColor = FieldContainer,
    unfocusedContainerColor = FieldContainer,
    disabledContainerColor = Color(0xFFF0EBE0),
    cursorColor = InkColor,
    focusedBorderColor = InkColor,
    unfocusedBorderColor = FieldBorder,
    errorBorderColor = ErrorInk,
    focusedLabelColor = InkColor,
    unfocusedLabelColor = MutedInk,
    errorLabelColor = ErrorInk
)

/**
 * หน้าจอแก้ไขแสตมป์: แก้ไขได้ทั้งข้อความ วันที่ เวลา พิกัด ที่อยู่ แผนที่ และรูปแบบ
 * ค่าที่กรอกในช่องวันที่/เวลาจะถูกแปลงกลับเป็น timestamp จริงเพื่อให้วันในสัปดาห์ตรงเสมอ
 */
@Composable
fun StampEditorScreen(
    model: StampModel,
    photo: ImageBitmap?,
    statusMessage: String?,
    busy: Boolean,
    onModelChange: (StampModel) -> Unit,
    onTakePhoto: () -> Unit,
    onPickPhoto: () -> Unit,
    onClearPhoto: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    language: AppLanguage = AppLanguage.TH,
    preferCurrentLocation: Boolean = false
) {
    val parsedLat = parseLatitude(model.latText)
    val parsedLng = parseLongitude(model.lngText)
    val coordinatesValid = parsedLat != null && parsedLng != null
    val accent = Color(model.accentArgb.toInt())
    val th = language == AppLanguage.TH
    val previewAspect = photo?.let { it.width.toFloat() / it.height.coerceAtLeast(1).toFloat() }
        ?.takeIf { it.isFinite() && it > 0.2f && it < 5f }
        ?: 0.75f

    val context = LocalContext.current
    val locationProvider = remember { LocationProvider(context) }
    var locationState by remember { mutableStateOf(LocationState()) }
    var locationActive by remember { mutableStateOf(false) }
    var locationBusy by remember { mutableStateOf(false) }
    var locationMessage by remember { mutableStateOf<String?>(null) }
    var autoLocationTried by remember(model.photoNumber) { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (hasLocationPermission(context)) {
            locationMessage = if (th) "กำลังค้นหาตำแหน่ง..." else "Searching for location..."
            locationBusy = true
            locationActive = true
        } else {
            locationBusy = false
            locationActive = false
            locationMessage = if (th) "ต้องอนุญาตสิทธิ์ตำแหน่ง" else "Location permission required"
        }
    }

    fun requestCurrentLocation() {
        if (hasLocationPermission(context)) {
            locationMessage = if (th) "กำลังค้นหาตำแหน่ง..." else "Searching for location..."
            locationBusy = true
            locationActive = true
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    DisposableEffect(locationActive, locationProvider) {
        if (locationActive) locationProvider.start { locationState = it } else locationProvider.stop()
        onDispose { if (locationActive) locationProvider.stop() }
    }

    LaunchedEffect(locationState, locationActive) {
        if (!locationActive) return@LaunchedEffect
        val lat = locationState.latitude
        val lng = locationState.longitude
        if (lat != null && lng != null) {
            onModelChange(applyCurrentLocation(model, locationState))
            locationBusy = false
            locationActive = false
            locationProvider.stop()
            locationMessage = if (th) {
                "ใช้พิกัดปัจจุบันแล้ว (${formatLatField(lat)}°, ${formatLngField(lng)}°)"
            } else {
                "Using current location (${formatLatField(lat)}°, ${formatLngField(lng)}°)"
            }
        } else if (locationState.gpsStatus == GpsStatus.PERMISSION_REQUIRED ||
            locationState.gpsStatus == GpsStatus.UNAVAILABLE ||
            locationState.gpsStatus == GpsStatus.GPS_OFF
        ) {
            locationBusy = false
            locationActive = false
            locationProvider.stop()
            locationMessage = locationState.statusText(language)
        }
    }

    LaunchedEffect(locationBusy) {
        if (!locationBusy) return@LaunchedEffect
        delay(15_000)
        if (locationBusy) {
            locationBusy = false
            locationActive = false
            locationProvider.stop()
            locationMessage = if (th) "ค้นหาตำแหน่งไม่สำเร็จ ลองอีกครั้ง" else "Could not get location, try again"
        }
    }

    LaunchedEffect(model.photoNumber, preferCurrentLocation) {
        val missingCoords =
            parseLatitude(model.latText) == null || parseLongitude(model.lngText) == null
        if (!autoLocationTried && (missingCoords || preferCurrentLocation)) {
            autoLocationTried = true
            requestCurrentLocation()
        }
    }

    fun setTimestampNow() {
        val now = System.currentTimeMillis()
        onModelChange(
            StampFormat.withTimestamp(
                model = model,
                millis = now,
                language = language,
                datePattern = model.datePattern,
                timePattern = model.timePattern,
                yearEra = model.yearEra,
                timezoneId = model.timezoneId
            )
        )
    }

    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            surface = SoftPanel,
            onSurface = InkColor,
            surfaceVariant = Color(0xFFEDE6D9),
            onSurfaceVariant = MutedInk,
            background = PaperBackground,
            onBackground = InkColor,
            outline = LineSoft,
            primary = InkColor,
            onPrimary = Color.White
        )
    ) {
    Column(modifier = Modifier.fillMaxSize().background(PaperBackground)) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_stampak_logo),
                        contentDescription = "Stampak logo",
                        modifier = Modifier.size(38.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "STAMPAK",
                            color = InkColor,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 2.sp
                        )
                        Text(
                            text = if (th) "สร้างแสตมป์จากรูปของคุณ ปรับได้ทุกจุด" else "Turn your photo into a stamp, edit anything",
                            color = MutedInk,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFFDBD3C4))
                            .padding(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(previewAspect)
                                .clip(RoundedCornerShape(16.dp))
                        ) {
                            StampPreview(
                                model = model,
                                source = photo,
                                language = language,
                                modifier = Modifier.matchParentSize()
                            )
                            StampTapEditor(
                                model = model,
                                language = language,
                                onModelChange = onModelChange,
                                onUseCurrentLocation = { requestCurrentLocation() },
                                locationBusy = locationBusy,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onTakePhoto,
                            enabled = !busy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = InkColor,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (th) "ถ่ายรูป" else "Camera", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onPickPhoto,
                            enabled = !busy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (th) "อัปโหลดรูป" else "Upload photo", color = InkColor, fontWeight = FontWeight.Bold)
                        }
                        if (photo != null) {
                            TextButton(onClick = onClearPhoto, enabled = !busy) {
                                Text(if (th) "ลบรูป" else "Remove", color = Color(0xFFB0493A), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (statusMessage != null) {
                        Text(
                            text = statusMessage,
                            color = if (coordinatesValid) Color(0xFF2C6A4D) else Color(0xFFB0493A),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFFBF7EE))
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            item {
                SectionCard(title = if (th) "ข้อความบนแสตมป์" else "Stamp text") {
                    Field(model.title, if (th) "ชื่อสถานที่" else "Place title") { onModelChange(model.copy(title = it)) }
                    Field(model.place, if (th) "จังหวัด / ประเทศ" else "Province / Country") {
                        onModelChange(model.copy(place = it))
                    }
                    Field(model.caption, if (th) "คำบรรยายสั้น ๆ" else "Short caption") {
                        onModelChange(model.copy(caption = it))
                    }
                    Field(model.company, if (th) "ชื่อบริษัท" else "Company") { onModelChange(model.copy(company = it)) }
                    Field(model.employee, if (th) "ชื่อพนักงาน" else "Employee") { onModelChange(model.copy(employee = it)) }
                    Field(model.jobDetail, if (th) "รายละเอียดงาน" else "Job detail") {
                        onModelChange(model.copy(jobDetail = it))
                    }
                    Field(model.note, if (th) "หมายเหตุ" else "Note") { onModelChange(model.copy(note = it)) }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Pill(if (th) "ชื่อสถานที่" else "Title", model.showTitle, accent) {
                            onModelChange(model.copy(showTitle = !model.showTitle))
                        }
                        Pill(if (th) "จังหวัด" else "Province", model.showPlace, accent) {
                            onModelChange(model.copy(showPlace = !model.showPlace))
                        }
                        Pill(if (th) "คำบรรยาย" else "Caption", model.showCaption, accent) {
                            onModelChange(model.copy(showCaption = !model.showCaption))
                        }
                        Pill(if (th) "บริษัท" else "Company", model.showCompany, accent) {
                            onModelChange(model.copy(showCompany = !model.showCompany))
                        }
                        Pill(if (th) "พนักงาน" else "Employee", model.showEmployee, accent) {
                            onModelChange(model.copy(showEmployee = !model.showEmployee))
                        }
                        Pill(if (th) "รายละเอียดงาน" else "Job", model.showJobDetail, accent) {
                            onModelChange(model.copy(showJobDetail = !model.showJobDetail))
                        }
                        Pill(if (th) "หมายเหตุ" else "Note", model.showNote, accent) {
                            onModelChange(model.copy(showNote = !model.showNote))
                        }
                    }
                }
            }

            item {
                SectionCard(title = if (th) "วันที่และเวลา" else "Date and time") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = model.dateText,
                            onValueChange = { onModelChange(StampFormat.withEditedDateText(model, it, language)) },
                            label = { Text(if (th) "วันที่" else "Date") },
                            singleLine = true,
                            colors = editorFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = model.timeText,
                            onValueChange = { onModelChange(StampFormat.withEditedTimeText(model, it, language)) },
                            label = { Text(if (th) "เวลา" else "Time") },
                            singleLine = true,
                            colors = editorFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (model.weekdayText.isNotBlank()) {
                        Text(
                            text = (if (th) "วันในสัปดาห์: " else "Weekday: ") + model.weekdayText,
                            color = MutedInk,
                            fontSize = 12.sp
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Pill(if (th) "วันนี้ + เวลานี้" else "Now", false, accent) { setTimestampNow() }
                        Pill(if (th) "สลับ พ.ศ./ค.ศ." else "Switch era", model.yearEra == YearEra.BE, accent) {
                            val millis = model.timestampMillis ?: System.currentTimeMillis()
                            val era = if (model.yearEra == YearEra.BE) YearEra.CE else YearEra.BE
                            onModelChange(
                                StampFormat.withTimestamp(
                                    model = model.copy(timestampMillis = millis),
                                    millis = millis,
                                    language = language,
                                    datePattern = model.datePattern,
                                    timePattern = model.timePattern,
                                    yearEra = era,
                                    timezoneId = model.timezoneId
                                )
                            )
                        }
                    }
                    SettingLabel(if (th) "รูปแบบวันที่" else "Date format")
                    RowOptions(
                        options = DatePattern.values().map { it to if (th) it.labelTh else it.labelEn },
                        selected = model.datePattern,
                        accent = accent
                    ) { pattern ->
                        val millis = model.timestampMillis ?: System.currentTimeMillis()
                        onModelChange(
                            StampFormat.withTimestamp(
                                model = model.copy(timestampMillis = millis),
                                millis = millis,
                                language = language,
                                datePattern = pattern,
                                timePattern = model.timePattern,
                                yearEra = model.yearEra,
                                timezoneId = model.timezoneId
                            )
                        )
                    }
                    SettingLabel(if (th) "รูปแบบเวลา" else "Time format")
                    RowOptions(
                        options = TimePattern.values().map { it to if (th) it.labelTh else it.labelEn },
                        selected = model.timePattern,
                        accent = accent
                    ) { pattern ->
                        val millis = model.timestampMillis ?: System.currentTimeMillis()
                        onModelChange(
                            StampFormat.withTimestamp(
                                model = model.copy(timestampMillis = millis),
                                millis = millis,
                                language = language,
                                datePattern = model.datePattern,
                                timePattern = pattern,
                                yearEra = model.yearEra,
                                timezoneId = model.timezoneId
                            )
                        )
                    }
                    SettingLabel((if (th) "เขตเวลา: " else "Timezone: ") + model.timezoneId)
                    val zones = listOf("Asia/Bangkok", "UTC", TimeZone.getDefault().id).distinct()
                    RowOptions(
                        options = zones.map { it to it },
                        selected = model.timezoneId,
                        accent = accent
                    ) { zone ->
                        val millis = model.timestampMillis ?: System.currentTimeMillis()
                        onModelChange(
                            StampFormat.withTimestamp(
                                model = model.copy(timestampMillis = millis),
                                millis = millis,
                                language = language,
                                datePattern = model.datePattern,
                                timePattern = model.timePattern,
                                yearEra = model.yearEra,
                                timezoneId = zone
                            )
                        )
                    }
                }
            }

            item {
                SectionCard(title = if (th) "พิกัดและที่อยู่" else "Coordinates and address") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = model.latText,
                            onValueChange = { raw ->
                                onModelChange(model.copy(latText = raw, lat = parseLatitude(raw) ?: model.lat))
                            },
                            label = { Text(if (th) "ละติจูด" else "Latitude") },
                            singleLine = true,
                            isError = parsedLat == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = editorFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = model.lngText,
                            onValueChange = { raw ->
                                onModelChange(model.copy(lngText = raw, lng = parseLongitude(raw) ?: model.lng))
                            },
                            label = { Text(if (th) "ลองจิจูด" else "Longitude") },
                            singleLine = true,
                            isError = parsedLng == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = editorFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = if (coordinatesValid) {
                            if (th) {
                                "พิกัดที่ใช้: ${formatLatField(parsedLat!!)}°, ${formatLngField(parsedLng!!)}°  •  แตะหรือลากแผนที่เพื่อเลือกใหม่"
                            } else {
                                "Using: ${formatLatField(parsedLat!!)}°, ${formatLngField(parsedLng!!)}°  •  Tap or drag the map to pick"
                            }
                        } else {
                            if (th) "ละติจูดต้องอยู่ระหว่าง -90 ถึง 90 และลองจิจูดระหว่าง -180 ถึง 180"
                            else "Latitude must be -90..90 and longitude -180..180"
                        },
                        color = if (coordinatesValid) MutedInk else Color(0xFFB0493A),
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                    UseCurrentLocationButton(
                        th = th,
                        busy = locationBusy,
                        message = locationMessage,
                        onClick = { requestCurrentLocation() }
                    )
                    Field(model.addressPlaceName, if (th) "ชื่อสถานที่ (ที่อยู่)" else "Place name") {
                        onModelChange(model.copy(addressPlaceName = it))
                    }
                    Field(model.addressStreet, if (th) "ถนน" else "Street") { onModelChange(model.copy(addressStreet = it)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = model.addressSubdistrict,
                            onValueChange = { onModelChange(model.copy(addressSubdistrict = it)) },
                            label = { Text(if (th) "ตำบล/แขวง" else "Subdistrict") },
                            singleLine = true,
                            colors = editorFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = model.addressDistrict,
                            onValueChange = { onModelChange(model.copy(addressDistrict = it)) },
                            label = { Text(if (th) "อำเภอ/เขต" else "District") },
                            singleLine = true,
                            colors = editorFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = model.addressProvince,
                            onValueChange = { onModelChange(model.copy(addressProvince = it)) },
                            label = { Text(if (th) "จังหวัด" else "Province") },
                            singleLine = true,
                            colors = editorFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = model.addressPostal,
                            onValueChange = { onModelChange(model.copy(addressPostal = it)) },
                            label = { Text(if (th) "รหัสไปรษณีย์" else "Postal code") },
                            singleLine = true,
                            colors = editorFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Field(model.addressCountry, if (th) "ประเทศ" else "Country") {
                        onModelChange(model.copy(addressCountry = it))
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Pill(if (th) "แสดงที่อยู่" else "Address", model.showAddress, accent) {
                            onModelChange(model.copy(showAddress = !model.showAddress))
                        }
                        Pill(if (th) "แสดงพิกัด" else "Coordinates", model.showCoordinates, accent) {
                            onModelChange(model.copy(showCoordinates = !model.showCoordinates))
                        }
                        Pill(if (th) "แสดงความแม่นยำ" else "Accuracy", model.showAccuracy, accent) {
                            onModelChange(model.copy(showAccuracy = !model.showAccuracy))
                        }
                        Pill(if (th) "แสดงระดับความสูง" else "Altitude", model.showAltitude, accent) {
                            onModelChange(model.copy(showAltitude = !model.showAltitude))
                        }
                    }
                }
            }

            item {
                SectionCard(title = if (th) "แผนที่บนแสตมป์" else "Stamp map") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .border(1.dp, LineSoft, RoundedCornerShape(18.dp))
                    ) {
                        StampMap(
                            latitude = if (coordinatesValid) parsedLat else null,
                            longitude = if (coordinatesValid) parsedLng else null,
                            zoom = model.zoom.coerceIn(MapCoordinates.MIN_ZOOM, MapCoordinates.MAX_ZOOM),
                            layer = model.mapLayer,
                            style = model.mapStyle,
                            modifier = Modifier.fillMaxSize(),
                            headingDegrees = model.headingDegrees,
                            showHeadingCone = model.showHeadingCone,
                            accentArgb = model.accentArgb,
                            pinColorArgb = model.pinColorArgb,
                            interactive = true,
                            language = language,
                            onPick = { newLat, newLng ->
                                onModelChange(
                                    model.copy(
                                        lat = newLat,
                                        lng = newLng,
                                        latText = formatLatField(newLat),
                                        lngText = formatLngField(newLng)
                                    )
                                )
                            }
                        )
                    }
                    UseCurrentLocationButton(
                        th = th,
                        busy = locationBusy,
                        message = locationMessage,
                        onClick = { requestCurrentLocation() }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (th) "แสดงแผนที่บนแสตมป์" else "Show map on stamp",
                                color = InkColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                if (th) "ปิดได้หากต้องการแสตมป์แบบไม่มีแผนที่" else "Turn off for a stamp without a map",
                                color = MutedInk,
                                fontSize = 10.sp
                            )
                        }
                        Switch(
                            checked = model.mapVisible,
                            onCheckedChange = { onModelChange(model.copy(mapVisible = it)) }
                        )
                    }
                    if (model.mapVisible) {
                        SettingLabel(if (th) "ตำแหน่งแผนที่" else "Map corner")
                        RowOptions(
                            options = MapCorner.values().map { it to if (th) it.labelTh else it.labelEn },
                            selected = model.mapCorner,
                            accent = accent
                        ) { corner -> onModelChange(model.copy(mapCorner = corner)) }
                        SettingLabel(
                            (if (th) "ขนาดแผนที่ • " else "Map size • ") + "${(model.mapSize * 100).roundToInt()}%"
                        )
                        Slider(
                            value = model.mapSize.coerceIn(StampMetrics.MAP_MIN, StampMetrics.MAP_MAX),
                            onValueChange = { onModelChange(model.copy(mapSize = (it * 100).roundToInt() / 100f)) },
                            valueRange = StampMetrics.MAP_MIN..StampMetrics.MAP_MAX
                        )
                        SettingLabel((if (th) "ระยะซูม • Z" else "Zoom • Z") + "${model.zoom}")
                        Slider(
                            value = model.zoom.toFloat().coerceIn(
                                MapCoordinates.MIN_ZOOM.toFloat(),
                                MapCoordinates.MAX_ZOOM.toFloat()
                            ),
                            onValueChange = { onModelChange(model.copy(zoom = it.roundToInt())) },
                            valueRange = MapCoordinates.MIN_ZOOM.toFloat()..MapCoordinates.MAX_ZOOM.toFloat(),
                            steps = 15
                        )
                        SettingLabel(if (th) "ประเภทแผนที่" else "Map layer")
                        RowOptions(
                            options = MapLayer.values().map { it to if (th) it.labelTh else it.labelEn },
                            selected = model.mapLayer,
                            accent = accent
                        ) { layer -> onModelChange(model.copy(mapLayer = layer)) }
                        SettingLabel(if (th) "สไตล์สีแผนที่" else "Map style")
                        RowOptions(
                            options = MapStyle.values().map { it to if (th) it.labelTh else it.labelEn },
                            selected = model.mapStyle,
                            accent = accent
                        ) { style -> onModelChange(model.copy(mapStyle = style)) }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Pill(if (th) "แสดงทิศทาง" else "Heading cone", model.showHeadingCone, accent) {
                                onModelChange(model.copy(showHeadingCone = !model.showHeadingCone))
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(title = if (th) "รูปแบบและสี" else "Style and colors") {
                    SettingLabel(if (th) "ธีมการ์ด" else "Card theme")
                    RowOptions(
                        options = CardTheme.values().map { it to if (th) it.labelTh else it.labelEn },
                        selected = model.cardTheme,
                        accent = accent
                    ) { theme -> onModelChange(model.copy(cardTheme = theme)) }
                    SettingLabel(if (th) "แบบตัวอักษร" else "Font")
                    RowOptions(
                        options = StampFont.values().map { it to if (th) it.labelTh else it.labelEn },
                        selected = model.font,
                        accent = accent
                    ) { font -> onModelChange(model.copy(font = font)) }
                    SettingLabel(
                        (if (th) "ขนาดตัวอักษร • " else "Font size • ") + String.format(java.util.Locale.US, "%.2f", model.fontScale)
                    )
                    Slider(
                        value = model.fontScale.coerceIn(
                            StampMetrics.FONT_SCALE_MIN,
                            StampMetrics.FONT_SCALE_MAX
                        ),
                        onValueChange = { onModelChange(model.copy(fontScale = it)) },
                        valueRange = StampMetrics.FONT_SCALE_MIN..StampMetrics.FONT_SCALE_MAX
                    )
                    SettingLabel(
                        (if (th) "ความโปร่งแสง • " else "Opacity • ") + "${(model.opacity * 100).roundToInt()}%"
                    )
                    Slider(
                        value = model.opacity.coerceIn(0.2f, 1f),
                        onValueChange = { onModelChange(model.copy(opacity = it)) },
                        valueRange = 0.2f..1f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            if (th) "พื้นหลังข้อความ" else "Text background",
                            color = InkColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Switch(
                            checked = model.showPanelBackground,
                            onCheckedChange = { onModelChange(model.copy(showPanelBackground = it)) }
                        )
                    }
                    SettingLabel(
                        (if (th) "สีเน้น • " else "Accent • ") +
                            (accentOptions.firstOrNull { it.color == model.accentArgb }?.name ?: (if (th) "กำหนดเอง" else "Custom"))
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        accentOptions.forEach { option ->
                            val selected = option.color == model.accentArgb
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(option.color.toInt()))
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) InkColor else Color(0x33000000),
                                        shape = CircleShape
                                    )
                                    .clickable { onModelChange(model.copy(accentArgb = option.color)) }
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SoftPanel)
                .border(1.dp, LineSoft)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onShare,
                enabled = !busy && coordinatesValid,
                shape = RoundedCornerShape(13.dp),
                modifier = Modifier.weight(1f).height(50.dp)
            ) {
                Text(if (th) "แชร์แสตมป์" else "Share", color = InkColor, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onSave,
                enabled = !busy && coordinatesValid,
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = InkColor,
                    contentColor = Color.White
                ),
                modifier = Modifier.weight(1f).height(50.dp)
            ) {
                Text(
                    if (busy) (if (th) "กำลังบันทึก..." else "Saving...") else (if (th) "บันทึกภาพ" else "Save image"),
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
    }
}

@Composable
private fun Field(value: String, label: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        colors = editorFieldColors(),
        modifier = Modifier.fillMaxWidth()
    )
}

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun applyCurrentLocation(model: StampModel, state: LocationState): StampModel {
    val lat = state.latitude ?: return model
    val lng = state.longitude ?: return model
    val address = state.address
    return model.copy(
        lat = lat,
        lng = lng,
        latText = formatLatField(lat),
        lngText = formatLngField(lng),
        accuracyMeters = state.accuracyMeters ?: model.accuracyMeters,
        altitudeMeters = state.altitudeMeters ?: model.altitudeMeters,
        headingDegrees = state.headingDegrees ?: model.headingDegrees,
        addressPlaceName = address.placeName.ifBlank { model.addressPlaceName },
        addressStreet = address.street.ifBlank { model.addressStreet },
        addressSubdistrict = address.subdistrict.ifBlank { model.addressSubdistrict },
        addressDistrict = address.district.ifBlank { model.addressDistrict },
        addressProvince = address.province.ifBlank { model.addressProvince },
        addressPostal = address.postalCode.ifBlank { model.addressPostal },
        addressCountry = address.country.ifBlank { model.addressCountry }
    )
}

@Composable
private fun UseCurrentLocationButton(
    th: Boolean,
    busy: Boolean,
    message: String?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onClick,
            enabled = !busy,
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, InkColor)
        ) {
            Text(
                text = if (busy) {
                    if (th) "กำลังหาตำแหน่ง..." else "Locating..."
                } else {
                    if (th) "ใช้ตำแหน่งปัจจุบัน" else "Use current location"
                },
                color = InkColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        if (message != null) {
            Text(text = message, color = MutedInk, fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SoftPanel)
            .border(1.dp, LineSoft, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(text = title, color = InkColor, fontSize = 16.sp, fontWeight = FontWeight.Black)
        content()
    }
}

@Composable
private fun SettingLabel(text: String) {
    Text(
        text = text,
        color = Color(0xFF4B463E),
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun <T> RowOptions(
    options: List<Pair<T, String>>,
    selected: T,
    accent: Color,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (value, label) ->
            Pill(
                text = label,
                selected = value == selected,
                accent = accent
            ) { onSelect(value) }
        }
    }
}

@Composable
private fun Pill(
    text: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) InkColor else Color(0xFFEDE6D9))
            .border(
                1.dp,
                if (selected) accent else Color(0xFFD8CEBD),
                RoundedCornerShape(50)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else InkColor,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
