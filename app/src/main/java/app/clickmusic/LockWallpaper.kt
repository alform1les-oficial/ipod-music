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

    fun apply(ctx: Context, dark: Boolean): Boolean {
        try {
            val dm = ctx.resources.displayMetrics
            val w = dm.widthPixels
            val h = dm.heightPixels

            val view = IpodView(ctx)
            view.dark = dark
            view.lockMode = true
            view.layout(0, 0, w, h)

            // Dibujar pequeño y ampliar en dos pasos para simular el desenfoque.
            val sw = maxOf(w / 6, 1)
            val sh = maxOf(h / 6, 1)
            val small = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(small)
            canvas.scale(sw.toFloat() / w, sh.toFloat() / h)
            view.draw(canvas)
            val mid = Bitmap.createScaledBitmap(small, maxOf(w / 2, 1), maxOf(h / 2, 1), true)
            val full = Bitmap.createScaledBitmap(mid, w, h, true)

            WallpaperManager.getInstance(ctx)
                .setBitmap(full, null, true, WallpaperManager.FLAG_LOCK)
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(FLAG_SET, true).apply()
            return true
        } catch (e: Throwable) {
            // Si el equipo no permite fondo de bloqueo propio, se omite.
            return false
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
