package dev.orqen.stampak

import java.util.Locale
import kotlin.math.abs

enum class MapDock(val label: String) {
    TOP("บนสุด"),
    BOTTOM("ล่างสุด")
}

enum class MapStyle(val label: String) {
    STANDARD("แผนที่จริง"),
    NIGHT("กลางคืน"),
    RETRO("โทนอุ่น")
}

enum class CardTheme(val label: String) {
    GLASS("กระจกเข้ม"),
    PAPER("กระดาษอุ่น"),
    INK("หมึกดำ")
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
 * Snapshot ของทุกอย่างที่ปรากฏบนแสตมป์
 *
 * ค่า lat/lng และ latText/lngText แยกกันเพื่อให้ผู้ใช้พิมพ์แก้ไขได้อิสระ
 * โดยภาพPreviewจะใช้ค่าล่าสุดที่ถูกต้องเสมอ และปุ่มบันทึกจะถูกปิดเมื่อพิกัดไม่ถูกต้อง
 */
data class StampModel(
    val title: String = "กรุงเทพฯ",
    val place: String = "กรุงเทพมหานคร ประเทศไทย",
    val caption: String = "เช้าวันธรรมดาในเมือง",
    val dateText: String = "18.06.2025",
    val timeText: String = "09:41",
    val latText: String = "13.75633",
    val lngText: String = "100.50177",
    val lat: Double = 13.75633,
    val lng: Double = 100.50177,
    val mapVisible: Boolean = true,
    val mapDock: MapDock = MapDock.BOTTOM,
    val mapSize: Float = 0.30f,
    val zoom: Int = 15,
    val mapStyle: MapStyle = MapStyle.STANDARD,
    val cardTheme: CardTheme = CardTheme.GLASS,
    val accentArgb: Long = 0xFFF4A261
)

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
