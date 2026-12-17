package app.gymtetra

import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.MediaStore
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.util.Calendar

class TRow(val exId: String, val name: String, val muscles: List<String>, val sets: Int, val el: ExLog?)

class MainActivity : Activity() {

    private val act: Activity get() = this
    private lateinit var content: FrameLayout
    private lateinit var nav: LinearLayout
    private val navItems = ArrayList<TextView>()
    private val navIcons = ArrayList<NavIcon>()
    private var host: FrameLayout? = null
    private var restMascot: MascotView? = null
    private var tourView: View? = null
    private val tabNames = arrayOf("Inicio", "Actividad", "Rutinas", "Progreso", "Ajustes")
    private var curTab = 0

    private val stack = ArrayList<() -> View>()
    private val uiHandler = Handler(Looper.getMainLooper())

    private var curWeight = 0.0
    private var curReps = 10

    private var restEnd = 0L
    private var restTotal = 0L
    private var restTick: Runnable? = null
    private var homeTick: Runnable? = null

    private var progMode = 0
    private var progOff = 0
    private var pendingExport: (() -> Unit)? = null

    private val dayLetters = arrayOf("L", "M", "X", "J", "V", "S", "D")
    private val dowNames = arrayOf("dom", "lun", "mar", "mié", "jue", "vie", "sáb")
    private val monthsShort = arrayOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")

    // ---------- ciclo de vida y navegación ----------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val crashFile = File(filesDir, "crash.txt")
        val prev = try { if (crashFile.exists()) crashFile.readText() else null } catch (e: Exception) { null }
        val oldHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { crashFile.writeText(android.util.Log.getStackTraceString(e)) } catch (x: Exception) { }
            oldHandler?.uncaughtException(t, e)
        }
        if (prev != null) {
            showCrash(prev, crashFile)
            return
        }
        try {
            startUi()
        } catch (e: Throwable) {
            showCrash(android.util.Log.getStackTraceString(e), crashFile)
        }
    }

    private fun showCrash(trace: String, f: File) {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setBackgroundColor(Pal.BG)
        col.setPadding(dp(16), dp(24), dp(16), dp(16))
        col.addView(tv("GymBro encontró un error", 20f, Pal.ORANGE, true))
        col.addView(tv("Mándame una captura de este texto.", 13f, Pal.MUTED), lp(top = 4))
        val sv = ScrollView(this)
        val t = tv(trace.take(2500), 10f, Pal.TEXT)
        t.setPadding(0, dp(10), 0, dp(10))
        sv.addView(t)
        col.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        col.addView(btn("Borrar aviso") {
            try { f.delete() } catch (e: Exception) { }
            finish()
        })
        setContentView(col)
    }

    private fun startUi() {
        Store.init(this)
        window.statusBarColor = Pal.BG
        window.navigationBarColor = Pal.CARD
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Pal.BG)
        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        nav = buildNav()
        root.addView(nav, LinearLayout.LayoutParams(-1, dp(64)))
        val frame = FrameLayout(this)
        frame.addView(root, FrameLayout.LayoutParams(-1, -1))
        host = frame
        setContentView(frame)
        go { tabRoot(curTab) }
        if (!Store.tourDone) frame.post { startTour() }
    }

    override fun onResume() {
        super.onResume()
        if (stack.isNotEmpty()) render()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (tourView != null) {
            endTour()
            return
        }
        goBack()
    }

    private fun buildNav(): LinearLayout {
        val n = LinearLayout(this)
        n.setBackgroundColor(Pal.CARD)
        for (i in tabNames.indices) {
            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            col.gravity = Gravity.CENTER
            val ic = NavIcon(this, i)
            col.addView(ic, LinearLayout.LayoutParams(dp(24), dp(24)))
            val t = tv(tabNames[i], 11f, Pal.MUTED, true)
            t.gravity = Gravity.CENTER
            col.addView(t, lp(top = 2))
            col.setOnClickListener {
                buzz()
                tab(i)
            }
            n.addView(col, LinearLayout.LayoutParams(0, -1, 1f))
            navItems.add(t)
            navIcons.add(ic)
        }
        return n
    }

    private fun tabRoot(i: Int): View = when (i) {
        0 -> homeView()
        1 -> activityView()
        2 -> routinesView()
        3 -> progressTab()
        else -> settingsView()
    }

    private fun tab(i: Int) {
        curTab = i
        stack.clear()
        go { tabRoot(i) }
    }

    private fun render() {
        stopTicks()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        content.removeAllViews()
        nav.visibility = if (stack.size == 1) View.VISIBLE else View.GONE
        for ((i, t) in navItems.withIndex()) {
            val col = if (i == curTab) Pal.ORANGE else Pal.MUTED
            t.setTextColor(col)
            navIcons[i].color = col
        }
        content.addView(stack.last().invoke())
    }

    private fun go(b: () -> View) {
        stack.add(b)
        render()
    }

    private fun goBack() {
        if (stack.size > 1) {
            stack.removeAt(stack.size - 1)
            render()
        } else {
            finish()
        }
    }

    private fun replaceTop(b: () -> View) {
        stack.removeAt(stack.size - 1)
        go(b)
    }

    private fun goHome() {
        tab(0)
    }

    private fun keepScreen() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    // ---------- utilidades de interfaz ----------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun round(color: Int, radius: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(radius).toFloat()
        return g
    }

    private fun tv(t: String, sp: Float, color: Int = Pal.TEXT, bold: Boolean = false): TextView {
        val v = TextView(this)
        v.text = t
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        v.setTextColor(color)
        if (bold) v.typeface = Typeface.DEFAULT_BOLD
        return v
    }

    private fun lp(w: Int = -1, h: Int = -2, top: Int = 0, weight: Float = 0f): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(w, h, weight)
        p.topMargin = dp(top)
        return p
    }

    private fun buzz() {
        try {
            val v = getSystemService(Vibrator::class.java)
            v?.vibrate(VibrationEffect.createOneShot(14, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (e: Exception) {
        }
    }

    private fun btn(t: String, primary: Boolean = true, sp: Float = 16f, onClick: () -> Unit): TextView {
        val v = tv(t, sp, if (primary) Pal.ON_ORANGE else Pal.TEXT, true)
        v.gravity = Gravity.CENTER
        v.background = round(if (primary) Pal.ORANGE else Pal.EMPTY, 14)
        v.setPadding(dp(14), dp(14), dp(14), dp(14))
        v.setOnClickListener {
            buzz()
            onClick()
        }
        return v
    }

    private fun card(): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.background = round(Pal.CARD, 16)
        c.setPadding(dp(16), dp(14), dp(16), dp(14))
        return c
    }

    private fun vertical(): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.setPadding(dp(16), dp(12), dp(16), dp(24))
        return c
    }

    private fun bar(f: Float): ProgressBar {
        val b = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        b.max = 1000
        b.progress = (f.coerceIn(0f, 1f) * 1000).toInt()
        b.progressTintList = ColorStateList.valueOf(Pal.ORANGE)
        b.progressBackgroundTintList = ColorStateList.valueOf(Pal.EMPTY)
        return b
    }

    private fun mascot(
        hDp: Int, base: String, pool: List<String>, text: String?, bubble: Boolean = true
    ): MascotView {
        val m = MascotView(this)
        m.base = base
        m.pool = pool
        m.bubbleOn = bubble
        m.start()
        val pa = Buddy.pendingAnim
        if (pa != null) {
            val pt = Buddy.pendingText
            Buddy.pendingAnim = null
            Buddy.pendingText = null
            m.react(pa, pt ?: text)
        } else if (text != null) {
            m.say(text)
        }
        return m
    }

    private fun page(title: String, showBack: Boolean, build: LinearLayout.() -> Unit): View {
        val col = vertical()
        val head = LinearLayout(this)
        head.gravity = Gravity.CENTER_VERTICAL
        if (showBack) {
            val b = tv("‹", 32f, Pal.ORANGE, true)
            b.setPadding(0, 0, dp(14), 0)
            b.setOnClickListener { goBack() }
            head.addView(b)
        }
        head.addView(tv(title, 24f, Pal.TEXT, true))
        col.addView(head)
        col.build()
        val sv = ScrollView(this)
        sv.isFillViewport = true
        sv.addView(col)
        return sv
    }

    private fun field(hint: String, value: String, type: Int): EditText {
        val e = EditText(this)
        e.hint = hint
        e.setText(value)
        e.inputType = type
        e.setSingleLine(true)
        return e
    }

    private fun fmtDate(date: String): String {
        val p = date.split("-")
        if (p.size != 3) return date
        val m = p[1].toIntOrNull() ?: return date
        return (p[2].toIntOrNull() ?: 0).toString() + " " + monthsShort[(m - 1).coerceIn(0, 11)]
    }

    private fun fmtTime(ms: Long): String {
        val s = (ms + 999) / 1000
        return String.format("%d:%02d", s / 60, s % 60)
    }

    private fun fmtDur(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, sec) else String.format("%d:%02d", m, sec)
    }

    private fun toast(t: String) {
        Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
    }

    private fun numberDialog(title: String, initial: String, decimal: Boolean, onOk: (Double) -> Unit) {
        val type = if (decimal) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        else InputType.TYPE_CLASS_NUMBER
        val e = field("", initial, type)
        e.selectAll()
        val box = LinearLayout(this)
        box.setPadding(dp(20), dp(8), dp(20), 0)
        box.addView(e, lp())
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(box)
            .setPositiveButton("Aceptar") { _, _ ->
                val v = e.text.toString().replace(',', '.').toDoubleOrNull()
                if (v != null && v >= 0) onOk(v)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---------- inicio ----------

    private fun dayLabel(): String {
        val c = Calendar.getInstance()
        return dowNames[c.get(Calendar.DAY_OF_WEEK) - 1] + " " + c.get(Calendar.DAY_OF_MONTH) + " " +
            monthsShort[c.get(Calendar.MONTH)]
    }

    private fun weekValues(monday: Calendar, vals: ArrayList<Float?>, labs: ArrayList<String>) {
        val cc = monday.clone() as Calendar
        for (i in 0..6) {
            vals.add(Store.dayValue(Store.keyOf(cc)))
            labs.add(Store.DOW3[cc.get(Calendar.DAY_OF_WEEK) - 1])
            cc.add(Calendar.DAY_OF_MONTH, 1)
        }
    }

    private fun homeView(): View = page("Hoy · " + dayLabel(), false) {
        val log = Store.todayLog()
        val ci = if (log != null) Store.current(log) else null
        val el: ExLog? = if (log != null && ci != null) log.exs[ci] else null
        val frac = if (log != null) (Store.fraction(log.date) ?: 0f) else 0f
        val planned = Store.routineForDow(Calendar.getInstance().get(Calendar.DAY_OF_WEEK))
        val tip = when {
            log != null && log.exs.isNotEmpty() && log.done() >= log.exs.size -> "Hoy ya cumpliste. A descansar."
            log != null -> "Llevas ${log.done()} de ${log.exs.size} ejercicios. Sigue."
            planned != null -> "Hoy toca ${planned.name}. ¡Vamos!"
            else -> "Hoy no tienes rutina. Buen día para descansar."
        }
        val hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val night = hr >= 22 || hr < 6
        val streak = Streak.current()
        val tier = Streak.tier(streak)
        val tierBase = tier != null && tier.min >= 14 && !night
        val hm = mascot(
            84, if (night) "sleep" else if (tierBase) tier!!.anim else "idle",
            if (night) listOf("look") else listOf("look", "walk", "flex", "stretch", "dance", "wave", "jump") +
                (if (tier != null && !tierBase) (if (tier.scenes.isNotEmpty()) tier.scenes.filter { !Streak.isIntro(it) } else listOf(tier.anim)) else emptyList()), null
        )
        val extra = (if (tier != null) tier.lines else Streak.small(streak))
        if (!Buddy.greeted) {
            Buddy.greeted = true
            if (tier != null && !night) {
                val line = Buddy.pick(tier.lines) + " Racha: $streak días."
                if (tier.scenes.isNotEmpty()) {
                    val sc = Streak.sceneFor(streak, tier)
                    val ln = Streak.lineFor(sc, tier) + " Racha: $streak días."
                    if (Streak.isIntro(sc)) hm.playIntro(if (sc == "drop" && Buddy.rnd.nextBoolean()) "swing" else sc, ln)
                    else hm.react(sc, ln)
                } else {
                    hm.react(tier.anim, line)
                }
            } else {
                hm.react("wave", Buddy.greeting() + ". Soy tu GymBro. " + tip)
                hm.say(Buddy.greeting() + ". Soy tu GymBro. " + tip, 8000)
            }
        } else {
            val r = Buddy.rnd.nextInt(3)
            hm.say(if (r == 0) tip else if (r == 1 || extra.isEmpty()) Buddy.pick(Msgs.home) else Buddy.pick(extra))
        }
        hm.tapLines = Msgs.home + extra
        addView(hm, lp(-1, dp(84), 4))
        if (streak > 0) addView(tv("Racha: $streak " + (if (streak == 1) "día" else "días"), 12f, Pal.MUTED), lp(top = 2))

        val c1 = card()
        val top = LinearLayout(act)
        top.gravity = Gravity.CENTER_VERTICAL
        top.addView(RingView(act, frac), LinearLayout.LayoutParams(dp(110), dp(110)))
        val info = LinearLayout(act)
        info.orientation = LinearLayout.VERTICAL
        info.setPadding(dp(16), 0, 0, 0)
        info.addView(tv("Ejercicio actual", 13f, Pal.MUTED))
        val nm = if (log == null) "Sin sesión en curso" else if (el == null) "Rutina completa" else el.name
        info.addView(tv(nm, 18f, Pal.TEXT, true), lp(top = 2))
        val timeTv = tv("0:00", 24f, Pal.ORANGE, true)
        timeTv.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        info.addView(timeTv, lp(top = 6))
        top.addView(info, lp(0, -2, 0, 1f))
        c1.addView(top)
        val setsDone = if (el != null) minOf(el.sets.size, el.planned) else 0
        val setsTot = el?.planned ?: 0
        c1.addView(
            tv(if (el != null) "Series  $setsDone/$setsTot" else "Series  –", 13f, Pal.MUTED),
            lp(top = 14)
        )
        c1.addView(bar(if (setsTot > 0) setsDone.toFloat() / setsTot else 0f), lp(-1, dp(10), 6))
        if (log == null) {
            c1.addView(tv("Ve a Actividad para iniciar tu rutina.", 13f, Pal.MUTED), lp(top = 10))
        }
        addView(c1, lp(top = 12))

        val tick = object : Runnable {
            override fun run() {
                val t = if (el != null && el.openedAt > 0L) System.currentTimeMillis() - el.openedAt else 0L
                timeTv.text = fmtDur(t)
                uiHandler.postDelayed(this, 1000)
            }
        }
        homeTick = tick
        uiHandler.post(tick)

        val vals = ArrayList<Float?>()
        val labs = ArrayList<String>()
        weekValues(Store.mondayOf(Store.todayKey()), vals, labs)
        val c2 = card()
        c2.addView(tv("Progreso de la semana", 16f, Pal.TEXT, true))
        c2.addView(tv("% de series hechas por día", 12f, Pal.MUTED), lp(top = 2))
        c2.addView(AreaChartView(act, vals, labs), lp(-1, dp(170), 10))
        addView(c2, lp(top = 12))

        addView(tv("Calendario", 13f, Pal.MUTED), lp(top = 18))
        addView(tv("Toca un día para ver, corregir, añadir o borrar.", 12f, Pal.MUTED), lp(top = 2))
        val cal = CalendarView(act)
        cal.header = true
        cal.onDay = { y, m, d -> go { dayView(Store.key(y, m, d)) } }
        val side = resources.displayMetrics.widthPixels - dp(32)
        val wrap = card()
        wrap.setPadding(dp(8), dp(8), dp(8), dp(8))
        wrap.addView(cal, LinearLayout.LayoutParams(-1, (side * 1.02f).toInt()))
        addView(wrap, lp(top = 8))
    }

    private fun startRoutine(r: Routine) {
        if (r.exercises.isEmpty()) {
            toast("La rutina no tiene ejercicios")
            return
        }
        val d = Store.startSession(r)
        if (d == null) {
            toast("Hoy ya empezaste otra rutina")
            return
        }
        Buddy.pending("flex", "¡A entrenar!")
        openCurrent(d)
    }

    private fun openCurrent(d: DayLog) {
        val i = Store.current(d)
        if (i == null) {
            go { sessionView(d) }
        } else {
            initCur(d, i)
            go { exerciseView(d, i) }
        }
    }

    // ---------- actividad ----------

    private fun muscleState(m: String, rows: List<TRow>): Pair<String, Int> {
        val rel = rows.filter { m in it.muscles }
        if (rel.isEmpty()) return Pair("No toca hoy", Pal.MUTED)
        val els = rel.mapNotNull { it.el }
        if (els.isNotEmpty() && els.all { it.complete() }) return Pair("Hecho", Pal.GREEN)
        if (els.any { it.sets.isNotEmpty() || it.finished }) return Pair("Trabajando", Pal.ORANGE)
        return Pair("Pendiente", Pal.MUTED)
    }

    private fun chooseRoutine() {
        val rs = Store.routines.filter { it.exercises.isNotEmpty() }
        if (rs.isEmpty()) {
            toast("Crea una rutina con ejercicios primero")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("¿Qué rutina entrenas hoy?")
            .setItems(rs.map { it.name }.toTypedArray()) { _, which -> startRoutine(rs[which]) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun activityView(): View = page("Actividad", false) {
        val log = Store.todayLog()
        val dow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        val planned = Store.routineForDow(dow)
        val rows: List<TRow> = if (log != null) {
            log.exs.map { TRow(it.exId, it.name, it.muscles, it.planned, it) }
        } else if (planned != null) {
            planned.exercises.map { TRow(it.id, it.name, it.muscles, it.sets, null) }
        } else {
            emptyList()
        }

        val aTip = when {
            log != null -> "Toca Iniciar o Continuar y te acompaño."
            planned != null -> "Hoy: ${planned.name}. Toca Iniciar."
            else -> "Hoy no hay rutina. Descansa."
        }
        val am = mascot(84, "lift", listOf("curl", "squat", "look", "flex"), if (Buddy.rnd.nextInt(3) == 0) aTip else Buddy.pick(Msgs.activity + aTip))
        am.tapLines = Msgs.activity
        addView(am, lp(-1, dp(84), 4))
        addView(tv("Músculos", 13f, Pal.MUTED), lp(top = 14))
        val ms = Store.musclesInRoutines()
        if (ms.isEmpty()) {
            addView(
                tv("Asigna músculos a tus ejercicios en Rutinas y aparecerán aquí.", 14f, Pal.MUTED),
                lp(top = 8)
            )
        } else {
            val hs = HorizontalScrollView(act)
            hs.isHorizontalScrollBarEnabled = false
            val row = LinearLayout(act)
            val mon = Store.mondayOf(Store.todayKey())
            val ordered = ms.sortedBy { m -> if (rows.any { m in it.muscles }) 0 else 1 }
            for (m in ordered) {
                val c = card()
                val st = muscleState(m, rows)
                val head = LinearLayout(act)
                val txt = LinearLayout(act)
                txt.orientation = LinearLayout.VERTICAL
                txt.addView(tv(m, 17f, Pal.TEXT, true))
                txt.addView(tv(st.first, 13f, st.second, true), lp(top = 2))
                head.addView(txt, lp(0, -2, 0, 1f))
                val fig = BodyView(act)
                fig.side = Body.sideOf(m)
                fig.selected = setOf(m)
                fig.hiColor = if (st.second == Pal.MUTED) Pal.ORANGE else st.second
                head.addView(fig, LinearLayout.LayoutParams(dp(44), dp(92)))
                c.addView(head)
                val wk = Store.muscleWeek(m, mon)
                val f = if (wk.second > 0) wk.first.toFloat() / wk.second else 0f
                c.addView(bar(f), lp(-1, dp(8), 8))
                c.addView(tv("${wk.first}/${wk.second} series en la semana", 12f, Pal.MUTED), lp(top = 4))
                val p = LinearLayout.LayoutParams(dp(190), -2)
                p.rightMargin = dp(10)
                row.addView(c, p)
            }
            hs.addView(row)
            addView(hs, lp(top = 8))
        }

        val title = if (log != null) log.name else planned?.name ?: "Sin rutina hoy"
        addView(tv("Ejercicios de hoy · $title", 13f, Pal.MUTED), lp(top = 20))
        if (rows.isEmpty()) {
            addView(tv("No hay rutina programada para hoy.", 14f, Pal.MUTED), lp(top = 8))
        }
        val dateKey = log?.date ?: Store.todayKey()
        for ((i, r) in rows.withIndex()) {
            val c = card()
            val line = LinearLayout(act)
            line.gravity = Gravity.CENTER_VERTICAL
            line.addView(tv(r.name, 16f, Pal.TEXT, true), lp(0, -2, 0, 1f))
            val el = r.el
            if (el != null && el.sets.isNotEmpty()) {
                val topW = el.sets.maxOf { it.weight }
                val last = Store.lastTop(el.exId, dateKey)
                if (last != null && topW != last) {
                    val d = topW - last
                    val txt = (if (d > 0) "▲ +" else "▼ −") + fmtKg(Math.abs(d)) + " kg"
                    val dv = tv(txt, 13f, if (d > 0) Pal.GREEN else Pal.RED, true)
                    dv.setPadding(0, 0, dp(12), 0)
                    line.addView(dv)
                }
            }
            line.addView(tv("${r.sets} series", 14f, Pal.MUTED))
            c.addView(line)
            if (log != null) {
                c.setOnClickListener {
                    initCur(log, i)
                    go { exerciseView(log, i) }
                }
            }
            addView(c, lp(top = 8))
        }

        val label = if (log == null) "▶  Iniciar"
        else if (Store.current(log) == null) "Sesión completa"
        else "▶  Continuar"
        addView(btn(label, true, 18f) {
            if (log != null) {
                openCurrent(log)
            } else if (planned != null && planned.exercises.isNotEmpty()) {
                startRoutine(planned)
            } else {
                chooseRoutine()
            }
        }, lp(top = 18))
    }

    // ---------- rutinas ----------

    /** Siete rectángulos pequeños (Lun … Dom); se iluminan solo los días de la rutina. */
    private fun dayStrip(days: MutableSet<Int>, editable: Boolean, onChange: () -> Unit = {}): LinearLayout {
        val row = LinearLayout(this)
        for (dow in Store.weekDows()) {
            val chip = tv(Store.DOW3[dow - 1], 11f, Pal.TEXT, true)
            chip.gravity = Gravity.CENTER
            chip.setPadding(0, dp(8), 0, dp(8))
            fun paint() {
                val on = dow in days
                chip.background = round(if (on) Pal.ORANGE else Pal.EMPTY, 6)
                chip.setTextColor(if (on) Pal.ON_ORANGE else Pal.MUTED)
            }
            paint()
            if (editable) {
                chip.setOnClickListener {
                    buzz()
                    if (dow in days) days.remove(dow) else days.add(dow)
                    onChange()
                    paint()
                }
            }
            val p = lp(0, -2, 0, 1f)
            p.rightMargin = dp(3)
            row.addView(chip, p)
        }
        return row
    }

    private fun routinesView(): View = page("Rutinas", false) {
        addView(
            mascot(
                84, "curl", listOf("squat", "lift", "look"),
                if (Store.routines.isEmpty()) "Crea tu primera rutina." else Buddy.pick(Msgs.routines)
            ).also { it.tapLines = Msgs.routines },
            lp(-1, dp(84), 4)
        )
        if (Store.routines.isEmpty()) {
            addView(tv("Aún no tienes rutinas.", 15f, Pal.MUTED), lp(top = 16))
        }
        for (r in Store.routines) {
            val c = card()
            c.addView(tv(r.name, 18f, Pal.TEXT, true))
            c.addView(tv(r.exercises.size.toString() + " ejercicios", 13f, Pal.MUTED), lp(top = 2))
            c.addView(dayStrip(r.days, false), lp(top = 10))
            c.addView(btn("Entrenar", true, 14f) { startRoutine(r) }, lp(top = 10))
            c.setOnClickListener { go { editorView(r) } }
            addView(c, lp(top = 12))
        }
        addView(btn("+ Nueva rutina") {
            val r = Routine(Store.newId(), "Nueva rutina", mutableSetOf(), mutableListOf())
            Store.routines.add(r)
            Store.save()
            Buddy.pending("dance", "¡Nueva rutina! Ponle nombre y días.")
            go { editorView(r) }
        }, lp(top = 16))
    }

    private fun editorView(r: Routine): View = page("Rutina", true) {
        addView(
            mascot(84, "idle", listOf("look", "flex", "curl"), Buddy.pick(Msgs.editor)).also { it.tapLines = Msgs.editor },
            lp(-1, dp(84), 4)
        )
        val name = field("Nombre de la rutina", r.name, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        name.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                r.name = s?.toString() ?: ""
                Store.save()
            }
        })
        addView(name, lp(top = 8))

        addView(tv("Días de entrenamiento", 13f, Pal.MUTED), lp(top = 14))
        addView(dayStrip(r.days, true) { Store.save() }, lp(top = 6))

        addView(tv("Ejercicios", 13f, Pal.MUTED), lp(top = 18))
        for ((i, e) in r.exercises.withIndex()) {
            val c = card()
            val top = LinearLayout(act)
            top.gravity = Gravity.CENTER_VERTICAL
            val info = LinearLayout(act)
            info.orientation = LinearLayout.VERTICAL
            info.addView(tv(e.name, 17f, Pal.TEXT, true))
            val sub = "${e.sets} x ${e.reps} · ${fmtTime(e.rest * 1000L)}" +
                (if (e.muscles.isNotEmpty()) " · " + e.muscles.joinToString(", ") else "")
            info.addView(tv(sub, 13f, Pal.MUTED), lp(top = 2))
            top.addView(info, lp(0, -2, 0, 1f))
            if (i > 0) {
                val up = tv("▲", 18f, Pal.ORANGE, true)
                up.setPadding(dp(14), dp(8), dp(4), dp(8))
                up.setOnClickListener {
                    buzz()
                    r.exercises.removeAt(i)
                    r.exercises.add(i - 1, e)
                    Store.save()
                    render()
                }
                top.addView(up)
            }
            c.addView(top)
            c.setOnClickListener { exerciseDialog(r, e) }
            addView(c, lp(top = 8))
        }
        addView(btn("+ Ejercicio", false) { exerciseDialog(r, null) }, lp(top = 12))
        addView(btn("Borrar rutina", false, 14f) {
            AlertDialog.Builder(this@MainActivity)
                .setTitle("¿Borrar \"${r.name}\"?")
                .setMessage("El historial ya guardado no se borra.")
                .setPositiveButton("Borrar") { _, _ ->
                    Store.routines.remove(r)
                    Store.save()
                    goBack()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }, lp(top = 24))
    }

    private class Draft(
        var name: String, var note: String, var sets: String, var reps: String,
        var rest: String, var weight: String, val sel: HashSet<String>
    )

    private var draft: Draft? = null

    private fun exerciseDialog(r: Routine, e: Exercise?) {
        draft = Draft(
            e?.name ?: "", e?.note ?: "", (e?.sets ?: 3).toString(), (e?.reps ?: 10).toString(),
            (e?.rest ?: 120).toString(), fmtKg(e?.weight ?: 0.0), HashSet(e?.muscles ?: emptyList<String>())
        )
        go { exerciseEditView(r, e) }
    }

    private fun watch(f: EditText, set: (String) -> Unit) {
        f.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                set(s?.toString() ?: "")
            }
        })
    }

    private fun exerciseEditView(r: Routine, e: Exercise?): View =
        page(if (e == null) "Nuevo ejercicio" else "Editar ejercicio", true) {
            val d = draft ?: Draft("", "", "3", "10", "120", "0", HashSet())
            draft = d
            val cap = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            val fName = field("Nombre (ej. Prensa de pierna)", d.name, cap)
            val fNote = field("Nota (opcional)", d.note, cap)
            val fSets = field("Series", d.sets, InputType.TYPE_CLASS_NUMBER)
            val fReps = field("Repeticiones", d.reps, InputType.TYPE_CLASS_NUMBER)
            val fRest = field("Descanso (segundos)", d.rest, InputType.TYPE_CLASS_NUMBER)
            val fW = field(
                "Peso inicial (kg)", d.weight,
                InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            )
            watch(fName) { d.name = it }
            watch(fNote) { d.note = it }
            watch(fSets) { d.sets = it }
            watch(fReps) { d.reps = it }
            watch(fRest) { d.rest = it }
            watch(fW) { d.weight = it }
            addView(fName, lp(top = 8))
            addView(fNote, lp())

            addView(tv("Músculos que trabaja", 13f, Pal.MUTED), lp(top = 14))
            addView(tv("Toca el cuerpo o los botones.", 12f, Pal.MUTED), lp(top = 2))
            val bodyCard = card()
            val side = resources.displayMetrics.widthPixels - dp(64)
            val body = BodyView(act)
            body.selected = d.sel
            body.labels = true
            bodyCard.addView(body, LinearLayout.LayoutParams(-1, (side * 232f / 220f).toInt()))
            val lbl = tv("", 14f, Pal.ORANGE, true)
            lbl.gravity = Gravity.CENTER
            bodyCard.addView(lbl, lp(top = 6))
            addView(bodyCard, lp(top = 8))

            val chips = ArrayList<Pair<String, TextView>>()
            fun refresh() {
                body.selected = HashSet(d.sel)
                body.invalidate()
                val names = MUSCLES.filter { it in d.sel }
                lbl.text = if (names.isEmpty()) "Ninguno seleccionado" else names.joinToString(" · ")
                for ((m, chip) in chips) {
                    val on = m in d.sel
                    chip.background = round(if (on) Pal.ORANGE else Pal.EMPTY, 10)
                    chip.setTextColor(if (on) Pal.ON_ORANGE else Pal.TEXT)
                }
            }
            fun toggle(m: String) {
                buzz()
                if (m in d.sel) d.sel.remove(m) else d.sel.add(m)
                refresh()
            }
            body.onTap = { m -> toggle(m) }
            var rowL: LinearLayout? = null
            for ((i, m) in MUSCLES.withIndex()) {
                if (i % 3 == 0) {
                    rowL = LinearLayout(act)
                    addView(rowL, lp(top = 6))
                }
                val chip = tv(m, 12f, Pal.TEXT, true)
                chip.gravity = Gravity.CENTER
                chip.setPadding(dp(2), dp(11), dp(2), dp(11))
                chip.setOnClickListener { toggle(m) }
                chips.add(Pair(m, chip))
                val p = lp(0, -2, 0, 1f)
                p.rightMargin = dp(4)
                rowL!!.addView(chip, p)
            }
            refresh()

            addView(tv("Series", 12f, Pal.MUTED), lp(top = 16))
            addView(fSets, lp())
            addView(tv("Repeticiones", 12f, Pal.MUTED), lp(top = 8))
            addView(fReps, lp())
            addView(tv("Descanso entre series (segundos)", 12f, Pal.MUTED), lp(top = 8))
            addView(fRest, lp())
            addView(tv("Peso inicial (kg)", 12f, Pal.MUTED), lp(top = 8))
            addView(fW, lp())

            addView(btn("Guardar") {
                val nm = d.name.trim().ifBlank { "Ejercicio" }
                val sets = (d.sets.toIntOrNull() ?: 3).coerceIn(1, 20)
                val reps = (d.reps.toIntOrNull() ?: 10).coerceIn(1, 100)
                val rest = (d.rest.toIntOrNull() ?: 120).coerceIn(10, 1800)
                val w = d.weight.replace(',', '.').toDoubleOrNull() ?: 0.0
                val muscles = MUSCLES.filter { it in d.sel }.toMutableList()
                if (e == null) {
                    r.exercises.add(Exercise(Store.newId(), nm, muscles, d.note.trim(), sets, reps, rest, w))
                } else {
                    e.name = nm
                    e.muscles = muscles
                    e.note = d.note.trim()
                    e.sets = sets
                    e.reps = reps
                    e.rest = rest
                    e.weight = w
                }
                Store.save()
                draft = null
                Buddy.pending(if (e == null) "jump" else "flex", if (e == null) "¡Ejercicio agregado!" else "¡Ejercicio actualizado!")
                goBack()
            }, lp(top = 20))
            addView(btn("Cancelar", false, 15f) {
                draft = null
                goBack()
            }, lp(top = 10))
            if (e != null) {
                addView(btn("Borrar ejercicio", false, 14f) {
                    r.exercises.remove(e)
                    Store.save()
                    draft = null
                    goBack()
                }, lp(top = 10))
            }
        }

    // ---------- detalle de un día ----------

    private fun dayView(date: String): View = page(fmtDate(date), true) {
        val log = Store.logs.firstOrNull { it.date == date }
        if (log == null) {
            addView(tv("Sin sesión este día.", 15f, Pal.MUTED), lp(top = 14))
            if (Store.routines.none { it.exercises.isNotEmpty() }) {
                addView(tv("Crea una rutina con ejercicios para poder registrarla.", 14f, Pal.MUTED), lp(top = 6))
            }
            for (r in Store.routines) {
                if (r.exercises.isEmpty()) continue
                addView(btn("Registrar: ${r.name}", false, 15f) {
                    Store.createLog(date, r)
                    render()
                }, lp(top = 10))
            }
        } else {
            addView(tv(log.name, 20f, Pal.TEXT, true), lp(top = 10))
            addView(tv("${log.done()} de ${log.exs.size} ejercicios hechos", 14f, Pal.MUTED), lp(top = 2))
            for ((i, el) in log.exs.withIndex()) {
                val c = card()
                val r = LinearLayout(act)
                r.gravity = Gravity.CENTER_VERTICAL
                val mark = tv(if (el.finished) "●" else "○", 22f, if (el.finished) Pal.ORANGE else Pal.MUTED, true)
                mark.setPadding(0, 0, dp(14), 0)
                r.addView(mark)
                val info = LinearLayout(act)
                info.orientation = LinearLayout.VERTICAL
                info.addView(tv(el.name, 17f, Pal.TEXT, true))
                val sets = if (el.sets.isEmpty()) "Sin series"
                else el.sets.joinToString("   ") { fmtKg(it.weight) + " x " + it.reps }
                info.addView(tv(sets, 13f, Pal.MUTED), lp(top = 2))
                r.addView(info)
                c.addView(r)
                c.setOnClickListener { go { logExView(log, i) } }
                addView(c, lp(top = 10))
            }
            addView(btn("Borrar sesión", false, 14f) {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("¿Borrar la sesión del ${fmtDate(date)}?")
                    .setMessage("Se pierde el registro de ese día.")
                    .setPositiveButton("Borrar") { _, _ ->
                        Store.logs.remove(log)
                        Store.save()
                        goBack()
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }, lp(top = 22))
        }
    }

    private fun logExView(log: DayLog, i: Int): View = page(log.exs[i].name, true) {
        val el = log.exs[i]
        addView(tv(fmtDate(log.date) + " · " + log.name, 13f, Pal.MUTED), lp(top = 4))
        addView(btn(if (el.finished) "Marcar como pendiente" else "Marcar como terminado", false, 15f) {
            el.finished = !el.finished
            Store.save()
            render()
        }, lp(top = 12))
        for ((k, s) in el.sets.withIndex()) {
            val c = card()
            val r = LinearLayout(act)
            r.gravity = Gravity.CENTER_VERTICAL
            r.addView(tv("Serie ${k + 1}:  ${fmtKg(s.weight)} kg x ${s.reps}", 16f, Pal.TEXT, true), lp(0, -2, 0, 1f))
            val del = tv("✕", 20f, Pal.MUTED, true)
            del.setPadding(dp(16), dp(6), dp(4), dp(6))
            del.setOnClickListener {
                buzz()
                el.sets.removeAt(k)
                Store.save()
                render()
            }
            r.addView(del)
            c.addView(r)
            c.setOnClickListener { setDialog(el, k) }
            addView(c, lp(top = 8))
        }
        if (el.sets.isEmpty()) addView(tv("Sin series registradas.", 14f, Pal.MUTED), lp(top = 14))
        addView(btn("+ Serie", false) { setDialog(el, -1) }, lp(top = 14))
    }

    private fun setDialog(el: ExLog, k: Int) {
        val cur = if (k >= 0) el.sets[k] else el.sets.lastOrNull()
        val fW = field(
            "Peso (kg)", fmtKg(cur?.weight ?: el.w0),
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        )
        val fR = field("Repeticiones", (cur?.reps ?: el.reps).toString(), InputType.TYPE_CLASS_NUMBER)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), 0)
        box.addView(tv("Peso (kg)", 12f, Pal.MUTED))
        box.addView(fW, lp())
        box.addView(tv("Repeticiones", 12f, Pal.MUTED), lp(top = 8))
        box.addView(fR, lp())
        AlertDialog.Builder(this)
            .setTitle(if (k >= 0) "Editar serie ${k + 1}" else "Nueva serie")
            .setView(box)
            .setPositiveButton("Guardar") { _, _ ->
                val w = fW.text.toString().replace(',', '.').toDoubleOrNull() ?: 0.0
                val r = fR.text.toString().toIntOrNull() ?: 0
                if (k >= 0) el.sets[k] = SetLog(w, r) else el.sets.add(SetLog(w, r))
                Store.save()
                render()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---------- progreso ----------

    private fun progressTab(): View = page("Progreso", false) {
        val pm = mascot(84, "point", listOf("look", "flex", "wave"), Buddy.pick(Msgs.progress))
        pm.tapLines = Msgs.progress
        addView(pm, lp(-1, dp(84), 4))
        val seg = LinearLayout(act)
        for ((i, nm) in listOf("Semana", "Mes").withIndex()) {
            val b = btn(nm, progMode == i, 15f) {
                progMode = i
                progOff = 0
                render()
            }
            val p = lp(0, -2, 0, 1f)
            p.rightMargin = dp(8)
            seg.addView(b, p)
        }
        addView(seg, lp(top = 12))

        val todayKey = Store.todayKey()
        val vals = ArrayList<Float?>()
        val labs = ArrayList<String>()
        val keys = ArrayList<String>()
        var titleTxt: String
        var year = 0
        var month = 0
        if (progMode == 0) {
            val mon = Store.mondayOf(todayKey)
            mon.add(Calendar.DAY_OF_MONTH, progOff * 7)
            val cc = mon.clone() as Calendar
            for (i in 0..6) {
                keys.add(Store.keyOf(cc))
                cc.add(Calendar.DAY_OF_MONTH, 1)
            }
            weekValues(mon, vals, labs)
            titleTxt = fmtDate(keys[0]) + " – " + fmtDate(keys[6])
        } else {
            val base = Calendar.getInstance()
            base.set(Calendar.DAY_OF_MONTH, 1)
            base.add(Calendar.MONTH, progOff)
            year = base.get(Calendar.YEAR)
            month = base.get(Calendar.MONTH)
            val days = base.getActualMaximum(Calendar.DAY_OF_MONTH)
            for (d in 1..days) {
                val k = Store.key(year, month, d)
                keys.add(k)
                vals.add(Store.dayValue(k))
                labs.add(if (d == 1 || d % 5 == 0) d.toString() else "")
            }
            titleTxt = MonthRenderer.title(year, month)
        }

        val navRow = LinearLayout(act)
        navRow.gravity = Gravity.CENTER_VERTICAL
        val prev = tv("‹", 34f, Pal.ORANGE, true)
        prev.setPadding(dp(16), 0, dp(16), 0)
        prev.setOnClickListener {
            buzz()
            progOff--
            render()
        }
        val next = tv("›", 34f, if (progOff < 0) Pal.ORANGE else Pal.EMPTY, true)
        next.setPadding(dp(16), 0, dp(16), 0)
        next.setOnClickListener {
            if (progOff < 0) {
                buzz()
                progOff++
                render()
            }
        }
        val ttl = tv(titleTxt, 18f, Pal.TEXT, true)
        ttl.gravity = Gravity.CENTER
        navRow.addView(prev)
        navRow.addView(ttl, lp(0, -2, 0, 1f))
        navRow.addView(next)
        addView(navRow, lp(top = 12))

        val c1 = card()
        c1.addView(tv("% de series hechas por día", 12f, Pal.MUTED))
        c1.addView(AreaChartView(act, vals, labs), lp(-1, dp(170), 8))
        addView(c1, lp(top = 8))

        var sessions = 0
        var seriesDone = 0
        for (k in keys) {
            val l = Store.logs.firstOrNull { it.date == k } ?: continue
            if (l.active()) sessions++
            seriesDone += l.exs.sumOf { it.sets.size }
        }
        addView(tv("Sesiones: $sessions · Series hechas: $seriesDone", 14f, Pal.MUTED), lp(top = 10))

        if (progMode == 0) {
            for (k in keys) {
                val cal = Store.parseKey(k)
                val l = Store.logs.firstOrNull { it.date == k }
                val f = Store.fraction(k)
                val c = card()
                val line = LinearLayout(act)
                line.gravity = Gravity.CENTER_VERTICAL
                val dn = dowNames[cal.get(Calendar.DAY_OF_WEEK) - 1] + " " + cal.get(Calendar.DAY_OF_MONTH)
                line.addView(tv(dn, 15f, Pal.TEXT, true), lp(dp(60), -2))
                val what = if (l != null) l.name else if (Store.scheduled(cal.get(Calendar.DAY_OF_WEEK))) "Sin registrar" else "Descanso"
                line.addView(tv(what, 14f, Pal.MUTED), lp(0, -2, 0, 1f))
                line.addView(tv(if (f != null) Math.round(f * 100).toString() + "%" else "–", 15f, Pal.ORANGE, true))
                c.addView(line)
                c.setOnClickListener { go { dayView(k) } }
                addView(c, lp(top = 8))
            }
        } else {
            val cv = CalendarView(act)
            cv.year = year
            cv.month = month
            cv.header = false
            cv.onDay = { y, m, d -> go { dayView(Store.key(y, m, d)) } }
            val side = resources.displayMetrics.widthPixels - dp(32)
            val wrap = card()
            wrap.setPadding(dp(8), dp(8), dp(8), dp(8))
            wrap.addView(cv, LinearLayout.LayoutParams(-1, (side * 0.85f).toInt()))
            addView(wrap, lp(top = 12))
        }

        addView(btn("Peso por ejercicio", false, 15f) { go { progressView() } }, lp(top = 16))
    }

    // ---------- ajustes ----------

    private fun settingsView(): View = page("Ajustes", false) {
        val sm = mascot(84, "sherlock", emptyList(), Buddy.pick(Msgs.settings))
        sm.tapAnims = listOf("sherlock", "look")
        sm.tapLines = Msgs.settings
        addView(sm, lp(-1, dp(84), 4))
        addView(tv("Visita guiada", 13f, Pal.MUTED), lp(top = 14))
        addView(btn("Repetir visita guiada", false, 15f) { startTour() }, lp(top = 8))
        addView(tv("Vuelve a ver qué hace cada sección de la app.", 12f, Pal.MUTED), lp(top = 4))

        addView(tv("Probar nivel de racha", 13f, Pal.MUTED), lp(top = 22))
        addView(tv("Mira los guiños que se desbloquean con cada racha.", 12f, Pal.MUTED), lp(top = 2))
        for (grp in listOf(Streak.TIERS.take(3), Streak.TIERS.drop(3))) {
            val tr = LinearLayout(act)
            for (t in grp) {
                val b = btn("${t.min} días", false, 14f) { showStreakPreview(t) }
                val p = LinearLayout.LayoutParams(0, -2, 1f)
                p.rightMargin = dp(6)
                tr.addView(b, p)
            }
            addView(tr, lp(top = 8))
        }

        addView(btn("Ver transformación de GymBro", false, 15f) { showFinish(null) }, lp(top = 18))
        addView(tv("Muestra la animación que ves al terminar una sesión.", 12f, Pal.MUTED), lp(top = 4))

        addView(tv("La semana empieza en", 13f, Pal.MUTED), lp(top = 22))
        val seg = LinearLayout(act)
        for ((i, nm) in listOf("Lunes", "Domingo").withIndex()) {
            val sel = (i == 1) == Store.weekSunday
            val b = btn(nm, sel, 15f) {
                Store.changeWeekStart(i == 1)
                render()
            }
            val p = lp(0, -2, 0, 1f)
            p.rightMargin = dp(8)
            seg.addView(b, p)
        }
        addView(seg, lp(top = 8))
        addView(tv("Cambia el orden de los días en el calendario, las gráficas y las rutinas.", 12f, Pal.MUTED), lp(top = 4))

        addView(tv("Color de la app", 13f, Pal.MUTED), lp(top = 22))
        var rowL: LinearLayout? = null
        for (i in Store.ACCENTS.indices) {
            if (i % 4 == 0) {
                rowL = LinearLayout(act)
                addView(rowL, lp(top = 10))
            }
            val cell = FrameLayout(act)
            val dot = View(act)
            val g = GradientDrawable()
            g.shape = GradientDrawable.OVAL
            g.setColor(Store.ACCENTS[i])
            if (i == Store.accent) g.setStroke(dp(3), Pal.TEXT)
            dot.background = g
            cell.addView(dot, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER))
            cell.setOnClickListener {
                buzz()
                Store.changeAccent(i)
                render()
            }
            rowL!!.addView(cell, lp(0, dp(52), 0, 1f))
        }
        addView(tv(Store.ACCENT_NAMES[Store.accent], 12f, Pal.MUTED), lp(top = 6))

        addView(tv("Respaldo", 13f, Pal.MUTED), lp(top = 22))
        addView(btn("Exportar", false, 15f) { exportDialog() }, lp(top = 8))
        addView(
            tv("Guarda tus rutinas y todo tu historial en un archivo dentro de Descargas.", 12f, Pal.MUTED),
            lp(top = 4)
        )
        addView(btn("Importar", false, 15f) { importPick() }, lp(top = 14))
        addView(
            tv("Carga un respaldo guardado antes. Reemplaza los datos actuales.", 12f, Pal.MUTED),
            lp(top = 4)
        )
    }

    // ---------- visita guiada ----------

    private class TourStep(val anim: String, val tab: Int, val title: String, val text: String)

    private val tourSteps = listOf(
        TourStep("wave", 0, "Bienvenido a GymBro",
            "Soy tu GymBro. Te acompaño en cada serie. Todo se guarda en tu teléfono y funciona sin internet."),
        TourStep("idle", 0, "Inicio",
            "Muestra tu avance de hoy, el ejercicio actual, la gráfica de la semana y el calendario. Toca un día del calendario para ver, corregir, añadir o borrar una sesión."),
        TourStep("lift", 1, "Actividad",
            "Muestra los músculos de hoy y su estado: pendiente, trabajando o hecho. Aquí inicias o continúas tu rutina con el botón Iniciar."),
        TourStep("curl", 2, "Rutinas",
            "Crea tus rutinas, marca los días en que las haces y agrega ejercicios. Elige los músculos tocando la figura del cuerpo."),
        TourStep("point", 3, "Progreso",
            "Revisa tus semanas y meses, las series hechas y cómo sube el peso de cada ejercicio."),
        TourStep("sherlock", 4, "Ajustes",
            "Cambia el color, el primer día de la semana y repite esta visita. También guarda y carga respaldos con Exportar e Importar."),
        TourStep("cheer", 2, "Listo",
            "Empieza creando tu primera rutina en la sección Rutinas.")
    )

    private fun startTour() {
        val h = host ?: return
        endTour()
        showTourStep(h, 0)
    }

    private fun endTour() {
        val h = host
        val v = tourView
        if (h != null && v != null) h.removeView(v)
        tourView = null
        if (!Store.tourDone) Store.changeTourDone(true)
    }

    private fun showFinish(day: DayLog?) {
        val h = host ?: return
        endTour()
        var sets = 0
        var vol = 0.0
        if (day != null) {
            for (e in day.exs) for (s in e.sets) {
                sets++
                vol += s.weight * s.reps
            }
        }
        val shade = FrameLayout(this)
        shade.setBackgroundColor(0xEE000000.toInt())
        shade.isClickable = true
        val c = card()
        c.setPadding(dp(20), dp(20), dp(20), dp(16))
        val mv = MascotView(this)
        mv.centered = true
        mv.bubbleOn = false
        val ft = Streak.tier(Streak.current())
        val form = ft?.form ?: "golden"
        mv.base = Streak.loopName(form)
        mv.topRow = 0
        mv.seq(Pair(Streak.transformName(form), 1), Pair(Streak.loopName(form), -1))
        c.addView(mv, LinearLayout.LayoutParams(-1, dp(190)))
        val t1 = tv("¡Sesión terminada!", 22f, Pal.TEXT, true)
        t1.gravity = Gravity.CENTER
        c.addView(t1, lp(top = 10))
        val t2 = tv(
            if (day == null) "Así se ve tu GymBro cuando terminas todos los ejercicios del día."
            else day.name + "\n" + day.exs.size + " ejercicios · " + sets + " series · " + fmtKg(vol) + " kg movidos",
            15f, Pal.MUTED
        )
        t2.gravity = Gravity.CENTER
        c.addView(t2, lp(top = 6))
        c.addView(btn("Listo", true, 16f) { endTour() }, lp(top = 16))
        val lpC = FrameLayout.LayoutParams(-1, -2, Gravity.CENTER)
        lpC.leftMargin = dp(16)
        lpC.rightMargin = dp(16)
        shade.addView(c, lpC)
        val flp = FrameLayout.LayoutParams(-1, -1)
        flp.bottomMargin = dp(64)
        h.addView(shade, flp)
        tourView = shade
    }

    private fun showStreakPreview(t: Streak.Tier) {
        val h = host ?: return
        endTour()
        val shade = FrameLayout(this)
        shade.setBackgroundColor(0xEE000000.toInt())
        shade.isClickable = true
        val c = card()
        c.setPadding(dp(20), dp(20), dp(20), dp(16))
        c.addView(tv("Racha de ${t.min} días", 20f, Pal.TEXT, true))
        val form = t.min >= 30
        var si = 0
        val box = FrameLayout(this)
        val lineTv = tv("", 15f, Pal.MUTED)
        lineTv.gravity = Gravity.CENTER
        fun run() {
            box.removeAllViews()
            val mv = MascotView(this)
            val line = Buddy.pick(t.lines)
            mv.base = if (t.min >= 14) t.anim else "idle"
            var sc: String? = null
            if (t.scenes.isNotEmpty() && !(form && si == 0)) {
                sc = t.scenes[(if (form) si - 1 else si) % t.scenes.size]
            }
            si++
            if (form) {
                mv.topRow = 0
                mv.centered = true
                mv.bubbleOn = false
                mv.base = Streak.loopName(t.form)
                if (sc == null) mv.seq(Pair(Streak.transformName(t.form), 1), Pair(Streak.loopName(t.form), -1))
            }
            lineTv.text = if (form) (if (sc == null) line else Streak.lineFor(sc, t)) else ""
            box.addView(mv, FrameLayout.LayoutParams(-1, -1))
            if (sc != null) {
                if (Streak.isIntro(sc)) mv.playIntro(if (sc == "drop" && Buddy.rnd.nextBoolean()) "swing" else sc, line)
                else if (form) mv.react(sc, null)
                else mv.react(sc, Streak.lineFor(sc, t))
            } else if (!form) {
                mv.react(t.anim, line)
            }
        }
        c.addView(box, LinearLayout.LayoutParams(-1, dp(if (form) 190 else 140)).also { it.topMargin = dp(8) })
        c.addView(lineTv, lp(top = 6))
        val row = LinearLayout(this)
        val again = btn("Repetir", false, 15f) { run() }
        val ok = btn("Cerrar", true, 15f) { endTour() }
        val p1 = LinearLayout.LayoutParams(0, -2, 1f)
        p1.rightMargin = dp(8)
        row.addView(again, p1)
        row.addView(ok, LinearLayout.LayoutParams(0, -2, 1f))
        c.addView(row, lp(top = 14))
        val lpC = FrameLayout.LayoutParams(-1, -2, Gravity.CENTER)
        lpC.leftMargin = dp(16)
        lpC.rightMargin = dp(16)
        shade.addView(c, lpC)
        val flp = FrameLayout.LayoutParams(-1, -1)
        flp.bottomMargin = dp(64)
        h.addView(shade, flp)
        tourView = shade
        run()
    }

    private fun showTourStep(h: FrameLayout, i: Int) {
        tourView?.let { h.removeView(it) }
        val st = tourSteps[i]
        if (st.tab != curTab || stack.size > 1) tab(st.tab)

        val shade = FrameLayout(this)
        shade.setBackgroundColor(0xDD000000.toInt())
        shade.isClickable = true

        val c = card()
        c.setPadding(dp(20), dp(20), dp(20), dp(16))
        val mv = MascotView(this)
        mv.centered = true
        mv.bubbleOn = false
        mv.base = st.anim
        mv.pool = if (st.anim == "idle") listOf("look", "walk", "wave") else emptyList()
        c.addView(mv, LinearLayout.LayoutParams(-1, dp(120)))
        c.addView(tv(st.title, 22f, Pal.TEXT, true), lp(top = 10))
        c.addView(tv(st.text, 15f, Pal.TEXT), lp(top = 8))

        val dots = LinearLayout(this)
        dots.gravity = Gravity.CENTER
        for (k in tourSteps.indices) {
            val d = View(this)
            d.background = round(if (k == i) Pal.ORANGE else Pal.EMPTY, 4)
            val p = LinearLayout.LayoutParams(dp(8), dp(8))
            p.leftMargin = dp(3)
            p.rightMargin = dp(3)
            dots.addView(d, p)
        }
        c.addView(dots, lp(top = 16))

        val last = i == tourSteps.size - 1
        val row = LinearLayout(this)
        if (!last) {
            val skip = btn("Omitir", false, 15f) { endTour() }
            val p0 = lp(0, -2, 0, 1f)
            p0.rightMargin = dp(8)
            row.addView(skip, p0)
        }
        row.addView(btn(if (last) "Empezar" else "Siguiente", true, 15f) {
            if (last) endTour() else showTourStep(h, i + 1)
        }, lp(0, -2, 0, 1f))
        c.addView(row, lp(top = 14))

        val lpC = FrameLayout.LayoutParams(-1, -2, Gravity.CENTER)
        lpC.leftMargin = dp(16)
        lpC.rightMargin = dp(16)
        shade.addView(c, lpC)

        val flp = FrameLayout.LayoutParams(-1, -1)
        flp.bottomMargin = dp(64)
        h.addView(shade, flp)
        tourView = shade
    }

    private fun progressView(): View = page("Peso por ejercicio", true) {
        val names = LinkedHashMap<String, String>()
        val best = HashMap<String, Double>()
        val count = HashMap<String, Int>()
        for (l in Store.logs.sortedBy { it.date }) {
            for (e in l.exs) {
                if (e.sets.isEmpty()) continue
                names[e.exId] = e.name
                val mx = e.sets.maxOf { it.weight }
                best[e.exId] = maxOf(best[e.exId] ?: 0.0, mx)
                count[e.exId] = (count[e.exId] ?: 0) + 1
            }
        }
        if (names.isEmpty()) {
            addView(tv("Aún no hay series registradas.", 15f, Pal.MUTED), lp(top = 16))
        }
        for ((id, name) in names) {
            val c = card()
            c.addView(tv(name, 17f, Pal.TEXT, true))
            c.addView(
                tv("${count[id]} sesiones · mejor ${fmtKg(best[id] ?: 0.0)} kg", 13f, Pal.MUTED),
                lp(top = 2)
            )
            c.setOnClickListener { go { chartView(id, name) } }
            addView(c, lp(top = 10))
        }
    }

    private fun chartView(exId: String, name: String): View = page(name, true) {
        val rows = ArrayList<Triple<String, Double, String>>()
        for (l in Store.logs.sortedBy { it.date }) {
            val e = l.exs.firstOrNull { it.exId == exId } ?: continue
            if (e.sets.isEmpty()) continue
            val txt = e.sets.joinToString("   ") { fmtKg(it.weight) + " x " + it.reps }
            rows.add(Triple(l.date, e.sets.maxOf { it.weight }, txt))
        }
        addView(tv("Peso máximo por sesión (kg)", 13f, Pal.MUTED), lp(top = 8))
        val side = resources.displayMetrics.widthPixels - dp(32)
        val chart = LineChartView(act, rows.map { it.second }, rows.map { fmtDate(it.first) })
        addView(chart, lp(-1, (side * 0.7f).toInt(), 8))
        addView(tv("Sesiones", 13f, Pal.MUTED), lp(top = 18))
        for (r in rows.reversed()) {
            val c = card()
            c.addView(tv(fmtDate(r.first), 15f, Pal.TEXT, true))
            c.addView(tv(r.third, 13f, Pal.MUTED), lp(top = 2))
            addView(c, lp(top = 8))
        }
    }

    // ---------- exportar e importar ----------

    private fun exportDialog() {
        AlertDialog.Builder(this)
            .setTitle("Exportar a Descargas")
            .setItems(arrayOf("Historial (CSV)", "Respaldo completo (JSON)")) { _, which ->
                val d = Store.todayKey()
                if (which == 0) {
                    exportFile("gym-historial-$d.csv", "text/csv", Store.csv().toByteArray(Charsets.UTF_8))
                } else {
                    exportFile("gym-respaldo-$d.json", "application/json", Store.backupText().toByteArray(Charsets.UTF_8))
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun exportFile(name: String, mime: String, bytes: ByteArray) {
        val run: () -> Unit = {
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    val cv = ContentValues()
                    cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    cv.put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)!!
                    contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
                } else {
                    val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    dir.mkdirs()
                    val f = File(dir, name)
                    f.writeBytes(bytes)
                    MediaScannerConnection.scanFile(this, arrayOf(f.path), null, null)
                }
                Toast.makeText(this, "Guardado en Descargas: $name", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "No se pudo guardar: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
        val perm = android.Manifest.permission.WRITE_EXTERNAL_STORAGE
        if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
            pendingExport = run
            requestPermissions(arrayOf(perm), 10)
        } else {
            run()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 10) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                pendingExport?.invoke()
            } else {
                Toast.makeText(this, "Sin permiso para guardar en Descargas", Toast.LENGTH_LONG).show()
            }
            pendingExport = null
        }
    }

    private fun importPick() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "*/*"
        startActivityForResult(i, 20)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 20 || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val text: String = try {
            contentResolver.openInputStream(uri)!!.use { String(it.readBytes(), Charsets.UTF_8) }
        } catch (e: Exception) {
            toast("No se pudo leer el archivo")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("¿Importar este respaldo?")
            .setMessage("Reemplaza todas tus rutinas y tu historial actuales.")
            .setPositiveButton("Importar") { _, _ ->
                if (Store.applyJson(text)) {
                    Store.save()
                    render()
                    toast("Respaldo importado")
                } else {
                    toast("El archivo no es un respaldo válido")
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---------- sesión ----------

    private fun sessionView(day: DayLog): View {
        keepScreen()
        return page(day.name, true) {
            addView(tv("${day.done()} de ${day.exs.size} ejercicios hechos", 14f, Pal.MUTED), lp(top = 4))
            for ((i, el) in day.exs.withIndex()) {
                val c = card()
                val r = LinearLayout(act)
                r.gravity = Gravity.CENTER_VERTICAL
                val mark = tv(if (el.finished) "●" else "○", 22f, if (el.finished) Pal.ORANGE else Pal.MUTED, true)
                mark.setPadding(0, 0, dp(14), 0)
                r.addView(mark)
                val info = LinearLayout(act)
                info.orientation = LinearLayout.VERTICAL
                info.addView(tv(el.name, 17f, Pal.TEXT, true))
                val sub = "Series ${el.sets.size}/${el.planned}" +
                    (if (el.muscles.isNotEmpty()) " · " + el.muscles.joinToString(", ") else "")
                info.addView(tv(sub, 13f, Pal.MUTED), lp(top = 2))
                r.addView(info)
                c.addView(r)
                c.setOnClickListener {
                    initCur(day, i)
                    go { exerciseView(day, i) }
                }
                addView(c, lp(top = 10))
            }
            addView(btn("Terminar sesión", false) { goHome() }, lp(top = 18))
        }
    }

    private fun initCur(day: DayLog, i: Int) {
        val el = day.exs[i]
        if (el.openedAt == 0L && !el.finished) {
            el.openedAt = System.currentTimeMillis()
            Store.save()
        }
        val prev = el.sets.lastOrNull()
        val last = Store.lastTime(el.exId, day.date)
        curWeight = prev?.weight ?: last?.first?.weight ?: el.w0
        curReps = prev?.reps ?: el.reps
    }

    private fun nextExercise(day: DayLog, i: Int) {
        if (i + 1 < day.exs.size) {
            initCur(day, i + 1)
            replaceTop { exerciseView(day, i + 1) }
        } else {
            goBack()
        }
        if (day.exs.isNotEmpty() && day.done() >= day.exs.size) {
            val key = day.date + ":" + day.exs.sumOf { it.sets.size }
            if (Buddy.celebrated != key) {
                Buddy.celebrated = key
                host?.post { showFinish(day) }
            }
        }
    }

    private fun block(
        parent: LinearLayout, label: String, unit: String,
        text: () -> String, tap: (() -> Unit) -> Unit,
        steps: List<Pair<String, () -> Unit>>
    ) {
        parent.addView(tv(label, 13f, Pal.MUTED), lp(top = 16))
        val row = LinearLayout(this)
        row.gravity = Gravity.CENTER_VERTICAL
        val big = tv(text(), 54f, Pal.ORANGE, true)
        big.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        val refresh = { big.text = text() }
        big.setOnClickListener { tap(refresh) }
        row.addView(big)
        val u = tv(" $unit", 20f, Pal.MUTED, true)
        row.addView(u)
        parent.addView(row)
        val srow = LinearLayout(this)
        for ((lbl, act) in steps) {
            val b = btn(lbl, false, 15f) {
                act()
                refresh()
            }
            val p = lp(0, -2, 0, 1f)
            p.rightMargin = dp(6)
            srow.addView(b, p)
        }
        parent.addView(srow, lp(top = 6))
    }

    private fun exerciseView(day: DayLog, i: Int): View {
        keepScreen()
        val el = day.exs[i]
        val col = vertical()
        val head = LinearLayout(this)
        head.gravity = Gravity.CENTER_VERTICAL
        val back = tv("‹", 32f, Pal.ORANGE, true)
        back.setPadding(0, 0, dp(14), 0)
        back.setOnClickListener { goBack() }
        head.addView(back)
        val m = if (el.muscles.isEmpty()) "Ejercicio" else el.muscles.joinToString(", ")
        head.addView(tv("$m  ${i + 1}/${day.exs.size}", 14f, Pal.MUTED), lp(0, -2, 0, 1f))
        head.addView(
            mascot(52, if (el.finished) "dance" else "curl", listOf("lift", "look"), null, false),
            LinearLayout.LayoutParams(dp(60), dp(52))
        )
        col.addView(head)
        col.addView(tv(el.name, 24f, Pal.TEXT, true), lp(top = 8))
        if (el.note.isNotBlank()) col.addView(tv(el.note, 14f, Pal.MUTED), lp(top = 2))

        val setLabel = if (el.finished) "Ejercicio terminado" else "Serie ${el.sets.size + 1} de ${el.planned}"
        col.addView(tv(setLabel, 16f, Pal.TEXT, true), lp(top = 14))
        val sq = LinearLayout(this)
        for (s in 0 until el.planned) {
            val v = View(this)
            v.background = round(if (s < el.sets.size) Pal.ORANGE else Pal.EMPTY, 3)
            val p = LinearLayout.LayoutParams(dp(24), dp(10))
            p.rightMargin = dp(6)
            sq.addView(v, p)
        }
        col.addView(sq, lp(top = 8))

        if (el.finished) {
            for ((k, s) in el.sets.withIndex()) {
                col.addView(tv("Serie ${k + 1}:  ${fmtKg(s.weight)} kg x ${s.reps}", 17f, Pal.TEXT), lp(top = 10))
            }
            val next = if (i + 1 < day.exs.size) "Siguiente ejercicio" else "Volver"
            col.addView(btn(next) { nextExercise(day, i) }, lp(top = 22))
            col.addView(btn("Reabrir ejercicio", false, 14f) {
                el.finished = false
                Store.save()
                render()
            }, lp(top = 10))
        } else {
            block(
                col, "PESO", "kg",
                { fmtKg(curWeight) },
                { refresh ->
                    numberDialog("Peso (kg)", fmtKg(curWeight), true) { v ->
                        curWeight = v
                        refresh()
                    }
                },
                listOf<Pair<String, () -> Unit>>(
                    Pair("−5") { curWeight = maxOf(0.0, curWeight - 5.0) },
                    Pair("−2,5") { curWeight = maxOf(0.0, curWeight - 2.5) },
                    Pair("+2,5") { curWeight += 2.5 },
                    Pair("+5") { curWeight += 5.0 }
                )
            )
            block(
                col, "REPETICIONES", "",
                { curReps.toString() },
                { refresh ->
                    numberDialog("Repeticiones", curReps.toString(), false) { v ->
                        curReps = v.toInt()
                        refresh()
                    }
                },
                listOf<Pair<String, () -> Unit>>(
                    Pair("−1") { curReps = maxOf(0, curReps - 1) },
                    Pair("+1") { curReps += 1 }
                )
            )
            val last = Store.lastTime(el.exId, day.date)
            val lt = if (last != null) {
                "Última vez  ${fmtKg(last.first.weight)} x ${last.first.reps}  ·  ${fmtDate(last.second)}"
            } else "Primera vez"
            col.addView(tv(lt, 14f, Pal.MUTED), lp(top = 14))

            val done = btn("HECHO", true, 22f) {
                el.sets.add(SetLog(curWeight, curReps))
                if (el.sets.size >= el.planned) {
                    el.finished = true
                    Store.save()
                    nextExercise(day, i)
                } else {
                    Store.save()
                    restEnd = System.currentTimeMillis() + el.rest * 1000L
                    restTotal = el.rest * 1000L
                    Buddy.pending("jump", "¡Serie lista!")
                    go { restView(day, i) }
                }
            }
            done.setPadding(dp(14), dp(20), dp(14), dp(20))
            col.addView(done, lp(top = 18))

            val row = LinearLayout(this)
            val p1 = lp(0, -2, 0, 1f)
            p1.rightMargin = dp(8)
            row.addView(btn("Terminar ejercicio", false, 13f) {
                el.finished = true
                Store.save()
                nextExercise(day, i)
            }, p1)
            row.addView(btn("Saltar", false, 13f) { nextExercise(day, i) }, lp(0, -2, 0, 1f))
            col.addView(row, lp(top = 10))
        }
        val sv = ScrollView(this)
        sv.isFillViewport = true
        sv.addView(col)
        return sv
    }

    // ---------- descanso ----------

    private fun alarmPi(): PendingIntent = PendingIntent.getBroadcast(
        this, 1, Intent(this, RestReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun setRestAlarm() {
        try {
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, restEnd, alarmPi())
        } catch (e: Exception) {
        }
    }

    private fun stopTicks() {
        restTick?.let { uiHandler.removeCallbacks(it) }
        restTick = null
        homeTick?.let { uiHandler.removeCallbacks(it) }
        homeTick = null
        try {
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.cancel(alarmPi())
        } catch (e: Exception) {
        }
    }

    private fun finishRest() {
        if (!RestReceiver.fired) RestReceiver.alert(this)
        RestReceiver.fired = false
        goBack()
    }

    private fun adjustRest(sec: Int) {
        restMascot?.react(if (sec > 0) "stretch" else "wave")
        restEnd += sec * 1000L
        if (sec > 0) restTotal += sec * 1000L
        setRestAlarm()
    }

    private fun restView(day: DayLog, i: Int): View {
        keepScreen()
        val el = day.exs[i]
        RestReceiver.fired = false
        val col = vertical()
        col.gravity = Gravity.CENTER_HORIZONTAL
        col.addView(tv("DESCANSO", 14f, Pal.MUTED, true), lp(top = 24))
        val time = tv(fmtTime(maxOf(0L, restEnd - System.currentTimeMillis())), 84f, Pal.ORANGE, true)
        time.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        time.gravity = Gravity.CENTER
        col.addView(time, lp(top = 12))
        col.addView(bar(0f).also { it.tag = "restbar" }, lp(-1, dp(10), 10))
        val rb = col.findViewWithTag<ProgressBar>("restbar")
        val rm = mascot(130, "rest", listOf("look"), null, false)
        rm.centered = true
        restMascot = rm
        col.addView(rm, lp(-1, dp(130), 12))
        col.addView(tv(el.name, 18f, Pal.TEXT, true), lp(top = 22))
        val n = el.sets.size
        col.addView(tv("Serie $n de ${el.planned} hecha  ·  sigue la ${n + 1}", 14f, Pal.MUTED), lp(top = 4))

        val row = LinearLayout(this)
        val steps = listOf(Pair("−15 s", -15), Pair("+15 s", 15), Pair("+1 min", 60))
        for ((lbl, s) in steps) {
            val p = lp(0, -2, 0, 1f)
            p.rightMargin = dp(6)
            row.addView(btn(lbl, false, 15f) { adjustRest(s) }, p)
        }
        col.addView(row, lp(top = 28))
        col.addView(btn("Saltar descanso", true, 18f) {
            restEnd = 0L
            goBack()
        }, lp(top = 14))

        setRestAlarm()
        val tick = object : Runnable {
            override fun run() {
                val left = restEnd - System.currentTimeMillis()
                if (left <= 0L) {
                    finishRest()
                    return
                }
                time.text = fmtTime(left)
                rb?.progress = (1000L * left / maxOf(restTotal, left)).toInt()
                uiHandler.postDelayed(this, 200)
            }
        }
        restTick = tick
        uiHandler.post(tick)
        val sv = ScrollView(this)
        sv.isFillViewport = true
        sv.addView(col)
        return sv
    }
}
