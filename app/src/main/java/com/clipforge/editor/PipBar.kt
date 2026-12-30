package com.clipforge.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun PipItem(icon: String, name: String, enabled: Boolean, active: Boolean, onClick: () -> Unit) {
    Box(Modifier.alpha(if (enabled) 1f else 0.3f)) {
        ToolItem(icon, name, active) {
            if (enabled) onClick()
        }
    }
}

@Composable
fun PipBar(
    settings: Settings,
    selOv: String?,
    onAddVideo: () -> Unit,
    onAddPhoto: () -> Unit,
    onDelete: (String) -> Unit,
    updateOverlay: (String, (Overlay) -> Overlay) -> Unit,
    onTool: (String) -> Unit,
    onClose: () -> Unit,
    onReplace: (String, Boolean) -> Unit = { _, _ -> }
) {
    val chosen = settings.overlays.firstOrNull { it.id == selOv && it.image.isNotEmpty() }
    var adding by remember { mutableStateOf(false) }
    var volumeOpen by remember { mutableStateOf(false) }
    var replacing by remember { mutableStateOf(false) }
    val isVideo = chosen != null && chosen.video.isNotEmpty()

    Column(
        Modifier
            .fillMaxWidth()
            .background(Theme.bg)
    ) {
        if (adding) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Chip("Video", false) {
                    adding = false
                    onAddVideo()
                }
                Chip("Photo", false) {
                    adding = false
                    onAddPhoto()
                }
            }
        }

        if (replacing && chosen != null) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Kisse badlein:", color = Color.White, fontSize = 12.sp)
                Chip("Video", false) {
                    replacing = false
                    onReplace(chosen.id, true)
                }
                Chip("Photo / PNG", false) {
                    replacing = false
                    onReplace(chosen.id, false)
                }
            }
        }

        if (volumeOpen && chosen != null && isVideo) {
            var vol by remember(chosen.id, chosen.vol) {
                mutableStateOf(chosen.vol.coerceIn(0f, 1f))
            }
            Row(
                Modifier.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (vol <= 0.001f) "🔇" else "🔊", fontSize = 18.sp)
                Spacer(Modifier.width(12.dp))
                Slider(
                    value = vol,
                    onValueChange = { vol = it },
                    valueRange = 0f..1f,
                    onValueChangeFinished = {
                        updateOverlay(chosen.id) { it.copy(vol = vol) }
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color(0xFF555555)
                    ),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(12.dp))
                Text("" + Math.round(vol * 100), color = Color.White, fontSize = 12.sp)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            LazyRow(Modifier.weight(1f)) {
                item {
                    PipItem("pip", "PIP+", true, adding) {
                        adding = !adding
                        replacing = false
                    }
                }
                item {
                    PipItem("replace", "Replace", chosen != null, replacing) {
                        replacing = !replacing
                        adding = false
                    }
                }
                item {
                    PipItem("crop", "Crop", chosen != null, false) { onTool("Crop") }
                }
                item {
                    PipItem("duplicate", "Duplicate", chosen != null, false) { onTool("Duplicate") }
                }
                item {
                    PipItem("copy", "Copy", chosen != null, false) { onTool("Copy") }
                }
                item {
                    PipItem("delete", "Delete", chosen != null, false) {
                        if (chosen != null) onDelete(chosen.id)
                    }
                }
                item {
                    PipItem("volume", "Volume", isVideo, volumeOpen) {
                        volumeOpen = !volumeOpen
                    }
                }
                item {
                    PipItem("mask", "Mask", chosen != null, false) { onTool("Mask") }
                }
                item {
                    PipItem("opacity", "Opacity", chosen != null, false) { onTool("Opacity") }
                }
            }
            Text(
                "✓",
                color = Color.White,
                fontSize = 24.sp,
                modifier = Modifier
                    .clickable { onClose() }
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            )
        }
    }
}
