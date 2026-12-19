package dev.orqen.stampak

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val OverlayInk = Color(0xFF111827)
private val OverlayPanel = Color(0xF21B2433)
private val OverlayMuted = Color(0xFFD1D5DB)
private val OverlayLine = Color(0x55FFFFFF)
private val OverlayAccent = Color(0xFFF4A261)

/**
 * ชั้นแตะบนภาพตัวอย่าง: แตะข้อความ แผนที่ เวลา วันที่ โลโก้ หรือเลขภาพ
 * เพื่อเปิดแผงแก้ไขลอยในภาพทันทีโดยไม่ต้องเลื่อนไปหาแถบตั้งค่าด้านล่าง
 */
@Composable
fun StampTapEditor(
    model: StampModel,
    language: AppLanguage,
    onModelChange: (StampModel) -> Unit,
    onUseCurrentLocation: (() -> Unit)? = null,
    locationBusy: Boolean = false,
    modifier: Modifier = Modifier
) {
    val th = language == AppLanguage.TH
    val accent = Color(model.accentArgb.toInt())
    var selected by remember(model.photoNumber) { mutableStateOf<StampElement?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val layout = remember(model, language, canvasSize) {
        if (canvasSize.width > 0 && canvasSize.height > 0) {
            StampLayoutCalculator.compute(
                model = model,
                width = canvasSize.width.toFloat(),
                height = canvasSize.height.toFloat(),
                language = language
            )
        } else {
            null
        }
    }
    val selectedElement = selected
    val selectedBox = if (selectedElement != null && layout != null) {
        layout.hits.firstOrNull { it.element == selectedElement }?.box?.normalized(
            layout.width,
            layout.height
        )
    } else {
        null
    }
    val panelAtTop = selectedBox?.let { (it.top + it.bottom) / 2f > 0.5f } ?: false
    val density = LocalDensity.current
    val rawPanelHeight = if (canvasSize.height > 0) {
        with(density) { (canvasSize.height * 0.72f).toDp() }
    } else {
        280.dp
    }
    val maxPanelHeight = if (rawPanelHeight < 170.dp) 170.dp else rawPanelHeight

    Box(modifier = modifier.onSizeChanged { canvasSize = it }) {
        // ชั้นแตะโปร่งใส อยู่ใต้แผงแก้ไข จึงไม่แย่งการพิมพ์หรือการกดปุ่มในแผง
        Box(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(model, language) {
                    detectTapGestures { position ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        if (w > 0f && h > 0f) {
                            val current = StampLayoutCalculator.compute(model, w, h, language)
                            val hit = current.hitAt(
                                x = position.x,
                                y = position.y,
                                tolerance = minOf(w, h) * 0.015f
                            )
                            selected = hit?.element
                        }
                    }
                }
        )

        Canvas(modifier = Modifier.matchParentSize()) {
            val box = selectedBox
            if (box != null) {
                val left = box.left * size.width
                val top = box.top * size.height
                val boxWidth = (box.right - box.left) * size.width
                val boxHeight = (box.bottom - box.top) * size.height
                val corner = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                drawRoundRect(
                    color = accent.copy(alpha = 0.20f),
                    topLeft = Offset(left, top),
                    size = Size(boxWidth, boxHeight),
                    cornerRadius = corner
                )
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(left, top),
                    size = Size(boxWidth, boxHeight),
                    cornerRadius = corner,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        if (selected == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xCC111827))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (th) "แตะข้อความหรือแผนที่บนภาพเพื่อแก้ไข" else "Tap text or the map on the image to edit",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            val current = selected
            val alignment = if (panelAtTop) Alignment.TopCenter else Alignment.BottomCenter
            Box(
                modifier = Modifier
                    .align(alignment)
                    .fillMaxWidth()
                    .padding(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxPanelHeight)
                        .clip(RoundedCornerShape(14.dp))
                        .background(OverlayPanel)
                        .border(1.dp, accent.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
                        .pointerInput(Unit) { detectTapGestures { } }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = (if (th) "แก้ไข: " else "Edit: ") +
                                (current?.label(language) ?: ""),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color(0x33FFFFFF))
                                .clickable { selected = null }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (th) "เสร็จ" else "Done",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (current != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            OverlayEditorContent(
                                element = current,
                                model = model,
                                language = language,
                                accent = accent,
                                onUseCurrentLocation = onUseCurrentLocation,
                                locationBusy = locationBusy,
                                onSelectElement = { selected = it },
                                onModelChange = onModelChange
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayEditorContent(
    element: StampElement,
    model: StampModel,
    language: AppLanguage,
    accent: Color,
    onUseCurrentLocation: (() -> Unit)?,
    locationBusy: Boolean,
    onSelectElement: (StampElement) -> Unit,
    onModelChange: (StampModel) -> Unit
) {
    val th = language == AppLanguage.TH
    when (element) {
        StampElement.TIME -> {
            OverlayField(
                value = model.timeText,
                label = if (th) "เวลา" else "Time"
            ) { value ->
                onModelChange(StampFormat.withEditedTimeText(model, value, language))
            }
            OverlayPillRow {
                OverlayPill(if (th) "ตอนนี้" else "Now", false, accent) {
                    applyOverlayNow(model, language, onModelChange)
                }
                OverlayPill(
                    text = if (model.showTime) {
                        if (th) "ซ่อนเวลา" else "Hide time"
                    } else {
                        if (th) "แสดงเวลา" else "Show time"
                    },
                    selected = model.showTime,
                    accent = accent
                ) {
                    onModelChange(model.copy(showTime = !model.showTime))
                }
                OverlayPill(
                    text = if (model.yearEra == YearEra.BE) "พ.ศ." else "ค.ศ.",
                    selected = model.yearEra == YearEra.BE,
                    accent = accent
                ) {
                    applyOverlayEra(model, language, onModelChange)
                }
            }
            Text(
                text = (if (th) "รูปแบบ: " else "Format: ") +
                    (if (th) model.timePattern.labelTh else model.timePattern.labelEn),
                color = OverlayMuted,
                fontSize = 10.sp
            )
            OverlayPillRow {
                TimePattern.values().forEach { pattern ->
                    OverlayPill(
                        text = if (th) pattern.labelTh else pattern.labelEn,
                        selected = model.timePattern == pattern,
                        accent = accent
                    ) {
                        applyOverlayTimePattern(model, pattern, onModelChange)
                    }
                }
            }
        }

        StampElement.DATE, StampElement.WEEKDAY -> {
            OverlayField(
                value = model.dateText,
                label = if (th) "วันที่" else "Date"
            ) { value ->
                onModelChange(StampFormat.withEditedDateText(model, value, language))
            }
            if (model.weekdayText.isNotBlank()) {
                OverlayField(
                    value = model.weekdayText,
                    label = if (th) "วันในสัปดาห์ (คำนวณให้อัตโนมัติ)" else "Weekday (auto)"
                ) { value ->
                    onModelChange(model.copy(weekdayText = value))
                }
            }
            OverlayPillRow {
                OverlayPill(if (th) "วันนี้" else "Today", false, accent) {
                    applyOverlayNow(model, language, onModelChange)
                }
                OverlayPill(
                    text = if (model.yearEra == YearEra.BE) "พ.ศ." else "ค.ศ.",
                    selected = model.yearEra == YearEra.BE,
                    accent = accent
                ) {
                    applyOverlayEra(model, language, onModelChange)
                }
                OverlayPill(
                    text = if (model.showDate) {
                        if (th) "ซ่อนวันที่" else "Hide date"
                    } else {
                        if (th) "แสดงวันที่" else "Show date"
                    },
                    selected = model.showDate,
                    accent = accent
                ) {
                    onModelChange(model.copy(showDate = !model.showDate))
                }
            }
            OverlayPillRow {
                DatePattern.values().forEach { pattern ->
                    OverlayPill(
                        text = if (th) pattern.labelTh else pattern.labelEn,
                        selected = model.datePattern == pattern,
                        accent = accent
                    ) {
                        applyOverlayDatePattern(model, pattern, language, onModelChange)
                    }
                }
            }
        }

        StampElement.MAP -> {
            OverlayPillRow {
                OverlayPill(
                    text = if (model.mapVisible) {
                        if (th) "ซ่อนแผนที่" else "Hide map"
                    } else {
                        if (th) "แสดงแผนที่" else "Show map"
                    },
                    selected = model.mapVisible,
                    accent = accent
                ) {
                    onModelChange(model.copy(mapVisible = !model.mapVisible))
                }
                OverlayPill(
                    text = if (model.showHeadingCone) {
                        if (th) "แสดงทิศทาง" else "Heading on"
                    } else {
                        if (th) "ซ่อนทิศทาง" else "Heading off"
                    },
                    selected = model.showHeadingCone,
                    accent = accent
                ) {
                    onModelChange(model.copy(showHeadingCone = !model.showHeadingCone))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = (if (th) "ขนาดแผนที่ " else "Map size ") +
                        "${(model.mapSize.coerceIn(StampMetrics.MAP_MIN, StampMetrics.MAP_MAX) * 100).roundToInt()}%",
                    color = OverlayMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )
                OverlayPill("−", false, accent) {
                    val next = ((model.mapSize.coerceIn(StampMetrics.MAP_MIN, StampMetrics.MAP_MAX) - 0.02f) * 100)
                        .roundToInt() / 100f
                    onModelChange(model.copy(mapSize = next.coerceAtLeast(StampMetrics.MAP_MIN)))
                }
                OverlayPill("+", false, accent) {
                    val next = ((model.mapSize.coerceIn(StampMetrics.MAP_MIN, StampMetrics.MAP_MAX) + 0.02f) * 100)
                        .roundToInt() / 100f
                    onModelChange(model.copy(mapSize = next.coerceAtMost(StampMetrics.MAP_MAX)))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = (if (th) "ซูม " else "Zoom ") + model.zoom,
                    color = OverlayMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )
                OverlayPill("−", false, accent) {
                    onModelChange(
                        model.copy(
                            zoom = (model.zoom - 1).coerceAtLeast(MapCoordinates.MIN_ZOOM)
                        )
                    )
                }
                OverlayPill("+", false, accent) {
                    onModelChange(
                        model.copy(
                            zoom = (model.zoom + 1).coerceAtMost(MapCoordinates.MAX_ZOOM)
                        )
                    )
                }
            }
            Text(
                text = if (th) "มุมแผนที่" else "Map corner",
                color = OverlayMuted,
                fontSize = 10.sp
            )
            OverlayPillRow {
                MapCorner.values().forEach { corner ->
                    OverlayPill(
                        text = if (th) corner.labelTh else corner.labelEn,
                        selected = model.mapCorner == corner,
                        accent = accent
                    ) {
                        onModelChange(model.copy(mapCorner = corner))
                    }
                }
            }
            Text(
                text = if (th) "ประเภทแผนที่" else "Map layer",
                color = OverlayMuted,
                fontSize = 10.sp
            )
            OverlayPillRow {
                MapLayer.values().forEach { layer ->
                    OverlayPill(
                        text = if (th) layer.labelTh else layer.labelEn,
                        selected = model.mapLayer == layer,
                        accent = accent
                    ) {
                        onModelChange(model.copy(mapLayer = layer))
                    }
                }
            }
            if (onUseCurrentLocation != null) {
                OverlayPillRow {
                    OverlayPill(
                        text = if (locationBusy) {
                            if (th) "กำลังหาตำแหน่ง..." else "Locating..."
                        } else {
                            if (th) "ใช้ตำแหน่งปัจจุบัน" else "Use current location"
                        },
                        selected = false,
                        accent = accent
                    ) { if (!locationBusy) onUseCurrentLocation() }
                }
            }
        }

        StampElement.BRAND -> {
            Text(
                text = if (th) {
                    "ป้าย STAMPAK มุมขวาบนของภาพ เปิดหรือปิดได้จากปุ่มด้านล่าง"
                } else {
                    "STAMPAK logo at the top-right corner of the image"
                },
                color = OverlayMuted,
                fontSize = 11.sp
            )
            OverlayPillRow {
                OverlayPill(
                    text = if (model.showLogo) {
                        if (th) "ซ่อนโลโก้" else "Hide logo"
                    } else {
                        if (th) "แสดงโลโก้" else "Show logo"
                    },
                    selected = model.showLogo,
                    accent = accent
                ) {
                    onModelChange(model.copy(showLogo = !model.showLogo))
                }
            }
        }

        StampElement.PHOTO_NUMBER -> {
            OverlayField(
                value = model.photoNumber,
                label = if (th) "เลขภาพ" else "Photo number"
            ) { value ->
                onModelChange(model.copy(photoNumber = value))
            }
            OverlayPillRow {
                OverlayPill(
                    text = if (model.showPhotoNumber) {
                        if (th) "ซ่อนเลขภาพ" else "Hide number"
                    } else {
                        if (th) "แสดงเลขภาพ" else "Show number"
                    },
                    selected = model.showPhotoNumber,
                    accent = accent
                ) {
                    onModelChange(model.copy(showPhotoNumber = !model.showPhotoNumber))
                }
            }
        }

        StampElement.ADDRESS -> {
            OverlayPillRow {
                OverlayPill(
                    text = if (model.showAddress) {
                        if (th) "ซ่อนที่อยู่" else "Hide address"
                    } else {
                        if (th) "แสดงที่อยู่" else "Show address"
                    },
                    selected = model.showAddress,
                    accent = accent
                ) {
                    onModelChange(model.copy(showAddress = !model.showAddress))
                }
            }
            OverlayField(
                value = model.addressPlaceName,
                label = if (th) "ชื่อสถานที่ / อาคาร" else "Place / building"
            ) { value -> onModelChange(model.copy(addressPlaceName = value)) }
            OverlayField(
                value = model.addressStreet,
                label = if (th) "ถนน / เลขที่" else "Street / number"
            ) { value -> onModelChange(model.copy(addressStreet = value)) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OverlayField(
                    value = model.addressSubdistrict,
                    label = if (th) "แขวง / ตำบล" else "Subdistrict",
                    modifier = Modifier.weight(1f)
                ) { value -> onModelChange(model.copy(addressSubdistrict = value)) }
                OverlayField(
                    value = model.addressDistrict,
                    label = if (th) "เขต / อำเภอ" else "District",
                    modifier = Modifier.weight(1f)
                ) { value -> onModelChange(model.copy(addressDistrict = value)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OverlayField(
                    value = model.addressProvince,
                    label = if (th) "จังหวัด" else "Province",
                    modifier = Modifier.weight(1f)
                ) { value -> onModelChange(model.copy(addressProvince = value)) }
                OverlayField(
                    value = model.addressPostal,
                    label = if (th) "รหัสไปรษณีย์" else "Postal code",
                    modifier = Modifier.weight(1f)
                ) { value -> onModelChange(model.copy(addressPostal = value)) }
            }
            OverlayField(
                value = model.addressCountry,
                label = if (th) "ประเทศ" else "Country"
            ) { value -> onModelChange(model.copy(addressCountry = value)) }
        }

        StampElement.COORDINATES -> {
            OverlayPillRow {
                OverlayPill(
                    text = if (model.showCoordinates) {
                        if (th) "ซ่อนพิกัด" else "Hide coordinates"
                    } else {
                        if (th) "แสดงพิกัด" else "Show coordinates"
                    },
                    selected = model.showCoordinates,
                    accent = accent
                ) {
                    onModelChange(model.copy(showCoordinates = !model.showCoordinates))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OverlayField(
                    value = model.latText,
                    label = if (th) "ละติจูด" else "Latitude",
                    modifier = Modifier.weight(1f),
                    keyboardType = KeyboardType.Decimal
                ) { value ->
                    onModelChange(
                        model.copy(latText = value, lat = parseLatitude(value) ?: model.lat)
                    )
                }
                OverlayField(
                    value = model.lngText,
                    label = if (th) "ลองจิจูด" else "Longitude",
                    modifier = Modifier.weight(1f),
                    keyboardType = KeyboardType.Decimal
                ) { value ->
                    onModelChange(
                        model.copy(lngText = value, lng = parseLongitude(value) ?: model.lng)
                    )
                }
            }
            if (parseLatitude(model.latText) == null || parseLongitude(model.lngText) == null) {
                Text(
                    text = if (th) "รูปแบบพิกัดไม่ถูกต้อง แผนที่จะใช้พิกัดเดิม" else "Invalid coordinates; map keeps the previous location",
                    color = Color(0xFFFFB4A2),
                    fontSize = 10.sp
                )
            }
            if (onUseCurrentLocation != null) {
                OverlayPillRow {
                    OverlayPill(
                        text = if (locationBusy) {
                            if (th) "กำลังหาตำแหน่ง..." else "Locating..."
                        } else {
                            if (th) "ใช้ตำแหน่งปัจจุบัน" else "Use current location"
                        },
                        selected = false,
                        accent = accent
                    ) { if (!locationBusy) onUseCurrentLocation() }
                }
            }
        }

        StampElement.ALTITUDE, StampElement.ACCURACY -> {
            val valueText = when (element) {
                StampElement.ALTITUDE -> model.altitudeMeters?.let {
                    String.format(java.util.Locale.US, "%.1f m", it)
                }
                else -> model.accuracyMeters?.let {
                    String.format(java.util.Locale.US, "±%.1f m", it)
                }
            } ?: if (th) "ไม่มีข้อมูล" else "No data"
            Text(text = valueText, color = Color.White, fontSize = 13.sp)
            Text(
                text = if (th) {
                    "ค่านี้มาจากข้อมูลตำแหน่งของภาพ เปิดหรือปิดการแสดงผลได้ด้านล่าง"
                } else {
                    "This value comes from the photo location; toggle its visibility below"
                },
                color = OverlayMuted,
                fontSize = 10.sp
            )
            val visible = if (element == StampElement.ALTITUDE) model.showAltitude else model.showAccuracy
            OverlayPillRow {
                OverlayPill(
                    text = if (visible) {
                        if (th) "ซ่อนค่านี้" else "Hide this"
                    } else {
                        if (th) "แสดงค่านี้" else "Show this"
                    },
                    selected = visible,
                    accent = accent
                ) {
                    onModelChange(
                        if (element == StampElement.ALTITUDE) {
                            model.copy(showAltitude = !model.showAltitude)
                        } else {
                            model.copy(showAccuracy = !model.showAccuracy)
                        }
                    )
                }
            }
        }

        else -> {
            // ข้อความในแผงข้อมูล: สลับแก้ทีละบรรทัดได้จากปุ่มด้านบนของแผง
            val textElements = listOf(
                StampElement.TITLE,
                StampElement.PLACE,
                StampElement.CAPTION,
                StampElement.COMPANY,
                StampElement.EMPLOYEE,
                StampElement.JOB_DETAIL,
                StampElement.NOTE
            )
            if (element in textElements) {
                OverlayPillRow {
                    textElements.forEach { item ->
                        OverlayPill(
                            text = item.label(language),
                            selected = item == element,
                            accent = accent
                        ) {
                            onSelectElement(item)
                        }
                    }
                }
                val value = overlayTextFor(model, element) ?: ""
                OverlayField(
                    value = value,
                    label = element.label(language)
                ) { newValue ->
                    onModelChange(overlayWithText(model, element, newValue))
                }
                val visible = overlayVisible(model, element)
                if (visible != null) {
                    OverlayPillRow {
                        OverlayPill(
                            text = if (visible) {
                                if (th) "ซ่อนข้อความนี้" else "Hide this line"
                            } else {
                                if (th) "แสดงข้อความนี้" else "Show this line"
                            },
                            selected = visible,
                            accent = accent
                        ) {
                            onModelChange(overlayWithVisible(model, element, !visible))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayField(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit
) {
    Column(modifier = modifier) {
        Text(text = label, color = OverlayMuted, fontSize = 10.sp, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
            cursorBrush = SolidColor(OverlayAccent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 20.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0x33FFFFFF))
                .border(1.dp, OverlayLine, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun OverlayPillRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
private fun OverlayPill(
    text: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Color.White else Color(0x33FFFFFF))
            .border(1.dp, if (selected) accent else OverlayLine, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            color = if (selected) OverlayInk else Color.White,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

private fun applyOverlayNow(
    model: StampModel,
    language: AppLanguage,
    onModelChange: (StampModel) -> Unit
) {
    onModelChange(
        StampFormat.withTimestamp(
            model = model,
            millis = System.currentTimeMillis(),
            language = language,
            datePattern = model.datePattern,
            timePattern = model.timePattern,
            yearEra = model.yearEra,
            timezoneId = model.timezoneId
        )
    )
}

private fun applyOverlayEra(
    model: StampModel,
    language: AppLanguage,
    onModelChange: (StampModel) -> Unit
) {
    val millis = model.timestampMillis ?: System.currentTimeMillis()
    val era = if (model.yearEra == YearEra.BE) YearEra.CE else YearEra.BE
    onModelChange(
        StampFormat.withTimestamp(
            model = model,
            millis = millis,
            language = language,
            datePattern = model.datePattern,
            timePattern = model.timePattern,
            yearEra = era,
            timezoneId = model.timezoneId
        )
    )
}

private fun applyOverlayDatePattern(
    model: StampModel,
    pattern: DatePattern,
    language: AppLanguage,
    onModelChange: (StampModel) -> Unit
) {
    val millis = model.timestampMillis ?: System.currentTimeMillis()
    onModelChange(
        StampFormat.withTimestamp(
            model = model,
            millis = millis,
            language = language,
            datePattern = pattern,
            timePattern = model.timePattern,
            yearEra = model.yearEra,
            timezoneId = model.timezoneId
        )
    )
}

private fun applyOverlayTimePattern(
    model: StampModel,
    pattern: TimePattern,
    onModelChange: (StampModel) -> Unit
) {
    val millis = model.timestampMillis ?: System.currentTimeMillis()
    // withTimestamp ไม่แก้ yearEra จึงคงค่าปีและรูปแบบวันที่เดิมไว้
    val updated = StampFormat.withTimestamp(
        model = model,
        millis = millis,
        language = AppLanguage.TH,
        datePattern = model.datePattern,
        timePattern = pattern,
        yearEra = model.yearEra,
        timezoneId = model.timezoneId
    )
    // คงข้อความวันที่และวันในสัปดาห์เดิม เพราะเปลี่ยนเฉพาะรูปแบบเวลา
    onModelChange(
        updated.copy(
            dateText = model.dateText,
            weekdayText = model.weekdayText
        )
    )
}

private fun overlayTextFor(model: StampModel, element: StampElement): String? = when (element) {
    StampElement.TITLE -> model.title
    StampElement.PLACE -> model.place
    StampElement.CAPTION -> model.caption
    StampElement.COMPANY -> model.company
    StampElement.EMPLOYEE -> model.employee
    StampElement.JOB_DETAIL -> model.jobDetail
    StampElement.NOTE -> model.note
    else -> null
}

private fun overlayWithText(model: StampModel, element: StampElement, value: String): StampModel =
    when (element) {
        StampElement.TITLE -> model.copy(title = value)
        StampElement.PLACE -> model.copy(place = value)
        StampElement.CAPTION -> model.copy(caption = value)
        StampElement.COMPANY -> model.copy(company = value)
        StampElement.EMPLOYEE -> model.copy(employee = value)
        StampElement.JOB_DETAIL -> model.copy(jobDetail = value)
        StampElement.NOTE -> model.copy(note = value)
        else -> model
    }

private fun overlayVisible(model: StampModel, element: StampElement): Boolean? = when (element) {
    StampElement.TITLE -> model.showTitle
    StampElement.PLACE -> model.showPlace
    StampElement.CAPTION -> model.showCaption
    StampElement.COMPANY -> model.showCompany
    StampElement.EMPLOYEE -> model.showEmployee
    StampElement.JOB_DETAIL -> model.showJobDetail
    StampElement.NOTE -> model.showNote
    else -> null
}

private fun overlayWithVisible(model: StampModel, element: StampElement, visible: Boolean): StampModel =
    when (element) {
        StampElement.TITLE -> model.copy(showTitle = visible)
        StampElement.PLACE -> model.copy(showPlace = visible)
        StampElement.CAPTION -> model.copy(showCaption = visible)
        StampElement.COMPANY -> model.copy(showCompany = visible)
        StampElement.EMPLOYEE -> model.copy(showEmployee = visible)
        StampElement.JOB_DETAIL -> model.copy(showJobDetail = visible)
        StampElement.NOTE -> model.copy(showNote = visible)
        else -> model
    }
