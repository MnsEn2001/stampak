package dev.orqen.stampak

import android.content.Context
import org.json.JSONObject

/** เก็บและโหลดค่าล่าสุดของหน้าจอแก้ไขใน SharedPreferences ของแอป */
object ModelStore {
    private const val PREFS = "stampak_model"
    private const val KEY = "latest"

    fun load(context: Context): StampModel {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return StampModel()
        return runCatching { PhotoStore.stampModelFromJson(JSONObject(raw)) }
            .getOrDefault(StampModel())
    }

    fun save(context: Context, model: StampModel) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, PhotoStore.stampModelToJson(model).toString())
            .apply()
    }
}
