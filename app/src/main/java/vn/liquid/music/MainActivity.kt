package vn.liquid.music

import android.graphics.RuntimeShader
import coil.imageLoader
import androidx.compose.ui.platform.LocalContext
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
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(0),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(0x4410152C)
        )
        setContent {
            val ui by engine.ui.collectAsStateWithLifecycle()
            var alternative by rememberSaveable { mutableStateOf<String?>(null) }
            var expanded by rememberSaveable { mutableStateOf(false) }
            BackHandler(expanded) { expanded = false }
            val context = LocalContext.current
            val url = ui.current?.artworkUrl
            val remote by produceState<android.graphics.Bitmap?>(null, url) {
                value = null
                if (url?.startsWith("https://") == true) {
                    val request = coil.request.ImageRequest.Builder(context).data(url).size(96)
                        .allowHardware(false).diskCachePolicy(coil.request.CachePolicy.DISABLED).build()
                    val image = context.imageLoader.execute(request).drawable
                    value = (image as? android.graphics.drawable.BitmapDrawable)?.bitmap
                }
            }
            val art = ui.current?.art ?: remote
            // Sample once per cover, never per playback tick. Hue accents survive monochrome art.
            val colors = remember(art) {
                val defaults = listOf(Color(0xFF6952E6), Color(0xFF209BB2),
                    Color(0xFFD86C98), Color(0xFF3B72DD))
                if (art == null) defaults else runCatching {
                    val tile = android.graphics.Bitmap.createScaledBitmap(art, 8, 8, true)
                    defaults.mapIndexed { index, base ->
                        var mean = base
                        var count = 0
                        for (y in 0..3) for (x in 0..3) {
                            val sample = Color(tile.getPixel(x + index % 2 * 4, y + index / 2 * 4))
                            if (sample.alpha > .5f) mean = lerp(mean, sample, 1f / (++count))
                        }
                        lerp(base, mean, .72f)
                    }
                }.getOrDefault(defaults)
            }
            // Downsample once when the track changes. The glass samples this same small
            // colour image in screen space, including on the player and the search bar.
            val ambient=remember(art) {
                val tile=art?.let { runCatching { android.graphics.Bitmap.createScaledBitmap(it,14,14,true) }.getOrNull() }
                    ?: android.graphics.Bitmap.createBitmap(14,14,android.graphics.Bitmap.Config.ARGB_8888)
                android.graphics.BitmapShader(tile,android.graphics.Shader.TileMode.CLAMP,
                    android.graphics.Shader.TileMode.CLAMP).also {
                    if(Build.VERSION.SDK_INT>=33) it.setFilterMode(android.graphics.BitmapShader.FILTER_MODE_LINEAR)
                }
            }
            val palette = colors.map { animateColorAsState(it, tween(640), label = "cover") }
            var size by remember { mutableStateOf(IntSize(1,1)) }
            MaterialTheme(colorScheme = darkColorScheme(primary=Color(0xFFB1FCE3))) {
                CompositionLocalProvider(Scene provides Backdrop(size,palette,ambient)) {
                    Box(Modifier.fillMaxSize().onSizeChanged { size = it }.optics(0.dp)) {
                        val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                        PlayerScene(expanded) { full ->
                            holder.SaveableStateProvider(full) {
                                if(full) Player(ui,engine, onAlternative={ title ->
                                    alternative=title
                                    expanded=false
                                }) { expanded=false }
                                else Home(ui,engine,alternative,{alternative=null}) { expanded=true }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class Backdrop(val size: IntSize, val palette: List<State<Color>>,val ambient: android.graphics.BitmapShader)
private val Scene = staticCompositionLocalOf<Backdrop> { error("Missing backdrop") }

@Composable
fun Glass(modifier: Modifier = Modifier, radius: Dp = 28.dp, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(radius)
    var touch by remember { mutableStateOf(Offset.Zero) }
    var down by remember { mutableStateOf(false) }
    val gleam = animateFloatAsState(if (down) .21f else 0f,
        tween(if (down) 90 else 380), label = "glass light")
    Box(modifier.shadow(14.dp, shape, ambientColor = Color.Black.copy(.34f),
        spotColor = Color.Black.copy(.54f)).clip(shape).optics(radius, { touch }, { gleam.value })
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
private fun Modifier.optics(radius: Dp, point: () -> Offset = { Offset.Zero }, strength: () -> Float = { 0f }): Modifier {
    val scene = Scene.current
    fun fallback() = background(Brush.linearGradient(if(radius.value==0f)
        listOf(lerp(Color(0xFF101224),scene.palette[0].value,.45f), Color(0xFF101224),
            lerp(Color(0xFF101224),scene.palette[3].value,.38f))
        else listOf(lerp(Color(0xFF202436), scene.palette[0].value, .30f).copy(.81f),
            Color(0xB8181C2D), Color(0xAE354B58))))
    if(Build.VERSION.SDK_INT < 33) return fallback()
    val shader = remember { runCatching { RuntimeShader(LENS) }.getOrNull() } ?: return fallback()
    var origin by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { origin = it.positionInRoot() }.drawWithCache {
        shader.setInputShader("cover",scene.ambient)
        shader.setFloatUniform("screen",floatArrayOf(scene.size.width.toFloat(),scene.size.height.toFloat()))
        shader.setFloatUniform("offsetPx",floatArrayOf(origin.x,origin.y))
        shader.setFloatUniform("extent",floatArrayOf(size.width,size.height))
        shader.setFloatUniform("radius",floatArrayOf(radius.toPx()))
        shader.setFloatUniform("pixel", floatArrayOf(density))
        scene.palette.forEachIndexed { i, tone ->
            val c = tone.value
            shader.setFloatUniform("tone$i", c.red, c.green, c.blue)
        }
        val focus = point()
        shader.setFloatUniform("finger", floatArrayOf(focus.x, focus.y, strength()))
        val brush = ShaderBrush(shader)
        onDrawBehind {
            if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) drawRect(brush)
            else drawRect(Brush.linearGradient(listOf(Color(0xFF312953),Color(0xFF101224),Color(0xFF12373D))))
        }
    }
}

// Sample the same continuous backdrop in screen space under each curved lens.
private const val LENS = """
uniform shader cover;
uniform float2 screen;
uniform float2 offsetPx;
uniform float2 extent;
uniform float radius;
uniform float pixel;
uniform float3 tone0;
uniform float3 tone1;
uniform float3 tone2;
uniform float3 tone3;
uniform float3 finger;
// Avoid underflow artefacts on renderers with approximate exponentials.
float falloff(float exponent) { return exp(max(-16., exponent)); }
float3 field(float2 p) {
    float2 uv = p/max(screen,float2(1.));
    float2 a = uv - float2(.04,.07);
    float2 b = uv - float2(.95,.30);
    float2 u = smoothstep(float2(0.),float2(1.),uv);
    float3 sky = mix(tone0,tone1,u.x);
    float3 ocean = mix(tone2,tone3,u.x);
    float3 tint = mix(sky,ocean,u.y);
    float3 image = cover.eval(uv*float2(8.,12.)+float2(3.,1.)).rgb;
    float ribbon = uv.y - .73 - .107*cos(uv.x*3.72 + .31);
    float crest = uv.y - .02 - .20*sin(uv.x*2.9 + .61);
    float shine = .12 + .60*smoothstep(.25,.93,uv.x);
    float3 light = mix(float3(.44,.32,1.), float3(.22,.89,1.),u.x);
    float3 base = float3(.024,.032,.080) + tint*.12 + image*.19;
    base += tone0*.41*falloff(-9.*dot(a,a)) + tone1*.31*falloff(-7.*dot(b,b));
    base += sky*.30*falloff(-97.*crest*crest);
    base += light*shine*(.19*falloff(-900.*crest*crest)+.31*falloff(-9300.*crest*crest));
    base += ocean*.33*falloff(-47.*ribbon*ribbon);
    float fold = ribbon-.016*sin(3.2*uv.x);
    base += light*(.12*falloff(-620.*fold*fold)+.19*falloff(-6300.*fold*fold));
    base += tone2*.20*falloff(-10.*dot(uv-float2(.1,1.),uv-float2(.1,1.)));
    // Keep the wave visible through the lenses while protecting white text on light artwork.
    float luminance = dot(base,float3(.2126,.7152,.0722));
    return base * (1. - .41*smoothstep(.28,.88,luminance));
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
    float bevel = min(13.*pixel,r*.86);
    float slope = 1.-smoothstep(0.,bevel,d);
    float2 bent = world-local*.06-n*bevel*.85*slope;
    float glow = 0.;
    if (finger.z > .001) {
        float2 delta = p-finger.xy;
        float2 unit = delta/(pixel*64.);
        glow = finger.z*falloff(-dot(unit,unit));
        bent -= delta*glow*1.85;
    }
    float3 c = field(bent);
    if (d < bevel) {
        float2 split = n*slope*pixel*1.35;
        c.r = field(bent-split).r;
        c.b = field(bent+split).b;
    }
    float facing = dot(n,float2(-.56,-.828));
    float glint = pow(abs(facing),6.);
    float depth = d/pixel;
    float rim = (.14+.76*glint)*falloff(-depth*1.29);
    float inner = .19*glint*falloff(-.23*(depth-3.2)*(depth-3.2));
    float wash = .036 + .085*(1.-p.y/max(extent.y,1.));
    c = c*.74 + float3(.84,.91,1.)*wash;
    c += glow*slope*.62+rim+inner+slope*(.034+.074*facing);
    return half4(clamp(c,0.,1.),1.);
}
"""

// The list and glass share the root colour field and screen coordinates.
@Composable
internal fun Modifier.dockWallpaper(): Modifier = optics(0.dp)
