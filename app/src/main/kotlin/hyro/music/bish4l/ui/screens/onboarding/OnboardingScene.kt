package hyro.music.bish4l.ui.screens.onboarding

import android.graphics.RuntimeShader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile
import timber.log.Timber
import kotlin.math.roundToInt

/** The chrome's own colors, for the edge of the button. */
internal val ChromeRim = listOf(Color.White, Color(0xFF7D848D), Color(0xFFF0B7AE), Color.White, Color(0xFF5B6067))

/** One unit of the drawing: as wide as a phone, but never so small that wide screens see past its ends. */
private fun unitOf(size: Size) = maxOf(size.height / 2.1667f, size.width / 2)

/**
 * The chrome behind every step. [position] is the step it has reached, and moving it slides along the metal.
 * It moves by itself on Android 13 and up. Everywhere else, with reduced motion, in battery saver and on slow
 * phones, it is a picture of the same metal.
 */
@Composable
internal fun ChromeBackground(position: () -> Float, modifier: Modifier = Modifier) {
    val profile = LocalPerformanceProfile.current
    // Every RuntimeShader value stays inside this check. The class is missing below Android 13, and even reading
    // it back from remember outside the check names the class, which crashes there (NoClassDefFoundError).
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && profile.allowLiveShaders && !profile.isLowEnd) {
        val shader = remember { chromeShaderOrNull() }
        if (shader != null) {
            LiveChrome(shader, position, modifier)
            return
        }
    }
    val picture = ImageBitmap.imageResource(R.drawable.onboarding_chrome)
    Canvas(modifier.fillMaxSize()) {
        // 480 px to a unit. The first step is one unit in, and each next one 0.58 further.
        val scale = unitOf(size) / 480f
        drawImage(
            picture,
            dstOffset = IntOffset(
                (size.width / 2 - (1 + position() * 0.58f) * 480 * scale).roundToInt(),
                ((size.height - picture.height * scale) / 2).roundToInt(),
            ),
            dstSize = IntSize((picture.width * scale).roundToInt(), (picture.height * scale).roundToInt()),
            filterQuality = FilterQuality.Medium,
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun chromeShaderOrNull(): RuntimeShader? =
    runCatching { RuntimeShader(CHROME) }.onFailure { Timber.w(it, "Onboarding art") }.getOrNull()

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun LiveChrome(shader: RuntimeShader, position: () -> Float, modifier: Modifier) {
    val brush = remember(shader) { ShaderBrush(shader) }
    val tilt by rememberTilt()
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(shader) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1_000_000_000f }
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        // Drawn small and scaled up. The metal is soft, and it keeps the work the same on every screen.
        val shrink = with(LocalDensity.current) { (unitOf(Size(maxWidth.toPx(), maxHeight.toPx())) / 540f).coerceAtLeast(1f) }
        Canvas(
            Modifier.size(maxWidth / shrink, maxHeight / shrink).graphicsLayer {
                scaleX = shrink
                scaleY = shrink
                transformOrigin = TransformOrigin(0f, 0f)
                compositingStrategy = CompositingStrategy.Offscreen
            },
        ) {
            shader.setFloatUniform("R", size.width, size.height)
            shader.setFloatUniform("U", unitOf(size))
            shader.setFloatUniform("T", 20f + time)
            shader.setFloatUniform("P", position())
            shader.setFloatUniform("L", tilt.x, tilt.y)
            drawRect(brush)
        }
    }
}

/** How far the phone leans from the way it is usually held, from -0.5 to 0.5. Stays at zero without the sensor. */
@Composable
private fun rememberTilt(): State<Offset> {
    val view = LocalView.current
    val tilt = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(view) {
        val sensors = view.context.getSystemService(SensorManager::class.java)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (x, y) = event.values
                val (right, up) = when (view.display?.rotation) {
                    Surface.ROTATION_90 -> -y to x
                    Surface.ROTATION_180 -> -x to -y
                    Surface.ROTATION_270 -> y to -x
                    else -> x to y
                }
                val to = Offset((-right / 9.81f).coerceIn(-0.5f, 0.5f), (up / 9.81f - 0.65f).coerceIn(-0.5f, 0.5f))
                tilt.value += (to - tilt.value) * 0.12f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let { sensors.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose { sensors?.unregisterListener(listener) }
    }
    return tilt
}
