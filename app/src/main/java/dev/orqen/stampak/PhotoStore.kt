package dev.orqen.stampak

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

/**
 * คลังภาพถาวรของ Stampak
 *
 * - ภาพต้นฉบับเก็บเป็นไฟล์แยกใน filesDir/originals และไม่ถูกเขียนทับ
 * - ระเบียนภาพเก็บใน SQLite โดยแยก originalMetadata กับ editable ออกจากกัน
 * - คอลัมน์ payload เก็บ JSON ทั้งก้อนเพื่อรองรับการเพิ่มฟิลด์ในอนาคตโดยไม่ต้องลบข้อมูลเดิม
 */
class PhotoStore(context: Context) : SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_PHOTOS (
                photo_id TEXT PRIMARY KEY NOT NULL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                is_edited INTEGER NOT NULL DEFAULT 0,
                source TEXT NOT NULL DEFAULT 'CAMERA',
                payload TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_photos_created ON $TABLE_PHOTOS(created_at DESC)")
        db.execSQL("CREATE INDEX idx_photos_updated ON $TABLE_PHOTOS(updated_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // อัปเกรดแบบรักษาข้อมูล: เพิ่มเฉพาะคอลัมน์ที่ขาด ไม่ลบตารางเดิม
        if (oldVersion < 2) {
            ensureColumn(db, TABLE_PHOTOS, "source", "TEXT NOT NULL DEFAULT 'CAMERA'")
        }
    }

    private fun ensureColumn(db: SQLiteDatabase, table: String, column: String, definition: String) {
        db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            var exists = false
            while (cursor.moveToNext()) {
                if (nameIndex >= 0 && cursor.getString(nameIndex) == column) {
                    exists = true
                    break
                }
            }
            if (!exists) {
                db.execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
            }
        }
    }

    fun listPhotos(): List<PhotoRecord> {
        val result = ArrayList<PhotoRecord>()
        readableDatabase.query(
            TABLE_PHOTOS,
            arrayOf("payload"),
            null,
            null,
            null,
            null,
            "created_at DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                runCatching { photoFromJson(JSONObject(cursor.getString(0))) }
                    .getOrNull()
                    ?.let(result::add)
            }
        }
        return result
    }

    fun getPhoto(photoId: String): PhotoRecord? {
        readableDatabase.query(
            TABLE_PHOTOS,
            arrayOf("payload"),
            "photo_id = ?",
            arrayOf(photoId),
            null,
            null,
            null,
            "1"
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return runCatching { photoFromJson(JSONObject(cursor.getString(0))) }.getOrNull()
        }
    }

    fun savePhoto(record: PhotoRecord) {
        val values = ContentValues().apply {
            put("photo_id", record.photoId)
            put("created_at", record.createdAtMillis)
            put("updated_at", record.updatedAtMillis)
            put("is_edited", if (record.isEdited) 1 else 0)
            put("source", record.originalMetadata.source.name)
            put("payload", photoToJson(record).toString())
        }
        writableDatabase.insertWithOnConflict(TABLE_PHOTOS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deletePhoto(photoId: String): Boolean =
        writableDatabase.delete(TABLE_PHOTOS, "photo_id = ?", arrayOf(photoId)) > 0

    companion object {
        private const val DB_NAME = "stampak_photos.db"
        private const val DB_VERSION = 2
        private const val TABLE_PHOTOS = "photos"

        fun photoToJson(record: PhotoRecord): JSONObject = JSONObject()
            .put("photoId", record.photoId)
            .put("originalImagePath", record.originalImagePath)
            .put("exportedImagePath", record.exportedImagePath ?: JSONObject.NULL)
            .put("originalMetadata", originalMetadataToJson(record.originalMetadata))
            .put("originalEditable", stampModelToJson(record.originalEditable))
            .put("editable", stampModelToJson(record.editable))
            .put("createdAtMillis", record.createdAtMillis)
            .put("updatedAtMillis", record.updatedAtMillis)
            .put("watermarkTemplateId", record.watermarkTemplateId)
            .put("watermarkSettingsJson", record.watermarkSettingsJson)
            .put("mapSnapshot", mapSnapshotToJson(record.mapSnapshot))
            .put("editHistory", JSONArray().apply {
                record.editHistory.forEach { event ->
                    put(
                        JSONObject()
                            .put("timestampMillis", event.timestampMillis)
                            .put("action", event.action)
                            .put("summary", event.summary)
                    )
                }
            })
            .put("isEdited", record.isEdited)
            .put("imageWidth", record.imageWidth)
            .put("imageHeight", record.imageHeight)

        fun photoFromJson(json: JSONObject): PhotoRecord {
            val original = json.optJSONObject("originalMetadata")?.let(::originalMetadataFromJson)
                ?: OriginalMetadata(
                    capturedAtMillis = json.optLong("createdAtMillis", System.currentTimeMillis()),
                    timezoneId = java.util.TimeZone.getDefault().id
                )
            val editable = json.optJSONObject("editable")?.let(::stampModelFromJson) ?: StampModel()
            val originalEditable = json.optJSONObject("originalEditable")
                ?.let(::stampModelFromJson) ?: editable
            val historyJson = json.optJSONArray("editHistory")
            val history = ArrayList<EditEvent>()
            if (historyJson != null) {
                for (i in 0 until historyJson.length()) {
                    val item = historyJson.optJSONObject(i) ?: continue
                    history += EditEvent(
                        timestampMillis = item.optLong("timestampMillis"),
                        action = item.optString("action"),
                        summary = item.optString("summary")
                    )
                }
            }
            return PhotoRecord(
                photoId = json.optString("photoId"),
                originalImagePath = json.optString("originalImagePath"),
                exportedImagePath = json.optNullableString("exportedImagePath"),
                originalMetadata = original,
                originalEditable = originalEditable,
                editable = editable,
                createdAtMillis = json.optLong("createdAtMillis", original.capturedAtMillis),
                updatedAtMillis = json.optLong("updatedAtMillis", original.capturedAtMillis),
                watermarkTemplateId = json.optString("watermarkTemplateId", "classic_gps"),
                watermarkSettingsJson = json.optString("watermarkSettingsJson", "{}"),
                mapSnapshot = json.optJSONObject("mapSnapshot")?.let(::mapSnapshotFromJson)
                    ?: MapSnapshot(),
                editHistory = history,
                isEdited = json.optBoolean("isEdited", false),
                imageWidth = json.optInt("imageWidth", 0),
                imageHeight = json.optInt("imageHeight", 0)
            )
        }

        fun stampModelToJson(model: StampModel): JSONObject = JSONObject().apply {
            put("title", model.title)
            put("place", model.place)
            put("caption", model.caption)
            put("company", model.company)
            put("employee", model.employee)
            put("jobDetail", model.jobDetail)
            put("note", model.note)
            put("logoPath", model.logoPath ?: JSONObject.NULL)

            put("dateText", model.dateText)
            put("timeText", model.timeText)
            put("weekdayText", model.weekdayText)
            put("timestampMillis", model.timestampMillis ?: JSONObject.NULL)
            put("timezoneId", model.timezoneId)
            put("datePattern", model.datePattern.name)
            put("timePattern", model.timePattern.name)
            put("yearEra", model.yearEra.name)

            put("latText", model.latText)
            put("lngText", model.lngText)
            put("lat", model.lat)
            put("lng", model.lng)
            put("accuracyMeters", model.accuracyMeters ?: JSONObject.NULL)
            put("altitudeMeters", model.altitudeMeters ?: JSONObject.NULL)
            put("addressCountry", model.addressCountry)
            put("addressProvince", model.addressProvince)
            put("addressDistrict", model.addressDistrict)
            put("addressSubdistrict", model.addressSubdistrict)
            put("addressStreet", model.addressStreet)
            put("addressPostal", model.addressPostal)
            put("addressPlaceName", model.addressPlaceName)

            put("mapVisible", model.mapVisible)
            put("mapCorner", model.mapCorner.name)
            put("mapSize", model.mapSize.toDouble())
            put("zoom", model.zoom)
            put("mapStyle", model.mapStyle.name)
            put("mapLayer", model.mapLayer.name)
            put("headingDegrees", model.headingDegrees ?: JSONObject.NULL)
            put("showHeadingCone", model.showHeadingCone)
            put("pinColorArgb", model.pinColorArgb)

            put("cardTheme", model.cardTheme.name)
            put("accentArgb", model.accentArgb)
            put("font", model.font.name)
            put("fontScale", model.fontScale.toDouble())
            put("opacity", model.opacity.toDouble())
            put("panelOpacity", model.panelOpacity.toDouble())
            put("textBackgroundArgb", model.textBackgroundArgb)
            put("customTextColor", model.customTextColor ?: JSONObject.NULL)
            put("infoDock", model.infoDock.name)
            put("textOffsetX", model.textOffsetX.toDouble())
            put("textOffsetY", model.textOffsetY.toDouble())

            put("showTitle", model.showTitle)
            put("showPlace", model.showPlace)
            put("showCaption", model.showCaption)
            put("showDate", model.showDate)
            put("showTime", model.showTime)
            put("showAddress", model.showAddress)
            put("showCoordinates", model.showCoordinates)
            put("showLogo", model.showLogo)
            put("showPhotoNumber", model.showPhotoNumber)
            put("showAltitude", model.showAltitude)
            put("showAccuracy", model.showAccuracy)
            put("showCompany", model.showCompany)
            put("showEmployee", model.showEmployee)
            put("showJobDetail", model.showJobDetail)
            put("showNote", model.showNote)
            put("showPanelBackground", model.showPanelBackground)
            put("photoNumber", model.photoNumber)
        }

        fun stampModelFromJson(json: JSONObject): StampModel {
            val defaults = StampModel()
            val latText = json.optString("latText", defaults.latText)
            val lngText = json.optString("lngText", defaults.lngText)
            return StampModel(
                title = json.optString("title", defaults.title),
                place = json.optString("place", defaults.place),
                caption = json.optString("caption", defaults.caption),
                company = json.optString("company", defaults.company),
                employee = json.optString("employee", defaults.employee),
                jobDetail = json.optString("jobDetail", defaults.jobDetail),
                note = json.optString("note", defaults.note),
                logoPath = json.optNullableString("logoPath"),
                dateText = json.optString("dateText", defaults.dateText),
                timeText = json.optString("timeText", defaults.timeText),
                weekdayText = json.optString("weekdayText", defaults.weekdayText),
                timestampMillis = json.optNullableLong("timestampMillis"),
                timezoneId = json.optString("timezoneId", defaults.timezoneId),
                datePattern = enumOrNull(
                    json.optString("datePattern", defaults.datePattern.name),
                    DatePattern.values(),
                    defaults.datePattern
                ),
                timePattern = enumOrNull(
                    json.optString("timePattern", defaults.timePattern.name),
                    TimePattern.values(),
                    defaults.timePattern
                ),
                yearEra = enumOrNull(
                    json.optString("yearEra", defaults.yearEra.name),
                    YearEra.values(),
                    defaults.yearEra
                ),
                latText = latText,
                lngText = lngText,
                lat = parseLatitude(latText) ?: defaults.lat,
                lng = parseLongitude(lngText) ?: defaults.lng,
                accuracyMeters = json.optNullableDouble("accuracyMeters")?.toFloat(),
                altitudeMeters = json.optNullableDouble("altitudeMeters"),
                addressCountry = json.optString("addressCountry", defaults.addressCountry),
                addressProvince = json.optString("addressProvince", defaults.addressProvince),
                addressDistrict = json.optString("addressDistrict", defaults.addressDistrict),
                addressSubdistrict = json.optString("addressSubdistrict", defaults.addressSubdistrict),
                addressStreet = json.optString("addressStreet", defaults.addressStreet),
                addressPostal = json.optString("addressPostal", defaults.addressPostal),
                addressPlaceName = json.optString("addressPlaceName", defaults.addressPlaceName),
                mapVisible = json.optBoolean("mapVisible", defaults.mapVisible),
                mapCorner = enumOrNull(
                    json.optString("mapCorner", defaults.mapCorner.name),
                    MapCorner.values(),
                    defaults.mapCorner
                ),
                mapSize = json.optDouble("mapSize", defaults.mapSize.toDouble()).toFloat().coerceIn(
                    StampMetrics.MAP_MIN,
                    StampMetrics.MAP_MAX
                ),
                zoom = json.optInt("zoom", defaults.zoom).coerceIn(MapCoordinates.MIN_ZOOM, MapCoordinates.MAX_ZOOM),
                mapStyle = enumOrNull(
                    json.optString("mapStyle", defaults.mapStyle.name),
                    MapStyle.values(),
                    defaults.mapStyle
                ),
                mapLayer = enumOrNull(
                    json.optString("mapLayer", defaults.mapLayer.name),
                    MapLayer.values(),
                    defaults.mapLayer
                ),
                headingDegrees = json.optNullableDouble("headingDegrees")?.toFloat(),
                showHeadingCone = json.optBoolean("showHeadingCone", defaults.showHeadingCone),
                pinColorArgb = json.optLong("pinColorArgb", defaults.pinColorArgb),
                cardTheme = enumOrNull(
                    json.optString("cardTheme", defaults.cardTheme.name),
                    CardTheme.values(),
                    defaults.cardTheme
                ),
                accentArgb = json.optLong("accentArgb", defaults.accentArgb),
                font = enumOrNull(
                    json.optString("font", defaults.font.name),
                    StampFont.values(),
                    defaults.font
                ),
                fontScale = json.optDouble("fontScale", defaults.fontScale.toDouble()).toFloat().coerceIn(
                    StampMetrics.FONT_SCALE_MIN,
                    StampMetrics.FONT_SCALE_MAX
                ),
                opacity = json.optDouble("opacity", defaults.opacity.toDouble()).toFloat().coerceIn(0.2f, 1f),
                panelOpacity = json.optDouble("panelOpacity", defaults.panelOpacity.toDouble()).toFloat().coerceIn(0f, 1f),
                textBackgroundArgb = json.optLong("textBackgroundArgb", defaults.textBackgroundArgb),
                customTextColor = json.optNullableLong("customTextColor"),
                infoDock = enumOrNull(
                    json.optString("infoDock", defaults.infoDock.name),
                    InfoDock.values(),
                    defaults.infoDock
                ),
                textOffsetX = json.optDouble("textOffsetX", defaults.textOffsetX.toDouble()).toFloat().coerceIn(-0.5f, 0.5f),
                textOffsetY = json.optDouble("textOffsetY", defaults.textOffsetY.toDouble()).toFloat().coerceIn(-0.5f, 0.5f),
                showTitle = json.optBoolean("showTitle", defaults.showTitle),
                showPlace = json.optBoolean("showPlace", defaults.showPlace),
                showCaption = json.optBoolean("showCaption", defaults.showCaption),
                showDate = json.optBoolean("showDate", defaults.showDate),
                showTime = json.optBoolean("showTime", defaults.showTime),
                showAddress = json.optBoolean("showAddress", defaults.showAddress),
                showCoordinates = json.optBoolean("showCoordinates", defaults.showCoordinates),
                showLogo = json.optBoolean("showLogo", defaults.showLogo),
                showPhotoNumber = json.optBoolean("showPhotoNumber", defaults.showPhotoNumber),
                showAltitude = json.optBoolean("showAltitude", defaults.showAltitude),
                showAccuracy = json.optBoolean("showAccuracy", defaults.showAccuracy),
                showCompany = json.optBoolean("showCompany", defaults.showCompany),
                showEmployee = json.optBoolean("showEmployee", defaults.showEmployee),
                showJobDetail = json.optBoolean("showJobDetail", defaults.showJobDetail),
                showNote = json.optBoolean("showNote", defaults.showNote),
                showPanelBackground = json.optBoolean("showPanelBackground", defaults.showPanelBackground),
                photoNumber = json.optString("photoNumber", defaults.photoNumber)
            )
        }

        private fun originalMetadataToJson(metadata: OriginalMetadata): JSONObject = JSONObject()
            .put("capturedAtMillis", metadata.capturedAtMillis)
            .put("timezoneId", metadata.timezoneId)
            .put("latitude", metadata.latitude ?: JSONObject.NULL)
            .put("longitude", metadata.longitude ?: JSONObject.NULL)
            .put("accuracyMeters", metadata.accuracyMeters ?: JSONObject.NULL)
            .put("altitudeMeters", metadata.altitudeMeters ?: JSONObject.NULL)
            .put("headingDegrees", metadata.headingDegrees ?: JSONObject.NULL)
            .put("address", addressToJson(metadata.address))
            .put("source", metadata.source.name)

        private fun originalMetadataFromJson(json: JSONObject): OriginalMetadata {
            val captured = json.optLong("capturedAtMillis", System.currentTimeMillis())
            return OriginalMetadata(
                capturedAtMillis = captured,
                timezoneId = json.optString("timezoneId", java.util.TimeZone.getDefault().id),
                latitude = json.optNullableDouble("latitude"),
                longitude = json.optNullableDouble("longitude"),
                accuracyMeters = json.optNullableDouble("accuracyMeters")?.toFloat(),
                altitudeMeters = json.optNullableDouble("altitudeMeters"),
                headingDegrees = json.optNullableDouble("headingDegrees")?.toFloat(),
                address = json.optJSONObject("address")?.let(::addressFromJson) ?: StampAddress(),
                source = enumOrNull(json.optString("source"), PhotoSource.values(), PhotoSource.CAMERA)
            )
        }

        private fun addressToJson(address: StampAddress): JSONObject = JSONObject()
            .put("country", address.country)
            .put("province", address.province)
            .put("district", address.district)
            .put("subdistrict", address.subdistrict)
            .put("street", address.street)
            .put("postalCode", address.postalCode)
            .put("placeName", address.placeName)

        private fun addressFromJson(json: JSONObject): StampAddress = StampAddress(
            country = json.optString("country"),
            province = json.optString("province"),
            district = json.optString("district"),
            subdistrict = json.optString("subdistrict"),
            street = json.optString("street"),
            postalCode = json.optString("postalCode"),
            placeName = json.optString("placeName")
        )

        private fun mapSnapshotToJson(snapshot: MapSnapshot): JSONObject = JSONObject()
            .put("path", snapshot.path ?: JSONObject.NULL)
            .put("provider", snapshot.provider)
            .put("style", snapshot.style.name)
            .put("zoom", snapshot.zoom)

        private fun mapSnapshotFromJson(json: JSONObject): MapSnapshot = MapSnapshot(
            path = json.optNullableString("path"),
            provider = json.optString("provider", "OpenStreetMap"),
            style = enumOrNull(json.optString("style"), MapStyle.values(), MapStyle.STANDARD),
            zoom = json.optInt("zoom", 15)
        )

        private fun JSONObject.optNullableString(key: String): String? =
            if (isNull(key)) null else optString(key)

        private fun JSONObject.optNullableDouble(key: String): Double? =
            if (isNull(key) || !has(key)) null else optDouble(key)

        private fun JSONObject.optNullableLong(key: String): Long? =
            if (isNull(key) || !has(key)) null else optLong(key)

        private fun <T : Enum<T>> enumOrNull(name: String, values: Array<T>, fallback: T): T =
            values.firstOrNull { it.name == name } ?: fallback
    }
}
