package com.faah.recorder.util

import android.app.Activity
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

object VideoExport {
    /**
     * Copies [file] into the shared gallery under Movies/Faah Recorder (MediaStore, IS_PENDING while copying)
     * as [displayName].mp4 and returns its content Uri. Runs on Dispatchers.IO.
     */
    suspend fun saveToGallery(context: Context, file: File, displayName: String): Uri = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val pending = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "$displayName.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Faah Recorder")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, pending) ?: throw IOException("A galeria não aceitou o vídeo")
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("Não foi possível abrir o vídeo na galeria")
            output.use { out -> file.inputStream().use { it.copyTo(out) } }
            val published = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
            if (resolver.update(uri, published, null, null) == 0) throw IOException("Não foi possível publicar o vídeo na galeria")
            uri
        } catch (e: Throwable) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    /** Opens the Android share sheet for [file] through the app's FileProvider. */
    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "Compartilhar vídeo")
        if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    /** "Faah_<title sanitized>_Take<n>" without extension. */
    fun displayName(scriptTitle: String, takeNumber: Int): String {
        // Combining marks stay: in decomposed text ("a" + U+0303) they belong to the letter.
        val title = scriptTitle.replace(NOT_NAME_CHARS, "_")
            .trim('_')
            .take(MAX_TITLE_CHARS)
            .trimEnd('_')
            .ifEmpty { "roteiro" }
        return "Faah_${title}_Take$takeNumber"
    }

    private val NOT_NAME_CHARS = Regex("[^\\p{L}\\p{M}\\p{Nd}]+")
    private const val MAX_TITLE_CHARS = 40
}
