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
    /** Entrada animada: "glide", "drop" o "swing". */
    private var intro: String? = null
    private var introAt = 0L
    private val introMs = 1700L
    private val rope = Paint(Paint.ANTI_ALIAS_FLAG)

    fun playIntro(kind: String, text: String?) {
        intro = kind
        introAt = now()
        bubble = null
        layout = null
        postDelayed({
            intro = null
            if (text != null) say(text, 7000)
            invalidate()
        }, introMs)
        invalidate()
    }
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
        "poof", "fire", "log", "rope", "cards" -> 1
        "hero", "acro" -> 3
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

    private var stageRun = 0

    /** "El señor de la noche": aparece palabra por palabra y alarga la E final. */
    private fun sayNight(t: String) {
        val run = ++stageRun
        val rest = t.removePrefix(Streak.NIGHT).trimEnd()
        val tail = if (rest.isEmpty()) "" else " $rest"
        val steps = ArrayList<Pair<String, Long>>()
        steps.add(Pair("El", 0L))
        steps.add(Pair("El señor", 650L))
        steps.add(Pair("El señor de la", 650L))
        steps.add(Pair("El señor de la noche", 650L))
        for (n in 1..6) steps.add(Pair("El señor de la noch" + "e".repeat(n + 1) + (if (n == 6) " ♪" else "") + (if (n == 6) tail else ""), if (n == 1) 450L else 160L))
        var at = 0L
        for ((txt, gap) in steps) {
            at += gap
            val last = txt.length == steps.last().first.length
            postDelayed({ if (run == stageRun) setBubble(txt, if (last) 6000 else 4000) }, at)
        }
    }

    fun say(t: String?, ms: Long = 5500) {
        if (t != null && t.startsWith(Streak.NIGHT)) {
            sayNight(t)
            return
        }
        stageRun++
        setBubble(t, ms)
    }

    private fun setBubble(t: String?, ms: Long) {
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
        'C' -> 0xFF7A46BE.toInt()
        'c' -> 0xFF46267A.toInt()
        'M' -> 0xFFECEDF4.toInt()
        'e' -> 0xFF3078FF.toInt()
        'f' -> 0xFFA5D4FF.toInt()
        'g' -> 0xFFE4283E.toInt()
        'm' -> 0xFFFF969B.toInt()
        'i' -> 0xFFCDD4E8.toInt()
        'o' -> 0xFFFAFCFF.toInt()
        'x' -> 0xFF7882AF.toInt()
        'P' -> 0xFF3CAA64.toInt()
        'a' -> 0xFF1E643C.toInt()
        'l' -> 0xFF5A693C.toInt()
        'd' -> 0xFF374128.toInt()
        'H' -> 0x6EFFFFFF.toInt()
        'J' -> 0x37FFFFFF.toInt()
        'U' -> 0xCD6EB9FF.toInt()
        'V' -> 0x73286EFF.toInt()
        'R' -> 0xCDFF786E.toInt()
        'Q' -> 0x73E11E32.toInt()
        'I' -> 0xCDF0F4FF.toInt()
        'O' -> 0x73AAB6EB.toInt()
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
        val gw = d.gw
        val gh = Frames.GH
        val rowsShown = gh - topRow - 1
        val u = maxOf(1, minOf((height - paddingTop - paddingBottom) / rowsShown, width / gw))
        val sw = gw * u
        val ox = if (centered) (width - sw) / 2 else paddingLeft + dpi(4)
        val oy = height - (gh - 1) * u
        var offX = 0f
        var offY = 0f
        var flip = false
        var ropeFrom: FloatArray? = null
        val cxs = ox + sw / 2f
        val topY = (oy + topRow * u).toFloat()
        val itk = intro
        if (itk != null) {
            val t = ((now() - introAt).toFloat() / introMs).coerceIn(0f, 1f)
            val e = 1f - (1f - t) * (1f - t)
            val h = height.toFloat()
            when (itk) {
                "glide" -> {
                    offY = -(1f - e) * h * 1.2f
                    offX = Math.sin(t * Math.PI * 3).toFloat() * (1f - t) * dpi(80)
                }
                "drop" -> {
                    offY = -(1f - e) * h * 1.2f
                    flip = t < 0.88f
                    ropeFrom = floatArrayOf(cxs, 0f, cxs, topY + offY + u)
                }
                "swing" -> {
                    val l = h * 1.05f
                    val a = 0.95f * (1f - t) * Math.cos(t * Math.PI * 2.5).toFloat()
                    offX = l * Math.sin(a.toDouble()).toFloat()
                    offY = l * Math.cos(a.toDouble()).toFloat() - l
                    ropeFrom = floatArrayOf(cxs, topY - l, cxs + offX, topY + offY + u)
                }
            }
        }
        val rp = ropeFrom
        if (rp != null) {
            rope.color = 0xFFE8E8F0.toInt()
            rope.strokeWidth = maxOf(2f, u * 0.5f)
            cv.drawLine(rp[0], rp[1], rp[2], rp[3], rope)
        }
        cv.save()
        cv.translate(offX, offY)
        for (y in topRow until gh - 1) {
            val ry = if (flip) topRow + gh - 2 - y else y
            var x = 0
            while (x < gw) {
                val ch = f[ry * gw + x]
                if (ch == '.') {
                    x++
                    continue
                }
                var x1 = x + 1
                while (x1 < gw && f[ry * gw + x1] == ch) x1++
                px.color = col(ch)
                cv.drawRect(
                    (ox + x * u).toFloat(), (oy + y * u).toFloat(),
                    (ox + x1 * u).toFloat(), (oy + (y + 1) * u).toFloat(), px
                )
                x = x1
            }
        }
        cv.restore()
        if (intro == null) drawBubble(cv, ox + sw, oy + topRow * u, u)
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

/** Racha de días seguidos entrenando y sus guiños. */
object Streak {
    const val NIGHT = "El señor de la noche ♪"
    class Tier(
        val min: Int, val anim: String, val intro: String?, val form: String,
        val lines: List<String>,
        val scenes: List<String> = emptyList()
    )

    val DB = listOf("teleport", "fly", "kame_f", "kame_ok", "kame_clash", "monkey", "pod", "staff", "sword", "gi")
    fun isIntro(s: String) = s == "glide" || s == "drop" || s == "swing"

    val TIERS = listOf(
        Tier(7, "clone", null, "golden", listOf("¡Clon de sombra! Entre dos pesa menos.", "Mi clon cuenta las series.", "Una semana seguida. ¡Eso es!"), listOf("clone", "poof", "fire", "log", "rope", "cards")),
        Tier(14, "hero", null, "golden", listOf(NIGHT, "Dos semanas. La ciudad duerme; yo entreno.", "Justicia y una serie más."), listOf("glide", "muscle", "hook", "moto")),
        Tier(21, "acro", null, "golden", listOf("Un gran poder trae una gran responsabilidad.", "Tres semanas colgado de la constancia.", "Me columpio, pero no me salto series."), listOf("drop", "glider", "swing", "tail", "sparks", "bench")),
        Tier(30, "blue", null, "blue", listOf("Un mes. Modo azul activado.", "30 días: el aura ya es azul.", "Esto ya es otro nivel."), DB),
        Tier(45, "red", null, "red", listOf("45 días. Modo rojo divino.", "El aura se puso roja. No pares.", "Fuerza de otro mundo."), DB),
        Tier(60, "ui", null, "ui", listOf("Dos meses. El cuerpo ya sabe qué hacer.", "Instinto superior activado.", "Sin pensar, solo entrenar.")), DB)
    )

    fun current(): Int {
        val days = HashSet<String>()
        for (l in Store.logs) if (l.active()) days.add(l.date)
        val c = Calendar.getInstance()
        if (Store.keyOf(c) !in days) c.add(Calendar.DAY_OF_MONTH, -1)
        var n = 0
        while (Store.keyOf(c) in days) {
            n++
            c.add(Calendar.DAY_OF_MONTH, -1)
        }
        return n
    }

    private val sceneLines = mapOf(
        "poof" to listOf("¡Aparición en una nube!", "Teletransporte de entrenamiento."),
        "fire" to listOf("¡Bola de fuego!", "Casi sale… ¡lo intento mañana!"),
        "log" to listOf("¡Sustitución! Ese era un tronco.", "Me cambié por un tronco."),
        "rope" to listOf("Tres saltando, ¡a la cuenta!", "Dos clones, una cuerda."),
        "cards" to listOf("Una partida rápida entre clones.", "Descanso con cartas."),
        "muscle" to listOf("Modo músculo activado.", "Más grande, misma capa."),
        "hook" to listOf("Gancho listo… ¡a columpiarse!", "Voy volando, no me esperes."),
        "moto" to listOf("Moto de guerra, sin ruido.", "Llegué rápido."),
        "glider" to listOf("Planeo a toda velocidad.", "Aire limpio, chispas verdes."),
        "tail" to listOf("Cuidado con el aguijón.", "Cola de acero."),
        "sparks" to listOf("¡Estoy cargado!", "Chispas de energía."),
        "bench" to listOf("Leyendo las noticias del gym.", "Pausa para leer."),
        "teleport" to listOf("¡Ahora estoy aquí, ahora allá!", "Teletransporte de pesas."),
        "fly" to listOf("Volando con mi aura.", "Aura al máximo."),
        "kame_f" to listOf("Casi… se me disipó. A reintentar.", "Faltó concentración."),
        "kame_ok" to listOf("¡Onda de energía perfecta!", "¡Directo al blanco!"),
        "kame_clash" to listOf("¡Choque de poderes! Gané yo.", "Mi onda fue más fuerte."),
        "monkey" to listOf("Cola de mono, equilibrio total.", "Mira, tengo cola."),
        "pod" to listOf("¡Llegó mi cápsula!", "Aterrizaje perfecto."),
        "staff" to listOf("Bastón extensible.", "¡Más largo!"),
        "sword" to listOf("Espada al hombro… ¡transformación!", "Ahora sí, con espada."),
        "gi" to listOf("Cambio de uniforme.", "Traje de combate nuevo.")
    )

    fun sceneFor(streak: Int, t: Tier): String = t.scenes[(streak - t.min) % t.scenes.size]

    fun lineFor(scene: String, t: Tier): String = sceneLines[scene]?.let { Buddy.pick(it) } ?: Buddy.pick(t.lines)

    fun tier(streak: Int): Tier? = TIERS.lastOrNull { streak >= it.min }

    fun small(n: Int): List<String> = when {
        n >= 2 -> listOf("Racha de $n días. No la cortes.", "$n días seguidos. Sigue así.")
        else -> emptyList()
    }

    fun transformName(form: String) = if (form == "golden") "transform" else "transform_$form"
    fun loopName(form: String) = if (form == "golden") "golden" else form
}
