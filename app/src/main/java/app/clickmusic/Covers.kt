package app.clickmusic

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size

/** Carga portadas de álbum: primero la incrustada en el archivo, luego la de Android. */
object Covers {
    private val cache = LruCache<Long, Bitmap>(6)
    private val misses = HashSet<Long>()

    @Synchronized
    fun cached(albumId: Long): Bitmap? = cache.get(albumId)

    fun load(ctx: Context, t: Track, px: Int = 320): Bitmap? {
        cached(t.albumId)?.let { return it }
        synchronized(this) { if (misses.contains(t.albumId)) return null }
        val bmp = embedded(ctx, t.uri, px) ?: fromStore(ctx, t, px)
        synchronized(this) {
            if (bmp != null) cache.put(t.albumId, bmp) else misses.add(t.albumId)
        }
        return bmp
    }

    private fun embedded(ctx: Context, uri: Uri, px: Int): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, uri)
            val bytes = r.embeddedPicture
            if (bytes == null) null else decode(bytes, px)
        } catch (e: Exception) {
            null
        } finally {
            try {
                r.release()
            } catch (e: Exception) {
                // Ignorar.
            }
        }
    }

    private fun fromStore(ctx: Context, t: Track, px: Int): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                ctx.contentResolver.loadThumbnail(t.uri, Size(px, px), null)
            } else {
                val art = ContentUris.withAppendedId(
                    Uri.parse("content://media/external/audio/albumart"), t.albumId
                )
                val bytes = ctx.contentResolver.openInputStream(art)?.use { it.readBytes() }
                if (bytes == null) null else decode(bytes, px)
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun decode(bytes: ByteArray, px: Int): Bitmap? {
        val o = BitmapFactory.Options()
        o.inJustDecodeBounds = true
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var sample = 1
        while (o.outWidth / (sample * 2) >= px && o.outHeight / (sample * 2) >= px) sample *= 2
        val o2 = BitmapFactory.Options()
        o2.inSampleSize = sample
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o2)
    }
}
