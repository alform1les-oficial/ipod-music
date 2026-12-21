package app.pasatiempos

import android.graphics.Canvas
import android.graphics.Paint

class SnakeScreen(val con: ConsoleView, val diff: Diff) : Screen {
    private val cell = 16
    private val cols = ((con.lcdW - 8f) / cell).toInt()
    private val rows = ((con.lcdH - 40f) / cell).toInt()
    private val ox = (con.lcdW - cols * cell) / 2f
    private val oy = 34f + ((con.lcdH - 40f) - rows * cell) / 2f

    private val body = ArrayDeque<Int>()
    private val occ = BooleanArray(cols * rows)
    private val wall = BooleanArray(cols * rows)
    private val pending = ArrayDeque<Int>()
    private val rnd = java.util.Random()

    private var dir = 1
    private var food = -1
    private var score = 0
    private var foods = 0
    private var ms = 0L
    private var acc = 0L
    private var deadT = 0L
    private var state = 0 // 0 listo, 1 jugando, 2 pausa, 3 muerta, 4 terminado
    private var interval = when (diff) {
        Diff.FACIL -> 150L
        Diff.MEDIO -> 115L
        Diff.DIFICIL -> 85L
    }
    private val wrap = diff == Diff.FACIL

    private val apple = arrayOf(
        "....##..",
        "...#....",
        ".######.",
        "########",
        "########",
        "########",
        ".######.",
        "..#..#.."
    )

    init {
        val sy = rows / 2
        for (i in 0 until 3) {
            val idx = sy * cols + 4 + i
            body.addLast(idx)
            occ[idx] = true
        }
        if (diff == Diff.DIFICIL) {
            var n = 0
            while (n < 8) {
                val x = rnd.nextInt(cols)
                val y = rnd.nextInt(rows)
                if (y >= sy - 1 && y <= sy + 1) continue
                val i = y * cols + x
                if (wall[i]) continue
                wall[i] = true
                n++
            }
        }
        placeFood()
    }

    private fun placeFood() {
        val free = ArrayList<Int>()
        for (i in 0 until cols * rows) if (!occ[i] && !wall[i]) free.add(i)
        food = if (free.isEmpty()) -1 else free[rnd.nextInt(free.size)]
    }

    private fun secs(): Int = (ms / 1000L).toInt()

    private fun die() {
        state = 3
        deadT = 0L
    }

    private fun step() {
        if (pending.isNotEmpty()) dir = pending.removeFirst()
        val head = body.last()
        var x = head % cols
        var y = head / cols
        when (dir) {
            0 -> y--
            1 -> x++
            2 -> y++
            else -> x--
        }
        if (wrap) {
            x = (x + cols) % cols
            y = (y + rows) % rows
        } else if (x < 0 || y < 0 || x >= cols || y >= rows) {
            die()
            return
        }
        val idx = y * cols + x
        val grow = idx == food
        if (!grow) {
            val t = body.removeFirst()
            occ[t] = false
        }
        if (wall[idx] || occ[idx]) {
            die()
            return
        }
        body.addLast(idx)
        occ[idx] = true
        if (grow) {
            score += 10 * diff.mult
            foods++
            if (foods % 5 == 0 && interval > 55L) interval -= 5L
            placeFood()
            if (food == -1) {
                state = 4
                con.finishGame(Game.SNAKE, diff, score, secs(), true)
            }
        }
    }

    override fun update(dt: Long) {
        if (state == 1) {
            ms += dt
            acc += dt
            while (acc >= interval && state == 1) {
                acc -= interval
                step()
            }
        } else if (state == 3) {
            deadT += dt
            if (deadT > 1100L) {
                state = 4
                con.finishGame(Game.SNAKE, diff, score, secs(), false)
            }
        }
    }

    private fun turn(d: Int) {
        if (state == 0) state = 1
        if (state != 1) return
        val last = if (pending.isEmpty()) dir else pending.last()
        if (d == last || d == (last + 2) % 4) return
        if (pending.size < 2) pending.addLast(d)
    }

    override fun onKey(k: Key, repeat: Boolean) {
        if (repeat) return
        when (k) {
            Key.UP -> turn(0)
            Key.RIGHT -> turn(1)
            Key.DOWN -> turn(2)
            Key.LEFT -> turn(3)
            Key.A -> {
                if (state == 0) state = 1
            }
            Key.START -> {
                if (state == 0) state = 1
                else if (state == 1) state = 2
                else if (state == 2) state = 1
            }
            Key.SELECT -> {
                if (state == 0 || state == 2) con.go(MenuScreen(con))
                else if (state == 1) state = 2
            }
            else -> {
            }
        }
    }

    override fun onAppPause() {
        if (state == 1) state = 2
    }

    private fun cellRect(c: Canvas, idx: Int, inset: Float, color: Int) {
        val x = ox + (idx % cols) * cell
        val y = oy + (idx / cols) * cell
        G.rect(c, x + inset, y + inset, x + cell - inset, y + cell - inset, color)
    }

    override fun draw(c: Canvas, w: Float, h: Float) {
        G.text(c, "PUNTOS $score", 8f, 22f, 16f, G.DARK)
        G.text(c, G.fmt(secs()), w - 8f, 22f, 16f, G.DARK, Paint.Align.RIGHT)
        G.rect(c, 6f, 27f, w - 6f, 29f, G.DARK)

        val gw = cols * cell
        val gh = rows * cell
        G.frame(c, ox - 3f, oy - 3f, ox + gw + 3f, oy + gh + 3f, 3f, if (wrap) G.LIGHT else G.DARK)

        for (i in 0 until cols * rows) {
            if (wall[i]) {
                cellRect(c, i, 0f, G.DARK)
                val x = ox + (i % cols) * cell
                val y = oy + (i / cols) * cell
                G.rect(c, x + 3f, y + 3f, x + 7f, y + 7f, G.LIGHT)
                G.rect(c, x + 9f, y + 9f, x + 13f, y + 13f, G.LIGHT)
            }
        }

        if (food >= 0) {
            val fx = ox + (food % cols) * cell
            val fy = oy + (food / cols) * cell
            G.sprite(c, apple, fx, fy, 2f, G.DARK)
        }

        val visible = state != 3 || (deadT / 150L) % 2L == 0L
        if (visible) {
            for (i in body) cellRect(c, i, 1f, G.DARK)
            val head = body.last()
            cellRect(c, head, 0f, G.DARK)
            val hx = ox + (head % cols) * cell
            val hy = oy + (head / cols) * cell
            when (dir) {
                1 -> {
                    G.rect(c, hx + 9f, hy + 3f, hx + 12f, hy + 6f, G.BG)
                    G.rect(c, hx + 9f, hy + 10f, hx + 12f, hy + 13f, G.BG)
                }
                3 -> {
                    G.rect(c, hx + 4f, hy + 3f, hx + 7f, hy + 6f, G.BG)
                    G.rect(c, hx + 4f, hy + 10f, hx + 7f, hy + 13f, G.BG)
                }
                0 -> {
                    G.rect(c, hx + 3f, hy + 4f, hx + 6f, hy + 7f, G.BG)
                    G.rect(c, hx + 10f, hy + 4f, hx + 13f, hy + 7f, G.BG)
                }
                else -> {
                    G.rect(c, hx + 3f, hy + 9f, hx + 6f, hy + 12f, G.BG)
                    G.rect(c, hx + 10f, hy + 9f, hx + 13f, hy + 12f, G.BG)
                }
            }
        }

        if (state == 0) {
            G.box(c, w, h, listOf("¡LISTO!", "A: EMPEZAR"), 20f)
        } else if (state == 2) {
            G.box(c, w, h, listOf("PAUSA", "START: SEGUIR", "SELECT: SALIR"), 18f)
        }
    }
}
