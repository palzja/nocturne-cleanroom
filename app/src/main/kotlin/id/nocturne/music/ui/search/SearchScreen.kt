package id.nocturne.music.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import id.nocturne.music.data.Track
import id.nocturne.music.data.YouTubeCatalog
import id.nocturne.music.ui.components.TrackRow
import id.nocturne.music.ui.theme.Moonlight
import id.nocturne.music.ui.theme.MutedInk
import kotlinx.coroutines.launch

private val suggestions = listOf("Lo-fi", "Pop Indonesia", "Jazz", "Rock", "Dangdut", "Acoustic")

@Composable
fun SearchScreen(
    onPlay: (queue: List<Track>, index: Int) -> Unit,
    onTrackLongPress: (Track) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    fun dismissInput() {
        keyboard?.hide()
        focusManager.clearFocus()
    }

    fun runSearch(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        query = trimmed
        loading = true
        searched = true
        dismissInput()
        scope.launch {
            results = YouTubeCatalog.search(trimmed)
            loading = false
        }
    }

    Column(modifier.fillMaxSize()) {
        Text(
            text = "Search",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 14.dp),
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            placeholder = { Text("Songs, artists, albums") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { runSearch(query) }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Moonlight,
                unfocusedBorderColor = MutedInk.copy(alpha = 0.4f),
            ),
        )

        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Moonlight)
            }

            results.isNotEmpty() -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
            ) {
                itemsIndexed(results, key = { _, track -> track.videoId }) { index, track ->
                    TrackRow(
                        track = track,
                        onClick = {
                            dismissInput()
                            onPlay(results, index)
                        },
                        onLongClick = {
                            dismissInput()
                            onTrackLongPress(track)
                        },
                    )
                }
            }

            searched -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No songs found.", color = MutedInk)
            }

            else -> Column(Modifier.padding(top = 24.dp)) {
                Text(
                    text = "Browse",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(start = 20.dp, bottom = 10.dp),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(suggestions) { suggestion ->
                        AssistChip(
                            onClick = { runSearch(suggestion) },
                            label = { Text(suggestion) },
                        )
                    }
                }
            }
        }
    }
}
