package vn.liquid.music

import android.graphics.RuntimeShader
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val engine by viewModels<Engine>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(0))
        setContent {
            val ui by engine.ui.collectAsStateWithLifecycle()
            var expanded by rememberSaveable { mutableStateOf(false) }
            BackHandler(expanded) { expanded = false }
            val art = ui.current?.art
            val tint by animateColorAsState(remember(art) {
                if (art == null) Color(0xFF8866EF) else {
                    val sample = android.graphics.Bitmap.createScaledBitmap(art, 1, 1, true)
                    lerp(Color(0xFF8866EF), Color(sample.getPixel(0, 0)), .72f)
                }
            }, tween(700), label = "palette")
            var size by remember { mutableStateOf(IntSize(1,1)) }
            MaterialTheme(colorScheme = darkColorScheme(primary=Color(0xFFB1FCE3))) {
                CompositionLocalProvider(Scene provides Backdrop(size,tint)) {
                    Box(Modifier.fillMaxSize().onSizeChanged { size = it }.optics(0.dp)) {
                        val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                        AnimatedContent(expanded, transitionSpec = {
                            (fadeIn(tween(300)) + slideInVertically(tween(370)) { if(targetState) it/3 else -it/9 }) togetherWith
                                (fadeOut(tween(180)) + slideOutVertically(tween(300)) { if(targetState) -it/9 else it/3 })
                        }, label="player") { full ->
                            holder.SaveableStateProvider(full) {
                                if(full) Player(ui,engine) { expanded=false }
                                else Home(ui,engine) { expanded=true }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class Backdrop(val size: IntSize, val color: Color)
private val Scene = staticCompositionLocalOf<Backdrop> { error("Missing backdrop") }

@Composable
fun Glass(modifier: Modifier = Modifier, radius: Dp = 28.dp, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(radius)
    Box(modifier.shadow(9.dp,shape).clip(shape).optics(radius)
        .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.65f),Color.White.copy(.06f),
            Color.White.copy(.13f),Color.White.copy(.45f))),shape),content=content)
}

@Composable
private fun Modifier.optics(radius: Dp): Modifier {
    val scene = Scene.current
    val fallback = background(Brush.linearGradient(if(radius.value==0f)
        listOf(Color(0xFF392958),Color(0xFF101224),Color(0xFF154041))
        else listOf(Color(0x653F6578),Color(0x60373665),Color(0x604C8B86))))
    if(Build.VERSION.SDK_INT < 33) return fallback
    val shader = remember { runCatching { RuntimeShader(LENS) }.getOrNull() } ?: return fallback
    var origin by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { origin = it.positionInRoot() }.drawWithCache {
        shader.setFloatUniform("screen",scene.size.width.toFloat(),scene.size.height.toFloat())
        shader.setFloatUniform("offsetPx",origin.x,origin.y)
        shader.setFloatUniform("extent",size.width,size.height)
        shader.setFloatUniform("radius",radius.toPx())
        shader.setFloatUniform("hue",scene.color.red,scene.color.green,scene.color.blue)
        val brush = ShaderBrush(shader)
        onDrawBehind { drawRect(brush) }
    }
}

// Sample the same continuous backdrop in screen space under each curved lens.
private const val LENS = """
uniform float2 screen;
uniform float2 offsetPx;
uniform float2 extent;
uniform float radius;
uniform float3 hue;
float3 field(float2 p) {
    float2 uv = p/screen;
    float2 a = uv - float2(.14,.13);
    float2 b = uv - float2(.9,.94);
    float wave = uv.y - .86 + .105*sin(uv.x*5.4);
    return float3(.036,.046,.095) + hue*.48*exp(-5.*dot(a,a))
        + float3(.02,.28,.28)*exp(-6.*dot(b,b))
        + float3(.106,.056,.22)*exp(-48.*wave*wave)
        + float3(.13,.25,.25)*exp(-2800.*wave*wave);
}
half4 main(float2 p) {
    float2 world = p+offsetPx;
    if (radius < .5) return half4(field(world),1.);
    float2 h = extent*.5;
    float r = min(radius,min(h.x,h.y));
    float2 local = p-h;
    float2 q = abs(local)-h+r;
    float2 v = max(q,float2(0.));
    float d = r-length(v)-min(max(q.x,q.y),0.);
    float2 normal = sign(local)*v/max(length(v),.01);
    float edge = 1.-smoothstep(0.,r*.85,d);
    float2 bent = world-normal*r*.55*edge;
    float3 c = field(bent);
    c.r = field(bent-normal*edge*3.).r;
    c.b = field(bent+normal*edge*3.).b;
    float shine = dot(normal,float2(-.6,-.8));
    float rim = pow(abs(shine),5.)*exp(-max(d,0.)*.27);
    c = c*.76 + float3(.072,.082,.108) + .09*edge + .48*rim + .055*shine*edge;
    return half4(c,1.);
}
"""
