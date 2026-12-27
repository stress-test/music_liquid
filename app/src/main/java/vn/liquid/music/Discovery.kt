package vn.liquid.music

import kotlinx.coroutines.*
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.text.Normalizer
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

private val vietnam = ZoneId.of("Asia/Ho_Chi_Minh")
private val vietLetters = Regex("[ĐđĂăƠơƯưẠ-ỹ]")
private val accents = Regex("\\p{M}+")
private val separators = Regex("[^\\p{L}\\p{N}]+")
private val vietTag = Regex("\\b(vpop|v pop|nhac viet|nhacviet|vietnamese|viet remix|vinahouse)\\b")

internal fun foldWords(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD)
    .lowercase().replace('đ','d').replace(accents,"").replace(separators," ").trim()

private fun canonical(text: String) = Normalizer.normalize(text.trim(), Normalizer.Form.NFC).lowercase()

internal fun releaseDay(raw: String, today: LocalDate = LocalDate.now(vietnam)): String? {
    if (raw.length < 10) return null
    return try {
        val day = if (raw.length == 10) LocalDate.parse(raw)
            else OffsetDateTime.parse(raw).atZoneSameInstant(vietnam).toLocalDate()
        day.takeUnless { it.isAfter(today) }?.toString()
    } catch (_: DateTimeParseException) { null }
}

internal fun vietnameseSong(title: String, row: JSONObject): Boolean {
    if (row.optInt("duration") !in 45..900) return false
    val genre = row.optString("genre").lowercase()
    if ("podcast" in genre || "audiobook" in genre) return false
    return vietLetters.containsMatchIn(canonical(title)) ||
        vietTag.containsMatchIn(foldWords("$title " + row.optString("tags")))
}

internal fun orderFeed(tracks: List<Track>, term: String): List<Track> {
    val words = foldWords(term).split(' ').filter(String::isNotBlank)
    val counts = mutableMapOf<String,Int>()
    return tracks.asSequence().filter { it.releaseDay != null }.sortedByDescending { it.releaseDay }
        .distinctBy { it.id }.distinctBy { canonical(it.artist) to canonical(it.title) }
        .filter { track ->
            if (words.isNotEmpty()) {
                val key = foldWords(track.title + " " + track.artist)
                words.all { it in key }
            } else {
                val artist = canonical(track.artist)
                val n = counts.getOrDefault(artist, 0) + 1
                counts[artist] = n
                n <= 3
            }
        }.take(60).toList()
}

// Merge independent metadata lookups. No stream is opened by browsing or refreshing.
internal suspend fun latestVietnam(term: String): List<Track> = coroutineScope {
    val queries = if (term.isBlank()) listOf("Vietnamese","Nhạc Việt","Vpop","remix Việt").map { it to true }
        else listOf(term to true, term to false)
    val community = if (term.isEmpty()) async(Dispatchers.IO) {
        try { searchHear("Vpop").filter { vietLetters.containsMatchIn(canonical(it.title)) } }
        catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { null }
    } else null
    val pages = queries.map { (text, recent) ->
        async(Dispatchers.IO) {
            val sort = if (recent) "&sort_method=recent" else ""
            try {
                parseAudius(readApi(AUDIO+"search?query="+encodeTerm(text)+sort+"&limit=50&app_name=LiquidMusic"),
                    discover = term.isBlank())
            } catch (_: IOException) { null }
              catch (_: JSONException) { null }
        }
    }.awaitAll().filterNotNull()
    val others=community?.await()
    if (pages.isEmpty() && others==null) throw IOException("No catalog response")
    orderFeed(pages.flatten()+others.orEmpty(),term)
}

data class ChartSong(val title: String, val artist: String, val day: String, val rank: Int)

internal fun parseChart(body: String): List<ChartSong> {
    val rows = JSONObject(body).getJSONObject("feed").getJSONArray("results")
    return (0 until minOf(100, rows.length())).mapNotNull { i ->
        val song = rows.optJSONObject(i) ?: return@mapNotNull null
        if (song.isNull("name") || song.isNull("artistName")) return@mapNotNull null
        val title = song.optString("name").trim()
        val artist = song.optString("artistName").trim()
        val day = releaseDay(song.optString("releaseDate")) ?: return@mapNotNull null
        if (title.isBlank() || artist.isBlank()) null else ChartSong(title,artist,day,i+1)
    }
}

@Volatile private var lastChart: Pair<Long,List<ChartSong>>? = null

internal fun vietnamChart(refresh: Boolean): List<ChartSong> {
    val now = android.os.SystemClock.elapsedRealtime()
    lastChart?.let { if (!refresh && now-it.first < 300_000L) return it.second }
    val rows = parseChart(readApi("https://rss.marketingtools.apple.com/api/v2/vn/music/most-played/100/songs.json"))
    if (rows.isNotEmpty()) lastChart = now to rows
    return rows
}

// Keep accents and version names in matches. Two files for one credit are ambiguous.
internal class LocalIndex(tracks: List<Track>) {
    private val byCredit = tracks.filter { it.id.startsWith("content://") }
        .groupBy { canonical(it.title) to canonical(it.artist) }
    fun match(song: ChartSong): Track? = byCredit[canonical(song.title) to canonical(song.artist)]?.singleOrNull()
}
