package com.clipforge.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
