package app.gymtetra

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/** Figura humana dibujada en código. Coordenadas virtuales: cada figura mide 100 x 208. */
object Body {
    val BASE = arrayOf(floatArrayOf(50f, 13f, 8.5f, 10f, 0f), floatArrayOf(50f, 27f, 5f, 6f, 0f), floatArrayOf(50f, 52f, 25f, 20f, 0f), floatArrayOf(50f, 82f, 17f, 24f, 0f), floatArrayOf(50f, 110f, 19f, 11f, 0f), floatArrayOf(23f, 56f, 7f, 19f, 8f), floatArrayOf(77f, 56f, 7f, 19f, -8f), floatArrayOf(18f, 89f, 5.5f, 17f, 5f), floatArrayOf(82f, 89f, 5.5f, 17f, -5f), floatArrayOf(16f, 109f, 4f, 6f, 0f), floatArrayOf(84f, 109f, 4f, 6f, 0f), floatArrayOf(40.5f, 138f, 11f, 28f, 0f), floatArrayOf(59.5f, 138f, 11f, 28f, 0f), floatArrayOf(40f, 177f, 7.5f, 21f, 0f), floatArrayOf(60f, 177f, 7.5f, 21f, 0f), floatArrayOf(38.5f, 198f, 7f, 4f, 0f), floatArrayOf(61.5f, 198f, 7f, 4f, 0f))

    val FRONT = linkedMapOf(
        "Hombro" to arrayOf(floatArrayOf(27f, 38f, 8f, 8f, 0f), floatArrayOf(73f, 38f, 8f, 8f, 0f)),
        "Pecho" to arrayOf(floatArrayOf(40f, 52f, 11f, 8.5f, -6f), floatArrayOf(60f, 52f, 11f, 8.5f, 6f)),
        "Bíceps" to arrayOf(floatArrayOf(22.5f, 58f, 5.5f, 11f, 8f), floatArrayOf(77.5f, 58f, 5.5f, 11f, -8f)),
        "Abdomen" to arrayOf(floatArrayOf(50f, 80f, 10f, 20f, 0f)),
        "Cuádriceps" to arrayOf(floatArrayOf(40.5f, 136f, 9.5f, 24f, 0f), floatArrayOf(59.5f, 136f, 9.5f, 24f, 0f)),
        "Pantorrillas" to arrayOf(floatArrayOf(40f, 177f, 6f, 17f, 0f), floatArrayOf(60f, 177f, 6f, 17f, 0f)),
        "Trapecio" to arrayOf(floatArrayOf(43f, 31f, 7f, 4f, 20f), floatArrayOf(57f, 31f, 7f, 4f, -20f))
    )

    val BACK = linkedMapOf(
        "Trapecio" to arrayOf(floatArrayOf(50f, 40f, 13f, 10f, 0f)),
        "Hombro" to arrayOf(floatArrayOf(27f, 38f, 8f, 8f, 0f), floatArrayOf(73f, 38f, 8f, 8f, 0f)),
        "Espalda" to arrayOf(floatArrayOf(40f, 67f, 10f, 14f, -5f), floatArrayOf(60f, 67f, 10f, 14f, 5f)),
        "Tríceps" to arrayOf(floatArrayOf(22.5f, 58f, 5.5f, 11f, 8f), floatArrayOf(77.5f, 58f, 5.5f, 11f, -8f)),
        "Lumbar" to arrayOf(floatArrayOf(50f, 95f, 9f, 7f, 0f)),
        "Glúteos" to arrayOf(floatArrayOf(42f, 113f, 9f, 8f, 0f), floatArrayOf(58f, 113f, 9f, 8f, 0f)),
        "Isquiotibiales" to arrayOf(floatArrayOf(40.5f, 142f, 9.5f, 22f, 0f), floatArrayOf(59.5f, 142f, 9.5f, 22f, 0f)),
        "Pantorrillas" to arrayOf(floatArrayOf(40f, 177f, 6.5f, 17f, 0f), floatArrayOf(60f, 177f, 6.5f, 17f, 0f))
    )

    /** Lado donde mejor se ve el músculo: 1 = frente, 2 = espalda. */
    fun sideOf(m: String): Int = when (m) {
        "Trapecio", "Espalda", "Tríceps", "Lumbar", "Glúteos", "Isquiotibiales" -> 2
        else -> 1
    }
}

class BodyView(c: Context) : View(c) {
    /** Músculos resaltados. */
    var selected: Set<String> = emptySet()
    /** 0 = frente y espalda, 1 = solo frente, 2 = solo espalda. */
    var side = 0
    var hiColor = Pal.ORANGE
    var onTap: ((String) -> Unit)? = null

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()
    private val OFF_Y = 4f
    private val VH = 210f

    private fun offsets(): FloatArray = if (side == 0) floatArrayOf(5f, 115f) else floatArrayOf(5f)
    private fun vw(): Float = if (side == 0) 220f else 110f
    private fun groups() = when (side) {
        0 -> listOf(Body.FRONT, Body.BACK)
        1 -> listOf(Body.FRONT)
        else -> listOf(Body.BACK)
    }

    private fun scale(): Float = minOf(width / vw(), height / VH)
    private fun ox(): Float = (width - vw() * scale()) / 2f
    private fun oy(): Float = (height - VH * scale()) / 2f

    private fun drawE(cv: Canvas, e: FloatArray, off: Float) {
        cv.save()
        cv.translate(off + e[0], OFF_Y + e[1])
        cv.rotate(e[4])
        oval.set(-e[2], -e[3], e[2], e[3])
        cv.drawOval(oval, p)
        cv.restore()
    }

    override fun onDraw(cv: Canvas) {
        val s = scale()
        cv.save()
        cv.translate(ox(), oy())
        cv.scale(s, s)
        val offs = offsets()
        val gs = groups()
        p.style = Paint.Style.FILL
        for (gi in gs.indices) {
            val off = offs[gi]
            p.color = 0xFF2C2C34.toInt()
            for (e in Body.BASE) drawE(cv, e, off)
            for ((m, es) in gs[gi]) {
                val on = m in selected
                p.color = if (on) hiColor else 0xFF3F3F4A.toInt()
                for (e in es) drawE(cv, e, off)
            }
        }
        cv.restore()
    }

    private fun inside(e: FloatArray, x: Float, y: Float): Boolean {
        val a = Math.toRadians(-e[4].toDouble())
        val dx = x - e[0]
        val dy = y - e[1]
        val rx = (dx * Math.cos(a) - dy * Math.sin(a)).toFloat() / (e[2] * 1.2f)
        val ry = (dx * Math.sin(a) + dy * Math.cos(a)).toFloat() / (e[3] * 1.15f)
        return rx * rx + ry * ry <= 1f
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (onTap == null) return false
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) return true
        if (ev.actionMasked == MotionEvent.ACTION_UP) {
            val s = scale()
            val x = (ev.x - ox()) / s
            val y = (ev.y - oy()) / s - OFF_Y
            val offs = offsets()
            val gs = groups()
            for (gi in gs.indices.reversed()) {
                val lx = x - offs[gi]
                for ((m, es) in gs[gi].entries.reversed()) {
                    if (es.any { inside(it, lx, y) }) {
                        onTap?.invoke(m)
                        return true
                    }
                }
            }
        }
        return true
    }
}
