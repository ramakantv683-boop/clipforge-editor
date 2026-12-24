package com.clipforge.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.ExoPlayer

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
        "Text" -> Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Theme.surface2)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    "✓",
                    color = Color.White,
                    fontSize = 22.sp,
                    modifier = Modifier
                        .clickable { onCloseTool() }
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
            TextPanel(
                settings, selOv, textTab, onTextTab, animTab, onAnimTab, animClock,
                onAnimRestart, totalMs, newText, onNewText, onAddOverlay,
                onUpdateOverlay, onDeleteOverlay
            )
        }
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
