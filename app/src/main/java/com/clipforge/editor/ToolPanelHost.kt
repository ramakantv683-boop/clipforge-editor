package com.clipforge.editor

import androidx.compose.runtime.Composable
import androidx.media3.exoplayer.ExoPlayer

@Composable
fun ToolPanelHost(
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
    if (activeTool == "Text") {
        TextPanel(
            settings,
            selOv,
            textTab,
            onTextTab,
            animTab,
            onAnimTab,
            animClock,
            onAnimRestart,
            totalMs,
            newText,
            onNewText,
            onAddOverlay,
            onUpdateOverlay,
            onDeleteOverlay
        )
    }
    if (activeTool == "Effects") {
        EffectsPanel(cur, sel, onUpdateClip)
    }
    if (activeTool == "Move") {
        MovePanel(cur, sel, clipCount, onMoveClip)
    }
    if (activeTool == "Time") {
        TimePanel(cur, sel, currentIsVideo, onUpdateClip)
    }
    if (activeTool == "Filter") {
        FilterPanel(cur, sel, onUpdateClip, onApplyFilterAll)
    }
    if (activeTool == "Overlay") {
        OverlayPanel(settings, selOv, onPickPhoto, onUpdateOverlay, onDeleteOverlay)
    }
    if (activeTool == "Sticker") {
        StickerPanel(settings, selOv, onAddOverlay, onUpdateOverlay, onDeleteOverlay)
    }
    if (activeTool == "Music") {
        MusicPanel(hasMusic, settings, musicPlayer, onPickMusic, onSettings)
    }
    if (activeTool == "Crop") {
        CropPanel(cur, sel, onUpdateClip)
    }
    if (activeTool == "Canvas") {
        CanvasPanel(settings.canvas) { opt -> onSettings(settings.copy(canvas = opt)) }
    }
    if (activeTool == "Delete") {
        DeletePanel(cur, sel, onRemoveClip, onCloseTool)
    }
    if (activeTool == "Trim") {
        TrimPanel(cur, sel, currentIsVideo, dur, exo, onUpdateClip)
    }
}
