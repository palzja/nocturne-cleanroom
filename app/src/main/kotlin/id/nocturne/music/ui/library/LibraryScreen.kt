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

@Composable
fun LibraryScreen(
    history: List<Track>,
    onPlay: (queue: List<Track>, index: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        Text(
            text = "Library",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp),
        )
        Text(
            text = "Recently played",
            style = MaterialTheme.typography.titleMedium,
            color = MutedInk,
            modifier = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 8.dp),
        )
        if (history.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Songs you play will appear here.", color = MutedInk)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                itemsIndexed(history, key = { _, track -> track.videoId }) { index, track ->
                    TrackRow(track = track, onClick = { onPlay(history, index) })
                }
            }
        }
    }
}
