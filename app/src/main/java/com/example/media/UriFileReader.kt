package com.example.media

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class PickedFileData(
    val bytes: ByteArray,
    val fileName: String,
    val mimeType: String
)

object UriFileReader {

    suspend fun readUri(context: Context, uri: Uri, defaultMime: String = "application/octet-stream"): PickedFileData? =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri) ?: defaultMime
                var name = "pingora_${System.currentTimeMillis()}"
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { name = it }
                        }
                    }
                }
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
                PickedFileData(bytes = bytes, fileName = name, mimeType = mime)
            }.getOrNull()
        }

    fun createCameraTempUri(context: Context): Pair<Uri, File> {
        val dir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return uri to file
    }
}
