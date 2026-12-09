package com.faah.recorder.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * Scripts and their takes, persisted as JSON in filesDir/scripts.json (android.util.AtomicFile,
 * written off the main thread in order). Video files live in
 * (getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: filesDir/Movies)/takes/<scriptId>/.
 * [scripts] is sorted by updatedAt, newest first. Every mutation updates [scripts] synchronously.
 */
class ScriptRepository(private val context: Context) {
    val scripts: StateFlow<List<Script>> get() = TODO()

    fun observe(id: String): Flow<Script?> = TODO()

    fun get(id: String): Script? = TODO()

    fun create(title: String = "", body: String = ""): Script = TODO()

    /** No-op when nothing changed, so it is safe to call on every keystroke debounce. */
    fun updateText(id: String, title: String, body: String): Unit = TODO()

    /** Removes the script and deletes its takes folder. */
    fun delete(id: String): Unit = TODO()

    /** A fresh, not yet existing .mp4 file in the script's takes folder. */
    fun newTakeFile(scriptId: String): File = TODO()

    /** Registers a finished recording as the script's next take number. */
    fun addTake(scriptId: String, file: File, durationMs: Long): Take = TODO()

    /** Removes the take and deletes its file. A copy already saved in the gallery is kept. */
    fun deleteTake(scriptId: String, takeId: String): Unit = TODO()

    fun markSavedToGallery(scriptId: String, takeId: String, galleryUri: String): Unit = TODO()

    fun takeFile(scriptId: String, take: Take): File = TODO()
}
