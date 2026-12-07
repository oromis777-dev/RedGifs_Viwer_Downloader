package com.example.download

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException

/**
 * Експортує завершений тимчасовий файл у публічну галерею телефону (Movies/RedGifs або Pictures/RedGifs)
 * через Android MediaStore без вимоги широких storage-дозволів.
 */
class MediaStoreExporter(private val context: Context) {

    fun exportToGallery(
        sourceFile: File,
        displayName: String,
        mimeType: String
    ): Uri {
        val isImage = mimeType.startsWith("image/")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exportViaMediaStoreQ(sourceFile, displayName, mimeType, isImage)
        } else {
            exportLegacy(sourceFile, displayName, mimeType, isImage)
        }
    }

    private fun exportViaMediaStoreQ(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        isImage: Boolean
    ): Uri {
        val resolver = context.contentResolver
        val collection = if (isImage) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val relativeDir = if (isImage) {
            "${Environment.DIRECTORY_PICTURES}/RedGifs"
        } else {
            "${Environment.DIRECTORY_MOVIES}/RedGifs"
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val uri = resolver.insert(collection, values)
            ?: throw IOException("Не вдалося створити запис у MediaStore")

        try {
            resolver.openOutputStream(uri)?.use { outStream ->
                sourceFile.inputStream().use { inStream ->
                    inStream.copyTo(outStream, bufferSize = 64 * 1024)
                }
            } ?: throw IOException("Не вдалося відкрити потік запису MediaStore")

            val completeValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, completeValues, null, null)
            return uri
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    @Suppress("DEPRECATION")
    private fun exportLegacy(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        isImage: Boolean
    ): Uri {
        val baseDir = context.getExternalFilesDir(
            if (isImage) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_MOVIES
        ) ?: context.filesDir
        val targetDir = File(baseDir, "RedGifs").apply { mkdirs() }
        val targetFile = File(targetDir, displayName)
        sourceFile.copyTo(targetFile, overwrite = true)

        var scannedUri: Uri? = null
        val latch = java.util.concurrent.CountDownLatch(1)
        MediaScannerConnection.scanFile(
            context,
            arrayOf(targetFile.absolutePath),
            arrayOf(mimeType)
        ) { _, uri ->
            scannedUri = uri
            latch.countDown()
        }
        runCatching { latch.await(2L, java.util.concurrent.TimeUnit.SECONDS) }
        return scannedUri ?: Uri.fromFile(targetFile)
    }

    fun deleteFromGallery(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return runCatching {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file") {
                File(uri.path ?: return false).delete()
            } else {
                context.contentResolver.delete(uri, null, null) > 0
            }
        }.getOrDefault(false)
    }
}
