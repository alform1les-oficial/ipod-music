package app.pasatiempos

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.util.Locale

/** Utilidades de dibujo con estética pixel. */
object G {
    val DARK = 0xFF0F380F.toInt()
    val MID = 0xFF306230.toInt()
    val LIGHT = 0xFF8BAC0F.toInt()
    val BG = 0xFF9BBC0F.toInt()
    val HI = 0xFFC7E08A.toInt()

    /** Fuente pequeña y muy legible (Press Start 2P). Usar tamaños múltiplos de 8. */
    var font: Typeface = Typeface.DEFAULT_BOLD

    /** Fuente decorativa para títulos grandes (Pixelify Sans). */
    var big: Typeface = Typeface.DEFAULT_BOLD
    private val p = Paint()
    private val path = Path()
    private val rf = RectF()

    fun init(ctx: Context) {
        big = try {
            Typeface.createFromAsset(ctx.assets, "fonts/PixelifySans-Bold.ttf")
        } catch (e: Exception) {
            Typeface.DEFAULT_BOLD
        }
        font = try {
            Typeface.createFromAsset(ctx.assets, "fonts/PressStart2P-Regular.ttf")
        } catch (e: Exception) {
            Typeface.DEFAULT_BOLD
        }
    }

    fun rect(c: Canvas, l: Float, t: Float, r: Float, b: Float, color: Int) {
        p.reset()
        p.color = color
        c.drawRect(l, t, r, b, p)
    }

    fun frame(c: Canvas, l: Float, t: Float, r: Float, b: Float, w: Float, color: Int) {
        rect(c, l, t, r, t + w, color)
        rect(c, l, b - w, r, b, color)
        rect(c, l, t, l + w, b, color)
        rect(c, r - w, t, r, b, color)
    }

    /** Rectángulo con esquinas escalonadas (pixel). */
    fun stepRect(c: Canvas, l: Float, t: Float, r: Float, b: Float, s: Float, color: Int) {
        rect(c, l, t + 3 * s, r, b - 3 * s, color)
        rect(c, l + s, t + s, r - s, b - s, color)
        rect(c, l + 2 * s, t, r - 2 * s, b, color)
    }

    fun circle(c: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        p.reset()
        p.color = color
        c.drawCircle(cx, cy, r, p)
    }

    fun pill(c: Canvas, cx: Float, cy: Float, w: Float, h: Float, color: Int) {
        p.reset()
        p.color = color
        rf.set(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
        c.drawRoundRect(rf, h / 2f, h / 2f, p)
    }

    fun line(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, w: Float, color: Int) {
        p.reset()
        p.color = color
        p.strokeWidth = w
        c.drawLine(x0, y0, x1, y1, p)
    }

    fun tri(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, color: Int) {
        p.reset()
        p.color = color
        path.reset()
        path.moveTo(x1, y1)
        path.lineTo(x2, y2)
        path.lineTo(x3, y3)
        path.close()
        c.drawPath(path, p)
    }

    fun text(
        c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int,
        align: Paint.Align = Paint.Align.LEFT
    ) {
        p.reset()
        p.typeface = font
        p.textSize = size
        p.color = color
        p.textAlign = align
        c.drawText(s, x, y, p)
    }

    fun textBig(
        c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int,
        align: Paint.Align = Paint.Align.LEFT
    ) {
        p.reset()
        p.typeface = big
        p.textSize = size
        p.color = color
        p.textAlign = align
        c.drawText(s, x, y, p)
    }

    fun shadowBig(
        c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, shadow: Int,
        align: Paint.Align = Paint.Align.LEFT
    ) {
        val o = if (size * 0.08f > 2f) size * 0.08f else 2f
        textBig(c, s, x + o, y + o, size, shadow, align)
        textBig(c, s, x, y, size, color, align)
    }

    fun textW(s: String, size: Float): Float {
        p.reset()
        p.typeface = font
        p.textSize = size
        return p.measureText(s)
    }

    fun shadowText(
        c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, shadow: Int,
        align: Paint.Align = Paint.Align.LEFT
    ) {
        val o = if (size * 0.08f > 2f) size * 0.08f else 2f
        text(c, s, x + o, y + o, size, shadow, align)
        text(c, s, x, y, size, color, align)
    }

    /** Texto grueso con contorno, sombra y degradado vertical. */
    fun fancy(
        c: Canvas, s: String, cx: Float, base: Float, size: Float,
        top: Int, bottom: Int, outline: Int, shadow: Int
    ) {
        val off = size * 0.10f
        p.reset()
        p.isAntiAlias = true
        p.typeface = big
        p.textSize = size
        p.textAlign = Paint.Align.CENTER
        p.style = Paint.Style.STROKE
        p.strokeJoin = Paint.Join.ROUND
        p.strokeWidth = size * 0.20f
        p.color = shadow
        c.drawText(s, cx, base + off, p)
        p.color = outline
        c.drawText(s, cx, base, p)
        p.style = Paint.Style.FILL
        p.strokeWidth = 0f
        p.shader = LinearGradient(0f, base - size * 0.75f, 0f, base, top, bottom, Shader.TileMode.CLAMP)
        c.drawText(s, cx, base, p)
    }

    /** Dibuja un sprite hecho con '#', cada '#' es un cuadro de px x px. */
    fun sprite(c: Canvas, rows: Array<String>, x: Float, y: Float, px: Float, color: Int) {
        p.reset()
        p.color = color
        for (j in rows.indices) {
            val row = rows[j]
            for (i in row.indices) {
                if (row[i] == '#') {
                    c.drawRect(x + i * px, y + j * px, x + (i + 1) * px, y + (j + 1) * px, p)
                }
            }
        }
    }

    /** Cuadro de mensaje centrado dentro del LCD. */
    fun box(c: Canvas, w: Float, h: Float, lines: List<String>, ignored: Float = 16f) {
        val size = 16f
        var mw = 0f
        for (l in lines) {
            val tw = textW(l, size)
            if (tw > mw) mw = tw
        }
        val bw = mw + 36f
        val lh = size + 10f
        val bh = lines.size * lh + 20f
        val l = (w - bw) / 2f
        val t = (h - bh) / 2f
        rect(c, l - 3f, t - 3f, l + bw + 3f, t + bh + 3f, DARK)
        rect(c, l, t, l + bw, t + bh, BG)
        frame(c, l + 4f, t + 4f, l + bw - 4f, t + bh - 4f, 2f, MID)
        for (i in lines.indices) {
            text(c, lines[i], w / 2f, t + 14f + (i + 1) * lh - 10f, size, DARK, Paint.Align.CENTER)
        }
    }

    fun fmt(secs: Int): String = String.format(Locale.US, "%02d:%02d", secs / 60, secs % 60)
}
