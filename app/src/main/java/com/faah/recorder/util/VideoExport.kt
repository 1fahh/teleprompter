package com.faah.recorder.util

import android.content.Context
import android.net.Uri
import java.io.File

object VideoExport {
    /**
     * Copies [file] into the shared gallery under Movies/Faah Recorder (MediaStore, IS_PENDING while copying)
     * as [displayName].mp4 and returns its content Uri. Runs on Dispatchers.IO.
     */
    suspend fun saveToGallery(context: Context, file: File, displayName: String): Uri = TODO()

    /** Opens the Android share sheet for [file] through the app's FileProvider. */
    fun share(context: Context, file: File): Unit = TODO()

    /** "Faah_<title sanitized>_Take<n>" without extension. */
    fun displayName(scriptTitle: String, takeNumber: Int): String = TODO()
}
