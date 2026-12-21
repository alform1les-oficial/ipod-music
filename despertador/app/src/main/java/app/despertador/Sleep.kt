package app.despertador

import java.util.Calendar

/** Cálculos de sueño. Sin dependencias de Android para poder probarlos aparte. */
object Sleep {
    const val MIN_HOURS = 7
    const val MIN_MIN = MIN_HOURS * 60
    const val MINUTE = 60_000L

    /** Próxima vez que el reloj marca h:m, siempre después de [now]. */
    fun nextOccurrence(h: Int, m: Int, now: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        c.set(Calendar.HOUR_OF_DAY, h)
        c.set(Calendar.MINUTE, m)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        if (c.timeInMillis <= now) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    /** Hora a la que debes acostarte para dormir [goalHours] h, contando [latency] min para dormirte. */
    fun bedtime(wakeAt: Long, goalHours: Int, latency: Int): Long =
        wakeAt - (goalHours * 60L + latency) * MINUTE

    /** Última hora para acostarte y aún dormir el mínimo de 7 h. */
    fun limit(wakeAt: Long, latency: Int): Long =
        wakeAt - (MIN_MIN + latency.toLong()) * MINUTE

    /** Minutos de sueño reales si te acuestas en [now] y despiertas en [wakeAt]. */
    fun sleepMinutes(now: Long, wakeAt: Long, latency: Int): Long =
        (wakeAt - now) / MINUTE - latency

    /** Alarma que completa justo 7 h de sueño si te acuestas ahora (redondeada al minuto hacia arriba). */
    fun minimumWake(now: Long, latency: Int): Long = ceilMinute(now + (MIN_MIN + latency.toLong()) * MINUTE)

    /** Alarma para dormir [sleepMin] minutos si te acuestas ahora. */
    fun wakeFor(now: Long, sleepMin: Int, latency: Int): Long = ceilMinute(now + (sleepMin + latency.toLong()) * MINUTE)

    fun ceilMinute(t: Long): Long = ((t + MINUTE - 1) / MINUTE) * MINUTE

    fun duration(min: Long): String {
        val m = if (min < 0) 0 else min
        val h = m / 60
        val r = m % 60
        return if (r == 0L) "$h h" else "$h h $r min"
    }

    fun dayLabel(at: Long, now: Long): String {
        val a = Calendar.getInstance().apply { timeInMillis = at }
        val n = Calendar.getInstance().apply { timeInMillis = now }
        fun key(c: Calendar) = c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
        val tomorrow = Calendar.getInstance().apply { timeInMillis = now; add(Calendar.DAY_OF_YEAR, 1) }
        return when (key(a)) {
            key(n) -> "hoy"
            key(tomorrow) -> "mañana"
            else -> {
                val dias = arrayOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")
                dias[a.get(Calendar.DAY_OF_WEEK) - 1] + " " + a.get(Calendar.DAY_OF_MONTH)
            }
        }
    }
}
