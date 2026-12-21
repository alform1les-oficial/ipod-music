package app.despertador

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator

/** Hace sonar la alarma: sonido en bucle con volumen creciente y vibración. */
class AlarmService : Service() {

    companion object {
        const val ACTION_RING = "app.despertador.RING"
        const val ACTION_STOP = "app.despertador.STOP"
        const val ACTION_SNOOZE = "app.despertador.SNOOZE"
        const val ACTION_ENDED = "app.despertador.ENDED"
        const val SNOOZE_MIN = 5
        const val MAX_MS = 10 * 60_000L
    }

    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wake: PowerManager.WakeLock? = null
    private var volume = 0.1f
    private var ringing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Store.init(this)
        when (intent?.action) {
            ACTION_STOP -> endRing()
            ACTION_SNOOZE -> {
                AlarmCtl.snooze(this, SNOOZE_MIN)
                Store.snoozeUsed = true
                endRing()
            }
            else -> startRing()
        }
        return START_NOT_STICKY
    }

    private fun startRing() {
        if (ringing) return
        ringing = true
        Notif.channels(this)

        val open = Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(
            this, 10, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, Notif.CH_ALARM)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Despertador")
            .setContentText("Es hora de despertar")
            .setCategory(Notification.CATEGORY_ALARM)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(1, n)
        }

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "despertador:ring").apply {
            acquire(MAX_MS + 30_000L)
        }

        try {
            startActivity(open)
        } catch (e: Exception) {
            // Si el sistema bloquea la pantalla, queda la notificación a pantalla completa.
        }

        playSound()
        startVibration()
        handler.postDelayed({ endRing() }, MAX_MS)
    }

    private fun playSound() {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (am.getStreamVolume(AudioManager.STREAM_ALARM) == 0) {
            val v = (am.getStreamMaxVolume(AudioManager.STREAM_ALARM) * 0.7).toInt()
            am.setStreamVolume(AudioManager.STREAM_ALARM, if (v < 1) 1 else v, 0)
        }
        val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            mp.setDataSource(this, uri)
            mp.isLooping = true
            mp.prepare()
            volume = 0.1f
            mp.setVolume(volume, volume)
            mp.start()
            player = mp
            handler.postDelayed(object : Runnable {
                override fun run() {
                    if (!ringing) return
                    volume = if (volume + 0.05f > 1f) 1f else volume + 0.05f
                    player?.setVolume(volume, volume)
                    if (volume < 1f) handler.postDelayed(this, 1500L)
                }
            }, 1500L)
        } catch (e: Exception) {
            // Sin sonido disponible: queda la vibración.
        }
    }

    private fun startVibration() {
        val vib = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        vibrator = vib
        vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 600), 0))
    }

    private fun endRing() {
        handler.removeCallbacksAndMessages(null)
        try {
            player?.stop()
        } catch (e: Exception) {
        }
        player?.release()
        player = null
        vibrator?.cancel()
        wake?.let { if (it.isHeld) it.release() }
        wake = null
        ringing = false
        stopForeground(Service.STOP_FOREGROUND_REMOVE)
        sendBroadcast(Intent(ACTION_ENDED).setPackage(packageName))
        stopSelf()
    }

    override fun onDestroy() {
        if (ringing) endRing()
        super.onDestroy()
    }
}
