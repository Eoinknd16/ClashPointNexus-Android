package com.eoinknd16.nexus.ui.fx

import androidx.compose.ui.graphics.graphicsLayer

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eoinknd16.nexus.look.BackdropStyle
import com.eoinknd16.nexus.look.BorderOverride
import com.eoinknd16.nexus.look.BorderStyle
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import com.eoinknd16.nexus.look.CornerStyle
import com.eoinknd16.nexus.look.LookState
import com.eoinknd16.nexus.ui.theme.Nx
import com.eoinknd16.nexus.ui.theme.hud
import kotlin.math.sin

// ---------------------------------------------------------------------------
// Backdrop. One AGSL shader with five looks (grid horizon, nebula, starfield,
// waves, plain), coloured from the live palette and tuned by Customise >
// Backdrop. Android 13+; a Canvas approximation below that.
// ---------------------------------------------------------------------------

private const val BACKDROP_AGSL = """
uniform float2 resolution;
// Time is never passed raw: a float that grows for days loses precision (stars line up, then
// freeze and vanish). Each motion gets its own phase, wrapped on the CPU in double precision.
uniform float slow;       // (t * 0.01) mod 2pi
uniform float mid;        // (t * 0.05) mod 2pi
uniform float tw;         // t mod 2pi
uniform float gridScroll; // (t * 0.18) mod 1
uniform float3 drift;     // star layers' scroll, in cells, mod 1024
uniform float2 shoot;     // shooting star: progress 0..1 (>1 = none), seed
uniform float intensity;
uniform float style;      // 0 grid, 1 nebula, 2 stars, 3 waves, 4 plain
uniform float scan;       // 0/1
uniform float vignette;   // 0/1
uniform float3 bg;
uniform float3 accent;
uniform float3 accent2;

// Sin-free hash (stable on mobile GPUs, unlike fract(sin(big))).
float hash(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}
float hash1(float2 p, float k) { return hash(p + float2(k * 17.31, k * 7.77)); }

float vnoise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + float2(1.0, 0.0)), u.x), mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), u.x), u.y);
}
float fbm(float2 p) {
    float v = 0.0; float a = 0.5;
    for (int i = 0; i < 5; i++) { v += a * vnoise(p); p = p * 2.03 + float2(5.2, 1.3); a *= 0.5; }
    return v;
}

float3 starTint(float h) {
    // Real stars: mostly white, some blue-white, a few warm.
    if (h < 0.18) return float3(0.70, 0.80, 1.00);
    if (h < 0.30) return float3(1.00, 0.86, 0.70);
    if (h < 0.34) return float3(1.00, 0.72, 0.60);
    return float3(0.96, 0.97, 1.00);
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / resolution;
    float3 col = bg;

    if (style < 3.5) {
        // Nebula glows (every style except plain gets some).
        float neb = style > 0.5 && style < 1.5 ? 1.0 : 0.6;
        float2 p1 = uv - float2(0.25 + 0.08 * sin(slow * 7.0), 0.22 + 0.05 * cos(slow * 5.0));
        float2 p2 = uv - float2(0.82 + 0.06 * cos(slow * 6.0), 0.40 + 0.06 * sin(slow * 4.0));
        float2 p3 = uv - float2(0.55 + 0.10 * sin(slow * 3.0), 0.75);
        col += accent * 0.22 * neb * exp(-dot(p1, p1) * 7.0);
        col += accent2 * 0.16 * neb * exp(-dot(p2, p2) * 9.0);
        if (style > 0.5 && style < 1.5) col += mix(accent, accent2, 0.5) * 0.10 * exp(-dot(p3, p3) * 5.0);
    }

    if (style < 0.5) {
        // Perspective floor grid below the horizon, scrolling towards you.
        float horizon = 0.64;
        if (uv.y > horizon) {
            float d = uv.y - horizon;
            float z = 0.09 / d;
            float gx = fract((uv.x - 0.5) * z * 5.0);
            float gz = fract(z * 1.6 + gridScroll);
            float lx = smoothstep(0.93, 1.0, gx) + (1.0 - smoothstep(0.0, 0.07, gx));
            float lz = smoothstep(0.90, 1.0, gz) + (1.0 - smoothstep(0.0, 0.10, gz));
            float fade = smoothstep(0.0, 0.30, d);
            col += accent * (lx * 0.5 + lz) * 0.20 * fade;
        }
        col += accent * 0.25 * exp(-abs(uv.y - horizon) * 90.0);
    } else if (style > 1.5 && style < 2.5) {
        // A real-looking night sky: a faint Milky Way band, then three depth layers of stars
        // (many faint, few bright, true star colours), each drifting slowly at its own speed.
        float aspect = resolution.y / resolution.x;
        float2 bandP = float2(uv.x, uv.y * aspect);
        float bandD = abs(dot(bandP - float2(0.5, 0.55 * aspect), normalize(float2(0.55, -1.0))));
        float band = exp(-bandD * bandD * 18.0);
        float dust = fbm(bandP * 4.0) * fbm(bandP * 9.0 + 3.0);
        col += mix(float3(0.55, 0.6, 0.8), accent, 0.25) * band * dust * 0.34;
        col -= float3(0.02) * band * smoothstep(0.55, 0.8, fbm(bandP * 6.0 + 9.0)); // dark lanes

        for (int layer = 0; layer < 3; layer++) {
            float fl = float(layer);
            float scale = layer == 0 ? 34.0 : (layer == 1 ? 62.0 : 110.0);
            float off = layer == 0 ? drift.x : (layer == 1 ? drift.y : drift.z);
            float cellPx = resolution.x / scale;
            float2 g = float2(uv.x * scale, uv.y * scale * aspect + off);
            float2 cell = floor(g);
            float2 key = float2(cell.x, mod(cell.y, 1024.0)) + fl * 131.0;
            // Denser in the band for the far layer.
            float chance = layer == 0 ? 0.09 : (layer == 1 ? 0.11 : 0.10 + 0.40 * band);
            if (hash1(key, 1.0) < chance) {
                float2 at = 0.25 + 0.5 * float2(hash1(key, 2.0), hash1(key, 3.0));
                float2 d = (fract(g) - at) * cellPx;
                float b = pow(hash1(key, 4.0), layer == 0 ? 3.0 : 5.0);     // brightness: mostly faint
                float r = (0.55 + 1.5 * b) * (layer == 0 ? 1.25 : (layer == 1 ? 1.0 : 0.8)) * resolution.x / 1080.0;
                float k = floor(1.0 + hash1(key, 5.0) * 4.0);
                float twinkle = 1.0 - (0.15 + 0.25 * b) * (0.5 + 0.5 * sin(tw * k + hash1(key, 6.0) * 6.2831));
                float dd = dot(d, d);
                float core = exp(-dd / (r * r));
                float halo = exp(-dd / (r * r * 9.0)) * 0.25 * b;
                float lum = (0.12 + 1.2 * b) * (layer == 0 ? 1.0 : (layer == 1 ? 0.8 : 0.6));
                col += starTint(hash1(key, 7.0)) * (core + halo) * lum * twinkle;
            }
        }

        // An occasional shooting star.
        if (shoot.x < 1.0) {
            float2 s0 = float2(0.15 + 0.6 * hash(float2(shoot.y, 1.0)), (0.08 + 0.3 * hash(float2(shoot.y, 2.0))) * aspect);
            float2 dir = normalize(float2(1.0, 0.35 + 0.3 * hash(float2(shoot.y, 3.0))));
            float2 head = s0 + dir * 0.35 * shoot.x;
            float2 q = bandP - head;
            float along = dot(q, -dir);
            float across = abs(dot(q, float2(-dir.y, dir.x)));
            if (along > 0.0 && along < 0.12) {
                float fade = (1.0 - along / 0.12) * sin(3.14159 * shoot.x);
                col += float3(1.0) * exp(-across * across * 2.0e5) * fade * 0.9;
            }
        }
    } else if (style > 2.5 && style < 3.5) {
        // Layered glowing sine waves.
        for (int i = 0; i < 4; i++) {
            float fi = float(i);
            float y = 0.55 + 0.06 * fi + 0.05 * sin(uv.x * (6.0 + fi * 2.0) + mid * (8.0 + fi * 3.0) + fi);
            float glow = exp(-abs(uv.y - y) * (120.0 - fi * 20.0));
            col += mix(accent, accent2, fi / 3.0) * glow * 0.35;
        }
    }

    if (scan > 0.5) col *= 0.93 + 0.07 * sin(fragCoord.y * 1.4);
    if (vignette > 0.5) {
        float2 v = uv - 0.5;
        col *= 1.0 - dot(v, v) * 0.9;
    }
    return half4(half3(mix(bg, col, intensity)), 1.0);
}
"""

@Composable
fun NexusBackdrop(modifier: Modifier = Modifier, intensity: Float = 1f, content: @Composable BoxScope.() -> Unit) {
    val b = LookState.look.backdrop
    val m = LookState.look.motion
    if (b.style == BackdropStyle.Wallpaper) {
        // The real wallpaper shows through the window (see MainActivity); just darken it a touch for readability.
        Box(modifier.fillMaxSize().background(Color.Black.copy(alpha = (b.wallpaperDim * intensity.coerceIn(0.5f, 1.5f)).coerceIn(0f, 0.95f)))) { content() }
        return
    }
    Box(modifier.fillMaxSize().background(Nx.Void)) {
        if (b.style != BackdropStyle.Plain || b.scanlines) Box(
            // Deepest layer: drifts with the phone's tilt (see Tilt).
            Modifier.fillMaxSize().then(
                if (m.parallax) Modifier.graphicsLayer {
                    val px = 14.dp.toPx() * m.parallaxStrength.coerceIn(0f, 3f)
                    scaleX = 1f + 0.06f * m.parallaxStrength.coerceIn(0f, 3f)
                    scaleY = scaleX
                    translationX = Tilt.x * px
                    translationY = Tilt.y * px
                } else Modifier,
            ),
        ) {
            val shader = remember {
                // A driver that rejects the shader shouldn't take the launcher down with it.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { RuntimeShader(BACKDROP_AGSL) }.getOrNull() else null
            }
            if (shader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ShaderBackdrop(shader, (intensity * b.intensity).coerceIn(0f, 2f))
            } else {
                CanvasBackdrop(intensity * b.intensity)
            }
        }
        content()
    }
}

/**
 * How far the phone is tilted from how you're holding it, -1..1 each way
 * (x right, y down). The resting angle adapts slowly, so whatever angle you
 * hold it at is "level"; only movement shows. Updated by [TiltSensor]; read
 * in draw/layer blocks only, so it never causes recomposition.
 */
object Tilt {
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
}

/** Feeds [Tilt] from the gravity sensor while the calling screen is resumed. */
@Composable
fun TiltSensor() {
    val m = LookState.look.motion
    val look = LookState.look
    val tiltTiles = look.home.tileSkin.tilt3d || look.home.blockStyles.values.any { it.tilt3d } ||
        (look.home.blocks + look.home.pages.flatMap { it.blocks }).any { b -> b is com.eoinknd16.nexus.look.HomeBlock.Tiles && b.tiles.any { it.skin?.tilt3d == true } }
    if (!m.parallax && !m.sheen && !tiltTiles) return
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        val sm = context.getSystemService(android.hardware.SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(android.hardware.Sensor.TYPE_GRAVITY) ?: sm?.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
        var bx = Float.NaN
        var by = 0f
        var sx = 0f
        var sy = 0f
        val listener = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(e: android.hardware.SensorEvent) {
                val gx = -e.values[0] / 9.81f
                val gy = e.values[1] / 9.81f
                if (bx.isNaN()) { bx = gx; by = gy }
                // Slow baseline = how you're holding it; fast smoothing = the movement.
                bx += (gx - bx) * 0.012f
                by += (gy - by) * 0.012f
                sx += ((gx - bx) - sx) * 0.18f
                sy += ((gy - by) - sy) * 0.18f
                Tilt.x = (sx * 3.2f).coerceIn(-1f, 1f)
                Tilt.y = (-sy * 3.2f).coerceIn(-1f, 1f)
            }
            override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
        }
        if (sensor != null) sm.registerListener(listener, sensor, android.hardware.SensorManager.SENSOR_DELAY_GAME)
        onPauseOrDispose {
            sm?.unregisterListener(listener)
            Tilt.x = 0f
            Tilt.y = 0f
        }
    }
}

@Composable
private fun rememberBackdropTime(): Double {
    val b = LookState.look.backdrop
    // Double: a Float that has run for days can no longer add a frame's worth of time (the sky freezes).
    var time by remember { mutableDoubleStateOf(12.0) }
    LaunchedEffect(b.animated, b.fps, b.speed) {
        // Fire TV: a still sky. Redrawing the whole screen behind moving rows is what makes sticks stutter.
        if (!b.animated || TvMode.enabled) return@LaunchedEffect
        // 0 = every display frame (60/90/120Hz...), otherwise a cap.
        // TV boxes: 30fps is plenty for a slow drift and keeps the stick cool.
        val fps = if (b.fps <= 0 && TvMode.enabled) 30 else b.fps
        val frameNs = if (fps <= 0) 0L else 1_000_000_000L / fps.coerceIn(10, 144)
        var last = 0L
        var prev = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                if (now - last >= frameNs) {
                    time += (now - prev) / 1_000_000_000.0 * b.speed
                    prev = now
                    last = now
                }
            }
        }
    }
    return time
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun ShaderBackdrop(shader: RuntimeShader, intensity: Float) {
    val time = rememberBackdropTime()
    val look = LookState.look
    val p = LookState.palette
    val style = when (backdropStyle()) {
        BackdropStyle.Grid -> 0f
        BackdropStyle.Nebula -> 1f
        BackdropStyle.Stars -> 2f
        BackdropStyle.Waves -> 3f
        BackdropStyle.Plain, BackdropStyle.Wallpaper -> 4f
    }
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val brush = ShaderBrush(shader)
            onDrawBehind {
                shader.setFloatUniform("resolution", size.width, size.height)
                val tau = 2 * Math.PI
                shader.setFloatUniform("slow", ((time * 0.01) % tau).toFloat())
                shader.setFloatUniform("mid", ((time * 0.05) % tau).toFloat())
                shader.setFloatUniform("tw", (time % tau).toFloat())
                shader.setFloatUniform("gridScroll", ((time * 0.18) % 1.0).toFloat())
                val aspect = size.height / size.width.coerceAtLeast(1f)
                fun drift(speed: Double, scale: Double) = ((time * speed * scale * aspect) % 1024.0).toFloat()
                shader.setFloatUniform("drift", drift(0.004, 34.0), drift(0.0025, 62.0), drift(0.0012, 110.0))
                val cycle = 23.0
                val ph = (time % cycle) / 1.4
                shader.setFloatUniform("shoot", ph.toFloat(), ((time / cycle).toLong() % 997).toFloat())
                shader.setFloatUniform("intensity", intensity)
                shader.setFloatUniform("style", style)
                shader.setFloatUniform("scan", if (look.backdrop.scanlines) 1f else 0f)
                shader.setFloatUniform("vignette", if (look.backdrop.vignette) 1f else 0f)
                shader.setFloatUniform("bg", p.background.red, p.background.green, p.background.blue)
                shader.setFloatUniform("accent", p.accent.red, p.accent.green, p.accent.blue)
                shader.setFloatUniform("accent2", p.accent2.red, p.accent2.green, p.accent2.blue)
                drawRect(brush)
            }
        },
    )
}

@Composable
private fun CanvasBackdrop(intensity: Float) {
    val td = rememberBackdropTime()
    val t = (td % 3600.0).toFloat() // only for the slow decorative motions below
    val style = backdropStyle()
    val a = Nx.Cyan
    val a2 = Nx.Magenta
    // Starfield for devices without shader support (Fire TV is Android 11 at most):
    // three depth layers drifting at different speeds, each star twinkling.
    val stars = remember {
        val r = kotlin.random.Random(7)
        List(150) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextInt(3).toFloat(), r.nextFloat() * 6.28f, 0.6f + r.nextFloat()) }
    }
    Canvas(Modifier.fillMaxSize()) {
        val k = intensity.coerceIn(0f, 2f)
        drawRect(Brush.radialGradient(listOf(a.copy(alpha = 0.2f * k), Color.Transparent), Offset(size.width * 0.25f, size.height * 0.2f), size.width * 0.8f))
        drawRect(Brush.radialGradient(listOf(a2.copy(alpha = 0.13f * k), Color.Transparent), Offset(size.width * 0.85f, size.height * 0.45f), size.width * 0.7f))
        when (style) {
            BackdropStyle.Grid -> {
                val horizon = size.height * 0.64f
                val cx = size.width / 2
                val line = a.copy(alpha = 0.2f * k)
                for (i in -8..8) drawLine(line, Offset(cx + i * size.width * 0.04f, horizon), Offset(cx + i * size.width * 0.35f, size.height), 1.5f)
                val phase = (t * 0.18f) % 1f
                for (i in 0 until 10) {
                    val f = (i + phase) / 10f
                    val y = horizon + (size.height - horizon) * f * f
                    drawLine(a.copy(alpha = (0.1f + 0.35f * f) * k), Offset(0f, y), Offset(size.width, y), 1.5f)
                }
                drawLine(a.copy(alpha = 0.4f * k), Offset(0f, horizon), Offset(size.width, horizon), 2f)
            }
            BackdropStyle.Waves -> for (i in 0 until 4) {
                var prev: Offset? = null
                val steps = 48
                for (s in 0..steps) {
                    val x = size.width * s / steps
                    val y = size.height * (0.55f + 0.06f * i + 0.05f * sin(x / size.width * (6 + i * 2) + t * (0.4f + i * 0.15f) + i))
                    val pt = Offset(x, y)
                    prev?.let { drawLine((if (i % 2 == 0) a else a2).copy(alpha = 0.35f * k), it, pt, 2f) }
                    prev = pt
                }
            }
            BackdropStyle.Stars -> {
                val unit = size.minDimension
                for (st in stars) {
                    val depth = st[2] // 0 far .. 2 near
                    val speed = 0.004f + depth * 0.007f
                    val x = (((st[0] - (td * speed) % 1.0) % 1.0 + 1.0) % 1.0).toFloat() * size.width
                    val y = st[1] * size.height
                    val tw = 0.55f + 0.45f * sin(((td * (0.8f + st[4])) % (2 * Math.PI)).toFloat() + st[3])
                    val radius = unit * (0.0016f + depth * 0.0011f) * st[4]
                    val col = if (st[3] > 5.6f) a2 else if (st[3] > 4.4f) a else Color.White
                    drawCircle(col.copy(alpha = (0.25f + depth * 0.22f) * tw * k.coerceAtMost(1.2f)), radius, Offset(x, y))
                }
                // An occasional shooting star (about every 11 s).
                val cycle = 11f
                val ph = (t % cycle) / 1.1f
                if (ph < 1f) {
                    val n = (t / cycle).toInt()
                    val sx = size.width * (0.2f + ((n * 37) % 60) / 100f)
                    val sy = size.height * (0.08f + ((n * 23) % 30) / 100f)
                    val dx = size.width * 0.25f * ph
                    val head = Offset(sx + dx, sy + dx * 0.35f)
                    drawLine(
                        Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.7f * (1 - ph) * k.coerceAtMost(1f))), Offset(head.x - unit * 0.12f, head.y - unit * 0.042f), head),
                        Offset(head.x - unit * 0.12f, head.y - unit * 0.042f), head, 2f,
                    )
                }
            }
            else -> {}
        }
    }
}

/** The backdrop style in use; the TV build always shows the starfield. */
private fun backdropStyle(): BackdropStyle = if (TvMode.enabled) BackdropStyle.Stars else LookState.look.backdrop.style

// ---------------------------------------------------------------------------
// Shapes + holo panel, from Customise > Panels.
// ---------------------------------------------------------------------------

/** The panel shape, as configured (angled cut / rounded / square / pill). */
fun nexusShape(scale: Float = 1f): Shape {
    val s = LookState.look.shape
    val size = (s.cornerSize * scale).dp
    return when (s.corners) {
        CornerStyle.Cut -> CutCornerShape(topStart = size, bottomEnd = size)
        CornerStyle.Round -> RoundedCornerShape(size)
        CornerStyle.Square -> RectangleShape
        CornerStyle.Pill -> RoundedCornerShape(50)
    }
}

/** Kept for call sites that used the original constant. */
val HoloShape: Shape get() = nexusShape()

/**
 * One shared clock for animated borders, advanced by [NeonClockDriver] (once,
 * at the app root) only while a neon style is in use. Panels read it in the
 * draw phase, so it only redraws -- never recomposes -- the panels.
 */
object NeonClock {
    var time by mutableFloatStateOf(0f)
}

@Composable
fun NeonClockDriver() {
    val look = LookState.look
    val needed = look.motion.animations && (look.shape.borderStyle == BorderStyle.Neon ||
        (look.home.blocks + look.home.pages.flatMap { it.blocks }).any { b -> b is com.eoinknd16.nexus.look.HomeBlock.Tiles && b.tiles.any { it.border?.style == BorderStyle.Neon } } ||
        look.home.dock.items.any { it.border?.style == BorderStyle.Neon } ||
        look.home.tileSkin.animated ||
        (look.home.blocks + look.home.pages.flatMap { it.blocks }).any { b -> b is com.eoinknd16.nexus.look.HomeBlock.Tiles && b.tiles.any { it.skin?.animated == true } })
    LaunchedEffect(needed, look.motion.speed) {
        if (!needed) return@LaunchedEffect
        var prev = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                // Wrapped so a Float that runs for days never gets too coarse to advance.
                NeonClock.time = (NeonClock.time + (now - prev) / 1_000_000_000f * look.motion.speed) % 3600f
                prev = now
            }
        }
    }
}

/**
 * The holo panel: translucent fill, configurable shape, and a rim in any of
 * the border styles (Customise › Panels, or per tile via [override]).
 * Glow is drawn before the clip so it can spill outside the panel.
 */
fun Modifier.holoPanel(accent: Color = Nx.Cyan, glow: Float = 0.35f, override: BorderOverride? = null, shapeOverride: Shape? = null): Modifier {
    val s = LookState.look.shape
    val p = LookState.palette
    val shape = shapeOverride ?: nexusShape()
    val style = override?.style ?: if (!s.gradientBorder && s.borderStyle == BorderStyle.Gradient) BorderStyle.Solid else s.borderStyle
    val width = (override?.width ?: s.borderWidth).coerceAtLeast(0f)
    val rimColor = override?.color?.let { p.slot(it) } ?: if (s.borderColor == "accent") accent else p.slot(s.borderColor)
    val glowAmount = ((override?.glow ?: s.glow) * (glow / 0.35f)).coerceIn(0f, 1.5f)
    val glowRadius = s.glowRadius + if (style == BorderStyle.Glow) 6f else 0f
    val neonPeriod = s.neonSpeed.coerceIn(0.5f, 30f)
    val sheen = LookState.look.motion.sheen

    return this
        .drawBehind {
            if (glowRadius <= 0f || glowAmount <= 0f) return@drawBehind
            val outline = shape.createOutline(size, layoutDirection, this)
            // Three soft passes, widest + faintest first.
            for (i in 3 downTo 1) {
                drawOutline(outline, rimColor.copy(alpha = 0.07f * glowAmount * (4 - i)), style = Stroke(width = (glowRadius * i / 1.5f).dp.toPx()))
            }
        }
        .clip(shape)
        .background(Brush.verticalGradient(listOf(Nx.Panel, Nx.Panel.copy(alpha = (Nx.Panel.alpha + 0.1f).coerceAtMost(1f)))))
        .drawWithContent {
            drawContent()
            if (sheen) {
                // Light from the direction the phone is tipped: a soft glint
                // across the glass, and a brighter catch on the facing rim.
                val lx = size.width * (0.5f - Tilt.x * 0.7f)
                val ly = size.height * (0.15f - Tilt.y * 0.7f)
                drawRect(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.075f), Color.White.copy(alpha = 0.02f), Color.Transparent),
                        center = Offset(lx, ly), radius = maxOf(size.width, size.height) * 0.75f,
                    ),
                )
                if (width > 0f && style != BorderStyle.None) {
                    val outline = shape.createOutline(size, layoutDirection, this)
                    drawOutline(
                        outline,
                        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent), center = Offset(lx, ly), radius = maxOf(size.width, size.height) * 0.55f),
                        style = Stroke(width.dp.toPx() * 2f),
                    )
                }
            }
            if (width <= 0f || style == BorderStyle.None || style == BorderStyle.Glow) return@drawWithContent
            val outline = shape.createOutline(size, layoutDirection, this)
            val w = width.dp.toPx() * (if (style == BorderStyle.Double) 1f else 2f) // stroke is centred on the clipped edge
            when (style) {
                BorderStyle.Gradient -> drawOutline(outline, Brush.linearGradient(listOf(rimColor.copy(alpha = 0.9f), rimColor.copy(alpha = 0.15f), Nx.Magenta.copy(alpha = 0.5f))), style = Stroke(w))
                BorderStyle.Solid -> drawOutline(outline, rimColor.copy(alpha = 0.75f), style = Stroke(w))
                BorderStyle.Dashed -> drawOutline(outline, rimColor.copy(alpha = 0.8f), style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 6.dp.toPx()))))
                BorderStyle.Double -> {
                    drawOutline(outline, rimColor.copy(alpha = 0.8f), style = Stroke(w * 2))
                    val inset = (width * 3 + 2).dp.toPx()
                    val inner = shape.createOutline(androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2), layoutDirection, this)
                    translate(inset, inset) { drawOutline(inner, rimColor.copy(alpha = 0.45f), style = Stroke(width.dp.toPx())) }
                }
                BorderStyle.Neon -> {
                    // A bright arc chasing round the rim.
                    val phase = (NeonClock.time / neonPeriod) % 1f
                    val c2 = Nx.Magenta
                    val stops = listOf(0f to rimColor.copy(alpha = 0.15f), 0.35f to rimColor, 0.5f to c2, 0.65f to rimColor, 1f to rimColor.copy(alpha = 0.15f))
                    val rotated = stops.map { (f, c) -> ((f + phase) % 1f) to c }.sortedBy { it.first }
                    val brush = Brush.sweepGradient(*rotated.toTypedArray(), center = Offset(size.width / 2, size.height / 2))
                    drawOutline(outline, brush, style = Stroke(w * 1.4f))
                }
                else -> {}
            }
            if (s.brackets && s.glow > 0f && style != BorderStyle.Neon) {
                val l = 14.dp.toPx()
                val bw = 2.dp.toPx()
                val c = rimColor.copy(alpha = (0.4f + glowAmount).coerceAtMost(1f))
                drawLine(c, Offset(size.width - l * 1.6f, 0f), Offset(size.width, 0f), bw * 2, StrokeCap.Square)
                drawLine(c, Offset(size.width, 0f), Offset(size.width, l), bw * 2, StrokeCap.Square)
                drawLine(c, Offset(0f, size.height), Offset(l * 1.6f, size.height), bw * 2, StrokeCap.Square)
                drawLine(c, Offset(0f, size.height - l), Offset(0f, size.height), bw * 2, StrokeCap.Square)
            }
        }
}

// ---- Motion helpers (Customise › Motion: speed + bounce) -------------------------

/** A spring tuned by the user's bounce and speed settings. */
fun <T> nexusSpring(): androidx.compose.animation.core.SpringSpec<T> {
    val m = LookState.look.motion
    val damping = (1f - m.bounce.coerceIn(0f, 1f) * 0.65f) // 1.0 (no bounce) .. 0.35 (bouncy)
    return spring(dampingRatio = damping, stiffness = 500f * m.speed.coerceIn(0.25f, 4f) * m.speed.coerceIn(0.25f, 4f))
}

/** Duration scaled by the user's speed setting. */
fun nexusMs(base: Int): Int = (base / LookState.look.motion.speed.coerceIn(0.25f, 4f)).toInt().coerceAtLeast(1)

/**
 * True on the home screen, where panels, labels and buttons follow the theme's own HUD styling
 * (borders, glow, brackets). Everywhere else they use the calmer rebuilt look.
 */
val LocalClassicPanels = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
fun HoloPanel(
    modifier: Modifier = Modifier,
    accent: Color = Nx.Cyan,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalClassicPanels.current) { Column(modifier.holoPanel(accent).padding(padding), content = content); return }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp)
    val rim = if (accent == Nx.Cyan) com.eoinknd16.nexus.ui.Kit.Line else accent.copy(alpha = 0.35f)
    Column(modifier.clip(shape).background(com.eoinknd16.nexus.ui.Kit.Surface).border(1.dp, rim, shape).padding(padding), content = content)
}

/** Section heading: small caps label (the HUD "// LABEL" on the home screen). */
@Composable
fun HudLabel(text: String, modifier: Modifier = Modifier, color: Color = Nx.Cyan) {
    if (!LocalClassicPanels.current) {
        Text(
            text.uppercase(), modifier = modifier.padding(top = 4.dp), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.6.sp, color = if (color == Nx.Cyan) Nx.Muted else color,
        )
        return
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).background(color))
        Spacer(Modifier.width(8.dp))
        Text(hud(text), style = MaterialTheme.typography.labelSmall, color = color)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.5f), Color.Transparent))))
    }
}

// ---------------------------------------------------------------------------
// Pressables: scale on press + haptic, both from Customise > Motion.
// ---------------------------------------------------------------------------

@Composable
/**
 * Plain tap for big areas (scrims, panel backgrounds): no shrink, no buzz.
 * [onTap] null = just swallow taps so they don't reach what's behind.
 */
fun Modifier.plainTap(onTap: (() -> Unit)?): Modifier = pointerInput(onTap) {
    detectTapGestures(onTap = { onTap?.invoke() })
}

@Composable
fun Modifier.nexusPress(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    press: com.eoinknd16.nexus.look.SkinPress = com.eoinknd16.nexus.look.SkinPress.Squish,
): Modifier {
    val haptics = LocalHapticFeedback.current
    val motion = LookState.look.motion
    var pressed by remember { mutableStateOf(false) }
    val p by animateFloatAsState(
        if (pressed) 1f else 0f,
        if (motion.animations) nexusSpring() else snap(),
        label = "press",
    )
    val squish = motion.pressScale.coerceIn(0.8f, 1f)
    val pressLayer = Modifier.graphicsLayer {
        when (press) {
            com.eoinknd16.nexus.look.SkinPress.Squish -> { scaleX = 1f - (1f - squish) * p; scaleY = scaleX }
            com.eoinknd16.nexus.look.SkinPress.Sink -> { scaleX = 1f - 0.04f * p; scaleY = scaleX; translationY = 3.dp.toPx() * p; alpha = 1f - 0.12f * p }
            com.eoinknd16.nexus.look.SkinPress.Pop -> { scaleX = 1f + 0.06f * p; scaleY = scaleX }
            com.eoinknd16.nexus.look.SkinPress.Tilt -> { rotationX = 14f * p; scaleX = 1f - 0.03f * p; scaleY = scaleX; cameraDistance = 10f * density }
            com.eoinknd16.nexus.look.SkinPress.None -> {}
        }
    }
    // Fire TV / remotes: focusable, an outline + lift when focused,
    // OK/Enter to click and Menu for the long-press action.
    val tvFocus = if (TvMode.enabled) {
        var focused by remember { mutableStateOf(false) }
        val lift by animateFloatAsState(if (focused) 1.07f else 1f, nexusSpring(), label = "tvFocus")
        Modifier
            .scale(lift)
            .drawWithContent {
                drawContent()
                if (focused) {
                    val r = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx())
                    // The Nexus look: a solid outline in the text colour (white on dark themes, black on The Weekly).
                    drawRoundRect(Nx.Text.copy(alpha = 0.10f), cornerRadius = r)
                    drawRoundRect(Nx.Text, cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                }
            }
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { e ->
                if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyUp) return@onKeyEvent false
                when (e.key) {
                    androidx.compose.ui.input.key.Key.DirectionCenter, androidx.compose.ui.input.key.Key.Enter,
                    androidx.compose.ui.input.key.Key.NumPadEnter, androidx.compose.ui.input.key.Key.ButtonA -> { onClick(); true }
                    androidx.compose.ui.input.key.Key.Menu -> { onLongClick?.invoke(); onLongClick != null }
                    else -> false
                }
            }
            .focusable()
    } else Modifier
    return this
        .then(tvFocus)
        .then(pressLayer)
        .pointerInput(onClick, onLongClick, motion.haptics) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    tryAwaitRelease()
                    pressed = false
                },
                // Haptic on the tap itself, not on touch-down -- otherwise just
                // scrolling a list of tiles buzzes on every finger landing.
                onTap = {
                    if (motion.haptics) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
                onLongPress = onLongClick?.let { lp ->
                    { _: Offset ->
                        if (motion.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        lp()
                    }
                },
            )
        }
}

@Composable
fun HoloTile(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    sublabel: String? = null,
    accent: Color = Nx.Cyan,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val motion = LookState.look.motion
    val pulse = if (motion.pulse && motion.animations) {
        rememberInfiniteTransition(label = "pulse").animateFloat(
            0.25f, 0.55f, infiniteRepeatable(tween(nexusMs(2400)), RepeatMode.Reverse), label = "glow",
        ).value
    } else 0.35f
    Column(
        modifier
            .nexusPress(onClick, onLongClick)
            .holoPanel(accent, pulse)
            .padding(14.dp),
    ) {
        Box(
            Modifier.size(40.dp).clip(nexusShape(0.55f))
                .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.35f), accent.copy(alpha = 0.05f)))),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = accent) }
        Spacer(Modifier.height(12.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, color = Nx.Text, fontWeight = FontWeight.SemiBold, maxLines = 1)
        if (!sublabel.isNullOrBlank()) Text(hud(sublabel), style = MaterialTheme.typography.labelSmall, color = Nx.Muted, maxLines = 1)
    }
}

@Composable
fun NexusButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Color = Nx.Cyan,
    filled: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val a = if (enabled) accent else Nx.Muted
    if (!LocalClassicPanels.current) {
        // Rebuilt look: a pill. Filled = solid accent; otherwise quiet glass with accent text.
        val pill = androidx.compose.foundation.shape.CircleShape
        val neutral = accent == Nx.Cyan || accent == Nx.Muted
        Row(
            modifier.then(if (enabled) Modifier.nexusPress(onClick) else Modifier).clip(pill)
                .background(if (filled) a else Color.White.copy(alpha = 0.07f))
                .border(1.dp, if (filled) Color.Transparent else Color.White.copy(alpha = 0.08f), pill)
                .padding(horizontal = 18.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val fg = when { filled -> Color.White; !enabled -> Nx.Muted; neutral -> Nx.Text; else -> a }
            if (icon != null) { Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
            Text(text, fontSize = 14.sp, color = fg, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        return
    }
    val shape = nexusShape(0.6f)
    Row(
        modifier
            .then(if (enabled) Modifier.nexusPress(onClick) else Modifier)
            .clip(shape)
            .background(if (filled) a.copy(alpha = 0.9f) else a.copy(alpha = 0.10f))
            .border(1.dp, a.copy(alpha = 0.7f), shape)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (filled) Nx.Void else a, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(hud(text), style = MaterialTheme.typography.labelMedium, color = if (filled) Nx.Void else a, fontWeight = FontWeight.Bold)
    }
}

/** Thin progress line with a glowing head. */
@Composable
fun GlowProgress(fraction: Float, modifier: Modifier = Modifier, color: Color = Nx.Cyan) {
    Canvas(modifier.height(3.dp)) {
        drawRect(color.copy(alpha = 0.15f))
        val w = size.width * fraction.coerceIn(0f, 1f)
        drawRect(Brush.horizontalGradient(listOf(color.copy(alpha = 0.4f), color)), size = size.copy(width = w))
        drawCircle(color, radius = size.height * 1.6f, center = Offset(w, size.height / 2))
    }
}


/** True on Fire TV / Android TV (or the TV build): remote-friendly focus everywhere. */
object TvMode {
    var enabled: Boolean = false
}
