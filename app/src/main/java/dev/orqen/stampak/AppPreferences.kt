package dev.orqen.stampak

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** บันทึกการตั้งค่าและเทมเพลตผู้ใช้แบบถาวร */
object AppPreferences {
    private const val PREFS = "stampak_prefs"
    private const val KEY_SETTINGS = "settings"
    private const val KEY_TEMPLATES = "custom_templates"

    fun loadSettings(context: Context): AppSettings {
        val raw = prefs(context).getString(KEY_SETTINGS, null) ?: return AppSettings()
        return runCatching { settingsFromJson(JSONObject(raw)) }.getOrDefault(AppSettings())
    }

    fun saveSettings(context: Context, settings: AppSettings) {
        prefs(context).edit()
            .putString(KEY_SETTINGS, settingsToJson(settings).toString())
            .apply()
    }

    fun loadTemplates(context: Context): List<StampTemplate> =
        TemplateCatalog.builtIns + loadCustomTemplates(context)

    fun loadCustomTemplates(context: Context): List<StampTemplate> {
        val raw = prefs(context).getString(KEY_TEMPLATES, null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val result = ArrayList<StampTemplate>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            runCatching {
                StampTemplate(
                    id = item.optString("id"),
                    nameTh = item.optString("nameTh", "เทมเพลตของฉัน"),
                    nameEn = item.optString("nameEn", "My template"),
                    builtIn = false,
                    visuals = item.optJSONObject("visuals")
                        ?.let(PhotoStore::stampModelFromJson)
                        ?: StampModel()
                )
            }.getOrNull()?.takeIf { it.id.isNotBlank() }?.let(result::add)
        }
        return result
    }

    fun saveCustomTemplate(context: Context, template: StampTemplate): StampTemplate {
        val id = template.id.ifBlank {
            TemplateCatalog.customIdPrefix + System.currentTimeMillis().toString(36)
        }
        val sanitized = template.copy(
            id = id,
            builtIn = false,
            visuals = sanitizeVisualsForTemplate(template.visuals)
        )
        val existing = loadCustomTemplates(context).filterNot { it.id == sanitized.id }.toMutableList()
        existing.add(sanitized)
        writeCustomTemplates(context, existing)
        return sanitized
    }

    fun deleteCustomTemplate(context: Context, id: String): Boolean {
        val existing = loadCustomTemplates(context)
        val remaining = existing.filterNot { it.id == id }
        if (remaining.size == existing.size) return false
        writeCustomTemplates(context, remaining)
        return true
    }

    fun templateById(context: Context, id: String): StampTemplate =
        loadTemplates(context).firstOrNull { it.id == id }
            ?: TemplateCatalog.builtIns.first()

    fun defaultTemplate(context: Context, settings: AppSettings): StampTemplate =
        templateById(context, settings.defaultTemplateId)

    private fun writeCustomTemplates(context: Context, templates: List<StampTemplate>) {
        val array = JSONArray()
        templates.forEach { template ->
            array.put(
                JSONObject()
                    .put("id", template.id)
                    .put("nameTh", template.nameTh)
                    .put("nameEn", template.nameEn)
                    .put("visuals", PhotoStore.stampModelToJson(template.visuals))
            )
        }
        prefs(context).edit().putString(KEY_TEMPLATES, array.toString()).apply()
    }

    /** เทมเพลตไม่ควรพาข้อมูลวันที่ เวลา พิกัด ที่อยู่ หรือเลขภาพไปด้วย */
    private fun sanitizeVisualsForTemplate(model: StampModel): StampModel = model.copy(
        title = "",
        place = "",
        caption = "",
        dateText = "",
        timeText = "",
        weekdayText = "",
        timestampMillis = null,
        latText = "",
        lngText = "",
        lat = 0.0,
        lng = 0.0,
        addressCountry = "",
        addressProvince = "",
        addressDistrict = "",
        addressSubdistrict = "",
        addressStreet = "",
        addressPostal = "",
        addressPlaceName = "",
        headingDegrees = null,
        photoNumber = ""
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun settingsToJson(settings: AppSettings): JSONObject = JSONObject()
        .put("schema", 3)
        .put("language", settings.language.name)
        .put("darkTheme", settings.darkTheme)
        .put("datePattern", settings.datePattern.name)
        .put("timePattern", settings.timePattern.name)
        .put("yearEra", settings.yearEra.name)
        .put("cameraQuality", settings.cameraQuality.name)
        .put("exportQuality", settings.exportQuality)
        .put("defaultTemplateId", settings.defaultTemplateId)
        .put("mapLayer", settings.mapLayer?.name ?: "")
        .put("mapStyle", settings.mapStyle?.name ?: "")
        .put("units", settings.units.name)
        .put("saveOriginal", settings.saveOriginal)
        .put("exportFormat", settings.exportFormat.name)
        .put("exportResolution", settings.exportResolution.name)
        .put("showGps", settings.showGps)
        .put("showPlaceName", settings.showPlaceName)
        .put("showHeading", settings.showHeading)
        .put("showLogo", settings.showLogo)
        .put("showPhotoNumber", settings.showPhotoNumber)
        .put("saveOriginalsWithoutStamp", settings.saveOriginalsWithoutStamp)

    private fun settingsFromJson(json: JSONObject): AppSettings {
        val defaults = AppSettings()
        val schema = json.optInt("schema", 1)
        return AppSettings(
            language = enumOrNull(json.optString("language"), AppLanguage.values(), defaults.language),
            darkTheme = json.optBoolean("darkTheme", defaults.darkTheme),
            datePattern = enumOrNull(json.optString("datePattern"), DatePattern.values(), defaults.datePattern),
            timePattern = enumOrNull(json.optString("timePattern"), TimePattern.values(), defaults.timePattern),
            yearEra = enumOrNull(json.optString("yearEra"), YearEra.values(), defaults.yearEra),
            cameraQuality = enumOrNull(
                json.optString("cameraQuality"),
                CameraQuality.values(),
                defaults.cameraQuality
            ),
            exportQuality = json.optInt("exportQuality", defaults.exportQuality).coerceIn(50, 100),
            defaultTemplateId = json.optString("defaultTemplateId", defaults.defaultTemplateId),
            mapLayer = if (schema < 3) {
                if (schema >= 2) {
                    enumOrNullOrNull(json.optString("mapLayer"), MapLayer.values()) ?: MapLayer.SATELLITE
                } else {
                    MapLayer.SATELLITE
                }
            } else {
                enumOrNullOrNull(json.optString("mapLayer"), MapLayer.values())
            },
            mapStyle = if (schema >= 2) enumOrNullOrNull(json.optString("mapStyle"), MapStyle.values()) else null,
            units = enumOrNull(json.optString("units"), UnitSystem.values(), defaults.units),
            saveOriginal = json.optBoolean("saveOriginal", defaults.saveOriginal),
            exportFormat = enumOrNull(
                json.optString("exportFormat"),
                ExportFormat.values(),
                defaults.exportFormat
            ),
            exportResolution = enumOrNull(
                json.optString("exportResolution"),
                ExportResolution.values(),
                defaults.exportResolution
            ),
            showGps = json.optBoolean("showGps", defaults.showGps),
            showPlaceName = json.optBoolean("showPlaceName", defaults.showPlaceName),
            showHeading = json.optBoolean("showHeading", defaults.showHeading),
            showLogo = json.optBoolean("showLogo", defaults.showLogo),
            showPhotoNumber = json.optBoolean("showPhotoNumber", defaults.showPhotoNumber),
            saveOriginalsWithoutStamp = json.optBoolean(
                "saveOriginalsWithoutStamp",
                defaults.saveOriginalsWithoutStamp
            )
        )
    }

    private fun <T : Enum<T>> enumOrNull(name: String, values: Array<T>, fallback: T): T =
        values.firstOrNull { it.name == name } ?: fallback

    private fun <T : Enum<T>> enumOrNullOrNull(name: String, values: Array<T>): T? =
        values.firstOrNull { it.name == name }
}
