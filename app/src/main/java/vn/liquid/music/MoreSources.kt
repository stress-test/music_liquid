package vn.liquid.music

import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.time.Instant
import java.time.ZoneId

internal const val ALL_MUSIC = "Tất cả"
internal const val HEAR = "HearThis"
internal const val OPEN_AUDIO = "Open.audio"
internal const val LIVE = "Radio VN"
internal const val HEAR_API = "https://api-v2.hearthis.at/"
internal const val OPEN_API = "https://open.audio/api/v2/"
internal const val RADIO_API = "https://de1.api.radio-browser.info/json/"
private const val STATION = RADIO_API+"stations/byuuid/"
private const val UUID_PATTERN = "[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"
private val station = Regex(Regex.escape(STATION)+UUID_PATTERN+"(#hls)?")
private val hear = Regex(Regex.escape(HEAR_API)+"[a-zA-Z0-9_-]+/[a-zA-Z0-9_-]+/")
private val funk = Regex(Regex.escape(OPEN_API)+"listen/"+UUID_PATTERN+"/")
internal fun isStation(id: String) = station.matches(id)
internal fun extraSource(id: String) = when {
    id.startsWith(HEAR_API) && hear.matches(id) -> HEAR
    id.startsWith(OPEN_API) && funk.matches(id) -> OPEN_AUDIO
    id.startsWith(STATION) && isStation(id) -> LIVE
    else -> null
}
internal val Track.live get() = isStation(id)

// Never put temporary playback addresses in the saved queue. All catalog IDs
// are public HTTPS metadata addresses, except the direct Open.audio listen ID.
private object Addresses {
    private data class Entry(val url:String, val time:Long)
    private val values = linkedMapOf<String,Entry>()
    @Synchronized fun remember(id:String,url:String) {
        values[id]=Entry(url,System.nanoTime())
        if(values.size>320) values.remove(values.keys.first())
    }
    @Synchronized fun cached(id:String):String? = values[id]
        ?.takeIf { System.nanoTime()-it.time < 240_000_000_000L }?.url
    @Synchronized fun forget(id:String) { values.remove(id) }
}

internal fun invalidateAddress(id:String) = Addresses.forget(id)
private fun JSONObject.valueOf(key: String):String = if (isNull(key)) "" else optString(key).trim()
private fun JSONObject.off(key:String) = valueOf(key) in listOf("0","false")
private fun host(url:String):String? = runCatching {
    val u=URI(url)
    u.host?.lowercase()?.takeIf { u.scheme=="https" && u.userInfo==null &&
        u.port in listOf(-1,443) && u.fragment==null }
}.getOrNull()

internal fun parseHear(body:String):List<Track> {
    val rows=if(body.trimStart().startsWith("[")) JSONArray(body) else JSONArray().put(JSONObject(body))
    return (0 until rows.length()).mapNotNull { i ->
        val item=rows.optJSONObject(i) ?: return@mapNotNull null
        val id=item.valueOf("uri")
        val stream=item.valueOf("stream_url")
        val title=item.valueOf("title")
        val artist=item.optJSONObject("user")?.valueOf("username").orEmpty()
        if (!hear.matches(id) || title.isBlank() || artist.isBlank() ||
            !item.off("private") || !item.off("fan_exclusive_play") || !item.off("is_live") ||
            item.optInt("duration")<=0 ||
            host(stream) !in listOf("hearthis.app","hearthis.at") ||
            URI(stream).rawPath != "/"+id.removePrefix(HEAR_API)+"listen/") return@mapNotNull null
        val cover = item.valueOf("artwork_url").takeIf { host(it) in listOf("img.hearthis.at","img.hearthis.app") }
        val day=item.optLong("release_timestamp").takeIf { it in 1L..Instant.now().epochSecond }
            ?.let { Instant.ofEpochSecond(it).atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate().toString() }
        Addresses.remember(id,stream)
        Track(id,title,artist,null,cover,"https://hearthis.at/"+id.removePrefix(HEAR_API),day)
    }.distinctBy { it.id }
}

internal fun parseOpen(body:String):List<Track> {
    val rows=JSONObject(body).getJSONArray("results")
    return (0 until rows.length()).mapNotNull { i ->
        val item=rows.optJSONObject(i) ?: return@mapNotNull null
        val id="https://open.audio"+item.valueOf("listen_url")
        if (!funk.matches(id) || !item.optBoolean("is_playable") || item.valueOf("content_category")!="music" ||
            (item.optJSONArray("uploads")?.length() ?: 0)==0) return@mapNotNull null
        val title=item.valueOf("title")
        val artists=item.optJSONArray("artist_credit") ?: return@mapNotNull null
        val credit=(0 until artists.length()).mapNotNull { artists.optJSONObject(it)?.valueOf("credit") }
            .filter { it.isNotBlank() }.joinToString(", ")
        if (title.isBlank() || credit.isBlank()) return@mapNotNull null
        val album=item.optJSONObject("album")
        val cover=(item.optJSONObject("cover") ?: album?.optJSONObject("cover"))
            ?.optJSONObject("urls")?.valueOf("large_square_crop")?.takeIf {
                val h=host(it).orEmpty()
                h=="open.audio" || h.endsWith(".wasabisys.com")
            }
        Track(id,title,credit,null,cover,releaseDay=releaseDay(album?.valueOf("release_date").orEmpty()))
    }.distinctBy { it.id }
}

private val radioDomains=setOf("audio-lss.vov.vn","str.vov.gov.vn","play.vovgiaothong.vn",
    "ha-noi-community-radio.radiocult.fm","kcradio.asia","cdn.thhp.vn",
    "rfienvietnamien64k.ice.infomaniak.ch","replaynewsvi.ice.infomaniak.ch")
internal fun parseRadio(body:String):List<Track> {
    val rows=JSONArray(body)
    return (0 until rows.length()).mapNotNull { i ->
        val row=rows.optJSONObject(i) ?: return@mapNotNull null
        if(row.valueOf("countrycode")!="VN" || row.optInt("lastcheckok")!=1 ||
            row.optInt("ssl_error")!=0) return@mapNotNull null
        val stream=row.valueOf("url_resolved")
        val domain=host(stream) ?: return@mapNotNull null
        if (domain !in radioDomains && !Regex("stream(-[0-9]+)?[.]zeno[.]fm").matches(domain))
            return@mapNotNull null
        val hls=row.optInt("hls")==1 || URI(stream).path.endsWith(".m3u8")
        val id=STATION+row.valueOf("stationuuid")+if(hls) "#hls" else ""
        val title=row.valueOf("name")
        if (!isStation(id) || title.isBlank()) return@mapNotNull null
        Addresses.remember(id,stream)
        Track(id,title,"Radio Browser · "+if(hls) "HLS" else row.valueOf("codec").ifBlank{"Live"},null)
    }.distinctBy { it.title.lowercase() }.sortedBy {
        when {
            it.title.equals("VOV3",true) -> 0
            it.title.contains(Regex("Music|Mixed|M Radio|Community|KC Radio",RegexOption.IGNORE_CASE)) -> 1
            else -> 2
        }
    }
}

private fun stations(suffix:String):List<Track> {
    for (node in listOf("de1","at1","nl1")) {
        try {
            val rows=parseRadio(readApi("https://$node.api.radio-browser.info/json/stations/"+suffix))
            if (rows.isNotEmpty()) return rows
        } catch (_:Exception) { /* Try the next directory mirror. */ }
    }
    throw IOException("Không có đài khả dụng")
}

internal fun resolveExtra(id:String):String {
    val source=extraSource(id)
    if (source!=LIVE && source!=HEAR) return id
    Addresses.cached(id)?.let { return it }
    if (source==LIVE) stations("byuuid/"+id.removePrefix(STATION).substringBefore('#'))
    else parseHear(readApi(id))
    return Addresses.cached(id) ?: throw IOException("Không có luồng phát đã cấp quyền")
}

internal fun radioVietnam(term:String):List<Track> {
    val words=foldWords(term).split(" ")
    return stations("search?countrycode=VN&hidebroken=true&limit=80&order=clickcount&reverse=true")
        .filter { song -> val key=foldWords(song.title); words.all { it in key } }
}

internal fun searchOpen(term:String):List<Track> {
    val q=if(term.isBlank()) "" else "q="+encodeTerm(term)+"&"
    return parseOpen(readApi(OPEN_API+"tracks/?"+q+"playable=true&page_size=36"))
}

internal fun searchHear(term:String):List<Track> {
    val q=encodeTerm(term.ifBlank { "Vpop" })
    return parseHear(readApi(HEAR_API+"search/?type=tracks&t="+q+"&count=30"))
}

internal fun combineMatches(term:String, pages:List<List<Track>>):List<Track> {
    val songs=pages.flatten().distinctBy { it.id }
    if (term.isBlank()) return songs.sortedByDescending { it.releaseDay }
    val key=foldWords(term)
    val words=key.split(" ").filter(String::isNotBlank)
    if (words.isEmpty()) return emptyList()
    return songs.mapNotNull { row ->
        val title=foldWords(row.title)
        val artist=foldWords(row.artist)
        val all="$title $artist"
        val hits=words.count { it in all }
        if (hits*4 < words.size*3) return@mapNotNull null
        val score=when { title==key -> 5; key in title -> 4; artist==key -> 3; hits==words.size -> 2; else -> 1 }
        row to score
    }.sortedWith(compareByDescending<Pair<Track,Int>> { it.second }.thenByDescending { it.first.releaseDay })
        .take(60).map { it.first }
}
