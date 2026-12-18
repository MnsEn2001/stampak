package dev.orqen.stampak

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

/** งานเกี่ยวกับไฟล์รูป: ถ่ายรูป นำเข้ารูป บันทึกลงคลังภาพ ส่งออก และแชร์ */
object MediaUtils {
    fun createCameraTarget(context: Context): Pair<File, Uri> {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    fun loadSampledBitmap(
        context: Context,
        uri: Uri,
        maxDimension: Int = 2048,
        applyExif: Boolean = true
    ): Bitmap? {
        val resolver = context.contentResolver
        val orientation = if (applyExif) {
            runCatching {
                resolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }
            }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        } else {
            ExifInterface.ORIENTATION_NORMAL
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null
        return rotateForExif(decoded, orientation)
    }

    fun loadSampledBitmapFromFile(
        file: File,
        maxDimension: Int = 2048,
        applyExif: Boolean = true
    ): Bitmap? {
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
        if (!applyExif) return decoded
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        return rotateForExif(decoded, orientation)
    }

    fun copyUriToFile(context: Context, uri: Uri, destination: File): Boolean {
        destination.parentFile?.mkdirs()
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                destination.outputStream().use { output -> input.copyTo(output) }
            } ?: return false
            destination.length() > 0L
        }.getOrDefault(false)
    }

    fun readExifOrientation(file: File): Int = runCatching {
        ExifInterface(file.absolutePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    fun rotateForExif(source: Bitmap, orientation: Int): Bitmap {
        if (orientation == ExifInterface.ORIENTATION_NORMAL || orientation == ExifInterface.ORIENTATION_UNDEFINED) {
            return source
        }
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return source
        }
        return try {
            val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
            if (rotated !== source) source.recycle()
            rotated
        } catch (t: Throwable) {
            source
        }
    }

    private fun sampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var sample = 1
        while (max(width, height) / sample > maxDimension * 2) {
            sample *= 2
        }
        return sample
    }

    /** บันทึกภาพลงคลังภาพ และคืน Uri ของภาพที่บันทึก */
    fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        format: ExportFormat = ExportFormat.JPEG,
        quality: Int = 92,
        displayName: String? = null
    ): Uri {
        val safeQuality = quality.coerceIn(50, 100)
        val name = displayName ?: "stampak_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.${format.extension}"
        val fileName = if (name.endsWith(".${format.extension}")) name else "$name.${format.extension}"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/STAMPAK")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("สร้างรายการในคลังภาพไม่สำเร็จ")
            try {
                resolver.openOutputStream(uri)?.use { output ->
                    if (!compress(bitmap, format, safeQuality, output)) {
                        error("เข้ารหัสภาพไม่สำเร็จ")
                    }
                } ?: error("เปิดไฟล์ปลายทางไม่สำเร็จ")
                val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            } catch (t: Throwable) {
                resolver.delete(uri, null, null)
                throw t
            }
            return uri
        }

        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
            ?: File(context.filesDir, "Pictures")
        val dir = File(baseDir, "STAMPAK").apply { mkdirs() }
        val file = File(dir, fileName)
        file.outputStream().use { output ->
            if (!compress(bitmap, format, safeQuality, output)) {
                error("เข้ารหัสภาพไม่สำเร็จ")
            }
        }
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(format.mimeType), null)
        return Uri.fromFile(file)
    }

    /** เขียนไฟล์ส่งออกภายในแอปโดยไม่แตะภาพต้นฉบับ */
    fun writeExportFile(
        context: Context,
        bitmap: Bitmap,
        format: ExportFormat,
        quality: Int,
        baseName: String
    ): File {
        val dir = File(context.filesDir, "stampak/exports").apply { mkdirs() }
        val name = if (baseName.endsWith(".${format.extension}")) baseName else "$baseName.${format.extension}"
        val file = File(dir, name)
        file.outputStream().use { output ->
            if (!compress(bitmap, format, quality.coerceIn(50, 100), output)) {
                error("เข้ารหัสภาพส่งออกไม่สำเร็จ")
            }
        }
        return file
    }

    fun writeShareFile(
        context: Context,
        bitmap: Bitmap,
        format: ExportFormat = ExportFormat.JPEG,
        quality: Int = 92
    ): Uri {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "stampak_share.${format.extension}")
        file.outputStream().use { output ->
            if (!compress(bitmap, format, quality.coerceIn(50, 100), output)) {
                error("เข้ารหัสภาพสำหรับแชร์ไม่สำเร็จ")
            }
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun launchShare(context: Context, uri: Uri, mimeType: String = "image/jpeg") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "แชร์แสตมป์"))
    }

    fun compress(bitmap: Bitmap, format: ExportFormat, quality: Int, output: java.io.OutputStream): Boolean {
        val compressFormat = when (format) {
            ExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
            ExportFormat.PNG -> Bitmap.CompressFormat.PNG
            ExportFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
        }
        return bitmap.compress(compressFormat, quality, output)
    }
}
