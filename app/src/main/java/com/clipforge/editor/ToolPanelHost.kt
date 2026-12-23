package com.clipforge.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.SweepGradient
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.ExoPlayer

@Composable
private fun SubToolIcon(id: String, tint: Color, badgeColor: Color? = null) {
    val stroke = 2.2f
    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            when (id) {
                "sticker" -> {
                    drawCircle(tint, radius = w * 0.34f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(stroke))
                    drawCircle(tint, radius = w * 0.045f, center = Offset(w * 0.38f, h * 0.43f))
                    drawCircle(tint, radius = w * 0.045f, center = Offset(w * 0.62f, h * 0.43f))
                    val p = Path().apply {
                        moveTo(w * 0.35f, h * 0.56f)
                        quadraticTo(w * 0.5f, h * 0.69f, w * 0.65f, h * 0.56f)
                    }
                    drawPath(p, color = tint, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                "text" -> {
                    drawLine(tint, Offset(w * 0.22f, h * 0.24f), Offset(w * 0.78f, h * 0.24f), stroke * 1.15f, StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.5f, h * 0.24f), Offset(w * 0.5f, h * 0.78f), stroke * 1.15f, StrokeCap.Round)
                }
                "detail" -> {
                    val m = w * 0.22f
                    val l = w * 0.16f
                    drawLine(tint, Offset(m, m + l), Offset(m, m), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(m, m), Offset(m + l, m), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(w - m - l, m), Offset(w - m, m), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(w - m, m), Offset(w - m, m + l), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(m, h - m - l), Offset(m, h - m), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(m, h - m), Offset(m + l, h - m), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(w - m - l, h - m), Offset(w - m, h - m), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(w - m, h - m - l), Offset(w - m, h - m), stroke, StrokeCap.Round)
                    drawCircle(tint, radius = w * 0.11f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(stroke))
                }
                "doodle" -> {
                    val p = Path().apply {
                        moveTo(w * 0.22f, h * 0.62f)
                        lineTo(w * 0.36f, h * 0.34f)
                        lineTo(w * 0.48f, h * 0.64f)
                        lineTo(w * 0.62f, h * 0.36f)
                        lineTo(w * 0.74f, h * 0.58f)
                    }
                    drawPath(p, color = tint, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            if (badgeColor != null) {
                val bx = w * 0.78f
                val by = h * 0.76f
                val br = w * 0.16f
                drawCircle(badgeColor, radius = br, center = Offset(bx, by))
                drawLine(Color.White, Offset(bx - br * 0.45f, by), Offset(bx + br * 0.45f, by), 2f, StrokeCap.Round)
                drawLine(Color.White, Offset(bx, by - br * 0.45f), Offset(bx, by + br * 0.45f), 2f, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun InShotTextToolPanel(
    newText: String,
    onNewText: (String) -> Unit,
    onCloseTool: () -> Unit
) {
    var composerOpen by remember { mutableStateOf(false) }
    var draftText by remember(newText) { mutableStateOf(newText) }
    var selectedColor by remember { mutableStateOf(Color.White) }
    val greenPlus = Color(0xFF2ECC71)

    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF141414))
    ) {
        if (composerOpen) {
            // टेक्स्ट इनपुट बॉक्स (स्क्रीनशॉट 2 की तरह)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF262626))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = draftText,
                    onValueChange = {
                        draftText = it
                        onNewText(it)
                    },
                    textStyle = TextStyle(color = selectedColor, fontSize = 15.sp),
                    cursorBrush = SolidColor(greenPlus),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (draftText.isEmpty()) {
                            Text("T", color = Color(0xFF8E8E93), fontSize = 15.sp)
                        }
                        inner()
                    }
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF8E8E93))
                        .clickable {
                            draftText = ""
                            onNewText("")
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✕", color = Color(0xFF141414), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            // नीचे की टूल स्ट्रिप: ✕, कीबोर्ड, A, कलर व्हील, Aa, अलाइन, बॉर्डर, ✓
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1A1A1A))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "✕",
                    color = Color.White,
                    fontSize = 18.sp,
                    modifier = Modifier.clickable { composerOpen = false }
                )

                // कीबोर्ड आइकन
                Box(
                    Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF3A3A3C))
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                        .clickable { }
                ) {
                    Text("⌨", color = Color.White, fontSize = 14.sp)
                }

                // 'A' कलर आइकन
                Text(
                    "A",
                    color = selectedColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        selectedColor = if (selectedColor == Color.White) Color(0xFFFFEB3B) else Color.White
                    }
                )

                // कलर व्हील
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable { }
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val brush = SweepGradient(
                            center = Offset(size.width / 2f, size.height / 2f),
                            colors = listOf(
                                Color(0xFFFF2D55),
                                Color(0xFFFFCC00),
                                Color(0xFF34C759),
                                Color(0xFF007AFF),
                                Color(0xFFAF52DE),
                                Color(0xFFFF2D55)
                            )
                        )
                        drawCircle(brush = brush)
                    }
                }

                // 'Aa' फ़ॉन्ट आइकन
                Text(
                    "Aa",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { }
                )

                // अलाइनमेंट आइकन
                Canvas(Modifier.size(20.dp).clickable { }) {
                    val w = size.width
                    val h = size.height
                    drawLine(Color.White, Offset(w * 0.2f, h * 0.28f), Offset(w * 0.8f, h * 0.28f), 2f, StrokeCap.Round)
                    drawLine(Color.White, Offset(w * 0.2f, h * 0.5f), Offset(w * 0.6f, h * 0.5f), 2f, StrokeCap.Round)
                    drawLine(Color.White, Offset(w * 0.2f, h * 0.72f), Offset(w * 0.72f, h * 0.72f), 2f, StrokeCap.Round)
                }

                // बॉर्डर / लेबल आइकन
                Canvas(Modifier.size(20.dp).clickable { }) {
                    drawCircle(Color.White, radius = size.minDimension * 0.36f, center = Offset(size.width * 0.42f, size.height * 0.55f))
                    drawCircle(Color(0xFF8E8E93), radius = size.minDimension * 0.32f, center = Offset(size.width * 0.62f, size.height * 0.42f))
                }

                // दाएँ ✓ टिक
                Text(
                    "✓",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { composerOpen = false }
                )
            }
        } else {
            // मुख्य Text सब-टूल बार (स्क्रीनशॉट 1 की तरह, Captions और AI Speech के बिना)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        Modifier
                            .clickable { }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        SubToolIcon("sticker", greenPlus, badgeColor = greenPlus)
                        Spacer(Modifier.height(4.dp))
                        Text("Sticker", color = greenPlus, fontSize = 11.sp, fontStyle = FontStyle.Italic)
                    }

                    Column(
                        Modifier
                            .clickable { composerOpen = true }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        SubToolIcon("text", greenPlus, badgeColor = greenPlus)
                        Spacer(Modifier.height(4.dp))
                        Text("Text", color = greenPlus, fontSize = 11.sp, fontStyle = FontStyle.Italic)
                    }

                    Column(
                        Modifier
                            .clickable { }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        SubToolIcon("detail", greenPlus, badgeColor = greenPlus)
                        Spacer(Modifier.height(4.dp))
                        Text("Detail", color = greenPlus, fontSize = 11.sp, fontStyle = FontStyle.Italic)
                    }

                    Column(
                        Modifier
                            .clickable { }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        SubToolIcon("doodle", greenPlus, badgeColor = greenPlus)
                        Spacer(Modifier.height(4.dp))
                        Text("Doodle", color = greenPlus, fontSize = 11.sp, fontStyle = FontStyle.Italic)
                    }
                }

                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF222222))
                        .clickable { onCloseTool() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✓", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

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
        InShotTextToolPanel(
            newText = newText,
            onNewText = onNewText,
            onCloseTool = onCloseTool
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
