package dev.orqen.stampak

import android.content.Context
import org.json.JSONObject

/** เก็บและโหลดค่าล่าสุดของแสตมป์ใน SharedPreferences ของแอป */
object ModelStore {
    private const val PREFS = "stampak_model"
    private const val KEY = "latest"

    fun load(context: Context): StampModel {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return StampModel()
        return runCatching {
            val json = JSONObject(raw)
            val defaults = StampModel()
            val latText = json.optString("latText", defaults.latText)
            val lngText = json.optString("lngText", defaults.lngText)
            StampModel(
                title = json.optString("title", defaults.title),
                place = json.optString("place", defaults.place),
                caption = json.optString("caption", defaults.caption),
                dateText = json.optString("dateText", defaults.dateText),
                timeText = json.optString("timeText", defaults.timeText),
                latText = latText,
                lngText = lngText,
                lat = parseLatitude(latText) ?: defaults.lat,
                lng = parseLongitude(lngText) ?: defaults.lng,
                mapVisible = json.optBoolean("mapVisible", defaults.mapVisible),
                mapDock = enumOrNull<MapDock>(json.optString("mapDock")) ?: defaults.mapDock,
                mapSize = json.optDouble("mapSize", defaults.mapSize.toDouble()).toFloat().coerceIn(0.18f, 0.48f),
                zoom = json.optInt("zoom", defaults.zoom).coerceIn(MapCoordinates.MIN_ZOOM, MapCoordinates.MAX_ZOOM),
                mapStyle = enumOrNull<MapStyle>(json.optString("mapStyle")) ?: defaults.mapStyle,
                cardTheme = enumOrNull<CardTheme>(json.optString("cardTheme")) ?: defaults.cardTheme,
                accentArgb = json.optLong("accentArgb", defaults.accentArgb)
            )
        }.getOrDefault(StampModel())
    }

    fun save(context: Context, model: StampModel) {
        val json = JSONObject()
            .put("title", model.title)
            .put("place", model.place)
            .put("caption", model.caption)
            .put("dateText", model.dateText)
            .put("timeText", model.timeText)
            .put("latText", model.latText)
            .put("lngText", model.lngText)
            .put("mapVisible", model.mapVisible)
            .put("mapDock", model.mapDock.name)
            .put("mapSize", model.mapSize.toDouble())
            .put("zoom", model.zoom)
            .put("mapStyle", model.mapStyle.name)
            .put("cardTheme", model.cardTheme.name)
            .put("accentArgb", model.accentArgb)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, json.toString())
            .apply()
    }

    private inline fun <reified T : Enum<T>> enumOrNull(name: String): T? =
        enumValues<T>().firstOrNull { it.name == name }
}
