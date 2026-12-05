package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class PhotoStorageManager(private val context: Context) {

    private val photosDir: File
        get() = File(context.filesDir, "defect_photos").apply {
            if (!exists()) mkdirs()
        }

    private val cameraTempDir: File
        get() = File(context.cacheDir, "camera_captures").apply {
            if (!exists()) mkdirs()
        }

    val exportsCacheDir: File
        get() = File(context.cacheDir, "excel_exports").apply {
            if (!exists()) mkdirs()
        }

    fun createCameraOutputUri(): Pair<Uri, File> {
        val file = File(cameraTempDir, "cam_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return uri to file
    }

    suspend fun savePhotoFromUri(uri: Uri, prefix: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@runCatching null

            val orientation = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                } ?: ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            saveCompressedJpeg(rawBytes, prefix, orientation)
        }.getOrNull()
    }

    suspend fun savePhotoFromFile(file: File, prefix: String): String? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        runCatching {
            val rawBytes = file.readBytes()
            val orientation = runCatching {
                ExifInterface(file.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            val savedPath = saveCompressedJpeg(rawBytes, prefix, orientation)
            runCatching { file.delete() }
            savedPath
        }.getOrNull()
    }

    suspend fun saveRawImageBytes(bytes: ByteArray, prefix: String): String? = withContext(Dispatchers.IO) {
        if (bytes.isEmpty()) return@withContext null
        runCatching {
            saveCompressedJpeg(bytes, prefix, ExifInterface.ORIENTATION_NORMAL)
        }.getOrNull()
    }

    private fun saveCompressedJpeg(
        rawBytes: ByteArray,
        prefix: String,
        exifOrientation: Int
    ): String? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
            // Fallback: write raw bytes directly if BitmapFactory cannot decode in test/edge case
            val fallbackFile = File(photosDir, "${prefix}_${UUID.randomUUID().toString().take(8)}.jpg")
            fallbackFile.writeBytes(rawBytes)
            return fallbackFile.absolutePath
        }

        val maxDim = 1280
        var sampleSize = 1
        val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        while (maxSide / sampleSize > maxDim * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: return null

        val rotated = applyExifRotation(decoded, exifOrientation)
        val scaled = scaleDownIfNeeded(rotated, maxDim)
        if (rotated !== decoded) decoded.recycle()
        if (scaled !== rotated) rotated.recycle()

        val outFile = File(photosDir, "${prefix}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
        FileOutputStream(outFile).use { fos ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos)
        }
        scaled.recycle()
        return outFile.absolutePath
    }

    private fun applyExifRotation(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = maxOf(w, h)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    fun deletePhotoIfManaged(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            if (file.exists() && file.parentFile?.absolutePath == photosDir.absolutePath) {
                file.delete()
            }
        }
    }

    fun clearUnusedPhotos(activePaths: Set<String>) {
        runCatching {
            photosDir.listFiles()?.forEach { file ->
                if (file.absolutePath !in activePaths) {
                    file.delete()
                }
            }
        }
    }
}
