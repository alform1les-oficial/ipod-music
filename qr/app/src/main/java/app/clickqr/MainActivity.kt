package app.clickqr

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.Camera
import android.net.Uri
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private val BG = Color.parseColor("#0E0E10")
private val CARD = Color.parseColor("#1A1A1F")
private val EMPTY = Color.parseColor("#2C2C34")
private val TEXT = Color.parseColor("#F2F2F4")
private val MUTED = Color.parseColor("#8A8A94")
private val ORANGE = Color.parseColor("#FF7A1A")
private val ON_ORANGE = Color.parseColor("#1A0F05")
private val FILM = intArrayOf(
    Color.parseColor("#F2B705"), Color.parseColor("#2FA866"), Color.parseColor("#E5484D"),
    Color.parseColor("#3B82F6"), Color.parseColor("#FF7A1A"), Color.parseColor("#A78BFA")
)

/** Esquinas naranjas del visor, como las marcas de un encuadre. */
class Corners(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val m = w * 0.08f
        val l = w * 0.14f
        p.style = Paint.Style.STROKE
        p.strokeWidth = w * 0.012f
        p.color = ORANGE
        p.strokeCap = Paint.Cap.ROUND
        cv.drawLine(m, m, m + l, m, p); cv.drawLine(m, m, m, m + l, p)
        cv.drawLine(w - m, m, w - m - l, m, p); cv.drawLine(w - m, m, w - m, m + l, p)
        cv.drawLine(m, h - m, m + l, h - m, p); cv.drawLine(m, h - m, m, h - m - l, p)
        cv.drawLine(w - m, h - m, w - m - l, h - m, p); cv.drawLine(w - m, h - m, w - m, h - m - l, p)
    }
}

/** Banda de perforaciones de un rollo de película. */
class Perf(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(cv: Canvas) {
        p.color = Color.argb(110, 0, 0, 0)
        val w = width.toFloat()
        val s = w * 0.55f
        var y = s * 0.7f
        while (y < height - s) {
            cv.drawRoundRect((w - s) / 2f, y, (w + s) / 2f, y + s * 1.3f, s * 0.3f, s * 0.3f, p)
            y += s * 2.2f
        }
    }
}

class MainActivity : Activity(), SurfaceHolder.Callback, Camera.PreviewCallback {

    private var camera: Camera? = null
    private lateinit var surface: SurfaceView
    private lateinit var holderBox: FrameLayout
    private lateinit var counter: TextView
    private lateinit var hint: TextView
    private lateinit var history: LinearLayout
    private lateinit var prefs: SharedPreferences
    private var surfaceReady = false
    private var scanning = true
    private var torchOn = false
    private var previewW = 640
    private var previewH = 480
    private var lastTry = 0L
    private val busy = AtomicBoolean(false)
    private val executor = Executors.newSingleThreadExecutor()
    private val reader = MultiFormatReader()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("clickqr", Context.MODE_PRIVATE)
        window.statusBarColor = BG
        window.navigationBarColor = BG
        val hints = HashMap<DecodeHintType, Any>()
        hints[DecodeHintType.POSSIBLE_FORMATS] = listOf(BarcodeFormat.QR_CODE)
        hints[DecodeHintType.TRY_HARDER] = true
        reader.setHints(hints)
        buildUi()
    }

    // ---------- interfaz ----------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun round(color: Int, r: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(r).toFloat()
        return g
    }

    private fun tv(t: String, sp: Float, color: Int = TEXT, bold: Boolean = false): TextView {
        val v = TextView(this)
        v.text = t
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        v.setTextColor(color)
        if (bold) v.typeface = Typeface.DEFAULT_BOLD
        return v
    }

    private fun lp(w: Int = -1, h: Int = -2, top: Int = 0, weight: Float = 0f): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(w, h, weight)
        p.topMargin = dp(top)
        return p
    }

    private fun buildUi() {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(12), dp(16), dp(24))

        val head = LinearLayout(this)
        head.gravity = Gravity.CENTER_VERTICAL
        head.addView(tv("Click QR", 24f, TEXT, true), lp(0, -2, 0, 1f))
        counter = tv("", 13f, ORANGE, true)
        counter.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        head.addView(counter)
        col.addView(head)

        holderBox = FrameLayout(this)
        holderBox.background = round(CARD, 18)
        holderBox.setPadding(dp(4), dp(4), dp(4), dp(4))
        surface = SurfaceView(this)
        surface.holder.addCallback(this)
        val side = resources.displayMetrics.widthPixels - dp(32) - dp(8)
        holderBox.addView(surface, FrameLayout.LayoutParams(side, side * 4 / 3))
        holderBox.addView(Corners(this), FrameLayout.LayoutParams(side, side * 4 / 3))
        surface.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_UP) {
                try { camera?.autoFocus(null) } catch (x: Exception) { }
            }
            true
        }
        col.addView(holderBox, lp(top = 14))

        hint = tv("Apunta al código QR", 15f, MUTED)
        hint.gravity = Gravity.CENTER
        col.addView(hint, lp(top = 12))

        val torch = tv("Linterna", 15f, TEXT, true)
        torch.gravity = Gravity.CENTER
        torch.background = round(EMPTY, 14)
        torch.setPadding(dp(14), dp(14), dp(14), dp(14))
        torch.setOnClickListener {
            buzz(12)
            toggleTorch()
        }
        col.addView(torch, lp(top = 12))

        col.addView(tv("ROLLO · ENLACES ESCANEADOS", 12f, MUTED, true), lp(top = 24))
        history = LinearLayout(this)
        history.orientation = LinearLayout.VERTICAL
        col.addView(history, lp(top = 8))

        val sv = ScrollView(this)
        sv.setBackgroundColor(BG)
        sv.addView(col)
        setContentView(sv)
        renderHistory()
    }

    private fun readHistory(): List<Pair<String, Int>> {
        val out = ArrayList<Pair<String, Int>>()
        try {
            val a = JSONArray(prefs.getString("hist", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out.add(Pair(o.getString("u"), o.getInt("c")))
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun addHistory(url: String) {
        val cur = readHistory().filter { it.first != url }.toMutableList()
        val color = (if (cur.isEmpty()) 0 else cur[0].second + 1) % FILM.size
        cur.add(0, Pair(url, color))
        val a = JSONArray()
        for (it in cur.take(20)) {
            val o = JSONObject()
            o.put("u", it.first)
            o.put("c", it.second)
            a.put(o)
        }
        prefs.edit().putString("hist", a.toString()).apply()
        renderHistory()
    }

    private fun renderHistory() {
        val list = readHistory()
        counter.text = "EXP " + list.size.toString().padStart(2, '0') + "/24"
        history.removeAllViews()
        if (list.isEmpty()) {
            history.addView(tv("Aún no has escaneado enlaces.", 14f, MUTED))
            return
        }
        for ((i, it) in list.withIndex()) {
            val row = LinearLayout(this)
            row.gravity = Gravity.CENTER_VERTICAL
            row.background = round(FILM[it.second % FILM.size], 14)
            row.addView(Perf(this), LinearLayout.LayoutParams(dp(14), dp(64)))
            val body = LinearLayout(this)
            body.orientation = LinearLayout.VERTICAL
            body.setPadding(dp(10), dp(10), dp(10), dp(10))
            val n = tv("EXP " + (list.size - i).toString().padStart(2, '0') + " / 24", 11f, Color.parseColor("#111111"))
            n.typeface = Typeface.MONOSPACE
            body.addView(n)
            val u = tv(it.first, 14f, Color.parseColor("#111111"), true)
            u.setSingleLine(true)
            u.ellipsize = android.text.TextUtils.TruncateAt.END
            body.addView(u)
            row.addView(body, lp(0, -2, 0, 1f))
            row.addView(Perf(this), LinearLayout.LayoutParams(dp(14), dp(64)))
            val url = it.first
            row.setOnClickListener {
                buzz(12)
                scanning = false
                confirm(url)
            }
            history.addView(row, lp(top = 10))
        }
    }

    private fun buzz(ms: Long) {
        try {
            val v = getSystemService(Vibrator::class.java)
            v?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (e: Exception) {
        }
    }

    // ---------- cámara ----------

    override fun onResume() {
        super.onResume()
        scanning = true
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            hint.text = "Falta el permiso de cámara"
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
        } else {
            hint.text = "Apunta al código QR"
            startCamera()
        }
    }

    override fun onPause() {
        super.onPause()
        stopCamera()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                hint.text = "Apunta al código QR"
                startCamera()
            } else {
                hint.text = "Sin permiso de cámara no puedo leer códigos"
            }
        }
    }

    override fun surfaceCreated(h: SurfaceHolder) {
        surfaceReady = true
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera()
    }

    override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, hh: Int) {}

    override fun surfaceDestroyed(h: SurfaceHolder) {
        surfaceReady = false
        stopCamera()
    }

    private fun pickSize(list: List<Camera.Size>): Camera.Size {
        val ok = list.filter { it.width <= 1280 && Math.abs(it.width * 3 - it.height * 4) < 8 }
        if (ok.isNotEmpty()) return ok.maxByOrNull { it.width * it.height }!!
        val any = list.filter { it.width <= 1280 }
        return (if (any.isNotEmpty()) any else list).maxByOrNull { it.width * it.height }!!
    }

    private fun startCamera() {
        if (camera != null || !surfaceReady) return
        try {
            val cam = Camera.open()
            val p = cam.parameters
            val size = pickSize(p.supportedPreviewSizes)
            p.setPreviewSize(size.width, size.height)
            if (p.supportedFocusModes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
                p.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
            }
            cam.parameters = p
            cam.setDisplayOrientation(90)
            cam.setPreviewDisplay(surface.holder)
            cam.setPreviewCallback(this)
            cam.startPreview()
            previewW = size.width
            previewH = size.height
            camera = cam
            torchOn = false
        } catch (e: Exception) {
            hint.text = "No se pudo abrir la cámara"
            try { camera?.release() } catch (x: Exception) { }
            camera = null
        }
    }

    private fun stopCamera() {
        val cam = camera ?: return
        camera = null
        try {
            cam.setPreviewCallback(null)
            cam.stopPreview()
        } catch (e: Exception) {
        }
        try {
            cam.release()
        } catch (e: Exception) {
        }
    }

    private fun toggleTorch() {
        val cam = camera ?: return
        try {
            val p = cam.parameters
            if (p.supportedFlashModes == null || !p.supportedFlashModes.contains(Camera.Parameters.FLASH_MODE_TORCH)) {
                Toast.makeText(this, "Este teléfono no tiene linterna en la cámara", Toast.LENGTH_SHORT).show()
                return
            }
            torchOn = !torchOn
            p.flashMode = if (torchOn) Camera.Parameters.FLASH_MODE_TORCH else Camera.Parameters.FLASH_MODE_OFF
            cam.parameters = p
        } catch (e: Exception) {
        }
    }

    override fun onPreviewFrame(data: ByteArray?, cam: Camera?) {
        if (data == null || !scanning || busy.get()) return
        val now = System.currentTimeMillis()
        if (now - lastTry < 120) return
        lastTry = now
        busy.set(true)
        val w = previewW
        val h = previewH
        executor.execute {
            var text: String? = null
            try {
                val src = PlanarYUVLuminanceSource(data, w, h, 0, 0, w, h, false)
                text = reader.decodeWithState(BinaryBitmap(HybridBinarizer(src))).text
            } catch (e: Exception) {
            } finally {
                reader.reset()
                busy.set(false)
            }
            if (text != null) runOnUiThread { onFound(text) }
        }
    }

    // ---------- resultado ----------

    private fun asUrl(t: String): String? {
        val s = t.trim()
        if (s.startsWith("http://", true) || s.startsWith("https://", true)) return s
        if (s.startsWith("www.", true) && !s.contains(' ')) return "https://$s"
        return null
    }

    private fun onFound(text: String) {
        if (!scanning) return
        scanning = false
        buzz(40)
        confirm(text)
    }

    private fun confirm(text: String) {
        val url = asUrl(text)
        if (url == null) {
            AlertDialog.Builder(this)
                .setTitle("No es un enlace web")
                .setMessage(text)
                .setPositiveButton("Copiar") { _, _ ->
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("QR", text))
                    Toast.makeText(this, "Copiado", Toast.LENGTH_SHORT).show()
                    scanning = true
                }
                .setNegativeButton("Cerrar") { _, _ -> scanning = true }
                .setOnCancelListener { scanning = true }
                .show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("¿Abrir este enlace?")
            .setMessage(url)
            .setPositiveButton("Abrir") { _, _ ->
                addHistory(url)
                try {
                    val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    i.addCategory(Intent.CATEGORY_BROWSABLE)
                    startActivity(i)
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(this, "No hay navegador para abrir el enlace", Toast.LENGTH_LONG).show()
                    scanning = true
                }
            }
            .setNegativeButton("Cancelar") { _, _ -> scanning = true }
            .setOnCancelListener { scanning = true }
            .show()
    }
}
