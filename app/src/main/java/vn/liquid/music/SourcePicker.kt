package vn.liquid.music

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

private val white=Color.White
private val ice=Color(0xffa9f4ff)
private fun glyph(name:String) = when(name) {
    LIVE -> Icons.Rounded.Radio
    HEAR -> Icons.Rounded.Headphones
    OPEN_AUDIO -> Icons.Rounded.GraphicEq
    SPOTIFY_TAB -> Icons.Rounded.Podcasts
    YT_TAB -> Icons.Rounded.PlayCircle
    "BXH VN" -> Icons.Rounded.Leaderboard
    "Việt mới" -> Icons.Rounded.NewReleases
    "Archive" -> Icons.Rounded.AccountBalance
    "SoundCloud" -> Icons.Rounded.Cloud
    "Trên máy" -> Icons.Rounded.Smartphone
    "Audius" -> Icons.Rounded.Equalizer
    else -> Icons.Rounded.Hub
}
private fun tint(name:String) = when(name) {
    LIVE -> Color(0xffa8eaff)
    HEAR -> Color(0xffffcea1)
    SPOTIFY_TAB -> Color(0xff86f5a9)
    YT_TAB -> Color(0xffffa0b3)
    OPEN_AUDIO -> Color(0xffb7f8ce)
    "SoundCloud" -> Color(0xffffb288)
    "Audius" -> Color(0xffd6b5ff)
    else -> ice
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Sources(service:String, sources:List<String>, select:(String)->Unit) {
    val focus=LocalFocusManager.current
    var show by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
        Text("Nguồn nhạc",color=white.copy(.75f),fontSize=14.sp,modifier=Modifier.weight(1f))
        Row(Modifier.clip(CircleShape).clickable(role=Role.Button) { focus.clearFocus();show=true }
            .semantics { contentDescription="Chọn nguồn" }
            .heightIn(min=48.dp).padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically) {
            Icon(glyph(service),null,tint=tint(service),modifier=Modifier.size(21.dp))
            Spacer(Modifier.width(7.dp))
            Text(service,color=white,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
            Icon(Icons.Rounded.ExpandMore,null,tint=white)
        }
    }
    if(show) ModalBottomSheet(onDismissRequest={show=false},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        containerColor=Color(0xff111626),dragHandle=null,scrimColor=Color(0x9f050916)) {
        Column(Modifier.fillMaxWidth().dockWallpaper().background(Color(0x6510162b))
            .padding(horizontal=18.dp).verticalScroll(rememberScrollState()),
            verticalArrangement=Arrangement.spacedBy(9.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top=13.dp,bottom=8.dp)
                .width(36.dp).height(4.dp).background(white.copy(.52f),CircleShape))
            Text("Nguồn nhạc",color=white,fontWeight=FontWeight.Bold,fontSize=26.sp,letterSpacing=(-.8).sp)
            Text("Chọn nơi tìm bài hát hoặc nghe radio.",fontSize=14.sp,color=white.copy(.72f))
            sources.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    pair.forEach { name ->
                        val active=name==service
                        val color=tint(name)
                        val corners=RoundedCornerShape(22.dp)
                        Glass(Modifier.weight(1f),22.dp) {
                        Row(Modifier.fillMaxWidth().heightIn(min=65.dp).clip(corners)
                            .background(Brush.verticalGradient(listOf(color.copy(if(active) .29f else .065f),
                                if(active) color.copy(.18f) else Color(0x5011182b))))
                            .border(1.dp,color.copy(if(active) .95f else .10f),corners)
                            .clickable(role=Role.Button) { show=false;select(name) }
                            .semantics { selected=active }.padding(12.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Icon(if(active) Icons.Rounded.CheckCircle else glyph(name),null,tint=color,modifier=Modifier.size(23.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(name,color=white,fontWeight=FontWeight.SemiBold,fontSize=14.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                        }
                        }
                    }
                    if(pair.size==1) Spacer(Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable internal fun QuickSources(select:(String)->Unit) {
    Row(Modifier.fillMaxWidth().padding(top=13.dp,bottom=7.dp),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
        listOf(LIVE,HEAR,YT_TAB).forEach { name ->
            val shade=tint(name)
            Glass(Modifier.weight(1f),22.dp) {
                Column(Modifier.fillMaxWidth().clickable(role=Role.Button) { select(name) }
                    .background(Brush.verticalGradient(listOf(shade.copy(.13f),Color.Transparent)))
                    .padding(horizontal=4.dp,vertical=12.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Icon(glyph(name),null,Modifier.size(25.dp),tint=shade)
                    Spacer(Modifier.height(6.dp))
                    Text(name,fontSize=13.sp,fontWeight=FontWeight.SemiBold,color=white,maxLines=1)
                }
            }
        }
    }
}
