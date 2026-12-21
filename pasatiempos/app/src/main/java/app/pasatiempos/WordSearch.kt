package app.pasatiempos

import android.graphics.Canvas
import android.graphics.Paint

class WordSearchScreen(val con: ConsoleView, val diff: Diff) : Screen {
    private val rnd = java.util.Random()
    private val n = when (diff) {
        Diff.FACIL -> 9
        Diff.MEDIO -> 11
        Diff.DIFICIL -> 13
    }
    private val wordCount = when (diff) {
        Diff.FACIL -> 6
        Diff.MEDIO -> 8
        Diff.DIFICIL -> 10
    }
    private val minLen = when (diff) {
        Diff.FACIL -> 4
        Diff.MEDIO -> 5
        Diff.DIFICIL -> 6
    }
    private val maxLen = when (diff) {
        Diff.FACIL -> 6
        Diff.MEDIO -> 8
        Diff.DIFICIL -> 10
    }
    private val dirs: Array<IntArray> = when (diff) {
        Diff.FACIL -> arrayOf(intArrayOf(1, 0), intArrayOf(0, 1))
        Diff.MEDIO -> arrayOf(intArrayOf(1, 0), intArrayOf(0, 1), intArrayOf(1, 1), intArrayOf(1, -1))
        Diff.DIFICIL -> arrayOf(
            intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1),
            intArrayOf(1, 1), intArrayOf(-1, -1), intArrayOf(1, -1), intArrayOf(-1, 1)
        )
    }

    private val letters = CharArray(n * n)
    private val words = ArrayList<String>()
    private val found: BooleanArray
    private val foundCell = BooleanArray(n * n)

    // posiciones de la lista de palabras
    private val listX = FloatArray(wordCount)
    private val listY = FloatArray(wordCount)
    private val listW = FloatArray(wordCount)
    private val cell: Int
    private val ox: Float
    private val oy = 34f
    private var listTop = 0f

    private var cx = n / 2
    private var cy = n / 2
    private var sel = -1
    private var ms = 0L
    private var t = 0L
    private var endT = 0L
    private var msg = 0L
    private var state = 0 // 0 jugando, 1 pausa, 2 ganó, 3 terminado

    init {
        generate()
        found = BooleanArray(wordCount)
        // lista: calcular saltos de línea
        val fs = 14f
        val lh = 16f
        val maxW = con.lcdW - 16f
        var x = 0f
        var line = 0
        for (i in 0 until wordCount) {
            val tw = G.textW(words[i], fs)
            if (x > 0f && x + tw > maxW) {
                x = 0f
                line++
            }
            listX[i] = 8f + x
            listW[i] = tw
            listY[i] = line * lh
            x += tw + 12f
        }
        val listH = (line + 1) * lh + 6f
        cell = minOf(((con.lcdW - 8f) / n).toInt(), ((con.lcdH - oy - listH - 6f) / n).toInt())
        ox = (con.lcdW - n * cell) / 2f
        listTop = oy + n * cell + 8f
    }

    private fun generate() {
        val pool = ArrayList<String>()
        for (w in Words.LIST) if (w.length in minLen..maxLen) pool.add(w)
        var tries = 0
        while (true) {
            tries++
            java.util.Collections.shuffle(pool, rnd)
            val pick = ArrayList<String>(pool.subList(0, wordCount))
            pick.sortByDescending { it.length }
            for (i in letters.indices) letters[i] = '.'
            var ok = true
            for (w in pick) {
                if (!place(w)) {
                    ok = false
                    break
                }
            }
            if (ok || tries > 500) {
                words.clear()
                words.addAll(pick.sorted())
                break
            }
        }
        val abc = "AAAAEEEEIIOOUBCDFGHJLLMNPRRSSTTVXYZ"
        for (i in letters.indices) if (letters[i] == '.') letters[i] = abc[rnd.nextInt(abc.length)]
    }

    private fun place(w: String): Boolean {
        for (attempt in 0 until 300) {
            val d = dirs[rnd.nextInt(dirs.size)]
            val len = w.length
            val x0 = rnd.nextInt(n)
            val y0 = rnd.nextInt(n)
            val x1 = x0 + d[0] * (len - 1)
            val y1 = y0 + d[1] * (len - 1)
            if (x1 < 0 || y1 < 0 || x1 >= n || y1 >= n) continue
            var ok = true
            for (k in 0 until len) {
                val ch = letters[(y0 + d[1] * k) * n + (x0 + d[0] * k)]
                if (ch != '.' && ch != w[k]) {
                    ok = false
                    break
                }
            }
            if (!ok) continue
            for (k in 0 until len) letters[(y0 + d[1] * k) * n + (x0 + d[0] * k)] = w[k]
            return true
        }
        return false
    }

    private fun secs(): Int = (ms / 1000L).toInt()

    private fun score(): Int {
        val bonus = 600 - secs()
        return diff.mult * (wordCount * 100 + (if (bonus > 0) bonus else 0))
    }

    private fun sign(v: Int): Int = if (v > 0) 1 else if (v < 0) -1 else 0

    private fun isLine(a: Int, b: Int): Boolean {
        val dx = b % n - a % n
        val dy = b / n - a / n
        if (dx == 0 && dy == 0) return false
        val adx = if (dx < 0) -dx else dx
        val ady = if (dy < 0) -dy else dy
        return dx == 0 || dy == 0 || adx == ady
    }

    private fun lineCells(a: Int, b: Int): List<Int> {
        val out = ArrayList<Int>()
        val dx = b % n - a % n
        val dy = b / n - a / n
        val adx = if (dx < 0) -dx else dx
        val ady = if (dy < 0) -dy else dy
        val steps = if (adx > ady) adx else ady
        val sx = sign(dx)
        val sy = sign(dy)
        for (k in 0..steps) out.add((a / n + sy * k) * n + (a % n + sx * k))
        return out
    }

    private fun confirm(a: Int, b: Int) {
        if (!isLine(a, b)) {
            msg = 700L
            return
        }
        val cells = lineCells(a, b)
        val sb = StringBuilder()
        for (i in cells) sb.append(letters[i])
        val s = sb.toString()
        val r = sb.reverse().toString()
        for (i in 0 until wordCount) {
            if (!found[i] && (words[i] == s || words[i] == r)) {
                found[i] = true
                for (k in cells) foundCell[k] = true
                var all = true
                for (f in found) if (!f) all = false
                if (all) {
                    state = 2
                    endT = 0L
                }
                return
            }
        }
        msg = 700L
    }

    override fun update(dt: Long) {
        t += dt
        if (msg > 0L) msg -= dt
        if (state == 0) ms += dt
        if (state == 2) {
            endT += dt
            if (endT > 900L) {
                state = 3
                con.finishGame(Game.SOPA, diff, score(), secs(), true)
            }
        }
    }

    override fun onKey(k: Key, repeat: Boolean) {
        if (state == 1) {
            if (repeat) return
            if (k == Key.START) state = 0 else if (k == Key.SELECT) con.go(MenuScreen(con))
            return
        }
        if (state != 0) return
        when (k) {
            Key.UP -> if (cy > 0) cy--
            Key.DOWN -> if (cy < n - 1) cy++
            Key.LEFT -> if (cx > 0) cx--
            Key.RIGHT -> if (cx < n - 1) cx++
            Key.A -> {
                if (!repeat) {
                    if (sel < 0) {
                        sel = cy * n + cx
                    } else {
                        val a = sel
                        sel = -1
                        confirm(a, cy * n + cx)
                    }
                }
            }
            Key.B -> {
                if (!repeat) sel = -1
            }
            Key.START -> {
                if (!repeat) state = 1
            }
            Key.SELECT -> {
                if (!repeat) {
                    if (sel >= 0) sel = -1 else state = 1
                }
            }
        }
    }

    override fun onAppPause() {
        if (state == 0) state = 1
    }

    override fun draw(c: Canvas, w: Float, h: Float) {
        var done = 0
        for (f in found) if (f) done++
        G.text(c, "$done/$wordCount", 8f, 22f, 18f, G.DARK)
        if (msg > 0L) G.text(c, "NO ES UNA PALABRA", w / 2f, 22f, 16f, G.MID, Paint.Align.CENTER)
        G.text(c, G.fmt(secs()), w - 8f, 22f, 18f, G.DARK, Paint.Align.RIGHT)
        G.rect(c, 6f, 27f, w - 6f, 29f, G.DARK)

        if (state == 1) {
            G.box(c, w, h, listOf("PAUSA", "START: SEGUIR", "SELECT: SALIR"), 18f)
            return
        }

        val size = cell.toFloat()
        val selCells = HashSet<Int>()
        if (sel >= 0 && isLine(sel, cy * n + cx)) selCells.addAll(lineCells(sel, cy * n + cx))
        if (sel >= 0) selCells.add(sel)

        for (i in 0 until n * n) {
            val x = ox + (i % n) * cell
            val y = oy + (i / n) * cell
            var bg = G.BG
            var fg = G.DARK
            if (foundCell[i]) {
                bg = G.MID
                fg = G.BG
            }
            if (selCells.contains(i)) {
                bg = G.DARK
                fg = G.BG
            }
            if (bg != G.BG) G.rect(c, x, y, x + size, y + size, bg)
            G.text(c, letters[i].toString(), x + size / 2f, y + size / 2f + size * 0.27f, size * 0.7f, fg, Paint.Align.CENTER)
        }
        G.frame(c, ox - 2f, oy - 2f, ox + n * size + 2f, oy + n * size + 2f, 2f, G.DARK)

        val px = ox + cx * cell
        val py = oy + cy * cell
        G.frame(c, px, py, px + size, py + size, 2f, if (sel >= 0) G.HI else G.DARK)
        if (sel < 0) G.frame(c, px + 2f, py + 2f, px + size - 2f, py + size - 2f, 1f, G.DARK)

        for (i in 0 until wordCount) {
            val y = listTop + listY[i] + 12f
            val col = if (found[i]) G.LIGHT else G.DARK
            G.text(c, words[i], listX[i], y, 14f, col)
            if (found[i]) G.rect(c, listX[i], y - 5f, listX[i] + listW[i], y - 3f, G.MID)
        }
    }
}
