package app.pasatiempos

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.MotionEvent
import android.view.View

/**
 * Carcasa tipo Game Boy: dibuja el cuerpo, los botones y la pantalla (LCD),
 * recibe los toques y los convierte en teclas para la pantalla actual.
 */
class ConsoleView(val activity: Activity) : View(activity) {

    val store = Store(activity)
    var lcdW = 376f
    var lcdH = 340f

    private val lcdX = 52f
    private val lcdY = 70f
    private var scale = 1f
    private var logicalH = 854f
    private var bezelB = 440f
    private var dpX = 125f
    private var dpY = 600f
    private var aX = 400f
    private var aY = 570f
    private var bX = 318f
    private var bY = 628f
    private var selX = 150f
    private var staX = 270f
    private var sbY = 770f

    private var screen: Screen? = null
    private var overlay: GameOverOverlay? = null
    private val held = HashMap<Int, Key>()
    private val hold = HashMap<Key, LongArray>()
    private val ignored = HashSet<Int>()
    private var lastFrame = 0L

    private val vib: Vibrator? = activity.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    private val bmpPaint = Paint()
    private val gameOverBmp: Bitmap? = try {
        val o = BitmapFactory.Options()
        o.inScaled = false
        BitmapFactory.decodeStream(activity.assets.open("gameover.png"), null, o)
    } catch (e: Exception) {
        null
    }

    private val OUT = 0xFF2B2A3A.toInt()
    private val BODY = 0xFFD8D4C8.toInt()
    private val BODY_HI = 0xFFEFECE2.toInt()
    private val BEZEL = 0xFF4B4868.toInt()
    private val DP = 0xFF4B4868.toInt()
    private val DPD = 0xFF35334D.toInt()
    private val BTN = 0xFFC2234F.toInt()
    private val BTN_D = 0xFF8E1538.toInt()
    private val BTN_HI = 0xFFE5688A.toInt()
    private val GREY = 0xFF8D88A0.toInt()
    private val LABEL = 0xFF7B7690.toInt()

    // ---------- navegación ----------

    fun go(s: Screen) {
        screen = s
        resetInput()
    }

    fun finishGame(game: Game, diff: Diff, score: Int, secs: Int, won: Boolean) {
        val next: () -> Unit = {
            if (store.qualifies(game, diff, score)) {
                go(NameEntryScreen(this, game, diff, score, secs))
            } else {
                go(ScoresScreen(this, game, diff, -1))
            }
        }
        if (won) {
            go(ResultScreen(this, "¡GANASTE!", score, secs, diff, next))
        } else {
            showGameOver("FIN DEL JUEGO", score, secs, diff, next)
        }
    }

    fun showGameOver(title: String, score: Int, secs: Int, diff: Diff, onDone: () -> Unit) {
        resetInput()
        overlay = GameOverOverlay(title, score, secs, diff, onDone)
    }

    fun onAppPause() {
        screen?.onAppPause()
    }

    fun onBack() {
        if (overlay != null) return
        val s = screen
        if (s is TitleScreen) activity.finish() else s?.onKey(Key.SELECT, false)
    }

    private fun resetInput() {
        ignored.addAll(held.keys)
        held.clear()
        hold.clear()
    }

    // ---------- tamaño y disposición ----------

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        scale = w / 480f
        logicalH = h / scale
        val extra = if (logicalH > 854f) logicalH - 854f else 0f
        lcdH = 340f + extra
        bezelB = lcdY + lcdH + 30f
        dpX = 125f
        dpY = logicalH - 254f
        aX = 400f
        aY = logicalH - 284f
        bX = 318f
        bY = logicalH - 226f
        selX = 150f
        staX = 270f
        sbY = logicalH - 84f
        if (screen == null) screen = TitleScreen(this)
    }

    // ---------- dibujo ----------

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        var dt = if (lastFrame == 0L) 16L else now - lastFrame
        lastFrame = now
        if (dt > 100L) dt = 100L
        tick(dt)

        c.drawColor(Color.BLACK)
        c.save()
        c.scale(scale, scale)
        val ov = overlay
        if (ov != null) {
            ov.draw(c)
        } else {
            drawShell(c)
            drawLcd(c)
        }
        c.restore()
        postInvalidateOnAnimation()
    }

    private fun drawLcd(c: Canvas) {
        val s = screen ?: return
        c.save()
        c.translate(lcdX, lcdY)
        c.clipRect(0f, 0f, lcdW, lcdH)
        G.rect(c, 0f, 0f, lcdW, lcdH, G.BG)
        s.draw(c, lcdW, lcdH)
        c.restore()
    }

    private fun drawShell(c: Canvas) {
        val pressed = HashSet<Key>(held.values)

        // cuerpo
        G.stepRect(c, 8f, 8f, 472f, logicalH - 8f, 4f, OUT)
        G.stepRect(c, 12f, 12f, 468f, logicalH - 12f, 4f, BODY)
        G.rect(c, 24f, 14f, 456f, 18f, BODY_HI)

        // rejilla del altavoz (esquina inferior derecha)
        c.save()
        c.clipRect(12f, 12f, 468f, logicalH - 12f)
        for (i in 0 until 4) {
            val x = 340f + i * 30f
            G.line(c, x, logicalH - 26f, x + 70f, logicalH - 96f, 10f, GREY)
        }
        c.restore()

        // bisel de la pantalla
        G.stepRect(c, 30f, 40f, 450f, bezelB, 4f, OUT)
        G.stepRect(c, 34f, 44f, 446f, bezelB - 4f, 4f, BEZEL)
        G.rect(c, lcdX - 4f, lcdY - 4f, lcdX + lcdW + 4f, lcdY + lcdH + 4f, OUT)
        G.rect(c, 38f, 196f, 46f, 204f, 0xFF5FD35F.toInt())

        // logotipo
        if (bezelB + 62f < dpY - 62f) {
            G.shadowText(c, "PASATIEMPOS", 240f, bezelB + 46f, 30f, 0xFFA29DAE.toInt(), BODY_HI, Paint.Align.CENTER)
        }

        // cruz
        G.rect(c, dpX - 66f, dpY - 25f, dpX + 66f, dpY + 25f, OUT)
        G.rect(c, dpX - 25f, dpY - 66f, dpX + 25f, dpY + 66f, OUT)
        G.rect(c, dpX - 62f, dpY - 21f, dpX + 62f, dpY + 21f, DP)
        G.rect(c, dpX - 21f, dpY - 62f, dpX + 21f, dpY + 62f, DP)
        G.rect(c, dpX - 62f, dpY - 21f, dpX - 21f, dpY - 17f, 0xFF6A6688.toInt())
        G.rect(c, dpX + 21f, dpY - 21f, dpX + 62f, dpY - 17f, 0xFF6A6688.toInt())
        if (pressed.contains(Key.UP)) G.rect(c, dpX - 21f, dpY - 62f, dpX + 21f, dpY - 12f, DPD)
        if (pressed.contains(Key.DOWN)) G.rect(c, dpX - 21f, dpY + 12f, dpX + 21f, dpY + 62f, DPD)
        if (pressed.contains(Key.LEFT)) G.rect(c, dpX - 62f, dpY - 21f, dpX - 12f, dpY + 21f, DPD)
        if (pressed.contains(Key.RIGHT)) G.rect(c, dpX + 12f, dpY - 21f, dpX + 62f, dpY + 21f, DPD)
        G.rect(c, dpX - 10f, dpY - 10f, dpX + 10f, dpY + 10f, DPD)

        // A y B
        drawRound(c, bX, bY, pressed.contains(Key.B))
        drawRound(c, aX, aY, pressed.contains(Key.A))
        G.text(c, "B", bX, bY + 78f, 22f, LABEL, Paint.Align.CENTER)
        G.text(c, "A", aX, aY + 78f, 22f, LABEL, Paint.Align.CENTER)

        // Select y Start
        drawPill(c, selX, sbY, "SELECT", pressed.contains(Key.SELECT))
        drawPill(c, staX, sbY, "START", pressed.contains(Key.START))
    }

    private fun drawRound(c: Canvas, cx: Float, cy: Float, down: Boolean) {
        val o = if (down) 3f else 0f
        G.circle(c, cx, cy + o, 44f, OUT)
        G.circle(c, cx, cy + o, 40f, if (down) BTN_D else BTN)
        if (!down) G.circle(c, cx - 12f, cy - 12f, 10f, BTN_HI)
    }

    private fun drawPill(c: Canvas, cx: Float, cy: Float, label: String, down: Boolean) {
        c.save()
        c.rotate(-25f, cx, cy)
        G.pill(c, cx, cy, 88f, 24f, OUT)
        G.pill(c, cx, cy, 82f, 18f, if (down) 0xFF6E6A82.toInt() else GREY)
        G.text(c, label, cx, cy + 40f, 15f, LABEL, Paint.Align.CENTER)
        c.restore()
    }

    // ---------- entrada ----------

    private fun hit(x: Float, y: Float): Key? {
        if (dist(x, y, aX, aY) < 56f && dist(x, y, aX, aY) <= dist(x, y, bX, bY)) return Key.A
        if (dist(x, y, bX, bY) < 56f) return Key.B
        val dx = x - dpX
        val dy = y - dpY
        val adx = if (dx < 0) -dx else dx
        val ady = if (dy < 0) -dy else dy
        if (adx <= 105f && ady <= 105f && (adx > 20f || ady > 20f)) {
            return if (adx > ady) {
                if (dx < 0) Key.LEFT else Key.RIGHT
            } else {
                if (dy < 0) Key.UP else Key.DOWN
            }
        }
        if (y > sbY - 34f && y < sbY + 44f) {
            if (x > selX - 60f && x < selX + 60f) return Key.SELECT
            if (x >= staX - 60f && x < staX + 60f) return Key.START
        }
        return null
    }

    private fun dist(x0: Float, y0: Float, x1: Float, y1: Float): Float {
        val dx = x0 - x1
        val dy = y0 - y1
        return Math.sqrt((dx * dx + dy * dy).toDouble()).toFloat()
    }

    private fun press(id: Int, k: Key) {
        held[id] = k
        hold[k] = longArrayOf(0L, 0L)
        if (store.vibration) {
            vib?.vibrate(VibrationEffect.createOneShot(12L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
        fire(k, false)
    }

    private fun release(id: Int) {
        val k = held.remove(id)
        if (k != null && !held.containsValue(k)) hold.remove(k)
    }

    private fun fire(k: Key, repeat: Boolean) {
        if (overlay != null) return
        screen?.onKey(k, repeat)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val id = e.getPointerId(i)
                ignored.remove(id)
                val ov = overlay
                if (ov != null) {
                    ov.tap()
                    ignored.add(id)
                } else {
                    val k = hit(e.getX(i) / scale, e.getY(i) / scale)
                    if (k != null) press(id, k)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (overlay == null) {
                    for (i in 0 until e.pointerCount) {
                        val id = e.getPointerId(i)
                        if (ignored.contains(id)) continue
                        val k = hit(e.getX(i) / scale, e.getY(i) / scale)
                        val old = held[id]
                        if (k != old) {
                            if (old != null) release(id)
                            if (k != null) press(id, k)
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = e.getPointerId(e.actionIndex)
                ignored.remove(id)
                release(id)
            }
            MotionEvent.ACTION_CANCEL -> {
                held.clear()
                hold.clear()
                ignored.clear()
            }
        }
        return true
    }

    // ---------- ciclo ----------

    private fun tick(dt: Long) {
        val ov = overlay
        ov?.update(dt)
        if (overlay == null) {
            val keys = ArrayList<Key>(held.values)
            for (k in keys) {
                if (k != Key.UP && k != Key.DOWN && k != Key.LEFT && k != Key.RIGHT) continue
                val st = hold[k] ?: continue
                st[0] += dt
                if (st[0] >= 280L) {
                    st[1] += dt
                    while (st[1] >= 100L) {
                        st[1] -= 100L
                        fire(k, true)
                        if (!held.containsValue(k)) break
                    }
                }
            }
        }
        screen?.update(dt)
    }

    // ---------- pantalla de derrota ----------

    private inner class GameOverOverlay(
        val title: String,
        val score: Int,
        val secs: Int,
        val diff: Diff,
        val onDone: () -> Unit
    ) {
        private var t = 0L

        fun update(dt: Long) {
            t += dt
        }

        fun tap() {
            if (t < 900L) return
            overlay = null
            resetInput()
            onDone()
        }

        fun draw(c: Canvas) {
            G.rect(c, 0f, 0f, 480f, logicalH, Color.BLACK)
            val top = (logicalH - 854f) / 2f
            val bmp = gameOverBmp
            if (bmp != null) {
                bmpPaint.isFilterBitmap = false
                c.drawBitmap(bmp, null, RectF(0f, top, 480f, top + 854f), bmpPaint)
            }
            val ty = if (top + 150f > 90f) top + 150f else 90f
            G.fancy(
                c, title, 240f, ty, 54f,
                0xFFF4E8C1.toInt(), 0xFFB8D8B0.toInt(), 0xFF3B1F2B.toInt(), 0xFF1A0E14.toInt()
            )
            val hint = logicalH - 36f
            val cream = 0xFFF4E8C1.toInt()
            val shadow = 0xFF3B1F2B.toInt()
            G.shadowText(c, "PUNTAJE  $score", 240f, hint - 130f, 38f, cream, shadow, Paint.Align.CENTER)
            G.shadowText(c, "TIEMPO  " + G.fmt(secs), 240f, hint - 84f, 30f, cream, shadow, Paint.Align.CENTER)
            G.shadowText(c, "DIFICULTAD  " + diff.label, 240f, hint - 44f, 30f, cream, shadow, Paint.Align.CENTER)
            if (t > 900L && (t / 500L) % 2L == 0L) {
                G.text(c, "TOCA PARA CONTINUAR", 240f, hint + 6f, 22f, 0xFFB8D8B0.toInt(), Paint.Align.CENTER)
            }
        }
    }
}
