package app.despertador

import android.content.Context
import android.content.SharedPreferences

/** Preferencias guardadas en el teléfono. */
object Store {
    private lateinit var sp: SharedPreferences

    fun init(c: Context) {
        if (!::sp.isInitialized) sp = c.applicationContext.getSharedPreferences("despertador", Context.MODE_PRIVATE)
    }

    /** Próxima vez que suena la alarma (ms). 0 = sin alarma. */
    var alarmAt: Long
        get() = sp.getLong("alarmAt", 0L)
        set(v) { sp.edit().putLong("alarmAt", v).apply() }

    var wakeH: Int
        get() = sp.getInt("wakeH", 7)
        set(v) { sp.edit().putInt("wakeH", v).apply() }

    var wakeM: Int
        get() = sp.getInt("wakeM", 0)
        set(v) { sp.edit().putInt("wakeM", v).apply() }

    /** Repetir todos los días a la hora de despertar. */
    var repeat: Boolean
        get() = sp.getBoolean("repeat", false)
        set(v) { sp.edit().putBoolean("repeat", v).apply() }

    /** Avisar a la hora de acostarte. */
    var reminder: Boolean
        get() = sp.getBoolean("reminder", true)
        set(v) { sp.edit().putBoolean("reminder", v).apply() }

    /** Próximo aviso de acostarte (ms). 0 = ninguno. */
    var bedAt: Long
        get() = sp.getLong("bedAt", 0L)
        set(v) { sp.edit().putLong("bedAt", v).apply() }

    /** Minutos que tardas en dormirte. */
    var latency: Int
        get() = sp.getInt("latency", 15)
        set(v) { sp.edit().putInt("latency", v).apply() }

    /** Meta de horas de sueño. */
    var goal: Int
        get() = sp.getInt("goal", 8)
        set(v) { sp.edit().putInt("goal", v).apply() }

    /** Ya se usó el posponer de esta alarma. */
    var snoozeUsed: Boolean
        get() = sp.getBoolean("snoozeUsed", false)
        set(v) { sp.edit().putBoolean("snoozeUsed", v).apply() }

    var batteryAsked: Boolean
        get() = sp.getBoolean("batteryAsked", false)
        set(v) { sp.edit().putBoolean("batteryAsked", v).apply() }
}
