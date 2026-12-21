package app.pasatiempos

import android.graphics.Canvas

enum class Key { UP, DOWN, LEFT, RIGHT, A, B, START, SELECT }

enum class Game(val title: String, val ready: Boolean) {
    SNAKE("SNAKE", true),
    MINAS("BUSCAMINAS", true),
    TETRIS("TETRIS", true),
    SUDOKU("SUDOKU", true),
    SOPA("SOPA DE LETRAS", true),
    PALABRA("PALABRA", true),
    MATES("MATES", true),
    CRUCI("CRUCIGRAMA", false)
}

enum class Diff(val label: String, val mult: Int) {
    FACIL("FÁCIL", 1),
    MEDIO("MEDIO", 2),
    DIFICIL("DIFÍCIL", 3)
}

class Entry(val name: String, val score: Int, val secs: Int)

interface Screen {
    fun update(dt: Long) {}
    fun draw(c: Canvas, w: Float, h: Float)
    fun onKey(k: Key, repeat: Boolean) {}
    fun onAppPause() {}
}
