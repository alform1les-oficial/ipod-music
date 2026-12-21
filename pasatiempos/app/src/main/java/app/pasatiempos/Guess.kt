package app.pasatiempos

import android.graphics.Canvas
import android.graphics.Paint

/** Ecuaciones: validar, evaluar y generar. Respeta el orden de operaciones (PEMDAS). */
object Eq {
    private fun gcd(a: Long, b: Long): Long {
        var x = if (a < 0) -a else a
        var y = if (b < 0) -b else b
        while (y != 0L) {
            val t = x % y
            x = y
            y = t
        }
        return if (x == 0L) 1L else x
    }

    private fun norm(n: Long, d: Long): LongArray {
        var nn = n
        var dd = d
        if (dd < 0) {
            nn = -nn
            dd = -dd
        }
        val g = gcd(nn, dd)
        return longArrayOf(nn / g, dd / g)
    }

    /** Evalúa una expresión sin paréntesis. Devuelve fracción [num, den] o null si es inválida. */
    fun eval(s: String): LongArray? {
        if (s.isEmpty()) return null
        val nums = ArrayList<LongArray>()
        val ops = ArrayList<Char>()
        var i = 0
        while (i < s.length) {
            if (!s[i].isDigit()) return null
            var j = i
            while (j < s.length && s[j].isDigit()) j++
            val t = s.substring(i, j)
            if (t.length > 1 && t[0] == '0') return null
            if (t.length > 3) return null
            nums.add(longArrayOf(t.toLong(), 1L))
            if (j < s.length) {
                val o = s[j]
                if (o != '+' && o != '-' && o != '*' && o != '/') return null
                if (j + 1 >= s.length) return null
                ops.add(o)
                j++
            }
            i = j
        }
        val n2 = ArrayList<LongArray>()
        val o2 = ArrayList<Char>()
        n2.add(nums[0])
        for (k in ops.indices) {
            val o = ops[k]
            val b = nums[k + 1]
            if (o == '*' || o == '/') {
                val a = n2[n2.size - 1]
                if (o == '*') {
                    n2[n2.size - 1] = norm(a[0] * b[0], a[1] * b[1])
                } else {
                    if (b[0] == 0L) return null
                    n2[n2.size - 1] = norm(a[0] * b[1], a[1] * b[0])
                }
            } else {
                o2.add(o)
                n2.add(b)
            }
        }
        var acc = n2[0]
        for (k in o2.indices) {
            val b = n2[k + 1]
            acc = if (o2[k] == '+') {
                norm(acc[0] * b[1] + b[0] * acc[1], acc[1] * b[1])
            } else {
                norm(acc[0] * b[1] - b[0] * acc[1], acc[1] * b[1])
            }
        }
        return acc
    }

    /** Devuelve un mensaje de error o null si la ecuación es válida. */
    fun check(s: String): String? {
        val p = s.indexOf('=')
        if (p < 0 || p != s.lastIndexOf('=')) return "NECESITA UN SOLO ="
        val left = s.substring(0, p)
        val right = s.substring(p + 1)
        if (right.isEmpty() || right.length > 4 || !right.all { it.isDigit() }) return "EL RESULTADO ES UN NÚMERO"
        if (right.length > 1 && right[0] == '0') return "EL RESULTADO ES UN NÚMERO"
        if (!left.any { it == '+' || it == '-' || it == '*' || it == '/' }) return "FALTA UNA OPERACIÓN"
        val v = eval(left) ?: return "ORDEN INVÁLIDO"
        if (v[1] != 1L || v[0] != right.toLong()) return "NO CUADRA"
        return null
    }

    fun generate(len: Int, rnd: java.util.Random, opsMin: Int, opsMax: Int): String {
        val sym = charArrayOf('+', '-', '*', '/')
        for (t in 0 until 40000) {
            val k = opsMin + rnd.nextInt(opsMax - opsMin + 1)
            val sb = StringBuilder()
            for (i in 0..k) {
                val big = rnd.nextInt(3) == 0
                val n = if (big) 10 + rnd.nextInt(90) else 1 + rnd.nextInt(9)
                sb.append(n)
                if (i < k) sb.append(sym[rnd.nextInt(4)])
            }
            val v = eval(sb.toString()) ?: continue
            if (v[1] != 1L || v[0] < 0L || v[0] > 9999L) continue
            val full = sb.toString() + "=" + v[0]
            if (full.length == len && check(full) == null) return full
        }
        return when (len) {
            6 -> "9*4=36"
            7 -> "48/6=8"
            else -> "7*8-9=47"
        }
    }
}

/** Banco de palabras desde assets (mayúsculas, sin acentos). */
object WordBank {
    private val ans = HashMap<Int, List<String>>()
    private val valid = HashMap<Int, HashSet<String>>()

    private fun read(con: ConsoleView, name: String): List<String> {
        return con.context.assets.open("words/$name").bufferedReader().readLines()
            .map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun answers(con: ConsoleView, len: Int): List<String> {
        return ans.getOrPut(len) { read(con, "ans$len.txt") }
    }

    fun valid(con: ConsoleView, len: Int): HashSet<String> {
        return valid.getOrPut(len) { HashSet(read(con, "valid$len.txt")) }
    }
}

/**
 * Juego de adivinar por turnos, rondas infinitas.
 * PALABRA: adivina una palabra. MATES: adivina una ecuación.
 * Cada ronda acertada suma puntos y empieza otra. Al fallar, termina la partida.
 */
class GuessScreen(val con: ConsoleView, val game: Game, val diff: Diff) : Screen {
    private val isMath = game == Game.MATES
    private val len = if (isMath) 6 + diff.ordinal else 4 + diff.ordinal
    private val tries = 6
    private val rnd = java.util.Random()

    private val keys: List<String> = if (isMath) {
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "+", "-", "*", "/", "=", "<", "OK")
    } else {
        ("ABCDEFGHIJKLMNOPQRSTUVWXYZ".map { it.toString() }) + listOf("<", "OK")
    }
    private val kCols = if (isMath) 6 else 7
    private val kRows = (keys.size + kCols - 1) / kCols

    private var secret = ""
    private val guesses = ArrayList<String>()
    private val grades = ArrayList<IntArray>()
    private val cur = StringBuilder()
    private val best = HashMap<String, Int>()
    private val recent = ArrayList<String>()

    private var kc = 0
    private var round = 1
    private var total = 0
    private var gain = 0
    private var ms = 0L
    private var roundMs = 0L
    private var stateT = 0L
    private var msg = ""
    private var msgT = 0L
    private var state = 0 // 0 listo, 1 jugando, 2 pausa, 3 ronda ganada, 4 perdida, 5 terminado

    init {
        newRound()
    }

    private fun secs(): Int = (ms / 1000L).toInt()

    private fun newRound() {
        guesses.clear()
        grades.clear()
        cur.setLength(0)
        best.clear()
        roundMs = 0L
        if (isMath) {
            val omin = when (diff) {
                Diff.FACIL -> 1
                Diff.MEDIO -> 1
                Diff.DIFICIL -> 2
            }
            val omax = when (diff) {
                Diff.FACIL -> 1
                Diff.MEDIO -> 2
                Diff.DIFICIL -> 3
            }
            var s = Eq.generate(len, rnd, omin, omax)
            var n = 0
            while (recent.contains(s) && n < 20) {
                s = Eq.generate(len, rnd, omin, omax)
                n++
            }
            secret = s
        } else {
            val list = WordBank.answers(con, len)
            var s = list[rnd.nextInt(list.size)]
            var n = 0
            while (recent.contains(s) && n < 30) {
                s = list[rnd.nextInt(list.size)]
                n++
            }
            secret = s
        }
        recent.add(secret)
        if (recent.size > 30) recent.removeAt(0)
    }

    private fun grade(g: String): IntArray {
        val res = IntArray(len)
        val used = BooleanArray(len)
        for (i in 0 until len) {
            if (g[i] == secret[i]) {
                res[i] = 2
                used[i] = true
            }
        }
        for (i in 0 until len) {
            if (res[i] == 2) continue
            for (j in 0 until len) {
                if (!used[j] && secret[j] == g[i]) {
                    res[i] = 1
                    used[j] = true
                    break
                }
            }
        }
        return res
    }

    private fun say(s: String) {
        msg = s
        msgT = 1700L
    }

    private fun submit() {
        if (cur.length < len) {
            say(if (isMath) "FALTAN SÍMBOLOS" else "FALTAN LETRAS")
            return
        }
        val g = cur.toString()
        if (isMath) {
            val err = Eq.check(g)
            if (err != null) {
                say(err)
                return
            }
        } else if (!WordBank.valid(con, len).contains(g)) {
            say("NO ESTÁ EN LA LISTA")
            return
        }
        val gr = grade(g)
        guesses.add(g)
        grades.add(gr)
        cur.setLength(0)
        for (i in 0 until len) {
            val k = g[i].toString()
            val old = best[k] ?: -1
            if (gr[i] > old) best[k] = gr[i]
        }
        if (g == secret) {
            val left = tries - guesses.size
            val bonus = maxOf(0L, 60L - roundMs / 1000L).toInt()
            gain = diff.mult * (100 + 40 * left + bonus)
            total += gain
            state = 3
            stateT = 0L
        } else if (guesses.size >= tries) {
            state = 4
            stateT = 0L
        }
    }

    private fun press() {
        val k = keys[kc]
        when (k) {
            "<" -> if (cur.isNotEmpty()) cur.setLength(cur.length - 1)
            "OK" -> submit()
            else -> if (cur.length < len) cur.append(k)
        }
    }

    override fun update(dt: Long) {
        if (msgT > 0L) msgT -= dt
        when (state) {
            1 -> {
                ms += dt
                roundMs += dt
            }
            3 -> {
                stateT += dt
                if (stateT > 1500L) {
                    round++
                    newRound()
                    state = 1
                }
            }
            4 -> {
                stateT += dt
                if (stateT > 2600L) {
                    state = 5
                    con.finishGame(game, diff, total, secs(), false)
                }
            }
        }
    }

    override fun onKey(k: Key, repeat: Boolean) {
        if (state == 3 || state == 4 || state == 5) return
        if (state == 0) {
            if (!repeat && (k == Key.A || k == Key.START)) state = 1
            else if (!repeat && (k == Key.SELECT || k == Key.B)) con.go(MenuScreen(con))
            return
        }
        if (state == 2) {
            if (repeat) return
            when (k) {
                Key.START -> state = 1
                Key.A -> {
                    state = 5
                    con.finishGame(game, diff, total, secs(), false)
                }
                Key.SELECT -> con.go(MenuScreen(con))
                else -> {
                }
            }
            return
        }
        val r = kc / kCols
        val c = kc % kCols
        when (k) {
            Key.LEFT -> kc = if (c == 0) minOf(r * kCols + kCols - 1, keys.size - 1) else kc - 1
            Key.RIGHT -> kc = if (kc + 1 >= keys.size || c == kCols - 1) r * kCols else kc + 1
            Key.UP -> {
                val nr = (r + kRows - 1) % kRows
                kc = minOf(nr * kCols + c, keys.size - 1)
            }
            Key.DOWN -> {
                val nr = (r + 1) % kRows
                kc = minOf(nr * kCols + c, keys.size - 1)
            }
            Key.A -> if (!repeat) press()
            Key.B -> if (cur.isNotEmpty()) cur.setLength(cur.length - 1)
            Key.START -> if (!repeat) submit()
            Key.SELECT -> if (!repeat) state = 2
        }
    }

    override fun onAppPause() {
        if (state == 1) state = 2
    }

    // ------------------------------------------------------------ dibujo

    private fun glyph(c: Canvas, s: String, cx: Float, cy: Float, color: Int) {
        when (s) {
            "*" -> {
                G.line(c, cx - 5f, cy - 5f, cx + 5f, cy + 5f, 3f, color)
                G.line(c, cx - 5f, cy + 5f, cx + 5f, cy - 5f, 3f, color)
            }
            "/" -> {
                G.rect(c, cx - 7f, cy - 1f, cx + 7f, cy + 2f, color)
                G.rect(c, cx - 2f, cy - 8f, cx + 2f, cy - 4f, color)
                G.rect(c, cx - 2f, cy + 5f, cx + 2f, cy + 9f, color)
            }
            "<" -> {
                G.tri(c, cx - 9f, cy, cx - 1f, cy - 7f, cx - 1f, cy + 7f, color)
                G.rect(c, cx - 1f, cy - 3f, cx + 9f, cy + 3f, color)
            }
            else -> G.text(c, s, cx, cy + 7f, 16f, color, Paint.Align.CENTER)
        }
    }

    /** estado: -2 vacía, -1 escribiendo, 0 no está, 1 otro lugar, 2 bien */
    private fun tile(c: Canvas, x: Float, y: Float, sz: Float, s: String, st: Int) {
        val cx = x + sz / 2f
        val cy = y + sz / 2f
        when (st) {
            2 -> {
                G.rect(c, x, y, x + sz, y + sz, G.DARK)
                if (s.isNotEmpty()) glyph(c, s, cx, cy, G.BG)
            }
            1 -> {
                G.rect(c, x, y, x + sz, y + sz, G.DARK)
                G.rect(c, x + 2f, y + 2f, x + sz - 2f, y + sz - 2f, G.HI)
                glyph(c, s, cx, cy, G.DARK)
            }
            0 -> {
                glyph(c, s, cx, cy, G.MID)
            }
            -1 -> {
                G.frame(c, x, y, x + sz, y + sz, 2f, G.DARK)
                if (s.isNotEmpty()) glyph(c, s, cx, cy, G.DARK)
            }
            else -> {
                G.frame(c, x, y, x + sz, y + sz, 1f, G.MID)
            }
        }
    }

    private fun legend(c: Canvas, w: Float, h: Float) {
        G.text(c, game.title, w / 2f, 40f, 24f, G.DARK, Paint.Align.CENTER)
        val what = if (isMath) "ADIVINA LA CUENTA DE $len SÍMBOLOS" else "ADIVINA LA PALABRA DE $len LETRAS"
        G.text(c, what, w / 2f, 70f, 8f, G.DARK, Paint.Align.CENTER)
        G.text(c, "TIENES $tries INTENTOS POR RONDA", w / 2f, 86f, 8f, G.MID, Paint.Align.CENTER)
        val s1 = if (isMath) "5" else "A"
        val s2 = if (isMath) "+" else "B"
        val s3 = if (isMath) "7" else "C"
        val lx = 40f
        tile(c, lx, 110f, 28f, s1, 2)
        G.text(c, "BIEN COLOCADO", lx + 44f, 130f, 8f, G.DARK)
        tile(c, lx, 150f, 28f, s2, 1)
        G.text(c, "EN OTRO LUGAR", lx + 44f, 170f, 8f, G.DARK)
        tile(c, lx, 190f, 28f, s3, 0)
        G.text(c, "NO ESTÁ", lx + 44f, 210f, 8f, G.DARK)
        G.text(c, "ACIERTA Y SIGUE CON OTRA RONDA", w / 2f, 244f, 8f, G.MID, Paint.Align.CENTER)
        G.text(c, "SI FALLAS, SE ACABA", w / 2f, 260f, 8f, G.MID, Paint.Align.CENTER)
        G.text(c, "A: EMPEZAR", w / 2f, 300f, 16f, G.DARK, Paint.Align.CENTER)
    }

    override fun draw(c: Canvas, w: Float, h: Float) {
        if (state == 0) {
            legend(c, w, h)
            return
        }
        G.text(c, "PTS $total", 8f, 22f, 16f, G.DARK)
        G.text(c, "R$round", w / 2f + 12f, 22f, 16f, G.MID, Paint.Align.CENTER)
        G.text(c, G.fmt(secs()), w - 8f, 22f, 16f, G.DARK, Paint.Align.RIGHT)
        G.rect(c, 6f, 27f, w - 6f, 29f, G.DARK)

        val pitchK = 27f
        val kbTop = (h - 20f - kRows * pitchK).toInt().toFloat()
        val cell = 24f
        val pitch = 27f
        val gridH = tries * pitch - 3f
        val gTop = (34f + maxOf(0f, (kbTop - 8f - 34f - gridH) / 2f)).toInt().toFloat()
        val gW = len * pitch - 3f
        val gLeft = ((w - gW) / 2f).toInt().toFloat()

        for (r in 0 until tries) {
            for (i in 0 until len) {
                val x = gLeft + i * pitch
                val y = gTop + r * pitch
                if (r < guesses.size) {
                    tile(c, x, y, cell, guesses[r][i].toString(), grades[r][i])
                } else if (r == guesses.size && state != 3 && state != 4) {
                    if (i < cur.length) tile(c, x, y, cell, cur[i].toString(), -1)
                    else tile(c, x, y, cell, "", -2)
                    if (i == cur.length && state == 1) {
                        G.rect(c, x + 6f, y + cell - 7f, x + cell - 6f, y + cell - 4f, G.MID)
                    }
                } else {
                    tile(c, x, y, cell, "", -2)
                }
            }
        }

        // teclado
        val kw = (w - 16f) / kCols
        for (i in keys.indices) {
            val r = i / kCols
            val col = i % kCols
            val x = (8f + col * kw + 2f).toInt().toFloat()
            val y = kbTop + r * pitchK
            val kwid = (kw - 4f).toInt().toFloat()
            val k = keys[i]
            val st = if (k == "<" || k == "OK") -3 else (best[k] ?: -2)
            val cx = x + kwid / 2f
            val cy = y + 12f
            when (st) {
                2 -> {
                    G.rect(c, x, y, x + kwid, y + 24f, G.DARK)
                    glyph(c, k, cx, cy, G.BG)
                }
                1 -> {
                    G.rect(c, x, y, x + kwid, y + 24f, G.DARK)
                    G.rect(c, x + 2f, y + 2f, x + kwid - 2f, y + 22f, G.HI)
                    glyph(c, k, cx, cy, G.DARK)
                }
                0 -> glyph(c, k, cx, cy, G.LIGHT)
                -3 -> {
                    G.rect(c, x, y, x + kwid, y + 24f, G.MID)
                    glyph(c, k, cx, cy, G.BG)
                }
                else -> {
                    G.frame(c, x, y, x + kwid, y + 24f, 1f, G.MID)
                    glyph(c, k, cx, cy, G.DARK)
                }
            }
            if (i == kc && state == 1) {
                G.frame(c, x - 2f, y - 2f, x + kwid + 2f, y + 26f, 2f, G.DARK)
            }
        }

        val hint = if (msgT > 0L) msg else "A: PONER  B: BORRAR  START: ENVIAR"
        G.text(c, hint, w / 2f, h - 6f, 8f, if (msgT > 0L) G.DARK else G.MID, Paint.Align.CENTER)

        when (state) {
            2 -> G.box(c, w, h, listOf("PAUSA", "START: SEGUIR", "A: TERMINAR", "SELECT: SALIR"))
            3 -> G.box(c, w, h, listOf("¡BIEN!", "+$gain"))
            4 -> G.box(c, w, h, listOf("ERA:", secret))
        }
    }
}
