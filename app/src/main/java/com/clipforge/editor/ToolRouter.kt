package com.clipforge.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.ExoPlayer

@Composable
private fun VolumePanel(
    cur: Clip?,
    sel: Int,
    currentIsVideo: Boolean,
    exo: ExoPlayer,
    updateClip: (String, (Clip) -> Clip) -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface2)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (cur != null && currentIsVideo) {
            var vol by remember(cur.id, cur.volume) { mutableStateOf(cur.volume) }
            Text(
                "Clip " + (sel + 1) + " ki awaaz: " + Math.round(vol * 100) + "%",
                color = Color.White,
                fontSize = 13.sp
            )
            Slider(
                value = vol,
                onValueChange = {
                    vol = it
                    exo.volume = it
                },
                valueRange = 0f..1f,
                onValueChangeFinished = {
                    updateClip(cur.id) { it.copy(volume = vol) }
                },
                colors = SliderDefaults.colors(
                    thumbColor = Theme.accent,
                    activeTrackColor = Theme.accent
                )
            )
        } else {
            Text("Pehle koi video clip chuno.", color = Theme.sub, fontSize = 13.sp)
        }
    }
}

@Composable
private fun SpeedPanel(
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
        if (cur != null && currentIsVideo) {
            Text(
                "Clip " + (sel + 1) + " ki speed: " + cur.speed + "x",
                color = Color.White,
                fontSize = 13.sp
            )
            LazyRow(
                Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(listOf(0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f, 3f, 4f)) { s ->
                    Chip(s.toString() + "x", cur.speed == s) {
                        if (cur.speed != s) updateClip(cur.id) { it.copy(speed = s) }
                    }
                }
            }
        } else {
            Text("Pehle koi video clip chuno.", color = Theme.sub, fontSize = 13.sp)
        }
    }
}

@Composable
fun ToolRouter(
    activeTool: String?,
    cur: Clip?,
    sel: Int,
    clipCount: Int,
    currentIsVideo: Boolean,
    dur: Long,
    exo: ExoPlayer,
    musicPlayer: ExoPlayer,
    hasMusic: Boolean,
    settings: Settings,
    selOv: String?,
    textTab: String,
    animTab: String,
    animClock: Long,
    totalMs: Long,
    newText: String,
    onTextTab: (String) -> Unit,
    onAnimTab: (String) -> Unit,
    onAnimRestart: () -> Unit,
    onNewText: (String) -> Unit,
    onTypingChange: (Boolean) -> Unit,
    onAddOverlay: (String, Float) -> Unit,
    onUpdateOverlay: (String, (Overlay) -> Overlay) -> Unit,
    onDeleteOverlay: (String) -> Unit,
    onUpdateClip: (String, (Clip) -> Clip) -> Unit,
    onMoveClip: (Int) -> Unit,
    onApplyFilterAll: (String) -> Unit,
    onSettings: (Settings) -> Unit,
    onRemoveClip: () -> Unit,
    onCloseTool: () -> Unit,
    onPickMusic: () -> Unit,
    onPickPhoto: () -> Unit
) {
    when (activeTool) {
        "Text" -> CompositionLocalProvider(
            LocalTextAnim provides TextAnimCtx(
                animTab, animClock, onTextTab, onAnimTab, onAnimRestart
            )
        ) {
            ToolPanelHost(
                activeTool, cur, sel, clipCount, currentIsVideo, dur, exo, musicPlayer,
                hasMusic, settings, selOv, textTab, animTab, animClock, totalMs, newText,
                onTextTab, onAnimTab, onAnimRestart, onNewText, onTypingChange,
                onAddOverlay, onUpdateOverlay, onDeleteOverlay, onUpdateClip, onMoveClip,
                onApplyFilterAll, onSettings, onRemoveClip, onCloseTool, onPickMusic,
                onPickPhoto
            )
        }
        "Volume" -> VolumePanel(cur, sel, currentIsVideo, exo, onUpdateClip)
        "Speed" -> SpeedPanel(cur, sel, currentIsVideo, onUpdateClip)
        "Music" -> MusicPanel(hasMusic, settings, musicPlayer, onPickMusic, onSettings)
        "Sticker" -> StickerPanel(settings, selOv, onAddOverlay, onUpdateOverlay, onDeleteOverlay)
        "Overlay" -> OverlayPanel(settings, selOv, onPickPhoto, onUpdateOverlay, onDeleteOverlay)
        "Effects" -> EffectsPanel(cur, sel, onUpdateClip)
        "Filter" -> FilterPanel(cur, sel, onUpdateClip, onApplyFilterAll)
        "Canvas" -> CanvasPanel(settings.canvas) { c -> onSettings(settings.copy(canvas = c)) }
        "Crop" -> CropPanel(cur, sel, onUpdateClip)
        "Trim" -> TrimPanel(cur, sel, currentIsVideo, dur, exo, onUpdateClip)
        "Delete" -> DeletePanel(cur, sel, onRemoveClip, onCloseTool)
        "Move" -> MovePanel(cur, sel, clipCount, onMoveClip)
        "Time" -> TimePanel(cur, sel, currentIsVideo, onUpdateClip)
    }
}
