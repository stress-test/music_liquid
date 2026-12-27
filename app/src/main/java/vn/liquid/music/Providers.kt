package vn.liquid.music

import android.content.Context
import android.net.Uri
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

internal const val AUDIO = "https://api.audius.co/v1/tracks/"
internal const val CLOUD = "https://api.soundcloud.com/tracks/"
private val cloudEntry = Regex("https://api\\.soundcloud\\.com/tracks/soundcloud:tracks:[0-9]+/streams")
private val audioEntry = Regex("https://api\\.audius\\.co/v1/tracks/[A-Za-z0-9_-]+/stream")
fun isOnlineId(id: String) = extraSource(id) != null || audioEntry.matches(id) || cloudEntry.matches(id) ||
    (id.startsWith("https://archive.org/download/") && id.endsWith(".mp3",true) &&
        '?' !in id && '#' !in id && "/../" !in id)

val Track.sourceName: String get() = when {
    id.startsWith(AUDIO) -> "Audius"
    id.startsWith(CLOUD) -> "SoundCloud"
    id.startsWith("https://archive.org/") -> "Archive"
    else -> extraSource(id) ?: "Trên máy"
}

internal fun encodeTerm(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
private val api = OkHttpClient.Builder().followRedirects(false)
    .connectTimeout(10,TimeUnit.SECONDS).callTimeout(20,TimeUnit.SECONDS).build()

// This test build takes only an app-issued, short-lived access token, never a client secret.
internal object CloudSession {
    val token = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
}

internal fun readApi(url: String, token: String? = null): String {
    val request = Request.Builder().url(url).header("Accept", "application/json")
        .header("User-Agent","LiquidMusic/0.9 (Android)")
    if (token != null) {
        require(url.startsWith("https://api.soundcloud.com/"))
        request.header("Authorization","OAuth $token")
    }
    return api.newCall(request.build()).execute().use { res ->
        if (res.code == 401 && token != null) CloudSession.token.compareAndSet(token,null)
        if (!res.isSuccessful) throw IOException("Catalog HTTP ${res.code}")
        res.body?.string() ?: throw IOException("Missing response")
    }
}

private fun safeUrl(url: String): String? = runCatching {
    val u = URI(url)
    url.takeIf { u.scheme == "https" && u.host != null && u.userInfo == null &&
        u.port in listOf(-1,443) && u.host.contains('.') }
}.getOrNull()

private fun JSONObject.clean(key: String): String =
    if (isNull(key)) "" else optString(key).trim()

internal fun parseAudius(body: String, discover: Boolean = false): List<Track> {
    val rows = JSONObject(body).getJSONArray("data")
    return (0 until rows.length()).mapNotNull { i ->
        val item = rows.optJSONObject(i) ?: return@mapNotNull null
        val id = AUDIO + item.clean("id") + "/stream"
        if (!audioEntry.matches(id) || !item.optBoolean("is_streamable") ||
            !item.optBoolean("is_available", true) || item.optBoolean("is_stream_gated") ||
            item.optBoolean("is_unlisted") || item.optBoolean("is_delete") ||
            item.optBoolean("is_scheduled_release") || item.optJSONObject("access")?.optBoolean("stream") != true ||
            (item.optJSONArray("allowed_api_keys")?.length() ?: 0) != 0) return@mapNotNull null
        val user = item.optJSONObject("user") ?: return@mapNotNull null
        val name = user.clean("name").ifBlank { user.clean("handle") }
        val title = item.clean("title")
        if (title.isBlank() || name.isBlank()) return@mapNotNull null
        val cover = item.optJSONObject("artwork")?.clean("480x480")?.let(::safeUrl)
        val day = releaseDay(item.clean("release_date"))
        if (discover && (day == null || !vietnameseSong(title, item))) return@mapNotNull null
        Track(id,title,name,null,cover,releaseDay=day)
    }.distinctBy { it.id }
}

internal fun parseCloud(body: String): List<Track> {
    val rows = if (body.trimStart().startsWith("[")) JSONArray(body)
        else JSONObject(body).getJSONArray("collection")
    return (0 until rows.length()).mapNotNull { i ->
        val item = rows.optJSONObject(i) ?: return@mapNotNull null
        val id = CLOUD + item.clean("urn") + "/streams"
        val page = item.clean("permalink_url")
        val name = item.optJSONObject("user")?.clean("username").orEmpty()
        if (!cloudEntry.matches(id) || item.clean("access") != "playable" ||
            !item.optBoolean("streamable",true) || item.clean("sharing") != "public" ||
            name.isBlank() || item.clean("title").isBlank() ||
            !page.startsWith("https://soundcloud.com/") || safeUrl(page)==null) return@mapNotNull null
        Track(id,item.clean("title"),name,null,safeUrl(item.clean("artwork_url")),page)
    }.distinctBy { it.id }
}

internal fun chooseHls(body:String):String {
    val json = JSONObject(body)
    return listOf("hls_aac_160_url","hls_aac_96_url").firstNotNullOfOrNull { key ->
        safeUrl(json.clean(key))?.takeIf { URI(it).host.endsWith(".sndcdn.com") ||
            URI(it).host.endsWith(".soundcloud.com") }
    } ?: throw IOException("No permitted HLS rendition")
}

private val recent = object : LinkedHashMap<String,Pair<Long,List<Track>>>(12,.75f,true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String,Pair<Long,List<Track>>>?) = size > 10
}
suspend fun searchNative(context:Context, source:String, query:String, forceRefresh:Boolean=false):List<Track> {
    val term = query.trim().take(150)
    val key = "$source/$term"
    val now = android.os.SystemClock.elapsedRealtime()
    if (!forceRefresh && source!="SoundCloud") synchronized(recent) {
        recent[key]?.let { if(now-it.first < 90_000L) return it.second }
    }
    val q = encodeTerm(term.ifBlank { "Nhạc Việt" })
    val songs = when (source) {
        "Việt mới" -> latestVietnam(term)
        HEAR -> searchHear(term)
        OPEN_AUDIO -> searchOpen(term)
        LIVE -> radioVietnam(term)
        "Archive" -> searchPublicDomain(context,term)
        "Audius" -> parseAudius(readApi(AUDIO+"search?query=$q&limit=30&app_name=LiquidMusic"))
        "SoundCloud" -> {
            val token = CloudSession.token.value ?: throw IOException("No session")
            val rows = parseCloud(readApi("https://api.soundcloud.com/tracks?q=$q&access=playable&limit=30&linked_partitioning=true",token))
            if (token != CloudSession.token.value) throw IOException("Session changed")
            rows
        }
        else -> emptyList()
    }
    currentCoroutineContext().ensureActive()
    if(source!="SoundCloud") synchronized(recent) { recent[key] = now to songs }
    return songs
}

// Resolve only on the Media3 loader thread. The session token never travels to a CDN.
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
fun liquidMediaSourceFactory(
    context: Context,
    upstream: androidx.media3.datasource.DataSource.Factory = DefaultDataSource.Factory(context)
): DefaultMediaSourceFactory {
    val factory = ResolvingDataSource.Factory(upstream) { spec ->
        val id = spec.uri.toString()
        if (id.startsWith(HEAR_API) || id.startsWith(RADIO_API)) {
            spec.withUri(Uri.parse(resolveExtra(id)))
        } else if (!cloudEntry.matches(id)) spec else {
            val token = CloudSession.token.value ?: throw IOException("SoundCloud session required")
            val hls = try { chooseHls(readApi(id,token)) }
                catch (e:Exception) { throw IOException("SoundCloud unavailable",e) }
            if (CloudSession.token.value != token) throw IOException("Session ended")
            spec.withUri(Uri.parse(hls))
        }
    }
    return DefaultMediaSourceFactory(factory)
}

internal suspend fun searchAll(context:Context, query:String, refresh:Boolean,
    report:(List<Track>,List<String>,Boolean)->Unit) = coroutineScope {
    val term=query.trim().take(150)
    val providers = if (term.isBlank()) listOf("Việt mới",OPEN_AUDIO) else listOf("Audius",HEAR,OPEN_AUDIO)
    val pages=linkedMapOf<String,List<Track>>()
    val errors=mutableListOf<String>()
    // Concurrent I/O, but deliver the incremental results in this caller's UI context.
    providers.forEach { name ->
        launch {
            val page=try {
                withContext(Dispatchers.IO) { searchNative(context,name,term,refresh) }
            } catch (cancel:CancellationException) { throw cancel }
              catch (_:Exception) { errors.add(name); emptyList() }
            ensureActive()
            pages[name]=page
            val merged=if (term.isEmpty()) (pages["Việt mới"].orEmpty()+pages[OPEN_AUDIO].orEmpty())
                .distinctBy { it.id }.take(60)
                else combineMatches(term,pages.values.toList())
            report(merged,errors.toList(),pages.size==providers.size)
        }
    }
}
