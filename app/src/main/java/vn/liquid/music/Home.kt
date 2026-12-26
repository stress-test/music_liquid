package vn.liquid.music

import android.os.Build
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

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
private fun LibraryTabs(tab: Int, titles: List<String>, scene: ScrollScene?, select: (Int) -> Unit) {
    val icons = listOf(Icons.Rounded.Home, Icons.Rounded.Search, Icons.Rounded.LibraryMusic)
    Glass(Modifier.fillMaxWidth().padding(bottom = 9.dp), 32.dp) {
        RefractedList(scene, 32.dp)
        BoxWithConstraints(Modifier.fillMaxWidth().background(Color(0x61101527)).padding(5.dp)) {
            val width = maxWidth / titles.size
            val position by animateDpAsState(width * tab, label = "Library tab")
            val capsule = RoundedCornerShape(27.dp)
            Box(Modifier.matchParentSize()) {
                Box(Modifier.offset { IntOffset(position.roundToPx(), 0) }
                    .width(width).fillMaxHeight().clip(capsule)
                    .background(Brush.verticalGradient(listOf(mint.copy(.32f), mint.copy(.09f))))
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
                        Icon(icons[index], null, Modifier.size(22.dp), tint = tint)
                        Text(title, color = tint, fontWeight = FontWeight.SemiBold,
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
    var pending by remember { mutableStateOf<Set<String>>(emptySet()) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        val known = ui.tracks.mapTo(hashSetOf()) { song -> song.id }
        val fresh = it.distinct().filterNot { uri -> uri.toString() in known }
        if (fresh.isNotEmpty()) {
            pending = pending + fresh.map { uri -> uri.toString() }
            engine.importFiles(fresh)
        }
    }
    // Engine exposes new tracks in batches, without a completion event for rejected files.
    LaunchedEffect(pending) {
        if (pending.isNotEmpty()) {
            delay(30_000)
            pending = emptySet()
        }
    }
    LaunchedEffect(ui.tracks) {
        if (pending.isNotEmpty()) pending = pending - ui.tracks.map { it.id }.toSet()
    }
    val add: () -> Unit = { picker.launch(arrayOf("audio/*")) }
    val sources = listOf("YouTube Music","SoundCloud","Spotify","Archive","Trên máy")
    var service by rememberSaveable { mutableStateOf("YouTube Music") }
    var submitted by rememberSaveable { mutableStateOf("") }
    val showingService = tab == 1 && service in sources.take(3)
    val chipScroll = rememberScrollState()
    val focus = LocalFocusManager.current
    val homeState = rememberLazyListState()
    val searchState = rememberLazyListState()
    val libraryState = rememberLazyListState()
    val listState = when (tab) {
        1 -> searchState
        2 -> libraryState
        else -> homeState
    }
    val tracks = ui.tracks
    val entries by key(tracks) {
        produceState<List<LibraryEntry>?>(if (tracks.isEmpty()) emptyList() else null) {
            value = withContext(Dispatchers.Default) { tracks.map { LibraryEntry(it) } }
        }
    }
    val index = entries.orEmpty()
    val loading = pending.isNotEmpty() || (tab != 0 && entries == null)
    val songs = when (tab) {
        1 -> remember(index, query) {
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
    var previousQuery by remember { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (previousQuery != query) {
            searchState.scrollToItem(0)
            previousQuery = query
        }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal=18.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(if(tab==0) "Liquid" else titles[tab],Modifier.weight(1f),fontSize=28.sp,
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
                    BasicTextField(query,{query=it; if(it.isEmpty()) submitted=""},Modifier.weight(1f).padding(horizontal=10.dp)
                        .semantics { contentDescription = "Tìm bài hát hoặc nghệ sĩ" },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submitted=query.trim(); focus.clearFocus() }),
                        singleLine=true,textStyle=TextStyle(color=Color.White,fontSize=16.sp),
                        cursorBrush=SolidColor(mint),decorationBox={ field ->
                            Box {
                                if(query.isEmpty()) Text("Tên bài hát, nghệ sĩ",color=faded)
                                field()
                            }
                        })
                    if(query.isNotEmpty()) IconButton(onClick={query=""; submitted=""}) {
                        Icon(Icons.Rounded.Close,"Xóa tìm kiếm",tint=faded)
                    }
                    IconButton(onClick={ submitted=query.trim(); focus.clearFocus() }) {
                        Icon(Icons.Rounded.ArrowForward,"Tìm kiếm",tint=mint)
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
                    submitted=query.trim()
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
        val recording = rememberGraphicsLayer()
        val scene = if (showingService) null else remember(recording) { ScrollScene(recording) }
        var dockHeight by remember { mutableIntStateOf(0) }
        val inset = with(LocalDensity.current) { dockHeight.toDp() }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxSize().captureList(scene)) {
                if (showingService) key(service) {
                    ServicePanel(service,submitted,Modifier.weight(1f).padding(bottom = inset),engine)
                } else if (tab == 1 && service=="Archive") Online(query, Modifier.weight(1f), engine, ui, onExpand, inset) else {
                if (loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp)
                        .semantics { contentDescription = "Đang tải thư viện" }, color = mint)
                }
                key(tab) {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=listState,contentPadding=PaddingValues(top=10.dp, bottom=inset + 10.dp)) {
                        if (tab == 0 && (!loading || songs.isNotEmpty())) item {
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
                        item {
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
            }
            Column(Modifier.align(Alignment.BottomCenter).onSizeChanged { dockHeight = it.height }) {
                if(!showingService) ui.current?.let { song ->
                    Glass(Modifier.fillMaxWidth(),24.dp) {
                        RefractedList(scene, 24.dp)
                        Row(Modifier.fillMaxWidth().clickable(onClick=onExpand).padding(9.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.playerBounds(song.id, true)) { Sleeve(song,46.dp) }
                            Caption(song,Modifier.weight(1f).padding(start=11.dp).playerBounds(song.id, false))
                            IconButton(onClick={engine.toggle()}) {
                                Icon(if(ui.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    if(ui.playing) "Tạm dừng" else "Phát",Modifier.size(30.dp),tint=mint)
                            }
                            IconButton(onClick={engine.next()}) { Icon(Icons.Rounded.SkipNext,"Bài tiếp",tint=Color.White) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                LibraryTabs(tab, titles, scene) { focus.clearFocus(); tab = it }
            }
        }
    }
}

// Only the scrolling subtree is recorded. Never sample the controls themselves.
private class ScrollScene(val layer: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Zero)
}

private fun Modifier.captureList(scene: ScrollScene?): Modifier {
    if (scene == null) return this
    return onGloballyPositioned { scene.origin = it.positionInRoot() }.drawWithContent {
        scene.layer.record { this@drawWithContent.drawContent() }
        drawLayer(scene.layer)
    }
}

@Composable
private fun BoxScope.RefractedList(scene: ScrollScene?, radius: Dp) {
    if (scene == null) return
    var origin by remember { mutableStateOf(Offset.Zero) }
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    val scale = LocalDensity.current.density
    val lens = remember(bounds, scale, radius) {
        if (bounds.width == 0 || bounds.height == 0) null
        else if (Build.VERSION.SDK_INT >= 33) runCatching {
            val shader = android.graphics.RuntimeShader(SCROLL_LENS)
            shader.setFloatUniform("extent", bounds.width.toFloat(), bounds.height.toFloat())
            shader.setFloatUniform("radius", radius.value * scale)
            shader.setFloatUniform("densityPx", scale)
            android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }.getOrNull() else if (Build.VERSION.SDK_INT >= 31)
            BlurEffect(3f * scale, 3f * scale, TileMode.Clamp) else null
    }
    Box(Modifier.matchParentSize().onSizeChanged { bounds = it }
        .onGloballyPositioned { origin = it.positionInRoot() }
        .graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
            renderEffect = lens
            alpha = if (lens == null) .16f else .46f
        }.drawBehind {
            val delta = scene.origin - origin
            translate(delta.x, delta.y) { drawLayer(scene.layer) }
        })
}

private const val SCROLL_LENS = """
uniform shader content;
uniform float2 extent;
uniform float radius;
uniform float densityPx;
half4 main(float2 p) {
    float2 h = extent*.5;
    float r = min(radius,min(h.x,h.y));
    float2 v = p-h;
    float2 q = abs(v)-h+r;
    float2 edge = max(q,float2(0.));
    float d = r-length(edge)-min(max(q.x,q.y),0.);
    float2 n = sign(v)*edge/max(length(edge),.01);
    float bend = 1.-smoothstep(0.,min(r,18.*densityPx),d);
    float2 uv = h+v*.96-n*bend*9.*densityPx;
    float2 dx = float2(1.8,0.)*densityPx;
    float2 dy = dx.yx;
    return content.eval(uv)*.32 + (content.eval(uv+dx)+content.eval(uv-dx)
        +content.eval(uv+dy)+content.eval(uv-dy))*.17;
}
"""
