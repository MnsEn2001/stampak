package dev.orqen.stampak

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val InkColor = Color(0xFF1F2937)
private val MutedInk = Color(0xFF6B655B)
private val PaperBackground = Color(0xFFF4F0E8)
private val SoftPanel = Color(0xFFFFFBF4)
private val LineSoft = Color(0xFFE2DACB)

/**
 * หน้าจอแก้ไขแสตมป์: ทุกช่องใน StampModel แก้ได้จากที่นี่
 * ข้อความที่ยังไม่ถูกต้องจะไม่ถูกบันทึกลงภาพ จนกว่าพิกัดจะเป็นตัวเลขในช่วงที่ใช้ได้
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    onShare: () -> Unit
) {
    val parsedLat = parseLatitude(model.latText)
    val parsedLng = parseLongitude(model.lngText)
    val coordinatesValid = parsedLat != null && parsedLng != null
    val accent = Color(model.accentArgb.toInt())
    val now = Date()
    val dateFormat = SimpleDateFormat("dd.MM.yyyy", Locale.US)
    val timeFormat = SimpleDateFormat("HH:mm", Locale.US)

    Column(modifier = Modifier.fillMaxSize().background(PaperBackground)) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "STAMPAK",
                        color = InkColor,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp
                    )
                    Text(
                        text = "สร้างแสตมป์จากรูปของคุณ ปรับได้ทุกจุด",
                        color = MutedInk,
                        fontSize = 12.sp
                    )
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
                        StampPreview(
                            model = model,
                            photo = photo,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onTakePhoto,
                            enabled = !busy,
                            colors = ButtonDefaults.buttonColors(containerColor = InkColor),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("ถ่ายรูป", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onPickPhoto,
                            enabled = !busy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("เลือกรูป", color = InkColor, fontWeight = FontWeight.Bold)
                        }
                        if (photo != null) {
                            TextButton(onClick = onClearPhoto, enabled = !busy) {
                                Text("ลบรูป", color = Color(0xFFB0493A), fontWeight = FontWeight.Bold)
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
                SectionCard(title = "ข้อความบนแสตมป์") {
                    OutlinedTextField(
                        value = model.title,
                        onValueChange = { onModelChange(model.copy(title = it)) },
                        label = { Text("ชื่อสถานที่") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = model.place,
                        onValueChange = { onModelChange(model.copy(place = it)) },
                        label = { Text("จังหวัด / ประเทศ") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = model.caption,
                        onValueChange = { onModelChange(model.copy(caption = it)) },
                        label = { Text("คำบรรยายสั้น ๆ") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                SectionCard(title = "วันที่และเวลา") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = model.dateText,
                            onValueChange = { onModelChange(model.copy(dateText = it)) },
                            label = { Text("วันที่") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = model.timeText,
                            onValueChange = { onModelChange(model.copy(timeText = it)) },
                            label = { Text("เวลา") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Pill(
                            text = "วันนี้",
                            selected = false,
                            accent = accent,
                            onClick = { onModelChange(model.copy(dateText = dateFormat.format(now))) }
                        )
                        Pill(
                            text = "เวลานี้",
                            selected = false,
                            accent = accent,
                            onClick = { onModelChange(model.copy(timeText = timeFormat.format(now))) }
                        )
                        Pill(
                            text = "วันนี้ + เวลานี้",
                            selected = false,
                            accent = accent,
                            onClick = {
                                onModelChange(
                                    model.copy(
                                        dateText = dateFormat.format(now),
                                        timeText = timeFormat.format(now)
                                    )
                                )
                            }
                        )
                    }
                }
            }

            item {
                SectionCard(title = "พิกัดและแผนที่") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = model.latText,
                            onValueChange = { raw ->
                                val parsed = parseLatitude(raw)
                                onModelChange(
                                    model.copy(latText = raw, lat = parsed ?: model.lat)
                                )
                            },
                            label = { Text("ละติจูด") },
                            placeholder = { Text("13.75633") },
                            singleLine = true,
                            isError = parsedLat == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = model.lngText,
                            onValueChange = { raw ->
                                val parsed = parseLongitude(raw)
                                onModelChange(
                                    model.copy(lngText = raw, lng = parsed ?: model.lng)
                                )
                            },
                            label = { Text("ลองจิจูด") },
                            placeholder = { Text("100.50177") },
                            singleLine = true,
                            isError = parsedLng == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = if (coordinatesValid) {
                            "พิกัดที่ใช้: ${formatLatField(parsedLat!!)}°, ${formatLngField(parsedLng!!)}°  •  แตะหรือลากแผนที่เพื่อเลือกใหม่"
                        } else {
                            "ละติจูดต้องอยู่ระหว่าง -90 ถึง 90 และลองจิจูดระหว่าง -180 ถึง 180"
                        },
                        color = if (coordinatesValid) MutedInk else Color(0xFFB0493A),
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .border(1.dp, LineSoft, RoundedCornerShape(18.dp))
                    ) {
                        StampMap(
                            lat = (parsedLat ?: model.lat).coerceIn(-85.05112878, 85.05112878),
                            lng = parsedLng ?: model.lng,
                            zoom = model.zoom.coerceIn(MapCoordinates.MIN_ZOOM, MapCoordinates.MAX_ZOOM),
                            style = model.mapStyle,
                            accent = accent,
                            interactive = true,
                            onPick = { newLat, newLng ->
                                onModelChange(
                                    model.copy(
                                        lat = newLat,
                                        lng = newLng,
                                        latText = formatLatField(newLat),
                                        lngText = formatLngField(newLng)
                                    )
                                )
                            },
                            onZoomChange = { newZoom ->
                                onModelChange(model.copy(zoom = newZoom))
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("แสดงแผนที่บนแสตมป์", color = InkColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("ปิดได้หากต้องการแสตมป์แบบไม่มีแผนที่", color = MutedInk, fontSize = 10.sp)
                        }
                        Switch(
                            checked = model.mapVisible,
                            onCheckedChange = { onModelChange(model.copy(mapVisible = it)) }
                        )
                    }
                    if (model.mapVisible) {
                        SettingLabel("ตำแหน่งแผนที่")
                        RowOptions(
                            options = MapDock.values().map { it to it.label },
                            selected = model.mapDock,
                            accent = accent,
                            onSelect = { onModelChange(model.copy(mapDock = it)) }
                        )
                        SettingLabel("ขนาดแผนที่ • ${(model.mapSize * 100).roundToInt()}%")
                        Slider(
                            value = model.mapSize.coerceIn(0.18f, 0.48f),
                            onValueChange = { onModelChange(model.copy(mapSize = (it * 100).roundToInt() / 100f)) },
                            valueRange = 0.18f..0.48f
                        )
                        SettingLabel("ระยะซูม • Z${model.zoom}")
                        Slider(
                            value = model.zoom.toFloat().coerceIn(3f, 19f),
                            onValueChange = { onModelChange(model.copy(zoom = it.roundToInt())) },
                            valueRange = 3f..19f,
                            steps = 15
                        )
                        SettingLabel("สไตล์แผนที่")
                        RowOptions(
                            options = MapStyle.values().map { it to it.label },
                            selected = model.mapStyle,
                            accent = accent,
                            onSelect = { onModelChange(model.copy(mapStyle = it)) }
                        )
                    }
                }
            }

            item {
                SectionCard(title = "ธีมและสีเน้น") {
                    SettingLabel("ธีมการ์ด")
                    RowOptions(
                        options = CardTheme.values().map { it to it.label },
                        selected = model.cardTheme,
                        accent = accent,
                        onSelect = { onModelChange(model.copy(cardTheme = it)) }
                    )
                    SettingLabel("สีเน้น • ${accentOptions.firstOrNull { it.color == model.accentArgb }?.name ?: "กำหนดเอง"}")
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
                Text("แชร์แสตมป์", color = InkColor, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onSave,
                enabled = !busy && coordinatesValid,
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(containerColor = InkColor),
                modifier = Modifier.weight(1f).height(50.dp)
            ) {
                Text(if (busy) "กำลังบันทึก..." else "บันทึกภาพ", color = Color.White, fontWeight = FontWeight.Bold)
            }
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
        Text(text = title, color = InkColor, fontSize = 15.sp, fontWeight = FontWeight.Black)
        content()
    }
}

@Composable
private fun SettingLabel(text: String) {
    Text(text = text, color = MutedInk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
                accent = accent,
                onClick = { onSelect(value) }
            )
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
