package id.nocturne.music.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.nocturne.music.data.Track
import id.nocturne.music.ui.components.TrackRow
import id.nocturne.music.ui.theme.MutedInk

private data class LibrarySection(val title: String, val tracks: List<Track>)

@Composable
fun LibraryScreen(
    recentlyPlayed: List<Track>,
    liked: List<Track>,
    activeQueue: List<Track>,
    onPlay: (queue: List<Track>, index: Int) -> Unit,
    onTrackLongPress: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sections = listOf(
        LibrarySection("Recently played", recentlyPlayed),
        LibrarySection("Liked songs", liked),
        LibrarySection("Active queue", activeQueue),
    ).filter { it.tracks.isNotEmpty() }

    Column(modifier.fillMaxSize()) {
        Text(
            text = "Library",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp),
        )
        if (sections.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Songs you play will appear here.", color = MutedInk)
            }
            return@Column
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            sections.forEach { section ->
                item(key = "header-${section.title}") {
                    Text(
                        text = section.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MutedInk,
                        modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 8.dp),
                    )
                }
                itemsIndexed(
                    section.tracks,
                    key = { _, track -> "${section.title}-${track.videoId}" },
                ) { index, track ->
                    TrackRow(
                        track = track,
                        onClick = { onPlay(section.tracks, index) },
                        onLongClick = { onTrackLongPress(track) },
                    )
                }
            }
        }
    }
}
