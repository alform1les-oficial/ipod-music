package app.pasatiempos

import android.graphics.Canvas
import android.graphics.Paint

class TetrisScreen(val con: ConsoleView, val diff: Diff) : Screen {
    private val bw = 10
    private val bh = 20
    private val cell = minOf(20, ((con.lcdH - 14f) / bh).toInt())
    private val bx = 10f
    private val by = (con.lcdH - bh * cell) / 2f
    private val board = IntArray(bw * bh)
    private val rnd = java.util.Random()
    private val bag = ArrayList<Int>()

    private val base = arrayOf(
        arrayOf("....", "####", "....", "...."),
        arrayOf(".##.", ".##.", "....", "...."),
        arrayOf(".#..", "###.", "....", "...."),
        arrayOf(".##.", "##..", "....", "...."),
        arrayOf("##..", ".##.", "....", "...."),
        arrayOf("#...", "###.", "....", "...."),
        arrayOf("..#.", "###.", "....", "....")
    )
    private val rots: Array<Array<IntArray>> = Array(7) { p -> buildRots(p) }

    private var cur = 0
    private var rot = 0
    private var px = 3
    private var py = 0
    private var nextT = 0
    private var score = 0
    private var lines = 0
    private val startLevel = when (diff) {
        Diff.FACIL -> 1
        Diff.MEDIO -> 4
        Diff.DIFICIL -> 7
    }
    private var ms = 0L
    private var acc = 0L
    private var clearT = 0L
    private var deadT = 0L
    private var state = 0 // 0 listo, 1 jugando, 2 pausa, 3 limpiando, 4 muerto, 5 terminado
    private val clearRows = ArrayList<Int>()

    init {
        nextT = draw7()
        spawn()
    }

    private val level: Int get() = startLevel + lines / 10

    private fun secs(): Int = (ms / 1000L).toInt()

    private fun buildRots(p: Int): Array<IntArray> {
        var cells = ArrayList<IntArray>()
        for (y in 0 until 4) {
            for (x in 0 until 4) {
                if (base[p][y][x] == '#') cells.add(intArrayOf(x, y))
            }
        }
        val out = ArrayList<IntArray>()
        for (r in 0 until 4) {
            val flat = IntArray(8)
            for (i in 0 until 4) {
                flat[i * 2] = cells[i][0]
                flat[i * 2 + 1] = cells[i][1]
            }
            out.add(flat)
            val next = ArrayList<IntArray>()
            for (c in cells) next.add(intArrayOf(3 - c[1], c[0]))
            cells = next
        }
        return out.toTypedArray()
    }

    private fun draw7(): Int {
        if (bag.isEmpty()) {
            for (i in 0 until 7) bag.add(i)
            java.util.Collections.shuffle(bag, rnd)
        }
        return bag.removeAt(bag.size - 1)
    }

    private fun spawn() {
        cur = nextT
        nextT = draw7()
        rot = 0
        px = 3
        py = 0
        acc = 0L
        if (!fits(cur, rot, px, py)) {
            state = 4
            deadT = 0L
        }
    }

    private fun fits(t: Int, r: Int, x: Int, y: Int): Boolean {
        val cs = rots[t][r]
        for (i in 0 until 4) {
            val xx = x + cs[i * 2]
            val yy = y + cs[i * 2 + 1]
            if (xx < 0 || xx >= bw || yy >= bh) return false
            if (yy >= 0 && board[yy * bw + xx] != 0) return false
        }
        return true
    }

    private fun tryMove(dx: Int, dy: Int): Boolean {
        if (fits(cur, rot, px + dx, py + dy)) {
            px += dx
            py += dy
            return true
        }
        return false
    }

    private fun rotate(dir: Int) {
        val nr = (rot + dir + 4) % 4
        val kicks = intArrayOf(0, -1, 1, -2, 2)
        for (k in kicks) {
            if (fits(cur, nr, px + k, py)) {
                rot = nr
                px += k
                return
            }
        }
    }

    private fun lock() {
        val cs = rots[cur][rot]
        for (i in 0 until 4) {
            val xx = px + cs[i * 2]
            val yy = py + cs[i * 2 + 1]
            if (yy >= 0) board[yy * bw + xx] = cur + 1
        }
        clearRows.clear()
        for (y in 0 until bh) {
            var full = true
            for (x in 0 until bw) {
                if (board[y * bw + x] == 0) {
                    full = false
                    break
                }
            }
            if (full) clearRows.add(y)
        }
        if (clearRows.isEmpty()) {
            spawn()
        } else {
            state = 3
            clearT = 0L
        }
    }

    private fun finishClear() {
        val n = clearRows.size
        var dst = bh - 1
        for (src in bh - 1 downTo 0) {
            if (clearRows.contains(src)) continue
            if (dst != src) {
                for (x in 0 until bw) board[dst * bw + x] = board[src * bw + x]
            }
            dst--
        }
        while (dst >= 0) {
            for (x in 0 until bw) board[dst * bw + x] = 0
            dst--
        }
        val pts = intArrayOf(0, 100, 300, 500, 800)
        score += pts[n] * level
        lines += n
        clearRows.clear()
        state = 1
        spawn()
    }

    private fun interval(): Long {
        val v = 820 - (level - 1) * 68
        return (if (v < 70) 70 else v).toLong()
    }

    override fun update(dt: Long) {
        when (state) {
            1 -> {
                ms += dt
                acc += dt
                val iv = interval()
                while (acc >= iv && state == 1) {
                    acc -= iv
                    if (!tryMove(0, 1)) lock()
                }
            }
            3 -> {
                ms += dt
                clearT += dt
                if (clearT >= 320L) finishClear()
            }
            4 -> {
                deadT += dt
                if (deadT > 1200L) {
                    state = 5
                    con.finishGame(Game.TETRIS, diff, score, secs(), false)
                }
            }
            else -> {
            }
        }
    }

    override fun onKey(k: Key, repeat: Boolean) {
        when (k) {
            Key.LEFT -> {
                if (state == 1) tryMove(-1, 0)
            }
            Key.RIGHT -> {
                if (state == 1) tryMove(1, 0)
            }
            Key.DOWN -> {
                if (state == 1) {
                    if (tryMove(0, 1)) score += 1 else lock()
                }
            }
            Key.UP -> {
                if (!repeat && state == 1) {
                    var d = 0
                    while (tryMove(0, 1)) d++
                    score += d * 2
                    lock()
                }
            }
            Key.A -> {
                if (!repeat) {
                    if (state == 0) state = 1 else if (state == 1) rotate(1)
                }
            }
            Key.B -> {
                if (!repeat && state == 1) rotate(-1)
            }
            Key.START -> {
                if (!repeat) {
                    if (state == 0) state = 1 else if (state == 1) state = 2 else if (state == 2) state = 1
                }
            }
            Key.SELECT -> {
                if (!repeat) {
                    if (state == 0 || state == 2) con.go(MenuScreen(con)) else if (state == 1) state = 2
                }
            }
        }
    }

    override fun onAppPause() {
        if (state == 1) state = 2
    }

    private fun block(c: Canvas, x: Float, y: Float, s: Float, t: Int) {
        val l = x + 1f
        val tp = y + 1f
        val r = x + s - 1f
        val b = y + s - 1f
        when (t) {
            0 -> G.rect(c, l, tp, r, b, G.DARK)
            1 -> {
                G.rect(c, l, tp, r, b, G.DARK)
                G.rect(c, l + 3f, tp + 3f, r - 3f, b - 3f, G.BG)
            }
            2 -> {
                G.rect(c, l, tp, r, b, G.DARK)
                G.rect(c, l + 1f, tp + 1f, r - 1f, b - 1f, G.MID)
            }
            3 -> {
                G.rect(c, l, tp, r, b, G.DARK)
                G.rect(c, l + 3f, tp + 3f, l + 6f, tp + 6f, G.HI)
            }
            4 -> {
                G.rect(c, l, tp, r, b, G.MID)
                G.rect(c, l + 3f, tp + 3f, r - 3f, b - 3f, G.DARK)
            }
            5 -> {
                G.rect(c, l, tp, r, b, G.DARK)
                G.rect(c, l + 1f, tp + 1f, l + 3f, tp + 3f, G.BG)
                G.rect(c, r - 3f, b - 3f, r - 1f, b - 1f, G.BG)
            }
            else -> {
                G.rect(c, l, tp, r, b, G.DARK)
                G.rect(c, l + 2f, tp + 2f, r - 2f, b - 2f, G.LIGHT)
            }
        }
    }

    override fun draw(c: Canvas, w: Float, h: Float) {
        val bwPx = (bw * cell).toFloat()
        val bhPx = (bh * cell).toFloat()
        G.frame(c, bx - 4f, by - 4f, bx + bwPx + 4f, by + bhPx + 4f, 3f, G.DARK)

        if (state != 2) {
            for (y in 0 until bh) {
                val blink = state == 3 && clearRows.contains(y) && (clearT / 80L) % 2L == 0L
                for (x in 0 until bw) {
                    val v = board[y * bw + x]
                    if (v != 0 && !blink) block(c, bx + x * cell, by + y * cell, cell.toFloat(), v - 1)
                    if (v != 0 && blink) G.rect(c, bx + x * cell, by + y * cell, bx + (x + 1) * cell, by + (y + 1) * cell, G.HI)
                }
            }
            if (state == 1 || state == 0) {
                val cs = rots[cur][rot]
                var gy = py
                while (fits(cur, rot, px, gy + 1)) gy++
                if (gy != py) {
                    for (i in 0 until 4) {
                        val xx = px + cs[i * 2]
                        val yy = gy + cs[i * 2 + 1]
                        if (yy >= 0) {
                            G.frame(
                                c, bx + xx * cell + 1f, by + yy * cell + 1f,
                                bx + (xx + 1) * cell - 1f, by + (yy + 1) * cell - 1f, 1f, G.MID
                            )
                        }
                    }
                }
                for (i in 0 until 4) {
                    val xx = px + cs[i * 2]
                    val yy = py + cs[i * 2 + 1]
                    if (yy >= 0) block(c, bx + xx * cell, by + yy * cell, cell.toFloat(), cur)
                }
            } else if (state == 4) {
                val cs = rots[cur][rot]
                for (i in 0 until 4) {
                    val xx = px + cs[i * 2]
                    val yy = py + cs[i * 2 + 1]
                    if (yy >= 0) block(c, bx + xx * cell, by + yy * cell, cell.toFloat(), cur)
                }
            }
        }

        // panel derecho
        val x0 = bx + bwPx + 18f
        G.text(c, "PUNTOS", x0, 28f, 15f, G.MID)
        G.text(c, score.toString(), x0, 54f, 24f, G.DARK)
        G.text(c, "LÍNEAS", x0, 90f, 15f, G.MID)
        G.text(c, lines.toString(), x0, 116f, 24f, G.DARK)
        G.text(c, "NIVEL", x0, 152f, 15f, G.MID)
        G.text(c, level.toString(), x0, 178f, 24f, G.DARK)
        G.text(c, "TIEMPO", x0, 214f, 15f, G.MID)
        G.text(c, G.fmt(secs()), x0, 240f, 24f, G.DARK)
        G.text(c, "SIGUIENTE", x0, 276f, 15f, G.MID)
        val pcs = rots[nextT][0]
        for (i in 0 until 4) {
            block(c, x0 + pcs[i * 2] * 12f, 282f + pcs[i * 2 + 1] * 12f, 12f, nextT)
        }

        if (state == 0) {
            G.box(c, w, h, listOf("¡LISTO!", "A: EMPEZAR"), 20f)
        } else if (state == 2) {
            G.box(c, w, h, listOf("PAUSA", "START: SEGUIR", "SELECT: SALIR"), 18f)
        }
    }
}
