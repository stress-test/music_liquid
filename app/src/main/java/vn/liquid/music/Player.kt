package vn.liquid.music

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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.util.Locale

private val pearl = Color(0xFFF7FAFF)
private val sea = Color(0xFF94F9DC)

@Composable
fun Player(ui: MusicUi, engine: Engine, onCollapse: () -> Unit) {
    val track = ui.current
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = .24f))
            .safeDrawingPadding().padding(horizontal = 22.dp)
    ) {
        val wide = maxWidth > maxHeight && maxWidth >= 560.dp
        val side = if (wide) minOf(maxWidth * .43f, maxHeight - 74.dp, 480.dp)
            else minOf(maxWidth - 12.dp, maxHeight - 378.dp, 460.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
                IconButton(onClick = onCollapse, modifier = Modifier.align(Alignment.CenterStart)) {
                    Icon(Icons.Rounded.KeyboardArrowDown, "Thu nhỏ", Modifier.size(32.dp), tint = pearl)
                }
                Text(if (ui.playing) "ĐANG PHÁT" else "TRÌNH PHÁT",
                    color = pearl, fontSize = 12.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
            }
            if (wide) {
                Row(Modifier.fillMaxWidth().heightIn(min = (this@BoxWithConstraints.maxHeight - 56.dp).coerceAtLeast(0.dp)),
                    horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically) {
                    RecordSleeve(track, ui.playing, side.coerceAtLeast(160.dp))
                    PlayerControls(ui, engine, Modifier.weight(1f).widthIn(max = 460.dp))
                }
            } else {
                Column(Modifier.heightIn(min = (this@BoxWithConstraints.maxHeight - 56.dp).coerceAtLeast(0.dp)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly) {
                    RecordSleeve(track, ui.playing, side.coerceAtLeast(174.dp))
                    PlayerControls(ui, engine, Modifier.widthIn(max = 460.dp).fillMaxWidth())
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun RecordSleeve(track: Track?, playing: Boolean, side: Dp) {
    val zoom by animateFloatAsState(if (playing) 1f else .91f, tween(420), label = "sleeve")
    val corners = RoundedCornerShape(28.dp)
    Crossfade(track, modifier = Modifier.size(side).scale(zoom).shadow(20.dp, corners)
        .clip(corners).background(Color(0xFF131C31))
        .border(1.dp, Color.White.copy(alpha = .19f), corners),
        animationSpec = tween(380), label = "art") { song ->
        val bitmap = song?.art
        if (bitmap != null) {
            Image(remember(bitmap) { bitmap.asImageBitmap() }, "Ảnh bìa",
                Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension * .444f
                drawRect(Brush.linearGradient(listOf(Color(0xFF649697), Color(0xFF30375D),
                    Color(0xFF886896))))
                drawCircle(Color.Black.copy(alpha = .32f), r, center + Offset(0f, r * .04f))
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
}

@Composable
private fun PlayerControls(ui: MusicUi, engine: Engine, modifier: Modifier) {
    val track = ui.current
    val duration = ui.duration.coerceAtLeast(0L)
    var dragging by remember(track?.id, duration) { mutableStateOf<Float?>(null) }
    val progress = dragging ?: (ui.position.toFloat() / duration.coerceAtLeast(1L)).coerceIn(0f, 1f)
    Column(modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(track?.title ?: "Chưa chọn bài hát", Modifier.fillMaxWidth(), color = pearl,
            fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 30.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(track?.artist.orEmpty(), Modifier.fillMaxWidth(), color = pearl.copy(alpha = .75f),
            fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        Slider(value = progress, onValueChange = { dragging = it },
            enabled = duration > 0 && track != null,
            onValueChangeFinished = {
                dragging?.let { engine.seek((it * duration).toLong().coerceIn(0L, duration)) }
                dragging = null
            }, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Tua bài hát" },
            colors = SliderDefaults.colors(thumbColor = pearl, activeTrackColor = pearl,
                inactiveTrackColor = pearl.copy(alpha = .2f)))
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text(clockLabel((progress * duration).toLong()), color = pearl, fontSize = 12.sp)
            Text(if (duration > 0) clockLabel(duration) else "–:–",
                color = pearl.copy(alpha = .73f), fontSize = 12.sp)
        }
        Spacer(Modifier.height(20.dp))
        Glass(Modifier.fillMaxWidth(), radius = 44.dp) {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically) {
                ModeButton(Icons.Rounded.Shuffle, "Phát ngẫu nhiên", ui.shuffle) { engine.toggleShuffle() }
                IconButton(onClick = { engine.previous() }, enabled = track != null) {
                    Icon(Icons.Rounded.SkipPrevious, "Bài trước", Modifier.size(33.dp), tint = pearl)
                }
                IconButton(onClick = { engine.toggle() }, enabled = track != null,
                    modifier = Modifier.size(62.dp).background(pearl, CircleShape)) {
                    Icon(if (ui.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (ui.playing) "Tạm dừng" else "Phát", Modifier.size(36.dp),
                        tint = Color(0xFF131828))
                }
                IconButton(onClick = { engine.next() }, enabled = track != null) {
                    Icon(Icons.Rounded.SkipNext, "Bài tiếp theo", Modifier.size(33.dp), tint = pearl)
                }
                ModeButton(Icons.Rounded.Repeat, "Lặp lại", ui.repeat) { engine.toggleRepeat() }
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

private fun clockLabel(ms: Long): String = String.format(Locale.ROOT, "%d:%02d", ms / 60000, ms / 1000 % 60)
