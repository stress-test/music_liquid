package vn.liquid.music

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import coil.compose.*
import coil.request.CachePolicy
import coil.request.ImageRequest

@Composable
fun CoverArt(song:Track, modifier:Modifier, fallback:@Composable ()->Unit) {
    val context = LocalContext.current
    val image = song.art
    val remote = song.artworkUrl
    when {
        image != null -> Image(remember(image) { image.asImageBitmap() },null,modifier,contentScale=ContentScale.Crop)
        remote?.startsWith("https://")==true -> key(remote) {
            val request = remember(remote) {
                // The same artwork can be replayed on the dock and sampled for the palette.
                ImageRequest.Builder(context).data(remote).allowHardware(false).crossfade(280)
                    .diskCachePolicy(CachePolicy.DISABLED).build()
            }
            SubcomposeAsyncImage(model=request,contentDescription=null,modifier=modifier,
                contentScale=ContentScale.Crop, loading={ fallback() }, error={ fallback() })
        }
        else -> fallback()
    }
}

@Composable
fun SourceCredit(song:Track) {
    val url = song.permalink?.takeIf { it.startsWith("https://soundcloud.com/") } ?: return
    val launcher = LocalUriHandler.current
    Row(Modifier.padding(top=4.dp).background(Color(0xFF121212),MaterialTheme.shapes.small)
        .clickable(onClickLabel="Xem nguồn trên SoundCloud") { runCatching { launcher.openUri(url) } }
        .padding(horizontal=6.dp,vertical=4.dp), verticalAlignment=Alignment.CenterVertically) {
        AsyncImage("https://developers.soundcloud.com/assets/logo_white-e5225cd1b2400b0a6afb7e9db54db9c118307bc0c7e35a55cd93da98769fd57f.png",
            "SoundCloud", modifier=Modifier.width(56.dp).height(26.dp),contentScale=ContentScale.Fit)
        Text("Nguồn ↗", fontSize=11.sp, color=Color.White)
    }
}

@Composable
fun SoundCloudGate(engine:Engine, dockInset:Dp = 0.dp, content:@Composable ()->Unit) {
    val token by CloudSession.token.collectAsState()
    var input by remember { mutableStateOf("") }
    var tried by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    if (token==null) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top=10.dp, bottom=dockInset + 10.dp)) {
            Text("SoundCloud",style=MaterialTheme.typography.titleLarge,color=Color.White)
            Text(if (tried) "Phiên không hợp lệ hoặc đã hết hạn. Hãy dùng mã truy cập mới."
                else "Bản thử cần mã truy cập OAuth do SoundCloud cấp cho ứng dụng. Mã chỉ được giữ trong bộ nhớ đến khi đóng tiến trình.",
                color=Color.White.copy(.78f), modifier=Modifier.padding(vertical=8.dp))
            OutlinedTextField(input, { input=it.trim() }, label={ Text("Access token") },
                modifier=Modifier.fillMaxWidth(), singleLine=true, visualTransformation=PasswordVisualTransformation(),
                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password))
            Text("Không nhập mật khẩu hoặc Client Secret. Nếu chưa có mã, chọn Audius để nghe ngay.",
                color=Color.White.copy(.7f), fontSize=13.sp,modifier=Modifier.padding(vertical=10.dp))
            Button(onClick={
                focus.clearFocus()
                tried=true
                CloudSession.token.value=input
                input=""
            },enabled=input.length in 16..4096 && input.all { it.code in 33..126 }) { Text("Dùng mã cho phiên này") }
        }
    } else Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text("Phiên thử SoundCloud",color=Color.White,modifier=Modifier.weight(1f))
            TextButton(onClick={
                tried=false
                CloudSession.token.value=null
                engine.clearSoundCloud()
            }) { Text("Xóa mã") }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) { content() }
    }
}
