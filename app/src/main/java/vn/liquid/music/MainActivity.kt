package vn.liquid.music

import android.graphics.RuntimeShader
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.animation.core.animateFloatAsState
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
                        PlayerScene(expanded) { full ->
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
    var touch by remember { mutableStateOf(Offset.Zero) }
    var down by remember { mutableStateOf(false) }
    val gleam = animateFloatAsState(if (down) .21f else 0f,
        tween(if (down) 90 else 380), label = "glass light")
    Box(modifier.shadow(14.dp, shape, ambientColor = Color.Black.copy(.34f),
        spotColor = Color.Black.copy(.54f)).clip(shape).optics(radius)
        .pointerInput(Unit) {
            try {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val finger = event.changes.firstOrNull { it.pressed }
                        down = finger != null
                        if (finger != null) touch = finger.position
                    }
                }
            } finally { down = false }
        }.drawBehind {
            val light = gleam.value
            if (light > .001f) drawCircle(
                Brush.radialGradient(listOf(Color.White.copy(light), Color.Transparent),
                    center = touch, radius = 94.dp.toPx()), 94.dp.toPx(), touch)
        }.border(.7.dp, Brush.linearGradient(
            0f to Color.White.copy(.74f), .26f to Color.White.copy(.16f),
            .54f to Color.White.copy(.045f), .83f to Color.White.copy(.28f),
            1f to Color.White.copy(.64f)), shape), content = content)
}

@Composable
private fun Modifier.optics(radius: Dp): Modifier {
    val scene = Scene.current
    val fallback = background(Brush.linearGradient(if(radius.value==0f)
        listOf(Color(0xFF392958),Color(0xFF101224),Color(0xFF154041))
        else listOf(lerp(Color(0xFF202436), scene.color, .30f).copy(.81f),
            Color(0xB8181C2D), Color(0xAE354B58))))
    if(Build.VERSION.SDK_INT < 33) return fallback
    val shader = remember { runCatching { RuntimeShader(LENS) }.getOrNull() } ?: return fallback
    var origin by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { origin = it.positionInRoot() }.drawWithCache {
        shader.setFloatUniform("screen",scene.size.width.toFloat(),scene.size.height.toFloat())
        shader.setFloatUniform("offsetPx",origin.x,origin.y)
        shader.setFloatUniform("extent",size.width,size.height)
        shader.setFloatUniform("radius",radius.toPx())
        shader.setFloatUniform("pixel", density)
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
uniform float pixel;
uniform float3 hue;
float3 field(float2 p) {
    float2 uv = p/max(screen,float2(1.));
    float2 a = uv - float2(.13,.21);
    float2 b = uv - float2(.96,.85);
    float wave = uv.y - .83 + .115*sin(uv.x*4.3 + .35);
    float arc = uv.y - .32 - .13*cos(uv.x*3.7);
    float3 ice = mix(float3(.10,.75,.82),hue.brg,.32);
    return float3(.027,.033,.066) + hue*.51*exp(-5.5*dot(a,a))
        + ice*.39*exp(-6.*dot(b,b))
        + hue*.22*exp(-72.*wave*wave)
        + ice*.31*exp(-1350.*wave*wave)
        + float3(.18,.12,.23)*exp(-250.*arc*arc);
}
half4 main(float2 p) {
    float2 world = p+offsetPx;
    if (radius < .5) return half4(field(world),1.);
    float2 h = extent*.5;
    float r = max(.01,min(radius,min(h.x,h.y)));
    float2 local = p-h;
    float2 q = abs(local)-h+r;
    float2 v = max(q,float2(0.));
    float d = max(0.,r-length(v)-min(max(q.x,q.y),0.));
    float2 n = sign(local)*v/max(length(v),.01);
    float bevel = min(15.*pixel,r*.85);
    float slope = 1.-smoothstep(0.,bevel,d);
    float2 bent = world-local*.035-n*bevel*1.12*slope;
    float3 c = field(bent);
    if (d < bevel) {
        float2 split = n*slope*pixel*1.35;
        c.r = field(bent-split).r;
        c.b = field(bent+split).b;
    }
    float facing = dot(n,float2(-.56,-.828));
    float glint = pow(abs(facing),6.);
    float depth = d/pixel;
    float rim = (.14+.62*glint)*exp(-depth*1.55);
    float inner = .13*glint*exp(-.25*(depth-3.)*(depth-3.));
    float wash = .048 + .032*(1.-p.y/max(extent.y,1.));
    c = c*.63 + float3(.84,.91,1.)*wash;
    c += rim+inner+slope*(.034+.074*facing);
    return half4(clamp(c,0.,1.),1.);
}
"""
