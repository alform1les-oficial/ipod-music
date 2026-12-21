package app.despertador

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView

/** Pantalla que aparece sobre el bloqueo cuando suena la alarma. */
class RingActivity : Activity() {

    private val ended = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                        or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                    or WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
        )
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        val dp = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.BLACK)
            setPadding((24 * dp).toInt(), (80 * dp).toInt(), (24 * dp).toInt(), (48 * dp).toInt())
        }

        root.addView(TextView(this).apply {
            text = "Despertador"
            textSize = 16f
            setTextColor(0xFF8A93AD.toInt())
        })
        root.addView(TextClock(this).apply {
            textSize = 72f
            setTextColor(0xFFE8ECF8.toInt())
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = (24 * dp).toInt()
        })

        val spacer = View(this)
        root.addView(spacer, LinearLayout.LayoutParams(1, 0, 1f))

        if (!Store.snoozeUsed) {
            root.addView(
                button("Posponer ${AlarmService.SNOOZE_MIN} min", false) {
                    startService(Intent(this, AlarmService::class.java).setAction(AlarmService.ACTION_SNOOZE))
                    finish()
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (64 * dp).toInt()).apply {
                    bottomMargin = (16 * dp).toInt()
                }
            )
        }
        root.addView(
            button("Detener", true) {
                startService(Intent(this, AlarmService::class.java).setAction(AlarmService.ACTION_STOP))
                finish()
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (72 * dp).toInt())
        )

        setContentView(root)

        val f = IntentFilter(AlarmService.ACTION_ENDED)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(ended, f, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(ended, f)
        }
    }

    private fun button(label: String, filled: Boolean, onClick: () -> Unit): TextView {
        val dp = resources.displayMetrics.density
        return TextView(this).apply {
            text = label
            textSize = 20f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(if (filled) Color.BLACK else 0xFFE8ECF8.toInt())
            background = GradientDrawable().apply {
                cornerRadius = 18 * dp
                if (filled) setColor(0xFF7C8CFF.toInt()) else setColor(0xFF1B2236.toInt())
            }
            setOnClickListener { onClick() }
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        // La alarma solo se detiene con los botones.
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(ended)
        } catch (e: Exception) {
        }
        super.onDestroy()
    }
}
