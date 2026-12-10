package com.faah.recorder.data

enum class TakeKind { VIDEO, AUDIO }

/**
 * A recording of one script, video or voice only. [number] is stable: deleting Take 2 never renames Take 3.
 * [name] is the user's own name; null or blank falls back to "Take N" through [label].
 */
data class Take(
    val id: String,
    val number: Int,
    val fileName: String,
    val createdAt: Long,
    val durationMs: Long,
    val sizeBytes: Long,
    val galleryUri: String? = null,
    val name: String? = null,
    val kind: TakeKind = TakeKind.VIDEO,
) {
    val label: String get() = name?.takeIf { it.isNotBlank() } ?: "Take $number"
    val isInGallery: Boolean get() = galleryUri != null
    val isAudio: Boolean get() = kind == TakeKind.AUDIO
}

/** [takes] is ordered oldest first. */
data class Script(
    val id: String,
    val title: String,
    val body: String,
    val createdAt: Long,
    val updatedAt: Long,
    val takes: List<Take> = emptyList(),
) {
    val wordCount: Int get() = countWords(body)
    val displayTitle: String
        get() = title.ifBlank {
            body.lineSequence().map(String::trim).firstOrNull { it.isNotEmpty() }?.take(48) ?: "Sem título"
        }
    val nextTakeNumber: Int get() = (takes.maxOfOrNull { it.number } ?: 0) + 1
}

private val WORD = Regex("\\S+")

fun countWords(text: String): Int = WORD.findAll(text).count()

fun estimateDurationMs(words: Int, wpm: Int): Long = if (wpm <= 0) 0 else words * 60_000L / wpm

fun formatClock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
