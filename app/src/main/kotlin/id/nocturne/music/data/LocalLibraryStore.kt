package id.nocturne.music.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local-only library persistence: recently played, liked songs, and the last
 * queue snapshot. SharedPreferences is enough at this scale and keeps the
 * dependency graph (and the APK) small.
 */
class LocalLibraryStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun recentlyPlayed(): List<Track> = decode(prefs.getString(KEY_RECENT, null))

    fun liked(): List<Track> = decode(prefs.getString(KEY_LIKED, null))

    fun queueSnapshot(): List<Track> = decode(prefs.getString(KEY_QUEUE, null))

    fun recordPlayed(track: Track) {
        val updated = (listOf(track) + recentlyPlayed().filterNot { it.videoId == track.videoId })
            .take(RECENT_LIMIT)
        prefs.edit().putString(KEY_RECENT, encode(updated)).apply()
    }

    fun toggleLiked(track: Track): Boolean {
        val current = liked()
        val exists = current.any { it.videoId == track.videoId }
        val updated = if (exists) {
            current.filterNot { it.videoId == track.videoId }
        } else {
            (listOf(track) + current).take(LIKED_LIMIT)
        }
        prefs.edit().putString(KEY_LIKED, encode(updated)).apply()
        return !exists
    }

    fun saveQueue(tracks: List<Track>) {
        prefs.edit().putString(KEY_QUEUE, encode(tracks.take(QUEUE_LIMIT))).apply()
    }

    private fun encode(tracks: List<Track>): String {
        val array = JSONArray()
        tracks.forEach { track ->
            array.put(
                JSONObject()
                    .put("id", track.videoId)
                    .put("title", track.title)
                    .put("artist", track.artist)
                    .put("album", track.album)
                    .put("duration", track.durationMs)
                    .put("art", track.artworkUrl.orEmpty()),
            )
        }
        return array.toString()
    }

    private fun decode(raw: String?): List<Track> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val id = item.optString("id").takeIf(String::isNotBlank) ?: continue
                    add(
                        Track(
                            videoId = id,
                            title = item.optString("title"),
                            artist = item.optString("artist"),
                            album = item.optString("album"),
                            durationMs = item.optLong("duration"),
                            artworkUrl = item.optString("art").takeIf(String::isNotBlank),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private companion object {
        const val PREFS = "nocturne_library"
        const val KEY_RECENT = "recent"
        const val KEY_LIKED = "liked"
        const val KEY_QUEUE = "queue"
        const val RECENT_LIMIT = 50
        const val LIKED_LIMIT = 300
        const val QUEUE_LIMIT = 200
    }
}
