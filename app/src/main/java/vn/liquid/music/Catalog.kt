package vn.liquid.music

import android.net.Uri
import android.content.Context
import java.net.URL
import java.net.HttpURLConnection
import kotlinx.coroutines.*
import org.json.*

private fun getJson(path:String):JSONObject {
    val conn = URL("https://archive.org/$path").openConnection() as HttpURLConnection
    return try {
        conn.connectTimeout = 6500
        conn.readTimeout = 12000
        conn.inputStream.bufferedReader().use { JSONObject(it.readText()) }
    } finally { conn.disconnect() }
}

private fun tracks(id:String, artist:String, files:JSONArray) =
    (0 until files.length()).mapNotNull { i ->
        val f = files.getJSONObject(i)
        val name = f.optString("name")
        if (!name.endsWith(".mp3",true) || name.split('/').any { it==".." } ||
            f.optBoolean("private")) return@mapNotNull null
        Track("https://archive.org/download/$id/"+Uri.encode(name,"/"),
            f.optString("title").ifBlank { name.substringAfterLast('/').dropLast(4) },
            f.optString("artist").ifBlank { artist }, null)
    }

// Metadata only. Media3 opens the audio on demand after a tap.
suspend fun searchPublicDomain(context:Context, term:String):List<Track> = coroutineScope {
    val seed = context.assets.open("chopin.json").bufferedReader().use {
        tracks("musopen-chopin","Frédéric Chopin · Musopen",JSONArray(it.readText()))
    }
    val words = Regex("[\\p{L}\\p{N}]+").findAll(term).take(8).map { it.value.take(45) }.toList()
    if (words.isEmpty()) return@coroutineScope seed.take(35)
    val local = seed.filter { song -> words.all { (song.title+" "+song.artist).contains(it,true) } }
    if (local.isNotEmpty()) return@coroutineScope local.take(60)
    val license = "creativecommons.org/publicdomain/zero/1.0/"
    val q = """mediatype:audio AND (licenseurl:"https://$license" OR licenseurl:"http://$license") AND format:"VBR MP3" AND subject:music AND """ +
        words.joinToString(" AND ") { """(title:"$it" OR creator:"$it" OR subject:"$it")""" }
    val docs = getJson("advancedsearch.php?q="+Uri.encode(q)+"&fl%5B%5D=identifier&rows=5&output=json")
        .getJSONObject("response").getJSONArray("docs")
    val hits = (0 until docs.length()).map { i -> async(Dispatchers.IO) {
        val id = docs.getJSONObject(i).getString("identifier")
        if (!Regex("[A-Za-z0-9][A-Za-z0-9._-]+").matches(id)) return@async emptyList<Track>()
        try {
            val data = getJson("metadata/$id")
            val meta = data.getJSONObject("metadata")
            if (meta.optString("licenseurl").substringAfter("://") != license ||
                data.optBoolean("is_dark") || meta.optBoolean("access-restricted-item")) emptyList()
            else tracks(id,meta.optString("creator").ifBlank { meta.optString("title") },data.getJSONArray("files"))
                .sortedByDescending { t -> words.count { t.title.contains(it,true) } }.take(10)
        } catch(e:CancellationException) { throw e }
          catch(_:Exception) { null }
    } }.awaitAll()
    if (hits.isNotEmpty() && hits.all { it==null }) error("Metadata unavailable")
    hits.filterNotNull().flatten().distinctBy { it.id }
}
