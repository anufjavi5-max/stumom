package com.example.system

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

data class ProcessedPhoto(
    val thumbnailBase64: String,
    val localFilePath: String
)

object PhotoUtils {
    fun createTempCameraUri(context: Context): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    suspend fun processUriForFamilySync(
        context: Context,
        sourceUri: Uri
    ): Result<ProcessedPhoto> = withContext(Dispatchers.IO) {
        try {
            val rawBytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalStateException("Could not open selected photo."))

            val original = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                ?: return@withContext Result.failure(IllegalStateException("Unsupported image format."))

            // Save local copy in app-private storage (no broad storage permission needed)
            val photosDir = File(context.filesDir, "progress_photos").apply { mkdirs() }
            val localFile = File(photosDir, "proof_${System.currentTimeMillis()}.jpg")
            FileOutputStream(localFile).use { out ->
                original.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }

            // Create compact thumbnail (max 480px) for multi-device Firestore sync
            val maxDim = 480
            val scale = minOf(
                maxDim.toFloat() / original.width.coerceAtLeast(1),
                maxDim.toFloat() / original.height.coerceAtLeast(1),
                1f
            )
            val thumbWidth = (original.width * scale).toInt().coerceAtLeast(1)
            val thumbHeight = (original.height * scale).toInt().coerceAtLeast(1)
            val thumbBitmap = Bitmap.createScaledBitmap(original, thumbWidth, thumbHeight, true)

            val baos = ByteArrayOutputStream()
            thumbBitmap.compress(Bitmap.CompressFormat.JPEG, 70, baos)
            val base64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

            if (thumbBitmap != original) thumbBitmap.recycle()
            original.recycle()

            Result.success(
                ProcessedPhoto(
                    thumbnailBase64 = base64,
                    localFilePath = localFile.absolutePath
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun decodeBase64ToImageBitmap(base64: String): ImageBitmap? {
        if (base64.isBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }
}
