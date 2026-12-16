package app.gymtetra

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.RemoteViews
import java.util.Calendar

class GymWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Store.init(context)
        for (id in ids) update(context, manager, id)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, newOptions: android.os.Bundle
    ) {
        Store.init(context)
        update(context, manager, id)
    }

    companion object {
        fun update(c: Context, m: AppWidgetManager, id: Int) {
            val o = m.getAppWidgetOptions(id)
            val d = c.resources.displayMetrics.density
            var w = (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) * d).toInt()
            var h = (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 250) * d).toInt()
            w = w.coerceIn(200, 720)
            h = h.coerceIn(200, 720)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val cal = Calendar.getInstance()
            MonthRenderer.draw(
                Canvas(bmp), w.toFloat(), h.toFloat(),
                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), false, true
            )
            val rv = RemoteViews(c.packageName, R.layout.widget)
            rv.setImageViewBitmap(R.id.img, bmp)
            val pi = PendingIntent.getActivity(
                c, 0, Intent(c, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            rv.setOnClickPendingIntent(R.id.img, pi)
            m.updateAppWidget(id, rv)
        }

        fun refresh(c: Context) {
            val m = AppWidgetManager.getInstance(c)
            val ids = m.getAppWidgetIds(ComponentName(c, GymWidget::class.java))
            for (id in ids) update(c, m, id)
        }
    }
}

/** Avisa cuando termina el descanso aunque la app esté en segundo plano. */
class RestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        fired = true
        alert(context)
    }

    companion object {
        @Volatile
        var fired = false

        fun alert(c: Context) {
            try {
                val v = c.getSystemService(Vibrator::class.java)
                v?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300, 150, 500), -1))
            } catch (e: Exception) {
            }
            try {
                val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
                tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 700)
                Handler(Looper.getMainLooper()).postDelayed({ tg.release() }, 1500)
            } catch (e: Exception) {
            }
        }
    }
}
