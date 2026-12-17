package app.gymtetra

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import java.util.Calendar

object Pal {
    val BG = Color.parseColor("#0E0E10")
    val CARD = Color.parseColor("#1A1A1F")
    val EMPTY = Color.parseColor("#2C2C34")
    val TEXT = Color.parseColor("#F2F2F4")
    val MUTED = Color.parseColor("#8A8A94")
    var ORANGE = Color.parseColor("#FF7A1A")
    val ON_ORANGE = Color.parseColor("#1A0F05")
    val GREEN = Color.parseColor("#3DDC84")
    val RED = Color.parseColor("#FF5A5F")
}

object MonthRenderer {
    private val MONTHS = arrayOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
    )

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val t = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()

    fun title(year: Int, month: Int): String =
        MONTHS[month].replaceFirstChar { it.uppercase() } + " " + year

    /** Devuelve el día (1..31) bajo el toque, o null. */
    fun hit(w: Float, h: Float, year: Int, month: Int, x: Float, y: Float, header: Boolean): Int? {
        val pad = w * 0.045f
        val gridTop = (if (header) h * 0.12f else 0f) + h * 0.07f
        val colW = (w - 2 * pad) / 7f
        val cal = Calendar.getInstance()
        cal.set(year, month, 1)
        val first = (cal.get(Calendar.DAY_OF_WEEK) - Store.firstDow() + 7) % 7
        val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val rows = (first + days + 6) / 7
        val gridH = h - gridTop - pad
        if (y < gridTop || y >= gridTop + gridH || x < pad || x >= w - pad) return null
        val col = ((x - pad) / colW).toInt()
        val row = ((y - gridTop) / (gridH / rows)).toInt()
        val d = row * 7 + col - first + 1
        return if (d in 1..days) d else null
    }

    fun draw(
        cv: Canvas, w: Float, h: Float, year: Int, month: Int,
        nav: Boolean, bg: Boolean, header: Boolean = true
    ) {
        if (bg) {
            p.style = Paint.Style.FILL
            p.color = Pal.CARD
            val rr = w * 0.06f
            cv.drawRoundRect(0f, 0f, w, h, rr, rr, p)
        }
        val pad = w * 0.045f
        val titleH = if (header) h * 0.12f else 0f
        if (header) {
            t.isFakeBoldText = true
            t.color = Pal.TEXT
            t.textSize = titleH * 0.48f
            if (nav) {
                t.textAlign = Paint.Align.CENTER
                cv.drawText(title(year, month), w / 2f, titleH * 0.72f, t)
                t.color = Pal.ORANGE
                t.textSize = titleH * 0.7f
                cv.drawText("‹", w * 0.12f, titleH * 0.76f, t)
                cv.drawText("›", w * 0.88f, titleH * 0.76f, t)
            } else {
                t.textAlign = Paint.Align.LEFT
                cv.drawText(title(year, month), pad, titleH * 0.72f, t)
            }
        }

        val wdH = h * 0.07f
        val gx = pad
        val colW = (w - 2 * pad) / 7f
        t.isFakeBoldText = false
        t.color = Pal.MUTED
        t.textSize = wdH * 0.6f
        t.textAlign = Paint.Align.CENTER
        for (i in 0..6) {
            cv.drawText(Store.DOW3[Store.weekDows()[i] - 1], gx + colW * (i + 0.5f), titleH + wdH * 0.72f, t)
        }

        val cal = Calendar.getInstance()
        cal.set(year, month, 1)
        val first = (cal.get(Calendar.DAY_OF_WEEK) - Store.firstDow() + 7) % 7
        val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val rows = (first + days + 6) / 7
        val gridTop = titleH + wdH
        val gridH = h - gridTop - pad
        val cellH = gridH / rows
        val cell = minOf(colW, cellH)
        val r = cell * 0.43f
        val today = Store.todayKey()

        for (d in 1..days) {
            val idx = first + d - 1
            val row = idx / 7
            val col = idx % 7
            val cx = gx + colW * (col + 0.5f)
            val cy = gridTop + cellH * (row + 0.5f)
            val key = Store.key(year, month, d)
            val f = Store.fraction(key)
            val dow = if (col == 6) Calendar.SUNDAY else col + 2
            val big = f != null || Store.scheduled(dow)

            if (big) {
                val sw = r * 0.42f
                val rr = r - sw / 2f
                p.style = Paint.Style.STROKE
                p.strokeWidth = sw
                p.color = Pal.EMPTY
                cv.drawCircle(cx, cy, rr, p)
                if (f != null && f > 0f) {
                    p.color = Pal.ORANGE
                    if (f >= 0.999f) {
                        cv.drawCircle(cx, cy, rr, p)
                    } else {
                        p.strokeCap = Paint.Cap.ROUND
                        oval.set(cx - rr, cy - rr, cx + rr, cy + rr)
                        cv.drawArc(oval, -90f, 360f * f, false, p)
                        p.strokeCap = Paint.Cap.BUTT
                    }
                }
            } else {
                p.style = Paint.Style.FILL
                p.color = Pal.EMPTY
                cv.drawCircle(cx, cy, r * 0.28f, p)
            }
            if (key == today) {
                p.style = Paint.Style.STROKE
                p.strokeWidth = maxOf(2f, cell * 0.05f)
                p.color = Pal.TEXT
                cv.drawCircle(cx, cy, r + cell * 0.06f, p)
            }
            p.style = Paint.Style.FILL
        }
    }
}

class CalendarView(c: Context) : View(c) {
    var year: Int
    var month: Int
    var header: Boolean = true
    var onDay: ((Int, Int, Int) -> Unit)? = null

    init {
        val cal = Calendar.getInstance()
        year = cal.get(Calendar.YEAR)
        month = cal.get(Calendar.MONTH)
    }

    override fun onDraw(canvas: Canvas) {
        MonthRenderer.draw(canvas, width.toFloat(), height.toFloat(), year, month, header, false, header)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) return true
        if (e.actionMasked == MotionEvent.ACTION_UP) {
            if (header && e.y < height * 0.16f) {
                if (e.x < width * 0.3f) shift(-1) else if (e.x > width * 0.7f) shift(1)
            } else {
                val d = MonthRenderer.hit(width.toFloat(), height.toFloat(), year, month, e.x, e.y, header)
                if (d != null) onDay?.invoke(year, month, d)
            }
        }
        return true
    }

    private fun shift(d: Int) {
        month += d
        if (month < 0) { month = 11; year-- }
        if (month > 11) { month = 0; year++ }
        invalidate()
    }
}
