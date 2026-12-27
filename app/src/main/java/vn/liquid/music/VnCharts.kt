package vn.liquid.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val chartMint = Color(0xFFB1FCE3)
private val chartMuted = Color.White.copy(alpha=.76f)

@Composable
fun VnCharts(query:String, ui:MusicUi, engine:Engine, onExpand:()->Unit, inset:androidx.compose.ui.unit.Dp, onFind:(String)->Unit) {
    val focus = LocalFocusManager.current
    val index by produceState<LocalIndex?>(null,ui.tracks) {
        value = null
        value = withContext(Dispatchers.Default) { LocalIndex(ui.tracks) }
    }
    var attempt by remember { mutableIntStateOf(0) }
    var chart by remember { mutableStateOf(emptyList<ChartSong>()) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        loading = true
        failed = false
        try {
            chart = withContext(Dispatchers.IO) {
                vietnamChart(attempt>0).sortedWith(compareByDescending<ChartSong> { it.day }.thenBy { it.rank })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }
    val term = remember(query) { foldWords(query).trim() }
    val shown = remember(chart,term) {
        val words = term.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if(words.isEmpty()) chart else chart.filter { song ->
            val text = foldWords(song.title+" "+song.artist)
            words.all { it in text }
        }
    }
    val list = key(term) { rememberLazyListState() }
    val refresh: () -> Unit = { focus.clearFocus(); attempt++ }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(bottom=6.dp), verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Apple Music · Top 100 Việt Nam",color=Color.White,fontWeight=FontWeight.Bold,fontSize=17.sp)
                    Text("Ngày phát hành mới nhất trước",color=chartMuted,fontSize=12.sp)
                }
                IconButton(onClick=refresh,enabled=!loading) {
                    Icon(Icons.Rounded.Refresh,"Làm mới",tint=if(loading) chartMuted else chartMint)
                }
            }
            if(loading) LinearProgressIndicator(Modifier.fillMaxWidth(),color=chartMint)
            if(failed) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text(if(chart.isEmpty()) "Không tải được bảng xếp hạng." else "Chưa cập nhật được. Đang hiện dữ liệu cũ.",
                        Modifier.weight(1f),color=chartMuted,fontSize=14.sp)
                    TextButton(onClick=refresh) { Text("Thử lại",color=chartMint) }
                }
            }
            if(shown.isEmpty() && !failed) {
                Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                    Text(when {
                        loading -> "Đang tải bảng xếp hạng…"
                        chart.isEmpty() -> "Chưa có dữ liệu xếp hạng."
                        else -> "Không tìm thấy bài hát hoặc nghệ sĩ."
                    },color=chartMuted,fontSize=14.sp)
                }
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f),state=list,
                verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(bottom=inset+12.dp)) {
                items(shown,key={it.rank}) { song ->
                    val match = index?.match(song)
                    val date = remember(song.day) {
                        val d = song.day.take(10)
                        if(d.length==10 && d[4]=='-' && d[7]=='-') d.split('-').reversed().joinToString("/")
                        else d.ifBlank { "Chưa rõ ngày" }
                    }
                    Column(Modifier.fillMaxWidth().background(
                        Brush.horizontalGradient(listOf(Color(0x77333458),Color(0x66224450))),
                        RoundedCornerShape(20.dp)).padding(start=14.dp,end=10.dp,top=12.dp,bottom=2.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text("#${song.rank}",Modifier.width(48.dp),color=chartMint,
                                fontWeight=FontWeight.Bold,fontSize=16.sp)
                            Column(Modifier.weight(1f)) {
                                Text(song.title,color=Color.White,fontSize=16.sp,fontWeight=FontWeight.SemiBold,
                                    maxLines=2,overflow=TextOverflow.Ellipsis)
                                Text(song.artist,color=chartMuted,fontSize=13.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                            }
                        }
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(date,color=chartMuted,fontSize=12.sp)
                                if(match==null) Text("Chỉ tra cứu",color=chartMuted,fontSize=12.sp)
                            }
                            TextButton(onClick={
                                focus.clearFocus()
                                if(match!=null) {
                                    engine.play(match)
                                    onExpand()
                                } else onFind(song.title)
                            }) {
                                Icon(if(match!=null) Icons.Rounded.PlayArrow else Icons.Rounded.Search,
                                    null,Modifier.size(18.dp),tint=chartMint)
                                Spacer(Modifier.width(4.dp))
                                Text(if(match!=null) "Phát từ máy" else "Tìm trên Audius",color=chartMint,fontSize=13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
