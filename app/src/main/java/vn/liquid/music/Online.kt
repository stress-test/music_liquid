package vn.liquid.music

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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable
fun Online(query:String, modifier:Modifier, engine:Engine, ui:MusicUi, onExpand:()->Unit, dockInset:Dp = 0.dp) {
    val term = query.trim()
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val accent = Color(0xFFB1FCE3)
    val muted = Color.White.copy(alpha=.72f)
    var attempt by remember(term) { mutableIntStateOf(0) }
    var results by remember(term,attempt) { mutableStateOf<List<Track>?>(null) }
    var failed by remember(term,attempt) { mutableStateOf(false) }
    LaunchedEffect(term,attempt) {
        if(term.isNotEmpty() && attempt==0) delay(420)
        try {
            val found = withContext(Dispatchers.IO) { searchPublicDomain(context, term) }
            ensureActive()
            results = found
        } catch(e: CancellationException) {
            throw e
        } catch(_: Exception) {
            failed = true
        }
    }
    Column(modifier.fillMaxWidth().padding(top=12.dp)) {
        Text(if(term.isEmpty()) "Gợi ý nghe nhạc" else "Kết quả trực tuyến",
            fontWeight=FontWeight.Bold,fontSize=20.sp,color=Color.White)
        Text("Internet Archive  ·  Bản thu gắn nhãn CC0",
            color=muted,fontSize=12.sp,modifier=Modifier.padding(top=3.dp,bottom=10.dp))
        val songs = results
        if(songs.isNullOrEmpty()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=16.dp),
                horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.Center) {
                when {
                    failed -> {
                        Icon(Icons.Rounded.CloudOff,null,Modifier.size(34.dp),tint=accent)
                        Text("Không tải được danh sách nhạc",color=muted,modifier=Modifier.padding(top=10.dp))
                        TextButton(onClick={attempt++}) { Text("Thử lại",color=accent) }
                    }
                    songs==null -> {
                        CircularProgressIndicator(Modifier.size(28.dp),color=accent,strokeWidth=2.dp)
                        Text(if(term.isBlank()) "Đang tải gợi ý…" else "Đang tìm nhạc…",
                            color=muted,modifier=Modifier.padding(top=12.dp))
                    }
                    else -> {
                        Icon(Icons.Rounded.Search,null,Modifier.size(34.dp),tint=accent)
                        Text(if(term.isBlank()) "Chưa có gợi ý" else "Không tìm thấy bản thu",
                            color=Color.White,modifier=Modifier.padding(top=10.dp))
                        Text("Thử nhập tên bài hát hoặc nghệ sĩ khác.",color=muted,fontSize=13.sp)
                    }
                }
            }
        } else key(term,attempt) {
            LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=dockInset + 12.dp)) {
                itemsIndexed(songs) { index,song ->
                    val active = song.id==ui.current?.id
                    val hue = (index*47f+160f)%360f
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(if(active) accent.copy(alpha=.1f) else Color.Transparent)
                        .clickable { engine.playOnline(songs,song); onExpand() }
                        .padding(vertical=8.dp,horizontal=4.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(50.dp).clip(RoundedCornerShape(14.dp)).background(
                            Brush.linearGradient(listOf(Color.hsv(hue,.56f,.75f),Color.hsv((hue+58)%360,.67f,.37f)))),
                            contentAlignment=Alignment.Center) {
                            val art = song.art
                            if(art!=null) Image(art.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                            else Icon(Icons.Rounded.Album,null,Modifier.size(30.dp),tint=Color.White.copy(alpha=.85f))
                        }
                        Column(Modifier.weight(1f).padding(horizontal=12.dp)) {
                            Text(song.title,color=if(active) accent else Color.White,fontWeight=FontWeight.SemiBold,
                                fontSize=15.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                            Text(song.artist.ifBlank { "Chưa rõ nghệ sĩ" },color=muted,fontSize=13.sp,
                                maxLines=1,overflow=TextOverflow.Ellipsis)
                        }
                        Icon(if(active && ui.playing) Icons.Rounded.GraphicEq else Icons.Rounded.PlayCircle,
                            "Phát trực tuyến",Modifier.size(28.dp),tint=if(active) accent else muted)
                    }
                }
            }
        }
    }
}
