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
import androidx.compose.ui.graphics.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val LOCAL_SOURCE = "Trên máy"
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
        CoverArt(song,Modifier.fillMaxSize()) {
            Icon(Icons.Rounded.MusicNote,null,tint = mint)
        }
    }
}

@Composable private fun Caption(song: Track, modifier: Modifier, floating: Boolean = false) {
    val shadow = if (floating) Shadow(Color.Black.copy(.97f), blurRadius = 7f) else null
    Column(modifier) {
        Text(song.title.ifBlank { "Không rõ tên bài" }, style = TextStyle(shadow = shadow), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            maxLines = if (floating) 1 else 2, overflow = TextOverflow.Ellipsis)
        Text(song.artist.ifBlank { "Chưa rõ nghệ sĩ" }, style = TextStyle(shadow = shadow), color = if (floating) Color.White.copy(.94f) else faded, fontSize = 13.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ListeningCard(song: Track?, playing: Boolean, action: () -> Unit) {
    Glass(Modifier.fillMaxWidth(), 24.dp) {
        Row(
            Modifier.fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(Color(0xCD15152B), Color(0x98213842))))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (song == null) {
                Column(Modifier.weight(1f)) {
                    Text("Thư viện của bạn", color = Color.White, fontSize = 20.sp,
                        fontWeight = FontWeight.Bold)
                    Text("Chọn một hoặc nhiều bài hát trên máy.", color = faded)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = action, colors = ButtonDefaults.buttonColors(
                        containerColor = mint, contentColor = Color(0xFF142731))) {
                        Icon(Icons.Rounded.Add, null)
                        Text("Thêm nhạc")
                    }
                }
                Icon(Icons.Rounded.LibraryMusic, null, Modifier.size(52.dp), tint = mint)
            } else {
                Sleeve(song, 94.dp)
                Column(Modifier.weight(1f)) {
                    Text(if (playing) "Đang phát" else "Nghe tiếp", color = mint,
                        fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    Caption(song, Modifier.fillMaxWidth())
                }
                IconButton(onClick = action, modifier = Modifier.size(48.dp).background(mint, CircleShape)) {
                    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (playing) "Tạm dừng" else "Phát", tint = Color(0xFF142731))
                }
            }
        }
    }
}

@Composable
private fun LibraryTabs(scene: DockScene, tab: Int, titles: List<String>, select: (Int) -> Unit) {
    val icons = listOf(Icons.Rounded.Home, Icons.Rounded.Search, Icons.Rounded.LibraryMusic)
    DockGlass(scene, Modifier.fillMaxWidth().padding(bottom = 9.dp), 32.dp) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(5.dp)) {
            val width = maxWidth / titles.size
            val position by animateDpAsState(width * tab,
                animationSpec = spring(dampingRatio = .79f, stiffness = 420f), label = "Library tab")
            val capsule = RoundedCornerShape(27.dp)
            Box(Modifier.matchParentSize()) {
                Box(Modifier.offset { IntOffset(position.roundToPx(), 0) }
                    .width(width).fillMaxHeight().graphicsLayer {
                        val distance = kotlin.math.abs(position.toPx() - width.toPx() * tab)
                        val stretch = (distance / width.toPx().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        scaleX = 1f + .105f * stretch
                        scaleY = 1f - .07f * stretch
                    }.clip(capsule)
                    .background(Brush.verticalGradient(
                        0f to Color.White.copy(.32f), .17f to mint.copy(.19f),
                        .63f to mint.copy(.09f), 1f to mint.copy(.22f)))
                    .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.82f),
                        mint.copy(.12f), mint.copy(.58f))), capsule))
            }
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                titles.forEachIndexed { index, title ->
                    val tint = if (tab == index) mint else Color.White
                    Column(Modifier.weight(1f).clip(capsule)
                        .selectable(selected = index == tab, role = Role.Tab, onClick = { select(index) })
                        .heightIn(min = 48.dp).padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(icons[index], null, Modifier.size(22.dp).glyphContrast(), tint = tint)
                        Text(title, Modifier.labelContrast(), style = TextStyle(shadow = Shadow(Color.Black.copy(.70f), blurRadius = 4f)), color = tint, fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
fun Home(ui: MusicUi, engine: Engine, onExpand: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val titles = listOf("Trang chủ","Tìm kiếm","Thư viện")
    val progress = engine.importProgress.collectAsState()
    val importing by remember(progress) { derivedStateOf { progress.value.active } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        val known = ui.tracks.mapTo(hashSetOf()) { song -> song.id }
        val fresh = it.distinct().filterNot { uri -> uri.toString() in known }
        if (fresh.isNotEmpty()) {
            engine.importFiles(fresh)
        }
    }
    val add: () -> Unit = { picker.launch(arrayOf("audio/*")) }
    val sources = listOf(YT_TAB,"Việt mới","BXH VN","Audius","Archive","SoundCloud",LOCAL_SOURCE)
    var service by rememberSaveable { mutableStateOf("Việt mới") }
    val onlineStates = rememberSaveableStateHolder()
    val chipScroll = rememberScrollState()
    LaunchedEffect(tab,service) {
        if(tab==1 && (service=="Việt mới" || service==YT_TAB)) chipScroll.scrollTo(0)
    }
    val focus = LocalFocusManager.current
    val homeState = rememberLazyListState()
    val searchState = rememberLazyListState()
    val libraryState = rememberLazyListState()
    val listState = when (tab) {
        1 -> searchState
        2 -> libraryState
        else -> homeState
    }
    val localSearch = tab == 1 && service == LOCAL_SOURCE
    val remote = if (tab == 1 && service == YT_TAB) rememberRemote() else null
    val tracks = ui.tracks
    val entries by key(tracks) {
        produceState<List<LibraryEntry>?>(if (tracks.isEmpty()) emptyList() else null) {
            value = withContext(Dispatchers.Default) { tracks.map { LibraryEntry(it) } }
        }
    }
    val index = entries.orEmpty()
    val loading = importing || ((tab == 2 || localSearch) && entries == null)
    val songs = when (tab) {
        1 -> if (!localSearch || query.isBlank()) tracks else remember(index, query) {
            val terms = searchKey(query).split(spaces).filter { it.isNotEmpty() }
            index.filter { entry ->
                terms.all { it in entry.title || it in entry.artist }
            }.map { it.song }
        }
        2 -> remember(index) {
            index.sortedWith(compareBy<LibraryEntry> { it.title }.thenBy { it.artist })
                .map { it.song }
        }
        else -> ui.tracks
    }
    // Reset only when editing the search, not when switching tabs or restoring state.
    var previousQuery by rememberSaveable { mutableStateOf(query) }
    LaunchedEffect(localSearch, query) {
        if (localSearch && previousQuery != query) {
            searchState.scrollToItem(0)
            previousQuery = query
        }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal=18.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(if(tab==0) "Liquid" else titles[tab],Modifier.weight(1f),fontSize=28.sp,
                fontWeight=FontWeight.Bold,letterSpacing=(-1).sp,color=Color.White)
            if (tab == 0) {
                Glass(Modifier.height(46.dp),23.dp) {
                    Row(Modifier.fillMaxHeight().clickable(role = Role.Button) {
                        service = YT_TAB
                        query = ""
                        tab = 1
                    }.padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PlayCircle, null, Modifier.size(20.dp), tint=Color(0xFFFF8C9F))
                        Spacer(Modifier.width(6.dp))
                        Text(YT_TAB,fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=Color.White)
                    }
                }
                Spacer(Modifier.width(8.dp))
            }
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
                                if(query.isEmpty()) Text(if (remote == null) "Tên bài hát, nghệ sĩ" else "Bài hát, nghệ sĩ, liên kết",color=faded,maxLines=1,overflow=TextOverflow.Ellipsis)
                                field()
                            }
                        })
                    if(query.isNotEmpty()) IconButton(onClick={query=""}) {
                        Icon(Icons.Rounded.Close,"Xóa tìm kiếm",tint=faded)
                    }
                    IconButton(onClick={ focus.clearFocus() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward,"Tìm kiếm",tint=mint)
                    }
                }
            }
        }
        if (tab == 1) Row(Modifier.fillMaxWidth().horizontalScroll(chipScroll).selectableGroup()
            .padding(vertical=5.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            sources.forEach { source ->
                val active = source == service
                Box(Modifier.heightIn(min=48.dp).selectable(active,role=Role.Tab) {
                    service=source
                    focus.clearFocus()
                },contentAlignment=Alignment.Center) {
                    Text(source,Modifier.clip(CircleShape)
                        .background(if(active) mint else Color.White.copy(alpha=.08f))
                        .border(1.dp,if(active) mint else Color.White.copy(alpha=.13f),CircleShape)
                        .padding(horizontal=15.dp,vertical=9.dp),
                        color=if(active) Color(0xFF10262B) else Color.White,
                        fontWeight=FontWeight.SemiBold,fontSize=13.sp,maxLines=1)
                }
            }
        }
        ListWithDock(Modifier.weight(1f).fillMaxWidth(), list = { inset ->
        if (tab == 1 && !localSearch) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                onlineStates.SaveableStateProvider(service) {
                    val panel: @Composable () -> Unit = {
                        Online(service, query, Modifier.fillMaxSize(), engine, ui, onExpand, inset)
                    }
                    when (service) {
                        YT_TAB -> if (remote != null) RemotePanel(remote, query, inset)
                        "SoundCloud" -> SoundCloudGate(engine, inset) { panel() }
                        "BXH VN" -> VnCharts(query, ui, engine, onExpand, inset) { title ->
                            query = title
                            service = "Audius"
                        }
                        else -> panel()
                    }
                }
            }
        } else {
        ImportStatus(progress)
        if (loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp)
                .semantics { contentDescription = "Đang tải thư viện" }, color = mint)
        }
        key(tab) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=listState,contentPadding=PaddingValues(top=4.dp,bottom=inset+14.dp)) {
                if(tab==0) item(key="vietnam-shelf") {
                    VietnamShelf(ui,engine,onExpand) {
                        service="Việt mới"
                        query=""
                        onlineStates.removeState("Việt mới")
                        tab=1
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (tab == 0 && (ui.current != null || songs.isNotEmpty())) item {
                    val current = ui.current
                    val featured = current ?: songs.firstOrNull()
                    ListeningCard(featured, current != null && ui.playing) {
                        when {
                            featured == null -> add()
                            current == null -> engine.play(featured)
                            else -> engine.toggle()
                        }
                    }
                }
                if(tab!=0 || songs.isNotEmpty()) item {
                    Row(Modifier.fillMaxWidth().padding(top=12.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(when(tab){1->if(query.isBlank()) "Tất cả bài hát" else "Kết quả";2->"Bài hát · A–Z";else->"Nhạc trên máy"},
                            Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=19.sp,color=Color.White)
                        Text("${songs.size} bài",color=faded,fontSize=13.sp)
                    }
                }
                if(!loading && songs.isEmpty() && tab != 0) item {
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
        }
        }) { scene ->
            if (remote != null) RemoteDock(scene, remote)
            else ui.current?.let { song ->
                DockGlass(scene, Modifier.fillMaxWidth(), 24.dp) {
                    Column {
                        Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Mở trình phát", onClick = onExpand).padding(9.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.playerBounds(song.id, true)) { Sleeve(song,46.dp) }
                            Caption(song,Modifier.weight(1f).padding(start=11.dp).labelContrast().playerBounds(song.id, false), floating = true)
                            IconButton(onClick={engine.toggle()}) {
                                Icon(if(ui.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    if(ui.playing) "Tạm dừng" else "Phát",Modifier.size(30.dp).glyphContrast(),tint=mint)
                            }
                            IconButton(onClick = { engine.next() }) {
                                Icon(Icons.Rounded.SkipNext, "Bài tiếp",
                                    Modifier.size(26.dp).glyphContrast(), tint = Color.White)
                            }
                        }
                        
                        Box(Modifier.fillMaxWidth().padding(horizontal=16.dp).height(3.dp)
                            .clip(CircleShape).background(Color.White.copy(.16f))) {
                            Canvas(Modifier.fillMaxSize()) {
                                val f = if(ui.duration>0L) (ui.position.toFloat()/ui.duration).coerceIn(0f,1f) else 0f
                                drawRect(mint, size = androidx.compose.ui.geometry.Size(size.width*f,size.height))
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            LibraryTabs(scene, tab, titles) { focus.clearFocus(); tab = it }
        }
    }
}

@Composable
private fun ImportStatus(progress: State<ImportProgress>) {
    val status = progress.value
    if (!status.active && status.failed == 0) return
    val label = buildList {
        if (status.active) add("Đang đọc ${status.done}/${status.total} tệp")
        if (status.failed > 0) add("Không đọc được ${status.failed} tệp")
    }.joinToString(" · ")
    Text(label, color = Color.White, fontSize = 13.sp)
}
