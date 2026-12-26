package vn.liquid.music

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import java.text.Normalizer
import java.util.Locale
import kotlin.math.sin

private val marks = Regex("\\p{M}+")
private val spaces = Regex("\\s+")

private fun searchKey(value: String): String =
    Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(marks, "").replace('đ', 'd').trim()

private data class LibraryEntry(val song: Track) {
    val title = searchKey(song.title)
    val artist = searchKey(song.artist)
}

private val mint = Color(0xFFB1FCE3)
private val faded = Color.White.copy(alpha = .74f)

@Composable private fun Sleeve(song: Track, edge: Dp) {
    Box(Modifier.size(edge).clip(RoundedCornerShape(13.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF6555AB),Color(0xFF254757)))),
        contentAlignment = Alignment.Center) {
        val bitmap = song.art
        if (bitmap != null) Image(bitmap.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale = ContentScale.Crop)
        else Icon(Icons.Rounded.MusicNote,null,tint = mint)
    }
}

@Composable private fun Caption(song: Track, modifier: Modifier) {
    Column(modifier) {
        Text(song.title.ifBlank { "Không rõ tên bài" }, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(song.artist.ifBlank { "Chưa rõ nghệ sĩ" }, color = faded, fontSize = 13.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable private fun WaveCover(empty: Boolean, action: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF29204B),Color(0xFF513C84),Color(0xFF24666B))))) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val c = Offset(w*.79f,h*.40f)
            drawCircle(Brush.radialGradient(listOf(mint.copy(.43f),Color.Transparent),c,w*.49f),w*.49f,c)
            rotate(-32f,c) {
                for (i in 0..57) {
                    val t = i/57f
                    val rx = h*(.39f-.16f*t)
                    val ry = h*(.18f+.19f*t)
                    val shift = h*(t-.5f)*.54f
                    drawOval(lerp(Color(0xFFB8FFF0), Color(0xFFF3B8FF),t).copy(alpha = .71f),
                        Offset(c.x-rx+shift,c.y-ry+h*.06f*sin(6f*t)),Size(rx*2,ry*2),
                        style=Stroke(.85.dp.toPx()))
                }
            }
            drawRect(Brush.horizontalGradient(listOf(Color(0xFF241D43),Color(0x94241D43),Color.Transparent)))
        }
        Column(Modifier.padding(22.dp)) {
            Text("L I Q U I D    /    0 1",color=mint,fontWeight=FontWeight.Bold,fontSize=11.sp)
            Spacer(Modifier.height(19.dp))
            Text(if (empty) "Nhạc của bạn.\nChất riêng." else "Giai điệu\nhôm nay", color=Color.White,
                fontWeight=FontWeight.Bold,fontSize=26.sp,lineHeight=31.sp,letterSpacing=(-.8).sp)
            Spacer(Modifier.height(20.dp))
            Button(onClick=action, colors=ButtonDefaults.buttonColors(containerColor=mint,contentColor=Color(0xFF152C32)),
                modifier=Modifier.heightIn(min=48.dp)) {
                Icon(if(empty) Icons.Rounded.Add else Icons.Rounded.PlayArrow,null, Modifier.size(20.dp))
                Spacer(Modifier.width(5.dp))
                Text(if(empty) "Thêm nhạc" else "Phát nhạc",fontWeight=FontWeight.Bold)
            }
        }
    }
}

@Composable
fun Home(ui: MusicUi, engine: Engine, onExpand: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val titles = listOf("Trang chủ","Tìm kiếm","Thư viện")
    val icons = listOf(Icons.Rounded.Home,Icons.Rounded.Search,Icons.Rounded.LibraryMusic)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        if (it.isNotEmpty()) engine.importFiles(it.distinct())
    }
    val add: () -> Unit = { picker.launch(arrayOf("audio/*")) }
    val focus = LocalFocusManager.current
    val homeState = rememberLazyListState()
    val searchState = rememberLazyListState()
    val libraryState = rememberLazyListState()
    val listState = when (tab) {
        1 -> searchState
        2 -> libraryState
        else -> homeState
    }
    val entries = remember(ui.tracks) { ui.tracks.map { LibraryEntry(it) } }
    val songs = when (tab) {
        1 -> remember(entries, query) {
            val terms = searchKey(query).split(spaces).filter { it.isNotEmpty() }
            entries.filter { entry ->
                terms.all { it in entry.title || it in entry.artist }
            }.map { it.song }
        }
        2 -> remember(entries) {
            entries.sortedWith(compareBy<LibraryEntry> { it.title }.thenBy { it.artist })
                .map { it.song }
        }
        else -> ui.tracks
    }
    // Reset only when editing the search, not when switching tabs or restoring state.
    var previousQuery by remember { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (previousQuery != query) {
            searchState.scrollToItem(0)
            previousQuery = query
        }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal=18.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(if(tab==0) "Liquid" else titles[tab],Modifier.weight(1f),fontSize=32.sp,
                fontWeight=FontWeight.Bold,letterSpacing=(-1).sp,color=Color.White)
            Glass(Modifier.size(48.dp),24.dp) {
                IconButton(onClick=add) { Icon(Icons.Rounded.Add,"Thêm nhạc",tint=Color.White) }
            }
        }
        if(tab==1) {
            Glass(Modifier.fillMaxWidth(),20.dp) {
                Row(Modifier.fillMaxWidth().heightIn(min=54.dp).padding(horizontal=14.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Search,null,tint=faded)
                    BasicTextField(query,{query=it},Modifier.weight(1f).padding(horizontal=10.dp)
                        .semantics { contentDescription = "Tìm bài hát hoặc nghệ sĩ" },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                        singleLine=true,textStyle=TextStyle(color=Color.White,fontSize=16.sp),
                        cursorBrush=SolidColor(mint),decorationBox={ field ->
                            Box {
                                if(query.isEmpty()) Text("Tên bài hát, nghệ sĩ",color=faded)
                                field()
                            }
                        })
                    if(query.isNotEmpty()) IconButton(onClick={query=""}) {
                        Icon(Icons.Rounded.Close,"Xóa tìm kiếm",tint=faded)
                    }
                }
            }
        }
        key(tab) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=listState,contentPadding=PaddingValues(vertical=10.dp)) {
                if(tab==0) item {
                    WaveCover(songs.isEmpty()) { if(songs.isEmpty()) add() else engine.play(songs.first()) }
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(top=20.dp,bottom=10.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(when(tab){1->if(query.isBlank()) "Tất cả bài hát" else "Kết quả";2->"Bài hát · A–Z";else->"Nhạc trên máy"},
                            Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=19.sp,color=Color.White)
                        Text("${songs.size} bài",color=faded,fontSize=13.sp)
                    }
                }
                if(songs.isEmpty() && tab != 0) item {
                    Column(Modifier.fillMaxWidth().padding(vertical=18.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.GraphicEq,null,Modifier.size(36.dp),tint=mint)
                        Spacer(Modifier.height(10.dp))
                        Text(if(ui.tracks.isEmpty()) "Thêm bài hát đầu tiên từ thiết bị" else "Không tìm thấy bài hát",color=faded)
                        if (ui.tracks.isEmpty()) {
                            TextButton(onClick=add) { Text("Chọn một hoặc nhiều tệp",color=mint) }
                        } else {
                            TextButton(onClick={ query = "" }) { Text("Xem tất cả bài hát",color=mint) }
                        }
                    }
                }
                items(songs,key={it.id}) { song ->
                    val active = song.id==ui.current?.id
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(if (active) mint.copy(alpha = .12f) else Color.Transparent)
                        .clickable {
                            focus.clearFocus()
                            if (active) onExpand() else engine.play(song)
                        }.padding(vertical=8.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        Sleeve(song,52.dp)
                        Caption(song,Modifier.weight(1f).padding(horizontal=13.dp))
                        Icon(if(active && ui.playing) Icons.Rounded.GraphicEq else if(active) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.PlayArrow,
                            if(active) "Mở trình phát" else "Phát",Modifier.padding(end=10.dp),tint=if(active) mint else faded)
                    }
                }
            }
        }
        ui.current?.let { song ->
            Glass(Modifier.fillMaxWidth(),24.dp) {
                Row(Modifier.fillMaxWidth().clickable(onClick=onExpand).padding(9.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Sleeve(song,46.dp)
                    Caption(song,Modifier.weight(1f).padding(start=11.dp))
                    IconButton(onClick={engine.toggle()}) {
                        Icon(if(ui.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            if(ui.playing) "Tạm dừng" else "Phát",Modifier.size(30.dp),tint=mint)
                    }
                    IconButton(onClick={engine.next()}) { Icon(Icons.Rounded.SkipNext,"Bài tiếp",tint=Color.White) }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Glass(Modifier.fillMaxWidth().padding(bottom=9.dp),32.dp) {
            Row(Modifier.fillMaxWidth().padding(5.dp)) {
                titles.forEachIndexed { index, title ->
                    val tint = if(tab==index) mint else faded
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(27.dp))
                        .background(if(tab==index) mint.copy(.14f) else Color.Transparent)
                        .clickable { focus.clearFocus(); tab=index }.padding(vertical=7.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                        Icon(icons[index],null,tint=tint)
                        Text(title,color=tint,fontWeight=FontWeight.SemiBold,fontSize=11.sp,maxLines=1)
                    }
                }
            }
        }
    }
}
