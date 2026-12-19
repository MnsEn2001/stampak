package dev.orqen.stampak

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class TileCoord(
    val layer: MapLayer,
    val z: Int,
    val x: Int,
    val y: Int
)

/**
 * ตัวโหลดกระเบื้องแผนที่พร้อมแคชในหน่วยความจำและในเครื่อง
 *
 * รองรับ:
 * - STREET: OpenStreetMap
 * - SATELLITE: Esri World Imagery
 * - HYBRID: Esri World Imagery ซ้อนทับด้วยชั้นชื่อสถานที่ของ Esri
 *
 * หากไม่มีเครือข่ายและไม่มีแคช จะคืน null เพื่อให้หน้าจอวาดพื้นหลังและแจ้งสถานะตามจริง
 */
class MapTileRepository(context: Context) {
    private val appContext = context.applicationContext
    private val cacheDir = File(appContext.cacheDir, "map_tiles").apply { mkdirs() }

    /** ค้นจากหน่วยความจำเท่านั้น ปลอดภัยสำหรับเรียกใน draw scope ส่วนดิสก์จะโหลดผ่าน request แบบ async */
    fun cached(z: Int, x: Int, y: Int, layer: MapLayer = MapLayer.STREET): ImageBitmap? =
        memory.get(key(layer, z, x, y))

    fun request(
        z: Int,
        x: Int,
        y: Int,
        layer: MapLayer = MapLayer.STREET,
        onLoaded: (ImageBitmap?) -> Unit
    ) {
        val key = key(layer, z, x, y)
        memory.get(key)?.let {
            onLoaded(it)
            return
        }
        synchronized(pending) {
            if (!pending.add(key)) return
        }
        executor.execute {
            val bitmap = runCatching { loadFromDiskOrNetwork(layer, z, x, y) }.getOrNull()
            synchronized(pending) { pending.remove(key) }
            mainHandler.post { onLoaded(bitmap) }
        }
    }

    /** โหลดกระเบื้องจากหน่วยความจำหรือดิสก์เท่านั้น ไม่รอเครือข่าย ใช้กับภาพตัวอย่างบนหน้าจอ */
    fun loadFromCache(
        z: Int,
        x: Int,
        y: Int,
        layer: MapLayer = MapLayer.STREET
    ): ImageBitmap? {
        val key = key(layer, z, x, y)
        memory.get(key)?.let { return it }
        val file = tileFile(layer, z, x, y)
        if (!file.exists()) return null
        val bitmap = runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
            ?: return null
        memory.put(key, bitmap)
        return bitmap
    }

    /** ใช้ในงานเรนเดอร์ภาพซึ่งอยู่บนเธรดพื้นหลังแล้ว */
    fun loadBlocking(
        z: Int,
        x: Int,
        y: Int,
        layer: MapLayer = MapLayer.STREET,
        timeoutMillis: Long = 8_000
    ): ImageBitmap? {
        val key = key(layer, z, x, y)
        memory.get(key)?.let { return it }
        val future = executor.submit<ImageBitmap?> {
            runCatching { loadFromDiskOrNetwork(layer, z, x, y) }.getOrNull()
        }
        return runCatching { future.get(timeoutMillis, TimeUnit.MILLISECONDS) }
            .getOrNull()
    }

    /**
     * โหลดกระเบื้องหลายแผ่นพร้อมกันและรอไม่เกินเวลาที่กำหนด
     * ใช้สำหรับเรนเดอร์ภาพซึ่งทำงานบนเธรดพื้นหลัง ไม่ควรเรียกจาก Main Thread
     */
    fun preloadBlocking(tiles: Collection<TileCoord>, timeoutMillis: Long = 6_000): Map<String, ImageBitmap> {
        val result = ConcurrentHashMap<String, ImageBitmap>()
        if (tiles.isEmpty()) return result
        val latch = CountDownLatch(tiles.size)
        tiles.forEach { tile ->
            val tileKey = key(tile.layer, tile.z, tile.x, tile.y)
            val memoryHit = memory.get(tileKey)
            if (memoryHit != null) {
                result[tileKey] = memoryHit
                latch.countDown()
                return@forEach
            }
            executor.execute {
                val loaded = runCatching {
                    loadFromDiskOrNetwork(tile.layer, tile.z, tile.x, tile.y)
                }.getOrNull()
                if (loaded != null) result[tileKey] = loaded
                latch.countDown()
            }
        }
        runCatching { latch.await(timeoutMillis, TimeUnit.MILLISECONDS) }
        return result
    }

    private fun loadFromDiskOrNetwork(layer: MapLayer, z: Int, x: Int, y: Int): ImageBitmap? {
        val key = key(layer, z, x, y)
        memory.get(key)?.let { return it }
        val file = tileFile(layer, z, x, y)
        if (file.exists()) {
            val cachedBitmap = BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
            if (cachedBitmap != null) {
                memory.put(key, cachedBitmap)
                return cachedBitmap
            }
            file.delete()
        }
        val decoded = when (layer) {
            MapLayer.STREET -> downloadStreet(z, x, y)
            MapLayer.SATELLITE -> downloadSatellite(z, x, y)
            MapLayer.HYBRID -> downloadHybrid(z, x, y)
        } ?: return null
        val image = decoded.asImageBitmap()
        memory.put(key, image)
        runCatching {
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.outputStream().use { output ->
                decoded.compress(Bitmap.CompressFormat.PNG, 100, output)
            }
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
        return image
    }

    private fun downloadStreet(z: Int, x: Int, y: Int): Bitmap? {
        // ลองเซิร์ฟเวอร์หลักก่อน แล้วค่อยใช้แผนที่ถนนของ Esri เมื่อเครือข่ายบางแห่งโหลด OSM ไม่ได้
        val osm = "https://tile.openstreetmap.org/$z/$x/$y.png"
        val esri = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$z/$y/$x"
        val urls = if (preferFallbackStreet) listOf(esri, osm) else listOf(osm, esri)
        for ((index, url) in urls.withIndex()) {
            val bytes = downloadBytes(url)
            if (bytes != null) {
                val bitmap = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                if (bitmap != null) return bitmap
            }
            if (!preferFallbackStreet && index == 0) preferFallbackStreet = true
        }
        return null
    }

    private fun downloadSatellite(z: Int, x: Int, y: Int): Bitmap? {
        // ลองเซิร์ฟเวอร์ภาพดาวเทียมของ Esri ทั้งสองโฮสต์ และลองซ้ำอีกครั้งเมื่อโหลดพลาด
        val urls = listOf(
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x",
            "https://services.arcgisonline.com/arcgis/rest/services/World_Imagery/MapServer/tile/$z/$y/$x"
        )
        for (url in urls) {
            repeat(2) {
                val bytes = downloadBytes(url) ?: return@repeat
                val bitmap = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                if (bitmap != null) return bitmap
            }
        }
        return null
    }

    private fun downloadHybrid(z: Int, x: Int, y: Int): Bitmap? {
        val base = downloadSatellite(z, x, y) ?: return null
        val labelBytes = downloadBytes(
            "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/$z/$y/$x"
        )
        if (labelBytes == null) return base
        val labels = runCatching {
            BitmapFactory.decodeByteArray(labelBytes, 0, labelBytes.size)
        }.getOrNull() ?: return base
        return try {
            val combined = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(combined)
            canvas.drawBitmap(base, 0f, 0f, null)
            canvas.drawBitmap(labels, 0f, 0f, null)
            combined
        } catch (t: Throwable) {
            null
        } finally {
            if (!base.isRecycled) base.recycle()
            if (!labels.isRecycled) labels.recycle()
        }
    }

    private fun tileFile(layer: MapLayer, z: Int, x: Int, y: Int): File {
        val dir = File(cacheDir, "${layer.name.lowercase()}/$z/$x").apply { mkdirs() }
        return File(dir, "$y.png")
    }

    private fun downloadBytes(urlText: String): ByteArray? {
        val url = URL(urlText)
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 3_000
            readTimeout = 5_000
            setRequestProperty("User-Agent", "Stampak/1.0 (Android stamp camera)")
            setRequestProperty("Accept", "image/png,image/jpeg,image/*")
        }
        return try {
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        @Volatile
        private var preferFallbackStreet = false

        private val memory = LruCache<String, ImageBitmap>(128)
        private val pending = HashSet<String>()
        private val executor = Executors.newFixedThreadPool(8)
        private val mainHandler = Handler(Looper.getMainLooper())

        private fun key(layer: MapLayer, z: Int, x: Int, y: Int): String =
            tileKey(layer, z, x, y)

        fun tileKey(layer: MapLayer, z: Int, x: Int, y: Int): String =
            "${layer.name}/$z/$x/$y"

        fun attribution(layer: MapLayer): String = when (layer) {
            MapLayer.STREET -> "© OpenStreetMap contributors • Esri"
            MapLayer.SATELLITE -> "Imagery © Esri, Maxar, Earthstar Geographics"
            MapLayer.HYBRID -> "Imagery © Esri | Labels © Esri"
        }

        fun providerName(layer: MapLayer): String = when (layer) {
            MapLayer.STREET -> "OpenStreetMap / Esri"
            MapLayer.SATELLITE -> "Esri World Imagery"
            MapLayer.HYBRID -> "Esri World Imagery + Labels"
        }

        fun baseColor(layer: MapLayer, style: MapStyle): Int = when {
            layer == MapLayer.STREET && style == MapStyle.NIGHT -> 0xFF182233.toInt()
            layer == MapLayer.STREET && style == MapStyle.RETRO -> 0xFFEADCC2.toInt()
            layer == MapLayer.STREET -> 0xFFE7E3D8.toInt()
            else -> 0xFF24313D.toInt()
        }
    }
}
