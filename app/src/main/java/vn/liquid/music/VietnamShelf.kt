package vn.liquid.music

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val jadeLight = Color(0xffafffe1)
private val releaseFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy")

@Composable
fun VietnamShelf(ui: MusicUi, engine: Engine, onExpand: () -> Unit, onMore: () -> Unit) {
    val context = LocalContext.current.applicationContext
    var attempt by remember { mutableIntStateOf(0) }
    var results by remember { mutableStateOf<List<Track>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        failed = false
        results = null
        try {
            results = withContext(Dispatchers.IO) {
                searchNative(context, "Việt mới", "", forceRefresh = attempt > 0)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Nhạc Việt mới", color = Color.White, fontWeight = FontWeight.Bold,
                    fontSize = 23.sp, lineHeight = 27.sp, letterSpacing = (-.65).sp)
                Text("Theo ngày trên Audius", color = Color.White.copy(.72f), fontSize = 13.sp)
            }
            TextButton(onClick = onMore, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text("Xem tất cả", color = jadeLight, fontSize = 13.sp)
                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = jadeLight)
            }
        }
        Spacer(Modifier.height(12.dp))
        val songs = results
        if (songs.isNullOrEmpty()) {
            Glass(Modifier.fillMaxWidth().heightIn(min = 168.dp), 26.dp) {
                Column(Modifier.align(Alignment.Center).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!failed && songs == null) {
                        CircularProgressIndicator(Modifier.size(26.dp), color = jadeLight, strokeWidth = 2.dp)
                        Spacer(Modifier.height(10.dp))
                        Text("Đang tải nhạc Việt…", color = Color.White)
                    } else {
                        Text(if (failed) "Không tải được nhạc Việt" else "Chưa có bài mới trên Audius",
                            color = Color.White)
                        TextButton(onClick = { attempt++ }) { Text("Thử lại", color = jadeLight) }
                    }
                }
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val cardWidth = minOf(330.dp, maxWidth * .89f)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    itemsIndexed(songs.take(12), key = { _, song -> song.id }) { index, song ->
                        val active = ui.current?.id == song.id
                        ReleaseCover(song, index, active && ui.playing, Modifier.width(cardWidth)) {
                            if (!active) engine.playOnline(songs, song)
                            else if (!ui.playing) engine.toggle()
                            onExpand()
                        }
                    }
                }
            }
            if (ui.current == null && ui.tracks.isEmpty() && songs.size > 1) {
                Text("Nghe thêm", color=Color.White, fontSize=20.sp, fontWeight=FontWeight.Bold,
                    letterSpacing=(-.4).sp, modifier=Modifier.padding(top=22.dp, bottom=6.dp))
                songs.drop(1).take(5).forEach { song ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp))
                        .clickable(role=Role.Button, onClickLabel="Phát trực tuyến") {
                            engine.playOnline(songs, song)
                            onExpand()
                        }.padding(vertical=8.dp), verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(52.dp).clip(RoundedCornerShape(13.dp))
                            .background(Color.White.copy(.12f)),contentAlignment=Alignment.Center) {
                            CoverArt(song, Modifier.fillMaxSize()) { Icon(Icons.Rounded.Album,null,tint=jadeLight) }
                        }
                        Column(Modifier.weight(1f).padding(horizontal=13.dp)) {
                            Text(song.title, color=Color.White, fontSize=15.sp,fontWeight=FontWeight.SemiBold,
                                maxLines=1,overflow=TextOverflow.Ellipsis)
                            Text(song.artist, color=Color.White.copy(.74f),fontSize=13.sp,
                                maxLines=1,overflow=TextOverflow.Ellipsis)
                        }
                        Icon(Icons.Rounded.PlayCircleOutline,null,tint=jadeLight,modifier=Modifier.size(26.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseCover(song: Track, index: Int, playing: Boolean, modifier: Modifier, open: () -> Unit) {
    val day = remember(song.releaseDay) {
        song.releaseDay?.let { runCatching { LocalDate.parse(it).format(releaseFormat) }.getOrNull() }
    }
    val shape = RoundedCornerShape(28.dp)
    val accent = when (index % 3) {
        0 -> Color(0xff39a89f)
        1 -> Color(0xffc25779)
        else -> Color(0xff8467d4)
    }
    Box(modifier.clip(shape).background(Color(0xff17203b))
        .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.55f), Color.White.copy(.06f),
            Color.White.copy(.28f))), shape)
        .clickable(role = Role.Button, onClickLabel = if (playing) "Mở trình phát" else "Phát bài hát", onClick = open)) {
        Box(Modifier.matchParentSize()) { CoverArt(song, Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize()) {
                val origin = Offset(size.width * .72f, size.height * .34f)
                drawRect(Brush.radialGradient(listOf(accent, Color(0xff19223f)), origin, size.width))
                for (i in 1..24) drawCircle(Color.White.copy(.22f), size.width * .027f * i,
                    origin, style = Stroke(if (i % 5 == 0) 3.dp.toPx() else .7.dp.toPx()))
            }
        } }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(.18f), .36f to Color.Transparent,
            .72f to Color(0xb6090b17), 1f to Color(0xf5080a16))))
        Column(Modifier.fillMaxWidth().heightIn(min = 240.dp).padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.clip(CircleShape).background(Color.Black.copy(.53f))
                .border(1.dp, Color.White.copy(.23f), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).background(jadeLight, CircleShape))
                Spacer(Modifier.width(7.dp))
                Text(day ?: "Audius", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(52.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(song.title, color = Color.White, fontSize = 22.sp, lineHeight = 26.sp,
                        letterSpacing = (-.5).sp, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Text(song.artist, color = Color.White.copy(.84f), fontSize = 14.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.size(50.dp).background(if (playing) jadeLight else Color.White, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(if (playing) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                        if (playing) "Đang phát" else null, Modifier.size(30.dp), tint = Color(0xff101322))
                }
            }
        }
    }
}
