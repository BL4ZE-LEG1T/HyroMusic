package hyro.music.bish4l.ui.component

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import hyro.music.bish4l.BuildConfig
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.intellij.lang.annotations.Language
import kotlin.math.roundToInt

// =========================================================================
// ONBOARDING BLUE PALETTE (Referencing centralized OnboardingPalette)
// =========================================================================
val OnboardingInk = OnboardingPalette.ink             // #01061F (darkest base / navy shadow)
val OnboardingLapis = OnboardingPalette.lapis         // #031145 (deep shadow)
val OnboardingStorm = OnboardingPalette.storm         // #0A2A9E (navy shadow transition)
val OnboardingHanada1 = OnboardingPalette.primary     // #0049FD (main band color 1)
val OnboardingHanada2 = OnboardingPalette.midBlue     // #1769FF (main band color 2)
val OnboardingHighlight = OnboardingPalette.highlight // #A8D8FF (soft glow edge / highlight)
val OnboardingCyanAccent = OnboardingPalette.titleAccent // #4D8DFF

private val inkR = OnboardingPalette.ink.red
private val inkG = OnboardingPalette.ink.green
private val inkB = OnboardingPalette.ink.blue

private val lapisR = OnboardingPalette.lapis.red
private val lapisG = OnboardingPalette.lapis.green
private val lapisB = OnboardingPalette.lapis.blue

private val stormR = OnboardingPalette.storm.red
private val stormG = OnboardingPalette.storm.green
private val stormB = OnboardingPalette.storm.blue

private val primaryR = OnboardingPalette.primary.red
private val primaryG = OnboardingPalette.primary.green
private val primaryB = OnboardingPalette.primary.blue

private val midBlueR = OnboardingPalette.midBlue.red
private val midBlueG = OnboardingPalette.midBlue.green
private val midBlueB = OnboardingPalette.midBlue.blue

private val lightBlueR = OnboardingPalette.lightBlue.red
private val lightBlueG = OnboardingPalette.lightBlue.green
private val lightBlueB = OnboardingPalette.lightBlue.blue

private val highlightR = OnboardingPalette.highlight.red
private val highlightG = OnboardingPalette.highlight.green
private val highlightB = OnboardingPalette.highlight.blue

private val whiteCoreR = OnboardingPalette.whiteCore.red
private val whiteCoreG = OnboardingPalette.whiteCore.green
private val whiteCoreB = OnboardingPalette.whiteCore.blue

const val SLAT_COUNT = 32

// =========================================================================
// DEVICE TIERING & PERFORMANCE MANAGEMENT
// =========================================================================
enum class DeviceTier(
    val resolutionScale: Float,
    val targetFps: Int,
    val animSlat: Boolean,
    val useStaticFallback: Boolean
) {
    LOW(resolutionScale = 0.35f, targetFps = 24, animSlat = false, useStaticFallback = false),
    MID(resolutionScale = 0.50f, targetFps = 30, animSlat = true, useStaticFallback = false),
    HIGH(resolutionScale = 0.75f, targetFps = 60, animSlat = true, useStaticFallback = false);

    val targetFrameIntervalNanos: Long
        get() = 1_000_000_000L / targetFps
}

object DeviceTierDetector {
    @Volatile
    var debugTierOverride: DeviceTier? = null

    private var cachedTier: DeviceTier? = null

    fun getTier(context: Context): DeviceTier {
        if (BuildConfig.DEBUG) {
            debugTierOverride?.let { return it }
        }
        cachedTier?.let { return it }

        val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo().apply {
            actManager?.getMemoryInfo(this)
        }
        val isLowRam = actManager?.isLowRamDevice == true
        val totalRamGb = memInfo.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val cores = Runtime.getRuntime().availableProcessors()

        val tier = when {
            isLowRam || totalRamGb < 4.0 || cores <= 4 -> DeviceTier.LOW
            totalRamGb < 8.0 -> DeviceTier.MID
            else -> DeviceTier.HIGH
        }
        cachedTier = tier
        return tier
    }

    fun resetCache() {
        cachedTier = null
    }
}

@Composable
fun rememberDeviceTier(): DeviceTier {
    val context = LocalContext.current.applicationContext
    return remember { DeviceTierDetector.getTier(context) }
}

// =========================================================================
// STATIC GRAIN NOISE TEXTURE (TILED BITMAP SHADER)
// =========================================================================
private var cachedNoiseBitmap: Bitmap? = null

private fun getOrCreateNoiseBitmap(): Bitmap {
    cachedNoiseBitmap?.let { return it }
    val size = 128
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(size * size)
    val random = java.util.Random(1337L)
    for (i in pixels.indices) {
        val v = random.nextInt(256)
        pixels[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
    bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
    cachedNoiseBitmap = bitmap
    return bitmap
}

@Composable
fun rememberNoiseShader(): ShaderBrush {
    return remember {
        val bmp = getOrCreateNoiseBitmap()
        val s = BitmapShader(
            bmp,
            Shader.TileMode.REPEAT,
            Shader.TileMode.REPEAT
        )
        ShaderBrush(s)
    }
}

// =========================================================================
// STATIC SLAT SEAMS OVERLAY (CACHED IN COMPOSE DRAW PHASE)
// =========================================================================
@Composable
private fun SlatSeamsOverlay(
    collapse: () -> Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val strokeWidthPx = 1.5.dp.toPx()
                val slatWidth = size.width / SLAT_COUNT
                val seamBrush = Brush.verticalGradient(
                    0.00f to OnboardingInk.copy(alpha = 0.35f),
                    0.38f to OnboardingInk.copy(alpha = 0.30f),
                    0.70f to OnboardingInk.copy(alpha = 0.05f),
                    0.82f to Color.Transparent,
                    1.00f to Color.Transparent
                )
                onDrawBehind {
                    val c = collapse()
                    if (c < 0.99f) {
                        val seamAlpha = (1f - c).coerceIn(0f, 1f)
                        for (i in 1 until SLAT_COUNT) {
                            val x = i * slatWidth
                            drawLine(
                                brush = seamBrush,
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = strokeWidthPx,
                                alpha = seamAlpha
                            )
                        }
                    }
                }
            }
    )
}

// =========================================================================
// STATIC GRAIN OVERLAY
// =========================================================================
@Composable
private fun GrainOverlay(
    noiseShader: ShaderBrush,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    brush = noiseShader,
                    alpha = 0.045f,
                    blendMode = BlendMode.Overlay
                )
            }
    )
}

// =========================================================================
// AGSL SHADER: CHOREOGRAPHED LIGHT RIBBONS WITH UNORGANIZED SLATS
// =========================================================================
@Language("AGSL")
private const val WELCOME_RIBBONS_SHADER = """
    uniform float2 u_resolution;
    uniform float u_time;
    uniform float3 u_ink;
    uniform float3 u_lapis;
    uniform float3 u_storm;
    uniform float3 u_primary;
    uniform float3 u_midBlue;
    uniform float3 u_lightBlue;
    uniform float3 u_highlight;
    uniform float3 u_whiteCore;

    uniform float u_intro;
    uniform float2 u_touch;
    uniform float u_touchStrength;
    uniform float2 u_tilt;
    uniform float u_surge;
    uniform float u_collapse;
    uniform float u_animSlat;

    const float slatCount = 32.0;

    float hash1(float n) {
        float p = fract(n * 0.1031);
        p *= p + 33.33;
        p *= p + p;
        return fract(p);
    }

    float3 evalColorRamp(float w, float3 inkColor, float3 lapisColor, float3 stormColor, float3 primaryColor, float3 midBlueColor, float3 lightBlueColor, float3 highlightColor, float3 whiteCoreColor) {
        if (w <= 0.001) return float3(0.0);
        float3 c;
        if (w < 0.20) {
            c = mix(inkColor, lapisColor, w / 0.20);
        } else if (w < 0.42) {
            c = mix(lapisColor, stormColor, (w - 0.20) / 0.22);
        } else if (w < 0.68) {
            c = mix(stormColor, primaryColor, (w - 0.42) / 0.26);
        } else if (w < 0.86) {
            c = mix(primaryColor, midBlueColor, (w - 0.68) / 0.18);
        } else if (w < 0.94) {
            c = mix(midBlueColor, lightBlueColor, (w - 0.86) / 0.08);
        } else {
            c = mix(lightBlueColor, highlightColor, (w - 0.94) / 0.06);
        }
        float core = pow(w, 3.5);
        c += whiteCoreColor * (core * 0.95);
        return c;
    }

    float smootherstep(float edge0, float edge1, float x) {
        float uVal = clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
        return uVal * uVal * uVal * (uVal * (uVal * 6.0 - 15.0) + 10.0);
    }

    float evalRibbonField(float2 sampleCoords, float tVal, float aspectVal, float surgeVal, float collapseVal, float2 tiltOffset, float tProg) {
        float2 wuv = sampleCoords + 0.08 * sin(sampleCoords.yx * 3.0 + tVal * float2(0.9, 0.7));
        float2 p = wuv;
        p.x = (wuv.x - 0.5) * aspectVal + tiltOffset.x;
        p.y += tiltOffset.y;

        float blurScale = mix(1.0, 1.8, tProg);

        // Ribbon 1: main sweeping ribbon
        float2 c1 = float2((-0.26 + 0.08 * sin(tVal * 0.8)) * aspectVal, -0.10 + 0.06 * cos(tVal * 0.7));
        c1.y = mix(c1.y, -0.22, collapseVal);
        float r1 = 0.65 + 0.06 * sin(tVal * 0.9 + 1.0);
        float d1 = abs(length(p - c1) - r1);
        float theta1 = atan(p.y - c1.y, p.x - c1.x);
        float u1 = clamp((theta1 - 0.35) / 1.9, 0.0, 1.0);
        float w1 = mix(0.025, 0.16, u1) * (1.0 + 0.35 * surgeVal) * blurScale;
        float taper1 = smoothstep(0.0, 0.22, u1) * (1.0 - smoothstep(0.78, 1.0, u1));
        float intensity1 = exp(-d1 * d1 / (w1 * w1)) * taper1;

        // Ribbon 2: counter sweeping ribbon
        float2 c2 = float2((0.78 + 0.07 * cos(tVal * 0.85 + 2.0)) * aspectVal, -0.05 + 0.05 * sin(tVal * 0.75 + 1.5));
        c2.y = mix(c2.y, -0.25, collapseVal);
        float r2 = 0.82 + 0.07 * cos(tVal * 0.8 + 2.5);
        float d2 = abs(length(p - c2) - r2);
        float theta2 = atan(p.y - c2.y, p.x - c2.x);
        float u2 = clamp((theta2 - 1.1) / 1.7, 0.0, 1.0);
        float w2 = mix(0.14, 0.022, u2) * (1.0 + 0.35 * surgeVal) * blurScale;
        float taper2 = smoothstep(0.0, 0.20, u2) * (1.0 - smoothstep(0.80, 1.0, u2));
        float intensity2 = exp(-d2 * d2 / (w2 * w2)) * taper2;

        // Ribbon 3: soft luminous accent fold (always evaluated, never dropped)
        float2 c3 = float2((0.14 + 0.06 * sin(tVal * 0.95 + 4.0)) * aspectVal, -0.32 + 0.04 * cos(tVal * 0.65 + 3.0));
        c3.y = mix(c3.y, -0.20, collapseVal);
        float r3 = 0.72 + 0.05 * sin(tVal * 0.7 + 0.5);
        float d3 = abs(length(p - c3) - r3);
        float theta3 = atan(p.y - c3.y, p.x - c3.x);
        float u3 = clamp((theta3 - 0.55) / 1.9, 0.0, 1.0);
        float w3 = mix(0.03, 0.13, u3) * (1.0 + 0.35 * surgeVal) * blurScale;
        float taper3 = smoothstep(0.0, 0.20, u3) * (1.0 - smoothstep(0.82, 1.0, u3));
        float intensity3 = exp(-d3 * d3 / (w3 * w3)) * taper3 * 0.85;

        float total = intensity1 + intensity2 + intensity3;
        total = mix(total, smoothstep(0.0, 1.0, total), tProg * 0.5);
        return total;
    }

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / u_resolution;
        float aspect = u_resolution.x / u_resolution.y;

        // Slow drift loop (~18s cycle)
        float tDrift = u_time * 0.349;

        // Progressive blur & transition factor: 0 at top, 1 at bottom edge
        float t = smoothstep(0.38, 0.80, uv.y);
        float slatDissolve = 1.0 - t;

        // Parallax tilt offsets (depth layers: 1x background, 2x ribbons)
        float2 tiltOffset1 = u_tilt * 0.008;
        float2 tiltOffset2 = u_tilt * 0.016;

        // Per-slat cheap randomness without sin
        float slatIdx = floor(uv.x * slatCount);
        float h1 = hash1(slatIdx);
        float h2 = hash1(slatIdx + 17.0);
        float h3 = hash1(slatIdx + 41.0);

        float xAmp = 0.04;
        float yAmp = 0.042;

        float2 uvSample = uv;
        uvSample.x += (h1 - 0.5) * (xAmp * slatDissolve);
        if (u_animSlat > 0.5) {
            uvSample.y += (h2 - 0.5) * (yAmp * slatDissolve) * (1.0 + 0.35 * sin(u_time * 0.35 + h3 * 6.2831853));
        } else {
            uvSample.y += (h2 - 0.5) * (yAmp * slatDissolve);
        }

        // Touch-reactive domain warp (nearby ribbons bend slightly toward finger)
        float2 touchNorm = u_touch / u_resolution;
        float2 touchOffset = touchNorm - uvSample;
        float touchDistPx = length(fragCoord - u_touch);
        float touchRadiusPx = u_resolution.x * 0.42;
        float touchBloom = exp(-touchDistPx * touchDistPx / (touchRadiusPx * touchRadiusPx)) * u_touchStrength;
        float touchLen = length(touchOffset);
        if (touchLen > 0.001) {
            uvSample += (touchOffset / touchLen) * (0.035 * touchBloom);
        }

        // Warm-down of the white core: shift toward #A8D8FF then #1769FF / #0049FD as t rises
        float3 coolBlue = u_highlight;
        float3 warmedHighlight;
        if (t < 0.5) {
            warmedHighlight = mix(u_whiteCore, coolBlue, t * 2.0);
        } else {
            warmedHighlight = mix(coolBlue, u_midBlue, (t - 0.5) * 2.0);
        }
        float3 highlightCol = mix(warmedHighlight, u_primary, u_collapse);

        // Single analytical sample with per-slat offsets (1 sample per pixel, no 7-tap loop!)
        float ribbonInt = evalRibbonField(uvSample, tDrift, aspect, u_surge, u_collapse, tiltOffset2, t);
        float3 accumRibbons = evalColorRamp(ribbonInt, u_ink, u_lapis, u_storm, u_primary, u_midBlue, u_lightBlue, highlightCol, u_whiteCore);

        // Surge brightness scale
        accumRibbons *= (1.0 + 0.60 * u_surge);

        // Touch bloom glow at finger position
        accumRibbons += (u_whiteCore * 0.35 + u_primary * 0.55) * touchBloom;

        // Background glow parallax (layer 1)
        float bgGlow = exp(-length(uv - float2(0.5, 0.25) - tiltOffset1) * 2.2);
        accumRibbons += u_lapis * (bgGlow * 0.25);

        // Soft bloom tail: gentle glow of icon blue mixed with lapis bleeding below main band
        float dyBloom = (uv.y - 0.62) / 0.16;
        float bloom = ribbonInt * 0.35 * exp(-dyBloom * dyBloom);
        float3 bloomTint = mix(u_midBlue, u_lapis, 0.25);
        accumRibbons += bloomTint * bloom;

        // Stage 1: Fade BRIGHTNESS with smootherstep(0.48, 0.86) so white core cools to icon blue then ink
        float bStart = mix(0.48, 0.05, u_collapse);
        float bEnd = mix(0.86, 0.33, u_collapse);
        float brightnessFade = 1.0 - smootherstep(bStart, bEnd, uv.y);
        accumRibbons *= brightnessFade;

        // Per-slat subtle brightness variation
        accumRibbons *= mix(0.9, 1.1, h3);

        // Tone-map: 1 - exp(-accumRibbons) (restores the bright white-grey core)
        float3 mappedCol = float3(1.0) - exp(-accumRibbons);

        // Stage 2: Blend to ink base using smoothstep(0.62, 0.92) with power 1.4 for a long gentle tail
        float inkStart = mix(0.62, 0.15, u_collapse);
        float inkEnd = mix(0.92, 0.40, u_collapse);
        float inkFactor = pow(smoothstep(inkStart, inkEnd, uv.y), 1.4);
        float3 outCol = mix(mappedCol, u_ink, inkFactor);

        // Plain fade-in of the whole background (about 500ms alpha 0 to 1 from ink base)
        outCol = mix(u_ink, outCol, u_intro);

        return half4(clamp(outCol, 0.0, 1.0), 1.0);
    }
"""

// =========================================================================
// AGSL SHADER: THIN CALM RIBBON (PAGES 2 & 3)
// =========================================================================
@Language("AGSL")
private const val THIN_BLUE_RIBBON_SHADER = """
    uniform float2 u_resolution;
    uniform float u_time;
    uniform float3 u_ink;
    uniform float3 u_lapis;
    uniform float3 u_storm;
    uniform float3 u_primary;

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / u_resolution;
        float aspect = u_resolution.x / u_resolution.y;

        // Slow calm drift (~20s cycle)
        float t = u_time * 0.314;

        // Domain warp on uv for gentle liquid motion
        float2 wuv = uv;
        wuv += 0.06 * sin(uv.yx * 3.0 + t * float2(0.8, 0.6));

        float2 p = wuv;
        p.x = (wuv.x - 0.5) * aspect;

        // Single soft ribbon across the top ~22%
        float2 c = float2((0.15 + 0.06 * sin(t * 0.7)) * aspect, -0.22 + 0.04 * cos(t * 0.6));
        float r = 0.52 + 0.05 * sin(t * 0.8);
        float d = abs(length(p - c) - r);

        // Soft ribbon body without hard edges
        float w = 0.12;
        float intensity = exp(-d * d / (w * w));

        // Calm palette ramp capped at icon blue (no highlight, low brightness)
        float3 ribbonCol;
        if (intensity < 0.28) {
            ribbonCol = mix(u_ink, u_lapis, intensity / 0.28);
        } else if (intensity < 0.65) {
            ribbonCol = mix(u_lapis, u_storm, (intensity - 0.28) / 0.37);
        } else {
            ribbonCol = mix(u_storm, u_primary, (intensity - 0.65) / 0.35);
        }

        // Tone-map gently
        float3 mappedCol = float3(1.0) - exp(-ribbonCol);

        // Fully faded to ink by ~33% height
        float fadeMask = 1.0 - smoothstep(0.04, 0.33, uv.y);
        float3 outCol = mix(u_ink, mappedCol, fadeMask);

        return half4(clamp(outCol, 0.0, 1.0), 1.0);
    }
"""

// =========================================================================
// ENHANCED STATIC FALLBACK FOR LOW TIER / API < 33
// =========================================================================
@Composable
private fun WelcomeRibbonsStaticFallback(
    modifier: Modifier = Modifier,
    surge: () -> Float,
    collapse: () -> Float,
    noiseShader: ShaderBrush,
    content: @Composable () -> Unit
) {
    val introAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        introAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 500,
                easing = FastOutSlowInEasing
            )
        )
    }

    val infiniteTransition = rememberInfiniteTransition(label = "ribbonsFallback")
    val driftFraction by infiniteTransition.animateFloat(
        initialValue = -0.04f,
        targetValue = 0.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(12000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ribbonsDrift"
    )

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = driftFraction * size.width
                }
                .drawBehind {
                    drawRect(OnboardingInk)
                    val alpha = introAnim.value
                    val w = size.width
                    val h = size.height
                    val cVal = collapse()
                    val sVal = surge()

                    val cY1 = (0.22f - 0.14f * cVal).coerceAtLeast(0.06f)
                    val cY2 = (0.30f - 0.18f * cVal).coerceAtLeast(0.08f)
                    val rad1 = (w * (0.55f - 0.15f * cVal) * (1f + 0.15f * sVal)).coerceAtLeast(w * 0.35f)
                    val rad2 = (w * (0.50f - 0.15f * cVal) * (1f + 0.15f * sVal)).coerceAtLeast(w * 0.30f)
                    val fStart = (0.48f - 0.40f * cVal).coerceIn(0.05f, 0.48f)
                    val fEnd = (0.62f - 0.29f * cVal).coerceIn(0.20f, 0.62f)

                    // Curved ribbon 1
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to OnboardingPalette.whiteCore.copy(alpha = 0.85f * (1f - 0.4f * cVal) * alpha),
                            0.15f to OnboardingPalette.highlight.copy(alpha = 0.80f * alpha),
                            0.28f to OnboardingPalette.lightBlue.copy(alpha = 0.75f * alpha),
                            0.45f to OnboardingPalette.midBlue.copy(alpha = 0.70f * alpha),
                            0.65f to OnboardingPalette.primary.copy(alpha = 0.55f * alpha),
                            0.85f to OnboardingPalette.storm.copy(alpha = 0.35f * alpha),
                            1.0f to Color.Transparent,
                            center = Offset(w * 0.35f, h * cY1),
                            radius = rad1
                        ),
                        radius = rad1,
                        center = Offset(w * 0.35f, h * cY1)
                    )

                    // Curved ribbon 2
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to OnboardingPalette.whiteCore.copy(alpha = 0.75f * (1f - 0.4f * cVal) * alpha),
                            0.15f to OnboardingPalette.highlight.copy(alpha = 0.70f * alpha),
                            0.28f to OnboardingPalette.lightBlue.copy(alpha = 0.65f * alpha),
                            0.45f to OnboardingPalette.midBlue.copy(alpha = 0.60f * alpha),
                            0.65f to OnboardingPalette.primary.copy(alpha = 0.45f * alpha),
                            0.90f to OnboardingPalette.storm.copy(alpha = 0.25f * alpha),
                            1.0f to Color.Transparent,
                            center = Offset(w * 0.68f, h * cY2),
                            radius = rad2
                        ),
                        radius = rad2,
                        center = Offset(w * 0.68f, h * cY2)
                    )

                    // Fade bottom ~40% to ink
                    drawRect(
                        brush = Brush.verticalGradient(
                            fStart to Color.Transparent,
                            fEnd to OnboardingInk,
                            1.0f to OnboardingInk
                        )
                    )
                }
        )

        // Static slats overlay
        SlatSeamsOverlay(collapse = collapse)

        // Static grain overlay
        GrainOverlay(noiseShader = noiseShader)

        // Content
        content()
    }
}

// =========================================================================
// WELCOME RIBBONS BACKGROUND COMPOSABLE
// =========================================================================
@Composable
fun WelcomeRibbonsBackground(
    modifier: Modifier = Modifier,
    isFrozen: Boolean = false,
    surge: () -> Float = { 0f },
    collapse: () -> Float = { 0f },
    content: @Composable () -> Unit = {}
) {
    val tier = rememberDeviceTier()
    val noiseShader = rememberNoiseShader()
    // Remote Config kill switch `disable_runtime_shaders`: use the gradient fallback.
    val shadersDisabled = hyro.music.bish4l.utils.RemoteFlags.flags.collectAsState().value.disableRuntimeShaders

    // Keep every RuntimeShader-typed value inside the SDK_INT gate. Reading a generic
    // value (remember / Pair destructuring) makes Kotlin emit `check-cast RuntimeShader`
    // even when the value is null, and on API < 33 that class does not exist, which can
    // throw NoClassDefFoundError. The RuntimeShader code lives in @RequiresApi(33) helpers.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !shadersDisabled &&
        (!tier.useStaticFallback || tier != DeviceTier.LOW)
    ) {
        val shader = remember { createRuntimeShaderOrNull(WELCOME_RIBBONS_SHADER, "WelcomeRibbons") }
        if (shader != null) {
            WelcomeRibbonsShaderBackground(
                shader = shader,
                tier = tier,
                noiseShader = noiseShader,
                modifier = modifier,
                isFrozen = isFrozen,
                surge = surge,
                collapse = collapse,
                content = content
            )
            return
        }
    }

    // Enhanced Static Fallback (for API < 33 / compile fallback)
    WelcomeRibbonsStaticFallback(
        modifier = modifier,
        surge = surge,
        collapse = collapse,
        noiseShader = noiseShader,
        content = content
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun WelcomeRibbonsShaderBackground(
    shader: RuntimeShader,
    tier: DeviceTier,
    noiseShader: ShaderBrush,
    modifier: Modifier,
    isFrozen: Boolean,
    surge: () -> Float,
    collapse: () -> Float,
    content: @Composable () -> Unit
) {
    val shaderBrush = remember(shader) { ShaderBrush(shader) }

    val timeState = remember { mutableFloatStateOf(10.0f) }
    val lifecycleOwner = LocalLifecycleOwner.current

    // 1. Entrance animation (fade-in 0 -> 1 over 500ms from ink base)
    val introAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        introAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 500,
                easing = FastOutSlowInEasing
            )
        )
    }

    // 2. Touch-reactive bloom
    var touchPx by remember { mutableStateOf(Offset(-1000f, -1000f)) }
    val touchStrengthAnim = remember { Animatable(0f) }
    val coroutineScope = rememberCoroutineScope()

    // 3. Tilt parallax (sensor with low-pass filter alpha 0.1)
    val context = LocalContext.current
    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        if (sensorManager == null || sensor == null) {
            onDispose { }
        } else {
            var filteredX = 0f
            var filteredY = 0f
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent?) {
                    if (event == null) return
                    val targetX: Float
                    val targetY: Float
                    if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                        targetX = (event.values.getOrNull(0) ?: 0f).coerceIn(-1f, 1f)
                        targetY = (event.values.getOrNull(1) ?: 0f).coerceIn(-1f, 1f)
                    } else {
                        targetX = ((event.values.getOrNull(0) ?: 0f) / 9.8f).coerceIn(-1f, 1f)
                        targetY = ((event.values.getOrNull(1) ?: 0f) / 9.8f).coerceIn(-1f, 1f)
                    }
                    filteredX += 0.1f * (targetX - filteredX)
                    filteredY += 0.1f * (targetY - filteredY)
                    tiltX = filteredX
                    tiltY = filteredY
                }

                override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {}
            }

            sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
            onDispose {
                sensorManager.unregisterListener(listener)
            }
        }
    }

    // 4. Running float time accumulation with FPS throttling based on tier (frozen during slide)
    val targetIntervalNanos = tier.targetFrameIntervalNanos
    LaunchedEffect(lifecycleOwner, tier, isFrozen) {
        if (isFrozen) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var runningTime = timeState.floatValue
            var lastDrawNanos = 0L
            var lastClockNanos = -1L

            while (isActive) {
                withInfiniteAnimationFrameNanos { frameTimeNanos ->
                    if (lastClockNanos < 0L) {
                        lastClockNanos = frameTimeNanos
                        lastDrawNanos = frameTimeNanos
                        return@withInfiniteAnimationFrameNanos
                    }

                    val elapsed = frameTimeNanos - lastDrawNanos
                    if (elapsed >= targetIntervalNanos) {
                        val dt = ((frameTimeNanos - lastClockNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                        runningTime += dt
                        lastClockNanos = frameTimeNanos
                        lastDrawNanos = frameTimeNanos
                        timeState.floatValue = runningTime
                    }
                }
            }
        }
    }

    val scale = tier.resolutionScale

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    touchPx = down.position
                    coroutineScope.launch {
                        touchStrengthAnim.animateTo(
                            1f,
                            spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow)
                        )
                    }
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change != null && change.pressed) {
                            touchPx = change.position
                        }
                    } while (event.changes.any { it.pressed })

                    coroutineScope.launch {
                        touchStrengthAnim.animateTo(
                            0f,
                            spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow)
                        )
                    }
                }
            }
    ) {
        // Layer 1: Downscaled & Hardware Bilinear Upscaled Shader Box
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layout { measurable, constraints ->
                    val parentW = constraints.maxWidth
                    val parentH = constraints.maxHeight
                    val scaledW = (parentW * scale).roundToInt().coerceAtLeast(1)
                    val scaledH = (parentH * scale).roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(scaledW, scaledH))
                    layout(parentW, parentH) {
                        placeable.place(0, 0)
                    }
                }
                .graphicsLayer {
                    scaleX = 1f / scale
                    scaleY = 1f / scale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
                .drawBehind {
                    val w = size.width
                    val h = size.height

                    // Solid ink base layer drawn first to eliminate any transparency or leaks
                    drawRect(OnboardingInk)

                    if (w <= 1f || h <= 1f) return@drawBehind

                    // Upload uniforms in DRAW phase only
                    shader.setFloatUniform("u_resolution", w, h)
                    shader.setFloatUniform("u_ink", inkR, inkG, inkB)
                    shader.setFloatUniform("u_lapis", lapisR, lapisG, lapisB)
                    shader.setFloatUniform("u_storm", stormR, stormG, stormB)
                    shader.setFloatUniform("u_primary", primaryR, primaryG, primaryB)
                    shader.setFloatUniform("u_midBlue", midBlueR, midBlueG, midBlueB)
                    shader.setFloatUniform("u_lightBlue", lightBlueR, lightBlueG, lightBlueB)
                    shader.setFloatUniform("u_highlight", highlightR, highlightG, highlightB)
                    shader.setFloatUniform("u_whiteCore", whiteCoreR, whiteCoreG, whiteCoreB)
                    shader.setFloatUniform("u_time", timeState.floatValue)
                    shader.setFloatUniform("u_intro", introAnim.value)
                    shader.setFloatUniform("u_touch", touchPx.x * scale, touchPx.y * scale)
                    shader.setFloatUniform("u_touchStrength", touchStrengthAnim.value)
                    shader.setFloatUniform("u_tilt", tiltX, tiltY)
                    shader.setFloatUniform("u_surge", surge())
                    shader.setFloatUniform("u_collapse", collapse())
                    shader.setFloatUniform("u_animSlat", if (tier.animSlat) 1f else 0f)

                    drawRect(shaderBrush)
                }
        )

        // Layer 2: Decoupled Static Slat Seams Overlay (cached in drawWithCache)
        SlatSeamsOverlay(collapse = collapse)

        // Layer 3: Static Film Grain Overlay (128x128 noise BitmapShader)
        GrainOverlay(noiseShader = noiseShader)

        // Layer 4: Content on top
        content()
    }
}

@Composable
fun WelcomeRibbonsBackground(
    modifier: Modifier = Modifier,
    surge: Float,
    collapse: Float = 0f,
    content: @Composable () -> Unit = {}
) {
    WelcomeRibbonsBackground(
        modifier = modifier,
        surge = { surge },
        collapse = { collapse },
        content = content
    )
}

// =========================================================================
// THIN BLUE RIBBON BACKGROUND COMPOSABLE (PAGES 2 & 3)
// =========================================================================
@Composable
fun ThinBlueRibbonBackground(
    modifier: Modifier = Modifier,
    isFrozen: Boolean = false,
    content: @Composable () -> Unit = {}
) {
    val tier = rememberDeviceTier()
    val noiseShader = rememberNoiseShader()
    // Remote Config kill switch `disable_runtime_shaders`: use the gradient fallback.
    val shadersDisabled = hyro.music.bish4l.utils.RemoteFlags.flags.collectAsState().value.disableRuntimeShaders

    // Keep every RuntimeShader-typed value inside the SDK_INT gate. Reading a generic
    // value (remember / Pair destructuring) makes Kotlin emit `check-cast RuntimeShader`
    // even when the value is null, and on API < 33 that class does not exist, which can
    // throw NoClassDefFoundError. The RuntimeShader code lives in @RequiresApi(33) helpers.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !shadersDisabled &&
        (!tier.useStaticFallback || tier != DeviceTier.LOW)
    ) {
        val shader = remember { createRuntimeShaderOrNull(THIN_BLUE_RIBBON_SHADER, "ThinBlueRibbon") }
        if (shader != null) {
            ThinBlueRibbonShaderBackground(
                shader = shader,
                tier = tier,
                noiseShader = noiseShader,
                modifier = modifier,
                isFrozen = isFrozen,
                content = content
            )
            return
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "thinRibbonFallback")
    val driftFraction by infiniteTransition.animateFloat(
        initialValue = -0.03f,
        targetValue = 0.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(12000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "thinRibbonDrift"
    )

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = driftFraction * size.width
                }
                .drawBehind {
                    drawRect(OnboardingInk)
                    val w = size.width
                    val h = size.height

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                OnboardingPalette.primary.copy(alpha = 0.40f),
                                OnboardingPalette.storm.copy(alpha = 0.20f),
                                Color.Transparent
                            ),
                            center = Offset(w * 0.5f, h * 0.08f),
                            radius = w * 0.55f
                        ),
                        radius = w * 0.55f,
                        center = Offset(w * 0.5f, h * 0.08f)
                    )

                    drawRect(
                        brush = Brush.verticalGradient(
                            0.04f to Color.Transparent,
                            0.33f to OnboardingInk,
                            1.0f to OnboardingInk
                        )
                    )
                }
        )

        GrainOverlay(noiseShader = noiseShader)

        content()
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun ThinBlueRibbonShaderBackground(
    shader: RuntimeShader,
    tier: DeviceTier,
    noiseShader: ShaderBrush,
    modifier: Modifier,
    isFrozen: Boolean,
    content: @Composable () -> Unit
) {
    val shaderBrush = remember(shader) { ShaderBrush(shader) }

    val timeState = remember { mutableFloatStateOf(0f) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val targetIntervalNanos = 1_000_000_000L / 30 // Capped to 30 fps

    LaunchedEffect(lifecycleOwner, isFrozen) {
        if (isFrozen) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var runningTime = timeState.floatValue
            var lastDrawNanos = 0L
            var lastClockNanos = -1L

            while (isActive) {
                withInfiniteAnimationFrameNanos { frameTimeNanos ->
                    if (lastClockNanos < 0L) {
                        lastClockNanos = frameTimeNanos
                        lastDrawNanos = frameTimeNanos
                        return@withInfiniteAnimationFrameNanos
                    }

                    val elapsed = frameTimeNanos - lastDrawNanos
                    if (elapsed >= targetIntervalNanos) {
                        val dt = ((frameTimeNanos - lastClockNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                        runningTime += dt
                        lastClockNanos = frameTimeNanos
                        lastDrawNanos = frameTimeNanos
                        timeState.floatValue = runningTime
                    }
                }
            }
        }
    }

    val scale = tier.resolutionScale.coerceAtMost(0.50f)

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layout { measurable, constraints ->
                    val parentW = constraints.maxWidth
                    val parentH = constraints.maxHeight
                    val scaledW = (parentW * scale).roundToInt().coerceAtLeast(1)
                    val scaledH = (parentH * scale).roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(scaledW, scaledH))
                    layout(parentW, parentH) {
                        placeable.place(0, 0)
                    }
                }
                .graphicsLayer {
                    scaleX = 1f / scale
                    scaleY = 1f / scale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
                .drawBehind {
                    val w = size.width
                    val h = size.height

                    drawRect(OnboardingInk)
                    if (w <= 1f || h <= 1f) return@drawBehind

                    shader.setFloatUniform("u_resolution", w, h)
                    shader.setFloatUniform("u_ink", inkR, inkG, inkB)
                    shader.setFloatUniform("u_lapis", lapisR, lapisG, lapisB)
                    shader.setFloatUniform("u_storm", stormR, stormG, stormB)
                    shader.setFloatUniform("u_primary", primaryR, primaryG, primaryB)
                    shader.setFloatUniform("u_time", timeState.floatValue)

                    drawRect(shaderBrush)
                }
        )

        // Static grain overlay
        GrainOverlay(noiseShader = noiseShader)

        // Content
        content()
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun createRuntimeShaderOrNull(source: String, tag: String): RuntimeShader? =
    try {
        RuntimeShader(source)
    } catch (t: Throwable) {
        Log.e(tag, "Failed to compile RuntimeShader, falling back to static gradient", t)
        null
    }

// =========================================================================
// COMPATIBILITY ALIASES
// =========================================================================
@Composable
fun WelcomeSphereBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {}
) {
    WelcomeRibbonsBackground(modifier = modifier, content = content)
}

@Composable
fun ThinBlueGradientBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {}
) {
    ThinBlueRibbonBackground(modifier = modifier, content = content)
}

data class MeshGradientPalette(
    val baseColor: Color = OnboardingInk,
    val color0: Color = OnboardingInk,
    val color1: Color = OnboardingLapis,
    val color2: Color = OnboardingStorm,
    val color3: Color = OnboardingHanada1,
    val color4: Color = OnboardingHighlight,
    val fadeStart: Float = 0.04f,
    val fadeEnd: Float = 0.33f,
)

val OnboardingPalettePage1 = MeshGradientPalette()
val OnboardingPalettePage2 = MeshGradientPalette()
val OnboardingPalettePage3 = MeshGradientPalette()

fun lerp(start: Color, stop: Color, fraction: Float): Color {
    val f = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (stop.red - start.red) * f,
        green = start.green + (stop.green - start.green) * f,
        blue = start.blue + (stop.blue - start.blue) * f,
        alpha = start.alpha + (stop.alpha - start.alpha) * f,
    )
}

fun lerpPalette(start: MeshGradientPalette, end: MeshGradientPalette, fraction: Float): MeshGradientPalette = start

@Composable
fun MeshGradientBackground(
    palette: MeshGradientPalette = MeshGradientPalette(),
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {}
) {
    ThinBlueRibbonBackground(modifier = modifier, content = content)
}
