package com.faah.recorder.data

import android.content.Context
import android.os.Environment
import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.random.Random

/**
 * Scripts and their takes, persisted as JSON in filesDir/scripts.json (android.util.AtomicFile,
 * written off the main thread in order). Recordings live in
 * (getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: filesDir/Movies)/takes/<scriptId>/.
 * [scripts] is sorted by updatedAt, newest first. Every mutation updates [scripts] synchronously.
 */
class ScriptRepository(private val context: Context) {
    private val file = AtomicFile(File(context.filesDir, FILE_NAME))
    private val state = MutableStateFlow(readFile())

    // One coroutine at a time, so snapshots land on disk in the order they were taken.
    private val writer = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    val scripts: StateFlow<List<Script>> get() = state

    fun observe(id: String): Flow<Script?> =
        scripts.map { list -> list.find { it.id == id } }.distinctUntilChanged()

    fun get(id: String): Script? = state.value.find { it.id == id }

    fun create(title: String = "", body: String = ""): Script {
        val now = System.currentTimeMillis()
        val script = Script(
            id = UUID.randomUUID().toString(),
            title = title,
            body = body,
            createdAt = now,
            updatedAt = now,
        )
        commit { it + script }
        return script
    }

    /** No-op when nothing changed, so it is safe to call on every keystroke debounce. */
    fun updateText(id: String, title: String, body: String) {
        val current = get(id) ?: return
        if (current.title == title && current.body == body) return
        val now = System.currentTimeMillis()
        commit { list ->
            list.map { if (it.id == id) it.copy(title = title, body = body, updatedAt = now) else it }
        }
    }

    /** A new script with the same text and no takes, titled "<title> (cópia)". */
    fun duplicate(id: String): Script? {
        val source = get(id) ?: return null
        return create(title = "${source.displayTitle} (cópia)", body = source.body)
    }

    /** Removes the script and deletes its takes folder. */
    fun delete(id: String) {
        if (get(id) == null) return
        commit { list -> list.filterNot { it.id == id } }
        writer.launch { takesDir(id).deleteRecursively() }
    }

    /** A fresh, not yet existing file in the script's takes folder: .mp4 for video, .m4a for voice. */
    fun newTakeFile(scriptId: String, kind: TakeKind = TakeKind.VIDEO): File {
        val dir = takesDir(scriptId).apply { mkdirs() }
        val stamp = LocalDateTime.now().format(STAMP)
        val extension = if (kind == TakeKind.AUDIO) "m4a" else "mp4"
        var candidate: File
        do {
            candidate = File(dir, "take_${stamp}_${"%04x".format(Random.nextInt(0x10000))}.$extension")
        } while (candidate.exists())
        return candidate
    }

    /** Registers a finished recording as the script's next take number. */
    fun addTake(scriptId: String, file: File, durationMs: Long, kind: TakeKind = TakeKind.VIDEO): Take {
        val script = checkNotNull(get(scriptId)) { "Roteiro $scriptId não existe" }
        val now = System.currentTimeMillis()
        val take = Take(
            id = UUID.randomUUID().toString(),
            number = script.nextTakeNumber,
            fileName = file.name,
            createdAt = now,
            durationMs = durationMs,
            sizeBytes = file.length(),
            kind = kind,
        )
        commit { list ->
            list.map { if (it.id == scriptId) it.copy(takes = it.takes + take, updatedAt = now) else it }
        }
        return take
    }

    /** Removes the take and deletes its file. A copy already saved in the gallery is kept. */
    fun deleteTake(scriptId: String, takeId: String) {
        val take = get(scriptId)?.takes?.find { it.id == takeId } ?: return
        commit { list ->
            list.map { if (it.id == scriptId) it.copy(takes = it.takes.filterNot { t -> t.id == takeId }) else it }
        }
        writer.launch { takeFile(scriptId, take).delete() }
    }

    fun markSavedToGallery(scriptId: String, takeId: String, galleryUri: String) {
        commit { list ->
            list.map { script ->
                if (script.id != scriptId) script
                else script.copy(
                    takes = script.takes.map { if (it.id == takeId) it.copy(galleryUri = galleryUri) else it },
                )
            }
        }
    }

    /** Blank or null goes back to the default "Take N". The gallery copy keeps the name it was saved with. */
    fun renameTake(scriptId: String, takeId: String, name: String?) {
        val clean = name?.trim()?.takeIf { it.isNotEmpty() }
        commit { list ->
            list.map { script ->
                if (script.id != scriptId) script
                else script.copy(takes = script.takes.map { if (it.id == takeId) it.copy(name = clean) else it })
            }
        }
    }

    fun takeFile(scriptId: String, take: Take): File = File(takesDir(scriptId), take.fileName)

    private fun commit(transform: (List<Script>) -> List<Script>) {
        val snapshot = state.updateAndGet { transform(it).sortedByDescending(Script::updatedAt) }
        writer.launch { writeFile(snapshot) }
    }

    private fun takesDir(scriptId: String): File {
        val movies = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: File(context.filesDir, "Movies")
        return File(movies, "takes/$scriptId")
    }

    private fun readFile(): List<Script> {
        val text = try {
            String(file.readFully(), Charsets.UTF_8)
        } catch (e: IOException) {
            return emptyList()
        }
        return try {
            val array = JSONObject(text).getJSONArray("scripts")
            List(array.length()) { array.getJSONObject(it).toScript() }.sortedByDescending(Script::updatedAt)
        } catch (e: JSONException) {
            Log.w(TAG, "scripts.json ilegível, começando vazio", e)
            emptyList()
        }
    }

    private fun writeFile(scripts: List<Script>) {
        val out = try {
            file.startWrite()
        } catch (e: IOException) {
            Log.w(TAG, "Não foi possível abrir scripts.json para escrita", e)
            return
        }
        try {
            out.write(encode(scripts).toByteArray(Charsets.UTF_8))
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            Log.w(TAG, "Falha ao salvar scripts.json", e)
        }
    }

    private fun encode(scripts: List<Script>): String = JSONObject()
        .put("version", VERSION)
        .put("scripts", JSONArray(scripts.map { it.toJson() }))
        .toString()

    private companion object {
        const val TAG = "ScriptRepository"
        const val FILE_NAME = "scripts.json"
        const val VERSION = 1
        val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    }
}

private fun Script.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("title", title)
    .put("body", body)
    .put("createdAt", createdAt)
    .put("updatedAt", updatedAt)
    .put("takes", JSONArray(takes.map { it.toJson() }))

private fun Take.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("number", number)
    .put("fileName", fileName)
    .put("createdAt", createdAt)
    .put("durationMs", durationMs)
    .put("sizeBytes", sizeBytes)
    .put("kind", kind.name)
    .apply {
        galleryUri?.let { put("galleryUri", it) }
        name?.let { put("name", it) }
    }

private fun JSONObject.toScript(): Script = Script(
    id = getString("id"),
    title = optString("title"),
    body = optString("body"),
    createdAt = optLong("createdAt"),
    updatedAt = optLong("updatedAt"),
    takes = optJSONArray("takes")?.let { array ->
        List(array.length()) { array.getJSONObject(it).toTake() }
    }.orEmpty(),
)

private fun JSONObject.toTake(): Take = Take(
    id = getString("id"),
    number = optInt("number"),
    fileName = getString("fileName"),
    createdAt = optLong("createdAt"),
    durationMs = optLong("durationMs"),
    sizeBytes = optLong("sizeBytes"),
    galleryUri = if (isNull("galleryUri")) null else getString("galleryUri"),
    name = if (isNull("name")) null else getString("name"),
    // A missing or unknown kind is an old video take.
    kind = optString("kind").let { stored -> TakeKind.entries.firstOrNull { it.name == stored } ?: TakeKind.VIDEO },
)
