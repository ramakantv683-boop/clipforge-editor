package com.clipforge.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun TextPanel(
    settings: Settings,
    selOv: String?,
    textTab: String,
    onTextTab: (String) -> Unit,
    animTab: String,
    onAnimTab: (String) -> Unit,
    animClock: Long,
    onAnimRestart: () -> Unit,
    totalMs: Long,
    newText: String,
    onNewText: (String) -> Unit,
    onAddText: (String, Float) -> Unit,
    updateOverlay: (String, (Overlay) -> Overlay) -> Unit,
    onDeleteOv: (String) -> Unit
) {
    val chosen = settings.overlays.firstOrNull { it.id == selOv && it.image.isEmpty() }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface2)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TabIcon("⌨️", textTab == "text", false) { onTextTab("text") }
            TabIcon("A", textTab == "anim", true) { onTextTab("anim") }
            TabIcon("⏱️", textTab == "time", false) { onTextTab("time") }
        }
        Spacer(Modifier.height(6.dp))

        if (textTab == "text") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 250.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newText,
                        onValueChange = { onNewText(it) },
                        label = { Text("Type a new text") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    GradientButton("Add") {
                        if (newText.isNotBlank()) {
                            onAddText(newText.trim(), 0.08f)
                            onNewText("")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (chosen != null) {
                    var editTxt by remember(chosen.id) { mutableStateOf(chosen.text) }
                    var sz by remember(chosen.id, chosen.size) { mutableStateOf(chosen.size) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = editTxt,
                            onValueChange = { editTxt = it },
                            label = { Text("Edit the selected text") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        GradientButton("Update") {
                            if (editTxt.isNotBlank()) {
                                updateOverlay(chosen.id) { it.copy(text = editTxt.trim()) }
                            }
                        }
                    }
                    Text(
                        "Size   (drag the text on the preview to move it)",
                        color = Theme.sub,
                        fontSize = 12.sp
                    )
                    Slider(
                        value = sz,
                        onValueChange = { sz = it },
                        valueRange = 0.03f..0.3f,
                        onValueChangeFinished = {
                            updateOverlay(chosen.id) { it.copy(size = sz) }
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Theme.accent,
                            activeTrackColor = Theme.accent
                        )
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (colr in textColors) {
                            val argb = colr.toArgb()
                            Box(
                                Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(colr)
                                    .border(
                                        if (chosen.color == argb) 3.dp else 1.dp,
                                        if (chosen.color == argb) Theme.accent else Theme.sub,
                                        CircleShape
                                    )
                                    .clickable {
                                        updateOverlay(chosen.id) { it.copy(color = argb) }
                                    }
                            )
                        }
                        Chip("Delete", false) { onDeleteOv(chosen.id) }
                    }
                } else {
                    Text(
                        "Add a text, or tap a text on the preview to edit it. Then open the A tab for animations.",
                        color = Theme.sub,
                        fontSize = 12.sp
                    )
                }
            }
        } else if (textTab == "anim") {
            if (chosen == null) {
                Text(
                    "First add a text in the keyboard tab (or tap a text on the preview). Then pick an animation here.",
                    color = Theme.sub,
                    fontSize = 12.sp
                )
            } else {
                val presets = when (animTab) {
                    "in" -> inPresets
                    "out" -> outPresets
                    else -> loopPresets
                }
                val currentId = when (animTab) {
                    "in" -> chosen.animIn
                    "out" -> chosen.animOut
                    else -> chosen.animLoop
                }
                val picked: (String) -> Unit = { id ->
                    updateOverlay(chosen.id) { o ->
                        when (animTab) {
                            "in" -> o.copy(animIn = id)
                            "out" -> o.copy(animOut = id)
                            else -> o.copy(animLoop = id)
                        }
                    }
                    onAnimRestart()
                }
                var spd by remember(chosen.id, chosen.animSpeed) {
                    mutableStateOf(chosen.animSpeed.toFloat())
                }
                val level = Math.round(spd)
                val cats = remember(animTab) { presets.groupBy { it.category } }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("IN", animTab == "in") { onAnimTab("in") }
                    Chip("OUT", animTab == "out") { onAnimTab("out") }
                    Chip("LOOP", animTab == "loop") { onAnimTab("loop") }
                }
                Text(
                    "Speed  " + level + " / 10   (" + speedWord(level) + ")   •   0 normal, 5 medium, 10 fastest",
                    color = Color.White,
                    fontSize = 12.sp
                )
                Slider(
                    value = spd,
                    onValueChange = { spd = it },
                    valueRange = 0f..10f,
                    steps = 9,
                    onValueChangeFinished = {
                        updateOverlay(chosen.id) { it.copy(animSpeed = Math.round(spd)) }
                        onAnimRestart()
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Theme.accent,
                        activeTrackColor = Theme.accent
                    )
                )
                Text(
                    "Selected: " + (animById[currentId]?.name ?: "None") +
                        "     (" + animTotalCount + " animations in total)",
                    color = Theme.sub,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(4.dp))
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .height(230.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item(key = "none") {
                        Chip("None (no animation)", currentId.isEmpty()) { picked("") }
                    }
                    for ((cat, list) in cats) {
                        item(key = "h:" + cat) {
                            Text(
                                cat.uppercase(),
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                        val rows = list.chunked(3)
                        items(rows, key = { r -> r[0].id }) { r ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (p in r) {
                                    AnimCard(p, animTab, p.id == currentId, animClock) {
                                        picked(p.id)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 250.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (chosen == null) {
                    Text("Select a text first (tap it on the preview).", color = Theme.sub, fontSize = 12.sp)
                } else {
                    val maxSec = maxOf(1f, totalMs / 1000f)
                    var st by remember(chosen.id, chosen.startMs) { mutableStateOf(chosen.startMs / 1000f) }
                    var du by remember(chosen.id, chosen.durMs) { mutableStateOf(chosen.durMs / 1000f) }
                    Text(
                        "Shows from " + String.format("%.1f", st) + " s",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Slider(
                        value = st.coerceIn(0f, maxSec),
                        onValueChange = { st = it },
                        valueRange = 0f..maxSec,
                        onValueChangeFinished = {
                            val ms = Math.round(st * 10f) * 100L
                            updateOverlay(chosen.id) { it.copy(startMs = ms) }
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Theme.accent,
                            activeTrackColor = Theme.accent
                        )
                    )
                    Text(
                        if (du < 0.1f) {
                            "Stays until the end of the video"
                        } else {
                            "Stays for " + String.format("%.1f", du) + " s"
                        },
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Slider(
                        value = du.coerceIn(0f, maxSec),
                        onValueChange = { du = it },
                        valueRange = 0f..maxSec,
                        onValueChangeFinished = {
                            val ms = Math.round(du * 10f) * 100L
                            updateOverlay(chosen.id) { it.copy(durMs = ms) }
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Theme.accent,
                            activeTrackColor = Theme.accent
                        )
                    )
                    Text(
                        "Total video length: " + String.format("%.1f", maxSec) + " s",
                        color = Theme.sub,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}
