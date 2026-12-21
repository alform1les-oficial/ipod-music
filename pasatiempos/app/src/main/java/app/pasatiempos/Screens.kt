package app.pasatiempos

import android.graphics.Canvas
import android.graphics.Paint

private fun header(c: Canvas, w: Float, text: String) {
    val size = if (text.length * 24f > w - 24f) 16f else 24f
    G.text(c, text, w / 2f, 30f, size, G.DARK, Paint.Align.CENTER)
    G.rect(c, 10f, 38f, w - 10f, 41f, G.DARK)
}

// ---------------------------------------------------------------- Título

class TitleScreen(val con: ConsoleView) : Screen {
    private var t = 0L

    override fun update(dt: Long) {
        t += dt
    }

    override fun draw(c: Canvas, w: Float, h: Float) {
        G.frame(c, 8f, 8f, w - 8f, h - 8f, 4f, G.DARK)
        G.frame(c, 14f, 14f, w - 14f, h - 14f, 2f, G.MID)
        val cy = h * 0.40f
        G.shadowBig(c, "PASA", w / 2f, cy - 6f, 64f, G.DARK, G.LIGHT, Paint.Align.CENTER)
        G.shadowBig(c, "TIEMPOS", w / 2f, cy + 62f, 64f, G.DARK, G.LIGHT, Paint.Align.CENTER)
        if ((t / 500L) % 2L == 0L) {
            G.text(c, "PRESIONA START", w / 2f, h - 46f, 16f, G.DARK, Paint.Align.CENTER)
        }
    }

    override fun onKey(k: Key, repeat: Boolean) {
        if (repeat) return
        if (k == Key.START || k == Key.A) con.go(MenuScreen(con))
    }
}

// ---------------------------------------------------------------- Menú

class MenuScreen(val con: ConsoleView) : Screen {
    companion object {
        var last = 0
    }

    private val items = ArrayList<String>()
    private var sel = last
    private var msgT = 0L

    init {
        for (g in Game.values()) items.add(g.title)
        items.add("PUNTAJES")
        items.add("AJUSTES")
        if (sel >= items.size) sel = 0
    }

    override fun update(dt: Long) {
        if (msgT > 0L) msgT -= dt
    }

    override fun draw(c: Canvas, w: Float, h: Float) {
        header(c, w, "MENÚ")
        val top = 46f
        val step = minOf(36f, (h - top - 8f) / items.size)
        val games = Game.values()
        for (i in items.indices) {
            val y0 = top + i * step
            val mid = y0 + step * 0.5f
            val ready = i >= games.size || games[i].ready
            val on = i == sel
            if (on) G.rect(c, 10f, y0, w - 10f, y0 + step - 2f, G.DARK)
            val col = if (on) G.BG else if (ready) G.DARK else G.MID
            G.text(c, items[i], 38f, mid + 7f, 16f, col)
            if (on) G.tri(c, 16f, mid - 7f, 16f, mid + 7f, 28f, mid, G.BG)
            if (!ready) G.text(c, "PRONTO", w - 18f, mid + 4f, 8f, col, Paint.Align.RIGHT)
        }
        if (msgT > 0L) G.box(c, w, h, listOf("PRÓXIMAMENTE"))
    }

    override fun onKey(k: Key, repeat: Boolean) {
        when (k) {
            Key.UP -> sel = (sel + items.size - 1) % items.size
            Key.DOWN -> sel = (sel + 1) % items.size
            Key.A, Key.START -> if (!repeat) choose()
            Key.B, Key.SELECT -> if (!repeat) con.go(TitleScreen(con))
            else -> {
            }
        }
        last = sel
    }

    private fun choose() {
        val games = Game.values()
        if (sel < games.size) {
            val g = games[sel]
            if (g.ready) con.go(DifficultyScreen(con, g)) else msgT = 1200L
        } else if (sel == games.size) {
            val d = Diff.values()[con.store.lastDiff.coerceIn(0, 2)]
            con.go(ScoresScreen(con, Game.SNAKE, d, -1))
        } else {
            con.go(SettingsScreen(con))
        }
    }
}

// ---------------------------------------------------------------- Dificultad

class DifficultyScreen(val con: ConsoleView, val game: Game) : Screen {
    private var sel = con.store.lastDiff.coerceIn(0, 2)

    private val desc: Array<String> = when (game) {
        Game.SNAKE -> arrayOf("SIN PAREDES", "CON PAREDES", "PAREDES Y BLOQUES")
        Game.MINAS -> arrayOf("8X8, 9 MINAS", "10X10, 18 MINAS", "12X12, 30 MINAS")
        Game.TETRIS -> arrayOf("NIVEL INICIAL 1", "NIVEL INICIAL 4", "NIVEL INICIAL 7")
        Game.SUDOKU -> arrayOf("40 PISTAS", "32 PISTAS", "26 PISTAS")
        Game.SOPA -> arrayOf("9X9, 6 PALABRAS", "11X11, 8 PALABRAS", "13X13, 10 PALABRAS")
        Game.PALABRA -> arrayOf("4 LETRAS", "5 LETRAS", "6 LETRAS")
        Game.MATES -> arrayOf("6 SÍMBOLOS", "7 SÍMBOLOS", "8 SÍMBOLOS")
        else -> arrayOf("", "", "")
    }

    override fun draw(c: Canvas, w: Float, h: Float) {
        header(c, w, game.title)
        val ds = Diff.values()
        for (i in ds.indices) {
            val y0 = 62f + i * 50f
            val on = i == sel
            if (on) G.rect(c, 10f, y0, w - 10f, y0 + 44f, G.DARK)
            G.text(c, ds[i].label, w / 2f, y0 + 33f, 24f, if (on) G.BG else G.DARK, Paint.Align.CENTER)
            if (on) {
                G.tri(c, 20f, y0 + 12f, 20f, y0 + 32f, 34f, y0 + 22f, G.BG)
                G.tri(c, w - 20f, y0 + 12f, w - 20f, y0 + 32f, w - 34f, y0 + 22f, G.BG)
            }
        }
        G.text(c, desc[sel], w / 2f, h - 44f, 16f, G.DARK, Paint.Align.CENTER)
        G.text(c, "A: JUGAR   B: VOLVER", w / 2f, h - 14f, 8f, G.MID, Paint.Align.CENTER)
    }

    override fun onKey(k: Key, repeat: Boolean) {
        when (k) {
            Key.UP -> sel = (sel + 2) % 3
            Key.DOWN -> sel = (sel + 1) % 3
            Key.A, Key.START -> if (!repeat) start()
            Key.B, Key.SELECT -> if (!repeat) con.go(MenuScreen(con))
            else -> {
            }
        }
    }

    private fun start() {
        con.store.lastDiff = sel
        val d = Diff.values()[sel]
        when (game) {
            Game.SNAKE -> con.go(SnakeScreen(con, d))
            Game.MINAS -> con.go(MinesScreen(con, d))
            Game.TETRIS -> con.go(TetrisScreen(con, d))
            Game.SUDOKU -> con.go(SudokuScreen(con, d))
            Game.SOPA -> con.go(WordSearchScreen(con, d))
            Game.PALABRA, Game.MATES -> con.go(GuessScreen(con, game, d))
            else -> {
            }
        }
    }
}

// ---------------------------------------------------------------- Puntajes

class ScoresScreen(val con: ConsoleView, game: Game, diff: Diff, private val hl: Int) : Screen {
    private val games = Game.values().filter { it.ready }
    private var gi = games.indexOf(game).coerceAtLeast(0)
    private var di = diff.ordinal
    private var t = 0L
    private var hlOn = hl

    override fun update(dt: Long) {
        t += dt
    }

    override fun draw(c: Canvas, w: Float, h: Float) {
        header(c, w, "PUNTAJES")
        val g = games[gi]
        val d = Diff.values()[di]
        G.text(c, g.title, w / 2f, 68f, 16f, G.DARK, Paint.Align.CENTER)
        G.tri(c, 22f, 54f, 22f, 70f, 12f, 62f, G.DARK)
        G.tri(c, w - 22f, 54f, w - 22f, 70f, w - 12f, 62f, G.DARK)
        G.text(c, d.label, w / 2f, 94f, 16f, G.MID, Paint.Align.CENTER)
        G.tri(c, w / 2f - 84f, 90f, w / 2f - 68f, 90f, w / 2f - 76f, 78f, G.MID)
        G.tri(c, w / 2f + 68f, 78f, w / 2f + 84f, 78f, w / 2f + 76f, 90f, G.MID)

        val list = con.store.top(g, d)
        if (list.isEmpty()) {
            G.text(c, "SIN PUNTAJES", w / 2f, h / 2f + 30f, 16f, G.MID, Paint.Align.CENTER)
            return
        }
        val top = 104f
        val step = minOf(24f, (h - top - 4f) / 10f)
        for (i in list.indices) {
            val y0 = top + i * step
            val base = y0 + step * 0.5f + 7f
            val inv = i == hlOn && (t / 350L) % 2L == 0L
            var col = G.DARK
            if (inv) {
                G.rect(c, 8f, y0, w - 8f, y0 + step, G.DARK)
                col = G.BG
            }
            val e = list[i]
            G.text(c, (i + 1).toString(), 10f, base, 16f, col)
            G.text(c, e.name, 52f, base, 16f, col)
            G.text(c, e.score.toString(), 262f, base, 16f, col, Paint.Align.RIGHT)
            G.text(c, G.fmt(e.secs), w - 10f, base, 16f, col, Paint.Align.RIGHT)
        }
    }

    override fun onKey(k: Key, repeat: Boolean) {
        when (k) {
            Key.LEFT -> {
                gi = (gi + games.size - 1) % games.size
                hlOn = -1
            }
            Key.RIGHT -> {
                gi = (gi + 1) % games.size
                hlOn = -1
            }
            Key.UP -> {
                di = (di + 2) % 3
                hlOn = -1
                con.store.lastDiff = di
            }
            Key.DOWN -> {
                di = (di + 1) % 3
                hlOn = -1
                con.store.lastDiff = di
            }
            Key.A, Key.B, Key.START, Key.SELECT -> if (!repeat) con.go(MenuScreen(con))
        }
    }
}

// ---------------------------------------------------------------- Ajustes

class SettingsScreen(val con: ConsoleView) : Screen {
    private var sel = 0
    private var confirm = false
    private var done = 0L

    override fun update(dt: Long) {
        if (done > 0L) done -= dt
    }

    override fun draw(c: Canvas, w: Float, h: Float) {
        header(c, w, "AJUSTES")
        val items = arrayOf(
            "VIBRACIÓN: " + (if (con.store.vibration) "SÍ" else "NO"),
            "BORRAR PUNTAJES",
            "VOLVER"
        )
        for (i in items.indices) {
            val y0 = 62f + i * 48f
            val on = i == sel
            if (on) G.rect(c, 10f, y0, w - 10f, y0 + 42f, G.DARK)
            G.text(c, items[i], w / 2f, y0 + 28f, 16f, if (on) G.BG else G.DARK, Paint.Align.CENTER)
        }
        if (confirm) {
            G.box(c, w, h, listOf("¿BORRAR TODO?", "A: SÍ   B: NO"))
        } else if (done > 0L) {
            G.box(c, w, h, listOf("PUNTAJES BORRADOS"))
        }
    }

    override fun onKey(k: Key, repeat: Boolean) {
        if (confirm) {
            if (repeat) return
            if (k == Key.A) {
                con.store.clearScores()
                confirm = false
                done = 1200L
            } else if (k == Key.B || k == Key.SELECT) {
                confirm = false
            }
            return
        }
        when (k) {
            Key.UP -> sel = (sel + 2) % 3
            Key.DOWN -> sel = (sel + 1) % 3
            Key.A, Key.START -> if (!repeat) {
                when (sel) {
                    0 -> con.store.vibration = !con.store.vibration
                    1 -> confirm = true
                    else -> con.go(MenuScreen(con))
                }
            }
            Key.B, Key.SELECT -> if (!repeat) con.go(MenuScreen(con))
            else -> {
            }
        }
    }
}

// ---------------------------------------------------------------- Nombre

class NameEntryScreen(
    val con: ConsoleView,
    val game: Game,
    val diff: Diff,
    val score: Int,
    val secs: Int
) : Screen {
    private val letters = IntArray(3)
    private var pos = 0
    private var t = 0L

    init {
        val n = con.store.lastName.padEnd(3, 'A')
        for (i in 0 until 3) letters[i] = (n[i] - 'A').coerceIn(0, 25)
    }

    override fun update(dt: Long) {
        t += dt
    }

    override fun draw(c: Canvas, w: Float, h: Float) {
        if ((t / 400L) % 2L == 0L) {
            G.text(c, "¡NUEVO RÉCORD!", w / 2f, 34f, 24f, G.DARK, Paint.Align.CENTER)
        }
        G.rect(c, 10f, 44f, w - 10f, 47f, G.DARK)
        G.text(c, "PUNTAJE  $score", w / 2f, 76f, 16f, G.DARK, Paint.Align.CENTER)
        G.text(c, "TIEMPO  " + G.fmt(secs), w / 2f, 100f, 16f, G.DARK, Paint.Align.CENTER)
        G.text(c, diff.label, w / 2f, 124f, 16f, G.MID, Paint.Align.CENTER)

        val by = h / 2f + 56f
        for (i in 0 until 3) {
            val x = w / 2f + (i - 1) * 76f
            val ch = ('A' + letters[i]).toString()
            G.text(c, ch, x, by, 64f, G.DARK, Paint.Align.CENTER)
            if (i == pos) {
                G.rect(c, x - 34f, by + 8f, x + 34f, by + 13f, G.DARK)
                if ((t / 300L) % 2L == 0L) {
                    G.tri(c, x - 14f, by - 64f, x + 14f, by - 64f, x, by - 78f, G.DARK)
                    G.tri(c, x - 14f, by + 28f, x + 14f, by + 28f, x, by + 42f, G.DARK)
                }
            } else {
                G.rect(c, x - 34f, by + 8f, x + 34f, by + 11f, G.LIGHT)
            }
        }
        G.text(c, "A: SIGUIENTE   B: ATRÁS", w / 2f, h - 28f, 8f, G.MID, Paint.Align.CENTER)
        G.text(c, "START: GUARDAR", w / 2f, h - 12f, 8f, G.MID, Paint.Align.CENTER)
    }

    override fun onKey(k: Key, repeat: Boolean) {
        when (k) {
            Key.UP -> letters[pos] = (letters[pos] + 1) % 26
            Key.DOWN -> letters[pos] = (letters[pos] + 25) % 26
            Key.LEFT -> if (!repeat && pos > 0) pos--
            Key.RIGHT -> if (!repeat && pos < 2) pos++
            Key.A -> if (!repeat) {
                if (pos < 2) pos++ else save()
            }
            Key.B -> if (!repeat && pos > 0) pos--
            Key.START -> if (!repeat) save()
            else -> {
            }
        }
    }

    private fun save() {
        val sb = StringBuilder()
        for (i in 0 until 3) sb.append('A' + letters[i])
        val name = sb.toString()
        con.store.lastName = name
        val rank = con.store.add(game, diff, Entry(name, score, secs))
        con.go(ScoresScreen(con, game, diff, rank))
    }
}

// ---------------------------------------------------------------- Resultado (victoria)

class ResultScreen(
    val con: ConsoleView,
    val title: String,
    val score: Int,
    val secs: Int,
    val diff: Diff,
    val next: () -> Unit
) : Screen {
    private var t = 0L

    override fun update(dt: Long) {
        t += dt
    }

    override fun draw(c: Canvas, w: Float, h: Float) {
        G.frame(c, 8f, 8f, w - 8f, h - 8f, 4f, G.DARK)
        G.shadowBig(c, title, w / 2f, 96f, 44f, G.DARK, G.LIGHT, Paint.Align.CENTER)
        G.text(c, "PUNTAJE  $score", w / 2f, 156f, 16f, G.DARK, Paint.Align.CENTER)
        G.text(c, "TIEMPO  " + G.fmt(secs), w / 2f, 190f, 16f, G.DARK, Paint.Align.CENTER)
        G.text(c, "DIFICULTAD", w / 2f, 224f, 16f, G.DARK, Paint.Align.CENTER)
        G.text(c, diff.label, w / 2f, 250f, 16f, G.MID, Paint.Align.CENTER)
        if (t > 500L && (t / 500L) % 2L == 0L) {
            G.text(c, "PRESIONA A", w / 2f, h - 30f, 16f, G.MID, Paint.Align.CENTER)
        }
    }

    override fun onKey(k: Key, repeat: Boolean) {
        if (repeat || t < 500L) return
        if (k == Key.A || k == Key.START) next()
    }
}
