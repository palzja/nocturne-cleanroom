package id.nocturne.music.playback

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.InnerTubeLogLevel
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.PoTokenResult
import com.metrolist.innertubex.extraction.TokenProvider
import com.metrolist.innertubex.extraction.TokenProviderCapabilities
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.extraction.generateClientPlaybackNonce
import com.metrolist.innertubex.models.YouTubeLocale
import id.nocturne.music.data.YouTubeCatalog
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * YouTube stream resolution through InnerTubeX, which scores its client catalog
 * per track and solves the player cipher. The catalogue itself is read by
 * [YouTubeCatalog]; this object only turns a video id into a playable address.
 */
object InnerTubeXResolver {
    private const val TAG = "NocturneStream"
    private const val PLAYER_CONFIG_URL =
        "https://raw.githubusercontent.com/ZemerTeam/zemer-cipher/master/library/src/main/assets/player_configs.json"
    private const val EXCLUDE_MS = 10 * 60 * 1000L
    private const val MAX_CACHED = 32
    private const val MAX_KBPS = 256

    class Extracted(
        val videoId: String,
        val url: String,
        val mimeType: String,
        val headers: Map<String, String>,
        val profileId: String,
    )

    private class Store(private val prefs: SharedPreferences) : PlayerConfigRepository {
        override val enabled: Boolean = true
        override val sourceUrl: String = PLAYER_CONFIG_URL
        override val defaultSourceUrl: String = PLAYER_CONFIG_URL
        override var cachedJson: String
            get() = prefs.getString("json", null).orEmpty()
            set(value) { prefs.edit().putString("json", value).apply() }
        override var cachedAtMs: Long
            get() = prefs.getLong("cached_at_ms", 0L)
            set(value) { prefs.edit().putLong("cached_at_ms", value).apply() }
        override var cachedSourceUrl: String
            get() = prefs.getString("source_url", null).orEmpty()
            set(value) { prefs.edit().putString("source_url", value).apply() }
        override var cachedEtag: String
            get() = prefs.getString("etag", null).orEmpty()
            set(value) { prefs.edit().putString("etag", value).apply() }
    }

    private val okHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(40, TimeUnit.SECONDS)
            .build()
    }

    private val http = HttpClient(OkHttp) {
        engine { preconfigured = okHttp }
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true })
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 40_000
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 20_000
        }
        expectSuccess = false
    }

    private val logger = InnerTubeLogger { event ->
        if (event.level == InnerTubeLogLevel.DEBUG) return@InnerTubeLogger
        Log.w(TAG, "${event.tag}: ${event.message}")
    }

    private val tokenProvider = object : TokenProvider {
        override val capabilities: TokenProviderCapabilities
            get() = TokenProviderCapabilities(providers = emptySet(), usesWebView = false)

        override suspend fun getPoToken(
            videoId: String,
            visitorData: String,
            cookie: String?,
        ): PoTokenResult? = null

        override suspend fun close() = Unit
    }

    private var prefs: Store? = null
    private var playerDir: File? = null

    private val innerTube by lazy { InnerTube(http, logger = logger) }
    private val remoteStore by lazy { RemotePlayerConfigStore(http, prefsOrThrow(), logger) }
    private val cipherService by lazy { YouTubeCipherService(http, remoteStore, logger) }
    private val extractor by lazy {
        InnerTubeExtractor(
            configParser = YtConfigParserImpl(http, innerTube, remoteStore, logger),
            cipherService = cipherService,
            innerTube = innerTube,
            tokenProvider = tokenProvider,
            logger = logger,
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val minted = ConcurrentHashMap<String, Extracted>()
    private val excluded = ConcurrentHashMap<String, ConcurrentHashMap<String, Long>>()

    val ready: Boolean get() = prefs != null

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            prefs = Store(
                context.applicationContext.getSharedPreferences(
                    "innertubex_player_config",
                    Context.MODE_PRIVATE,
                ),
            )
            playerDir = File(context.applicationContext.filesDir, "innertubex_players").apply { mkdirs() }
        }
        scope.launch {
            cipherService.setPreprocessedPlayerCache(::readPlayer, ::writePlayer)
            runCatching {
                applySession()
                extractor.prewarm()
            }.onFailure { Log.w(TAG, "prewarm failed: ${it.javaClass.simpleName}") }
        }
    }

    fun headersFor(url: String): Map<String, String>? = minted[url]?.headers

    fun onRefused(url: String): String? {
        val refused = minted.remove(url) ?: return null
        excluded.getOrPut(refused.videoId) { ConcurrentHashMap() }[refused.profileId] =
            System.currentTimeMillis() + EXCLUDE_MS
        return refused.videoId
    }

    suspend fun extract(videoId: String, maxKbps: Int = MAX_KBPS): Extracted? {
        if (prefs == null) return null
        applySession()
        val stream = runCatching {
            extractor.extract(
                videoId = videoId,
                hints = ContentHints()
                    .withStreamCapabilities(allowHls = false, allowSabr = false, allowBoundedRange = true),
                excludedClients = excludedFor(videoId),
                audioQuality = if (maxKbps <= 64) AudioQuality.LOW else AudioQuality.AUTO,
                clientPlaybackNonce = generateClientPlaybackNonce(),
            )
        }.onFailure {
            Log.w(TAG, "extract $videoId failed: ${it.javaClass.simpleName}: ${it.message}")
        }.getOrNull() ?: return null

        if (stream.sabrBootstrap != null) return null
        val extracted = Extracted(
            videoId = videoId,
            url = stream.audioUrl,
            mimeType = listOfNotNull(stream.mimeType, stream.codecs?.let { "codecs=\"$it\"" })
                .joinToString("; "),
            headers = stream.headers,
            profileId = stream.profileId,
        )
        if (minted.size >= MAX_CACHED) minted.clear()
        minted[extracted.url] = extracted
        Log.d(TAG, "resolved $videoId via ${extracted.profileId}")
        return extracted
    }

    private fun applySession() {
        innerTube.cookie = null
        innerTube.visitorData = YouTubeCatalog.ensureVisitorData()
        innerTube.locale = YouTubeLocale(gl = "US", hl = "en")
    }

    private fun prefsOrThrow(): Store = checkNotNull(prefs) { "InnerTubeXResolver.init was not called" }

    private fun excludedFor(videoId: String): Set<String> {
        val entries = excluded[videoId] ?: return emptySet()
        val now = System.currentTimeMillis()
        entries.entries.removeAll { it.value <= now }
        return entries.keys.toSet()
    }

    private fun readPlayer(key: String): String? =
        playerDir?.let { File(it, key) }?.takeIf(File::isFile)?.readText()

    private fun writePlayer(key: String, value: String?) {
        val dir = playerDir ?: return
        val file = File(dir, key)
        if (value == null) {
            file.delete()
            return
        }
        val tmp = File(dir, "$key.tmp")
        tmp.writeText(value)
        tmp.renameTo(file)
    }
}
