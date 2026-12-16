package app.clickmusic

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore

data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val trackNo: Int,
    val uri: Uri
)

data class Album(
    val id: Long,
    val name: String,
    val artist: String,
    val tracks: List<Track>
)

object Library {
    /** Lee la música del dispositivo (memoria y MicroSD) y la agrupa por álbum. */
    fun load(ctx: Context): List<Album> {
        val tracks = ArrayList<Track>()
        val media = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.TRACK
        )
        try {
            ctx.contentResolver.query(
                media, projection, MediaStore.Audio.Media.IS_MUSIC + " != 0", null, null
            )?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val iAlbumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val iTrack = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                while (c.moveToNext()) {
                    val id = c.getLong(iId)
                    val uri: Uri = ContentUris.withAppendedId(media, id)
                    tracks.add(
                        Track(
                            id = id,
                            title = clean(c.getString(iTitle), "Sin título"),
                            artist = clean(c.getString(iArtist), "Artista desconocido"),
                            album = clean(c.getString(iAlbum), "Álbum desconocido"),
                            albumId = c.getLong(iAlbumId),
                            trackNo = c.getInt(iTrack),
                            uri = uri
                        )
                    )
                }
            }
        } catch (e: Exception) {
            // Sin permiso o error de lectura: biblioteca vacía.
        }

        return tracks
            .groupBy { it.albumId }
            .map { entry ->
                val list = entry.value.sortedBy { it.trackNo % 1000 }
                Album(entry.key, list[0].album, list[0].artist, list)
            }
            .sortedBy { it.name.lowercase() }
    }

    private fun clean(s: String?, fallback: String): String {
        if (s.isNullOrBlank() || s == "<unknown>") return fallback
        return s
    }
}
