package app.gymtetra

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.UUID

val MUSCLES = listOf(
    "Hombro", "Pecho", "Bíceps", "Abdomen", "Cuádriceps", "Trapecio",
    "Espalda", "Tríceps", "Lumbar", "Glúteos", "Isquiotibiales", "Pantorrillas"
)

class Exercise(
    var id: String,
    var name: String,
    var muscles: MutableList<String>,
    var note: String,
    var sets: Int,
    var reps: Int,
    var rest: Int,
    var weight: Double
)

class Routine(
    var id: String,
    var name: String,
    val days: MutableSet<Int>,
    val exercises: MutableList<Exercise>
)

class SetLog(val weight: Double, val reps: Int)

class ExLog(
    val exId: String,
    val name: String,
    val muscles: MutableList<String>,
    val note: String,
    val planned: Int,
    val reps: Int,
    val rest: Int,
    val w0: Double,
    var finished: Boolean,
    val sets: MutableList<SetLog>,
    var openedAt: Long = 0L
) {
    fun complete(): Boolean = finished || sets.size >= planned
}

class DayLog(
    val date: String,
    val routineId: String,
    val name: String,
    val exs: MutableList<ExLog>
) {
    fun done(): Int = exs.count { it.finished }
    fun active(): Boolean = exs.any { it.finished || it.sets.isNotEmpty() }
}

fun fmtKg(w: Double): String =
    if (w % 1.0 == 0.0) w.toLong().toString() else String.format(Locale.US, "%.1f", w)

object Store {
    private var ctx: Context? = null
    val routines = mutableListOf<Routine>()
    val logs = mutableListOf<DayLog>()

    @Synchronized
    fun init(c: Context) {
        if (ctx != null) return
        ctx = c.applicationContext
        loadPrefs()
        val f = file()
        if (f.exists()) {
            try {
                applyJson(f.readText())
            } catch (e: Exception) {
            }
        }
    }

    private fun file() = File(ctx!!.filesDir, "gym.json")

    fun newId(): String = UUID.randomUUID().toString()

    // ---------- fechas ----------

    fun key(y: Int, m: Int, d: Int): String = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)

    fun keyOf(c: Calendar): String = key(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))

    fun todayKey(): String = keyOf(Calendar.getInstance())

    fun parseKey(k: String): Calendar {
        val p = k.split("-")
        val c = Calendar.getInstance()
        c.set(p[0].toInt(), p[1].toInt() - 1, p[2].toInt(), 12, 0, 0)
        return c
    }

    /** Lunes de la semana que contiene la fecha dada. */
    /** Primer día de la semana de la fecha dada (según el ajuste: lunes o domingo). */
    fun mondayOf(k: String): Calendar {
        val c = parseKey(k)
        c.add(Calendar.DAY_OF_MONTH, -((c.get(Calendar.DAY_OF_WEEK) - firstDow() + 7) % 7))
        return c
    }

    // ---------- ajustes ----------

    val DOW3 = arrayOf("Dom", "Lun", "Mar", "Mié", "Jue", "Vie", "Sáb")
    val ACCENTS = intArrayOf(
        0xFFFF7A1A.toInt(), 0xFFFF5A5F.toInt(), 0xFFFFC531.toInt(), 0xFFA3E635.toInt(),
        0xFF22D3EE.toInt(), 0xFF4C8DFF.toInt(), 0xFFA78BFA.toInt(), 0xFFFF6FB5.toInt()
    )
    val ACCENT_NAMES = arrayOf("Naranja", "Rojo", "Amarillo", "Lima", "Cian", "Azul", "Violeta", "Rosa")

    var weekSunday = false
    var accent = 0
    var tourDone = false

    fun firstDow(): Int = if (weekSunday) Calendar.SUNDAY else Calendar.MONDAY

    /** Días de la semana (constantes de Calendar) en el orden en que se muestran. */
    fun weekDows(): List<Int> = (0..6).map { ((firstDow() - 1 + it) % 7) + 1 }

    private fun prefs() = ctx!!.getSharedPreferences("gymbro", Context.MODE_PRIVATE)

    private fun loadPrefs() {
        try {
            val p = prefs()
            weekSunday = p.getBoolean("weekSunday", false)
            accent = p.getInt("accent", 0).coerceIn(0, ACCENTS.size - 1)
            tourDone = p.getBoolean("tourDone", false)
        } catch (e: Exception) {
        }
        Pal.ORANGE = ACCENTS[accent]
    }

    fun changeWeekStart(v: Boolean) {
        weekSunday = v
        prefs().edit().putBoolean("weekSunday", v).apply()
        save()
    }

    fun changeAccent(i: Int) {
        accent = i.coerceIn(0, ACCENTS.size - 1)
        Pal.ORANGE = ACCENTS[accent]
        prefs().edit().putInt("accent", accent).apply()
        save()
    }

    fun changeTourDone(v: Boolean) {
        tourDone = v
        prefs().edit().putBoolean("tourDone", v).apply()
    }

    // ---------- consultas ----------

    fun todayLog(): DayLog? = logs.firstOrNull { it.date == todayKey() }

    fun routineForDow(dow: Int): Routine? = routines.firstOrNull { dow in it.days }

    fun scheduled(dow: Int): Boolean = routines.any { dow in it.days }

    /** Progreso del día = series hechas / series planeadas. Null si no hay sesión. */
    fun fraction(date: String): Float? {
        val l = logs.firstOrNull { it.date == date } ?: return null
        val planned = l.exs.sumOf { it.planned }
        if (planned == 0) return 0f
        val done = l.exs.sumOf { minOf(it.sets.size, it.planned) }
        return done.toFloat() / planned
    }

    /** Valor para gráficas: null en días futuros o sin rutina ni sesión. */
    fun dayValue(date: String): Float? {
        if (date > todayKey()) return null
        val f = fraction(date)
        if (f != null) return f
        return if (scheduled(parseKey(date).get(Calendar.DAY_OF_WEEK))) 0f else null
    }

    /** Ejercicio en curso: el último abierto sin terminar, o el primero pendiente. */
    fun current(l: DayLog): Int? {
        var best = -1
        var bt = 0L
        for ((i, e) in l.exs.withIndex()) {
            if (!e.finished && e.openedAt > bt) {
                best = i
                bt = e.openedAt
            }
        }
        if (best >= 0) return best
        val f = l.exs.indexOfFirst { !it.finished }
        return if (f >= 0) f else null
    }

    fun musclesInRoutines(): List<String> =
        MUSCLES.filter { m -> routines.any { r -> r.exercises.any { m in it.muscles } } }

    /** Series hechas y planeadas de un músculo en la semana que empieza en [monday]. */
    fun muscleWeek(m: String, monday: Calendar): Pair<Int, Int> {
        var done = 0
        var plan = 0
        val c = monday.clone() as Calendar
        for (i in 0..6) {
            val k = keyOf(c)
            val l = logs.firstOrNull { it.date == k }
            if (l != null) {
                for (e in l.exs) {
                    if (m in e.muscles) {
                        plan += e.planned
                        done += minOf(e.sets.size, e.planned)
                    }
                }
            } else {
                val r = routineForDow(c.get(Calendar.DAY_OF_WEEK))
                if (r != null) {
                    for (e in r.exercises) if (m in e.muscles) plan += e.sets
                }
            }
            c.add(Calendar.DAY_OF_MONTH, 1)
        }
        return Pair(done, plan)
    }

    // ---------- sesiones ----------

    /** Crea (o reutiliza) la sesión de hoy. Devuelve null si ya hay otra rutina en curso hoy. */
    fun startSession(r: Routine): DayLog? {
        val today = todayLog()
        if (today != null) {
            if (today.routineId == r.id) return today
            if (today.active()) return null
            logs.remove(today)
        }
        return createLog(todayKey(), r)
    }

    fun createLog(date: String, r: Routine): DayLog {
        val exs = r.exercises.map {
            ExLog(
                it.id, it.name, it.muscles.toMutableList(), it.note, it.sets, it.reps,
                it.rest, it.weight, false, mutableListOf()
            )
        }.toMutableList()
        val d = DayLog(date, r.id, r.name, exs)
        logs.add(d)
        save()
        return d
    }

    /** Última serie registrada de ese ejercicio en una fecha anterior. */
    fun lastTime(exId: String, beforeDate: String): Pair<SetLog, String>? {
        for (l in logs.sortedByDescending { it.date }) {
            if (l.date >= beforeDate) continue
            val e = l.exs.firstOrNull { it.exId == exId } ?: continue
            val s = e.sets.lastOrNull() ?: continue
            return Pair(s, l.date)
        }
        return null
    }

    /** Peso máximo del ejercicio en la sesión anterior en que se hizo. */
    fun lastTop(exId: String, beforeDate: String): Double? {
        for (l in logs.sortedByDescending { it.date }) {
            if (l.date >= beforeDate) continue
            val e = l.exs.firstOrNull { it.exId == exId } ?: continue
            if (e.sets.isEmpty()) continue
            return e.sets.maxOf { it.weight }
        }
        return null
    }

    // ---------- exportar ----------

    fun csv(): String {
        fun q(v: String) = "\"" + v.replace("\"", "\"\"") + "\""
        val sb = StringBuilder("fecha,rutina,ejercicio,musculos,serie,peso_kg,repeticiones,ejercicio_terminado\n")
        for (l in logs.sortedBy { it.date }) {
            for (e in l.exs) {
                val fin = if (e.finished) "si" else "no"
                val mus = q(e.muscles.joinToString("/"))
                if (e.sets.isEmpty()) {
                    sb.append(l.date).append(',').append(q(l.name)).append(',').append(q(e.name))
                        .append(',').append(mus).append(",,,,").append(fin).append('\n')
                } else {
                    for ((k, s) in e.sets.withIndex()) {
                        sb.append(l.date).append(',').append(q(l.name)).append(',').append(q(e.name))
                            .append(',').append(mus).append(',').append(k + 1)
                            .append(',').append(fmtKg(s.weight))
                            .append(',').append(s.reps).append(',').append(fin).append('\n')
                    }
                }
            }
        }
        return sb.toString()
    }

    fun backupText(): String {
        val f = file()
        return if (f.exists()) f.readText() else "{}"
    }

    // ---------- guardar y cargar ----------

    private fun toJson(): JSONObject {
        val o = JSONObject()
        val ra = JSONArray()
        for (r in routines) {
            val ro = JSONObject()
            ro.put("id", r.id)
            ro.put("name", r.name)
            ro.put("days", JSONArray(r.days.toList()))
            val ea = JSONArray()
            for (e in r.exercises) {
                val eo = JSONObject()
                eo.put("id", e.id)
                eo.put("name", e.name)
                eo.put("muscles", JSONArray(e.muscles))
                eo.put("note", e.note)
                eo.put("sets", e.sets)
                eo.put("reps", e.reps)
                eo.put("rest", e.rest)
                eo.put("weight", e.weight)
                ea.put(eo)
            }
            ro.put("exercises", ea)
            ra.put(ro)
        }
        o.put("routines", ra)
        val la = JSONArray()
        for (l in logs) {
            val lo = JSONObject()
            lo.put("date", l.date)
            lo.put("routineId", l.routineId)
            lo.put("name", l.name)
            val xa = JSONArray()
            for (x in l.exs) {
                val xo = JSONObject()
                xo.put("exId", x.exId)
                xo.put("name", x.name)
                xo.put("muscles", JSONArray(x.muscles))
                xo.put("note", x.note)
                xo.put("planned", x.planned)
                xo.put("reps", x.reps)
                xo.put("rest", x.rest)
                xo.put("w0", x.w0)
                xo.put("finished", x.finished)
                xo.put("openedAt", x.openedAt)
                val sa = JSONArray()
                for (s in x.sets) {
                    val so = JSONObject()
                    so.put("w", s.weight)
                    so.put("r", s.reps)
                    sa.put(so)
                }
                xo.put("sets", sa)
                xa.put(xo)
            }
            lo.put("exs", xa)
            la.put(lo)
        }
        o.put("logs", la)
        return o
    }

    fun save() {
        val c = ctx ?: return
        try {
            val f = file()
            val tmp = File(f.parentFile, "gym.json.tmp")
            tmp.writeText(toJson().toString())
            tmp.renameTo(f)
        } catch (e: Exception) {
            // el próximo guardado lo reintenta
        }
        try {
            GymWidget.refresh(c)
        } catch (e: Exception) {
        }
    }

    private fun readMuscles(o: JSONObject): MutableList<String> {
        val out = mutableListOf<String>()
        val a = o.optJSONArray("muscles")
        if (a != null) {
            for (i in 0 until a.length()) out.add(a.getString(i))
        } else {
            val old = o.optString("muscle")
            val m = MUSCLES.firstOrNull { it.equals(old, ignoreCase = true) }
            if (m != null) out.add(m)
        }
        return out
    }

    /** Reemplaza todos los datos con el JSON dado. Devuelve false si el texto no es válido. */
    @Synchronized
    fun applyJson(text: String): Boolean {
        try {
            val o = JSONObject(text)
            val newRoutines = mutableListOf<Routine>()
            val newLogs = mutableListOf<DayLog>()
            val ra = o.optJSONArray("routines") ?: JSONArray()
            for (i in 0 until ra.length()) {
                val ro = ra.getJSONObject(i)
                val days = mutableSetOf<Int>()
                val da = ro.optJSONArray("days") ?: JSONArray()
                for (k in 0 until da.length()) days.add(da.getInt(k))
                val exs = mutableListOf<Exercise>()
                val ea = ro.optJSONArray("exercises") ?: JSONArray()
                for (k in 0 until ea.length()) {
                    val eo = ea.getJSONObject(k)
                    exs.add(
                        Exercise(
                            eo.getString("id"), eo.getString("name"), readMuscles(eo),
                            eo.optString("note"), eo.optInt("sets", 3), eo.optInt("reps", 10),
                            eo.optInt("rest", 120), eo.optDouble("weight", 0.0)
                        )
                    )
                }
                newRoutines.add(Routine(ro.getString("id"), ro.getString("name"), days, exs))
            }
            val la = o.optJSONArray("logs") ?: JSONArray()
            for (i in 0 until la.length()) {
                val lo = la.getJSONObject(i)
                val xs = mutableListOf<ExLog>()
                val xa = lo.optJSONArray("exs") ?: JSONArray()
                for (k in 0 until xa.length()) {
                    val xo = xa.getJSONObject(k)
                    val sets = mutableListOf<SetLog>()
                    val sa = xo.optJSONArray("sets") ?: JSONArray()
                    for (j in 0 until sa.length()) {
                        val so = sa.getJSONObject(j)
                        sets.add(SetLog(so.optDouble("w", 0.0), so.optInt("r", 0)))
                    }
                    xs.add(
                        ExLog(
                            xo.getString("exId"), xo.optString("name"), readMuscles(xo),
                            xo.optString("note"), xo.optInt("planned", 3), xo.optInt("reps", 10),
                            xo.optInt("rest", 120), xo.optDouble("w0", 0.0),
                            xo.optBoolean("finished", false), sets, xo.optLong("openedAt", 0L)
                        )
                    )
                }
                newLogs.add(DayLog(lo.getString("date"), lo.optString("routineId"), lo.optString("name"), xs))
            }
            routines.clear()
            routines.addAll(newRoutines)
            logs.clear()
            logs.addAll(newLogs)
            return true
        } catch (e: Exception) {
            return false
        }
    }
}
