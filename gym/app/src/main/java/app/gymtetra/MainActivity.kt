package app.gymtetra

import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.Context
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar

class MainActivity : Activity() {

    private val act: Activity get() = this
    private lateinit var content: FrameLayout
    private val stack = ArrayList<() -> View>()
    private val handler = Handler(Looper.getMainLooper())

    private var curWeight = 0.0
    private var curReps = 10

    private var restEnd = 0L
    private var restTotal = 0L
    private var restTick: Runnable? = null

    private val dayLetters = arrayOf("L", "M", "X", "J", "V", "S", "D")
    private val monthsShort = arrayOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")

    // ---------- ciclo de vida y navegación ----------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        window.statusBarColor = Pal.BG
        window.navigationBarColor = Pal.BG
        content = FrameLayout(act)
        content.setBackgroundColor(Pal.BG)
        setContentView(content)
        go { homeView() }
    }

    override fun onResume() {
        super.onResume()
        if (stack.isNotEmpty()) render()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        goBack()
    }

    private fun render() {
        stopRest()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        content.removeAllViews()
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
        stack.clear()
        go { homeView() }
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
        val v = TextView(act)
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
        val c = LinearLayout(act)
        c.orientation = LinearLayout.VERTICAL
        c.background = round(Pal.CARD, 16)
        c.setPadding(dp(16), dp(14), dp(16), dp(14))
        return c
    }

    private fun vertical(): LinearLayout {
        val c = LinearLayout(act)
        c.orientation = LinearLayout.VERTICAL
        c.setPadding(dp(16), dp(12), dp(16), dp(24))
        return c
    }

    private fun page(title: String, showBack: Boolean, build: LinearLayout.() -> Unit): View {
        val col = vertical()
        val head = LinearLayout(act)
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
        val sv = ScrollView(act)
        sv.isFillViewport = true
        sv.addView(col)
        return sv
    }

    private fun field(hint: String, value: String, type: Int): EditText {
        val e = EditText(act)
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

    private fun numberDialog(title: String, initial: String, decimal: Boolean, onOk: (Double) -> Unit) {
        val type = if (decimal) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        else InputType.TYPE_CLASS_NUMBER
        val e = field("", initial, type)
        e.selectAll()
        val box = LinearLayout(act)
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

    private fun homeView(): View = page("Gym", false) {
        val cal = CalendarView(this@MainActivity)
        val side = resources.displayMetrics.widthPixels - dp(32)
        val wrap = card()
        wrap.setPadding(dp(8), dp(8), dp(8), dp(8))
        cal.onDay = { y, m, d -> go { dayView(Store.key(y, m, d)) } }
        wrap.addView(cal, LinearLayout.LayoutParams(-1, (side * 0.95f).toInt()))
        addView(wrap, lp(top = 12))

        val todayLog = Store.todayLog()
        val dow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        val planned = Store.routineForDow(dow)
        val c = card()
        c.addView(tv("Hoy", 13f, Pal.MUTED))
        if (todayLog != null) {
            c.addView(tv(todayLog.name, 20f, Pal.TEXT, true), lp(top = 2))
            c.addView(tv("${todayLog.done()} de ${todayLog.exs.size} ejercicios hechos", 14f, Pal.MUTED), lp(top = 2))
            c.addView(btn("Continuar sesión") { go { sessionView(todayLog) } }, lp(top = 12))
        } else if (planned != null && planned.exercises.isNotEmpty()) {
            c.addView(tv(planned.name, 20f, Pal.TEXT, true), lp(top = 2))
            c.addView(tv("${planned.exercises.size} ejercicios", 14f, Pal.MUTED), lp(top = 2))
            c.addView(btn("Empezar") { startRoutine(planned) }, lp(top = 12))
        } else {
            c.addView(tv("Sin rutina programada hoy", 16f, Pal.TEXT, true), lp(top = 2))
            c.addView(tv("Crea una rutina o elige otra para entrenar.", 14f, Pal.MUTED), lp(top = 2))
        }
        addView(c, lp(top = 12))
        addView(btn("Rutinas", false) { go { routinesView() } }, lp(top = 12))
        val row = LinearLayout(act)
        val p1 = lp(0, -2, 0, 1f)
        p1.rightMargin = dp(8)
        row.addView(btn("Progreso", false) { go { progressView() } }, p1)
        row.addView(btn("Exportar", false) { exportDialog() }, lp(0, -2, 0, 1f))
        addView(row, lp(top = 10))
    }

    private fun startRoutine(r: Routine) {
        if (r.exercises.isEmpty()) {
            Toast.makeText(this, "La rutina no tiene ejercicios", Toast.LENGTH_SHORT).show()
            return
        }
        val d = Store.startSession(r)
        if (d == null) {
            Toast.makeText(this, "Hoy ya empezaste otra rutina", Toast.LENGTH_SHORT).show()
            return
        }
        go { sessionView(d) }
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
        val box = LinearLayout(act)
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

    private fun progressView(): View = page("Progreso", true) {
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

    // ---------- exportar ----------

    private var pendingExport: (() -> Unit)? = null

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

    // ---------- rutinas ----------

    private fun routinesView(): View = page("Rutinas", true) {
        if (Store.routines.isEmpty()) {
            addView(tv("Aún no tienes rutinas.", 15f, Pal.MUTED), lp(top = 16))
        }
        for (r in Store.routines) {
            val c = card()
            c.addView(tv(r.name, 18f, Pal.TEXT, true))
            val days = (0..6).filter { val d = if (it == 6) Calendar.SUNDAY else it + 2; d in r.days }
                .joinToString(" ") { dayLetters[it] }
            val sub = (if (days.isEmpty()) "Sin días" else days) + " · " + r.exercises.size + " ejercicios"
            c.addView(tv(sub, 13f, Pal.MUTED), lp(top = 2))
            c.addView(btn("Entrenar", true, 14f) { startRoutine(r) }, lp(top = 10))
            c.setOnClickListener { go { editorView(r) } }
            addView(c, lp(top = 12))
        }
        addView(btn("+ Nueva rutina") {
            val r = Routine(Store.newId(), "Nueva rutina", mutableSetOf(), mutableListOf())
            Store.routines.add(r)
            Store.save()
            go { editorView(r) }
        }, lp(top = 16))
    }

    private fun editorView(r: Routine): View = page("Rutina", true) {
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
        val row = LinearLayout(act)
        for (i in 0..6) {
            val dow = if (i == 6) Calendar.SUNDAY else i + 2
            val chip = tv(dayLetters[i], 15f, Pal.TEXT, true)
            chip.gravity = Gravity.CENTER
            chip.setPadding(0, dp(12), 0, dp(12))
            fun paint() {
                val on = dow in r.days
                chip.background = round(if (on) Pal.ORANGE else Pal.EMPTY, 10)
                chip.setTextColor(if (on) Pal.ON_ORANGE else Pal.TEXT)
            }
            paint()
            chip.setOnClickListener {
                buzz()
                if (dow in r.days) r.days.remove(dow) else r.days.add(dow)
                Store.save()
                paint()
            }
            val p = lp(0, -2, 0, 1f)
            p.rightMargin = dp(4)
            row.addView(chip, p)
        }
        addView(row, lp(top = 6))

        addView(tv("Ejercicios", 13f, Pal.MUTED), lp(top = 18))
        for ((i, e) in r.exercises.withIndex()) {
            val c = card()
            val top = LinearLayout(act)
            top.gravity = Gravity.CENTER_VERTICAL
            val info = LinearLayout(act)
            info.orientation = LinearLayout.VERTICAL
            info.addView(tv(e.name, 17f, Pal.TEXT, true))
            val sub = "${e.sets} x ${e.reps} · ${fmtTime(e.rest * 1000L)}" +
                (if (e.muscle.isNotBlank()) " · " + e.muscle else "")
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

    private fun exerciseDialog(r: Routine, e: Exercise?) {
        val box = LinearLayout(act)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), 0)
        val cap = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        val fName = field("Nombre (ej. Prensa de pierna)", e?.name ?: "", cap)
        val fMuscle = field("Grupo muscular (ej. Pierna)", e?.muscle ?: "", cap)
        val fNote = field("Nota (opcional)", e?.note ?: "", cap)
        val fSets = field("Series", (e?.sets ?: 3).toString(), InputType.TYPE_CLASS_NUMBER)
        val fReps = field("Repeticiones", (e?.reps ?: 10).toString(), InputType.TYPE_CLASS_NUMBER)
        val fRest = field("Descanso (segundos)", (e?.rest ?: 120).toString(), InputType.TYPE_CLASS_NUMBER)
        val fW = field(
            "Peso inicial (kg)", fmtKg(e?.weight ?: 0.0),
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        )
        for (f in listOf(fName, fMuscle, fNote)) box.addView(f, lp())
        box.addView(tv("Series", 12f, Pal.MUTED), lp(top = 8))
        box.addView(fSets, lp())
        box.addView(tv("Repeticiones", 12f, Pal.MUTED), lp(top = 8))
        box.addView(fReps, lp())
        box.addView(tv("Descanso entre series (segundos)", 12f, Pal.MUTED), lp(top = 8))
        box.addView(fRest, lp())
        box.addView(tv("Peso inicial (kg)", 12f, Pal.MUTED), lp(top = 8))
        box.addView(fW, lp())
        val sv = ScrollView(act)
        sv.addView(box)

        val b = AlertDialog.Builder(this)
            .setTitle(if (e == null) "Nuevo ejercicio" else "Editar ejercicio")
            .setView(sv)
            .setPositiveButton("Guardar") { _, _ ->
                val nm = fName.text.toString().trim().ifBlank { "Ejercicio" }
                val sets = (fSets.text.toString().toIntOrNull() ?: 3).coerceIn(1, 20)
                val reps = (fReps.text.toString().toIntOrNull() ?: 10).coerceIn(1, 100)
                val rest = (fRest.text.toString().toIntOrNull() ?: 120).coerceIn(10, 1800)
                val w = fW.text.toString().replace(',', '.').toDoubleOrNull() ?: 0.0
                if (e == null) {
                    r.exercises.add(
                        Exercise(
                            Store.newId(), nm, fMuscle.text.toString().trim(),
                            fNote.text.toString().trim(), sets, reps, rest, w
                        )
                    )
                } else {
                    e.name = nm
                    e.muscle = fMuscle.text.toString().trim()
                    e.note = fNote.text.toString().trim()
                    e.sets = sets
                    e.reps = reps
                    e.rest = rest
                    e.weight = w
                }
                Store.save()
                render()
            }
            .setNegativeButton("Cancelar", null)
        if (e != null) {
            b.setNeutralButton("Borrar") { _, _ ->
                r.exercises.remove(e)
                Store.save()
                render()
            }
        }
        b.show()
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
                    (if (el.muscle.isNotBlank()) " · " + el.muscle else "")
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
    }

    private fun block(
        parent: LinearLayout, label: String, unit: String,
        text: () -> String, tap: (() -> Unit) -> Unit,
        steps: List<Pair<String, () -> Unit>>
    ) {
        parent.addView(tv(label, 13f, Pal.MUTED), lp(top = 16))
        val row = LinearLayout(act)
        row.gravity = Gravity.CENTER_VERTICAL
        val big = tv(text(), 54f, Pal.ORANGE, true)
        big.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        val refresh = { big.text = text() }
        big.setOnClickListener { tap(refresh) }
        row.addView(big)
        val u = tv(" $unit", 20f, Pal.MUTED, true)
        row.addView(u)
        parent.addView(row)
        val srow = LinearLayout(act)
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
        val head = LinearLayout(act)
        head.gravity = Gravity.CENTER_VERTICAL
        val back = tv("‹", 32f, Pal.ORANGE, true)
        back.setPadding(0, 0, dp(14), 0)
        back.setOnClickListener { goBack() }
        head.addView(back)
        val m = if (el.muscle.isBlank()) "Ejercicio" else el.muscle
        head.addView(tv("$m  ${i + 1}/${day.exs.size}", 14f, Pal.MUTED))
        col.addView(head)
        col.addView(tv(el.name, 24f, Pal.TEXT, true), lp(top = 8))
        if (el.note.isNotBlank()) col.addView(tv(el.note, 14f, Pal.MUTED), lp(top = 2))

        val setLabel = if (el.finished) "Ejercicio terminado" else "Serie ${el.sets.size + 1} de ${el.planned}"
        col.addView(tv(setLabel, 16f, Pal.TEXT, true), lp(top = 14))
        val sq = LinearLayout(act)
        for (s in 0 until el.planned) {
            val v = View(act)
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
            val next = if (i + 1 < day.exs.size) "Siguiente ejercicio" else "Volver a la lista"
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
                    go { restView(day, i) }
                }
            }
            done.setPadding(dp(14), dp(20), dp(14), dp(20))
            col.addView(done, lp(top = 18))

            val row = LinearLayout(act)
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
        val sv = ScrollView(act)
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

    private fun stopRest() {
        restTick?.let { handler.removeCallbacks(it) }
        restTick = null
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
        val bar = ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal)
        bar.max = 1000
        bar.progressTintList = ColorStateList.valueOf(Pal.ORANGE)
        bar.progressBackgroundTintList = ColorStateList.valueOf(Pal.EMPTY)
        col.addView(bar, lp(-1, dp(10), 10))
        col.addView(tv(el.name, 18f, Pal.TEXT, true), lp(top = 22))
        val n = el.sets.size
        col.addView(tv("Serie $n de ${el.planned} hecha  ·  sigue la ${n + 1}", 14f, Pal.MUTED), lp(top = 4))

        val row = LinearLayout(act)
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
                bar.progress = (1000L * left / maxOf(restTotal, left)).toInt()
                handler.postDelayed(this, 200)
            }
        }
        restTick = tick
        handler.post(tick)
        val sv = ScrollView(act)
        sv.isFillViewport = true
        sv.addView(col)
        return sv
    }
}
