package com.clipforge.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

var lookTarget by mutableStateOf<String?>(null)

fun lookClip(o: Overlay): Clip =
    Clip(
        id = o.id,
        file = o.image,
        startMs = 0L,
        endMs = 0L,
        opacity = o.opacity,
        mask = o.mask
    )

@Composable
fun LookTargetPanel(
    cur: Clip?,
    selOv: String?,
    settings: Settings,
    updateClip: (String, (Clip) -> Clip) -> Unit,
    updateOverlay: (String, (Overlay) -> Overlay) -> Unit,
    panel: @Composable (Clip?, (String, (Clip) -> Clip) -> Unit) -> Unit
) {
    val pip = settings.overlays.firstOrNull { it.id == selOv && it.image.isNotEmpty() }
    val target = if (pip != null) lookClip(pip) else cur
    val update: (String, (Clip) -> Clip) -> Unit =
        if (pip == null) {
            updateClip
        } else {
            { _, change ->
                updateOverlay(pip.id) { o ->
                    val c = change(lookClip(o))
                    o.copy(opacity = c.opacity, mask = c.mask)
                }
            }
        }
    SideEffect { lookTarget = target?.id }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF262626))
    ) {
        Text(
            if (pip != null) "PIP par lagega" else "Main video par lagega",
            color = Color(0xFF8E8E93),
            fontSize = 11.sp,
            modifier = Modifier.padding(start = 12.dp, top = 4.dp)
        )
        key(target?.id) {
            panel(target, update)
        }
    }
}
