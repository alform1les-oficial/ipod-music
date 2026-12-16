package app.gymtetra

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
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
