package app.clickmusic

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.View
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken

class MainActivity : Activity(), IpodView.Listener {

    private class Node(val id: String, var sel: Int = 0, val arg: Int = -1)

    private lateinit var ipod: IpodView
    private lateinit var prefs: SharedPreferences
    private var controller: MediaController? = null
    private var albums: List<Album> = emptyList()
    private val stack = ArrayList<Node>()
    private var actions: List<() -> Unit> = emptyList()
    private val handler = Handler(Looper.getMainLooper())
    private var vibrator: Vibrator? = null

    private var dark = false
    private var vib = true
    private var shuffle = false
    private var lockWp = true
    private var accentIdx = 0
    private var tracksById: Map<Long, Track> = emptyMap()
    private var coverKey = -1L
    private var wpWarned = false

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) applyWallpaper()
            refreshUi()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            refreshUi()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            refreshUi()
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            updateProgress()
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("clickmusic", Context.MODE_PRIVATE)
        dark = prefs.getBoolean("dark", false)
        vib = prefs.getBoolean("vib", true)
        shuffle = prefs.getBoolean("shuffle", false)
        lockWp = prefs.getBoolean("lockwp", true)
        accentIdx = prefs.getInt("accent", 0).coerceIn(0, IpodView.ACCENTS.size - 1)

        ipod = IpodView(this)
        ipod.listener = this
        setContentView(ipod)

        vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        stack.add(Node("main"))
        refreshUi()
        ensurePermissions()
        connectController()
        handler.post(ticker)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        controller?.let {
            it.removeListener(playerListener)
            it.release()
        }
        controller = null
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (stack.size > 1) {
            stack.removeAt(stack.size - 1)
            refreshUi()
        } else {
            moveTaskToBack(true)
        }
    }

    // ---- Permisos y conexión ----

    private fun ensurePermissions() {
        val needed = ArrayList<String>()
        val audio = if (Build.VERSION.SDK_INT >= 33)
            Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        if (checkSelfPermission(audio) != PackageManager.PERMISSION_GRANTED) needed.add(audio)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) needed.add(Manifest.permission.POST_NOTIFICATIONS)
        if (needed.isEmpty()) loadLibrary() else requestPermissions(needed.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        loadLibrary()
    }

    private fun loadLibrary() {
        Thread {
            val result = Library.load(applicationContext)
            runOnUiThread {
                albums = result
                tracksById = result.flatMap { it.tracks }.associateBy { it.id }
                refreshUi()
            }
        }.start()
    }

    private fun connectController() {
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        future.addListener({
            try {
                val c = future.get()
                controller = c
                c.addListener(playerListener)
                c.shuffleModeEnabled = shuffle
                refreshUi()
            } catch (e: Exception) {
                // No se pudo conectar con el servicio.
            }
        }, ContextCompat.getMainExecutor(this))
    }

    // ---- Reproducción ----

    private fun toItem(t: Track): MediaItem =
        MediaItem.Builder()
            .setUri(t.uri)
            .setMediaId(t.id.toString())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(t.title)
                    .setArtist(t.artist)
                    .setAlbumTitle(t.album)
                    .build()
            )
            .build()

    private fun play(list: List<Track>, start: Int, shuffleOn: Boolean) {
        val c = controller
        if (c == null || list.isEmpty()) {
            toast("Reproductor no listo")
            return
        }
        c.setMediaItems(list.map { toItem(it) }, start, 0L)
        c.shuffleModeEnabled = shuffleOn
        c.prepare()
        c.play()
        push("now")
    }

    private fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    private fun applyWallpaper() {
        if (!lockWp) return
        val appCtx = applicationContext
        val d = dark
        Thread {
            val err = LockWallpaper.apply(appCtx, d)
            if (err != null && !wpWarned) {
                wpWarned = true
                runOnUiThread {
                    Toast.makeText(this, "Fondo de bloqueo: $err", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    // ---- Navegación ----

    private fun push(id: String, arg: Int = -1, sel: Int = 0) {
        stack.add(Node(id, sel, arg))
        refreshUi()
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun buzz(ms: Long) {
        if (!vib) return
        try {
            vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (e: Exception) {
            // Sin motor de vibración.
        }
    }

    private fun save() {
        prefs.edit()
            .putBoolean("dark", dark)
            .putBoolean("vib", vib)
            .putBoolean("shuffle", shuffle)
            .putBoolean("lockwp", lockWp)
            .putInt("accent", accentIdx)
            .apply()
    }

    private fun startActivitySafe(i: Intent, fail: String) {
        try {
            startActivity(i)
        } catch (e: Exception) {
            toast(fail)
        }
    }

    private fun refreshUi() {
        val n = stack[stack.size - 1]
        ipod.dark = dark
        ipod.accent = IpodView.ACCENTS[accentIdx].second
        applyBars()
        val c = controller
        ipod.playing = c?.isPlaying == true
        ipod.nowMode = false
        val list = ArrayList<IpodView.Row>()
        val acts = ArrayList<() -> Unit>()

        fun item(label: String, right: String? = null, act: () -> Unit) {
            list.add(IpodView.Row(label, right))
            acts.add(act)
        }

        when (n.id) {
            "main" -> {
                ipod.title = "Menú"
                item("Reproduciendo") {
                    if (controller?.currentMediaItem != null) push("now") else toast("Nada en reproducción")
                }
                item("Álbumes") { push("albums") }
                item("Aleatorio") {
                    val all = albums.flatMap { it.tracks }
                    play(all.shuffled(), 0, true)
                }
                item("Teléfono") {
                    startActivitySafe(Intent(Intent.ACTION_DIAL), "No se pudo abrir Teléfono")
                }
                item("Mensajes") {
                    startActivitySafe(
                        Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING),
                        "No se pudo abrir Mensajes"
                    )
                }
                item("Ajustes") { push("set") }
            }

            "albums" -> {
                ipod.title = "Álbumes"
                if (albums.isEmpty()) item("Sin música") { toast("No hay música en el equipo") }
                albums.forEachIndexed { i, a ->
                    item(a.name, a.tracks.size.toString()) { push("tracks", i) }
                }
            }

            "tracks" -> {
                val a = albums.getOrNull(n.arg)
                ipod.title = a?.name ?: "Pistas"
                val tracks = a?.tracks ?: emptyList()
                tracks.forEachIndexed { i, t ->
                    item(t.title) { play(tracks, i, shuffle) }
                }
            }

            "set" -> {
                ipod.title = "Ajustes"
                item("Modo", if (dark) "Oscuro" else "Claro") {
                    dark = !dark
                    save()
                    if (c?.isPlaying == true) applyWallpaper()
                    refreshUi()
                }
                item("Color", IpodView.ACCENTS[accentIdx].first) {
                    push("colors", -1, accentIdx)
                }
                item("Vibración", if (vib) "Sí" else "No") {
                    vib = !vib
                    save()
                    refreshUi()
                }
                item("Orden", if (shuffle) "Aleatorio" else "En orden") {
                    shuffle = !shuffle
                    controller?.shuffleModeEnabled = shuffle
                    save()
                    refreshUi()
                }
                item("Fondo de bloqueo", if (lockWp) "Sí" else "No") {
                    lockWp = !lockWp
                    save()
                    if (lockWp) {
                        if (controller?.isPlaying == true) applyWallpaper()
                    } else {
                        LockWallpaper.clear(applicationContext)
                    }
                    refreshUi()
                }
                item("Actualizar biblioteca") {
                    loadLibrary()
                    toast("Actualizando…")
                }
            }

            "colors" -> {
                ipod.title = "Color"
                IpodView.ACCENTS.forEachIndexed { i, pair ->
                    list.add(IpodView.Row(pair.first, null, pair.second))
                    acts.add {
                        accentIdx = i
                        save()
                        stack.removeAt(stack.size - 1)
                        refreshUi()
                    }
                }
            }

            "now" -> {
                ipod.title = "Reproduciendo"
                ipod.nowMode = true
                val md = c?.mediaMetadata
                ipod.nTitle = md?.title?.toString() ?: ""
                val artist = md?.artist?.toString() ?: ""
                val album = md?.albumTitle?.toString() ?: ""
                ipod.nSub = if (album.isEmpty()) artist else "$artist · $album"
                val order = if (c?.shuffleModeEnabled == true) "Aleatorio" else "En orden"
                ipod.nMode = if (c?.isPlaying == true) order else "$order · Pausa"
                updateCover(c?.currentMediaItem?.mediaId?.toLongOrNull())
                updateProgress()
            }
        }

        ipod.rows = list
        actions = acts
        ipod.selIndex = n.sel.coerceIn(0, maxOf(0, list.size - 1))
        ipod.invalidate()
    }

    private fun updateCover(trackId: Long?) {
        val tr = if (trackId != null) tracksById[trackId] else null
        if (tr == null) {
            coverKey = -1L
            ipod.cover = null
            return
        }
        if (tr.albumId == coverKey) return
        coverKey = tr.albumId
        ipod.cover = Covers.cached(tr.albumId)
        if (ipod.cover == null) {
            val key = tr.albumId
            val appCtx = applicationContext
            Thread {
                val bmp = Covers.load(appCtx, tr)
                runOnUiThread {
                    if (coverKey == key) {
                        ipod.cover = bmp
                        ipod.invalidate()
                    }
                }
            }.start()
        }
    }

    private fun applyBars() {
        window.statusBarColor = ipod.bodyTop()
        window.navigationBarColor = ipod.bodyBottom()
        var f = window.decorView.systemUiVisibility
        val light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        f = if (dark) f and light.inv() else f or light
        window.decorView.systemUiVisibility = f
    }

    private fun fmt(ms: Long): String {
        val s = (ms / 1000).toInt()
        return (s / 60).toString() + ":" + (s % 60).toString().padStart(2, '0')
    }

    private fun updateProgress() {
        val n = stack[stack.size - 1]
        if (n.id != "now") return
        val c = controller ?: return
        val dur = if (c.duration > 0) c.duration else 0L
        val pos = c.currentPosition.coerceAtLeast(0L)
        ipod.progress = if (dur > 0) pos.toFloat() / dur.toFloat() else 0f
        ipod.curText = fmt(pos)
        ipod.lenText = fmt(dur)
        ipod.invalidate()
    }

    // ---- Rueda ----

    override fun onStep(d: Int) {
        val n = stack[stack.size - 1]
        if (n.id == "now") {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                if (d > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                0
            )
            buzz(10)
            return
        }
        val last = maxOf(0, ipod.rows.size - 1)
        val next = (n.sel + d).coerceIn(0, last)
        if (next != n.sel) {
            n.sel = next
            ipod.selIndex = next
            ipod.invalidate()
            buzz(10)
        }
    }

    override fun onSelect() {
        buzz(18)
        val n = stack[stack.size - 1]
        if (n.id == "now") {
            togglePlay()
            return
        }
        actions.getOrNull(n.sel)?.invoke()
    }

    override fun onMenu() {
        buzz(18)
        if (stack.size > 1) {
            stack.removeAt(stack.size - 1)
            refreshUi()
        }
    }

    override fun onNext() {
        buzz(18)
        controller?.seekToNextMediaItem()
    }

    override fun onPrev() {
        buzz(18)
        controller?.seekToPrevious()
    }

    override fun onPlayPause() {
        buzz(18)
        togglePlay()
    }
}
