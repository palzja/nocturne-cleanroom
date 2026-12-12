package id.nocturne.music.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

/**
 * Anonymous YouTube Music catalogue access through the web InnerTube endpoints.
 * Search and browse only; stream URLs are resolved separately by InnerTubeX.
 */
object YouTubeCatalog {
    private const val TAG = "NocturneCatalog"
    private const val API_KEY = "AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX30"
    private const val CLIENT_VERSION = "1.20250101.01.00"
    private const val ORIGIN = "https://music.youtube.com"
    private const val BROWSER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    private const val SONGS_FILTER = "EgWKAQIIAWoKEAoQAxAEEAkQBQ%3D%3D"

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    @Volatile
    private var visitorData: String? = null

    fun init(@Suppress("UNUSED_PARAMETER") context: Context) {
        // Kept for symmetry with the rest of the data layer; no setup is required yet.
    }

    suspend fun search(query: String, limit: Int = 30): List<Track> = withContext(Dispatchers.IO) {
        runCatching { searchBlocking(query, limit) }
            .onFailure { Log.w(TAG, "search failed: ${it.javaClass.simpleName}") }
            .getOrDefault(emptyList())
    }

    suspend fun homeSections(): List<HomeSection> = withContext(Dispatchers.IO) {
        val definitions = listOf(
            "For this hour" to "chill acoustic playlist",
            "Trending now" to "top hits 2026",
            "Indonesian picks" to "lagu indonesia populer",
            "Late night" to "lofi hip hop",
        )
        definitions.mapNotNull { (title, query) ->
            val tracks = runCatching { searchBlocking(query, 12) }.getOrDefault(emptyList())
            tracks.takeIf { it.isNotEmpty() }?.let { HomeSection(title, it) }
        }
    }

    fun ensureVisitorData(): String? = visitorData ?: runCatching { mintVisitor() }
        .getOrNull()
        ?.also { visitorData = it }

    private fun searchBlocking(query: String, limit: Int): List<Track> {
        val body = JSONObject()
            .put("query", query)
            .put("params", SONGS_FILTER)
            .put("context", contextObject())
        val request = Request.Builder()
            .url("$ORIGIN/youtubei/v1/search?prettyPrint=false&key=$API_KEY")
            .header("Origin", ORIGIN)
            .header("Referer", "$ORIGIN/")
            .header("User-Agent", BROWSER_AGENT)
            .header("X-Goog-Api-Format-Version", "1")
            .apply { visitorData?.let { header("X-Goog-Visitor-Id", it) } }
            .post(body.toString().toRequestBody(jsonType))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                Log.w(TAG, "search HTTP ${response.code}")
                return emptyList()
            }
            val payload = JSONObject(response.body?.string().orEmpty())
            learnVisitor(payload)
            return parseTracks(payload).distinctBy(Track::videoId).take(limit)
        }
    }

    private fun contextObject(): JSONObject {
        val client = JSONObject()
            .put("clientName", "WEB_REMIX")
            .put("clientVersion", CLIENT_VERSION)
            .put("hl", "en")
            .put("gl", "US")
        visitorData?.let { client.put("visitorData", it) }
        return JSONObject().put("client", client)
    }

    private fun mintVisitor(): String? {
        val body = JSONObject().put(
            "context",
            JSONObject().put(
                "client",
                JSONObject()
                    .put("clientName", "WEB")
                    .put("clientVersion", "2.20260114.08.00")
                    .put("hl", "en")
                    .put("gl", "US"),
            ),
        )
        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false")
            .header("User-Agent", BROWSER_AGENT)
            .post(body.toString().toRequestBody(jsonType))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val payload = JSONObject(response.body?.string().orEmpty())
            return payload.optJSONObject("responseContext")
                ?.optString("visitorData")
                ?.takeIf(String::isNotBlank)
                ?.let { URLDecoder.decode(it, "UTF-8") }
        }
    }

    private fun learnVisitor(payload: JSONObject) {
        val token = payload.optJSONObject("responseContext")?.optString("visitorData").orEmpty()
        if (token.isNotBlank()) visitorData = URLDecoder.decode(token, "UTF-8")
    }
}

private val DURATION = Regex("""^\d{1,2}(:\d{2}){1,2}$""")
private val TYPE_LABELS = setOf("Song", "Video", "Episode")
private val COUNT_TEXT = Regex("^[\\d.,]+[KMB]? (?:plays|views)$")
private const val ALBUM_PAGE = "MUSIC_PAGE_TYPE_ALBUM"

private fun walkJson(node: Any?, visit: (JSONObject) -> Unit) {
    when (node) {
        is JSONObject -> {
            visit(node)
            node.keys().forEach { walkJson(node.opt(it), visit) }
        }
        is JSONArray -> for (index in 0 until node.length()) walkJson(node.opt(index), visit)
    }
}

private fun parseTracks(response: JSONObject): List<Track> {
    val tracks = ArrayList<Track>()
    walkJson(response) { node ->
        node.optJSONObject("musicResponsiveListItemRenderer")?.let(::parseTrack)?.let(tracks::add)
    }
    return tracks
}

private fun parseTrack(renderer: JSONObject): Track? {
    val flex = renderer.optJSONArray("flexColumns") ?: return null
    val titleRun = runsOf(flex.optJSONObject(0))?.optJSONObject(0) ?: return null
    val title = titleRun.optString("text").takeIf(String::isNotBlank) ?: return null
    val videoId = titleRun.optJSONObject("navigationEndpoint")
        ?.optJSONObject("watchEndpoint")?.optString("videoId")?.takeIf(String::isNotBlank)
        ?: renderer.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf(String::isNotBlank)
        ?: return null

    val groups = ArrayList<List<JSONObject>>()
    for (column in 1 until flex.length()) {
        val runs = runsOf(flex.optJSONObject(column)) ?: continue
        var current = ArrayList<JSONObject>()
        for (index in 0 until runs.length()) {
            val run = runs.optJSONObject(index) ?: continue
            if (run.optString("text") == " • ") {
                if (current.isNotEmpty()) groups += current
                current = ArrayList()
            } else {
                current += run
            }
        }
        if (current.isNotEmpty()) groups += current
    }
    val texts = groups.map { group -> group.joinToString("") { it.optString("text") }.trim() }
    val fixed = renderer.optJSONArray("fixedColumns")?.optJSONObject(0)
        ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")?.optJSONObject("text")
        ?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
    val duration = texts.lastOrNull { DURATION.matches(it) } ?: fixed?.takeIf { DURATION.matches(it) }
    val albumIndex = groups.indexOfFirst { group -> group.any { pageType(it) == ALBUM_PAGE } }
    val rest = texts.withIndex().filter { (index, text) ->
        text.isNotBlank() && !DURATION.matches(text) && index != albumIndex &&
            !(index == 0 && text in TYPE_LABELS) && !COUNT_TEXT.matches(text)
    }
    val artist = rest.firstOrNull()?.value.orEmpty()
    val album = if (albumIndex >= 0) texts[albumIndex] else ""
    val thumbnails = renderer.optJSONObject("thumbnail")
        ?.optJSONObject("musicThumbnailRenderer")
        ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
    val image = thumbnails?.optJSONObject(thumbnails.length() - 1)?.optString("url")
    return Track(
        videoId = videoId,
        title = title,
        artist = artist,
        album = album,
        durationMs = duration?.let(::durationMs) ?: 0L,
        artworkUrl = image?.takeIf(String::isNotBlank) ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
    )
}

private fun runsOf(column: JSONObject?): JSONArray? =
    column?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
        ?.optJSONObject("text")?.optJSONArray("runs")

private fun pageType(run: JSONObject): String? = run.optJSONObject("navigationEndpoint")
    ?.optJSONObject("browseEndpoint")
    ?.optJSONObject("browseEndpointContextSupportedConfigs")
    ?.optJSONObject("browseEndpointContextMusicConfig")
    ?.optString("pageType")

private fun durationMs(text: String): Long =
    text.split(':').fold(0L) { total, part -> total * 60 + (part.toLongOrNull() ?: 0L) } * 1000L
