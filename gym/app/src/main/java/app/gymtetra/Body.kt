package app.gymtetra

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Region
import android.view.MotionEvent
import android.view.View

class MuscleDef(val mirror: Boolean, val shapes: Array<FloatArray>, val lines: Array<FloatArray>)

/** Figura humana dibujada en código con curvas. Cada figura mide 100 x 208 unidades. */
object Body {
    val BASE = arrayOf(
        Pair(floatArrayOf(50f, 3f, 57f, 5f, 59.5f, 13f, 57f, 20f, 50f, 24f, 43f, 20f, 40.5f, 13f, 43f, 5f), false),
        Pair(floatArrayOf(44f, 20f, 56f, 20f, 58f, 30f, 42f, 30f), false),
        Pair(floatArrayOf(50f, 29f, 40f, 30f, 30f, 33f, 23f, 38f, 22f, 46f, 26f, 58f, 30f, 72f, 34f, 86f, 34f, 98f, 31f, 110f, 33f, 122f, 42f, 128f, 50f, 126f, 58f, 128f, 67f, 122f, 69f, 110f, 66f, 98f, 66f, 86f, 70f, 72f, 74f, 58f, 78f, 46f, 77f, 38f, 70f, 33f, 60f, 30f), false),
        Pair(floatArrayOf(24f, 36f, 19f, 42f, 16f, 54f, 15f, 66f, 13f, 80f, 10f, 94f, 7f, 106f, 5f, 113f, 9f, 118f, 13f, 114f, 15f, 106f, 18f, 94f, 21f, 82f, 24f, 70f, 27f, 58f, 28f, 46f), true),
        Pair(floatArrayOf(34f, 118f, 31f, 132f, 31f, 148f, 34f, 160f, 34f, 174f, 35f, 190f, 32f, 200f, 36f, 205f, 44f, 205f, 45f, 198f, 45f, 184f, 45f, 172f, 46f, 160f, 49f, 146f, 50f, 128f, 42f, 124f), true)
    )

    val FRONT = linkedMapOf(
        "Trapecio" to MuscleDef(true, arrayOf(floatArrayOf(46f, 24f, 40f, 29f, 32f, 33f, 28f, 36f, 34f, 37f, 42f, 34f, 47f, 30f)), arrayOf()),
        "Hombro" to MuscleDef(true, arrayOf(floatArrayOf(30f, 34f, 24f, 36f, 20f, 42f, 19f, 50f, 21f, 56f, 26f, 52f, 29f, 44f, 31f, 38f)), arrayOf(floatArrayOf(25f, 38f, 22f, 50f))),
        "Pecho" to MuscleDef(true, arrayOf(floatArrayOf(49f, 36f, 42f, 35f, 34f, 37f, 30f, 42f, 31f, 50f, 36f, 55f, 44f, 56f, 49f, 53f)), arrayOf(floatArrayOf(31f, 46f, 38f, 50f, 46f, 50f))),
        "Bíceps" to MuscleDef(true, arrayOf(floatArrayOf(22f, 56f, 18f, 60f, 16f, 70f, 17f, 78f, 21f, 80f, 25f, 72f, 27f, 62f)), arrayOf(floatArrayOf(21f, 60f, 20f, 76f))),
        "Abdomen" to MuscleDef(false, arrayOf(floatArrayOf(45f, 58f, 50f, 56f, 55f, 58f, 57f, 74f, 56f, 90f, 53f, 100f, 50f, 102f, 47f, 100f, 44f, 90f, 43f, 74f)), arrayOf(floatArrayOf(50f, 58f, 50f, 100f), floatArrayOf(44.5f, 67f, 55.5f, 67f), floatArrayOf(44f, 78f, 56f, 78f), floatArrayOf(44.5f, 89f, 55.5f, 89f))),
        "Cuádriceps" to MuscleDef(true, arrayOf(floatArrayOf(36f, 116f, 32f, 128f, 31f, 142f, 34f, 154f, 40f, 162f, 46f, 156f, 48f, 142f, 48f, 126f, 46f, 116f)), arrayOf(floatArrayOf(41f, 120f, 40f, 152f), floatArrayOf(35f, 140f, 38f, 156f))),
        "Pantorrillas" to MuscleDef(true, arrayOf(floatArrayOf(36f, 168f, 34f, 178f, 35f, 192f, 40f, 198f, 44f, 190f, 45f, 176f, 43f, 168f)), arrayOf(floatArrayOf(40f, 170f, 40f, 194f)))
    )

    val BACK = linkedMapOf(
        "Trapecio" to MuscleDef(false, arrayOf(floatArrayOf(50f, 24f, 41f, 28f, 31f, 35f, 36f, 45f, 44f, 58f, 50f, 68f, 56f, 58f, 64f, 45f, 69f, 35f, 59f, 28f)), arrayOf(floatArrayOf(50f, 26f, 50f, 68f))),
        "Hombro" to MuscleDef(true, arrayOf(floatArrayOf(30f, 36f, 24f, 38f, 20f, 44f, 19f, 52f, 22f, 56f, 27f, 50f, 30f, 42f)), arrayOf(floatArrayOf(25f, 40f, 22f, 52f))),
        "Espalda" to MuscleDef(true, arrayOf(floatArrayOf(48f, 52f, 40f, 48f, 33f, 50f, 31f, 58f, 33f, 70f, 38f, 82f, 44f, 88f, 48f, 84f)), arrayOf(floatArrayOf(37f, 52f, 40f, 78f))),
        "Tríceps" to MuscleDef(true, arrayOf(floatArrayOf(22f, 56f, 18f, 60f, 16f, 70f, 17f, 80f, 21f, 82f, 26f, 72f, 27f, 62f)), arrayOf(floatArrayOf(21f, 62f, 20f, 78f))),
        "Lumbar" to MuscleDef(false, arrayOf(floatArrayOf(45f, 88f, 50f, 86f, 55f, 88f, 56f, 100f, 50f, 104f, 44f, 100f)), arrayOf(floatArrayOf(50f, 88f, 50f, 103f))),
        "Glúteos" to MuscleDef(true, arrayOf(floatArrayOf(49f, 104f, 42f, 102f, 35f, 106f, 33f, 114f, 36f, 122f, 44f, 126f, 49f, 122f)), arrayOf()),
        "Isquiotibiales" to MuscleDef(true, arrayOf(floatArrayOf(36f, 128f, 32f, 138f, 32f, 150f, 35f, 160f, 41f, 164f, 46f, 156f, 48f, 142f, 47f, 130f, 43f, 126f)), arrayOf(floatArrayOf(40f, 132f, 40f, 158f))),
        "Pantorrillas" to MuscleDef(true, arrayOf(floatArrayOf(36f, 168f, 33f, 178f, 35f, 188f, 40f, 194f, 45f, 186f, 46f, 174f, 43f, 167f)), arrayOf(floatArrayOf(40f, 170f, 40f, 190f)))
    )

    /** Lado donde mejor se ve el músculo: 1 = frente, 2 = espalda. */
    fun sideOf(m: String): Int = when (m) {
        "Trapecio", "Espalda", "Tríceps", "Lumbar", "Glúteos", "Isquiotibiales" -> 2
        else -> 1
    }

    fun mirrored(a: FloatArray): FloatArray {
        val o = FloatArray(a.size)
        var i = 0
        while (i < a.size) {
            o[i] = 100f - a[i]
            o[i + 1] = a[i + 1]
            i += 2
        }
        return o
    }

    /** Curva suave (Catmull-Rom) que pasa por los puntos. */
    fun spline(a: FloatArray, closed: Boolean): Path {
        val n = a.size / 2
        val path = Path()
        fun x(i: Int): Float = if (closed) a[((i % n + n) % n) * 2] else a[(i.coerceIn(0, n - 1)) * 2]
        fun y(i: Int): Float = if (closed) a[((i % n + n) % n) * 2 + 1] else a[(i.coerceIn(0, n - 1)) * 2 + 1]
        path.moveTo(x(0), y(0))
        val segs = if (closed) n else n - 1
        for (i in 0 until segs) {
            path.cubicTo(
                x(i) + (x(i + 1) - x(i - 1)) / 6f, y(i) + (y(i + 1) - y(i - 1)) / 6f,
                x(i + 1) - (x(i + 2) - x(i)) / 6f, y(i + 1) - (y(i + 2) - y(i)) / 6f,
                x(i + 1), y(i + 1)
            )
        }
        if (closed) path.close()
        return path
    }
}

private class Built(val fills: List<Path>, val lines: List<Path>, val regions: List<Region>)

private object Cache {
    val base = ArrayList<Path>()
    val front = LinkedHashMap<String, Built>()
    val back = LinkedHashMap<String, Built>()
    private val big = Region(-2000, -2000, 4000, 4000)

    init {
        for ((a, m) in Body.BASE) {
            base.add(Body.spline(a, true))
            if (m) base.add(Body.spline(Body.mirrored(a), true))
        }
        build(Body.FRONT, front)
        build(Body.BACK, back)
    }

    private fun build(src: Map<String, MuscleDef>, dst: MutableMap<String, Built>) {
        val sc = Matrix()
        sc.setScale(10f, 10f)
        for ((name, d) in src) {
            val fills = ArrayList<Path>()
            val lines = ArrayList<Path>()
            val regs = ArrayList<Region>()
            for (s in d.shapes) {
                val variants = if (d.mirror) listOf(s, Body.mirrored(s)) else listOf(s)
                for (v in variants) {
                    val p = Body.spline(v, true)
                    fills.add(p)
                    val q = Path(p)
                    q.transform(sc)
                    val r = Region()
                    r.setPath(q, big)
                    regs.add(r)
                }
            }
            for (l in d.lines) {
                lines.add(Body.spline(l, false))
                if (d.mirror) lines.add(Body.spline(Body.mirrored(l), false))
            }
            dst[name] = Built(fills, lines, regs)
        }
    }
}

class BodyView(c: Context) : View(c) {
    /** Músculos resaltados. */
    var selected: Set<String> = emptySet()
    /** 0 = frente y espalda, 1 = solo frente, 2 = solo espalda. */
    var side = 0
    /** Muestra FRENTE / ESPALDA arriba de cada figura. */
    var labels = false
    var hiColor = Pal.ORANGE
    var onTap: ((String) -> Unit)? = null

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val OFF_Y = 3f
    private val LAB = 18f
    private val VH get() = if (labels) 214f + LAB else 214f
    private fun offY(): Float = OFF_Y + if (labels) LAB else 0f
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun offsets(): FloatArray = if (side == 0) floatArrayOf(5f, 115f) else floatArrayOf(5f)
    private fun vw(): Float = if (side == 0) 220f else 110f
    private fun groups() = when (side) {
        0 -> listOf(Cache.front, Cache.back)
        1 -> listOf(Cache.front)
        else -> listOf(Cache.back)
    }

    private fun scale(): Float = minOf(width / vw(), height / VH)
    private fun ox(): Float = (width - vw() * scale()) / 2f
    private fun oy(): Float = (height - VH * scale()) / 2f

    private fun mix(c: Int, to: Int, a: Float): Int {
        fun ch(sh: Int): Int = (((c shr sh) and 255) * (1 - a) + ((to shr sh) and 255) * a).toInt()
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    override fun onDraw(cv: Canvas) {
        val s = scale()
        cv.save()
        if (labels) {
            tp.color = 0xFFA0A0B0.toInt()
            tp.textSize = 11f * s
            tp.isFakeBoldText = true
            tp.textAlign = Paint.Align.CENTER
            tp.letterSpacing = 0.08f
            val names = if (side == 0) listOf("FRENTE", "ESPALDA") else if (side == 1) listOf("FRENTE") else listOf("ESPALDA")
            val offsL = offsets()
            for (i in names.indices) {
                val cx = ox() + (offsL[i] + 55f) * s
                cv.drawText(names[i], cx, oy() + 12f * s, tp)
            }
        }
        cv.translate(ox(), oy() + offY() * s)
        cv.scale(s, s)
        val offs = offsets()
        val gs = groups()
        for (gi in gs.indices) {
            cv.save()
            cv.translate(offs[gi], 0f)
            p.style = Paint.Style.FILL
            p.color = 0xFF2E2E36.toInt()
            for (b in Cache.base) cv.drawPath(b, p)
            for ((m, b) in gs[gi]) {
                val on = m in selected
                val fill = if (on) hiColor else 0xFF3C3C46.toInt()
                val edge = if (on) mix(hiColor, 0xFFFFFFFF.toInt(), 0.45f) else 0xFF4C4C58.toInt()
                val inner = if (on) mix(hiColor, 0xFF000000.toInt(), 0.5f) else 0xFF2A2A32.toInt()
                p.style = Paint.Style.FILL
                p.color = fill
                for (f in b.fills) cv.drawPath(f, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 0.7f
                p.color = edge
                for (f in b.fills) cv.drawPath(f, p)
                p.strokeWidth = 0.8f
                p.strokeCap = Paint.Cap.ROUND
                p.color = inner
                for (l in b.lines) cv.drawPath(l, p)
            }
            cv.restore()
        }
        cv.restore()
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (onTap == null) return false
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) return true
        if (ev.actionMasked == MotionEvent.ACTION_UP) {
            val s = scale()
            val x = (ev.x - ox()) / s
            val y = (ev.y - oy()) / s - offY()
            val offs = offsets()
            val gs = groups()
            for (gi in gs.indices.reversed()) {
                val lx = ((x - offs[gi]) * 10f).toInt()
                val ly = (y * 10f).toInt()
                for ((m, b) in gs[gi].entries.reversed()) {
                    if (b.regions.any { it.contains(lx, ly) }) {
                        onTap?.invoke(m)
                        return true
                    }
                }
            }
        }
        return true
    }
}
