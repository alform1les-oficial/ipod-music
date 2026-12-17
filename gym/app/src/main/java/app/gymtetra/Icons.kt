package app.gymtetra

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/** Íconos simples de la barra inferior, dibujados en una cuadrícula de 24 x 24. */
class NavIcon(c: Context, private val kind: Int) : View(c) {
    var color: Int = Pal.MUTED
        set(v) {
            field = v
            invalidate()
        }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    override fun onDraw(cv: Canvas) {
        val s = minOf(width, height) / 24f
        cv.save()
        cv.translate((width - 24f * s) / 2f, (height - 24f * s) / 2f)
        cv.scale(s, s)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        p.color = color
        path.reset()
        when (kind) {
            0 -> { // inicio: casa
                path.moveTo(3f, 11f); path.lineTo(12f, 3.5f); path.lineTo(21f, 11f)
                path.moveTo(5.5f, 9.5f); path.lineTo(5.5f, 20f); path.lineTo(18.5f, 20f); path.lineTo(18.5f, 9.5f)
                path.moveTo(10f, 20f); path.lineTo(10f, 14f); path.lineTo(14f, 14f); path.lineTo(14f, 20f)
            }
            1 -> { // actividad: pulso
                path.moveTo(2f, 12f); path.lineTo(7f, 12f); path.lineTo(9.5f, 5f); path.lineTo(14f, 19f)
                path.lineTo(16.5f, 12f); path.lineTo(22f, 12f)
            }
            2 -> { // rutinas: lista
                path.moveTo(9f, 6f); path.lineTo(21f, 6f)
                path.moveTo(9f, 12f); path.lineTo(21f, 12f)
                path.moveTo(9f, 18f); path.lineTo(21f, 18f)
                path.moveTo(3.5f, 6f); path.lineTo(4.5f, 6f)
                path.moveTo(3.5f, 12f); path.lineTo(4.5f, 12f)
                path.moveTo(3.5f, 18f); path.lineTo(4.5f, 18f)
            }
            else -> { // progreso: barras
                path.moveTo(5f, 20f); path.lineTo(5f, 13f)
                path.moveTo(12f, 20f); path.lineTo(12f, 5f)
                path.moveTo(19f, 20f); path.lineTo(19f, 9f)
            }
        }
        cv.drawPath(path, p)
        cv.restore()
    }
}
