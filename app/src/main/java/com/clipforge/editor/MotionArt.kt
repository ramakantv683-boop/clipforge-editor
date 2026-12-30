package com.clipforge.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.min

// Animation2 ke cards ke chitra. assets/motion_art.png mein 200x200 ke khaane hain

private const val TILE = 200
private const val ART_COLS = 8

// naam -> (chitra, peeche ka nazara, aage ki mehraab). -1 = nahi
private val motionCardTiles: Map<String, IntArray> = mapOf(
    "Halki hawa" to intArrayOf(0, 1, -1),
    "Tez hawa" to intArrayOf(2, 3, -1),
    "Aandhi" to intArrayOf(4, 1, -1),
    "Phool jhoomna" to intArrayOf(5, 1, -1),
    "Ghaas lehar" to intArrayOf(4, 1, -1),
    "Kamal jhoomna" to intArrayOf(5, 3, -1),
    "Hawa ke jhonke" to intArrayOf(0, 1, -1),
    "Upar se latki" to intArrayOf(2, 3, -1),
    "Ladi jhoole" to intArrayOf(4, 1, -1),
    "Bel lehrana" to intArrayOf(0, 6, -1),
    "Baayein se daali" to intArrayOf(7, 1, -1),
    "Daayein se daali" to intArrayOf(5, 3, -1),
    "Patte phadfad" to intArrayOf(0, 1, -1),
    "Dono taraf" to intArrayOf(2, 3, -1),
    "Dheemi hawa" to intArrayOf(4, 1, -1),
    "Lehrana" to intArrayOf(8, 3, -1),
    "Jhanda" to intArrayOf(8, 3, -1),
    "Jhanda ulta" to intArrayOf(8, 3, -1),
    "Chunni udna" to intArrayOf(9, 10, -1),
    "Dheema jhanda" to intArrayOf(8, 3, -1),
    "Paani lehar" to intArrayOf(11, -1, -1),
    "Paani tez" to intArrayOf(12, -1, -1),
    "Halki ripple" to intArrayOf(13, -1, -1),
    "Saap chaal" to intArrayOf(14, -1, -1),
    "Aadi lehar" to intArrayOf(9, 15, -1),
    "Parda" to intArrayOf(9, 10, -1),
    "Gol lehar" to intArrayOf(12, -1, -1),
    "Jharna" to intArrayOf(16, -1, -1),
    "Dhuan uthna" to intArrayOf(9, 15, -1),
    "Jelly lehar" to intArrayOf(8, 6, -1),
    "Zigzag" to intArrayOf(17, 10, -1),
    "Latakta jhoola" to intArrayOf(17, 10, -1),
    "Ghanti" to intArrayOf(18, 15, -1),
    "Diya latakna" to intArrayOf(19, 20, -1),
    "Toran" to intArrayOf(21, 22, -1),
    "Jhoomar" to intArrayOf(17, 15, -1),
    "Ooncha jhoola" to intArrayOf(17, 10, -1),
    "Wind sway" to intArrayOf(18, 15, -1),
    "Jhoom ke jhukna" to intArrayOf(23, 20, -1),
    "Tircha jhukna" to intArrayOf(21, 22, -1),
    "Baayein kabza" to intArrayOf(17, 15, -1),
    "Daayein kabza" to intArrayOf(17, 10, -1),
    "Gentle tilt" to intArrayOf(18, 15, -1),
    "Sar hilana" to intArrayOf(23, 20, -1),
    "Leaf flutter" to intArrayOf(21, 22, -1),
    "Float" to intArrayOf(24, 3, -1),
    "Daayein-baayein" to intArrayOf(25, 1, -1),
    "Tircha float" to intArrayOf(26, 3, -1),
    "Float + tilt" to intArrayOf(5, 27, -1),
    "Slow drift" to intArrayOf(19, 20, -1),
    "Uchhalna" to intArrayOf(24, 3, -1),
    "Paani par tairna" to intArrayOf(25, 1, -1),
    "Gubbara" to intArrayOf(26, 3, -1),
    "Pankh girna" to intArrayOf(5, 27, -1),
    "Titli udan" to intArrayOf(19, 20, -1),
    "Chidiya" to intArrayOf(24, 3, -1),
    "Aath (8) chaal" to intArrayOf(25, 1, -1),
    "Soft pulse" to intArrayOf(5, 1, -1),
    "Breathe" to intArrayOf(7, 10, -1),
    "Chaurai saans" to intArrayOf(28, 15, -1),
    "Dil dhadkan" to intArrayOf(29, 10, -1),
    "Phool khilna" to intArrayOf(5, 1, -1),
    "Jelly" to intArrayOf(7, 10, -1),
    "Rubber" to intArrayOf(28, 15, -1),
    "Paas-door" to intArrayOf(29, 10, -1),
    "Beech se phoolna" to intArrayOf(5, 1, -1),
    "Pet wali saans" to intArrayOf(7, 10, -1),
    "Upar phoolna" to intArrayOf(28, 15, -1),
    "Lehar wali saans" to intArrayOf(29, 10, -1),
    "Gol ghoomna" to intArrayOf(30, 10, -1),
    "Bada chakkar" to intArrayOf(29, 15, -1),
    "Andakar" to intArrayOf(31, 3, -1),
    "Chakri" to intArrayOf(30, 10, -1),
    "Chakri ulti" to intArrayOf(29, 10, -1),
    "Tez chakri" to intArrayOf(31, 10, -1),
    "Aage-peeche ghoomna" to intArrayOf(31, 3, -1),
    "3D palatna" to intArrayOf(32, 3, -1),
    "3D jhalak" to intArrayOf(30, 10, -1),
    "3D jhukna" to intArrayOf(29, 15, -1),
    "Bhanwar" to intArrayOf(31, 3, -1),
    "Soft glow" to intArrayOf(19, 20, -1),
    "Timtimana" to intArrayOf(33, 20, -1),
    "Jugnu" to intArrayOf(23, 15, -1),
    "Aana-jaana" to intArrayOf(32, 6, -1),
    "Diya ki lau" to intArrayOf(19, 20, -1),
    "Halka kampan" to intArrayOf(33, 20, -1),
    "Kaanpna" to intArrayOf(23, 15, -1),
    "Garmi ki lahar" to intArrayOf(32, 6, -1),
    "Paani behna →" to intArrayOf(11, -1, -1),
    "Paani behna ←" to intArrayOf(12, -1, -1),
    "Jharna girna ↓" to intArrayOf(16, -1, -1),
    "Paani upar ↑" to intArrayOf(13, -1, -1),
    "Nadi tirchi ↘" to intArrayOf(14, -1, -1),
    "Nadi tirchi ↙" to intArrayOf(34, -1, -1),
    "Talab ki lehar" to intArrayOf(11, -1, -1),
    "Shaant paani" to intArrayOf(12, -1, -1),
    "Samundar lehar" to intArrayOf(16, -1, -1),
    "Paani par chamak" to intArrayOf(13, -1, -1),
    "Boond ke ghere" to intArrayOf(14, -1, -1),
    "Jharna tez" to intArrayOf(34, -1, -1),
    "Udaan seedhi" to intArrayOf(25, 1, -1),
    "Udaan lehrake" to intArrayOf(26, 3, -1),
    "Udaan titli jaisi" to intArrayOf(24, 6, -1),
    "Udaan ghoomke" to intArrayOf(35, 15, -1),
    "Udaan bada hote" to intArrayOf(7, 10, -1),
    "Udaan dheere gayab" to intArrayOf(23, 20, -1),
    "Udaan uchhalke" to intArrayOf(25, 1, -1),
    "Udaan patte jaisi" to intArrayOf(26, 3, -1),
    "Shabd ek-ek udna" to intArrayOf(36, 10, -1),
    "Gate andar khulna" to intArrayOf(37, 27, 38),
    "Gate bahar khulna" to intArrayOf(37, 27, 38),
    "Gate side mein khisakna" to intArrayOf(37, 6, 38),
    "Gate upar uthna" to intArrayOf(37, 27, 38),
    "Gate neeche jaana" to intArrayOf(37, 27, 38),
    "Parda khulna" to intArrayOf(9, 6, 38),
    "Baayan darwaza" to intArrayOf(37, 27, 38),
    "Daayan darwaza" to intArrayOf(37, 27, 38),
    "Upar-neeche khulna" to intArrayOf(37, 6, 38),
    "Beech se gol khulna" to intArrayOf(37, 27, 38),
    "Dhundhla hoke khulna" to intArrayOf(37, 27, 38),
    "Gate ghoomke hatna" to intArrayOf(37, 6, 38),
    "Dhadkan (video jaisi)" to intArrayOf(39, 10, -1),
    "Dil dhak-dhak" to intArrayOf(28, 15, -1),
    "Teen dhadkan" to intArrayOf(28, 20, -1),
    "Dheemi dhadkan" to intArrayOf(39, 15, -1),
    "Tez dhadkan" to intArrayOf(39, 10, -1),
    "Dhadkan + chamak" to intArrayOf(28, 15, -1),
    "Dhadkan lehar" to intArrayOf(28, 20, -1),
    "Dhadkan jhoom" to intArrayOf(39, 15, -1),
    "Chamak pherna" to intArrayOf(35, 15, -1),
    "Sunehri chamak" to intArrayOf(35, 22, -1),
    "Rang badalna" to intArrayOf(39, 20, -1),
    "Sitare jhilmil" to intArrayOf(35, 20, -1),
    "Likhte hue dikhna" to intArrayOf(36, 10, -1),
    "Upar se dikhna" to intArrayOf(35, 15, -1),
    "Beech se dikhna" to intArrayOf(35, 22, -1),
    "Dheere se ubharna" to intArrayOf(39, 20, -1),
    "Patte girna" to intArrayOf(35, 20, -1),
    "Gubbare jaise udte copies" to intArrayOf(36, 10, -1),
    "Parchhai peeche" to intArrayOf(35, 15, -1),
    "Roshni ka ghera" to intArrayOf(35, 22, -1),
    "Akshar lehar" to intArrayOf(36, 10, -1),
    "Akshar uchhalna" to intArrayOf(36, 10, -1),
    "Panchi udna" to intArrayOf(40, 3, -1),
    "Panchiyon ka jhund" to intArrayOf(41, 6, -1),
    "Hans ki dheemi udaan" to intArrayOf(42, 1, -1),
    "Tota tez udaan" to intArrayOf(43, 20, -1),
    "Kabootar jhund" to intArrayOf(44, 3, -1),
    "Gol chakkar lagana" to intArrayOf(41, 3, -1),
    "Hawa mein mandrana" to intArrayOf(45, 6, -1),
    "Aasman mein tairna" to intArrayOf(42, 1, -1),
    "Lehrate hue udna" to intArrayOf(46, 20, -1),
    "Door udke jaana" to intArrayOf(44, 3, -1),
    "Door se paas aana" to intArrayOf(40, 3, -1),
    "Utar kar baithna" to intArrayOf(45, 6, -1),
    "Pankh phadphadana" to intArrayOf(43, 1, -1),
    "Jodi udaan" to intArrayOf(46, 20, -1)
)

// paani wale cards: sirf in khaanon mein pani par brush hota hai
private val motionWaterfallTiles = setOf(16)

private fun pondStrokes(fall: Boolean): List<MotionStroke> =
    if (fall) {
        listOf(MotionStroke(0.37f, mutableListOf(0.5f, 0.35f, 0.5f, 0.95f)))
    } else {
        listOf(
            MotionStroke(0.28f, mutableListOf(0f, 0.6f, 1f, 0.6f)),
            MotionStroke(0.28f, mutableListOf(0f, 0.86f, 1f, 0.86f))
        )
    }

private class MotionCardData(val layer: MotionLayer, val back: Bitmap?, val front: Bitmap?)

class MotionCards(context: Context) {
    private val atlas: Bitmap? = try {
        context.assets.open("motion_art.png").use { BitmapFactory.decodeStream(it) }
    } catch (e: Exception) {
        null
    }
    private val data = HashMap<Int, MotionCardData>()
    private val clock = MotionClock()
    private val painter = MotionPainter(clock)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val full = RectF(0f, 0f, TILE.toFloat(), TILE.toFloat())
    private val flyKeys = floatArrayOf(0.375f, -0.25f, -0.35f, -0.175f, 0f, 0f)
    private val noKeys = FloatArray(0)

    val missing: Boolean get() = atlas == null

    private fun tile(index: Int): Bitmap? {
        val all = atlas ?: return null
        if (index < 0) return null
        val x = index % ART_COLS * TILE
        val y = index / ART_COLS * TILE
        if (x + TILE > all.width || y + TILE > all.height) return null
        return Bitmap.createBitmap(all, x, y, TILE, TILE)
    }

    // canvas 200x200 maan kar banata hai
    fun draw(canvas: Canvas, index: Int, seconds: Float) {
        val anim = motionAnims.getOrNull(index) ?: return
        val card = data[index] ?: run {
            val t = motionCardTiles[anim.name] ?: return
            val picture = tile(t[0]) ?: return
            val water = anim.kind == KIND_FLOW || (anim.cat == "Lehar" && t[1] < 0)
            val strokes = if (water) pondStrokes(t[0] in motionWaterfallTiles) else emptyList()
            MotionCardData(MotionLayer(picture, strokes), tile(t[1]), tile(t[2])).also { data[index] = it }
        }
        val kind = anim.kind
        val once = when (kind) {
            KIND_GATE -> min((seconds * 1.4f) % 4.6f, 2.7f)
            KIND_FLY -> seconds * 1.6f
            else -> seconds
        }
        clock.fixed(1f, if (kind == KIND_BIRD) 8f else 14f, 7f, 1, seconds * 0.85f)
        card.back?.let { canvas.drawBitmap(it, null, full, paint) }
        canvas.save()
        if (card.back != null && kind != KIND_GATE && kind != KIND_BIRD) {
            val z = if (kind == KIND_FLY) 0.55f else 0.86f
            canvas.scale(z, z, TILE / 2f, TILE / 2f)
        }
        painter.draw(
            canvas, card.layer, index, 1f, once, kind != KIND_GATE,
            if (kind == KIND_FLY) flyKeys else noKeys
        )
        canvas.restore()
        card.front?.let { canvas.drawBitmap(it, null, full, paint) }
    }
}
