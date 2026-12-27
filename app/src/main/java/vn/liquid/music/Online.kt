package vn.liquid.music

import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd

import androidx.compose.material.icons.automirrored.rounded.Sort

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable
fun Online(source:String, query:String, modifier:Modifier, engine:Engine, ui:MusicUi, onExpand:()->Unit, dockInset:Dp = 0.dp) {
    val term = query.trim()
    val focus = LocalFocusManager.current
    var newest by remember(source,term) { mutableStateOf(false) }
    val effective = if(source=="Audius" && newest) "Việt mới" else source
    val byDate = effective=="Việt mới"
    val unified = effective==ALL_MUSIC
    val list = key(effective,term) { rememberLazyListState() }
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val accent = Color(0xFFB1FCE3)
    val muted = Color.White.copy(alpha=.72f)
    var attempt by remember(effective,term) { mutableIntStateOf(0) }
    var results by remember(effective,term,attempt) { mutableStateOf<List<Track>?>(null) }
    var failed by remember(effective,term,attempt) { mutableStateOf(false) }
    var pending by remember(effective,term,attempt) { mutableStateOf(false) }
    var offline by remember(effective,term,attempt) { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(effective,term,attempt) {
        if(term.isNotEmpty() && attempt==0) delay(420)
        try {
            if (term.contains("://")) {
                results=emptyList()
                return@LaunchedEffect
            }
            if (unified) {
                pending=true
                searchAll(context,term,attempt>0) { rows, unavailable, done ->
                    if (rows.isNotEmpty() || done) results=rows
                    offline=unavailable
                    pending=!done
                    failed=done && rows.isEmpty() && unavailable.isNotEmpty()
                }
                return@LaunchedEffect
            }
            val found = withContext(Dispatchers.IO) { searchNative(context, effective, term, forceRefresh = attempt>0) }
            ensureActive()
            results = found
        } catch(e: CancellationException) {
            throw e
        } catch(_: Exception) {
            failed = true
        }
    }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(bottom=6.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(when {
                    source==LIVE -> "Radio Việt Nam"
                    source=="Việt mới" -> "Nhạc Việt mới"
                    unified && term.isBlank() -> "Nghe ngay"
                    term.isEmpty() -> "Gợi ý nghe nhạc"
                    else -> "Kết quả trực tuyến"
                },fontWeight=FontWeight.Bold,fontSize=19.sp,color=Color.White)
                Text(when {
                    offline.isNotEmpty() -> "Chưa kết nối được "+offline.joinToString(", ")
                    unified -> "Audius · HearThis · Open.audio"
                    byDate -> if(term.isBlank()) "Audius · HearThis" else "Theo ngày trên Audius"
                    source==LIVE -> "Radio Browser · Trực tiếp"
                    source=="Archive" -> "Internet Archive  ·  Bản thu gắn nhãn CC0"
                    else -> source
                },color=muted,fontSize=12.sp)
            }
            if(source=="Audius" && term.isNotEmpty()) {
                TextButton(onClick={ focus.clearFocus(); newest=!newest }) {
                    Icon(Icons.AutoMirrored.Rounded.Sort,null,Modifier.size(18.dp),tint=accent)
                    Spacer(Modifier.width(4.dp))
                    Text(if(newest) "Liên quan" else "Mới nhất",color=accent,fontSize=13.sp)
                }
            }
            IconButton(onClick={ focus.clearFocus(); attempt++ }, enabled=failed || results!=null) {
                Icon(Icons.Rounded.Refresh,"Làm mới",tint=if(failed || results!=null) accent else muted)
            }
        }
        if (pending && !results.isNullOrEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp),color=accent)
        val rejected = if(unified && ui.error!=null) ui.current?.id else null
        val songs = if(rejected==null) results else results?.filterNot { it.id==rejected }
        if(songs.isNullOrEmpty()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top=16.dp, bottom=dockInset + 16.dp),
                horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.Center) {
                when {
                    failed -> {
                        Icon(Icons.Rounded.CloudOff,null,Modifier.size(34.dp),tint=accent)
                        Text("Không tải được danh sách nhạc",color=muted,modifier=Modifier.padding(top=10.dp))
                        TextButton(onClick={attempt++}) { Text("Thử lại",color=accent) }
                    }
                    songs==null -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth(), color=accent)
                        repeat(3) {
                            Row(Modifier.fillMaxWidth().padding(top=14.dp),verticalAlignment=Alignment.CenterVertically) {
                                Box(Modifier.size(50.dp).background(muted.copy(.12f), RoundedCornerShape(12.dp)))
                                Column(Modifier.padding(start=12.dp)) {
                                    Box(Modifier.fillMaxWidth(.72f).height(13.dp).background(muted.copy(.12f)))
                                    Spacer(Modifier.height(7.dp))
                                    Box(Modifier.fillMaxWidth(.45f).height(10.dp).background(muted.copy(.08f)))
                                }
                            }
                        }
                        Text(if(term.isBlank()) "Đang tải gợi ý…" else "Đang tìm nhạc…",
                            color=muted,modifier=Modifier.padding(top=12.dp))
                    }
                    else -> {
                        Icon(Icons.Rounded.Search,null,Modifier.size(34.dp),tint=accent)
                        Text(if(term.isBlank()) "Chưa có gợi ý" else "Không tìm thấy bản thu",
                            color=Color.White,modifier=Modifier.padding(top=10.dp))
                        Text(if (source==LIVE) "Thử tên đài khác, ví dụ VOV3." else "Thử nhập tên bài hát hoặc nghệ sĩ khác.",color=muted,fontSize=13.sp)
                    }
                }
            }
        } else key(term,attempt) {
            LazyColumn(Modifier.fillMaxSize(),state=list,contentPadding=PaddingValues(bottom=dockInset + 12.dp)) {
                itemsIndexed(songs,key={_,song -> song.id}) { index,song ->
                    val top = index==0
                    val active = song.id==ui.current?.id
                    val hue = (index*47f+160f)%360f
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(if(top) Brush.linearGradient(listOf(Color(0x693A5B8A),Color(0x5955557B)))
                            else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                        .background(if(active) accent.copy(alpha=.1f) else Color.Transparent)
                        .clickable { focus.clearFocus(); if(!active) engine.playOnline(songs,song) else if(!ui.playing) engine.toggle(); onExpand() }
                        .padding(vertical=if(top) 16.dp else 8.dp,horizontal=if(top) 12.dp else 4.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(if(top) 78.dp else 50.dp).clip(RoundedCornerShape(14.dp)).background(
                            Brush.linearGradient(listOf(Color.hsv(hue,.56f,.75f),Color.hsv((hue+58)%360,.67f,.37f)))),
                            contentAlignment=Alignment.Center) {
                            CoverArt(song,Modifier.fillMaxSize()) {
                                Icon(if (song.live) Icons.Rounded.Radio else Icons.Rounded.Album,null,Modifier.size(30.dp),tint=Color.White.copy(alpha=.85f))
                            }
                        }
                        Column(Modifier.weight(1f).padding(horizontal=12.dp)) {
                            if(top || unified || byDate) Text(if(song.live) "TRỰC TIẾP" else song.sourceName,
                                color=accent,fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=1.sp)
                            Text(song.title,color=if(active) accent else Color.White,fontWeight=FontWeight.SemiBold,
                                fontSize=if(top) 18.sp else 15.sp,maxLines=if(top) 2 else 1,overflow=TextOverflow.Ellipsis)
                            Text(song.artist.ifBlank { "Chưa rõ nghệ sĩ" },color=muted,fontSize=13.sp,
                                maxLines=1,overflow=TextOverflow.Ellipsis)
                            if(byDate || unified) song.releaseDay?.takeIf { it.length==10 }?.let { day ->
                                Text("${day.takeLast(2)}/${day.substring(5,7)}/${day.take(4)}",
                                    color=accent,fontSize=12.sp)
                            }
                            if(source=="SoundCloud") SourceCredit(song)
                        }
                        Icon(if(active && ui.playing) Icons.Rounded.GraphicEq else Icons.Rounded.PlayCircle,
                            "Phát trực tuyến",Modifier.size(if(top) 32.dp else 26.dp),tint=if(active || top) accent else muted)
                        if (!active && !ui.shuffle && source!="SoundCloud" && ui.current?.let {
                                isOnlineId(it.id) && !it.id.startsWith(CLOUD) && !it.live && !song.live
                            } == true) {
                            IconButton(onClick = {
                                val ok = engine.playNext(song)
                                val toast = if (!ok) "Không thể xếp bài" else if(ui.repeat)
                                    "Đã xếp bài. Tắt lặp một bài để nghe tiếp." else "Đã xếp phát tiếp theo"
                                android.widget.Toast.makeText(context,toast,android.widget.Toast.LENGTH_SHORT).show()
                            }) { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd,"Phát tiếp theo",tint=accent) }
                        }
                    }
                }
            }
        }
    }
}
