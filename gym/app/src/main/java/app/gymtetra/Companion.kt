package app.gymtetra

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.View
import java.util.Calendar
import java.util.Random

/** Estado compartido del compañero entre pantallas. */
object Msgs {
    val home = listOf("¿Listo para hoy?", "Constancia gana a intensidad.", "Revisa el calendario.", "Toma agua antes de empezar.", "Calienta 5 minutos.")
    val activity = listOf("Aquí está tu sesión de hoy.", "Una serie a la vez.", "Anota cada serie.", "Descansa lo justo entre series.", "Técnica antes que peso.")
    val routines = listOf("Toca una rutina para editarla.", "Una rutina clara ayuda a no dudar.", "Marca los días que entrenas.", "Mejor pocas rutinas y constantes.")
    val editor = listOf("Marca los días y agrega ejercicios.", "Toca el cuerpo para elegir músculos.", "Ponle un nombre fácil de ubicar.", "Agrega series y repeticiones.")
    val progress = listOf("Así va tu progreso.", "Compara semanas, no días.", "Más series, más volumen.", "Los números no mienten.", "Revisa qué músculo descuidas.")
    val settings = listOf("Elemental. Aquí ajustas todo; yo investigo.", "Cambia el color si quieres.", "Respalda tus datos seguido.", "Puedes repetir la visita guiada.")
}

object Buddy {
    var greeted = false
    var celebrated = ""
    var pendingAnim: String? = null
    var pendingText: String? = null

    fun pending(anim: String, text: String?) {
        pendingAnim = anim
        pendingText = text
    }

    val rnd = Random()

    fun greeting(): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when {
            h < 6 -> "Madrugando"
            h < 12 -> "Buenos días"
            h < 19 -> "Buenas tardes"
            else -> "Buenas noches"
        }
    }

    fun <T> pick(l: List<T>): T = l[rnd.nextInt(l.size)]

    val pokeAnims = listOf("wave", "flex", "jump", "dance", "stretch", "look")
    val pokeLines = listOf(
        "¡Eso, constancia!", "Un día a la vez.", "Agua y a seguir.",
        "Hoy cuenta.", "Buena técnica primero.", "Tú puedes con una serie más."
    )
}

/** Dibuja y anima al compañero con los cuadros de [Frames]. */
class MascotView(c: Context) : View(c) {
    /** Animación de fondo (se repite sin parar). */
    var base = "idle"
    /** Animaciones al azar mientras está en reposo. Vacío = ninguna. */
    var pool: List<String> = emptyList()
    var bubbleOn = true
    var centered = false
    /** Primera fila que se dibuja; recorta el aire de arriba (0 = todo, para el aura). */
    var topRow = 6
    /** Frases al tocarlo. */
    var tapLines: List<String> = Buddy.pokeLines
    var tapAnims: List<String> = Buddy.pokeAnims

    private var cur = "idle"
    private var curRepeat = -1
    private var startAt = 0L
    private val queue = ArrayList<Pair<String, Int>>()
    private var nextRandom = 0L
    private var bubble: String? = null
    private var bubbleUntil = 0L
    private var layout: StaticLayout? = null
    private var layoutW = 0

    private val px = Paint()
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val tail = Path()
    private var started = false
    private var played = false

    private val tick = object : Runnable {
        override fun run() {
            advance()
            invalidate()
            postOnAnimationDelayed(this, 66)
        }
    }

    init {
        px.isAntiAlias = false
        px.style = Paint.Style.FILL
        bg.color = 0xFFF2F2F6.toInt()
        tp.color = 0xFF1A1A1F.toInt()
        tp.isFakeBoldText = true
        tp.textSize = 13f * resources.displayMetrics.scaledDensity
        setOnClickListener { poke() }
    }

    private fun now(): Long = SystemClock.uptimeMillis()

    private fun reps(name: String): Int = when (name) {
        "dance", "walk" -> 4
        "lift", "curl", "squat", "point" -> 3
        "sleep", "rest" -> 3
        "sherlock", "cheer" -> 2
        else -> 1
    }

    fun play(name: String, repeat: Int = 1) {
        if (Frames.ALL[name] == null) return
        played = true
        cur = name
        curRepeat = repeat
        startAt = now()
        invalidate()
    }

    /** Reproduce varias animaciones seguidas; si la última tiene -1, se queda en bucle. */
    fun seq(vararg steps: Pair<String, Int>) {
        queue.clear()
        for (i in 1 until steps.size) queue.add(steps[i])
        play(steps[0].first, steps[0].second)
    }

    fun react(name: String, text: String? = null) {
        if (text != null) say(text)
        seq(Pair(name, reps(name)), Pair(base, -1))
        nextRandom = now() + 5000
    }

    fun say(t: String?, ms: Long = 5500) {
        bubble = t
        bubbleUntil = now() + ms
        layout = null
        invalidate()
    }

    fun poke() {
        react(Buddy.pick(tapAnims), if (bubbleOn) Buddy.pick(tapLines) else null)
    }

    fun start() {
        if (started) return
        started = true
        if (!played) {
            cur = base
            curRepeat = -1
            startAt = now()
        }
        nextRandom = now() + 3000 + Buddy.rnd.nextInt(3000)
    }

    private fun advance() {
        val t = now()
        val d = Frames.ALL[cur] ?: return
        if (curRepeat > 0 && t - startAt >= d.cycle.toLong() * curRepeat) {
            if (queue.isNotEmpty()) {
                val n = queue.removeAt(0)
                play(n.first, n.second)
            } else {
                play(base, -1)
            }
        } else if (cur == base && curRepeat == -1 && queue.isEmpty() && pool.isNotEmpty() && t >= nextRandom) {
            val p = Buddy.pick(pool)
            seq(Pair(p, reps(p)), Pair(base, -1))
            nextRandom = t + 3500 + Buddy.rnd.nextInt(4000)
        }
        if (bubble != null && t > bubbleUntil) {
            bubble = null
            layout = null
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        start()
        removeCallbacks(tick)
        postOnAnimation(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    private fun col(ch: Char): Int = when (ch) {
        'K', 'E' -> 0xFF16161D.toInt()
        'W' -> 0xFFFFFFFF.toInt()
        'L' -> 0xFFD2CFEE.toInt()
        'A' -> Pal.ORANGE
        'T' -> 0xFF2DD4BF.toInt()
        'Y' -> 0xFFFFD42A.toInt()
        'y' -> 0xFFFFF08A.toInt()
        'N' -> 0xFF8B5E3C.toInt()
        'n' -> 0xFF623E20.toInt()
        'h' -> 0xFFC9AA76.toInt()
        'j' -> 0xFF967646.toInt()
        'D' -> 0xFF4A4A58.toInt()
        'G' -> 0xFFA0A0B0.toInt()
        'B' -> 0xFF60A5FA.toInt()
        'S' -> 0xFFFFFACD.toInt()
        'Z' -> 0xFFBED7FF.toInt()
        'p' -> 0xFFFF6FB5.toInt()
        'q' -> 0xFF22D3EE.toInt()
        'r' -> 0xFFFF5A5F.toInt()
        's' -> 0xFFA3E635.toInt()
        'z' -> 0xFFD7F5FF.toInt()
        'b' -> 0xFFBFE9FF.toInt()
        'u' -> 0xCDFFEC78.toInt()
        'v' -> 0x6EFFC828.toInt()
        'k' -> 0x5A000000.toInt()
        else -> 0
    }

    override fun onDraw(cv: Canvas) {
        val d = Frames.ALL[cur] ?: return
        val el = (now() - startAt).toInt()
        val inCycle = if (d.cycle > 0) el % d.cycle else 0
        var idx = 0
        var acc = 0
        for (i in d.ms.indices) {
            acc += d.ms[i]
            if (inCycle < acc) {
                idx = i
                break
            }
            idx = i
        }
        val f = d.frames[idx]
        val gw = Frames.GW
        val gh = Frames.GH
        val rowsShown = gh - topRow - 1
        val u = maxOf(1, minOf((height - paddingTop - paddingBottom) / rowsShown, width / gw))
        val sw = gw * u
        val ox = if (centered) (width - sw) / 2 else paddingLeft + dpi(4)
        val oy = height - (gh - 1) * u
        for (y in topRow until gh - 1) {
            var x = 0
            while (x < gw) {
                val ch = f[y * gw + x]
                if (ch == '.') {
                    x++
                    continue
                }
                var x1 = x + 1
                while (x1 < gw && f[y * gw + x1] == ch) x1++
                px.color = col(ch)
                cv.drawRect(
                    (ox + x * u).toFloat(), (oy + y * u).toFloat(),
                    (ox + x1 * u).toFloat(), (oy + (y + 1) * u).toFloat(), px
                )
                x = x1
            }
        }
        drawBubble(cv, ox + sw, oy + topRow * u, u)
    }

    private fun dpi(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun drawBubble(cv: Canvas, spriteRight: Int, spriteTop: Int, u: Int) {
        val t = bubble ?: return
        if (!bubbleOn || centered) return
        val left = spriteRight + dpi(12)
        val maxW = width - left - dpi(8)
        if (maxW < dpi(90)) return
        if (layout == null || layoutW != maxW - dpi(24)) {
            layoutW = maxW - dpi(24)
            layout = StaticLayout.Builder.obtain(t, 0, t.length, tp, layoutW)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
        }
        val l = layout ?: return
        var tw = 0f
        for (i in 0 until l.lineCount) tw = maxOf(tw, l.getLineWidth(i))
        val bw = tw + dpi(24)
        val bh = l.height + dpi(20).toFloat()
        val cy = height / 2f
        rect.set(left.toFloat(), cy - bh / 2f, left + bw, cy + bh / 2f)
        cv.drawRoundRect(rect, dpi(12).toFloat(), dpi(12).toFloat(), bg)
        tail.reset()
        tail.moveTo(left + 1f, cy - dpi(6))
        tail.lineTo(left - dpi(8).toFloat(), cy)
        tail.lineTo(left + 1f, cy + dpi(6))
        tail.close()
        cv.drawPath(tail, bg)
        cv.save()
        cv.translate(left + dpi(12).toFloat(), cy - l.height / 2f)
        l.draw(cv)
        cv.restore()
    }
}
