package app.pasatiempos

import android.content.Context

class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("pasatiempos", Context.MODE_PRIVATE)

    var vibration: Boolean
        get() = sp.getBoolean("vib", true)
        set(v) {
            sp.edit().putBoolean("vib", v).apply()
        }

    var lastName: String
        get() = sp.getString("name", "AAA") ?: "AAA"
        set(v) {
            sp.edit().putString("name", v).apply()
        }

    var lastDiff: Int
        get() = sp.getInt("diff", 1)
        set(v) {
            sp.edit().putInt("diff", v).apply()
        }

    private fun key(g: Game, d: Diff): String = "top_" + g.name + "_" + d.name

    fun top(g: Game, d: Diff): List<Entry> {
        val raw = sp.getString(key(g, d), "") ?: ""
        val out = ArrayList<Entry>()
        if (raw.isEmpty()) return out
        for (part in raw.split(";")) {
            val f = part.split("|")
            if (f.size == 3) {
                val s = f[1].toIntOrNull()
                val t = f[2].toIntOrNull()
                if (s != null && t != null) out.add(Entry(f[0], s, t))
            }
        }
        return out
    }

    fun qualifies(g: Game, d: Diff, score: Int): Boolean {
        if (score <= 0) return false
        val l = top(g, d)
        return l.size < 10 || score > l[l.size - 1].score
    }

    /** Guarda la entrada y devuelve su posición (0 = primero) o -1 si no entró. */
    fun add(g: Game, d: Diff, e: Entry): Int {
        val l = ArrayList<Entry>(top(g, d))
        l.add(e)
        l.sortWith(compareByDescending<Entry> { it.score }.thenBy { it.secs })
        val rank = l.indexOf(e)
        while (l.size > 10) l.removeAt(l.size - 1)
        val raw = l.joinToString(";") { it.name + "|" + it.score + "|" + it.secs }
        sp.edit().putString(key(g, d), raw).apply()
        return if (rank in 0..9) rank else -1
    }

    fun clearScores() {
        val ed = sp.edit()
        for (g in Game.values()) for (d in Diff.values()) ed.remove(key(g, d))
        ed.apply()
    }
}
