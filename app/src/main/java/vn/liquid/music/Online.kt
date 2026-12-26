package vn.liquid.music

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private data class Hit(val title:String,val artist:String,val link:String)

private fun catalog(source:String, term:String): List<Hit> {
    val q = Uri.encode(term)
    val apple = source == "iTunes"
    val url = if (apple) "https://itunes.apple.com/search?country=VN&media=music&entity=song&limit=25&term=$q"
        else "https://api.deezer.com/search?limit=25&q=$q"
    val conn = URL(url).openConnection() as HttpURLConnection
    return try {
        conn.connectTimeout = 10000
        conn.readTimeout = 15000
        conn.useCaches = false
        val obj = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val list = obj.getJSONArray(if (apple) "results" else "data")
        (0 until list.length()).mapNotNull { i ->
            val item = list.getJSONObject(i)
            val id = item.optLong(if (apple) "trackId" else "id")
            if (id <= 0) return@mapNotNull null
            if (apple) Hit(item.optString("trackName"),item.optString("artistName"),
                item.optString("trackViewUrl").takeIf { it.startsWith("https://music.apple.com/") } ?: "https://music.apple.com/vn/song/$id")
            else Hit(item.optString("title"),item.optJSONObject("artist")?.optString("name").orEmpty(),
                "https://www.deezer.com/track/$id")
        }
    } finally { conn.disconnect() }
}

@Composable
fun Online(query:String, modifier:Modifier) {
    val context = LocalContext.current
    val term = query.trim()
    var source by remember { mutableStateOf("iTunes") }
    var retry by remember { mutableIntStateOf(0) }
    fun open(url:String) {
        try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (_:android.content.ActivityNotFoundException) {
            Toast.makeText(context,"Cần trình duyệt hoặc ứng dụng nghe nhạc",Toast.LENGTH_SHORT).show()
        }
    }
    CompositionLocalProvider(LocalContentColor provides Color.White) { Column(modifier.fillMaxWidth()) {
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf("iTunes","Deezer","Spotify","SoundCloud","YouTube Music").forEach { name ->
                FilterChip(source==name,{ source=name },{ Text(name) })
            }
        }
        key(source,term,retry) {
            var rows by remember { mutableStateOf<List<Hit>?>(null) }
            var failed by remember { mutableStateOf(false) }
            val q = Uri.encode(term)
            val external = when(source) {
                "Spotify" -> "https://open.spotify.com/search/$q"
                "SoundCloud" -> "https://soundcloud.com/search/sounds?q=$q"
                "YouTube Music" -> "https://music.youtube.com/search?q=$q"
                else -> null
            }
            if (term.length >= 2 && external == null) LaunchedEffect(Unit) {
                delay(650)
                try { rows = withContext(Dispatchers.IO) { catalog(source,term) } }
                catch (e:CancellationException) { throw e }
                catch (_:Exception) { failed = true }
            }
            val results = rows
            LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                when {
                    term.length < 2 -> item { Text("Nhập ít nhất 2 ký tự để tìm trên $source.") }
                    external != null -> item { Button({ open(external) }) { Text("Mở tìm kiếm trên $source") } }
                    failed -> item {
                        Text("Không tải được kết quả từ $source.")
                        TextButton({ retry++ }) { Text("Thử lại") }
                    }
                    results == null -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    results.isEmpty() -> item { Text("Không có kết quả trên $source.") }
                    else -> {
                        item { Text("Chọn bài để mở trên " + if(source=="iTunes") "Apple Music" else source,
                            fontSize=13.sp,color=Color(0xFFB1FCE3)) }
                        itemsIndexed(results) { i,song ->
                            Row(Modifier.fillMaxWidth().clickable { open(song.link) }.padding(vertical=10.dp),
                                verticalAlignment=Alignment.CenterVertically) {
                                Text((i+1).toString(),Modifier.width(34.dp),color=Color.LightGray)
                                Column(Modifier.weight(1f)) {
                                    Text(song.title,maxLines=2,overflow=TextOverflow.Ellipsis)
                                    Text(song.artist,fontSize=13.sp,color=Color.LightGray)
                                }
                                Icon(Icons.Rounded.OpenInNew,"Mở bài hát")
                            }
                        }
                    }
                }
            }
        }
    }
}
}
