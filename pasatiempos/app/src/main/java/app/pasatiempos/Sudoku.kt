package app.pasatiempos

import android.graphics.Canvas
import android.graphics.Paint

class SudokuScreen(val con: ConsoleView, val diff: Diff) : Screen {
    private val rnd = java.util.Random()
    private val grid = IntArray(81)
    private val given = BooleanArray(81)
    private val notes = IntArray(81)

    @Volatile
    private var ready = false

    private val cell = minOf(38, ((con.lcdH - 34f - 44f) / 9f).toInt())
    private val ox = ((con.lcdW - 9 * cell) / 2f).toInt().toFloat()
    private val oy = 34f

    private var cur = 40
    private var picking = false
    private var noteMode = false
    private var pick = 1
    private var ms = 0L
    private var t = 0L
    private var endT = 0L
    private var state = 0 // 0 jugando, 1 pausa, 2 ganó, 3 terminado

    init {
        val clues = when (diff) {
            Diff.FACIL -> 40
            Diff.MEDIO -> 32
            Diff.DIFICIL -> 26
        }
        Thread {
            generate(clues)
        }.start()
    }

    // ------------------------------------------------------------ generador

    private fun generate(clues: Int) {
        val sol = IntArray(81)
        val rows = IntArray(9)
        val cols = IntArray(9)
        val boxes = IntArray(9)
        fillRandom(sol, rows, cols, boxes, 0)
        val puz = sol.copyOf()
        val order = ArrayList<Int>()
        for (i in 0 until 81) order.add(i)
        java.util.Collections.shuffle(order, rnd)
        var left = 81
        for (i in order) {
            if (left <= clues) break
            val v = puz[i]
            puz[i] = 0
            if (countSolutions(puz, 2) != 1) puz[i] = v else left--
        }
        for (i in 0 until 81) {
            grid[i] = puz[i]
            given[i] = puz[i] != 0
        }
        ready = true
    }

    private fun boxOf(i: Int): Int = (i / 27) * 3 + (i % 9) / 3

    private fun fillRandom(g: IntArray, rows: IntArray, cols: IntArray, boxes: IntArray, pos: Int): Boolean {
        if (pos == 81) return true
        val r = pos / 9
        val c = pos % 9
        val b = boxOf(pos)
        val digits = ArrayList<Int>()
        for (d in 1..9) digits.add(d)
        java.util.Collections.shuffle(digits, rnd)
        for (d in digits) {
            val bit = 1 shl d
            if ((rows[r] or cols[c] or boxes[b]) and bit != 0) continue
            g[pos] = d
            rows[r] = rows[r] or bit
            cols[c] = cols[c] or bit
            boxes[b] = boxes[b] or bit
            if (fillRandom(g, rows, cols, boxes, pos + 1)) return true
            g[pos] = 0
            rows[r] = rows[r] xor bit
            cols[c] = cols[c] xor bit
            boxes[b] = boxes[b] xor bit
        }
        return false
    }

    private fun countSolutions(g: IntArray, limit: Int): Int {
        val rows = IntArray(9)
        val cols = IntArray(9)
        val boxes = IntArray(9)
        for (i in 0 until 81) {
            if (g[i] != 0) {
                val bit = 1 shl g[i]
                rows[i / 9] = rows[i / 9] or bit
                cols[i % 9] = cols[i % 9] or bit
                boxes[boxOf(i)] = boxes[boxOf(i)] or bit
            }
        }
        return solve(g, rows, cols, boxes, limit)
    }

    private fun solve(g: IntArray, rows: IntArray, cols: IntArray, boxes: IntArray, limit: Int): Int {
        var best = -1
        var bestMask = 0
        var bestCnt = 10
        for (i in 0 until 81) {
            if (g[i] != 0) continue
            val used = rows[i / 9] or cols[i % 9] or boxes[boxOf(i)]
            val avail = 0x3FE and used.inv()
            val cnt = Integer.bitCount(avail)
            if (cnt < bestCnt) {
                bestCnt = cnt
                best = i
                bestMask = avail
                if (cnt <= 1) break
            }
        }
        if (best == -1) return 1
        if (bestCnt == 0) return 0
        var total = 0
        var m = bestMask
        val r = best / 9
        val c = best % 9
        val b = boxOf(best)
        while (m != 0) {
            val bit = m and (-m)
            m = m xor bit
            val d = Integer.numberOfTrailingZeros(bit)
            g[best] = d
            rows[r] = rows[r] or bit
            cols[c] = cols[c] or bit
            boxes[b] = boxes[b] or bit
            total += solve(g, rows, cols, boxes, limit)
            g[best] = 0
            rows[r] = rows[r] xor bit
            cols[c] = cols[c] xor bit
            boxes[b] = boxes[b] xor bit
            if (total >= limit) return total
        }
        return total
    }

    // ------------------------------------------------------------ juego

    private fun secs(): Int = (ms / 1000L).toInt()

    private fun conflict(i: Int): Boolean {
        val v = grid[i]
        if (v == 0) return false
        val r = i / 9
        val c = i % 9
        for (k in 0 until 81) {
            if (k == i || grid[k] != v) continue
            if (k / 9 == r || k % 9 == c || boxOf(k) == boxOf(i)) return true
        }
        return false
    }

    private fun checkWin() {
        for (i in 0 until 81) {
            if (grid[i] == 0 || conflict(i)) return
        }
        state = 2
        endT = 0L
        picking = false
    }

    private fun score(): Int {
        val bonus = 1000 - secs() / 2
        return diff.mult * (if (bonus < 100) 100 else bonus)
    }

    override fun update(dt: Long) {
        t += dt
        if (!ready) return
        if (state == 0) ms += dt
        if (state == 2) {
            endT += dt
            if (endT > 900L) {
                state = 3
                con.finishGame(Game.SUDOKU, diff, score(), secs(), true)
            }
        }
    }

    override fun onKey(k: Key, repeat: Boolean) {
        if (!ready) {
            if (k == Key.SELECT && !repeat) con.go(MenuScreen(con))
            return
        }
        if (state == 1) {
            if (repeat) return
            if (k == Key.START) state = 0 else if (k == Key.SELECT) con.go(MenuScreen(con))
            return
        }
        if (state != 0) return

        if (picking) {
            when (k) {
                Key.LEFT -> pick = if (pick == 1) 9 else pick - 1
                Key.RIGHT -> pick = if (pick == 9) 1 else pick + 1
                Key.UP, Key.DOWN -> if (!repeat) noteMode = !noteMode
                Key.A -> {
                    if (!repeat) {
                        if (noteMode) {
                            notes[cur] = notes[cur] xor (1 shl pick)
                        } else {
                            grid[cur] = if (grid[cur] == pick) 0 else pick
                            notes[cur] = 0
                            picking = false
                            checkWin()
                        }
                    }
                }
                Key.B -> {
                    if (!repeat) picking = false
                }
                Key.START -> {
                    if (!repeat) picking = false
                }
                Key.SELECT -> {
                    if (!repeat) picking = false
                }
            }
            return
        }

        when (k) {
            Key.UP -> if (cur >= 9) cur -= 9
            Key.DOWN -> if (cur < 72) cur += 9
            Key.LEFT -> if (cur % 9 > 0) cur--
            Key.RIGHT -> if (cur % 9 < 8) cur++
            Key.A -> {
                if (!repeat && !given[cur]) {
                    picking = true
                    noteMode = false
                    if (grid[cur] != 0) pick = grid[cur]
                }
            }
            Key.B -> {
                if (!repeat && !given[cur]) {
                    grid[cur] = 0
                    notes[cur] = 0
                }
            }
            Key.START -> {
                if (!repeat) state = 1
            }
            Key.SELECT -> {
                if (!repeat) state = 1
            }
        }
    }

    override fun onAppPause() {
        if (state == 0) state = 1
    }

    // ------------------------------------------------------------ dibujo

    override fun draw(c: Canvas, w: Float, h: Float) {
        G.text(c, diff.label, 8f, 22f, 16f, G.DARK)
        if (picking && (t / 400L) % 2L == 0L) {
            G.text(c, if (noteMode) "NOTA" else "VALOR", w / 2f, 22f, 16f, G.MID, Paint.Align.CENTER)
        }
        G.text(c, G.fmt(secs()), w - 8f, 22f, 16f, G.DARK, Paint.Align.RIGHT)
        G.rect(c, 6f, 27f, w - 6f, 29f, G.DARK)

        if (!ready) {
            val dots = ".".repeat(((t / 300L) % 4L).toInt())
            G.text(c, "GENERANDO$dots", w / 2f, h / 2f, 16f, G.DARK, Paint.Align.CENTER)
            return
        }
        if (state == 1) {
            G.box(c, w, h, listOf("PAUSA", "START: SEGUIR", "SELECT: SALIR"), 18f)
            return
        }

        val cv = grid[cur]
        val size = cell.toFloat()
        for (i in 0 until 81) {
            val x = ox + (i % 9) * cell
            val y = oy + (i / 9) * cell
            val bad = conflict(i)
            var bg = if (given[i]) G.LIGHT else G.BG
            if (cv != 0 && grid[i] == cv && !bad) bg = G.HI
            if (bad) bg = G.DARK
            G.rect(c, x, y, x + size, y + size, bg)
            val v = grid[i]
            if (v != 0) {
                val col = if (bad) G.BG else G.DARK
                val ds = if (cell >= 28) 24f else 16f
                G.text(c, v.toString(), x + size / 2f, y + size / 2f + ds * 0.44f, ds, col, Paint.Align.CENTER)
            } else if (notes[i] != 0) {
                val ns = size / 3f
                for (d in 1..9) {
                    if ((notes[i] shr d) and 1 == 1) {
                        val nx = (x + ((d - 1) % 3) * ns + (ns - 8f) / 2f).toInt().toFloat()
                        val ny = (y + ((d - 1) / 3) * ns + (ns - 8f) / 2f).toInt().toFloat()
                        G.text(c, d.toString(), nx, ny + 7f, 8f, G.MID)
                    }
                }
            }
        }
        // líneas finas y gruesas
        for (k in 0..9) {
            val thick = k % 3 == 0
            val wd = if (thick) 3f else 1f
            val p = k * size
            G.rect(c, ox + p - wd / 2f, oy, ox + p + wd / 2f, oy + 9 * size, if (thick) G.DARK else G.LIGHT)
            G.rect(c, ox, oy + p - wd / 2f, ox + 9 * size, oy + p + wd / 2f, if (thick) G.DARK else G.LIGHT)
        }
        // cursor
        val cx = ox + (cur % 9) * cell
        val cy = oy + (cur / 9) * cell
        G.frame(c, cx, cy, cx + size, cy + size, 3f, G.DARK)
        if (state == 0 && !picking) G.frame(c, cx + 3f, cy + 3f, cx + size - 3f, cy + size - 3f, 1f, G.MID)

        // selector de número
        if (picking) {
            val py = oy + 9 * size + 8f
            for (d in 1..9) {
                val x = ox + (d - 1) * size
                val on = d == pick
                G.rect(c, x + 1f, py, x + size - 1f, py + 26f, if (on) G.DARK else G.LIGHT)
                G.text(c, d.toString(), x + size / 2f, py + 20f, 16f, if (on) G.BG else G.DARK, Paint.Align.CENTER)
            }
        }
    }
}
