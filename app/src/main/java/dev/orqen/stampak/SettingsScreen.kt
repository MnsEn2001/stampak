package dev.orqen.stampak

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            OptionRow(if (th) "ภาษา" else "Language", if (th) "ไทย" else "English") {
                onSettingsChanged(settings.copy(language = if (settings.language == AppLanguage.TH) AppLanguage.EN else AppLanguage.TH))
            }
            ToggleRow(if (th) "ธีมมืด" else "Dark theme", settings.darkTheme) {
                onSettingsChanged(settings.copy(darkTheme = it))
            }
            OptionRow(if (th) "รูปแบบวันที่" else "Date format", settings.datePattern.labelTh.let { if (th) it else settings.datePattern.labelEn }) {
                onSettingsChanged(settings.copy(datePattern = nextDate()))
            }
            OptionRow(if (th) "รูปแบบเวลา" else "Time format", if (th) settings.timePattern.labelTh else settings.timePattern.labelEn) {
                onSettingsChanged(settings.copy(timePattern = nextTime()))
            }
            OptionRow(if (th) "ปี พ.ศ. / ค.ศ." else "Year era", if (settings.yearEra == YearEra.BE) "พ.ศ." else "ค.ศ.") {
                onSettingsChanged(settings.copy(yearEra = if (settings.yearEra == YearEra.BE) YearEra.CE else YearEra.BE))
            }
            OptionRow(if (th) "คุณภาพกล้อง" else "Camera quality", if (th) settings.cameraQuality.labelTh else settings.cameraQuality.labelEn) {
                onSettingsChanged(settings.copy(cameraQuality = nextCamera()))
            }
            Text(if (th) "คุณภาพการบีบอัด: ${settings.exportQuality}" else "Export quality: ${settings.exportQuality}")
            Slider(
                value = settings.exportQuality.toFloat(),
                onValueChange = { onSettingsChanged(settings.copy(exportQuality = it.toInt())) },
                valueRange = 50f..100f
            )
            OptionRow(if (th) "เทมเพลตเริ่มต้น" else "Default template", nextTemplateIf(settings, templates).name(settings.language)) {
                onSettingsChanged(settings.copy(defaultTemplateId = nextTemplate().id))
            }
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
            Button(onClick = { onSettingsChanged(AppSettings(language = settings.language)) }) {
                Text(if (th) "คืนค่าเริ่มต้นการตั้งค่า" else "Reset settings")
            }
        }
    }
}

private fun nextTemplateIf(settings: AppSettings, templates: List<StampTemplate>): StampTemplate =
    templates.firstOrNull { it.id == settings.defaultTemplateId } ?: TemplateCatalog.builtIns.first()

@Composable
private fun OptionRow(label: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label)
            Text(value, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = onClick) { Text("เปลี่ยน") }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
