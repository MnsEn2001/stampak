package dev.orqen.stampak

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(
    settings: AppSettings,
    templates: List<StampTemplate>,
    onSettingsChanged: (AppSettings) -> Unit
) {
    val th = settings.language == AppLanguage.TH
    fun nextDate() = DatePattern.values()[(settings.datePattern.ordinal + 1) % DatePattern.values().size]
    fun nextTime() = TimePattern.values()[(settings.timePattern.ordinal + 1) % TimePattern.values().size]
    fun nextCamera() = CameraQuality.values()[(settings.cameraQuality.ordinal + 1) % CameraQuality.values().size]
    fun nextLayer(): MapLayer? {
        val options = listOf<MapLayer?>(null) + MapLayer.values().toList()
        return options[(options.indexOf(settings.mapLayer) + 1) % options.size]
    }
    fun nextStyle(): MapStyle? {
        val options = listOf<MapStyle?>(null) + MapStyle.values().toList()
        return options[(options.indexOf(settings.mapStyle) + 1) % options.size]
    }
    fun nextFormat() = ExportFormat.values()[(settings.exportFormat.ordinal + 1) % ExportFormat.values().size]
    fun nextResolution() = ExportResolution.values()[(settings.exportResolution.ordinal + 1) % ExportResolution.values().size]
    fun nextTemplate() = templates[(templates.indexOfFirst { it.id == settings.defaultTemplateId } + 1).coerceAtLeast(0) % templates.size]
    var confirmReset by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SettingsGroup(title = if (th) "ทั่วไป" else "General") {
            OptionRow(if (th) "ภาษา" else "Language", if (th) "ไทย" else "English") {
                onSettingsChanged(settings.copy(language = if (settings.language == AppLanguage.TH) AppLanguage.EN else AppLanguage.TH))
            }
            ToggleRow(if (th) "ธีมมืด" else "Dark theme", settings.darkTheme) {
                onSettingsChanged(settings.copy(darkTheme = it))
            }
            }
        }
        item {
            SettingsGroup(title = if (th) "วันที่และเวลา" else "Date & time") {
            OptionRow(if (th) "รูปแบบวันที่" else "Date format", settings.datePattern.labelTh.let { if (th) it else settings.datePattern.labelEn }) {
                onSettingsChanged(settings.copy(datePattern = nextDate()))
            }
            OptionRow(if (th) "รูปแบบเวลา" else "Time format", if (th) settings.timePattern.labelTh else settings.timePattern.labelEn) {
                onSettingsChanged(settings.copy(timePattern = nextTime()))
            }
            OptionRow(
                if (th) "ปี พ.ศ. / ค.ศ." else "Year era",
                when (settings.yearEra) {
                    YearEra.BE -> if (th) "พ.ศ." else "B.E."
                    YearEra.CE -> if (th) "ค.ศ." else "C.E."
                }
            ) {
                onSettingsChanged(settings.copy(yearEra = if (settings.yearEra == YearEra.BE) YearEra.CE else YearEra.BE))
            }
            }
        }
        item {
            SettingsGroup(title = if (th) "กล้อง" else "Camera") {
            OptionRow(if (th) "คุณภาพกล้อง" else "Camera quality", if (th) settings.cameraQuality.labelTh else settings.cameraQuality.labelEn) {
                onSettingsChanged(settings.copy(cameraQuality = nextCamera()))
            }
            }
        }
        item {
            SettingsGroup(title = if (th) "คุณภาพและเทมเพลต" else "Quality & template") {
            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (th) "คุณภาพการบีบอัด" else "Export quality",
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        StampakPill(
                            text = "${settings.exportQuality}%",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Slider(
                        value = settings.exportQuality.toFloat(),
                        onValueChange = { onSettingsChanged(settings.copy(exportQuality = it.toInt())) },
                        valueRange = 50f..100f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (th) "50% • ประหยัดพื้นที่" else "50% • Smaller file",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(
                            text = if (th) "100% • คมชัดสูงสุด" else "100% • Best quality",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
            OptionRow(if (th) "เทมเพลตเริ่มต้น" else "Default template", nextTemplateIf(settings, templates).name(settings.language)) {
                onSettingsChanged(settings.copy(defaultTemplateId = nextTemplate().id))
            }
            }
        }
        item {
            SettingsGroup(title = if (th) "แผนที่และหน่วยวัด" else "Map & units") {
            OptionRow(
                if (th) "ประเภทแผนที่" else "Map layer",
                settings.mapLayer?.let { if (th) it.labelTh else it.labelEn }
                    ?: if (th) "ตามเทมเพลต" else "Use template"
            ) {
                onSettingsChanged(settings.copy(mapLayer = nextLayer()))
            }
            OptionRow(
                if (th) "สไตล์แผนที่" else "Map style",
                settings.mapStyle?.let { if (th) it.labelTh else it.labelEn }
                    ?: if (th) "ตามเทมเพลต" else "Use template"
            ) {
                onSettingsChanged(settings.copy(mapStyle = nextStyle()))
            }
            OptionRow(if (th) "หน่วยวัด" else "Units", if (th) settings.units.labelTh else settings.units.labelEn) {
                onSettingsChanged(settings.copy(units = if (settings.units == UnitSystem.METRIC) UnitSystem.IMPERIAL else UnitSystem.METRIC))
            }
            }
        }
        item {
            SettingsGroup(title = if (th) "การบันทึกและส่งออก" else "Capture & export") {
            ToggleRow(if (th) "เก็บภาพต้นฉบับ" else "Keep original image", settings.saveOriginal) {
                onSettingsChanged(settings.copy(saveOriginal = it))
            }
            ToggleRow(if (th) "เก็บภาพต้นฉบับไม่มีตรา" else "Keep original without stamp", settings.saveOriginalsWithoutStamp) {
                onSettingsChanged(settings.copy(saveOriginalsWithoutStamp = it))
            }
            OptionRow(if (th) "รูปแบบไฟล์ส่งออก" else "Export format", settings.exportFormat.name) {
                onSettingsChanged(settings.copy(exportFormat = nextFormat()))
            }
            OptionRow(if (th) "ความละเอียดส่งออก" else "Export resolution", if (th) settings.exportResolution.labelTh else settings.exportResolution.labelEn) {
                onSettingsChanged(settings.copy(exportResolution = nextResolution()))
            }
            }
        }
        item {
            SettingsGroup(title = if (th) "รายละเอียดบนตราประทับ" else "Stamp details") {
            ToggleRow(if (th) "แสดงพิกัด GPS" else "Show GPS", settings.showGps) {
                onSettingsChanged(settings.copy(showGps = it))
            }
            ToggleRow(if (th) "แสดงชื่อสถานที่" else "Show place name", settings.showPlaceName) {
                onSettingsChanged(settings.copy(showPlaceName = it))
            }
            ToggleRow(if (th) "แสดงทิศทาง" else "Show heading", settings.showHeading) {
                onSettingsChanged(settings.copy(showHeading = it))
            }
            ToggleRow(if (th) "แสดงโลโก้ Stampak" else "Show Stampak logo", settings.showLogo) {
                onSettingsChanged(settings.copy(showLogo = it))
            }
            ToggleRow(if (th) "แสดงหมายเลขภาพ" else "Show photo number", settings.showPhotoNumber) {
                onSettingsChanged(settings.copy(showPhotoNumber = it))
            }
            }
        }
        item {
            OutlinedButton(
                onClick = { confirmReset = true },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text(
                    text = if (th) "คืนค่าเริ่มต้นการตั้งค่า" else "Reset settings",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = {
                Text(
                    text = if (th) "คืนค่าการตั้งค่าทั้งหมด?" else "Reset all settings?",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = if (th) {
                        "รายการที่ตั้งไว้จะกลับเป็นค่าเริ่มต้น แต่ภาพที่บันทึกและเทมเพลตของคุณยังอยู่ครบ"
                    } else {
                        "Your preferences return to defaults. Saved photos and your templates stay intact."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    onSettingsChanged(AppSettings(language = settings.language))
                }) {
                    Text(
                        text = if (th) "คืนค่าเริ่มต้น" else "Reset",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text(if (th) "ยกเลิก" else "Cancel")
                }
            }
        )
    }
}

private fun nextTemplateIf(settings: AppSettings, templates: List<StampTemplate>): StampTemplate =
    templates.firstOrNull { it.id == settings.defaultTemplateId } ?: TemplateCatalog.builtIns.first()

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth()) {
        StampakSectionLabel(
            text = title,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            content = content
        )
    }
}

@Composable
private fun OptionRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = value,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        StampakPill(
            text = "เปลี่ยน",
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
