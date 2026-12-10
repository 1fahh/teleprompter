package com.faah.recorder.util

import android.app.Activity
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.faah.recorder.data.Take
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

object VideoExport {
    /**
     * Copies [file] into the shared gallery as [displayName] and returns its content Uri. A video goes to
     * Movies/Faah Recorder. A voice take (.m4a) goes to the audio collection, in Recordings on Android 12 and
     * later and in Music before that. IS_PENDING hides the copy until it is complete. Runs on Dispatchers.IO.
     */
    suspend fun saveToGallery(context: Context, file: File, displayName: String): Uri = withContext(Dispatchers.IO) {
        val target = galleryTarget(file.isAudio)
        val resolver = context.contentResolver
        val pending = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$displayName.${target.extension}")
            put(MediaStore.MediaColumns.MIME_TYPE, target.mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, target.folder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(target.collection, pending) ?: throw IOException("A galeria não aceitou o arquivo")
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("Não foi possível abrir o arquivo na galeria")
            output.use { out -> file.inputStream().use { it.copyTo(out) } }
            val published = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            if (resolver.update(uri, published, null, null) == 0) throw IOException("Não foi possível publicar o arquivo na galeria")
            uri
        } catch (e: Throwable) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    /** Opens the Android share sheet for [file] through the app's FileProvider. */
    fun share(context: Context, file: File) {
        val uri = uriOf(context, file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeOf(file)
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startChooser(context, send, if (file.isAudio) "Compartilhar gravação" else "Compartilhar vídeo")
    }

    /** One file opens the same sheet as [share]. Several go out in one send, so the receiving app gets all of them. */
    fun shareMany(context: Context, files: List<File>) {
        if (files.isEmpty()) return
        if (files.size == 1) {
            share(context, files.single())
            return
        }
        val uris = ArrayList<Uri>(files.map { uriOf(context, it) })
        val audio = files.count { it.isAudio }
        // A mix of voice and video goes out as */* so the receiving app accepts both.
        val mime = when (audio) {
            0 -> "video/mp4"
            files.size -> "audio/mp4"
            else -> "*/*"
        }
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = mime
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            clipData = ClipData.newRawUri(null, uris[0]).apply {
                uris.drop(1).forEach { addItem(ClipData.Item(it)) }
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startChooser(context, send, if (audio > 0) "Compartilhar gravações" else "Compartilhar vídeos")
    }

    /** "Faah_<title sanitized>_<take label sanitized>" without extension. A renamed take keeps its name. */
    fun displayName(scriptTitle: String, take: Take): String =
        "Faah_${clean(scriptTitle, fallback = "roteiro")}_${clean(take.label, fallback = "Take${take.number}")}"

    private fun clean(text: String, fallback: String): String =
        // Combining marks stay: in decomposed text ("a" + U+0303) they belong to the letter.
        text.replace(NOT_NAME_CHARS, "_")
            .trim('_')
            .take(MAX_TITLE_CHARS)
            .trimEnd('_')
            .ifEmpty { fallback }

    private fun uriOf(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    // The file's extension says which kind of take it is: newTakeFile names voice takes .m4a.
    private val File.isAudio: Boolean get() = extension == "m4a"

    private fun mimeOf(file: File): String = if (file.isAudio) "audio/mp4" else "video/mp4"

    private fun galleryTarget(audio: Boolean): GalleryTarget =
        if (audio) {
            GalleryTarget(
                collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                mime = "audio/mp4",
                folder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Recordings/Faah Recorder" else "Music/Faah Recorder",
                extension = "m4a",
            )
        } else {
            GalleryTarget(
                collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                mime = "video/mp4",
                folder = "Movies/Faah Recorder",
                extension = "mp4",
            )
        }

    private class GalleryTarget(val collection: Uri, val mime: String, val folder: String, val extension: String)

    private fun startChooser(context: Context, send: Intent, title: String) {
        val chooser = Intent.createChooser(send, title)
        if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private val NOT_NAME_CHARS = Regex("[^\\p{L}\\p{M}\\p{Nd}]+")
    private const val MAX_TITLE_CHARS = 40
}
