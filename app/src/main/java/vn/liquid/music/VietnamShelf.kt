package vn.liquid.music

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import kotlin.math.absoluteValue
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
fun VietnamShelf(ui: MusicUi, engine: Engine, onExpand: () -> Unit, quick:(String)->Unit, onMore: () -> Unit) {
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
            }
            TextButton(onClick = onMore, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text("Xem tất cả", color = jadeLight, fontSize = 13.sp)
                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = jadeLight)
            }
        }
        Spacer(Modifier.height(4.dp))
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
                        Text(if (failed) "Không tải được nhạc Việt" else "Chưa có bài mới từ các nguồn",
                            color = Color.White)
                        TextButton(onClick = { attempt++ }) { Text("Thử lại", color = jadeLight) }
                    }
                }
            }
            QuickSources(quick)
        } else {
            val featured = remember(songs) {
                val unique=songs.distinctBy { it.artist.lowercase() }
                (unique+songs).distinctBy { it.id }.take(7)
            }
            val pager=rememberPagerState(pageCount={featured.size})
            HorizontalPager(state=pager,pageSpacing=12.dp,modifier=Modifier.fillMaxWidth()) { index ->
                val song=featured[index]
                val active=ui.current?.id == song.id
                ReleaseCover(song,index,active && ui.playing,Modifier.fillMaxWidth().graphicsLayer {
                    val distance=((pager.currentPage-index)+pager.currentPageOffsetFraction).absoluteValue.coerceAtMost(1f)
                    scaleY=1f-.07f*distance
                    alpha=1f-.32f*distance
                }) {
                    if(!active) engine.playOnline(songs,song)
                    else if(!ui.playing) engine.toggle()
                    onExpand()
                }
            }
            if(featured.size>1) Row(Modifier.fillMaxWidth().padding(top=12.dp),
                horizontalArrangement=Arrangement.spacedBy(5.dp,Alignment.CenterHorizontally)) {
                repeat(featured.size) { i ->
                    val active=i==pager.currentPage
                    val width by animateDpAsState(if(active) 20.dp else 5.dp,label="page")
                    Box(Modifier.width(width).height(5.dp)
                        .background(if(active) jadeLight else Color.White.copy(.30f),CircleShape))
                }
            }
            QuickSources(quick)
            if (ui.current == null && ui.tracks.isEmpty() && songs.size > 1) {
                Text("Nghe thêm", color=Color.White, fontSize=20.sp, fontWeight=FontWeight.Bold,
                    letterSpacing=(-.4).sp, modifier=Modifier.padding(top=22.dp, bottom=6.dp))
                songs.drop(1).distinctBy { it.artist }.take(6).forEach { song ->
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
    val shape=RoundedCornerShape(31.dp)
    val accent=listOf(Color(0xff559cbd),Color(0xffb75691),Color(0xff9676ff))[index%3]
    Box(modifier.heightIn(min=224.dp,max=310.dp).aspectRatio(1.31f,matchHeightConstraintsFirst=false)
        .shadow(14.dp,shape).clip(shape)
        .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.72f), Color.White.copy(.05f),
            Color.White.copy(.32f))), shape)
        .clickable(role=Role.Button,onClickLabel=if(playing) "Mở trình phát" else "Phát bài hát",onClick=open)) {
        ListWithDock(Modifier.fillMaxSize(), list={
            Box(Modifier.fillMaxSize().background(Color(0xff13233b))) {
                CoverArt(song,Modifier.fillMaxSize()) {
                    Canvas(Modifier.fillMaxSize()) {
                        val origin = Offset(size.width * .65f,size.height * .34f)
                        drawRect(Brush.radialGradient(listOf(accent,Color(0xff172140)),origin,size.width))
                        for(i in 1..24) drawCircle(Color.White.copy(.23f),size.width*.026f*i,origin,
                            style=Stroke(if(i%5==0) 3.dp.toPx() else .7.dp.toPx()))
                    }
                }
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                    0f to Color.Black.copy(.24f),.42f to Color.Transparent,1f to Color.Black.copy(.46f))))
            }
        }) { cover ->
            DockGlass(cover,Modifier.fillMaxWidth().padding(11.dp),23.dp) {
                Row(Modifier.fillMaxWidth().background(Color(0x49141929)).padding(start=15.dp,end=11.dp,top=12.dp,bottom=12.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end=10.dp)) {
                        Text(song.title,color=Color.White,fontSize=20.sp,lineHeight=23.sp,letterSpacing=(-.45).sp,
                            fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                        Spacer(Modifier.height(3.dp))
                        Text(song.artist,color=Color.White.copy(.86f),fontSize=14.sp,
                            maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    Box(Modifier.size(48.dp).background(Brush.linearGradient(listOf(Color.White,Color(0xffa5fff2))),
                        CircleShape).border(1.dp,Color.White,CircleShape),contentAlignment=Alignment.Center) {
                        Icon(if(playing) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                            if(playing) "Đang phát" else null,Modifier.size(31.dp),tint=Color(0xff101a27))
                    }
                }
            }
        }
        Row(Modifier.padding(15.dp).clip(CircleShape).background(Color.Black.copy(.49f))
            .border(.7.dp,Color.White.copy(.34f),CircleShape).padding(horizontal=11.dp,vertical=6.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Icon(Icons.Rounded.GraphicEq,null,Modifier.size(16.dp),tint=jadeLight)
            Spacer(Modifier.width(6.dp))
            Text(song.sourceName + (day?.let { "  ·  $it" } ?: ""),fontSize=12.sp,
                color=Color.White,fontWeight=FontWeight.SemiBold)
        }
    }
}
