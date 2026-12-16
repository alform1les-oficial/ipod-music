package app.clickmusic

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Vista única que dibuja la carcasa, la pantalla y la rueda de clic.
 * Medidas en "e" (unidad relativa), igual que la maqueta:
 * carcasa 21e x 35e, pantalla 14e de alto, rueda de 15e de diámetro.
 */
class IpodView(context: Context) : View(context) {

    class Row(val label: String, val right: String? = null, val swatch: Int? = null)

    interface Listener {
        fun onStep(d: Int)
        fun onSelect()
        fun onMenu()
        fun onNext()
        fun onPrev()
        fun onPlayPause()
    }

    private class Pal(
        val body1: Int, val body2: Int, val edge: Int,
        val w1: Int, val w2: Int, val c1: Int, val c2: Int, val label: Int,
        val scr: Int, val ink: Int, val h1: Int, val h2: Int, val sel: Int, val mut: Int
    )

    private val light = Pal(
        0xFFF3F4F6.toInt(), 0xFFC2C5CA.toInt(), 0xFFA3A7AD.toInt(),
        0xFFFCFCFD.toInt(), 0xFFD9DCE0.toInt(), 0xFFECEEF0.toInt(), 0xFFCDD0D5.toInt(),
        0xFF80848B.toInt(), 0xFFF4F7FA.toInt(), 0xFF14181D.toInt(),
        0xFFE9EEF4.toInt(), 0xFFC8D2DE.toInt(), 0xFF2F7FE0.toInt(), 0xFF6B7480.toInt()
    )
    private val darkPal = Pal(
        0xFF4A4C52.toInt(), 0xFF26272B.toInt(), 0xFF111113.toInt(),
        0xFF585B61.toInt(), 0xFF383A3F.toInt(), 0xFF40424A.toInt(), 0xFF2C2D32.toInt(),
        0xFFC8CBD1.toInt(), 0xFF1A2029.toInt(), 0xFFEEF1F5.toInt(),
        0xFF3A4452.toInt(), 0xFF27303C.toInt(), 0xFF3B8CF0.toInt(), 0xFF98A2B0.toInt()
    )

    companion object {
        /** Paleta básica para el color del selector. */
        val ACCENTS: List<Pair<String, Int>> = listOf(
            Pair("Azul", 0xFF2F7FE0.toInt()),
            Pair("Rojo", 0xFFD93636.toInt()),
            Pair("Naranja", 0xFFE8780F.toInt()),
            Pair("Verde", 0xFF2E9E4F.toInt()),
            Pair("Turquesa", 0xFF139CA8.toInt()),
            Pair("Morado", 0xFF8A4FD3.toInt()),
            Pair("Rosa", 0xFFE0488F.toInt()),
            Pair("Gris", 0xFF6B7480.toInt())
        )
    }

    /** Colores de la carcasa para pintar las barras del sistema. */
    fun bodyTop(): Int = if (dark) darkPal.body1 else light.body1
    fun bodyBottom(): Int = if (dark) darkPal.body2 else light.body2

    var listener: Listener? = null
    var dark = false
    var accent = 0xFF2F7FE0.toInt()
    var lockMode = false
    var title = "Menú"
    var rows: List<Row> = emptyList()
    var selIndex = 0
    var nowMode = false
    var nTitle = ""
    var nSub = ""
    var nMode = ""
    var progress = 0f
    var curText = "0:00"
    var lenText = "0:00"
    var playing = false
    var cover: Bitmap? = null

    private var first = 0
    private val fp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private val inner = RectF()
    private val path = Path()

    // Geometría de la rueda, para los toques.
    private var wcx = 0f
    private var wcy = 0f
    private var wr = 1f

    override fun onDraw(c: Canvas) {
        val p = if (dark) darkPal else light
        val w = width.toFloat()
        val h = height.toFloat()
        // La carcasa ocupa todo el ancho; si sobra alto, crece la pantalla.
        val e = minOf(w / 21f, h / 33f)
        val hh = h / e

        fp.style = Paint.Style.FILL
        fp.shader = LinearGradient(0f, 0f, w, h, p.body1, p.body2, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, fp)
        fp.shader = null

        // Pantalla
        val screenE = (hh - 21f).coerceIn(12f, 19f)
        val extra = maxOf(hh - 21f - screenE, 0f)
        val dw = 21f * e
        val dx = (w - dw) / 2f
        val sl = dx + 1.5f * e
        val st = 1.6f * e
        val sw = dw - 3f * e
        val sh = screenE * e
        rect.set(sl, st, sl + sw, st + sh)
        fp.color = 0xFF08080A.toInt()
        c.drawRoundRect(rect, 0.7f * e, 0.7f * e, fp)
        inner.set(sl + 0.3f * e, st + 0.3f * e, sl + sw - 0.3f * e, st + sh - 0.3f * e)
        fp.color = if (lockMode) 0xFF050506.toInt() else p.scr
        c.drawRoundRect(inner, 0.45f * e, 0.45f * e, fp)

        if (!lockMode) {
            c.save()
            path.reset()
            path.addRoundRect(inner, 0.45f * e, 0.45f * e, Path.Direction.CW)
            c.clipPath(path)
            drawScreen(c, p, e)
            c.restore()
        }

        drawWheel(c, p, e, w / 2f, st + sh + (2.6f + extra * 0.5f) * e + 7.5f * e)
    }

    private fun drawScreen(c: Canvas, p: Pal, e: Float) {
        // Cabecera
        val headH = 2f * e
        fp.shader = LinearGradient(0f, inner.top, 0f, inner.top + headH, p.h1, p.h2, Shader.TileMode.CLAMP)
        c.drawRect(inner.left, inner.top, inner.right, inner.top + headH, fp)
        fp.shader = null
        text(c, title, inner.left + 0.6f * e, inner.top + headH / 2f, 0.85f * e, p.ink, true, Paint.Align.LEFT)
        // Indicador de reproducción dibujado (sin depender de símbolos de la fuente)
        fp.color = p.ink
        val iy = inner.top + headH / 2f
        val ix = inner.right - 1.4f * e
        if (playing) {
            tri(c, ix, iy, 0.7f * e, 0.8f * e, true)
        } else {
            rect.set(ix, iy - 0.4f * e, ix + 0.22f * e, iy + 0.4f * e)
            c.drawRect(rect, fp)
            rect.set(ix + 0.48f * e, iy - 0.4f * e, ix + 0.7f * e, iy + 0.4f * e)
            c.drawRect(rect, fp)
        }

        val top = inner.top + headH
        if (nowMode) {
            drawNow(c, p, e, top)
            return
        }

        val rowH = 2.1f * e
        val visible = maxOf(1, ((inner.bottom - top) / rowH).toInt())
        if (selIndex < first) first = selIndex
        if (selIndex >= first + visible) first = selIndex - visible + 1
        if (first < 0) first = 0

        var i = first
        while (i < rows.size && i <= first + visible) {
            val y = top + (i - first) * rowH
            val on = i == selIndex
            if (on) {
                fp.color = accent
                c.drawRect(inner.left, y, inner.right, y + rowH, fp)
            }
            val ink = if (on) 0xFFFFFFFF.toInt() else p.ink
            val mut = if (on) 0xFFE6F0FF.toInt() else p.mut
            val row = rows[i]
            val rightW: Float
            val sw = row.swatch
            if (sw != null) {
                val ccx = inner.right - 1.3f * e
                val ccy = y + rowH / 2f
                fp.style = Paint.Style.FILL
                fp.color = sw
                c.drawCircle(ccx, ccy, 0.6f * e, fp)
                fp.style = Paint.Style.STROKE
                fp.strokeWidth = 0.12f * e
                fp.color = if (on) 0xFFFFFFFF.toInt() else p.mut
                c.drawCircle(ccx, ccy, 0.6f * e, fp)
                fp.style = Paint.Style.FILL
                rightW = 1.8f * e
            } else {
                val right = row.right ?: "›"
                rightW = textW(right, 0.8f * e)
                text(c, right, inner.right - 0.7f * e, y + rowH / 2f, 0.8f * e, mut, false, Paint.Align.RIGHT)
            }
            val avail = inner.width() - 1.4f * e - rightW - 0.5f * e
            tp.textSize = 0.92f * e
            val label = TextUtils.ellipsize(row.label, tp, avail, TextUtils.TruncateAt.END).toString()
            text(c, label, inner.left + 0.7f * e, y + rowH / 2f, 0.92f * e, ink, false, Paint.Align.LEFT)
            i++
        }
    }

    private fun drawNow(c: Canvas, p: Pal, e: Float, top: Float) {
        val ax = inner.left + 0.8f * e
        val ay = top + 0.7f * e
        val art = 5.6f * e
        rect.set(ax, ay, ax + art, ay + art)
        fp.shader = LinearGradient(
            ax, ay, ax + art, ay + art,
            intArrayOf(0xFFFF9A5A.toInt(), 0xFFC2417A.toInt(), 0xFF4A3B8F.toInt()),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        c.drawRoundRect(rect, 0.4f * e, 0.4f * e, fp)
        fp.shader = null
        val cv = cover
        if (cv != null) {
            c.save()
            path.reset()
            path.addRoundRect(rect, 0.4f * e, 0.4f * e, Path.Direction.CW)
            c.clipPath(path)
            c.drawBitmap(cv, null, rect, bmpPaint)
            c.restore()
        }

        val tx = ax + art + 0.8f * e
        val avail = inner.right - 0.8f * e - tx
        tp.textSize = 0.95f * e
        tp.isFakeBoldText = true
        val t1 = TextUtils.ellipsize(nTitle, tp, avail, TextUtils.TruncateAt.END).toString()
        tp.isFakeBoldText = false
        tp.textSize = 0.8f * e
        val t2 = TextUtils.ellipsize(nSub, tp, avail, TextUtils.TruncateAt.END).toString()
        text(c, t1, tx, ay + 1.2f * e, 0.95f * e, p.ink, true, Paint.Align.LEFT)
        text(c, t2, tx, ay + 2.6f * e, 0.8f * e, p.mut, false, Paint.Align.LEFT)
        text(c, nMode, tx, ay + 3.7f * e, 0.8f * e, p.mut, false, Paint.Align.LEFT)

        val by = ay + art + 1.0f * e
        val bl = inner.left + 0.8f * e
        val br = inner.right - 0.8f * e
        val bh = 0.45f * e
        rect.set(bl, by, br, by + bh)
        fp.color = 0x4D808080
        c.drawRoundRect(rect, bh, bh, fp)
        val fill = bl + (br - bl) * progress.coerceIn(0f, 1f)
        if (fill > bl) {
            rect.set(bl, by, fill, by + bh)
            fp.color = accent
            c.drawRoundRect(rect, bh, bh, fp)
        }
        text(c, curText, bl, by + 1.4f * e, 0.72f * e, p.mut, false, Paint.Align.LEFT)
        text(c, lenText, br, by + 1.4f * e, 0.72f * e, p.mut, false, Paint.Align.RIGHT)
    }

    private fun drawWheel(c: Canvas, p: Pal, e: Float, cx: Float, cy: Float) {
        val r = 7.5f * e
        wcx = cx
        wcy = cy
        wr = r

        fp.shader = RadialGradient(cx, cy - r * 0.3f, r * 1.3f, p.w1, p.w2, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r, fp)
        fp.shader = null

        // Etiquetas
        text(c, "MENU", cx, cy - r + 1.65f * e, 0.72f * e, p.label, true, Paint.Align.CENTER)
        fp.color = p.label
        val s = 1.2f * e
        val nextX = cx + r - 1.8f * e
        tri(c, nextX - s * 0.5f, cy, s * 0.5f, s * 0.7f, true)
        tri(c, nextX, cy, s * 0.5f, s * 0.7f, true)
        val prevX = cx - r + 1.8f * e
        tri(c, prevX, cy, s * 0.5f, s * 0.7f, false)
        tri(c, prevX - s * 0.5f, cy, s * 0.5f, s * 0.7f, false)
        val by = cy + r - 1.8f * e
        tri(c, cx - s * 0.6f, by, s * 0.5f, s * 0.7f, true)
        rect.set(cx + s * 0.1f, by - s * 0.35f, cx + s * 0.1f + s * 0.16f, by + s * 0.35f)
        c.drawRect(rect, fp)
        rect.set(cx + s * 0.4f, by - s * 0.35f, cx + s * 0.4f + s * 0.16f, by + s * 0.35f)
        c.drawRect(rect, fp)

        // Botón central
        val cr = 2.9f * e
        fp.shader = RadialGradient(cx, cy - cr * 0.4f, cr * 1.4f, p.c1, p.c2, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, cr, fp)
        fp.shader = null
        fp.style = Paint.Style.STROKE
        fp.strokeWidth = 0.06f * e
        fp.color = 0x2E000000
        c.drawCircle(cx, cy, cr, fp)
        fp.style = Paint.Style.FILL
    }

    private fun tri(c: Canvas, x: Float, cy: Float, wd: Float, hh: Float, right: Boolean) {
        path.reset()
        if (right) {
            path.moveTo(x, cy - hh / 2f)
            path.lineTo(x + wd, cy)
            path.lineTo(x, cy + hh / 2f)
        } else {
            path.moveTo(x + wd, cy - hh / 2f)
            path.lineTo(x, cy)
            path.lineTo(x + wd, cy + hh / 2f)
        }
        path.close()
        c.drawPath(path, fp)
    }

    private fun textW(s: String, size: Float): Float {
        tp.textSize = size
        tp.isFakeBoldText = false
        return tp.measureText(s)
    }

    private fun text(
        c: Canvas, s: String, x: Float, cy: Float, size: Float,
        color: Int, bold: Boolean, align: Paint.Align
    ) {
        tp.textSize = size
        tp.color = color
        tp.isFakeBoldText = bold
        tp.textAlign = align
        val fm = tp.fontMetrics
        c.drawText(s, x, cy - (fm.ascent + fm.descent) / 2f, tp)
    }

    // ---- Toques ----
    private var mode = 0 // 0 nada, 1 aro, 2 centro
    private var lastA = 0f
    private var acc = 0f
    private var moved = 0f
    private var sx = 0f
    private var sy = 0f

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (lockMode) return false
        val step = Math.PI.toFloat() / 10f
        val action = ev.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            val dx = ev.x - wcx
            val dy = ev.y - wcy
            val d = hypot(dx, dy)
            mode = if (d <= wr * 0.387f) 2 else if (d <= wr) 1 else 0
            if (mode == 0) return false
            lastA = atan2(dy, dx)
            acc = 0f
            moved = 0f
            sx = ev.x
            sy = ev.y
            return true
        }
        if (action == MotionEvent.ACTION_MOVE && mode == 1) {
            val a = atan2(ev.y - wcy, ev.x - wcx)
            var d = a - lastA
            val pi = Math.PI.toFloat()
            if (d > pi) d -= 2f * pi
            if (d < -pi) d += 2f * pi
            lastA = a
            acc += d
            moved += abs(d)
            while (acc > step) {
                acc -= step
                listener?.onStep(1)
            }
            while (acc < -step) {
                acc += step
                listener?.onStep(-1)
            }
            return true
        }
        if (action == MotionEvent.ACTION_UP) {
            if (mode == 2) {
                if (hypot(ev.x - wcx, ev.y - wcy) <= wr * 0.387f) listener?.onSelect()
            } else if (mode == 1 && moved < 0.25f) {
                val deg = Math.toDegrees(atan2(sy - wcy, sx - wcx).toDouble())
                if (deg > -135 && deg <= -45) listener?.onMenu()
                else if (deg > -45 && deg <= 45) listener?.onNext()
                else if (deg > 45 && deg <= 135) listener?.onPlayPause()
                else listener?.onPrev()
            }
            mode = 0
            return true
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            mode = 0
            return true
        }
        return true
    }
}
