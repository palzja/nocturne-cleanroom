package id.nocturne.music.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.nocturne.music.data.HomeSection
import id.nocturne.music.data.Track
import id.nocturne.music.data.YouTubeCatalog
import id.nocturne.music.ui.components.TrackArtwork
import id.nocturne.music.ui.theme.Moonlight
import id.nocturne.music.ui.theme.MutedInk

private sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Ready(val sections: List<HomeSection>) : HomeUiState
    data object Empty : HomeUiState
}

@Composable
fun HomeScreen(
    onPlay: (queue: List<Track>, index: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var state by remember { mutableStateOf<HomeUiState>(HomeUiState.Loading) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(reloadKey) {
        state = HomeUiState.Loading
        val sections = YouTubeCatalog.homeSections()
        state = if (sections.isEmpty()) HomeUiState.Empty else HomeUiState.Ready(sections)
    }

    when (val current = state) {
        HomeUiState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Moonlight)
        }

        HomeUiState.Empty -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Nothing loaded yet.", color = MutedInk)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { reloadKey++ }) { Text("Try again") }
            }
        }

        is HomeUiState.Ready -> LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item { HomeHeader() }
            current.sections.forEach { section ->
                item(key = "title-${section.title}") {
                    Text(
                        text = section.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 12.dp),
                    )
                }
                item(key = "row-${section.title}") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                    ) {
                        itemsIndexed(section.tracks, key = { _, track -> "${section.title}-${track.videoId}" }) { index, track ->
                            TrackCard(
                                track = track,
                                onClick = { onPlay(section.tracks, index) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeader() {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp)) {
        Text(
            text = "Nocturne",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "A quiet place for your music.",
            style = MaterialTheme.typography.bodyMedium,
            color = MutedInk,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun TrackCard(track: Track, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(148.dp)
            .padding(end = 14.dp)
            .clickable(onClick = onClick),
    ) {
        TrackArtwork(
            url = track.artworkUrl,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            corner = 16.dp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = track.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MutedInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
