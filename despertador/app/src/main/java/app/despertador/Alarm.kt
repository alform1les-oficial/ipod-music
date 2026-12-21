package app.despertador

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import java.util.Date

/** Programa y cancela las alarmas del sistema. */
object AlarmCtl {
    private const val RC_ALARM = 1
    private const val RC_SNOOZE = 2
    private const val RC_BED = 3
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun am(c: Context) = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun ringPi(c: Context, rc: Int, snooze: Boolean): PendingIntent {
        val i = Intent(c, AlarmReceiver::class.java)
        if (snooze) i.putExtra("snooze", true)
        return PendingIntent.getBroadcast(c, rc, i, FLAGS)
    }

    private fun bedPi(c: Context): PendingIntent =
        PendingIntent.getBroadcast(c, RC_BED, Intent(c, BedtimeReceiver::class.java), FLAGS)

    private fun showPi(c: Context): PendingIntent =
        PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), FLAGS)

    /** Alarma principal. Exacta y visible para el sistema como reloj despertador. */
    fun setAlarm(c: Context, at: Long) {
        Store.alarmAt = at
        Store.snoozeUsed = false
        am(c).setAlarmClock(AlarmManager.AlarmClockInfo(at, showPi(c)), ringPi(c, RC_ALARM, false))
    }

    fun clearAlarm(c: Context) {
        Store.alarmAt = 0L
        am(c).cancel(ringPi(c, RC_ALARM, false))
        am(c).cancel(ringPi(c, RC_SNOOZE, true))
        clearBed(c)
    }

    fun snooze(c: Context, minutes: Int) {
        val at = System.currentTimeMillis() + minutes * Sleep.MINUTE
        am(c).setAlarmClock(AlarmManager.AlarmClockInfo(at, showPi(c)), ringPi(c, RC_SNOOZE, true))
    }

    private fun setBed(c: Context, at: Long) {
        Store.bedAt = at
        try {
            am(c).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, bedPi(c))
        } catch (e: SecurityException) {
            am(c).set(AlarmManager.RTC_WAKEUP, at, bedPi(c))
        }
    }

    fun clearBed(c: Context) {
        Store.bedAt = 0L
        am(c).cancel(bedPi(c))
    }

    /** Programa el aviso de acostarte según la alarma actual. */
    fun planBed(c: Context) {
        val alarm = Store.alarmAt
        if (!Store.reminder || alarm <= 0L) {
            clearBed(c)
            return
        }
        val bed = Sleep.bedtime(alarm, Store.goal, Store.latency)
        if (bed > System.currentTimeMillis()) setBed(c, bed) else clearBed(c)
    }

    /** Vuelve a programar todo (reinicio, cambio de hora, actualización). */
    fun restore(c: Context) {
        val now = System.currentTimeMillis()
        val at = Store.alarmAt
        if (at > now) {
            setAlarm(c, at)
        } else if (at > 0L && Store.repeat) {
            setAlarm(c, Sleep.nextOccurrence(Store.wakeH, Store.wakeM, now))
        } else {
            Store.alarmAt = 0L
        }
        planBed(c)
    }
}

object Notif {
    const val CH_ALARM = "alarma"
    const val CH_BED = "acostarte"

    fun channels(c: Context) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val alarm = NotificationChannel(CH_ALARM, "Alarma", NotificationManager.IMPORTANCE_HIGH)
        alarm.setSound(null, null)
        alarm.enableVibration(false)
        nm.createNotificationChannel(alarm)
        val bed = NotificationChannel(CH_BED, "Hora de acostarte", NotificationManager.IMPORTANCE_DEFAULT)
        nm.createNotificationChannel(bed)
    }

    fun fmt(c: Context, ms: Long): String = DateFormat.getTimeFormat(c).format(Date(ms))

    fun bedtime(c: Context) {
        channels(c)
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val open = PendingIntent.getActivity(
            c, 20, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val wake = Store.alarmAt
        val text = if (wake > 0L) "Alarma a las ${Notif.fmt(c, wake)}. Acuéstate ya para dormir ${Store.goal} h."
        else "Acuéstate ya para dormir ${Store.goal} h."
        val n = Notification.Builder(c, CH_BED)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Hora de acostarte")
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(2, n)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx)
        val snooze = intent.getBooleanExtra("snooze", false)
        if (!snooze) {
            if (Store.repeat) {
                AlarmCtl.setAlarm(ctx, Sleep.nextOccurrence(Store.wakeH, Store.wakeM, System.currentTimeMillis()))
                AlarmCtl.planBed(ctx)
            } else {
                Store.alarmAt = 0L
                Store.snoozeUsed = false
                AlarmCtl.clearBed(ctx)
            }
        }
        val i = Intent(ctx, AlarmService::class.java).setAction(AlarmService.ACTION_RING)
        ctx.startForegroundService(i)
    }
}

class BedtimeReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx)
        Notif.bedtime(ctx)
        if (Store.repeat) AlarmCtl.planBed(ctx) else Store.bedAt = 0L
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx)
        AlarmCtl.restore(ctx)
    }
}
