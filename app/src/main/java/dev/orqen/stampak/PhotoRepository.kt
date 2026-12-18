package dev.orqen.stampak

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max

/**
 * จัดการภาพแบบไม่ทำลายต้นฉบับ:
 * - originalImagePath เก็บภาพที่ไม่มีตราประทับและไม่ถูกเขียนทับ
 * - originalMetadata / originalEditable เก็บข้อมูลจริง ณ เวลาถ่ายหรือนำเข้า
 * - editable คือข้อมูลที่ผู้ใช้แก้ไข ใช้สร้างภาพใหม่ทุกครั้งที่ส่งออก
 */
object PhotoRepository {
    fun newPhotoId(): String {
        val stamp = System.currentTimeMillis().toString(36).uppercase(Locale.US)
        val tail = (0 until 4).joinToString("") {
            "0123456789ABCDEFGHJKMNPQRSTVWXYZ"[kotlin.random.Random.nextInt(32)].toString()
        }
        return "SP-$stamp-$tail"
    }

    fun listPhotos(context: Context): List<PhotoRecord> =
        PhotoStore(context).listPhotos()

    fun getPhoto(context: Context, photoId: String): PhotoRecord? =
        PhotoStore(context).getPhoto(photoId)

    fun createFromCamera(
        context: Context,
        capturedFile: File,
        location: LocationState,
        capturedAtMillis: Long,
        settings: AppSettings,
        template: StampTemplate,
        language: AppLanguage
    ): PhotoRecord? {
        if (!capturedFile.exists() || capturedFile.length() == 0L) return null
        val photoId = newPhotoId()
        val originalFile = originalFile(context, photoId)
        if (!copyFile(capturedFile, originalFile)) return null
        val (width, height) = dimensions(originalFile)
        if (width <= 0 || height <= 0) {
            originalFile.delete()
            return null
        }
        val metadata = OriginalMetadata(
            capturedAtMillis = capturedAtMillis,
            timezoneId = TimeZone.getDefault().id,
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = location.accuracyMeters,
            altitudeMeters = location.altitudeMeters,
            headingDegrees = location.headingDegrees,
            address = location.address,
            source = PhotoSource.CAMERA
        )
        return buildRecord(
            context = context,
            photoId = photoId,
            originalFile = originalFile,
            metadata = metadata,
            settings = settings,
            template = template,
            language = language,
            width = width,
            height = height
        )
    }

    fun importPhoto(
        context: Context,
        uri: Uri,
        settings: AppSettings,
        template: StampTemplate,
        language: AppLanguage,
        importedAtMillis: Long = System.currentTimeMillis()
    ): PhotoRecord? {
        val photoId = newPhotoId()
        val originalFile = originalFile(context, photoId)
        if (!MediaUtils.copyUriToFile(context, uri, originalFile)) return null
        val (width, height) = dimensions(originalFile)
        if (width <= 0 || height <= 0) {
            originalFile.delete()
            return null
        }
        val exif = runCatching { ExifInterface(originalFile.absolutePath) }.getOrNull()
        val exifTime = exif?.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            ?.let { parseExifTime(it) }
        val exifCoords = runCatching { exif?.latLong }.getOrNull()
        val hasCoords = exifCoords != null && exifCoords.size >= 2 &&
            parseLatitude(exifCoords[0].toString()) != null &&
            parseLongitude(exifCoords[1].toString()) != null
        val metadata = OriginalMetadata(
            capturedAtMillis = exifTime ?: importedAtMillis,
            timezoneId = TimeZone.getDefault().id,
            latitude = if (hasCoords) exifCoords!![0] else null,
            longitude = if (hasCoords) exifCoords!![1] else null,
            address = StampAddress(),
            source = PhotoSource.IMPORTED
        )
        return buildRecord(
            context = context,
            photoId = photoId,
            originalFile = originalFile,
            metadata = metadata,
            settings = settings,
            template = template,
            language = language,
            width = width,
            height = height,
            importNote = if (hasCoords) "นำเข้าภาพพร้อมพิกัด EXIF" else "นำเข้าภาพจากเครื่อง"
        )
    }

    private fun buildRecord(
        context: Context,
        photoId: String,
        originalFile: File,
        metadata: OriginalMetadata,
        settings: AppSettings,
        template: StampTemplate,
        language: AppLanguage,
        width: Int,
        height: Int,
        importNote: String? = null
    ): PhotoRecord {
        val editable = StampFormat.buildModelFromMetadata(
            metadata = metadata,
            settings = settings,
            language = language,
            template = template.visuals,
            photoNumber = photoId
        )
        val now = System.currentTimeMillis()
        val history = if (importNote != null) {
            listOf(EditEvent(now, "import", importNote))
        } else {
            listOf(EditEvent(now, "capture", "บันทึกภาพจากกล้อง Stampak"))
        }
        val record = PhotoRecord(
            photoId = photoId,
            originalImagePath = originalFile.absolutePath,
            exportedImagePath = null,
            originalMetadata = metadata,
            originalEditable = editable,
            editable = editable,
            createdAtMillis = now,
            updatedAtMillis = now,
            watermarkTemplateId = template.id,
            watermarkSettingsJson = "{}",
            mapSnapshot = MapSnapshot(
                provider = MapTileRepository.providerName(editable.mapLayer),
                style = editable.mapStyle,
                zoom = editable.zoom
            ),
            editHistory = history,
            isEdited = false,
            imageWidth = width,
            imageHeight = height
        )
        PhotoStore(context).savePhoto(record)
        return record
    }

    fun saveEdits(
        context: Context,
        record: PhotoRecord,
        updatedEditable: StampModel,
        action: String = "edit",
        summary: String = "แก้ไขข้อมูลแสตมป์",
        templateId: String? = null
    ): PhotoRecord {
        val now = System.currentTimeMillis()
        val changed = updatedEditable != record.editable
        val isEdited = updatedEditable != record.originalEditable
        val history = if (changed) {
            record.editHistory + EditEvent(now, action, summary)
        } else {
            record.editHistory
        }
        val updated = record.copy(
            editable = updatedEditable,
            updatedAtMillis = now,
            watermarkTemplateId = templateId ?: record.watermarkTemplateId,
            mapSnapshot = MapSnapshot(
                path = null,
                provider = MapTileRepository.providerName(updatedEditable.mapLayer),
                style = updatedEditable.mapStyle,
                zoom = updatedEditable.zoom
            ),
            editHistory = history,
            isEdited = isEdited
        )
        PhotoStore(context).savePhoto(updated)
        return updated
    }

    fun setExportedPath(
        context: Context,
        record: PhotoRecord,
        exportedPath: String?
    ): PhotoRecord {
        val updated = record.copy(
            exportedImagePath = exportedPath,
            updatedAtMillis = System.currentTimeMillis()
        )
        PhotoStore(context).savePhoto(updated)
        return updated
    }

    fun restoreOriginal(context: Context, record: PhotoRecord): PhotoRecord {
        val now = System.currentTimeMillis()
        val restored = record.copy(
            editable = record.originalEditable,
            updatedAtMillis = now,
            isEdited = false,
            editHistory = record.editHistory +
                EditEvent(now, "restore_original", "คืนค่าข้อมูลจริง ณ เวลาที่บันทึกภาพ")
        )
        PhotoStore(context).savePhoto(restored)
        return restored
    }

    fun duplicatePhoto(context: Context, record: PhotoRecord): PhotoRecord? {
        val source = File(record.originalImagePath)
        if (!source.exists()) return null
        val newId = newPhotoId()
        val target = originalFile(context, newId)
        if (!copyFile(source, target)) return null
        val now = System.currentTimeMillis()
        val editable = record.editable.copy(photoNumber = newId)
        val originalEditable = record.originalEditable.copy(photoNumber = newId)
        val copy = record.copy(
            photoId = newId,
            originalImagePath = target.absolutePath,
            exportedImagePath = null,
            originalEditable = originalEditable,
            editable = editable,
            createdAtMillis = now,
            updatedAtMillis = now,
            editHistory = listOf(EditEvent(now, "duplicate", "ทำสำเนาจากภาพ ${record.photoId}")),
            isEdited = editable != originalEditable
        )
        PhotoStore(context).savePhoto(copy)
        return copy
    }

    fun deletePhoto(context: Context, photoId: String): Boolean {
        val record = PhotoStore(context).getPhoto(photoId)
        record?.originalImagePath?.let { path ->
            runCatching { File(path).delete() }
        }
        record?.exportedImagePath?.let { path ->
            runCatching { File(path).delete() }
        }
        return PhotoStore(context).deletePhoto(photoId)
    }

    fun loadOriginalBitmap(record: PhotoRecord, maxDimension: Int = 2400): Bitmap? =
        MediaUtils.loadSampledBitmapFromFile(File(record.originalImagePath), maxDimension)

    fun originalFile(context: Context, photoId: String): File {
        val dir = File(context.filesDir, "stampak/originals").apply { mkdirs() }
        return File(dir, "$photoId.jpg")
    }

    private fun copyFile(source: File, destination: File): Boolean = runCatching {
        destination.parentFile?.mkdirs()
        source.inputStream().use { input ->
            destination.outputStream().use { output -> input.copyTo(output) }
        }
        destination.length() > 0L && source.absolutePath != destination.absolutePath
    }.getOrDefault(false)

    private fun dimensions(file: File): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        return options.outWidth.coerceAtLeast(0) to options.outHeight.coerceAtLeast(0)
    }

    private fun parseExifTime(value: String): Long? = runCatching {
        val parser = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
        parser.parse(value)?.time
    }.getOrNull()

    fun effectiveMaxDimension(settings: AppSettings): Int = when (settings.cameraQuality) {
        CameraQuality.STANDARD -> 2048
        CameraQuality.HIGH -> 3072
        CameraQuality.MAX -> 4096
    }

    fun scaledTargetSize(width: Int, height: Int, resolution: ExportResolution): Pair<Int, Int> {
        val maxSide = when (resolution) {
            ExportResolution.ORIGINAL -> max(width, height)
            ExportResolution.FULL_HD -> 1920
            ExportResolution.K2 -> 2560
            ExportResolution.K4K -> 3840
        }
        val longest = max(width, height)
        if (longest <= 0 || longest <= maxSide) return width to height
        val ratio = maxSide.toDouble() / longest.toDouble()
        return (width * ratio).toInt().coerceAtLeast(1) to (height * ratio).toInt().coerceAtLeast(1)
    }
}
