package dev.orqen.stampak

import java.util.Locale
import kotlin.math.abs

enum class MapStyle(val labelTh: String, val labelEn: String) {
    STANDARD("แผนที่จริง", "Standard"),
    NIGHT("กลางคืน", "Night"),
    RETRO("โทนอุ่น", "Warm")
}

enum class MapLayer(val labelTh: String, val labelEn: String) {
    STREET("ถนน", "Street"),
    SATELLITE("ดาวเทียม", "Satellite"),
    HYBRID("ดาวเทียม + ป้ายชื่อ", "Hybrid")
}

enum class MapCorner(val labelTh: String, val labelEn: String) {
    BOTTOM_RIGHT("ล่างขวา", "Bottom right"),
    BOTTOM_LEFT("ล่างซ้าย", "Bottom left"),
    TOP_RIGHT("บนขวา", "Top right"),
    TOP_LEFT("บนซ้าย", "Top left")
}

enum class InfoDock(val labelTh: String, val labelEn: String) {
    BOTTOM_LEFT("ล่างซ้าย", "Bottom left"),
    TOP_LEFT("บนซ้าย", "Top left")
}

enum class CardTheme(val labelTh: String, val labelEn: String) {
    GLASS("กระจกเข้ม", "Dark glass"),
    PAPER("กระดาษอุ่น", "Warm paper"),
    INK("หมึกดำ", "Ink")
}

enum class StampFont(val labelTh: String, val labelEn: String) {
    SANS("ไม่มีหัว", "Sans"),
    SERIF("มีหัว", "Serif"),
    MONO("ตัวเลขเรียง", "Mono")
}

enum class DatePattern(val labelTh: String, val labelEn: String) {
    DMY_DOT("วว.ดด.ปปปป", "DD.MM.YYYY"),
    DMY_SLASH("วว/ดด/ปปปป", "DD/MM/YYYY"),
    YMD_DASH("ปปปป-ดด-วว", "YYYY-MM-DD"),
    DMY_LONG("วันที่เต็ม", "Long date"),
    MDY_SLASH("ดด/วว/ปปปป", "MM/DD/YYYY")
}

enum class TimePattern(val labelTh: String, val labelEn: String) {
    H24_HM("24 ชม. นาที", "24h HH:mm"),
    H24_HMS("24 ชม. วินาที", "24h HH:mm:ss"),
    H12_HM("12 ชม. นาที", "12h hh:mm a"),
    H12_HMS("12 ชม. วินาที", "12h hh:mm:ss a")
}

enum class YearEra(val labelTh: String, val labelEn: String) {
    CE("ค.ศ.", "CE"),
    BE("พ.ศ.", "BE")
}

data class AccentOption(val name: String, val color: Long)

val accentOptions = listOf(
    AccentOption("ส้มอำพัน", 0xFFF4A261),
    AccentOption("ปะการัง", 0xFFFF6B6B),
    AccentOption("เทอร์ควอยซ์", 0xFF2EC4B6),
    AccentOption("ม่วงไลแลค", 0xFF9B8AFB),
    AccentOption("มะนาว", 0xFFB7E36B),
    AccentOption("ขาวหมอก", 0xFFF8FAFC)
)

/**
 * ข้อมูลที่ปรากฏบนแสตมป์และแก้ไขได้ทั้งหมด
 *
 * latText/lngText เก็บสิ่งที่ผู้ใช้พิมพ์ ส่วน lat/lng คือค่าล่าสุดที่ถูกต้อง
 * ค่าเริ่มต้นไม่มีพิกัดหรือเวลาปลอม ระบบจะเติมจากอุปกรณ์เมื่อได้รับข้อมูลจริงเท่านั้น
 */
data class StampModel(
    val title: String = "",
    val place: String = "",
    val caption: String = "",
    val company: String = "",
    val employee: String = "",
    val jobDetail: String = "",
    val note: String = "",
    val logoPath: String? = null,

    val dateText: String = "",
    val timeText: String = "",
    val weekdayText: String = "",
    val timestampMillis: Long? = null,
    val timezoneId: String = java.util.TimeZone.getDefault().id,
    val datePattern: DatePattern = DatePattern.DMY_DOT,
    val timePattern: TimePattern = TimePattern.H24_HM,
    val yearEra: YearEra = YearEra.CE,

    val latText: String = "",
    val lngText: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val accuracyMeters: Float? = null,
    val altitudeMeters: Double? = null,
    val addressCountry: String = "",
    val addressProvince: String = "",
    val addressDistrict: String = "",
    val addressSubdistrict: String = "",
    val addressStreet: String = "",
    val addressPostal: String = "",
    val addressPlaceName: String = "",

    val mapVisible: Boolean = true,
    val mapCorner: MapCorner = MapCorner.BOTTOM_RIGHT,
    val mapSize: Float = StampMetrics.MAP_DEFAULT,
    val zoom: Int = 15,
    val mapStyle: MapStyle = MapStyle.STANDARD,
    val mapLayer: MapLayer = MapLayer.STREET,
    val headingDegrees: Float? = null,
    val showHeadingCone: Boolean = true,
    val pinColorArgb: Long = 0xFFE53935,

    val cardTheme: CardTheme = CardTheme.GLASS,
    val accentArgb: Long = 0xFFF4A261,
    val font: StampFont = StampFont.SANS,
    val fontScale: Float = StampMetrics.FONT_SCALE_DEFAULT,
    val opacity: Float = 1.0f,
    val panelOpacity: Float = 0.86f,
    val textBackgroundArgb: Long = 0xCC111827,
    val customTextColor: Long? = null,
    val infoDock: InfoDock = InfoDock.BOTTOM_LEFT,
    val textOffsetX: Float = 0f,
    val textOffsetY: Float = 0f,

    val showTitle: Boolean = true,
    val showPlace: Boolean = true,
    val showCaption: Boolean = true,
    val showDate: Boolean = true,
    val showTime: Boolean = true,
    val showAddress: Boolean = true,
    val showCoordinates: Boolean = true,
    val showLogo: Boolean = true,
    val showPhotoNumber: Boolean = true,
    val showAltitude: Boolean = false,
    val showAccuracy: Boolean = false,
    val showCompany: Boolean = true,
    val showEmployee: Boolean = true,
    val showJobDetail: Boolean = true,
    val showNote: Boolean = true,
    val showPanelBackground: Boolean = true,
    val photoNumber: String = ""
) {
    val hasCoordinates: Boolean
        get() = parseLatitude(latText) != null && parseLongitude(lngText) != null
}

fun parseLatitude(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in -90.0..90.0 }

fun parseLongitude(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in -180.0..180.0 }

fun formatLatField(value: Double): String = String.format(Locale.US, "%.5f", value)

fun formatLngField(value: Double): String = String.format(Locale.US, "%.5f", value)

fun formatCoordinate(value: Double, isLatitude: Boolean): String {
    val direction = when {
        isLatitude && value >= 0.0 -> "N"
        isLatitude -> "S"
        value >= 0.0 -> "E"
        else -> "W"
    }
    return String.format(Locale.US, "%.5f° %s", abs(value), direction)
}

/** แหล่งที่มาของภาพ ใช้แยกภาพถ่ายในแอปออกจากภาพที่นำเข้าจากเครื่อง */
enum class PhotoSource {
    CAMERA,
    IMPORTED
}

data class StampAddress(
    val country: String = "",
    val province: String = "",
    val district: String = "",
    val subdistrict: String = "",
    val street: String = "",
    val postalCode: String = "",
    val placeName: String = ""
) {
    fun isBlank(): Boolean =
        country.isBlank() && province.isBlank() && district.isBlank() &&
            subdistrict.isBlank() && street.isBlank() && postalCode.isBlank() && placeName.isBlank()

    fun oneLine(): String = listOf(street, subdistrict, district, province, postalCode, country)
        .filter { it.isNotBlank() }
        .joinToString(", ")
}

/**
 * ข้อมูลจริง ณ เวลาที่ถ่ายภาพหรือนำเข้าภาพ ห้ามแก้ไขเมื่อผู้ใช้ปรับข้อมูลตราประทับภายหลัง
 */
data class OriginalMetadata(
    val capturedAtMillis: Long,
    val timezoneId: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float? = null,
    val altitudeMeters: Double? = null,
    val headingDegrees: Float? = null,
    val address: StampAddress = StampAddress(),
    val source: PhotoSource = PhotoSource.CAMERA
)

data class MapSnapshot(
    val path: String? = null,
    val provider: String = "OpenStreetMap",
    val style: MapStyle = MapStyle.STANDARD,
    val zoom: Int = 15
)

data class EditEvent(
    val timestampMillis: Long,
    val action: String,
    val summary: String
)

/**
 * ระเบียนภาพหนึ่งรายการ: ภาพต้นฉบับไม่ถูกเขียนทับ และข้อมูลที่แสดงผลสร้างใหม่จาก editable ทุกครั้ง
 */
data class PhotoRecord(
    val photoId: String,
    val originalImagePath: String,
    val exportedImagePath: String? = null,
    val originalMetadata: OriginalMetadata,
    val originalEditable: StampModel,
    val editable: StampModel,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val watermarkTemplateId: String = "classic_gps",
    val watermarkSettingsJson: String = "{}",
    val mapSnapshot: MapSnapshot = MapSnapshot(),
    val editHistory: List<EditEvent> = emptyList(),
    val isEdited: Boolean = false,
    val imageWidth: Int = 0,
    val imageHeight: Int = 0
)
