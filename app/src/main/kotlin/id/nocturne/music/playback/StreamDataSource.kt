@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package id.nocturne.music.playback

import android.content.Context
import android.util.Log
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Turns `nocturne://stream/{videoId}` into a fresh googlevideo address just
 * before ExoPlayer opens the connection, and dresses the request with the
 * headers the minting client needs.
 */
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
class StreamDataSource(private val context: Context) : ResolvingDataSource.Resolver {

    private data class Cached(val url: String, val headers: Map<String, String>, val expiresAt: Long)

    private val cache = ConcurrentHashMap<String, Cached>()

    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val videoId = dataSpec.uri.lastPathSegment
            ?: throw IOException("Stream address has no track id")
        val cached = cache[videoId]?.takeIf { System.currentTimeMillis() < it.expiresAt }
        val resolved = cached ?: run {
            val stream = runBlocking {
                runCatching { InnerTubeXResolver.extract(videoId) }
                    .onFailure { Log.w(TAG, "resolve $videoId failed: ${it.javaClass.simpleName}: ${it.message}") }
                    .getOrNull()
            } ?: throw IOException("No playable stream for $videoId")
            Cached(stream.url, stream.headers.filterHeaders(), System.currentTimeMillis() + CACHE_MS)
                .also { cache[videoId] = it }
        }
        return dataSpec.buildUpon()
            .setUri(resolved.url)
            .setHttpRequestHeaders(resolved.headers)
            .build()
    }

    fun createFactory(): ResolvingDataSource.Factory {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(BROWSER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
        return ResolvingDataSource.Factory(DefaultDataSource.Factory(context, http), this)
    }

    private fun Map<String, String>.filterHeaders(): Map<String, String> = filterKeys { key ->
        !key.equals("User-Agent", ignoreCase = true) &&
            !key.equals("Range", ignoreCase = true) &&
            !key.equals("Accept-Encoding", ignoreCase = true)
    }

    private companion object {
        const val TAG = "NocturneStream"
        const val CACHE_MS = 8 * 60 * 1000L
        const val BROWSER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    }
}
