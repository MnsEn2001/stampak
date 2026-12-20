package dev.orqen.stampak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StampCoreTest {

    private val leapDayMillis = 1709208000000L // 2024-02-29T12:00:00Z

    @Test
    fun dateUsesTimezoneAndEra() {
        assertEquals(
            "29.02.2024",
            StampFormat.formatDate(leapDayMillis, "Asia/Bangkok", DatePattern.DMY_DOT, YearEra.CE, AppLanguage.EN)
        )
        assertEquals(
            "29.02.2567",
            StampFormat.formatDate(leapDayMillis, "Asia/Bangkok", DatePattern.DMY_DOT, YearEra.BE, AppLanguage.TH)
        )
        assertEquals(
            "2024-02-29",
            StampFormat.formatDate(leapDayMillis, "UTC", DatePattern.YMD_DASH, YearEra.CE, AppLanguage.EN)
        )
    }

    @Test
    fun timeSupports24And12Hour() {
        assertEquals("19:00", StampFormat.formatTime(leapDayMillis, "Asia/Bangkok", TimePattern.H24_HM))
        assertEquals("19:00:00", StampFormat.formatTime(leapDayMillis, "Asia/Bangkok", TimePattern.H24_HMS))
        assertEquals("7:00 PM", StampFormat.formatTime(leapDayMillis, "Asia/Bangkok", TimePattern.H12_HM))
        assertEquals("12:00 PM", StampFormat.formatTime(leapDayMillis, "UTC", TimePattern.H12_HM))
    }

    @Test
    fun weekdayMatchesCalendarDate() {
        val en = StampFormat.formatWeekday(leapDayMillis, "UTC", AppLanguage.EN)
        assertTrue(en.equals("Thursday", ignoreCase = true))
        val th = StampFormat.formatWeekday(leapDayMillis, "Asia/Bangkok", AppLanguage.TH)
        assertTrue(th.isNotBlank())
    }

    @Test
    fun editingDateRecomputesWeekdayAndKeepsTypedText() {
        val start = StampModel(
            timezoneId = "Asia/Bangkok",
            datePattern = DatePattern.DMY_DOT,
            timePattern = TimePattern.H24_HMS,
            yearEra = YearEra.CE,
            timestampMillis = leapDayMillis,
            dateText = "29.02.2024",
            timeText = "19:00:00"
        )
        // 1 มี.ค. 2025 เป็นวันเสาร์
        val edited = StampFormat.withEditedDateText(start, "01/03/2025", AppLanguage.EN)
        assertEquals("01/03/2025", edited.dateText)
        assertEquals("19:00:00", edited.timeText)
        assertTrue(edited.weekdayText.equals("Saturday", ignoreCase = true))
        assertNotNull(edited.timestampMillis)
    }

    @Test
    fun editingBuddhistEraDateConvertsYear() {
        val start = StampModel(
            timezoneId = "Asia/Bangkok",
            datePattern = DatePattern.DMY_DOT,
            timePattern = TimePattern.H24_HM,
            yearEra = YearEra.BE,
            timestampMillis = leapDayMillis,
            dateText = "29.02.2567",
            timeText = "19:00"
        )
        val edited = StampFormat.withEditedDateText(start, "01.03.2568", AppLanguage.EN)
        assertTrue(edited.weekdayText.equals("Saturday", ignoreCase = true))
        val zoned = StampFormat.zoned(edited.timestampMillis!!, "Asia/Bangkok")
        assertEquals(2025, zoned.year)
        assertEquals(3, zoned.monthValue)
        assertEquals(1, zoned.dayOfMonth)
    }

    @Test
    fun editingTimeHandlesAmPm() {
        val start = StampModel(
            timezoneId = "Asia/Bangkok",
            datePattern = DatePattern.DMY_DOT,
            timePattern = TimePattern.H12_HM,
            yearEra = YearEra.CE,
            timestampMillis = leapDayMillis,
            dateText = "01.03.2025",
            timeText = "07:00 PM"
        )
        val edited = StampFormat.withEditedTimeText(start, "11:30 PM", AppLanguage.EN)
        val zoned = StampFormat.zoned(edited.timestampMillis!!, "Asia/Bangkok")
        assertEquals(23, zoned.hour)
        assertEquals(30, zoned.minute)
        assertTrue(edited.weekdayText.equals("Saturday", ignoreCase = true))
    }

    @Test
    fun unreadableDateKeepsPreviousTimestamp() {
        val start = StampModel(
            timezoneId = "Asia/Bangkok",
            timestampMillis = leapDayMillis,
            dateText = "29.02.2024"
        )
        val edited = StampFormat.withEditedDateText(start, "ไม่ใช่วันที่", AppLanguage.TH)
        assertEquals("ไม่ใช่วันที่", edited.dateText)
        assertEquals(leapDayMillis, edited.timestampMillis)
    }

    @Test
    fun worldPixelRoundTrip() {
        val zoom = 12
        val (x, y) = MapCoordinates.toWorldPixel(13.7563, 100.5018, zoom)
        val (lat, lng) = MapCoordinates.fromWorldPixel(x, y, zoom)
        assertEquals(13.7563, lat, 0.0001)
        assertEquals(100.5018, lng, 0.0001)
    }

    @Test
    fun coordinateValidationRejectsOutOfRangeValues() {
        assertEquals(null, parseLatitude("91.0"))
        assertEquals(null, parseLongitude("-181.0"))
        assertEquals(13.75, parseLatitude("13.75"))
        assertEquals(100.5, parseLongitude("100.5"))
    }

    @Test
    fun distanceIsZeroForSamePoint() {
        assertEquals(0.0, MapCoordinates.distanceMeters(13.7563, 100.5018, 13.7563, 100.5018), 0.001)
        assertTrue(MapCoordinates.distanceMeters(13.7563, 100.5018, 13.7563, 100.5118) > 1000.0)
    }

    @Test
    fun tileWindowCoversThreeByThreeAroundCenter() {
        val zoom = 12
        val window = MapCoordinates.tileWindow(
            lat = 13.7563,
            lng = 100.5018,
            zoom = zoom,
            layer = MapLayer.STREET,
            radius = 1
        )
        val centerX = MapCoordinates.toTileX(100.5018, zoom)
        val centerY = MapCoordinates.toTileY(13.7563, zoom)

        assertEquals(9, window.size)
        assertEquals(9, window.distinct().size)
        assertTrue(window.all { it.z == zoom && it.layer == MapLayer.STREET })
        assertTrue(window.any { it.x == centerX && it.y == centerY })
        assertEquals(centerX - 1, window.minOf { it.x })
        assertEquals(centerX + 1, window.maxOf { it.x })
        assertEquals(centerY - 1, window.minOf { it.y })
        assertEquals(centerY + 1, window.maxOf { it.y })
    }

    @Test
    fun tileWindowWrapsAcrossDateLineAtLowZoom() {
        val zoom = 3
        val window = MapCoordinates.tileWindow(
            lat = 0.0,
            lng = 179.9,
            zoom = zoom,
            layer = MapLayer.HYBRID
        )

        assertEquals(9, window.size)
        assertTrue(window.any { it.x == 0 })
        assertTrue(window.all { it.x in 0 until (1 shl zoom) })
        assertTrue(window.all { it.y in 0 until (1 shl zoom) })
        assertEquals(zoom, window.first().z)
    }

    @Test
    fun tileWindowClampsLatitudeAtMapEdge() {
        val zoom = 3
        val window = MapCoordinates.tileWindow(
            lat = 85.0,
            lng = 0.0,
            zoom = zoom,
            layer = MapLayer.SATELLITE,
            radius = 1
        )

        assertEquals(9, window.size)
        assertTrue(window.all { it.y >= 0 })
        assertTrue(window.any { it.y == 0 })
    }

    @Test
    fun scalingKeepsAspectRatio() {
        val fullHd = PhotoRepository.scaledTargetSize(4000, 3000, ExportResolution.FULL_HD)
        assertEquals(1920, fullHd.first)
        assertEquals(1440, fullHd.second)

        val original = PhotoRepository.scaledTargetSize(4032, 3024, ExportResolution.ORIGINAL)
        assertEquals(4032, original.first)
        assertEquals(3024, original.second)
    }
}
