package hyro.music.bish4l.ui.utils

import android.animation.ValueAnimator
import android.app.Activity
import android.app.ActivityManager
import android.content.ContextWrapper
import android.view.WindowManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import hyro.music.bish4l.ui.component.DeviceTier
import hyro.music.bish4l.ui.component.DeviceTierDetector
import hyro.music.bish4l.BuildConfig

/**
 * How Liquid Glass surfaces are drawn. Decided once in [PerformanceProfile.glassTier]
 * and used by every glass modifier, so a surface and its container color always agree.
 */
enum class GlassTier {
    /** Real-time backdrop blur, tint, highlight and (where allowed) lens refraction. */
    FULL,

    /** No live blur: a translucent tinted material with sheen and rim (no RenderEffect). */
    TRANSLUCENT,

    /** The existing opaque surfaces. */
    OPAQUE,
}

@Immutable
data class PerformanceProfile(
    val tier: DeviceTier = DeviceTier.MID,
    val isPowerSave: Boolean = false,
    val reduceMotion: Boolean = false,
    val highRefreshRateEnabled: Boolean = false,
    val sdkInt: Int = Build.VERSION.SDK_INT,
    /** ActivityManager.isLowRamDevice: the OEM-declared Android Go class (about 2 GB or less). */
    val isLowRamDevice: Boolean = false,
    /** The activity window is hardware accelerated (RenderEffect needs a GPU RenderNode). */
    val hardwareAccelerated: Boolean = true,
    /** RenderEffect blur/colorFilter could be created (null while the probe has not run). */
    val renderEffectOk: Boolean? = null,
    /**
     * The AGSL lens and highlight shaders compiled (null while the probe has not run).
     * Always true below API 33, where those shaders are not used.
     */
    val glassShadersOk: Boolean? = null,
    /** Debug builds only: forces a tier for testing. */
    val glassTierOverride: GlassTier? = null,
    /** Remote Config kill switch `disable_liquid_glass`: no live blur. */
    val remoteGlassDisabled: Boolean = false,
    /** Remote Config kill switch `disable_lens_effects`: no lens or shader highlight. */
    val remoteLensDisabled: Boolean = false,
) {
    /**
     * Rendering tier for Liquid Glass, from capability signals only:
     * - OPAQUE without hardware acceleration (no RenderNode, and translucent layers
     *   would be blended on the CPU).
     * - TRANSLUCENT below API 31 (RenderEffect does not exist), on Android Go devices,
     *   when RenderEffect creation failed, or while Battery Saver is on. Battery Saver
     *   is a power policy, not a hardware limit: the platform likewise turns off
     *   window blur in power save, and the surfaces keep the glass look without live blur.
     * - FULL otherwise.
     *
     * Unlike [allowBackdropGlass], this does not use the RAM / core-count [tier]: that
     * heuristic was written to scale the onboarding shader. On LOW devices glass keeps
     * the lighter settings already in place (scaled blur radius, no lens).
     */
    val glassTier: GlassTier
        get() = glassTierOverride ?: when {
            !hardwareAccelerated -> GlassTier.OPAQUE
            sdkInt < Build.VERSION_CODES.S -> GlassTier.TRANSLUCENT
            isLowRamDevice -> GlassTier.TRANSLUCENT
            renderEffectOk == false -> GlassTier.TRANSLUCENT
            remoteGlassDisabled -> GlassTier.TRANSLUCENT
            isPowerSave -> GlassTier.TRANSLUCENT
            else -> GlassTier.FULL
        }

    /**
     * The page can be blurred behind the bottom bars (barHaze). It needs only a RenderEffect and
     * works on a small picture, so Android Go devices and Battery Saver keep it.
     */
    val allowBarHaze: Boolean
        get() = hardwareAccelerated && sdkInt >= Build.VERSION_CODES.S && renderEffectOk != false &&
            !remoteGlassDisabled && glassTierOverride != GlassTier.OPAQUE

    /** Lens refraction on FULL glass: API 33 shaders, verified to compile, not on LOW devices. */
    val allowGlassLens: Boolean
        get() = glassTier == GlassTier.FULL && allowLensRefraction && glassShadersOk == true && !remoteLensDisabled

    /** Specular highlight rim on FULL glass. On API 33+ it is an AGSL shader, so wait for the probe. */
    val allowGlassHighlight: Boolean
        get() = glassTier == GlassTier.FULL &&
            (sdkInt < Build.VERSION_CODES.TIRAMISU || (glassShadersOk == true && !remoteLensDisabled))

    val isLowEnd: Boolean
        get() = tier == DeviceTier.LOW || isPowerSave

    val allowBackdropGlass: Boolean
        get() = sdkInt >= Build.VERSION_CODES.S && tier != DeviceTier.LOW && !isPowerSave

    val allowChromaticAberration: Boolean
        get() = tier == DeviceTier.HIGH && !isPowerSave && !reduceMotion

    val allowLensRefraction: Boolean
        get() = sdkInt >= Build.VERSION_CODES.TIRAMISU && tier != DeviceTier.LOW && !isPowerSave

    val allowBlurEffects: Boolean
        get() = sdkInt >= Build.VERSION_CODES.S && !isLowEnd && !reduceMotion

    val allowSwipeBlurEffect: Boolean
        get() = sdkInt >= Build.VERSION_CODES.S && tier == DeviceTier.HIGH && !isPowerSave && !reduceMotion

    val allowLiveShaders: Boolean
        get() = !reduceMotion && !isPowerSave

    val glowLayerCount: Int
        get() = when {
            isLowEnd -> 3
            tier == DeviceTier.MID -> 4
            else -> 6
        }

    val liveMeshLayerCount: Int
        get() = when {
            isLowEnd -> 1
            tier == DeviceTier.MID -> 2
            else -> 3
        }

    val blurRadiusScale: Float
        get() = when {
            isLowEnd -> 0.55f
            tier == DeviceTier.MID -> 0.75f
            else -> 1.0f
        }

    val lyricsGradientSteps: Int
        get() = when {
            isLowEnd -> 4
            tier == DeviceTier.MID -> 8
            else -> 12
        }

    val allowWordGlowShadow: Boolean
        get() = !isLowEnd && !reduceMotion

    val maxCanvasVideoHeight: Int
        get() = when {
            isLowEnd -> 480
            tier == DeviceTier.MID -> 720
            else -> 1080
        }

    val queuePreloadCount: Int
        get() = when {
            isLowEnd -> 2
            tier == DeviceTier.MID -> 3
            else -> 5
        }

    val queuePreloadSizePx: Int
        get() = when {
            isLowEnd -> 512
            tier == DeviceTier.MID -> 640
            else -> 768
        }
}

val LocalPerformanceProfile = staticCompositionLocalOf { PerformanceProfile() }

private fun readPowerSaveState(context: Context): Boolean {
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    return powerManager?.isPowerSaveMode == true
}

private fun readReduceMotionState(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        if (!ValueAnimator.areAnimatorsEnabled()) return true
    }
    return try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    } catch (_: Exception) {
        false
    }
}

@Composable
fun rememberPerformanceProfile(highRefreshRateEnabled: Boolean): PerformanceProfile {
    val context = LocalContext.current.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val tier = remember(context) { DeviceTierDetector.getTier(context) }
    val view = LocalView.current
    val activity = remember(view) { view.context.findActivity() }
    val isLowRamDevice = remember(context) {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
    }
    // Read the window flag rather than View.isHardwareAccelerated, which is false until attached.
    val hardwareAccelerated = remember(activity) {
        val flags = activity?.window?.attributes?.flags ?: return@remember true
        flags and WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED != 0
    }
    val glassTierOverride = remember(activity) {
        if (!BuildConfig.DEBUG) return@remember null
        // adb shell am start -n hyro.music.bish4l.debug/hyro.music.bish4l.MainActivity --es debug_glass_tier translucent
        activity?.intent?.getStringExtra("debug_glass_tier")
            ?.let { value -> GlassTier.entries.firstOrNull { it.name.equals(value, ignoreCase = true) } }
    }
    // MainActivity starts the probe in onCreate; if it is still running at first
    // composition this waits for it (a few ms), so the first frame already has the
    // result and lens/highlight do not pop in or force an app-wide recomposition.
    val initialProbe = remember { GlassDiagnostics.probe() }
    val probe = GlassDiagnostics.probeResult.collectAsState().value ?: initialProbe
    val renderEffectOk = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> false
        else -> probe.renderEffect?.ok
    }
    val glassShadersOk = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> true
        else -> probe.shaders.all { it.ok }
    }

    var isPowerSave by remember(context) { mutableStateOf(readPowerSaveState(context)) }
    var reduceMotion by remember(context) { mutableStateOf(readReduceMotionState(context)) }

    DisposableEffect(context, lifecycleOwner) {
        val powerSaveReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                isPowerSave = readPowerSaveState(context)
                reduceMotion = readReduceMotionState(context)
            }
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        ContextCompat.registerReceiver(
            context,
            powerSaveReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isPowerSave = readPowerSaveState(context)
                reduceMotion = readReduceMotionState(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            try {
                context.unregisterReceiver(powerSaveReceiver)
            } catch (_: Exception) {
            }
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
        }
    }

    val remoteFlags by hyro.music.bish4l.utils.RemoteFlags.flags.collectAsState()

    return remember(
        tier, isPowerSave, reduceMotion, highRefreshRateEnabled,
        isLowRamDevice, hardwareAccelerated, renderEffectOk, glassShadersOk, glassTierOverride,
        remoteFlags,
    ) {
        PerformanceProfile(
            tier = tier,
            isPowerSave = isPowerSave,
            reduceMotion = reduceMotion,
            highRefreshRateEnabled = highRefreshRateEnabled,
            isLowRamDevice = isLowRamDevice,
            hardwareAccelerated = hardwareAccelerated,
            renderEffectOk = renderEffectOk,
            glassShadersOk = glassShadersOk,
            glassTierOverride = glassTierOverride,
            remoteGlassDisabled = remoteFlags.disableLiquidGlass,
            remoteLensDisabled = remoteFlags.disableLensEffects,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
