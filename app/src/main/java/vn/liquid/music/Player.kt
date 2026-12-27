@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class)

package vn.liquid.music

import androidx.compose.material.icons.automirrored.rounded.QueueMusic

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import kotlinx.coroutines.launch

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.lazy.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.util.Locale

private val pearl = Color(0xFFF7FAFF)
private val sea = Color(0xFF94F9DC)

private class SceneScopes(val shared: SharedTransitionScope, val visible: AnimatedVisibilityScope)
private val LocalPlayerScene = staticCompositionLocalOf<SceneScopes?> { null }

// Host both screens under the same transition without recreating the playback engine.
@Composable
fun PlayerScene(expanded: Boolean, screen: @Composable (Boolean) -> Unit) {
    SharedTransitionLayout(Modifier.fillMaxSize()) {
        val shared = this
        AnimatedContent(expanded, transitionSpec = {
            fadeIn(tween(280)) togetherWith fadeOut(tween(240))
        }, label = "player") { full ->
            val scopes = remember(shared, this) { SceneScopes(shared, this) }
            CompositionLocalProvider(LocalPlayerScene provides scopes) { screen(full) }
        }
    }
}

@Composable
fun Modifier.playerBounds(id: String?, cover: Boolean): Modifier {
    val scene = LocalPlayerScene.current ?: return this
    if (id == null || !android.animation.ValueAnimator.areAnimatorsEnabled()) return this
    val base = this
    return with(scene.shared) {
        base.sharedBounds(rememberSharedContentState(id to cover), scene.visible,
            boundsTransform = { _, _ -> tween(360, easing = FastOutSlowInEasing) })
    }
}

@Composable
fun Player(ui: MusicUi, engine: Engine, onAlternative:(String)->Unit, onCollapse: () -> Unit) {
    val track = ui.current
    var queueVisible by remember { mutableStateOf(false) }
    if (queueVisible) PlayerQueue(ui, engine) { queueVisible = false }
    val threshold = with(LocalDensity.current) { 116.dp.toPx() }
    val collapse by rememberUpdatedState(onCollapse)
    val scope = rememberCoroutineScope()
    var pull by remember(threshold) { mutableFloatStateOf(0f) }
    val scroll = rememberScrollState()
    val dismiss = remember(threshold, scroll) {
        object : NestedScrollConnection {
            var settling: kotlinx.coroutines.Job? = null

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || scroll.value != 0 ||
                    (pull == 0f && available.y <= 0f)) return Offset.Zero
                settling?.cancel()
                val old = pull
                pull = pullOffset(pull, available.y, threshold)
                return Offset(0f, pull - old)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull == 0f) return Velocity.Zero
                if (shouldCollapse(pull, threshold)) collapse()
                else settling = scope.launch {
                    animate(pull, 0f, animationSpec = tween(210)) { value, _ -> pull = value }
                }
                return Velocity(0f, available.y)
            }
        }
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().nestedScroll(dismiss).graphicsLayer {
            translationY = pull
            alpha = 1f - .16f * pull / threshold
        }.background(Brush.verticalGradient(listOf(Color.Black.copy(.07f), Color.Black.copy(.30f))))
            .safeDrawingPadding().padding(horizontal = 22.dp)
    ) {
        val wide = maxWidth > maxHeight && maxWidth >= 560.dp
        val side = if (wide) minOf(maxWidth * .43f, maxHeight - 74.dp, 480.dp)
            else minOf(maxWidth - 12.dp, maxHeight - 378.dp, 460.dp)
        Column(Modifier.fillMaxSize().verticalScroll(scroll),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
                IconButton(onClick = onCollapse, modifier = Modifier.align(Alignment.CenterStart)) {
                    Icon(Icons.Rounded.KeyboardArrowDown, "Thu nhỏ", Modifier.size(32.dp), tint = pearl)
                }
                IconButton(onClick = { queueVisible = true }, modifier = Modifier.align(Alignment.CenterEnd)) {
                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, "Hàng đợi", tint = pearl)
                }
                Text(if (ui.playing) "ĐANG PHÁT" else "TRÌNH PHÁT",
                    color = pearl, fontSize = 12.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
            }
            if (wide) {
                Row(Modifier.fillMaxWidth().heightIn(min = (this@BoxWithConstraints.maxHeight - 56.dp).coerceAtLeast(0.dp)),
                    horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically) {
                    RecordSleeve(track, ui.playing, side.coerceAtLeast(160.dp))
                    PlayerControls(ui, engine, onAlternative, Modifier.weight(1f).widthIn(max = 460.dp))
                }
            } else {
                Column(Modifier.heightIn(min = (this@BoxWithConstraints.maxHeight - 56.dp).coerceAtLeast(0.dp)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly) {
                    RecordSleeve(track, ui.playing, side.coerceAtLeast(174.dp))
                    PlayerControls(ui, engine, onAlternative, Modifier.widthIn(max = 460.dp).fillMaxWidth())
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
internal fun RecordSleeve(track: Track?, playing: Boolean, side: Dp) {
    val zoom by animateFloatAsState(if (playing) 1f else .91f, tween(420), label = "sleeve")
    val corners = RoundedCornerShape(28.dp)
    Crossfade(track, modifier = Modifier.playerBounds(track?.id, true).size(side).scale(zoom).shadow(20.dp, corners)
        .clip(corners).background(Color(0xFF131C31))
        .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.54f),
            Color.Transparent, Color.White.copy(.23f))), corners),
        animationSpec = tween(380), label = "art") { song ->
        val vinyl: @Composable () -> Unit = {
            val spin = remember { Animatable(0f) }
            LaunchedEffect(playing) {
                if (playing && android.animation.ValueAnimator.areAnimatorsEnabled()) {
                    spin.animateTo(spin.value + 360f, infiniteRepeatable(tween(12000, easing = LinearEasing)))
                }
            }
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension * .444f
                drawRect(Brush.linearGradient(listOf(Color(0xFF649697), Color(0xFF30375D),
                    Color(0xFF886896))))
                drawCircle(Color.Black.copy(alpha = .32f), r, center + Offset(0f, r * .04f))
                rotate(spin.value) {
                    drawCircle(Brush.sweepGradient(listOf(Color(0xFF080D19), Color(0xFF495261),
                        Color(0xFF101425), Color(0xFF060914), Color(0xFF454053), Color(0xFF080D19))), r)
                    for (ring in 16..48) {
                        drawCircle(pearl.copy(alpha = if (ring % 6 == 0) .15f else .065f),
                            r * ring / 50f, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                    }
                    drawCircle(Brush.linearGradient(listOf(sea, Color(0xFF9BA2FA))), r * .305f)
                    drawCircle(Color(0xFF131C31), r * .045f)
                }
            }
        }
        if (song == null) vinyl() else CoverArt(song, Modifier.fillMaxSize(), vinyl)
    }
}

@Composable
private fun PlayerQueue(ui: MusicUi, engine: Engine, close: () -> Unit) {
    val queue = ui.queue
    val list = rememberLazyListState(queue.indexOfFirst { it.id == ui.current?.id }.coerceAtLeast(0))
    ModalBottomSheet(onDismissRequest = close, containerColor = Color(0xFF161D2C)) {
        Text("Hàng đợi · ${queue.size}", Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
            fontWeight = FontWeight.Bold, color = pearl, fontSize = 22.sp)
        if (queue.isEmpty()) Text("Chưa có bài hát", Modifier.padding(22.dp), color = pearl)
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), state = list,
            contentPadding = PaddingValues(12.dp)) {
            items(queue) { song ->
                val active = song.id == ui.current?.id
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(if (active) sea.copy(.12f) else Color.Transparent)
                    .semantics { selected = active }
                    .clickable { engine.jumpTo(song); close() }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(46.dp).clip(RoundedCornerShape(11.dp)).background(pearl.copy(.09f)),
                        contentAlignment = Alignment.Center) {
                        key(song.id) {
                            CoverArt(song, Modifier.fillMaxSize()) {
                                Icon(Icons.Rounded.MusicNote, null, tint = sea)
                            }
                        }
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(song.title, color = if (active) sea else pearl, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, color = pearl.copy(.68f), fontSize = 13.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (active) Icon(Icons.Rounded.GraphicEq, "Bài hiện tại", tint = sea)
                }
            }
        }
    }
}

@Composable
private fun PlayerControls(ui: MusicUi, engine: Engine, onAlternative:(String)->Unit, modifier: Modifier) {
    val track = ui.current
    val duration = ui.duration.coerceAtLeast(0L)
    val online = track?.id?.startsWith("https://") == true
    val failure = ui.error?.takeIf { online }
    val loading = online && ui.buffering && failure == null
    Column(modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(track?.title ?: "Chưa chọn bài hát", Modifier.fillMaxWidth().playerBounds(track?.id, false), color = pearl,
            fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 30.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(track?.artist.orEmpty(), Modifier.fillMaxWidth(), color = pearl.copy(alpha = .75f),
            fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        if (online) {
            Row(Modifier.fillMaxWidth().heightIn(min = 32.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.background(sea.copy(alpha = .14f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (loading) CircularProgressIndicator(Modifier.size(12.dp), color = sea, strokeWidth = 2.dp)
                    else Box(Modifier.size(6.dp).background(sea, CircleShape))
                    Text(if (loading) "Đang tải…" else track.sourceName, color = sea,
                        fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
                if (failure != null) {
                    Text(failure, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                        color = Color(0xFFFFCDC8), fontSize = 12.sp, lineHeight = 16.sp,
                        maxLines = 3, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = { engine.toggle() }) { Text("Thử lại", color = pearl) }
                }
            }
            if (failure != null) {
                OutlinedButton(onClick={
                    if (track.live) engine.next() else onAlternative(track.title)
                },modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {
                    Icon(if(track.live) Icons.Rounded.Radio else Icons.Rounded.ManageSearch,null)
                    Spacer(Modifier.width(8.dp))
                    Text(if(track.live) "Thử đài tiếp theo" else "Tìm bản thu khác",color=sea)
                }
            }
            if (track.sourceName.equals("SoundCloud", ignoreCase = true)) SourceCredit(track)
        }
        // A gesture started on the outgoing song must not seek the next one.
        if (track?.live==true) {
            Row(Modifier.fillMaxWidth().padding(vertical=14.dp),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(if(ui.playing) Color(0xFFFF8497) else pearl.copy(.42f), CircleShape))
                Spacer(Modifier.width(9.dp))
                Text(if(ui.playing) "TRỰC TIẾP" else "RADIO",fontSize=12.sp,letterSpacing=1.4.sp,color=pearl)
                Spacer(Modifier.width(14.dp))
                Box(Modifier.weight(1f).height(2.dp).background(Brush.horizontalGradient(listOf(sea,pearl.copy(.12f)))))
            }
        } else key(track?.id, duration > 0L, failure != null) {
            var preview by remember { mutableStateOf<Float?>(null) }
            val canSeek = track != null && duration > 0L && failure == null
            val position = if (online && duration == 0L) ui.position.coerceAtLeast(0L) else ui.position.coerceIn(0L, duration)
            fun target(fraction: Float) = (fraction.toDouble() * duration).toLong().coerceIn(0L, duration)
            val visual = remember { Animatable(position.toFloat()) }
            LaunchedEffect(position, duration, ui.playing, ui.buffering, preview != null) {
                val at = position.toFloat()
                if (canSeek && ui.playing && !ui.buffering && preview == null &&
                    at - visual.value in 1f..650f) {
                    visual.animateTo(at, tween(235, easing = LinearEasing))
                } else visual.snapTo(at)
            }
            val elapsed = preview?.let { target(it) } ?: position
            val elapsedText = clockLabel(elapsed)
            val totalText = if (canSeek) clockLabel(duration) else "–:–"
            if (online && !canSeek) {
                Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = sea,
                        trackColor = pearl.copy(alpha = .14f))
                    else Box(Modifier.fillMaxWidth().height(3.dp).background(pearl.copy(alpha = .2f), CircleShape))
                }
            } else Slider(
                track = { state ->
                    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                    val thickness by animateDpAsState(if (preview != null) 8.dp else 5.dp,
                        tween(145), label = "track thickness")
                    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                        val y = center.y
                        val x0 = if (rtl) size.width else 0f
                        val x1 = size.width - x0
                        val width = thickness.toPx()
                        val played = state.value.coerceIn(0f, 1f)
                        drawLine(pearl.copy(.24f), Offset(x0, y), Offset(x1, y), width, StrokeCap.Round)
                        if (played > 0f) {
                            drawLine(Brush.horizontalGradient(if (rtl) listOf(sea, pearl) else listOf(pearl, sea)),
                                Offset(x0, y), Offset(x0 + (x1 - x0) * played, y), width, StrokeCap.Round)
                        }
                    }
                },
                thumb = {
                    val lift by animateFloatAsState(if (preview != null) 1f else 0f,
                        tween(145), label = "seek lens")
                    Box(Modifier.size(22.dp).graphicsLayer {
                        scaleX = 1f + .55f * lift
                        scaleY = 1f + .24f * lift
                        translationY = -2.dp.toPx() * lift
                    }.shadow(5.dp, CircleShape)
                        .background(Brush.linearGradient(listOf(Color.White, pearl, sea)), CircleShape)
                        .border(1.dp, Color.White.copy(.85f), CircleShape))
                },
                value = preview ?: (visual.value / duration.coerceAtLeast(1L)).coerceIn(0f, 1f),
                onValueChange = { preview = it },
                enabled = canSeek,
                onValueChangeFinished = {
                    val fraction = preview
                    preview = null
                    if (fraction != null && canSeek && engine.ui.value.current?.id == track?.id) {
                        engine.seek(target(fraction))
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics {
                    contentDescription = "Tua bài hát"
                    stateDescription = if (canSeek) "$elapsedText trên $totalText" else "Chưa có thời lượng"
                }
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text(elapsedText, color = pearl, fontSize = 12.sp)
                Text(totalText, color = pearl.copy(alpha = .73f), fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(20.dp))
        Glass(Modifier.fillMaxWidth(), radius = 44.dp) {
            // Four 48 dp touch targets plus the 62 dp play button.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val compact = maxWidth < 254.dp
                val shuffleButton: @Composable () -> Unit = {
                    ModeButton(Icons.Rounded.Shuffle, "Phát ngẫu nhiên", ui.shuffle) { engine.toggleShuffle() }
                }
                val repeatButton: @Composable () -> Unit = {
                    ModeButton(Icons.Rounded.Repeat, "Lặp lại bài hiện tại", ui.repeat) { engine.toggleRepeat() }
                }
                Column {
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically) {
                        if (!compact) shuffleButton()
                        IconButton(onClick = { engine.previous() }, enabled = track != null) {
                            Icon(Icons.Rounded.SkipPrevious, "Bài trước", Modifier.size(33.dp), tint = pearl)
                        }
                        val press = remember { MutableInteractionSource() }
                        val pressed by press.collectIsPressedAsState()
                        val scale by animateFloatAsState(if (pressed) .90f else 1f, tween(110), label = "press")
                        IconButton(onClick = { engine.toggle() }, enabled = track != null,
                            interactionSource = press,
                            modifier = Modifier.size(62.dp).scale(scale).shadow(7.dp, CircleShape)
                                .background(Brush.linearGradient(listOf(Color.White, Color(0xFFE4F5FF), Color(0xFF9DDFD6))), CircleShape).border(1.dp, Color.White.copy(.82f), CircleShape)) {
                            Icon(if (failure != null) Icons.Rounded.Refresh else if (ui.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                if (failure != null) "Thử lại" else if (ui.playing) "Tạm dừng" else "Phát", Modifier.size(36.dp),
                                tint = Color(0xFF131828))
                        }
                        IconButton(onClick = { engine.next() }, enabled = track != null) {
                            Icon(Icons.Rounded.SkipNext, "Bài tiếp theo", Modifier.size(33.dp), tint = pearl)
                        }
                        if (!compact) repeatButton()
                    }
                    if (compact) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            shuffleButton()
                            repeatButton()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeButton(icon: ImageVector, label: String, enabled: Boolean, toggle: () -> Unit) {
    val tint by animateColorAsState(if (enabled) sea else pearl.copy(alpha = .65f), label = "mode")
    IconToggleButton(checked = enabled, onCheckedChange = { toggle() }) {
        Icon(icon, label, Modifier.size(22.dp), tint = tint)
    }
}

private fun pullOffset(current: Float, delta: Float, threshold: Float) =
    (current + delta).coerceIn(0f, threshold * 2f)

private fun shouldCollapse(pull: Float, threshold: Float) = pull >= threshold

private fun clockLabel(ms: Long): String {
    val seconds = ms / 1000
    return if (seconds >= 3600) {
        String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    } else {
        String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
    }
}
