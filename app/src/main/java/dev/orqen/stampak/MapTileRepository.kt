package dev.orqen.stampak

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * ตัวโหลดกระเบื้องแผนที่แบบเรียบง่าย
 * - เก็บแคชในหน่วยความจำและแคชภาพที่เคยดาวน์โหลดไว้ในเครื่อง
 * - เมื่อไม่มีเครือข่ายและไม่มีแคช จะคืน null เพื่อให้แผนที่วาดพื้นหลังออฟไลน์แทน
 */
class MapTileRepository(context: Context) {
    private val appContext = context.applicationContext
    private val cacheDir = File(appContext.cacheDir, "map_tiles").apply { mkdirs() }
    private val memory = LruCache<String, ImageBitmap>(96)
    private val pending = HashSet<String>()
    private val executor = Executors.newFixedThreadPool(4)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun cached(z: Int, x: Int, y: Int): ImageBitmap? {
        val key = "$z/$x/$y"
        memory.get(key)?.let { return it }
        val file = tileFile(z, x, y)
        if (!file.exists()) return null
        val bitmap = BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() ?: return null
        memory.put(key, bitmap)
        return bitmap
    }

    fun request(z: Int, x: Int, y: Int, onLoaded: (ImageBitmap?) -> Unit) {
        val key = "$z/$x/$y"
        memory.get(key)?.let { onLoaded(it); return }
        val file = tileFile(z, x, y)
        if (file.exists()) {
            val cachedBitmap = BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
            if (cachedBitmap != null) {
                memory.put(key, cachedBitmap)
                onLoaded(cachedBitmap)
                return
            }
            file.delete()
        }
        synchronized(pending) {
            if (!pending.add(key)) return
        }
        executor.execute {
            val downloaded = runCatching { download(z, x, y) }.getOrNull()
            val bitmap = downloaded?.let { bytes ->
                runCatching { File(cacheDir, "tile_${z}_${x}_${y}.tmp").outputStream().use { it.write(bytes) } }
                val tmp = File(cacheDir, "tile_${z}_${x}_${y}.tmp")
                if (tmp.exists()) tmp.renameTo(file)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
            if (bitmap != null) memory.put(key, bitmap)
            synchronized(pending) { pending.remove(key) }
            mainHandler.post { onLoaded(bitmap) }
        }
    }

    private fun tileFile(z: Int, x: Int, y: Int): File {
        val dir = File(cacheDir, "$z/$x").apply { mkdirs() }
        return File(dir, "$y.png")
    }

    private fun download(z: Int, x: Int, y: Int): ByteArray? {
        val url = URL("https://tile.openstreetmap.org/$z/$x/$y.png")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 6_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", "Stampak/1.0 (local stamp camera; contact: user@localhost)")
            setRequestProperty("Accept", "image/png,image/*")
        }
        return try {
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }
}
