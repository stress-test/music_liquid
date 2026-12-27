package vn.liquid.music

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*

/** One display list for the scrolling rows, shared by both lenses. Never record the dock itself. */
internal class DockScene(val layer: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Zero)
}

@Composable
internal fun ListWithDock(
    modifier: Modifier,
    fadeFoot: Boolean = false,
    list: @Composable ColumnScope.(bottomInset: Dp) -> Unit,
    dock: @Composable ColumnScope.(DockScene) -> Unit
) {
    val layer = rememberGraphicsLayer()
    val scene = remember(layer) { DockScene(layer) }
    var heightPx by remember { mutableIntStateOf(0) }
    val inset = with(LocalDensity.current) { heightPx.toDp() }
    Box(modifier) {
        Column(Modifier.fillMaxSize()
            .onGloballyPositioned { scene.origin = it.positionInRoot() }
            .drawWithContent {
                if (Build.VERSION.SDK_INT >= 31) {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                } else drawContent()
            }) { list(inset) }
        // Fade the last line into the same wallpaper outside the dock, while both
        // lenses keep sampling the unmodified display list captured above.
        if (fadeFoot && inset>0.dp) {
            val fade = remember { Brush.verticalGradient(0f to Color.Transparent,
                .40f to Color.Black.copy(.68f), .77f to Color.Black) }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .height(minOf(inset+20.dp,96.dp))
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(fade,blendMode=BlendMode.DstIn)
                }.dockWallpaper())
        }
        Column(Modifier.align(Alignment.BottomCenter).onSizeChanged { heightPx = it.height }) {
            dock(scene)
        }
    }
}

@Composable
internal fun DockGlass(
    scene: DockScene, modifier: Modifier, radius: Dp,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(radius)
    var touch by remember { mutableStateOf(Offset.Zero) }
    var down by remember { mutableStateOf(false) }
    val glint = animateFloatAsState(if (down) .19f else 0f,
        tween(if (down) 85 else 320), label = "dock reflection")
    Box(modifier.shadow(10.dp, shape, ambientColor = Color.Black.copy(.28f),
        spotColor = Color.Black.copy(.40f)).clip(shape)
        .pointerInput(Unit) {
            try {
                awaitPointerEventScope {
                    while (true) {
                        val finger = awaitPointerEvent(PointerEventPass.Initial)
                            .changes.firstOrNull { it.pressed }
                        down = finger != null
                        if (finger != null) touch = finger.position
                    }
                }
            } finally { down = false }
        }.border(.75.dp, Brush.linearGradient(
            0f to Color.White.copy(.77f), .24f to Color.White.copy(.15f),
            .55f to Color.White.copy(.06f), .84f to Color.White.copy(.26f),
            1f to Color.White.copy(.64f)), shape)
    ) {
        LensSurface(scene, radius)
        Box(Modifier.matchParentSize().drawBehind {
            if (glint.value > .001f) {
                val r = 108.dp.toPx()
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(glint.value),
                    Color.Transparent), touch, r), r, touch)
            }
        })
        content()
    }
}

@Composable
private fun BoxScope.LensSurface(scene: DockScene, radius: Dp) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current.density
    val effect = remember(bounds, density, radius) {
        if (bounds.width <= 0 || bounds.height <= 0 || Build.VERSION.SDK_INT < 31) null
        else if (Build.VERSION.SDK_INT < 33) BlurEffect(6.2f * density, 6.2f * density, TileMode.Clamp)
        else runCatching {
            val lens = android.graphics.RuntimeShader(LIVE_LENS)
            lens.setFloatUniform("extent", floatArrayOf(bounds.width.toFloat(), bounds.height.toFloat()))
            lens.setFloatUniform("radius", floatArrayOf(radius.value * density))
            lens.setFloatUniform("dp", floatArrayOf(density))
            // Blur only this cropped copy of the background, never the controls or the full screen.
            val frost = android.graphics.RenderEffect.createBlurEffect(5.6f * density, 5.6f * density,
                android.graphics.Shader.TileMode.CLAMP)
            val refraction = android.graphics.RenderEffect.createRuntimeShaderEffect(lens, "source")
            android.graphics.RenderEffect.createChainEffect(refraction, frost).asComposeRenderEffect()
        }.getOrElse { BlurEffect(6.2f * density, 6.2f * density, TileMode.Clamp) }
    }
    // Below API 31, or while measuring, keep the actual list visible through the glass.
    if (effect == null) {
        Box(Modifier.matchParentSize().onSizeChanged { bounds = it }
            .background(Color(0xD020263D)))
        return
    }
    // Reconstruct the opaque wallpaper + list before refraction. No translucent
    // duplicate of the original text, no readback, and no effect on the buttons.
    Box(Modifier.matchParentSize().onSizeChanged { bounds = it }
        .onGloballyPositioned { origin = it.positionInRoot() }
        .graphicsLayer { renderEffect = effect }
        .dockWallpaper()
        .drawBehind {
            val offset = scene.origin - origin
            translate(offset.x, offset.y) { drawLayer(scene.layer) }
        })
}

// Units are dp except where the shader samples the captured content in pixels.
private const val LIVE_LENS = """
uniform shader source;
uniform float2 extent;
uniform float radius;
uniform float dp;

half4 main(float2 p) {
    float2 h = extent*.5;
    float r = min(radius,min(h.x,h.y));
    float2 v = p-h;
    float2 q = abs(v)-h+r;
    float2 arc = max(q,float2(0.));
    float depth = max(0.,r-length(arc)-min(max(q.x,q.y),0.))/dp;
    float2 n = sign(v)*arc/max(length(arc),.001);
    // Keep the sampling map monotone. At its steepest point the derivative of
    // smoothstep is 1.5 / band. A 0.52 band displacement avoids folded text.
    float band = max(.01,min(18.,.86*r/dp));
    float edge = 1.-smoothstep(0.,band,depth);
    float2 uv = p - v*float2(.030,.065) - n*(edge*dp*.52*band);
    // Keep covers distinct and soften the lettering passing beneath the title.
    float reading = smoothstep(44.,72.,p.x/dp) * (1.-smoothstep(.62,.86,p.x/extent.x));
    float3 c = source.eval(uv).rgb;
    if (edge > .01) {
        float2 split = n*dp*edge*.82;
        c.r = mix(c.r,source.eval(uv-split).r,.52);
        c.b = mix(c.b,source.eval(uv+split).b,.52);
    }
    // Preserve colour and detail. Roll off only bright values behind white glyphs.
    float luma = dot(c,float3(.2126,.7152,.0722));
    c = mix(float3(luma),c,1.18) * .78 + float3(.029,.036,.066);
    // Compress highlights smoothly without making brighter pixels darker than midtones.
    c *= 1. - .33*smoothstep(.38,1.,luma);
    c *= 1. - reading * .22 * smoothstep(.35,.80,luma);
    float light = dot(n,float2(-.48,-.877));
    float glint = pow(abs(light),6.);
    float lip = exp(max(-16., -depth*1.14))*(.12+.73*glint);
    float line = (depth-2.7)*.85;
    float inner = .145*exp(max(-16., -line*line))*glint;
    float shine = .035+.05*(1.-p.y/extent.y);
    c += float3(.71,.86,1.)*shine;
    c += float3(.48,.86,1.)*.11*edge*max(0.,-light);
    c += float3(.014,.019,.024) + lip + inner + .05*edge*light;
    return half4(clamp(c,0.,1.),1.);
}
"""

// Keep the icon legible over a moving white cover without darkening the whole sheet.
internal fun Modifier.glyphContrast() = drawWithCache {
    val r = size.maxDimension * .77f
    val gradient = Brush.radialGradient(listOf(Color.Black.copy(.28f),
        Color.Black.copy(.12f), Color.Transparent), Offset(size.width * .5f, size.height * .5f), r)
    onDrawBehind { drawCircle(gradient, r) }
}

// A soft local contrast mask follows the label, leaving the rest of the lens clear.
internal fun Modifier.labelContrast() = drawWithCache {
    val radius = size.height * .5f + 10.dp.toPx()
    val aspect = (size.width * .5f + 16.dp.toPx()) / radius
    val gradient = Brush.radialGradient(
        0f to Color.Black.copy(.28f),
        .50f to Color.Black.copy(.17f),
        1f to Color.Transparent,
        center = Offset(size.width * .5f, size.height * .5f),
        radius = radius
    )
    onDrawBehind {
        scale(aspect, 1f) { drawCircle(gradient, radius) }
    }
}
