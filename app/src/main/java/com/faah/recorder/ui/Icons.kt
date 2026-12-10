package com.faah.recorder.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.R as L

/** Lucide stroke icons (the prototype's icon set). Add entries here; drawable names are lucide_ic_<kebab_name>. */
object Ic {
    val Play = L.drawable.lucide_ic_play
    val Pause = L.drawable.lucide_ic_pause
    val Close = L.drawable.lucide_ic_x
    val Back = L.drawable.lucide_ic_chevron_left
    val Plus = L.drawable.lucide_ic_plus
    val Minus = L.drawable.lucide_ic_minus
    val Trash = L.drawable.lucide_ic_trash_2
    val Share = L.drawable.lucide_ic_share
    val Download = L.drawable.lucide_ic_download
    val Check = L.drawable.lucide_ic_check
    val Sliders = L.drawable.lucide_ic_sliders_horizontal
    val Move = L.drawable.lucide_ic_move
    val Video = L.drawable.lucide_ic_video
    val Camera = L.drawable.lucide_ic_camera
    val Mic = L.drawable.lucide_ic_mic
    val Clock = L.drawable.lucide_ic_clock
    val Text = L.drawable.lucide_ic_type
    val Rotate = L.drawable.lucide_ic_rotate_ccw
    val Landscape = L.drawable.lucide_ic_rectangle_horizontal
    val Lines = L.drawable.lucide_ic_text_align_start
    val Search = L.drawable.lucide_ic_search
    val Settings = L.drawable.lucide_ic_settings
    val Copy = L.drawable.lucide_ic_copy
    val Rename = L.drawable.lucide_ic_pencil
}

@Composable
fun LucideIcon(
    @DrawableRes icon: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = LocalContentColor.current,
) {
    Icon(painterResource(icon), contentDescription, modifier.size(size), tint = tint)
}
