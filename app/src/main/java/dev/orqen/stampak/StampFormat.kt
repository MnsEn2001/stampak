package dev.orqen.stampak

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.roundToInt

/** ตัวจัดรูปแบบวันที่และเวลาที่คำนวณจาก timestamp จริงตาม timezone ที่กำหนด */
object StampFormat {
    private val thaiMonths = arrayOf(
        "มกราคม", "กุมภาพันธ์", "มีนาคม", "เมษายน", "พฤษภาคม", "มิถุนายน",
        "กรกฎาคม", "สิงหาคม", "กันยายน", "ตุลาคม", "พฤศจิกายน", "ธันวาคม"
    )
    private val englishMonths = arrayOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )
    private val thaiWeekdays = arrayOf(
        "วันจันทร์", "วันอังคาร", "วันพุธ", "วันพฤหัสบดี", "วันศุกร์", "วันเสาร์", "วันอาทิตย์"
    )
    private val englishWeekdays = arrayOf(
        "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    )

    fun zoned(millis: Long, timezoneId: String): ZonedDateTime {
        val zone = runCatching { ZoneId.of(timezoneId) }.getOrElse { ZoneId.systemDefault() }
        return Instant.ofEpochMilli(millis).atZone(zone)
    }

    fun formatDate(
        millis: Long,
        timezoneId: String,
        pattern: DatePattern,
        era: YearEra,
        language: AppLanguage
    ): String {
        val time = zoned(millis, timezoneId)
        val year = if (era == YearEra.BE) time.year + 543 else time.year
        return when (pattern) {
            DatePattern.DMY_DOT -> String.format(Locale.US, "%02d.%02d.%04d", time.dayOfMonth, time.monthValue, year)
            DatePattern.DMY_SLASH -> String.format(Locale.US, "%02d/%02d/%04d", time.dayOfMonth, time.monthValue, year)
            DatePattern.YMD_DASH -> String.format(Locale.US, "%04d-%02d-%02d", year, time.monthValue, time.dayOfMonth)
            DatePattern.MDY_SLASH -> String.format(Locale.US, "%02d/%02d/%04d", time.monthValue, time.dayOfMonth, year)
            DatePattern.DMY_LONG -> {
                val month = if (language == AppLanguage.TH) thaiMonths[time.monthValue - 1] else englishMonths[time.monthValue - 1]
                if (language == AppLanguage.TH) "${time.dayOfMonth} $month $year" else "${time.dayOfMonth} $month $year"
            }
        }
    }

    fun formatTime(
        millis: Long,
        timezoneId: String,
        pattern: TimePattern
    ): String {
        val time = zoned(millis, timezoneId)
        return when (pattern) {
            TimePattern.H24_HM -> String.format(Locale.US, "%02d:%02d", time.hour, time.minute)
            TimePattern.H24_HMS -> String.format(Locale.US, "%02d:%02d:%02d", time.hour, time.minute, time.second)
            TimePattern.H12_HM -> {
                val hour = ((time.hour + 11) % 12) + 1
                val suffix = if (time.hour < 12) "AM" else "PM"
                String.format(Locale.US, "%d:%02d %s", hour, time.minute, suffix)
            }
            TimePattern.H12_HMS -> {
                val hour = ((time.hour + 11) % 12) + 1
                val suffix = if (time.hour < 12) "AM" else "PM"
                String.format(Locale.US, "%d:%02d:%02d %s", hour, time.minute, time.second, suffix)
            }
        }
    }

    fun formatWeekday(millis: Long, timezoneId: String, language: AppLanguage): String {
        val time = zoned(millis, timezoneId)
        val index = time.dayOfWeek.value - 1
        return if (language == AppLanguage.TH) thaiWeekdays[index] else englishWeekdays[index]
    }

    fun withTimestamp(
        model: StampModel,
        millis: Long,
        language: AppLanguage,
        datePattern: DatePattern = model.datePattern,
        timePattern: TimePattern = model.timePattern,
        yearEra: YearEra = model.yearEra,
        timezoneId: String = model.timezoneId
    ): StampModel = model.copy(
        timestampMillis = millis,
        timezoneId = timezoneId,
        datePattern = datePattern,
        timePattern = timePattern,
        yearEra = yearEra,
        dateText = formatDate(millis, timezoneId, datePattern, yearEra, language),
        timeText = formatTime(millis, timezoneId, timePattern),
        weekdayText = formatWeekday(millis, timezoneId, language)
    )

    fun refreshTimestamp(model: StampModel, language: AppLanguage): StampModel {
        val millis = model.timestampMillis ?: return model
        return withTimestamp(
            model = model,
            millis = millis,
            language = language,
            datePattern = model.datePattern,
            timePattern = model.timePattern,
            yearEra = model.yearEra,
            timezoneId = model.timezoneId
        )
    }

    /**
     * เมื่อผู้ใช้พิมพ์วันที่เอง: อ่านวันที่ตามรูปแบบปัจจุบัน แปลงเป็น timestamp ในเขตเวลาที่ตั้งไว้
     * แล้วคำนวณวันในสัปดาห์ใหม่ให้ตรง หากอ่านไม่ได้จะคงข้อความที่พิมพ์ไว้โดยไม่แก้ค่าเดิม
     */
    fun withEditedDateText(model: StampModel, text: String, language: AppLanguage): StampModel {
        val edited = model.copy(dateText = text)
        val date = parseEditedDate(text, model.datePattern, model.yearEra) ?: return edited
        return applyEditedDateTime(edited, date, parseEditedTime(edited.timeText), language)
    }

    /** เมื่อผู้ใช้พิมพ์เวลาเอง: อ่านเวลาแล้วคำนวณวันในสัปดาห์ใหม่จากวันที่กับเวลานั้น */
    fun withEditedTimeText(model: StampModel, text: String, language: AppLanguage): StampModel {
        val edited = model.copy(timeText = text)
        val time = parseEditedTime(text) ?: return edited
        val date = parseEditedDate(edited.dateText, edited.datePattern, edited.yearEra) ?: return edited
        return applyEditedDateTime(edited, date, time, language)
    }

    private fun applyEditedDateTime(
        model: StampModel,
        date: java.time.LocalDate,
        time: Triple<Int, Int, Int>?,
        language: AppLanguage
    ): StampModel {
        val zone = runCatching { ZoneId.of(model.timezoneId) }.getOrElse { ZoneId.systemDefault() }
        val base = model.timestampMillis?.let { zoned(it, model.timezoneId) } ?: ZonedDateTime.now(zone)
        val hour = time?.first ?: base.hour
        val minute = time?.second ?: base.minute
        val second = time?.third ?: base.second
        val millis = runCatching {
            java.time.LocalDateTime.of(date.year, date.monthValue, date.dayOfMonth, hour, minute, second)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        }.getOrNull() ?: return model
        return model.copy(
            timestampMillis = millis,
            weekdayText = formatWeekday(millis, model.timezoneId, language)
        )
    }

    private fun parseEditedDate(
        text: String,
        pattern: DatePattern,
        era: YearEra
    ): java.time.LocalDate? = runCatching {
        val value = text.trim()
        val iso = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})$""").matchEntire(value)
        val dmy = Regex("""^(\d{1,2})[./-](\d{1,2})[./-](\d{4})$""").matchEntire(value)
        when {
            iso != null -> {
                val year = iso.groupValues[1].toInt()
                val month = iso.groupValues[2].toInt()
                val day = iso.groupValues[3].toInt()
                makeDate(year, month, day, era)
            }
            dmy != null -> {
                val a = dmy.groupValues[1].toInt()
                val b = dmy.groupValues[2].toInt()
                val year = dmy.groupValues[3].toInt()
                if (pattern == DatePattern.MDY_SLASH) {
                    makeDate(year, a, b, era)
                } else {
                    makeDate(year, b, a, era)
                }
            }
            else -> null
        }
    }.getOrNull()

    private fun makeDate(
        rawYear: Int,
        month: Int,
        day: Int,
        era: YearEra
    ): java.time.LocalDate? {
        val yearCe = if (era == YearEra.BE && rawYear > 2400) {
            rawYear - 543
        } else if (era == YearEra.CE && rawYear > 2400) {
            rawYear - 543
        } else {
            rawYear
        }
        if (month !in 1..12 || day !in 1..31 || yearCe !in 1900..2200) return null
        return runCatching { java.time.LocalDate.of(yearCe, month, day) }.getOrNull()
    }

    private fun parseEditedTime(text: String): Triple<Int, Int, Int>? {
        val match = Regex("""^(\d{1,2}):(\d{2})(?::(\d{2}))?\s*([AaPp][Mm])?$""").matchEntire(text.trim())
            ?: return null
        var hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        val second = match.groupValues[3].takeIf { it.isNotEmpty() }?.toInt() ?: 0
        val ampm = match.groupValues[4].uppercase(Locale.US)
        if (ampm == "AM" && hour == 12) hour = 0
        if (ampm == "PM" && hour in 1..11) hour += 12
        if (hour !in 0..23 || minute !in 0..59 || second !in 0..59) return null
        return Triple(hour, minute, second)
    }

    fun applyAddress(model: StampModel, address: StampAddress): StampModel {
        val placeLine = listOf(address.province, address.country)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        return model.copy(
            title = address.placeName.ifBlank { address.province.ifBlank { address.country } },
            place = placeLine,
            addressCountry = address.country,
            addressProvince = address.province,
            addressDistrict = address.district,
            addressSubdistrict = address.subdistrict,
            addressStreet = address.street,
            addressPostal = address.postalCode,
            addressPlaceName = address.placeName
        )
    }

    fun addressLines(model: StampModel): List<String> {
        val first = listOf(model.addressPlaceName, model.addressStreet)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val second = listOf(
            model.addressSubdistrict,
            model.addressDistrict,
            model.addressProvince,
            model.addressPostal
        ).filter { it.isNotBlank() }.joinToString(" ")
        val third = model.addressCountry
        return listOf(first, second, third).filter { it.isNotBlank() }
    }

    fun buildModelFromMetadata(
        metadata: OriginalMetadata,
        settings: AppSettings,
        language: AppLanguage,
        template: StampModel,
        photoNumber: String
    ): StampModel {
        val base = StampModel().withTemplateVisuals(template).copy(
            mapLayer = settings.mapLayer ?: template.mapLayer,
            mapStyle = settings.mapStyle ?: template.mapStyle,
            showLogo = settings.showLogo && template.showLogo,
            showPhotoNumber = settings.showPhotoNumber && template.showPhotoNumber,
            photoNumber = photoNumber
        )
        val timed = withTimestamp(
            model = base,
            millis = metadata.capturedAtMillis,
            language = language,
            datePattern = settings.datePattern,
            timePattern = settings.timePattern,
            yearEra = settings.yearEra,
            timezoneId = metadata.timezoneId
        )
        val addressed = applyAddress(timed, metadata.address)
        return addressed.copy(
            latText = metadata.latitude?.let(::formatLatField) ?: "",
            lngText = metadata.longitude?.let(::formatLngField) ?: "",
            lat = metadata.latitude ?: 0.0,
            lng = metadata.longitude ?: 0.0,
            accuracyMeters = metadata.accuracyMeters,
            altitudeMeters = metadata.altitudeMeters,
            headingDegrees = metadata.headingDegrees
        )
    }

    fun formatAccuracy(accuracyMeters: Float?, units: UnitSystem, language: AppLanguage): String {
        if (accuracyMeters == null || accuracyMeters <= 0f) return ""
        return if (units == UnitSystem.METRIC) {
            val value = accuracyMeters.roundToInt()
            if (language == AppLanguage.TH) "±$value ม." else "±$value m"
        } else {
            val feet = (accuracyMeters * 3.28084f).roundToInt()
            if (language == AppLanguage.TH) "±$feet ฟุต" else "±$feet ft"
        }
    }

    fun formatAltitude(altitudeMeters: Double?, units: UnitSystem, language: AppLanguage): String {
        if (altitudeMeters == null) return ""
        return if (units == UnitSystem.METRIC) {
            val value = altitudeMeters.roundToInt()
            if (language == AppLanguage.TH) "$value ม." else "$value m"
        } else {
            val feet = (altitudeMeters * 3.28084).roundToInt()
            if (language == AppLanguage.TH) "$feet ฟุต" else "$feet ft"
        }
    }

    fun newPhotoNumber(createdAtMillis: Long, timezoneId: String, suffix: String): String {
        val time = zoned(createdAtMillis, timezoneId)
        val stamp = String.format(
            Locale.US,
            "%04d%02d%02d-%02d%02d%02d",
            time.year, time.monthValue, time.dayOfMonth, time.hour, time.minute, time.second
        )
        val tail = suffix.filter { it.isLetterOrDigit() }.takeLast(4).uppercase(Locale.US).padStart(4, '0')
        return "SP-$stamp-$tail"
    }
}
