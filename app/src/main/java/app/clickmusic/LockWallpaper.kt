package app.clickmusic

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas

/**
 * Pone como fondo de la pantalla de bloqueo una imagen del reproductor desenfocado
 * con la pantalla apagada. La hora que se ve es la del sistema.
 * Al cerrar la app se quita ese fondo (vuelve al fondo del sistema).
 */
object LockWallpaper {
    private const val PREFS = "clickmusic"
    private const val FLAG_SET = "lock_wallpaper_set"

    /** Devuelve null si todo salió bien, o un texto con el motivo del error. */
    fun apply(ctx: Context, dark: Boolean): String? {
        var step = "inicio"
        try {
            val wm = WallpaperManager.getInstance(ctx)
            step = "permiso"
            if (!wm.isWallpaperSupported) return "El equipo no admite cambiar fondos"
            if (!wm.isSetWallpaperAllowed) return "El sistema no permite cambiar el fondo"

            step = "dibujo"
            val dm = ctx.resources.displayMetrics
            val w = dm.widthPixels
            val h = dm.heightPixels
            val view = IpodView(ctx)
            view.dark = dark
            view.lockMode = true
            view.layout(0, 0, w, h)
            val sw = maxOf(w / 6, 1)
            val sh = maxOf(h / 6, 1)
            val small = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(small)
            canvas.scale(sw.toFloat() / w, sh.toFloat() / h)
            view.draw(canvas)
            val mid = Bitmap.createScaledBitmap(small, maxOf(w / 2, 1), maxOf(h / 2, 1), true)
            val full = Bitmap.createScaledBitmap(mid, w, h, true)

            step = "aplicar"
            wm.setBitmap(full, null, true, WallpaperManager.FLAG_LOCK)
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(FLAG_SET, true).apply()
            return null
        } catch (e: Throwable) {
            return step + ": " + e.javaClass.simpleName + " " + (e.message ?: "")
        }
    }

    fun clear(ctx: Context) {
        try {
            val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(FLAG_SET, false)) return
            WallpaperManager.getInstance(ctx).clear(WallpaperManager.FLAG_LOCK)
            prefs.edit().putBoolean(FLAG_SET, false).apply()
        } catch (e: Throwable) {
            // Ignorar.
        }
    }
}
