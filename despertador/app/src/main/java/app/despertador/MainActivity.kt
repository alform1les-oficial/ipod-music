package app.despertador

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TimePicker
import android.widget.Toast
import android.widget.TextView

class MainActivity : Activity() {

    private val BG = 0xFF0B0F1A.toInt()
    private val CARD = 0xFF151B2B.toInt()
    private val TXT = 0xFFE8ECF8.toInt()
    private val MUTED = 0xFF8A93AD.toInt()
    private val ACC = 0xFF7C8CFF.toInt()
    private val WARN = 0xFFFF7A6B.toInt()
    private val OK = 0xFF6EE7A8.toInt()

    private var scroll: ScrollView? = null
    private var tab = 0
    private var pickH = 7
    private var pickM = 0
    private var sleepMin = 480
    private var tvBed: TextView? = null
    private var tvLimit: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        Notif.channels(this)
        window.statusBarColor = BG
        window.navigationBarColor = BG
        pickH = Store.wakeH
        pickM = Store.wakeM
        sleepMin = Store.goal * 60
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        build()
        askBatteryOnce()
    }

    // ---------- helpers de vista ----------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun tv(s: String, sp: Float, color: Int = TXT, style: Int = Typeface.NORMAL): TextView =
        TextView(this).apply {
            text = s
            textSize = sp
            setTextColor(color)
            typeface = Typeface.create("sans-serif", style)
        }

    private fun LinearLayout.add(v: View, topDp: Int = 0): View {
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(topDp)
        addView(v, lp)
        return v
    }

    private fun LinearLayout.addWeighted(v: View, leftDp: Int = 0): View {
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        lp.leftMargin = dp(leftDp)
        addView(v, lp)
        return v
    }

    private fun bg(color: Int, radiusDp: Int = 14): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
        }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = bg(CARD, 18)
        setPadding(dp(18), dp(16), dp(18), dp(16))
    }

    private fun button(label: String, filled: Boolean, onClick: () -> Unit): TextView =
        tv(label, 16f, if (filled) 0xFF0B0F1A.toInt() else TXT, Typeface.BOLD).apply {
            gravity = Gravity.CENTER
            background = bg(if (filled) ACC else 0xFF222A42.toInt(), 14)
            setPadding(dp(12), dp(14), dp(12), dp(14))
            setOnClickListener { onClick() }
        }

    private fun fmt(ms: Long): String = Notif.fmt(this, ms)

    // ---------- pantalla ----------

    private fun build() {
        val y = scroll?.scrollY ?: 0
        val sv = ScrollView(this).apply {
            setBackgroundColor(BG)
            isFillViewport = true
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(28))
        }
        sv.addView(col)

        col.add(tv("DESPERTADOR", 13f, MUTED, Typeface.BOLD))
        statusCard(col)
        tabs(col)
        if (tab == 0) wakeMode(col) else sleepMode(col)
        settings(col)

        scroll = sv
        setContentView(sv)
        sv.post { sv.scrollTo(0, y) }
    }

    private fun statusCard(col: LinearLayout) {
        val now = System.currentTimeMillis()
        val at = Store.alarmAt
        val c = card()
        if (at > now) {
            c.add(tv("Próxima alarma", 13f, MUTED))
            c.add(tv(fmt(at), 48f, TXT).apply {
                typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            })
            c.add(tv(Sleep.dayLabel(at, now) + if (Store.repeat) " · todos los días" else "", 15f, MUTED))
            val slept = Sleep.sleepMinutes(now, at, Store.latency)
            val low = slept < Sleep.MIN_MIN
            c.add(
                tv(
                    "Si te duermes ahora: ${Sleep.duration(slept)}" + if (low) " (menos de 7 h)" else "",
                    15f, if (low) WARN else OK
                ), 8
            )
            c.add(button("Cancelar alarma", false) {
                AlarmCtl.clearAlarm(this)
                build()
            }, 14)
        } else {
            c.add(tv("Sin alarma", 22f, TXT, Typeface.BOLD))
            c.add(tv("Elige una hora de despertar o pulsa \"Me voy a dormir\".", 14f, MUTED), 4)
        }
        col.add(c, 12)
    }

    private fun tabs(col: LinearLayout) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = bg(CARD, 14)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        fun tabView(label: String, idx: Int): TextView =
            tv(label, 15f, if (tab == idx) 0xFF0B0F1A.toInt() else MUTED, Typeface.BOLD).apply {
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(12), dp(8), dp(12))
                if (tab == idx) background = bg(ACC, 11)
                setOnClickListener {
                    tab = idx
                    build()
                }
            }
        row.addWeighted(tabView("Hora de despertar", 0))
        row.addWeighted(tabView("Me voy a dormir", 1), 4)
        col.add(row, 16)
    }

    // ---------- modo 1: hora de despertar ----------

    private fun wakeMode(col: LinearLayout) {
        val picker = layoutInflater.inflate(R.layout.picker, null) as TimePicker
        picker.setIs24HourView(DateFormat.is24HourFormat(this))
        picker.hour = pickH
        picker.minute = pickM
        picker.setOnTimeChangedListener { _, h, m ->
            pickH = h
            pickM = m
            updateWakeInfo()
        }
        val pc = LinearLayout(this).apply { gravity = Gravity.CENTER }
        pc.addView(picker)
        col.add(pc, 12)

        val info = card()
        tvBed = tv("", 16f, TXT, Typeface.BOLD)
        tvLimit = tv("", 14f, MUTED)
        info.add(tvBed!!)
        info.add(tvLimit!!, 4)
        col.add(info, 8)
        updateWakeInfo()

        col.add(switchRow("Repetir todos los días", Store.repeat) { Store.repeat = it }, 12)
        col.add(switchRow("Avisarme cuando deba acostarme", Store.reminder) {
            Store.reminder = it
            if (Store.alarmAt > System.currentTimeMillis()) AlarmCtl.planBed(this)
        }, 4)

        col.add(button("Guardar alarma", true) { saveWake() }, 14)
    }

    private fun updateWakeInfo() {
        val now = System.currentTimeMillis()
        val wake = Sleep.nextOccurrence(pickH, pickM, now)
        val bed = Sleep.bedtime(wake, Store.goal, Store.latency)
        val lim = Sleep.limit(wake, Store.latency)
        tvBed?.text = "Acuéstate a las ${fmt(bed)}  (${Store.goal} h de sueño)"
        tvLimit?.text = "Límite: ${fmt(lim)}  (7 h de sueño)"
    }

    private fun switchRow(label: String, on: Boolean, change: (Boolean) -> Unit): View =
        Switch(this).apply {
            text = label
            textSize = 15f
            setTextColor(TXT)
            isChecked = on
            setPadding(dp(4), dp(8), dp(4), dp(8))
            setOnCheckedChangeListener { _, v -> change(v) }
        }

    private fun saveWake() {
        Store.wakeH = pickH
        Store.wakeM = pickM
        val now = System.currentTimeMillis()
        val at = Sleep.nextOccurrence(pickH, pickM, now)
        val slept = Sleep.sleepMinutes(now, at, Store.latency)
        if (slept < Sleep.MIN_MIN) {
            val moved = Sleep.minimumWake(now, Store.latency)
            AlertDialog.Builder(this)
                .setTitle("Dormirías menos de 7 h")
                .setMessage(
                    "Si te acuestas ahora dormirías ${Sleep.duration(slept)} " +
                            "(contando ${Store.latency} min para dormirte). " +
                            "Para completar 7 h la alarma tendría que sonar a las ${fmt(moved)}."
                )
                .setPositiveButton("Mover a ${fmt(moved)}") { _, _ -> activate(moved) }
                .setNegativeButton("Dejarla") { _, _ -> activate(at) }
                .show()
        } else {
            activate(at)
        }
    }

    private fun activate(at: Long) {
        AlarmCtl.setAlarm(this, at)
        AlarmCtl.planBed(this)
        Toast.makeText(this, "Alarma a las ${fmt(at)} (${Sleep.dayLabel(at, System.currentTimeMillis())})", Toast.LENGTH_LONG).show()
        build()
    }

    // ---------- modo 2: me voy a dormir ----------

    private fun sleepMode(col: LinearLayout) {
        val now = System.currentTimeMillis()
        val wake = Sleep.wakeFor(now, sleepMin, Store.latency)
        val low = sleepMin < Sleep.MIN_MIN

        val c = card()
        c.add(tv("Si te duermes ahora, la alarma suena a las", 13f, MUTED))
        c.add(tv(fmt(wake), 48f, TXT).apply {
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        })
        c.add(tv(Sleep.dayLabel(wake, now), 15f, MUTED))
        c.add(
            tv(
                "Dormirás ${Sleep.duration(sleepMin.toLong())}" +
                        (if (low) " (menos de 7 h)" else "") +
                        "  ·  +${Store.latency} min para dormirte",
                15f, if (low) WARN else OK
            ), 8
        )
        col.add(c, 16)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addWeighted(button("− 15 min", false) {
            if (sleepMin > 120) sleepMin -= 15
            build()
        })
        row.addWeighted(button("+ 15 min", false) {
            if (sleepMin < 720) sleepMin += 15
            build()
        }, 8)
        col.add(row, 10)

        col.add(button("Me voy a dormir", true) {
            val t = Sleep.wakeFor(System.currentTimeMillis(), sleepMin, Store.latency)
            Store.repeat = false
            AlarmCtl.setAlarm(this, t)
            AlarmCtl.planBed(this)
            Toast.makeText(this, "Alarma a las ${fmt(t)}. Buenas noches.", Toast.LENGTH_LONG).show()
            build()
        }, 10)
        col.add(tv("Reemplaza la alarma actual y no se repite.", 13f, MUTED), 8)
    }

    // ---------- ajustes ----------

    private fun settings(col: LinearLayout) {
        col.add(tv("AJUSTES", 13f, MUTED, Typeface.BOLD), 28)
        val c = card()
        c.add(stepper("Tiempo para dormirte", "${Store.latency} min", {
            if (Store.latency > 5) Store.latency -= 5
            afterSetting()
        }, {
            if (Store.latency < 60) Store.latency += 5
            afterSetting()
        }))
        c.add(stepper("Meta de sueño", "${Store.goal} h", {
            if (Store.goal > Sleep.MIN_HOURS) Store.goal -= 1
            sleepMin = Store.goal * 60
            afterSetting()
        }, {
            if (Store.goal < 10) Store.goal += 1
            sleepMin = Store.goal * 60
            afterSetting()
        }), 10)

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            c.add(
                tv("El ahorro de batería puede cerrar la app y la alarma no sonaría.", 13f, WARN), 14
            )
            c.add(button("Quitar ahorro de batería", false) { requestBattery() }, 8)
        } else {
            c.add(tv("Batería: sin restricciones para la alarma.", 13f, OK), 14)
        }
        col.add(c, 8)
    }

    private fun afterSetting() {
        if (Store.alarmAt > System.currentTimeMillis()) AlarmCtl.planBed(this)
        build()
    }

    private fun stepper(label: String, value: String, minus: () -> Unit, plus: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addWeighted(tv(label, 15f, TXT))
        fun sq(s: String, f: () -> Unit) = tv(s, 20f, TXT, Typeface.BOLD).apply {
            gravity = Gravity.CENTER
            background = bg(0xFF222A42.toInt(), 12)
            setOnClickListener { f() }
        }
        val m = sq("−", minus)
        val p = sq("+", plus)
        row.addView(m, LinearLayout.LayoutParams(dp(44), dp(44)))
        val v = tv(value, 15f, TXT, Typeface.BOLD).apply { gravity = Gravity.CENTER }
        row.addView(v, LinearLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.WRAP_CONTENT))
        row.addView(p, LinearLayout.LayoutParams(dp(44), dp(44)))
        return row
    }

    // ---------- batería ----------

    private fun askBatteryOnce() {
        if (Store.batteryAsked) return
        Store.batteryAsked = true
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (pm.isIgnoringBatteryOptimizations(packageName)) return
        AlertDialog.Builder(this)
            .setTitle("Para que la alarma suene siempre")
            .setMessage("El teléfono puede cerrar apps para ahorrar batería. Permite que Despertador no tenga esa restricción.")
            .setPositiveButton("Permitir") { _, _ -> requestBattery() }
            .setNegativeButton("Ahora no", null)
            .show()
    }

    private fun requestBattery() {
        try {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
            )
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (e2: Exception) {
                Toast.makeText(this, "Abre Ajustes > Batería y quita la restricción de Despertador.", Toast.LENGTH_LONG).show()
            }
        }
    }
}
