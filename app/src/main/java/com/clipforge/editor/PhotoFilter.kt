package com.clipforge.editor

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas

fun Modifier.photoColorFilter(m: FloatArray?): Modifier {
    if (m == null) return this
    return this.drawWithContent {
        val paint = Paint()
        paint.colorFilter = ColorFilter.colorMatrix(ColorMatrix(m))
        drawIntoCanvas { canvas ->
            canvas.saveLayer(size.toRect(), paint)
            drawContent()
            canvas.restore()
        }
    }
}
