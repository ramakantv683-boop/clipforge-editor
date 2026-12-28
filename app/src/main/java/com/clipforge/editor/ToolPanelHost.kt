package com.clipforge.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.ExoPlayer

private val selectedTextActions = listOf(
    "edit" to "Edit",
    "split" to "Split",
    "delete" to "Delete",
    "add_speech" to "Add Speech",
    "batch_edit" to "Batch Edit",
    "tracking" to "Tracking",
    "move_here" to "Move Here",
    "edit_tracks" to "Edit Tracks",
    "copy" to "Copy",
    "duplicate" to "Duplicate",
    "ease" to "Ease"
)

private fun DrawScope.drawTextActionIcon(id: String, color: Color) {
    val w = size.width
    val h = size.height
    val stroke = Stroke(width = w * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val thin = Stroke(width = w * 0.065f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    when (id) {
        "edit" -> {
            drawLine(color, Offset(w * 0.28f, h * 0.72f), Offset(w * 0.72f, h * 0.28f), stroke.width * 1.3f, StrokeCap.Round)
        }
        "split" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.20f, h * 0.28f),
                size = Size(w * 0.22f, h * 0.44f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
            )
            drawLine(color, Offset(w * 0.50f, h * 0.18f), Offset(w * 0.50f, h * 0.82f), stroke.width, StrokeCap.Round)
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.58f, h * 0.28f),
                size = Size(w * 0.22f, h * 0.44f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
            )
        }
        "delete" -> {
            drawLine(color, Offset(w * 0.26f, h * 0.28f), Offset(w * 0.74f, h * 0.28f), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.40f, h * 0.20f), Offset(w * 0.60f, h * 0.20f), stroke.width, StrokeCap.Round)
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.31f, h * 0.34f),
                size = Size(w * 0.38f, h * 0.44f),
                cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
            )
        }
        "add_speech" -> {
            drawCircle(color, radius = w * 0.11f, center = Offset(w * 0.42f, h * 0.32f), style = thin)
            val arc = Path().apply {
                moveTo(w * 0.24f, h * 0.72f)
                quadraticTo(w * 0.24f, h * 0.50f, w * 0.42f, h * 0.50f)
                quadraticTo(w * 0.60f, h * 0.50f, w * 0.60f, h * 0.72f)
            }
            drawPath(arc, color = color, style = thin)
            drawLine(color, Offset(w * 0.65f, h * 0.56f), Offset(w * 0.65f, h * 0.72f), thin.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.74f, h * 0.48f), Offset(w * 0.74f, h * 0.76f), thin.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.83f, h * 0.58f), Offset(w * 0.83f, h * 0.70f), thin.width, StrokeCap.Round)
        }
        "batch_edit" -> {
            drawLine(color, Offset(w * 0.24f, h * 0.34f), Offset(w * 0.66f, h * 0.34f), thin.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.24f, h * 0.52f), Offset(w * 0.54f, h * 0.52f), thin.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.24f, h * 0.70f), Offset(w * 0.74f, h * 0.70f), thin.width, StrokeCap.Round)
        }
        "tracking" -> {
            drawCircle(color, radius = w * 0.22f, center = Offset(w * 0.5f, h * 0.5f), style = thin)
            drawCircle(color, radius = w * 0.06f, center = Offset(w * 0.5f, h * 0.5f))
            drawLine(color, Offset(w * 0.5f, h * 0.18f), Offset(w * 0.5f, h * 0.28f), thin.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.5f, h * 0.72f), Offset(w * 0.5f, h * 0.82f), thin.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.18f, h * 0.5f), Offset(w * 0.28f, h * 0.5f), thin.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.72f, h * 0.5f), Offset(w * 0.82f, h * 0.5f), thin.width, StrokeCap.Round)
        }
        "move_here" -> {
            drawLine(color, Offset(w * 0.24f, h * 0.50f), Offset(w * 0.58f, h * 0.50f), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.46f, h * 0.38f), Offset(w * 0.58f, h * 0.50f), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.46f, h * 0.62f), Offset(w * 0.58f, h * 0.50f), stroke.width, StrokeCap.Round)
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.48f, h * 0.24f),
                size = Size(w * 0.30f, h * 0.52f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                style = thin
            )
        }
        "edit_tracks" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.24f, h * 0.24f),
                size = Size(w * 0.52f, h * 0.52f),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                style = stroke
            )
            drawLine(color, Offset(w * 0.38f, h * 0.52f), Offset(w * 0.48f, h * 0.62f), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.48f, h * 0.62f), Offset(w * 0.64f, h * 0.40f), stroke.width, StrokeCap.Round)
        }
        "copy" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.36f, h * 0.22f),
                size = Size(w * 0.40f, h * 0.42f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                style = thin
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.24f, h * 0.36f),
                size = Size(w * 0.40f, h * 0.42f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                style = thin
            )
        }
        "duplicate" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.24f, h * 0.26f),
                size = Size(w * 0.24f, h * 0.48f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                style = stroke
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.54f, h * 0.26f),
                size = Size(w * 0.24f, h * 0.48f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                style = stroke
            )
        }
        "ease" -> {
            val p = Path().apply {
                moveTo(w * 0.22f, h * 0.72f)
                cubicTo(w * 0.45f, h * 0.72f, w * 0.55f, h * 0.28f, w * 0.78f, h * 0.28f)
            }
            drawPath(p, color = color, style = stroke)
        }
    }
}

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

// preview se text par tap: composer kholne ki farmaish
var textEditRequest by mutableStateOf<String?>(null)
var textComposerOpen = false

@Composable
private fun InShotTextToolPanel(
    settings: Settings,
    selOv: String?,
    newText: String,
    onNewText: (String) -> Unit,
    onTypingChange: (Boolean) -> Unit,
    onAddOverlay: (String, Float) -> Unit,
    onUpdateOverlay: (String, (Overlay) -> Overlay) -> Unit,
    onDeleteOverlay: (String) -> Unit,
    onCloseTool: () -> Unit
) {
    val activeOv = remember(settings.overlays, selOv) {
        settings.overlays.firstOrNull { it.id == selOv && it.image.isEmpty() }
    }
    var composerOpen by remember { mutableStateOf(false) }
    var editingExistingId by remember { mutableStateOf<String?>(null) }
    var draftText by remember(newText) { mutableStateOf(newText) }
    var selectedColor by remember { mutableStateOf(Color.White) }
    val greenPlus = Color(0xFF2ECC71)

    fun setComposer(open: Boolean, editId: String? = null) {
        editingExistingId = editId
        if (open) {
            val existing = settings.overlays.firstOrNull { it.id == editId }
            if (existing != null) {
                draftText = existing.text
                selectedColor = Color(existing.color)
            } else {
                draftText = ""
                selectedColor = Color.White
            }
        }
        composerOpen = open
        textComposerOpen = open
        onTypingChange(open)
    }

    LaunchedEffect(textEditRequest) {
        val id = textEditRequest
        if (id != null) {
            textEditRequest = null
            setComposer(true, id)
        }
    }
    DisposableEffect(Unit) {
        onDispose { textComposerOpen = false }
    }

    fun confirmComposerText() {
        val trimmed = draftText.trim()
        if (trimmed.isNotEmpty()) {
            val targetId = editingExistingId
            if (targetId != null) {
                onUpdateOverlay(targetId) {
                    it.copy(text = trimmed, color = selectedColor.toArgb())
                }
            } else {
                onAddOverlay(trimmed, 0.09f)
            }
            onNewText("")
        }
        setComposer(false, null)
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF141414))
    ) {
                if (composerOpen) {
            key(editingExistingId) {
                InShotComposer(
                    settings, selOv, editingExistingId, onNewText,
                    onAddOverlay, onUpdateOverlay, onDeleteOverlay
                ) { setComposer(false, null) }
            }
        } else if (false) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF262626))
                    .padding(horizontal = 14.dp, vertical = 11.dp),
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
                            Text("Text", color = Color(0xFF8E8E93), fontSize = 15.sp)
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

            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1A1A1A))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "✕",
                    color = Color.White,
                    fontSize = 18.sp,
                    modifier = Modifier.clickable { setComposer(false, null) }
                )

                Box(
                    Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF3A3A3C))
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                        .clickable { }
                ) {
                    Text("⌨", color = Color.White, fontSize = 14.sp)
                }

                Text(
                    "A",
                    color = selectedColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        selectedColor = if (selectedColor == Color.White) Color(0xFFFFEB3B) else Color.White
                    }
                )

                Box(
                    Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable { }
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val brush = Brush.sweepGradient(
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

                Text(
                    "Aa",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { }
                )

                Canvas(Modifier.size(20.dp).clickable { }) {
                    val w = size.width
                    val h = size.height
                    drawLine(Color.White, Offset(w * 0.2f, h * 0.28f), Offset(w * 0.8f, h * 0.28f), 2f, StrokeCap.Round)
                    drawLine(Color.White, Offset(w * 0.2f, h * 0.5f), Offset(w * 0.6f, h * 0.5f), 2f, StrokeCap.Round)
                    drawLine(Color.White, Offset(w * 0.2f, h * 0.72f), Offset(w * 0.72f, h * 0.72f), 2f, StrokeCap.Round)
                }

                Canvas(Modifier.size(20.dp).clickable { }) {
                    drawCircle(Color.White, radius = size.minDimension * 0.36f, center = Offset(size.width * 0.42f, size.height * 0.55f))
                    drawCircle(Color(0xFF8E8E93), radius = size.minDimension * 0.32f, center = Offset(size.width * 0.62f, size.height * 0.42f))
                }

                Text(
                    "✓",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { confirmComposerText() }
                )
            }
        } else {
            if (activeOv != null) {
                LazyRow(
                    Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1A1A1A))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(selectedTextActions) { act ->
                        Column(
                            Modifier
                                .clickable {
                                    when (act.first) {
                                        "edit" -> setComposer(true, activeOv.id)
                                        "delete" -> onDeleteOverlay(activeOv.id)
                                        "duplicate", "copy" -> {
                                                                                        textLayerAction?.invoke(
                                         if (act.first == "copy") "Copy" else "Duplicate"
                                            )
                                        }
                                    }
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                                Canvas(Modifier.fillMaxSize()) {
                                    drawTextActionIcon(act.first, Color.White)
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                act.second,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontStyle = FontStyle.Italic,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Visible
                            )
                        }
                    }
                }
            }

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
                            .clickable { setComposer(true, null) }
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
    onTypingChange: (Boolean) -> Unit = {},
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
            settings = settings,
            selOv = selOv,
            newText = newText,
            onNewText = onNewText,
            onTypingChange = onTypingChange,
            onAddOverlay = onAddOverlay,
            onUpdateOverlay = onUpdateOverlay,
            onDeleteOverlay = onDeleteOverlay,
            onCloseTool = onCloseTool
        )
    }
}
