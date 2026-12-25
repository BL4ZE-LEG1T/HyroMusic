package hyro.music.bish4l.ui.component

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.isActive
import org.intellij.lang.annotations.Language

@Language("AGSL")
private const val VELARIS_SHADER = """
    uniform float2 u_resolution;
    uniform float u_time;
    uniform float u_grain;
    uniform float3 bg;
    uniform float3 color0;
    uniform float3 color1;
    uniform float3 color2;
    uniform float3 color3;

    vec3 mod289(vec3 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
    vec2 mod289(vec2 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
    vec3 permute(vec3 x) { return mod289(((x * 34.0) + 1.0) * x); }
    float snoise(vec2 v) {
        const vec4 C = vec4(0.211324865405187, 0.366025403784439, -0.577350269189626, 0.024390243902439);
        vec2 i  = floor(v + dot(v, C.yy));
        vec2 x0 = v - i + dot(i, C.xx);
        vec2 i1 = (x0.x > x0.y) ? vec2(1.0, 0.0) : vec2(0.0, 1.0);
        vec4 x12 = x0.xyxy + C.xxzz;
        x12.xy -= i1;
        i = mod289(i);
        vec3 p = permute(permute(i.y + vec3(0.0, i1.y, 1.0)) + i.x + vec3(0.0, i1.x, 1.0));
        vec3 m = max(0.5 - vec3(dot(x0,x0), dot(x12.xy,x12.xy), dot(x12.zw,x12.zw)), 0.0);
        m = m*m;
        m = m*m;
        vec3 x = 2.0 * fract(p * C.www) - 1.0;
        vec3 h = abs(x) - 0.5;
        vec3 ox = floor(x + 0.5);
        vec3 a0 = x - ox;
        m *= 1.79284291400159 - 0.85373472095314 * (a0*a0 + h*h);
        vec3 g;
        g.x  = a0.x  * x0.x  + h.x  * x0.y;
        g.yz = a0.yz * x12.xz + h.yz * x12.yw;
        return 130.0 * dot(m, g);
    }

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / u_resolution;
        float2 p = uv - 0.5;
        p.x *= u_resolution.x / u_resolution.y;

        float t = u_time * 0.1;

        float n1 = snoise(p*0.4  + vec2(t*0.2, -t*0.3));
        float n2 = snoise(p*0.55 + vec2(-t*0.15, t*0.25) + n1*0.25);
        float n3 = snoise(p*0.75 + vec2(t*0.1, -t*0.2) + n2*0.2);

        vec3 col = bg;
        col = mix(col, color0, smoothstep(-0.2, 0.5, n1) * 0.85);
        col = mix(col, color1, smoothstep(-0.1, 0.6, n2) * 0.7);
        col = mix(col, color2, smoothstep(-0.3, 0.4, n3) * 0.6);
        col = mix(col, color3, smoothstep(0.0, 0.7, n1*n2) * 0.5);

        float dist = length(p) * 1.5;
        float glow = smoothstep(0.8, 0.0, dist) * 0.2;
        col += color1 * glow;

        float vignette = 1.0 - smoothstep(0.3, 1.2, dist);
        col = mix(col * 0.2, col, vignette);

        float grain = fract(sin(dot(uv, vec2(12.9898, 78.233))) * 43758.5453 + u_time);
        col += (grain - 0.5) * u_grain * 0.1;

        return half4(col, 1.0);
    }
"""

@Composable
fun VelarisBackground(
    modifier: Modifier = Modifier,
    bg: Color = Color(0xFF020611),
    color0: Color = Color(0xFF0B1F4D),
    color1: Color = Color(0xFF2563EB),
    color2: Color = Color(0xFF1E3A8A),
    color3: Color = Color(0xFF050B1E),
    speed: Float = 2.0f,
    grain: Float = 0.3f,
    content: @Composable () -> Unit
) {
    val animatedSpeed by animateFloatAsState(targetValue = speed, animationSpec = tween(1000), label = "speed")
    
    // Remote Config kill switch `disable_runtime_shaders`: use the gradient fallback below.
    val shadersDisabled = hyro.music.bish4l.utils.RemoteFlags.flags.collectAsState().value.disableRuntimeShaders
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !shadersDisabled) {
        val shader = remember { RuntimeShader(VELARIS_SHADER) }
        val time = remember { mutableFloatStateOf(0f) }
        val lifecycleOwner = LocalLifecycleOwner.current
        
        LaunchedEffect(lifecycleOwner) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                var lastTime = withFrameNanos { it }
                while (isActive) {
                    withFrameNanos { frameTimeNanos ->
                        val delta = (frameTimeNanos - lastTime) / 1_000_000_000f
                        lastTime = frameTimeNanos
                        time.floatValue += delta * animatedSpeed
                    }
                }
            }
        }
        
        Box(
            modifier = modifier.drawWithCache {
                shader.setFloatUniform("u_resolution", size.width, size.height)
                shader.setFloatUniform("u_grain", grain)
                shader.setFloatUniform("bg", bg.red, bg.green, bg.blue)
                shader.setFloatUniform("color0", color0.red, color0.green, color0.blue)
                shader.setFloatUniform("color1", color1.red, color1.green, color1.blue)
                shader.setFloatUniform("color2", color2.red, color2.green, color2.blue)
                shader.setFloatUniform("color3", color3.red, color3.green, color3.blue)
                
                onDrawBehind {
                    shader.setFloatUniform("u_time", time.floatValue)
                    drawRect(ShaderBrush(shader))
                }
            }
        ) {
            content()
        }
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "velarisFallback")
        val xOffset by infiniteTransition.animateFloat(
            initialValue = 0.2f,
            targetValue = 0.8f,
            animationSpec = infiniteRepeatable(tween(5000, easing = LinearEasing), RepeatMode.Reverse),
            label = "xOffset"
        )
        val yOffset by infiniteTransition.animateFloat(
            initialValue = 0.2f,
            targetValue = 0.8f,
            animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing), RepeatMode.Reverse),
            label = "yOffset"
        )
        val xOffset2 by infiniteTransition.animateFloat(
            initialValue = 0.8f,
            targetValue = 0.2f,
            animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Reverse),
            label = "xOffset2"
        )
        val yOffset2 by infiniteTransition.animateFloat(
            initialValue = 0.8f,
            targetValue = 0.2f,
            animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Reverse),
            label = "yOffset2"
        )
        
        Box(
            modifier = modifier.drawBehind {
                drawRect(bg)
                val radius = maxOf(size.width, size.height) * 0.6f
                
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color1.copy(alpha = 0.4f), Color.Transparent),
                        center = Offset(size.width / 2, size.height / 2),
                        radius = radius
                    ),
                    radius = radius,
                    center = Offset(size.width / 2, size.height / 2)
                )
                
                val center1 = Offset(size.width * xOffset, size.height * yOffset)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color2.copy(alpha = 0.5f), Color.Transparent),
                        center = center1,
                        radius = radius
                    ),
                    radius = radius,
                    center = center1
                )
                
                val center2 = Offset(size.width * xOffset2, size.height * yOffset2)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color0.copy(alpha = 0.5f), Color.Transparent),
                        center = center2,
                        radius = radius
                    ),
                    radius = radius,
                    center = center2
                )
            }
        ) {
            content()
        }
    }
}
