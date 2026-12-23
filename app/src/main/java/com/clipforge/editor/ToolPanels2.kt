package com.clipforge.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.ExoPlayer

@Composable
fun MusicPanel(
    hasMusic: Boolean,
    settings: Settings,
    musicPlayer: ExoPlayer,
    onPick: () -> Unit,
    onSettings: (Settings) -> Unit
) {
    var vol by remember(settings.musicVolume) { mutableStateOf(settings.musicVolume) }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface2)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (!hasMusic) {
            Text(
                "Add one background song for the whole video. It repeats if it is shorter than the video.",
                color = Color.White,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(8.dp))
            GradientButton("Add music from phone") { onPick() }
        } else {
            Text("Music: " + settings.musicName, color = Color.White, fontSize = 13.sp)
            Text("Volume " + (vol * 100).toInt() + "%", color = Theme.sub, fontSize = 12.sp)
            Slider(
                value = vol,
                onValueChange = {
                    vol = it
                    musicPlayer.volume = it
                },
                onValueChangeFinished = {
                    onSettings(settings.copy(musicVolume = vol))
                },
                colors = SliderDefaults.colors(
                    thumbColor = Theme.accent,
                    activeTrackColor = Theme.accent
                )
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Chip(
                    if (settings.muteOriginal) "Video sound: OFF" else "Video sound: ON",
                    settings.muteOriginal
                ) {
                    onSettings(settings.copy(muteOriginal = !settings.muteOriginal))
                }
                Chip("Remove music", false) {
                    onSettings(settings.copy(musicFile = "", musicName = ""))
                }
            }
        }
    }
}

@Composable
fun StickerPanel(
    settings: Settings,
    selOv: String?,
    onAddEmoji: (String, Float) -> Unit,
    updateOverlay: (String, (Overlay) -> Overlay) -> Unit,
    onDeleteOv: (String) -> Unit
) {
    val chosen = settings.overlays.firstOrNull { it.id == selOv && it.image.isEmpty() }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface2)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text("Tap an emoji to add it to the video.", color = Color.White, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(emojiList) { e ->
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Theme.surface)
                        .clickable { onAddEmoji(e, 0.14f) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(e, fontSize = 26.sp)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (chosen != null) {
            var sz by remember(chosen.id, chosen.size) { mutableStateOf(chosen.size) }
            Text(
                "Selected: " + chosen.text + "   (drag it on the preview to move)",
                color = Color.White,
                fontSize = 13.sp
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
            Chip("Delete", false) { onDeleteOv(chosen.id) }
        } else {
            Text(
                "Tap an item on the preview to edit it, or drag it to move it.",
                color = Theme.sub,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
fun OverlayPanel(
    settings: Settings,
    selOv: String?,
    onPickPhoto: () -> Unit,
    updateOverlay: (String, (Overlay) -> Overlay) -> Unit,
    onDeleteOv: (String) -> Unit
) {
    val chosenImg = settings.overlays.firstOrNull { it.id == selOv && it.image.isNotEmpty() }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface2)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            "Add a photo on top of the video (logo, picture-in-picture). Drag it on the preview to move it.",
            color = Color.White,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(8.dp))
        GradientButton("Add photo from phone") { onPickPhoto() }
        if (chosenImg != null) {
            var osz by remember(chosenImg.id, chosenImg.size) { mutableStateOf(chosenImg.size) }
            Spacer(Modifier.height(8.dp))
            Text("Size " + (osz * 100).toInt() + "%", color = Theme.sub, fontSize = 12.sp)
            Slider(
                value = osz,
                onValueChange = { osz = it },
                valueRange = 0.1f..0.95f,
                onValueChangeFinished = {
                    updateOverlay(chosenImg.id) { it.copy(size = osz) }
                },
                colors = SliderDefaults.colors(
                    thumbColor = Theme.accent,
                    activeTrackColor = Theme.accent
                )
            )
            if (chosenImg.video.isNotEmpty()) {
                var pvol by remember(chosenImg.id, chosenImg.vol) {
                    mutableStateOf(chosenImg.vol.coerceIn(0f, 1f))
                }
                Text("PIP Volume " + (pvol * 100).toInt() + "%", color = Theme.sub, fontSize = 12.sp)
                Slider(
                    value = pvol,
                    onValueChange = { pvol = it },
                    valueRange = 0f..1f,
                    onValueChangeFinished = {
                        updateOverlay(chosenImg.id) { it.copy(vol = pvol) }
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Theme.accent,
                        activeTrackColor = Theme.accent
                    )
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip(
                        if (pvol <= 0.001f) "Muted" else "Mute",
                        pvol <= 0.001f
                    ) {
                        val nextVol = if (pvol <= 0.001f) 1f else 0f
                        pvol = nextVol
                        updateOverlay(chosenImg.id) { it.copy(vol = nextVol) }
                    }
                    Chip("Delete this PIP", false) { onDeleteOv(chosenImg.id) }
                }
            } else {
                Chip("Delete this photo", false) { onDeleteOv(chosenImg.id) }
            }
        } else {
            Spacer(Modifier.height(6.dp))
            Text(
                "Tap a photo on the preview to change its size or delete it.",
                color = Theme.sub,
                fontSize = 12.sp
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrimPanel(
    cur: Clip?,
    sel: Int,
    currentIsVideo: Boolean,
    dur: Long,
    exo: ExoPlayer,
    updateClip: (String, (Clip) -> Clip) -> Unit
) {
    val startMs0 = cur?.startMs ?: 0L
    val endMs0 = if (cur != null && cur.endMs > 0) cur.endMs else dur
    var range by remember(cur?.id, dur, startMs0, endMs0) {
        val a = if (dur > 0) (startMs0.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
        val b = if (dur > 0) (endMs0.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 1f
        mutableStateOf(a..b)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface2)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (cur != null && currentIsVideo && dur > 0) {
            val sMs = (range.start * dur).toLong()
            val eMs = (range.endInclusive * dur).toLong()
            Text(
                "Trim clip " + (sel + 1) + ": " + fmtTime(sMs) + " - " + fmtTime(eMs) +
                    "   (length " + fmtTime(eMs - sMs) + ")",
                color = Color.White,
                fontSize = 13.sp
            )
            RangeSlider(
                value = range,
                onValueChange = { range = it },
                onValueChangeFinished = {
                    var s = (range.start * dur).toLong()
                    var e = (range.endInclusive * dur).toLong()
                    if (e - s < 500) {
                        e = minOf(dur, s + 500)
                        if (e - s < 500) s = maxOf(0L, e - 500)
                    }
                    val full = s <= 0L && e >= dur
                    updateClip(cur.id) {
                        it.copy(
                            startMs = if (full) 0L else s,
                            endMs = if (full) 0L else e
                        )
                    }
                    exo.seekTo(s)
                },
                colors = SliderDefaults.colors(
                    thumbColor = Theme.accent,
                    activeTrackColor = Theme.accent
                )
            )
            GradientButton("Reset") {
                updateClip(cur.id) { it.copy(startMs = 0L, endMs = 0L) }
                range = 0f..1f
                exo.seekTo(0)
            }
        } else {
            Text("Select a video clip to trim it.", color = Theme.sub, fontSize = 13.sp)
        }
    }
}
