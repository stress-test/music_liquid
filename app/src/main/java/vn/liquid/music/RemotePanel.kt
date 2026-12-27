@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package vn.liquid.music

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.session.PlaybackState as PS
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.*

private val foam = Color(0xffb1fce3)
private val shell = Color(0xffffa9b5)
private val secondary = Color.White.copy(.77f)

@Composable internal fun rememberRemote(service:String): SessionRemote {
    val context = LocalContext.current
    val remote = remember(context,service) {
        SessionRemote(context, if (service==SPOTIFY_TAB) SPOTIFY_PACKAGE else YT_PACKAGE)
    }
    LifecycleStartEffect(remote) {
        remote.start()
        onStopOrDispose { remote.stop() }
    }
    return remote
}

// The only external activity in this feature is the user-initiated Android grant screen.
private fun sessionSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= 30) {
        val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(context,SessionAccess::class.java).flattenToString())
        if (runCatching { context.startActivity(detail) }.isSuccess) return
    }
    if (runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }.isFailure)
        Toast.makeText(context,"Mở Cài đặt Android và tìm Quyền truy cập thông báo.",Toast.LENGTH_LONG).show()
}

@Composable
private fun ConnectionCard(remote: SessionRemote) {
    val s = remote.state
    val badge=if(remote.shortName==SPOTIFY_TAB) foam else shell
    val context = LocalContext.current
    Glass(Modifier.fillMaxWidth(),24.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=13.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Icon(Icons.Rounded.PlayCircle,null,tint=badge,modifier=Modifier.size(29.dp))
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(remote.title,color=Color.White,fontSize=18.sp,fontWeight=FontWeight.Bold)
                    Text(when {
                        s.connected -> if (s.browsing) "Điều khiển · Thư viện và phiên" else "Điều khiển · Phiên Android"
                        !s.installed -> "Chưa có ứng dụng trên máy"
                        s.connecting -> "Đang kết nối…"
                        s.access -> "Chưa thấy phiên nhạc"
                        else -> "Chưa kết nối"
                    },color=if(s.connected) foam else secondary,fontSize=13.sp)
                }
                IconButton(onClick={ remote.start() }) {
                    Icon(Icons.Rounded.Refresh,"Kết nối lại",tint=foam)
                }
            }
            if (!s.connected) {
                Text(when {
                    !s.installed -> "Cần cài và đăng nhập ${remote.title} trên máy. Liquid không tự mở ứng dụng."
                    s.connecting -> "Đang kiểm tra quyền điều khiển do ứng dụng cung cấp."
                    !s.access -> "Android cần quyền truy cập thông báo để tìm phiên nhạc. Quyền này rộng. Liquid chỉ dùng phiên ${remote.title}, không đọc hay lưu nội dung thông báo."
                    else -> "Cần một phiên ${remote.title} đang hoạt động. Nếu chưa có, hãy phát một bài trong ${remote.title} trước khi quay lại Liquid."
                }, color=secondary,fontSize=14.sp,lineHeight=20.sp,modifier=Modifier.padding(top=6.dp))
                if (s.installed && !s.connecting && !s.access) {
                    Button(onClick={ sessionSettings(context) },modifier=Modifier.fillMaxWidth().padding(top=8.dp)) {
                        Text("Mở quyền trong Cài đặt")
                    }
                }
            } else if (!s.canSearch) {
                Text("Phiên chưa cho phát theo từ khóa. Bạn có thể chọn bài trong hàng đợi nếu được hỗ trợ.",
                    fontSize=13.sp,lineHeight=18.sp,color=secondary)
            }
        }
    }
}

@Composable
internal fun RemotePanel(remote: SessionRemote, query: String, inset: Dp, alternative:(String)->Unit) {
    val s = remote.state
    val term = query.trim().take(200)
    val link = remember(remote,term) { remote.trackUri(term) }
    val invalid = (term.contains("://") || term.startsWith("spotify:")) && link == null
    val focus = LocalFocusManager.current
    val queue = remember(s.queue,term) { s.queue.filter { it.matches(term) } }
    var chart by remember { mutableStateOf<List<ChartSong>>(emptyList()) }
    var attempt by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    val list = rememberLazyListState()
    LaunchedEffect(attempt) {
        loading = true
        try {
            chart = withContext(Dispatchers.IO) {
                vietnamChart(attempt>0).sortedWith(compareByDescending<ChartSong> { it.day }.thenBy { it.rank })
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { /* Queue and transport search work without the discovery feed. */ }
        finally { loading=false }
    }
    val matches = remember(chart,term) { chart.filter { Pick(it.title,it.artist).matches(term) } }
    LaunchedEffect(term,s.browsing) {
        remote.search("")
        list.scrollToItem(0)
        if (s.browsing && term.isNotEmpty() && !invalid && link == null) {
            delay(420)
            remote.search(term)
        }
    }
    val request: (Pick) -> Unit = { song -> focus.clearFocus(); remote.play(song) }
    val ready = s.connected && !remote.busy
    LazyColumn(Modifier.fillMaxSize(), state=list, contentPadding=PaddingValues(bottom=inset+14.dp),
        verticalArrangement=Arrangement.spacedBy(7.dp)) {
        item("device") { ConnectionCard(remote) }
        if (link==null && !invalid) item("other-sources") {
            OutlinedButton(onClick={focus.clearFocus(); alternative(term)},
                modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {
                Icon(Icons.Rounded.ManageSearch,null)
                Spacer(Modifier.width(8.dp))
                Text(if(term.isBlank()) "Nghe từ nguồn khác" else "Tìm bản phát trong Liquid")
            }
        }
        if (term.isNotEmpty()) item("query") {
            if (invalid) Text("Dán liên kết bài hát ${remote.title} hoặc nhập tên bài.",color=shell)
            else Button(onClick={ request(Pick(term,uri=link)) }, modifier=Modifier.fillMaxWidth().heightIn(min=50.dp),
                enabled=ready && s.canSelect(Pick(term,uri=link))) {
                Icon(Icons.Rounded.PlayArrow,null)
                Spacer(Modifier.width(6.dp))
                Text(if (link == null) "Tìm và phát trên ${remote.title}" else "Phát liên kết qua phiên nhạc")
            }
        }
        if (remote.looking) item("lookup") { LinearProgressIndicator(Modifier.fillMaxWidth(),color=foam) }
        if (remote.results.isNotEmpty()) {
            item("library") { RemoteHeading("Kết quả từ ${remote.title}") }
            items(remote.results) { pick -> SongChoice(pick,ready && s.canSelect(pick),request) }
        }
        if (queue.isNotEmpty()) {
            item("queue") { RemoteHeading("Hàng đợi ${remote.title} · ${queue.size}") }
            items(queue) { pick -> SongChoice(pick,ready && s.canSelect(pick),request,active=pick.queueId==s.current?.queueId) }
        }
        if (link == null && !invalid) {
            item("suggestions") {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        RemoteHeading(if(term.isBlank()) "Mới trong Top 100 VN" else "Gợi ý từ Top 100 VN")
                        Text("Apple Music · Theo ngày phát hành",color=secondary,fontSize=12.sp)
                    }
                    IconButton(onClick={ attempt++ }, enabled=!loading) {
                        Icon(Icons.Rounded.Refresh,"Làm mới gợi ý",tint=foam)
                    }
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(),color=foam)
                if (!loading && matches.isEmpty()) Text(if(chart.isEmpty()) "Chưa tải được gợi ý."
                    else "Không có bài khớp trong bảng xếp hạng.",color=secondary,fontSize=14.sp)
            }
            items(matches) { chartSong ->
                val pick=Pick(chartSong.title,chartSong.artist)
                val supported=ready && s.canSelect(pick)
                SongChoice(pick, supported,request, day=chartSong.day, alternative={ alternative(pick.title) })
            }
        }
    }
}

@Composable private fun RemoteHeading(text: String) {
    Text(text,Modifier.padding(top=8.dp),fontSize=18.sp,fontWeight=FontWeight.Bold,color=Color.White)
}

@Composable private fun SongChoice(song: Pick, ready: Boolean, request: (Pick)->Unit,
    active: Boolean=false, day: String?=null, alternative:(()->Unit)?=null) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp))
        .background(if (active) foam.copy(.14f) else Color.White.copy(.062f))
        .clickable(enabled=ready || alternative!=null,role=Role.Button,
            onClickLabel=if(ready) "Yêu cầu ứng dụng nhạc phát" else "Tìm bản thu trên nguồn khác") {
            if (ready) request(song) else alternative?.invoke()
        }
        .padding(horizontal=12.dp,vertical=11.dp),verticalAlignment=Alignment.CenterVertically) {
        if (day != null) {
            Column(Modifier.width(49.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Text(day.takeLast(2),color=foam,fontSize=19.sp,fontWeight=FontWeight.Bold)
                Text(day.substring(5,7)+"/"+day.substring(2,4),fontSize=11.sp,color=secondary)
            }
            Spacer(Modifier.width(9.dp))
        }
        Column(Modifier.weight(1f).padding(end=8.dp)) {
            Text(song.title,color=if(active) foam else Color.White,fontWeight=FontWeight.SemiBold,fontSize=15.sp,
                maxLines=2,overflow=TextOverflow.Ellipsis)
            if (song.artist.isNotBlank()) Text(song.artist,color=secondary,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        if (alternative!=null) IconButton(onClick=alternative) {
            Icon(Icons.Rounded.ManageSearch,"Tìm bản phát trong Liquid",tint=foam)
        }
        if (ready || alternative==null) Icon(when { !ready -> Icons.Rounded.MusicNote; active -> Icons.Rounded.GraphicEq
            else -> Icons.Rounded.PlayCircle },null,Modifier.size(27.dp),tint=if(ready) foam else secondary.copy(.43f))
    }
}

@Composable
internal fun RemoteDock(scene: DockScene, remote: SessionRemote) {
    val s = remote.state
    var sheet by remember { mutableStateOf(false) }
    if (remote.info.isNotEmpty()) {
        Text(remote.info,Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(Color(0xf21a243c)).semantics { liveRegion = LiveRegionMode.Polite }
            .padding(12.dp),fontSize=13.sp,lineHeight=18.sp,color=foam)
        Spacer(Modifier.height(6.dp))
    }
    if (!s.connected) return
    DockGlass(scene,Modifier.fillMaxWidth(),24.dp) {
        Row(Modifier.fillMaxWidth().clickable(onClickLabel="Mở điều khiển ${remote.title}") { sheet=true }
            .padding(start=13.dp,end=4.dp,top=9.dp,bottom=9.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f).labelContrast()) {
                Text(if(s.buffering) "Đang tải…" else if(s.playing) "Đang phát · ${remote.shortName}" else remote.shortName,
                    color=shell,fontSize=12.sp,fontWeight=FontWeight.SemiBold)
                Text(s.current?.title ?: "Chưa có tên bài",color=Color.White,fontSize=15.sp,
                    fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
                s.current?.artist?.takeIf { it.isNotBlank() }?.let {
                    Text(it,color=secondary,maxLines=1,fontSize=12.sp,overflow=TextOverflow.Ellipsis)
                }
            }
            RemoteButtons(remote,false)
        }
    }
    Spacer(Modifier.height(8.dp))
    if (sheet) ModalBottomSheet(onDismissRequest={sheet=false},containerColor=Color(0xff151b31)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=23.dp,vertical=12.dp),
            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Text(remote.title,color=shell,fontSize=15.sp,fontWeight=FontWeight.Bold)
            RecordSleeve(s.track,s.playing,236.dp)
            Column(Modifier.fillMaxWidth()) {
                Text(s.current?.title ?: "Chưa có tên bài",fontSize=22.sp,fontWeight=FontWeight.Bold,
                    color=Color.White,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(s.current?.artist.orEmpty(),color=secondary,fontSize=15.sp)
            }
            key(s.current) { RemoteProgress(remote) }
            Glass(Modifier.fillMaxWidth(),36.dp) {
                Row(Modifier.fillMaxWidth().padding(vertical=10.dp),
                    horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
                    RemoteButtons(remote,true)
                }
            }
            Text("Âm thanh do ${remote.title} phát",color=secondary,fontSize=13.sp)
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable private fun RemoteButtons(remote: SessionRemote, large: Boolean) {
    val s=remote.state
    IconButton(onClick={ remote.skip(false) },enabled=s.supports(PS.ACTION_SKIP_TO_PREVIOUS)) {
        Icon(Icons.Rounded.SkipPrevious,"Bài trước trên ${remote.title}",Modifier.size(if(large) 34.dp else 24.dp))
    }
    IconButton(onClick=remote::toggle,enabled=s.canToggle,
        modifier=if (large) Modifier.size(56.dp).background(foam,CircleShape) else Modifier) {
        Icon(if(s.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            if (s.playing) "Tạm dừng ${remote.title}" else "Tiếp tục ${remote.title}",
            Modifier.size(if(large) 36.dp else 29.dp),tint=if(large) Color(0xff14232b) else if (s.canToggle) foam else Color.Gray)
    }
    IconButton(onClick={ remote.skip(true) },enabled=s.supports(PS.ACTION_SKIP_TO_NEXT)) {
        Icon(Icons.Rounded.SkipNext,"Bài tiếp trên ${remote.title}",Modifier.size(if(large) 34.dp else 24.dp))
    }
}

@Composable private fun RemoteProgress(remote: SessionRemote) {
    val s = remote.state
    if (s.duration<=0L) return
    var drag by remember { mutableStateOf<Float?>(null) }
    var pos by remember { mutableLongStateOf(s.elapsed()) }
    LaunchedEffect(s) {
        do {
            pos=s.elapsed()
            delay(350)
        } while (s.playing)
    }
    val show=drag?.let { (it*s.duration).toLong() } ?: pos
    fun clock(ms: Long) = "${ms/60000}:${(ms/1000%60).toString().padStart(2,'0')}"
    Column {
        Slider(value=drag ?: (pos.toFloat()/s.duration).coerceIn(0f,1f),onValueChange={drag=it},
            enabled=s.supports(PS.ACTION_SEEK_TO), onValueChangeFinished={
                drag?.let { if(remote.state.current==s.current) remote.seek((it*s.duration).toLong()) }
                drag=null
            },modifier=Modifier.semantics { contentDescription="Tua ${remote.title}" })
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Text(clock(show),color=secondary)
            Text(clock(s.duration),color=secondary)
        }
    }
}
