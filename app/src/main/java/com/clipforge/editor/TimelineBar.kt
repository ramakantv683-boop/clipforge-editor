package com.clipforge.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

@Composable
fun TimelineBar(
    clips: List<Clip>,
    sel: Int,
    canvas: String,
    mediaFolder: File?,
    hasMusic: Boolean,
    settings: Settings,
    onSelect: (Int) -> Unit,
    onAdd: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.surface)
            .padding(vertical = 10.dp)
    ) {
        Text(
            "Timeline  •  " + clips.size + " clip(s)  •  canvas " + canvas,
            color = Theme.sub,
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 12.dp, bottom = 6.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(clips, key = { _, c -> c.id }) { i, c ->
                val border = if (i == sel) {
                    Modifier.border(2.dp, Theme.accent, RoundedCornerShape(8.dp))
                } else {
                    Modifier
                }
                Box(
                    Modifier
                        .size(width = 72.dp, height = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .then(border)
                        .clickable { onSelect(i) }
                ) {
                    if (mediaFolder != null) {
                        MediaThumb(File(mediaFolder, c.file), 200, Modifier.fillMaxSize(), ContentScale.Crop)
                    }
                    Text(
                        (i + 1).toString(),
                        color = Color.White,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .background(Color(0x99000000))
                            .padding(horizontal = 4.dp)
                    )
                    if (c.startMs > 0 || c.endMs > 0) {
                        Text(
                            "✂️",
                            fontSize = 12.sp,
                            modifier = Modifier.align(Alignment.BottomEnd)
                        )
                    }
                    if (c.filter.isNotEmpty()) {
                        Text(
                            "🎨",
                            fontSize = 11.sp,
                            modifier = Modifier.align(Alignment.CenterEnd)
                        )
                    }
                    if (c.flipH || c.flipV) {
                        Text(
                            "✨",
                            fontSize = 11.sp,
                            modifier = Modifier.align(Alignment.CenterStart)
                        )
                    }
                    if (!isVideoFile(File(c.file))) {
                        Text(
                            "⏱" + String.format("%.1f", c.photoMs / 1000f) + "s",
                            color = Color.White,
                            fontSize = 9.sp,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .background(Color(0x99000000))
                                .padding(horizontal = 3.dp)
                        )
                    }
                    if (c.rotation != 0) {
                        Text(
                            "↻" + c.rotation,
                            color = Color.White,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .background(Color(0x99000000))
                                .padding(horizontal = 3.dp)
                        )
                    }
                    if (c.fill) {
                        Text(
                            "FILL",
                            color = Color.White,
                            fontSize = 9.sp,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .background(Color(0x99000000))
                                .padding(horizontal = 3.dp)
                        )
                    }
                }
            }
            item {
                Box(
                    Modifier
                        .size(width = 48.dp, height = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Theme.gradient)
                        .clickable { onAdd() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("+", color = Color.White, fontSize = 24.sp)
                }
            }
        }
        if (hasMusic) {
            Spacer(Modifier.height(6.dp))
            Text(
                "🎵 " + settings.musicName +
                    (if (settings.muteOriginal) "   (video sound off)" else ""),
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(Theme.surface2)
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            )
        }
        if (settings.overlays.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                "🔤 " + settings.overlays.size + " text / sticker / photo item(s) on the video",
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(Theme.surface2)
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            )
        }
    }
}
