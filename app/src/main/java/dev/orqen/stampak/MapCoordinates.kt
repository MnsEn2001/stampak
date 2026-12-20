package dev.orqen.stampak

import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/** ค่าคงที่และการแปลงพิกัดสำหรับแผนที่แบบ Web Mercator */
object MapCoordinates {
    const val MIN_ZOOM = 3
    const val MAX_ZOOM = 19

    fun clampLatitude(lat: Double): Double = lat.coerceIn(-85.05112878, 85.05112878)

    fun clampLatitudeInput(lat: Double): Double = lat.coerceIn(-90.0, 90.0)

    fun wrapLongitude(lng: Double): Double {
        var value = lng
        while (value < -180.0) value += 360.0
        while (value > 180.0) value -= 360.0
        return value
    }

    fun toTileX(lng: Double, zoom: Int): Int {
        val n = 1 shl zoom
        val x = ((wrapLongitude(lng) + 180.0) / 360.0 * n).toInt()
        return x.coerceIn(0, n - 1)
    }

    fun toTileY(lat: Double, zoom: Int): Int {
        val n = 1 shl zoom
        val rad = clampLatitude(lat) * PI / 180.0
        val y = ((1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0 * n).toInt()
        return y.coerceIn(0, n - 1)
    }

    /**
     * รายชื่อกระเบื้องรอบจุดที่ต้องการ รวมแผ่นกลางและเพื่อนบ้าน radius ชั้น
     * ค่าเริ่มต้น radius = 1 จึงได้กริด 3×3 สำหรับตรวจ/โหลดล่วงหน้ารอบตำแหน่งที่กำหนด
     * พิกัด x จะวนข้ามเส้นวันที่ และพิกัด y ถูกจำกัดไม่ให้หลุดขอบแผนที่
     */
    fun tileWindow(
        lat: Double,
        lng: Double,
        zoom: Int,
        layer: MapLayer,
        radius: Int = 1
    ): List<TileCoord> {
        val safeRadius = radius.coerceIn(0, 3)
        val n = 1 shl zoom
        val centerX = toTileX(lng, zoom)
        val centerY = toTileY(lat, zoom)
        return (-safeRadius..safeRadius).flatMap { dy ->
            (-safeRadius..safeRadius).map { dx ->
                TileCoord(
                    layer = layer,
                    z = zoom,
                    x = Math.floorMod(centerX + dx, n),
                    y = (centerY + dy).coerceIn(0, n - 1)
                )
            }
        }
    }

    /** ตำแหน่งของพิกัดบนภาพกระเบื้องขนาด tileSize หน่วยเป็นพิกเซล */
    fun toWorldPixel(lat: Double, lng: Double, zoom: Int, tileSize: Int = 256): Pair<Double, Double> {
        val n = (1 shl zoom).toDouble()
        val x = (wrapLongitude(lng) + 180.0) / 360.0 * n * tileSize
        val rad = clampLatitude(lat) * PI / 180.0
        val y = (1.0 - asinh(tan(rad)) / PI) / 2.0 * n * tileSize
        return x to y
    }

    fun fromWorldPixel(x: Double, y: Double, zoom: Int, tileSize: Int = 256): Pair<Double, Double> {
        val n = (1 shl zoom).toDouble() * tileSize
        val lng = x / n * 360.0 - 180.0
        val latRad = kotlin.math.atan(kotlin.math.sinh(PI * (1.0 - 2.0 * y / n)))
        return Math.toDegrees(latRad) to wrapLongitude(lng)
    }

    fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val earthRadius = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) *
            cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        return 2 * earthRadius * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
    }
}
