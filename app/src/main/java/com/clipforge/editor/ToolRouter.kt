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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.ExoPlayer

fun bgBrush(bg: String): Brush {
    val colors = bg.split(",").mapNotNull { s ->
        runCatching { Color(android.graphics.Color.parseColor(s)) }.getOrNull()
    }
    return when {
        colors.isEmpty() -> SolidColor(Color(0xFF1A1A1A))
        colors.size == 1 -> SolidColor(colors[0])
        else -> Brush.verticalGradient(colors)
    }
}

private val bgColorList = listOf(
    "#FFFFFF", "#CCCCCC", "#999999", "#666666", "#000000", "#FFCDD2",
    "#FF8A80", "#FF5252", "#FF1744", "#B71C1C", "#FFE0B2", "#FFD180",
    "#FF8A3D", "#FFEB3B", "#C6FF00", "#34C759", "#00796B", "#80D8FF",
    "#2196F3", "#1A237E", "#B388FF", "#7C4DFF", "#FF80AB", "#795548"
)

private val bgGradientList = listOf(
    "#C2D4FF,#EDEBEA", "#DCD5C6,#E3EDE3", "#C2D4FF,#DDF3CC",
    "#FF7EE2,#96D0F0", "#5EF0E8,#DDB0A8", "#DDF05E,#C8B0E0",
    "#FFBC9A,#8CE0A8", "#FF512F,#DD2476", "#1FA2FF,#12D8FA",
    "#232526,#414345", "#FDC830,#F37335", "#8E2DE2,#4A00E0"
)

@Composable
private fun BgTile(bg: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .background(bgBrush(bg))
            .border(if (selected) 3.dp else 0.dp, if (selected) Theme.accent else Color.Transparent)
            .clickable { onClick() }
    )
}

@Composable
private fun BackgroundPanel(
    settings: Settings,
    onSettings: (Settings) -> Unit,
    onClose: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface2)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(Modifier.fillMaxWidth()) {
            Chip("None", settings.bg.isEmpty()) { onSettings(settings.copy(bg = "")) }
            Spacer(Modifier.weight(1f))
            Text(
                "✓",
                color = Color.White,
                fontSize = 22.sp,
                modifier = Modifier.clickable { onClose() }.padding(8.dp)
            )
        }
        Text("COLOR", color = Theme.sub, fontSize = 11.sp)
        LazyRow(Modifier.padding(vertical = 6.dp)) {
            items(bgColorList) { c ->
                BgTile(c, settings.bg == c) { onSettings(settings.copy(bg = c)) }
            }
        }
        Text("GRADIENT", color = Theme.sub, fontSize = 11.sp)
        LazyRow(
            Modifier.padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(bgGradientList) { g ->
                BgTile(g, settings.bg == g) { onSettings(settings.copy(bg = g)) }
            }
        }
    }
}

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
    onPickPhoto: () -> Unit,
    onAddElement: (Element) -> Unit = {}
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
        "Background" -> BackgroundPanel(settings, onSettings, onCloseTool)
        "Volume" -> VolumePanel(cur, sel, currentIsVideo, exo, onUpdateClip)
        "Speed" -> SpeedPanel(cur, sel, currentIsVideo, onUpdateClip)
        "Elements" -> ElementsPanel(onTypingChange, onAddElement, onCloseTool)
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
