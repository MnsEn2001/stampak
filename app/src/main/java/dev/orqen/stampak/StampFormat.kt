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
            mapLayer = settings.mapLayer,
            mapStyle = settings.mapStyle,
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
