package id.nocturne.music.ui

import android.content.ComponentName
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import id.nocturne.music.data.Track
import id.nocturne.music.playback.PlaybackService
import id.nocturne.music.playback.PlaybackState
import id.nocturne.music.ui.components.MiniPlayer
import id.nocturne.music.ui.home.HomeScreen
import id.nocturne.music.ui.library.LibraryScreen
import id.nocturne.music.ui.player.PlayerScreen
import id.nocturne.music.ui.search.SearchScreen
import id.nocturne.music.ui.theme.BrandInk
import id.nocturne.music.ui.theme.Moonlight
import id.nocturne.music.ui.theme.MutedInk
import id.nocturne.music.ui.theme.SurfaceRaised
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val ROUTE_HOME = "home"
private const val ROUTE_LIBRARY = "library"
private const val ROUTE_SEARCH = "search"
private const val ROUTE_PLAYER = "player"

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(ROUTE_HOME, "Home", Icons.Rounded.Home),
    Tab(ROUTE_LIBRARY, "Library", Icons.Rounded.LibraryMusic),
    Tab(ROUTE_SEARCH, "Search", Icons.Rounded.Search),
)

@Composable
fun NocturneRoot() {
    var showIntro by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(1100)
        showIntro = false
    }

    val context = LocalContext.current
    var controller by remember { mutableStateOf<MediaController?>(null) }
    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { controller = it }
            },
            ContextCompat.getMainExecutor(context),
        )
        onDispose {
            controller = null
            MediaController.releaseFuture(future)
        }
    }

    var playback by remember { mutableStateOf(PlaybackState()) }
    val history = remember { mutableStateListOf<Track>() }

    LaunchedEffect(controller) {
        val active = controller ?: return@LaunchedEffect
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                playback = player.toPlaybackState(playback)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                playback = active.toPlaybackState(playback)
            }
        }
        active.addListener(listener)
        while (isActive) {
            playback = active.toPlaybackState(playback)
            playback.track?.let { track ->
                if (history.firstOrNull()?.videoId != track.videoId) {
                    history.removeAll { it.videoId == track.videoId }
                    history.add(0, track)
                }
            }
            delay(400)
        }
        active.removeListener(listener)
    }

    fun playQueue(queue: List<Track>, index: Int) {
        val active = controller ?: return
        val safeIndex = index.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
        active.setMediaItems(queue.map(Track::toMediaItem), safeIndex, 0L)
        active.prepare()
        active.play()
    }

    fun toggle() {
        val active = controller ?: return
        if (active.isPlaying) active.pause() else active.play()
    }

    if (showIntro) {
        SplashReveal()
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val playerVisible = currentRoute == ROUTE_PLAYER

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (!playerVisible) {
                Column {
                    if (playback.track != null) {
                        MiniPlayer(
                            state = playback,
                            onOpen = {
                                navController.navigate(ROUTE_PLAYER) { launchSingleTop = true }
                            },
                            onToggle = { toggle() },
                            onNext = { controller?.seekToNextMediaItem() },
                        )
                    }
                    NavigationBar(containerColor = BrandInk, tonalElevation = 0.dp) {
                        tabs.forEach { tab ->
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Moonlight,
                                    selectedTextColor = Moonlight,
                                    indicatorColor = SurfaceRaised,
                                    unselectedIconColor = MutedInk,
                                    unselectedTextColor = MutedInk,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = ROUTE_HOME,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (playerVisible) Modifier
                    else Modifier.padding(padding),
                ),
        ) {
            composable(ROUTE_HOME) {
                HomeScreen(onPlay = { queue, index -> playQueue(queue, index) })
            }
            composable(ROUTE_LIBRARY) {
                LibraryScreen(history = history, onPlay = { queue, index -> playQueue(queue, index) })
            }
            composable(ROUTE_SEARCH) {
                SearchScreen(onPlay = { queue, index -> playQueue(queue, index) })
            }
            composable(ROUTE_PLAYER) {
                PlayerScreen(
                    state = playback,
                    onBack = { navController.popBackStack() },
                    onToggle = { toggle() },
                    onNext = { controller?.seekToNextMediaItem() },
                    onPrevious = { controller?.seekToPreviousMediaItem() },
                    onSeek = { position -> controller?.seekTo(position) },
                )
            }
        }
    }
}

private fun MediaController.toPlaybackState(previous: PlaybackState): PlaybackState {
    val item = currentMediaItem
    return PlaybackState(
        track = item?.let { Track.from(it) } ?: previous.track,
        isPlaying = isPlaying,
        positionMs = currentPosition.coerceAtLeast(0L),
        durationMs = duration.takeIf { it > 0L } ?: previous.durationMs,
    )
}
