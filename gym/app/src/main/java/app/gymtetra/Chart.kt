package app.gymtetra

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

/** Línea de progreso: un punto por sesión (peso máximo del ejercicio). */
class LineChartView(
    c: Context,
    private val ys: List<Double>,
    private val labels: List<String>
) : View(c) {

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val t = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        p.style = Paint.Style.FILL
        p.color = Pal.CARD
        cv.drawRoundRect(0f, 0f, w, h, w * 0.04f, w * 0.04f, p)
        if (ys.isEmpty()) return

        val left = w * 0.16f
        val right = w * 0.94f
        val top = h * 0.10f
        val bottom = h * 0.80f
        var mn = ys.minOrNull() ?: 0.0
        var mx = ys.maxOrNull() ?: 1.0
        if (mx - mn < 1.0) {
            mn -= 1.0
            mx += 1.0
        }
        val pad = (mx - mn) * 0.1
        mn -= pad
        mx += pad
        if (mn < 0) mn = 0.0

        fun px(i: Int): Float =
            if (ys.size == 1) (left + right) / 2f else left + (right - left) * i / (ys.size - 1)

        fun py(v: Double): Float = bottom - (bottom - top) * ((v - mn) / (mx - mn)).toFloat()

        t.textSize = h * 0.045f
        t.color = Pal.MUTED
        t.textAlign = Paint.Align.RIGHT
        p.strokeWidth = 1.5f
        for (k in 0..2) {
            val v = mn + (mx - mn) * k / 2.0
            val y = py(v)
            p.style = Paint.Style.STROKE
            p.color = Pal.EMPTY
            cv.drawLine(left, y, right, y, p)
            cv.drawText(fmtKg(Math.round(v * 2) / 2.0), left - w * 0.02f, y + t.textSize * 0.35f, t)
        }

        path.reset()
        for (i in ys.indices) {
            if (i == 0) path.moveTo(px(i), py(ys[i])) else path.lineTo(px(i), py(ys[i]))
        }
        p.style = Paint.Style.STROKE
        p.strokeWidth = w * 0.01f
        p.color = Pal.ORANGE
        p.strokeJoin = Paint.Join.ROUND
        cv.drawPath(path, p)

        p.style = Paint.Style.FILL
        for (i in ys.indices) cv.drawCircle(px(i), py(ys[i]), w * 0.016f, p)

        t.textAlign = Paint.Align.CENTER
        t.color = Pal.TEXT
        t.isFakeBoldText = true
        val li = ys.size - 1
        cv.drawText(fmtKg(ys[li]), px(li), py(ys[li]) - w * 0.03f, t)
        t.isFakeBoldText = false
        t.color = Pal.MUTED
        t.textAlign = Paint.Align.LEFT
        if (labels.isNotEmpty()) cv.drawText(labels.first(), left, h * 0.93f, t)
        if (labels.size > 1) {
            t.textAlign = Paint.Align.RIGHT
            cv.drawText(labels.last(), right, h * 0.93f, t)
        }
    }
}

/** Anillo con porcentaje al centro. */
class RingView(c: Context, private val f: Float) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val sw = minOf(w, h) * 0.12f
        val r = minOf(w, h) / 2f - sw / 2f
        val cx = w / 2f
        val cy = h / 2f
        p.style = Paint.Style.STROKE
        p.strokeWidth = sw
        p.color = Pal.EMPTY
        cv.drawCircle(cx, cy, r, p)
        val ff = f.coerceIn(0f, 1f)
        if (ff > 0f) {
            p.color = Pal.ORANGE
            if (ff >= 0.999f) {
                cv.drawCircle(cx, cy, r, p)
            } else {
                p.strokeCap = Paint.Cap.ROUND
                oval.set(cx - r, cy - r, cx + r, cy + r)
                cv.drawArc(oval, -90f, 360f * ff, false, p)
                p.strokeCap = Paint.Cap.BUTT
            }
        }
        p.style = Paint.Style.FILL
        p.color = Pal.TEXT
        p.textAlign = Paint.Align.CENTER
        p.isFakeBoldText = true
        p.textSize = r * 0.6f
        val fm = p.fontMetrics
        cv.drawText(Math.round(ff * 100).toString() + "%", cx, cy - (fm.ascent + fm.descent) / 2f, p)
        p.isFakeBoldText = false
    }
}

/** Gráfica de área con valores 0..1. Los null cortan la línea. */
class AreaChartView(
    c: Context,
    private val vals: List<Float?>,
    private val labels: List<String>
) : View(c) {

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val t = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Path()
    private val fill = Path()

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val left = w * 0.11f
        val right = w * 0.97f
        val top = h * 0.06f
        val bottom = h * 0.82f
        val n = vals.size
        if (n == 0) return

        fun px(i: Int): Float = if (n == 1) (left + right) / 2f else left + (right - left) * i / (n - 1)
        fun py(v: Float): Float = bottom - (bottom - top) * v.coerceIn(0f, 1f)

        t.textSize = h * 0.07f
        t.color = Pal.MUTED
        t.textAlign = Paint.Align.RIGHT
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.5f
        p.shader = null
        val marks = floatArrayOf(0f, 0.5f, 1f)
        val names = arrayOf("0", "50", "100")
        for (k in 0..2) {
            val y = py(marks[k])
            p.color = Pal.EMPTY
            cv.drawLine(left, y, right, y, p)
            cv.drawText(names[k], left - w * 0.02f, y + t.textSize * 0.35f, t)
        }

        val grad = LinearGradient(
            0f, top, 0f, bottom,
            Color.argb(120, Color.red(Pal.ORANGE), Color.green(Pal.ORANGE), Color.blue(Pal.ORANGE)), Color.argb(8, Color.red(Pal.ORANGE), Color.green(Pal.ORANGE), Color.blue(Pal.ORANGE)), Shader.TileMode.CLAMP
        )
        var i = 0
        while (i < n) {
            if (vals[i] == null) {
                i++
                continue
            }
            var j = i
            while (j + 1 < n && vals[j + 1] != null) j++
            if (j > i) {
                line.reset()
                fill.reset()
                fill.moveTo(px(i), bottom)
                for (k in i..j) {
                    val y = py(vals[k] ?: 0f)
                    if (k == i) line.moveTo(px(k), y) else line.lineTo(px(k), y)
                    fill.lineTo(px(k), y)
                }
                fill.lineTo(px(j), bottom)
                fill.close()
                p.style = Paint.Style.FILL
                p.shader = grad
                cv.drawPath(fill, p)
                p.shader = null
                p.style = Paint.Style.STROKE
                p.strokeWidth = w * 0.008f
                p.strokeJoin = Paint.Join.ROUND
                p.color = Pal.ORANGE
                cv.drawPath(line, p)
            }
            i = j + 1
        }
        p.style = Paint.Style.FILL
        p.color = Pal.ORANGE
        val dotR = if (n <= 8) w * 0.014f else w * 0.007f
        for (k in 0 until n) {
            val v = vals[k] ?: continue
            cv.drawCircle(px(k), py(v), dotR, p)
        }

        t.textAlign = Paint.Align.CENTER
        t.textSize = h * 0.065f
        for (k in 0 until n) {
            val lb = labels.getOrNull(k) ?: ""
            if (lb.isNotEmpty()) cv.drawText(lb, px(k), h * 0.96f, t)
        }
    }
}
