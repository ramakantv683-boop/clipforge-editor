package com.clipforge.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun EffectsPanel(cur: Clip?, sel: Int, updateClip: (String, (Clip) -> Clip) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface2)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (cur != null) {
            Text("Effects for clip " + (sel + 1), color = Color.White, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Chip("Flip left-right", cur.flipH) {
                    updateClip(cur.id) { it.copy(flipH = !it.flipH) }
                }
                Chip("Flip up-down", cur.flipV) {
                    updateClip(cur.id) { it.copy(flipV = !it.flipV) }
                }
            }
        } else {
            Text("Select a clip first.", color = Theme.sub, fontSize = 13.sp)
        }
    }
}

@Composable
fun MovePanel(cur: Clip?, sel: Int, count: Int, onMove: (Int) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface2)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (cur != null && count > 1) {
            Text(
                "Move clip " + (sel + 1) + " of " + count + " in the timeline",
                color = Color.White,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Chip("◀ Left", false) { onMove(-1) }
                Chip("Right ▶", false) { onMove(1) }
            }
        } else {
            Text("Add at least two clips to move them.", color = Theme.sub, fontSize = 13.sp)
        }
    }
}

@Composable
fun TimePanel(
    cur: Clip?,
    sel: Int,
    currentIsVideo: Boolean,
    updateClip: (String, (Clip) -> Clip) -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface2)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (cur != null && !currentIsVideo) {
            var secs by remember(cur.id, cur.photoMs) { mutableStateOf(cur.photoMs / 1000f) }
            Text(
                "Photo " + (sel + 1) + " is shown for " + String.format("%.1f", secs) + " seconds",
                color = Color.White,
                fontSize = 13.sp
            )
            Slider(
                value = secs,
                onValueChange = { secs = it },
                valueRange = 1f..10f,
                onValueChangeFinished = {
                    val ms = Math.round(secs * 10f) * 100L
                    updateClip(cur.id) { it.copy(photoMs = ms) }
                },
                colors = SliderDefaults.colors(
                    thumbColor = Theme.accent,
                    activeTrackColor = Theme.accent
                )
            )
        } else {
            Text(
                "Select a photo clip to set how long it is shown. (A video's length is set with Trim.)",
                color = Theme.sub,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
fun FilterPanel(
    cur: Clip?,
    sel: Int,
    updateClip: (String, (Clip) -> Clip) -> Unit,
    onApplyAll: (String) -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface2)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (cur != null) {
            Text("Filter for clip " + (sel + 1), color = Color.White, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filterOptions) { f ->
                    Chip(f.first, cur.filter == f.second) {
                        if (cur.filter != f.second) {
                            updateClip(cur.id) { it.copy(filter = f.second) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Chip("Apply this filter to all clips", false) {
                onApplyAll(cur.filter)
            }
        } else {
            Text("Select a clip first.", color = Theme.sub, fontSize = 13.sp)
        }
    }
}

@Composable
fun CropPanel(cur: Clip?, sel: Int, updateClip: (String, (Clip) -> Clip) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface2)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (cur != null) {
            Text(
                "Clip " + (sel + 1) + ": Fit shows the whole picture (black bars may appear). " +
                    "Fill zooms in to cover the canvas and cuts the edges.",
                color = Color.White,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Chip("Fit", !cur.fill) {
                    if (cur.fill) updateClip(cur.id) { it.copy(fill = false) }
                }
                Chip("Fill", cur.fill) {
                    if (!cur.fill) updateClip(cur.id) { it.copy(fill = true) }
                }
            }
        } else {
            Text("Select a clip first.", color = Theme.sub, fontSize = 13.sp)
        }
    }
}

@Composable
fun CanvasPanel(canvas: String, onPick: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface2)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            "Canvas (shape of the final video). Empty space is shown as black bars.",
            color = Color.White,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(canvasOptions) { opt ->
                Chip(opt, opt == canvas) {
                    if (opt != canvas) onPick(opt)
                }
            }
        }
    }
}

@Composable
fun DeletePanel(cur: Clip?, sel: Int, onRemove: () -> Unit, onCancel: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface2)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (cur != null) {
            Text(
                "Remove clip " + (sel + 1) + " from the timeline? (The original file stays in the project folder.)",
                color = Color.White,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GradientButton("Remove") { onRemove() }
                Chip("Cancel", false) { onCancel() }
            }
        } else {
            Text("There is no clip to remove.", color = Theme.sub, fontSize = 13.sp)
        }
    }
}
