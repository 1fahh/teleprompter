package com.faah.recorder.camera

/**
 * A color grade applied on the GPU to both the preview and the recorded video.
 * Every field at its NATURAL value leaves the image untouched.
 *
 * exposure: stops, -1..1 (color *= 2^exposure)
 * contrast: 0.5..1.5 around mid grey
 * saturation: 0..2 (0 = black and white)
 * temperature: -1..1 (negative = cooler/blue, positive = warmer/orange)
 * tint: -1..1 (negative = magenta, positive = green)
 * fade: 0..0.3 (lifts the blacks)
 * vignette: 0..1 (darkens the corners)
 * splitTone: 0..1 (shadows toward teal, highlights toward orange)
 */
enum class LookId { NATURAL, VIVID, WARM, COOL, CINEMA, SOFT, RETRO, MONO }

data class Look(
    val id: LookId,
    val label: String,
    val exposure: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val fade: Float = 0f,
    val vignette: Float = 0f,
    val splitTone: Float = 0f,
) {
    /** Blends from NATURAL (t = 0) to this look (t = 1). */
    fun atIntensity(t: Float): Look {
        val k = t.coerceIn(0f, 1f)
        fun mix(from: Float, to: Float) = from + (to - from) * k
        return copy(
            exposure = mix(0f, exposure),
            contrast = mix(1f, contrast),
            saturation = mix(1f, saturation),
            temperature = mix(0f, temperature),
            tint = mix(0f, tint),
            fade = mix(0f, fade),
            vignette = mix(0f, vignette),
            splitTone = mix(0f, splitTone),
        )
    }
}

object Looks {
    val all: List<Look> = listOf(
        Look(LookId.NATURAL, "Natural"),
        Look(LookId.VIVID, "Vívido", exposure = 0.05f, contrast = 1.12f, saturation = 1.3f),
        Look(LookId.WARM, "Quente", temperature = 0.6f, tint = 0.1f, saturation = 1.05f),
        Look(LookId.COOL, "Frio", temperature = -0.5f, saturation = 0.95f),
        Look(LookId.CINEMA, "Cinema", contrast = 1.15f, saturation = 0.9f, fade = 0.04f, vignette = 0.35f, splitTone = 0.7f),
        Look(LookId.SOFT, "Suave", exposure = 0.08f, contrast = 0.9f, saturation = 0.92f, fade = 0.08f),
        Look(LookId.RETRO, "Retrô", contrast = 0.95f, saturation = 0.75f, temperature = 0.35f, fade = 0.12f, vignette = 0.4f),
        Look(LookId.MONO, "P&B", contrast = 1.2f, saturation = 0f, vignette = 0.25f),
    )

    private val byId = all.associateBy { it.id }

    operator fun get(id: LookId): Look = byId.getValue(id)
}
