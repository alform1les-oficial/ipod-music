package app.gymtetra

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.UUID

class Exercise(
    var id: String,
    var name: String,
    var muscle: String,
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
    val muscle: String,
    val note: String,
    val planned: Int,
    val reps: Int,
    val rest: Int,
    val w0: Double,
    var finished: Boolean,
    val sets: MutableList<SetLog>
)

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
        load()
    }

    private fun file() = File(ctx!!.filesDir, "gym.json")

    fun newId(): String = UUID.randomUUID().toString()

    fun key(y: Int, m: Int, d: Int): String = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)

    fun todayKey(): String {
        val c = Calendar.getInstance()
        return key(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
    }

    fun todayLog(): DayLog? = logs.firstOrNull { it.date == todayKey() }

    fun routineForDow(dow: Int): Routine? = routines.firstOrNull { dow in it.days }

    fun scheduled(dow: Int): Boolean = routines.any { dow in it.days }

    /** Fracción de ejercicios terminados ese día, o null si no hay sesión. */
    fun fraction(date: String): Float? {
        val l = logs.firstOrNull { it.date == date } ?: return null
        if (l.exs.isEmpty()) return 0f
        return l.done().toFloat() / l.exs.size
    }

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
            ExLog(it.id, it.name, it.muscle, it.note, it.sets, it.reps, it.rest, it.weight, false, mutableListOf())
        }.toMutableList()
        val d = DayLog(date, r.id, r.name, exs)
        logs.add(d)
        save()
        return d
    }

    fun csv(): String {
        fun q(v: String) = "\"" + v.replace("\"", "\"\"") + "\""
        val sb = StringBuilder("fecha,rutina,ejercicio,serie,peso_kg,repeticiones,ejercicio_terminado\n")
        for (l in logs.sortedBy { it.date }) {
            for (e in l.exs) {
                val fin = if (e.finished) "si" else "no"
                if (e.sets.isEmpty()) {
                    sb.append(l.date).append(',').append(q(l.name)).append(',').append(q(e.name))
                        .append(",,,,").append(fin).append('\n')
                } else {
                    for ((k, s) in e.sets.withIndex()) {
                        sb.append(l.date).append(',').append(q(l.name)).append(',').append(q(e.name))
                            .append(',').append(k + 1).append(',').append(fmtKg(s.weight))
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

    fun save() {
        val c = ctx ?: return
        try {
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
                    eo.put("muscle", e.muscle)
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
                    xo.put("muscle", x.muscle)
                    xo.put("note", x.note)
                    xo.put("planned", x.planned)
                    xo.put("reps", x.reps)
                    xo.put("rest", x.rest)
                    xo.put("w0", x.w0)
                    xo.put("finished", x.finished)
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
            val f = file()
            val tmp = File(f.parentFile, "gym.json.tmp")
            tmp.writeText(o.toString())
            tmp.renameTo(f)
        } catch (e: Exception) {
            // sin acción: el próximo guardado lo reintenta
        }
        try {
            GymWidget.refresh(c)
        } catch (e: Exception) {
        }
    }

    private fun load() {
        val f = file()
        if (!f.exists()) return
        try {
            val o = JSONObject(f.readText())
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
                            eo.getString("id"), eo.getString("name"), eo.optString("muscle"),
                            eo.optString("note"), eo.optInt("sets", 3), eo.optInt("reps", 10),
                            eo.optInt("rest", 120), eo.optDouble("weight", 0.0)
                        )
                    )
                }
                routines.add(Routine(ro.getString("id"), ro.getString("name"), days, exs))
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
                            xo.getString("exId"), xo.optString("name"), xo.optString("muscle"),
                            xo.optString("note"), xo.optInt("planned", 3), xo.optInt("reps", 10),
                            xo.optInt("rest", 120), xo.optDouble("w0", 0.0),
                            xo.optBoolean("finished", false), sets
                        )
                    )
                }
                logs.add(DayLog(lo.getString("date"), lo.optString("routineId"), lo.optString("name"), xs))
            }
        } catch (e: Exception) {
            // archivo dañado: se arranca vacío sin borrar el archivo original
        }
    }
}
