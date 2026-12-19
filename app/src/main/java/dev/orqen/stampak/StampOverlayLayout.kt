package dev.orqen.stampak

import kotlin.math.max
import kotlin.math.min

/** องค์ประกอบบนภาพที่แตะเพื่อแก้ไขได้โดยตรง */
enum class StampElement(val labelTh: String, val labelEn: String) {
    TIME("เวลา", "Time"),
    DATE("วันที่", "Date"),
    WEEKDAY("วันในสัปดาห์", "Weekday"),
    MAP("แผนที่", "Map"),
    TITLE("ชื่อสถานที่", "Title"),
    PLACE("จังหวัด / ประเทศ", "Province / Country"),
    CAPTION("คำบรรยาย", "Caption"),
    COMPANY("ชื่อบริษัท", "Company"),
    EMPLOYEE("ชื่อพนักงาน", "Employee"),
    JOB_DETAIL("รายละเอียดงาน", "Job detail"),
    NOTE("หมายเหตุ", "Note"),
    ADDRESS("ที่อยู่", "Address"),
    COORDINATES("พิกัด", "Coordinates"),
    ALTITUDE("ระดับความสูง", "Altitude"),
    ACCURACY("ความแม่นยำ", "Accuracy"),
    BRAND("โลโก้ STAMPAK", "STAMPAK logo"),
    PHOTO_NUMBER("เลขภาพ", "Photo number")
}

fun StampElement.label(language: AppLanguage): String =
    if (language == AppLanguage.TH) labelTh else labelEn

/** กรอบสี่เหลี่ยมในหน่วยพิกเซลของภาพเรนเดอร์ */
data class StampBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val area: Float get() = width * height

    fun contains(x: Float, y: Float, tolerance: Float = 0f): Boolean =
        x >= left - tolerance && x <= right + tolerance &&
            y >= top - tolerance && y <= bottom + tolerance

    fun normalized(width: Float, height: Float): StampBox {
        val safeW = width.coerceAtLeast(1f)
        val safeH = height.coerceAtLeast(1f)
        return StampBox(
            left = (left / safeW).coerceIn(0f, 1f),
            top = (top / safeH).coerceIn(0f, 1f),
            right = (right / safeW).coerceIn(0f, 1f),
            bottom = (bottom / safeH).coerceIn(0f, 1f)
        )
    }
}

data class StampHit(val element: StampElement, val box: StampBox)

/**
 * เลย์เอาต์กลางของภาพแสตมป์: ตัววาดภาพใช้กำหนดตำแหน่งจริง
 * ส่วนหน้าจอแก้ไขใช้กรอบเดียวกันนี้ตรวจว่าผู้ใช้แตะส่วนไหนบนภาพ
 */
data class StampLayout(
    val width: Float,
    val height: Float,
    val unit: Float,
    val pad: Float,
    val mapBox: StampBox?,
    val dockBox: StampBox,
    val fitScale: Float,
    val hasHeader: Boolean,
    val headerAdvance: Float,
    val headerBaselineY: Float,
    val contentLeft: Float,
    val maxTextWidth: Float,
    val brandBox: StampBox?,
    val photoNumberBox: StampBox?,
    val hits: List<StampHit>
) {
    fun hitAt(x: Float, y: Float, tolerance: Float = 0f): StampHit? {
        val exact = hits.filter { it.box.contains(x, y) }.minByOrNull { it.box.area }
        if (exact != null) return exact
        if (tolerance <= 0f) return null
        return hits.filter { it.box.contains(x, y, tolerance) }.minByOrNull { it.box.area }
    }
}

/**
 * ขนาดแบบกะทัดรัดกว่าชุดเดิม ประมาณ 20–30% เพื่อให้ภาพแผนที่ วันที่ เวลา
 * และข้อความมีพื้นที่ให้ภาพถ่ายมากขึ้น
 */
object StampMetrics {
    const val MAP_MIN = 0.12f
    const val MAP_MAX = 0.46f
    const val MAP_DEFAULT = 0.26f
    const val FONT_SCALE_MIN = 0.55f
    const val FONT_SCALE_MAX = 1.6f
    const val FONT_SCALE_DEFAULT = 0.9f

    const val PAD = 26f
    const val TOP_ROW_OFFSET = 52f
    const val TOP_MAP_OFFSET = 54f
    const val DOCK_TOP_FRACTION = 0.58f
    const val PANEL_RADIUS = 16f

    const val HEADER_ADVANCE = 82f
    const val HEADER_NO_TIME_ADVANCE = 22f
    const val HEADER_BASELINE = 50f
    const val HEADER_GAP = 16f
    const val TIME_SIZE = 56f
    const val DATE_SIZE = 22f
    const val WEEKDAY_SIZE = 17f
    const val TITLE_SIZE = 22f
    const val BODY_SIZE = 19f
    const val TITLE_ADVANCE = 28f
    const val BODY_ADVANCE = 24f
    const val LINE_SIDE_PADDING = 18f
    const val MIN_BOX_WIDTH = 240f

    const val BRAND_SIZE = 21f
    const val BRAND_BASELINE = 24f
    const val BRAND_WIDTH = 164f
    const val BRAND_HEIGHT = 30f
    const val BRAND_GAP = 7f
    const val PHOTO_NUMBER_SIZE = 17f
    const val PHOTO_NUMBER_EDGE = 20f
    const val PHOTO_NUMBER_TOP_OFFSET = 110f
    const val PHOTO_NUMBER_LENGTH = 176f

    fun mapSide(width: Float, mapSize: Float): Float =
        width * mapSize.coerceIn(MAP_MIN, MAP_MAX)
}

object StampLayoutCalculator {
    fun compute(
        model: StampModel,
        width: Float,
        height: Float,
        language: AppLanguage = AppLanguage.TH
    ): StampLayout {
        val w = width.coerceAtLeast(1f)
        val h = height.coerceAtLeast(1f)
        val unit = min(w, h) / 1000f
        val pad = StampMetrics.PAD * unit
        val mapSize = StampMetrics.mapSide(w, model.mapSize)

        val mapBox = if (model.mapVisible) {
            val left = when (model.mapCorner) {
                MapCorner.BOTTOM_RIGHT, MapCorner.TOP_RIGHT -> w - pad - mapSize
                else -> pad
            }
            val top = when (model.mapCorner) {
                MapCorner.TOP_RIGHT, MapCorner.TOP_LEFT -> pad + StampMetrics.TOP_MAP_OFFSET * unit
                else -> h - pad - mapSize
            }
            StampBox(left, top, left + mapSize, top + mapSize)
        } else {
            null
        }

        val dockLeft = pad
        val dockTop = if (model.infoDock == InfoDock.TOP_LEFT) {
            pad + StampMetrics.TOP_ROW_OFFSET * unit
        } else {
            h * StampMetrics.DOCK_TOP_FRACTION
        }
        val mapOnRight = model.mapVisible &&
            model.mapCorner in listOf(MapCorner.BOTTOM_RIGHT, MapCorner.TOP_RIGHT)
        val dockRight = max(
            dockLeft + StampMetrics.MIN_BOX_WIDTH * unit,
            w - pad - if (mapOnRight) mapSize + pad * 0.55f else 0f
        )
        val dockBox = StampBox(dockLeft, dockTop, dockRight, h - pad)

        val hasHeader = model.showTime && model.timeText.isNotBlank()
        val titleCount = if (model.showTitle && model.title.isNotBlank()) 1 else 0
        val visibleLineCount = listOf(
            model.showTitle && model.title.isNotBlank(),
            model.showPlace && model.place.isNotBlank(),
            model.showCaption && model.caption.isNotBlank(),
            model.showCompany && model.company.isNotBlank(),
            model.showEmployee && model.employee.isNotBlank(),
            model.showJobDetail && model.jobDetail.isNotBlank(),
            model.showNote && model.note.isNotBlank(),
            model.showCoordinates && model.hasCoordinates,
            model.showAltitude && model.altitudeMeters != null,
            model.showAccuracy && model.accuracyMeters != null
        ).count { it } +
            (if (model.showAddress) StampFormat.addressLines(model).size else 0)

        val lineSpaceAtOne = titleCount * StampMetrics.TITLE_ADVANCE * unit +
            (visibleLineCount - titleCount).coerceAtLeast(0) * StampMetrics.BODY_ADVANCE * unit
        val headerAdvance = if (hasHeader) StampMetrics.HEADER_ADVANCE else StampMetrics.HEADER_NO_TIME_ADVANCE
        val contentSpace = ((headerAdvance + StampMetrics.HEADER_GAP) * unit + lineSpaceAtOne).coerceAtLeast(1f)
        val requestedScale = model.fontScale.coerceIn(
            StampMetrics.FONT_SCALE_MIN,
            StampMetrics.FONT_SCALE_MAX
        )
        val fitScale = minOf(requestedScale, dockBox.height / contentSpace).coerceAtLeast(0.24f)
        val headerBaselineY = dockTop + if (hasHeader) StampMetrics.HEADER_BASELINE * unit * fitScale else 0f
        val contentLeft = dockLeft + StampMetrics.LINE_SIDE_PADDING * unit * fitScale
        val maxTextWidth = (dockBox.width - StampMetrics.LINE_SIDE_PADDING * 2f * unit * fitScale)
            .coerceAtLeast(120f * unit * fitScale)

        val hits = ArrayList<StampHit>()
        mapBox?.let { hits.add(StampHit(StampElement.MAP, it)) }

        if (hasHeader) {
            val headerTop = headerBaselineY - StampMetrics.TIME_SIZE * 0.62f * unit * fitScale
            val headerBottom = headerBaselineY + 10f * unit * fitScale
            val hasDate = model.showDate && model.dateText.isNotBlank()
            val hasWeekday = model.weekdayText.isNotBlank()
            val hasRightHeader = hasDate || hasWeekday
            val timeRight = if (hasRightHeader) contentLeft + maxTextWidth * 0.56f else contentLeft + maxTextWidth
            hits.add(
                StampHit(
                    StampElement.TIME,
                    StampBox(contentLeft, headerTop, timeRight, headerBottom)
                )
            )
            if (hasRightHeader) {
                val rightLeft = contentLeft + maxTextWidth * 0.60f
                val right = contentLeft + maxTextWidth
                val midY = headerTop + (headerBottom - headerTop) * 0.54f
                when {
                    hasDate && hasWeekday -> {
                        hits.add(StampHit(StampElement.DATE, StampBox(rightLeft, headerTop, right, midY)))
                        hits.add(StampHit(StampElement.WEEKDAY, StampBox(rightLeft, midY, right, headerBottom)))
                    }
                    hasDate -> hits.add(StampHit(StampElement.DATE, StampBox(rightLeft, headerTop, right, headerBottom)))
                    else -> hits.add(StampHit(StampElement.WEEKDAY, StampBox(rightLeft, headerTop, right, headerBottom)))
                }
            }
        }

        var y = dockTop + headerAdvance * unit * fitScale
        fun addLine(element: StampElement, text: String, bold: Boolean = false) {
            if (text.isBlank() || y > dockBox.bottom - 10f * unit * fitScale) return
            val advance = (if (bold) StampMetrics.TITLE_ADVANCE else StampMetrics.BODY_ADVANCE) * unit * fitScale
            hits.add(
                StampHit(
                    element,
                    StampBox(contentLeft, y, contentLeft + maxTextWidth, min(y + advance, dockBox.bottom))
                )
            )
            y += advance
        }

        if (model.showTitle) addLine(StampElement.TITLE, model.title, bold = true)
        if (model.showPlace) addLine(StampElement.PLACE, model.place)
        if (model.showCaption) addLine(StampElement.CAPTION, model.caption)
        if (model.showCompany) addLine(StampElement.COMPANY, model.company)
        if (model.showEmployee) addLine(StampElement.EMPLOYEE, model.employee)
        if (model.showJobDetail) addLine(StampElement.JOB_DETAIL, model.jobDetail)
        if (model.showNote) addLine(StampElement.NOTE, model.note)
        if (model.showAddress) {
            StampFormat.addressLines(model).forEach { addLine(StampElement.ADDRESS, it) }
        }
        if (model.showCoordinates && model.hasCoordinates) {
            addLine(StampElement.COORDINATES, "${model.latText}, ${model.lngText}")
        }
        if (model.showAltitude && model.altitudeMeters != null) {
            addLine(StampElement.ALTITUDE, "Alt ${model.altitudeMeters}")
        }
        if (model.showAccuracy && model.accuracyMeters != null) {
            addLine(StampElement.ACCURACY, "±${model.accuracyMeters}")
        }

        val brandBox = if (model.showLogo) {
            StampBox(
                left = w - pad - StampMetrics.BRAND_WIDTH * unit,
                top = pad,
                right = w - pad,
                bottom = pad + StampMetrics.BRAND_HEIGHT * unit
            ).also { hits.add(StampHit(StampElement.BRAND, it)) }
        } else {
            null
        }
        val photoNumberBox = if (model.showPhotoNumber && model.photoNumber.isNotBlank()) {
            val anchorX = w - StampMetrics.PHOTO_NUMBER_EDGE * unit
            val anchorY = h - pad - StampMetrics.PHOTO_NUMBER_TOP_OFFSET * unit
            StampBox(
                left = anchorX - 26f * unit,
                top = anchorY - 8f * unit,
                right = w,
                bottom = min(h, anchorY + StampMetrics.PHOTO_NUMBER_LENGTH * unit)
            ).also { hits.add(StampHit(StampElement.PHOTO_NUMBER, it)) }
        } else {
            null
        }

        return StampLayout(
            width = w,
            height = h,
            unit = unit,
            pad = pad,
            mapBox = mapBox,
            dockBox = dockBox,
            fitScale = fitScale,
            hasHeader = hasHeader,
            headerAdvance = headerAdvance * unit * fitScale,
            headerBaselineY = headerBaselineY,
            contentLeft = contentLeft,
            maxTextWidth = maxTextWidth,
            brandBox = brandBox,
            photoNumberBox = photoNumberBox,
            hits = hits
        )
    }
}
