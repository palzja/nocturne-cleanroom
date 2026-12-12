package id.nocturne.music.data

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

data class Track(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
) {
    fun toMediaItem(): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
        album.takeIf(String::isNotBlank)?.let(metadata::setAlbumTitle)
        artworkUrl?.takeIf(String::isNotBlank)?.let { metadata.setArtworkUri(Uri.parse(it)) }
        return MediaItem.Builder()
            .setUri("$STREAM_SCHEME://stream/$videoId")
            .setMediaId(videoId)
            .setMediaMetadata(metadata.build())
            .build()
    }

    companion object {
        const val STREAM_SCHEME = "nocturne"

        fun from(item: MediaItem): Track? {
            val id = item.mediaId.takeIf(String::isNotBlank) ?: return null
            val metadata = item.mediaMetadata
            return Track(
                videoId = id,
                title = metadata.title?.toString().orEmpty(),
                artist = metadata.artist?.toString().orEmpty(),
                album = metadata.albumTitle?.toString().orEmpty(),
                artworkUrl = metadata.artworkUri?.toString(),
            )
        }
    }
}

data class HomeSection(
    val title: String,
    val tracks: List<Track>,
)
