package app.pasatiempos

import android.graphics.Canvas
import android.graphics.Paint

class MinesScreen(val con: ConsoleView, val diff: Diff) : Screen {
    private val n = when (diff) {
        Diff.FACIL -> 8
        Diff.MEDIO -> 10
        Diff.DIFICIL -> 12
    }
    private val total = when (diff) {
        Diff.FACIL -> 9
        Diff.MEDIO -> 18
        Diff.DIFICIL -> 30
    }
    private val cell = minOf(((con.lcdW - 8f) / n).toInt(), ((con.lcdH - 40f) / n).toInt())
    private val ox = ((con.lcdW - n * cell) / 2f).toInt().toFloat()
    private val oy = 34f + ((con.lcdH - 40f) - n * cell) / 2f

    private val mine = BooleanArray(n * n)
    private val rev = BooleanArray(n * n)
    private val flag = BooleanArray(n * n)
    private val adj = IntArray(n * n)
    private val rnd = java.util.Random()

    private var placed = false
    private var revealed = 0
    private var flags = 0
    private var cx = n / 2
    private var cy = n / 2
    private var ms = 0L
    private var endT = 0L
    private var hit = -1
    private var t = 0L
    private var state = 0 // 0 jugando, 1 pausa, 2 ganó, 3 perdió, 4 terminado

    private val bomb = arrayOf(
        "...##...",
        ".#.##.#.",
        "..####..",
        "########",
        "########",
        "..####..",
        ".#.##.#.",
        "...##..."
    )
    private val flagSprite = arrayOf(
        "..####..",
        "..#####.",
        "..####..",
        "..#.....",
        "..#.....",
        "..#.....",
        ".####...",
        "........"
    )

    private fun secs(): Int = (ms / 1000L).toInt()

    private fun score(won: Boolean): Int {
        val base = revealed * 10 * diff.mult
        val bonus = if (won) maxOf(0, 600 - secs()) * diff.mult else 0
        return base + bonus
    }

    private fun place(sx: Int, sy: Int) {
        val cand = ArrayList<Int>()
        for (i in 0 until n * n) {
            val x = i % n
            val y = i / n
            val dx = if (x > sx) x - sx else sx - x
            val dy = if (y > sy) y - sy else sy - y
            if (dx > 1 || dy > 1) cand.add(i)
        }
        java.util.Collections.shuffle(cand, rnd)
        for (i in 0 until total) mine[cand[i]] = true
        for (i in 0 until n * n) {
            var cnt = 0
            val x = i % n
            val y = i / n
            for (dy in -1..1) {
                for (dx in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    val nx = x + dx
                    val ny = y + dy
                    if (nx < 0 || ny < 0 || nx >= n || ny >= n) continue
                    if (mine[ny * n + nx]) cnt++
                }
            }
            adj[i] = cnt
        }
        placed = true
    }

    private fun reveal(x0: Int, y0: Int) {
        if (state != 0) return
        val i0 = y0 * n + x0
        if (flag[i0] || rev[i0]) return
        if (!placed) place(x0, y0)
        if (mine[i0]) {
            state = 3
            hit = i0
            endT = 0L
            return
        }
        val stack = ArrayList<Int>()
        stack.add(i0)
        while (stack.isNotEmpty()) {
            val i = stack.removeAt(stack.size - 1)
            if (rev[i] || flag[i]) continue
            rev[i] = true
            revealed++
            if (adj[i] == 0) {
                val x = i % n
                val y = i / n
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        val nx = x + dx
                        val ny = y + dy
                        if (nx < 0 || ny < 0 || nx >= n || ny >= n) continue
                        val j = ny * n + nx
                        if (!rev[j] && !flag[j]) stack.add(j)
                    }
                }
            }
        }
        if (revealed == n * n - total) {
            state = 2
            endT = 0L
            for (i in 0 until n * n) {
                if (mine[i] && !flag[i]) {
                    flag[i] = true
                    flags++
                }
            }
        }
    }

    private fun chord(x: Int, y: Int) {
        val i = y * n + x
        if (!rev[i] || adj[i] == 0) return
        var f = 0
        for (dy in -1..1) {
            for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val nx = x + dx
                val ny = y + dy
                if (nx < 0 || ny < 0 || nx >= n || ny >= n) continue
                if (flag[ny * n + nx]) f++
            }
        }
        if (f != adj[i]) return
        for (dy in -1..1) {
            for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val nx = x + dx
                val ny = y + dy
                if (nx < 0 || ny < 0 || nx >= n || ny >= n) continue
                reveal(nx, ny)
            }
        }
    }

    override fun update(dt: Long) {
        t += dt
        if (state == 0 && placed) ms += dt
        if (state == 3) {
            endT += dt
            if (endT > 1400L) {
                state = 4
                con.finishGame(Game.MINAS, diff, score(false), secs(), false)
            }
        } else if (state == 2) {
            endT += dt
            if (endT > 800L) {
                state = 4
                con.finishGame(Game.MINAS, diff, score(true), secs(), true)
            }
        }
    }

    override fun onKey(k: Key, repeat: Boolean) {
        when (k) {
            Key.UP -> if (state == 0 && cy > 0) cy--
            Key.DOWN -> if (state == 0 && cy < n - 1) cy++
            Key.LEFT -> if (state == 0 && cx > 0) cx--
            Key.RIGHT -> if (state == 0 && cx < n - 1) cx++
            Key.A -> {
                if (!repeat && state == 0) {
                    if (rev[cy * n + cx]) chord(cx, cy) else reveal(cx, cy)
                }
            }
            Key.B -> {
                if (!repeat && state == 0) {
                    val i = cy * n + cx
                    if (!rev[i]) {
                        flag[i] = !flag[i]
                        if (flag[i]) flags++ else flags--
                    }
                }
            }
            Key.START -> {
                if (!repeat) {
                    if (state == 0) state = 1 else if (state == 1) state = 0
                }
            }
            Key.SELECT -> {
                if (!repeat) {
                    if (state == 1) con.go(MenuScreen(con)) else if (state == 0) state = 1
                }
            }
        }
    }

    override fun onAppPause() {
        if (state == 0) state = 1
    }

    override fun draw(c: Canvas, w: Float, h: Float) {
        G.text(c, "MINAS " + (total - flags), 8f, 22f, 16f, G.DARK)
        G.text(c, G.fmt(secs()), w - 8f, 22f, 16f, G.DARK, Paint.Align.RIGHT)
        G.rect(c, 6f, 27f, w - 6f, 29f, G.DARK)

        if (state == 1) {
            G.box(c, w, h, listOf("PAUSA", "START: SEGUIR", "SELECT: SALIR"), 18f)
            return
        }

        val px8 = maxOf(2, (cell - 6) / 8).toFloat()
        val off = (cell - 8 * px8) / 2f
        val numSize = if (cell >= 34) 24f else if (cell >= 18) 16f else 8f

        for (y in 0 until n) {
            for (x in 0 until n) {
                val i = y * n + x
                val px = ox + x * cell
                val py = oy + y * cell
                val open = rev[i] || (state == 3 && mine[i] && !flag[i])
                if (open) {
                    G.rect(c, px, py, px + cell, py + cell, if (i == hit) G.DARK else G.BG)
                    G.frame(c, px, py, px + cell, py + cell, 1f, G.LIGHT)
                    if (mine[i]) {
                        G.sprite(c, bomb, px + off, py + off, px8, if (i == hit) G.BG else G.DARK)
                    } else if (adj[i] > 0) {
                        G.text(
                            c, adj[i].toString(), px + cell / 2f, py + cell / 2f + numSize * 0.44f,
                            numSize, G.DARK, Paint.Align.CENTER
                        )
                    }
                } else {
                    G.rect(c, px, py, px + cell, py + cell, G.MID)
                    G.rect(c, px, py, px + cell - 2f, py + cell - 2f, G.HI)
                    G.rect(c, px + 2f, py + 2f, px + cell - 2f, py + cell - 2f, G.LIGHT)
                    if (flag[i]) G.sprite(c, flagSprite, px + off, py + off, px8, G.DARK)
                }
            }
        }

        if (state == 0) {
            val px = ox + cx * cell
            val py = oy + cy * cell
            G.frame(c, px, py, px + cell, py + cell, 3f, G.DARK)
            if ((t / 400L) % 2L == 0L) {
                G.frame(c, px + 3f, py + 3f, px + cell - 3f, py + cell - 3f, 1f, G.MID)
            }
        }
    }
}
