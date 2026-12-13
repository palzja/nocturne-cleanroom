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
import id.nocturne.music.data.LocalLibraryStore
import id.nocturne.music.data.Track
import id.nocturne.music.playback.PlaybackService
import id.nocturne.music.playback.PlaybackState
import id.nocturne.music.ui.components.MiniPlayer
import id.nocturne.music.ui.components.TrackActionsSheet
import id.nocturne.music.ui.home.HomeScreen
import id.nocturne.music.ui.library.LibraryScreen
import id.nocturne.music.ui.player.PlayerScreen
import id.nocturne.music.ui.queue.QueueScreen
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
private const val ROUTE_QUEUE = "queue"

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
    val libraryStore = remember(context) { LocalLibraryStore(context) }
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
    var queue by remember { mutableStateOf(libraryStore.queueSnapshot()) }
    var currentIndex by remember { mutableStateOf(0) }
    var recentTracks by remember { mutableStateOf(libraryStore.recentlyPlayed()) }
    var likedTracks by remember { mutableStateOf(libraryStore.liked()) }
    var actionTrack by remember { mutableStateOf<Track?>(null) }

    fun rebuildQueue(player: Player): List<Track> = buildList {
        for (index in 0 until player.mediaItemCount) {
            Track.from(player.getMediaItemAt(index))?.let(::add)
        }
    }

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
                val snapshot = rebuildQueue(active)
                if (snapshot.isNotEmpty()) queue = snapshot
                currentIndex = active.currentMediaItemIndex.coerceAtLeast(0)
                if (recentTracks.firstOrNull()?.videoId != track.videoId) {
                    libraryStore.recordPlayed(track)
                    recentTracks = libraryStore.recentlyPlayed()
                }
            }
            delay(400)
        }
        active.removeListener(listener)
    }

    fun playQueue(queueTracks: List<Track>, index: Int) {
        val active = controller ?: return
        if (queueTracks.isEmpty()) return
        val safeIndex = index.coerceIn(0, queueTracks.size - 1)
        active.setMediaItems(queueTracks.map(Track::toMediaItem), safeIndex, 0L)
        active.prepare()
        active.play()
        queue = queueTracks
        currentIndex = safeIndex
        libraryStore.saveQueue(queueTracks)
        libraryStore.recordPlayed(queueTracks[safeIndex])
        recentTracks = libraryStore.recentlyPlayed()
    }

    fun toggle() {
        val active = controller ?: return
        if (active.isPlaying) active.pause() else active.play()
    }

    fun saveQueueSnapshot() {
        val active = controller ?: return
        val snapshot = rebuildQueue(active)
        if (snapshot.isNotEmpty()) {
            queue = snapshot
            libraryStore.saveQueue(snapshot)
        }
    }

    fun toggleLike(track: Track) {
        libraryStore.toggleLiked(track)
        likedTracks = libraryStore.liked()
    }

    fun playNext(track: Track) {
        val active = controller ?: return
        val insertAt = (active.currentMediaItemIndex + 1)
            .coerceIn(0, active.mediaItemCount)
        active.addMediaItem(insertAt, track.toMediaItem())
        saveQueueSnapshot()
    }

    fun addToQueue(track: Track) {
        val active = controller ?: return
        active.addMediaItem(track.toMediaItem())
        saveQueueSnapshot()
    }

    if (showIntro) {
        SplashReveal()
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val fullScreenRoute = currentRoute == ROUTE_PLAYER || currentRoute == ROUTE_QUEUE

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (!fullScreenRoute) {
                Column {
                    if (playback.track != null) {
                        MiniPlayer(
                            state = playback,
                            onOpen = {
                                navController.navigate(ROUTE_PLAYER) { launchSingleTop = true }
                            },
                            onToggle = { toggle() },
                            onNext = { controller?.seekToNextMediaItem() },
                            onPrevious = { controller?.seekToPreviousMediaItem() },
                            onOpenQueue = {
                                navController.navigate(ROUTE_QUEUE) { launchSingleTop = true }
                            },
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
                    if (fullScreenRoute) Modifier
                    else Modifier.padding(padding),
                ),
        ) {
            composable(ROUTE_HOME) {
                HomeScreen(onPlay = { tracks, index -> playQueue(tracks, index) })
            }
            composable(ROUTE_LIBRARY) {
                LibraryScreen(
                    recentlyPlayed = recentTracks,
                    liked = likedTracks,
                    activeQueue = queue,
                    onPlay = { tracks, index -> playQueue(tracks, index) },
                    onTrackLongPress = { actionTrack = it },
                )
            }
            composable(ROUTE_SEARCH) {
                SearchScreen(
                    onPlay = { tracks, index -> playQueue(tracks, index) },
                    onTrackLongPress = { actionTrack = it },
                )
            }
            composable(ROUTE_PLAYER) {
                PlayerScreen(
                    state = playback,
                    onBack = { navController.popBackStack() },
                    onToggle = { toggle() },
                    onNext = { controller?.seekToNextMediaItem() },
                    onPrevious = { controller?.seekToPreviousMediaItem() },
                    onSeek = { position -> controller?.seekTo(position) },
                    onOpenQueue = {
                        navController.navigate(ROUTE_QUEUE) { launchSingleTop = true }
                    },
                )
            }
            composable(ROUTE_QUEUE) {
                QueueScreen(
                    queue = queue,
                    currentIndex = currentIndex,
                    onBack = { navController.popBackStack() },
                    onSelect = { index ->
                        controller?.seekTo(index, 0L)
                        controller?.play()
                    },
                    onTrackLongPress = { actionTrack = it },
                )
            }
        }
    }

    actionTrack?.let { track ->
        TrackActionsSheet(
            track = track,
            isLiked = likedTracks.any { it.videoId == track.videoId },
            onDismiss = { actionTrack = null },
            onToggleLike = { toggleLike(track) },
            onPlayNext = { playNext(track) },
            onAddToQueue = { addToQueue(track) },
        )
    }
}

private fun Player.toPlaybackState(previous: PlaybackState): PlaybackState {
    val item = currentMediaItem
    return PlaybackState(
        track = item?.let { Track.from(it) } ?: previous.track,
        isPlaying = isPlaying,
        positionMs = currentPosition.coerceAtLeast(0L),
        durationMs = duration.takeIf { it > 0L } ?: previous.durationMs,
    )
}
