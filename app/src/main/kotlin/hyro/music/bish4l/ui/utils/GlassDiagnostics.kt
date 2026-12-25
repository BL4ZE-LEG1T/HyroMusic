package hyro.music.bish4l.ui.utils

import android.app.ActivityManager
import android.content.Context
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import hyro.music.bish4l.BuildConfig
import hyro.music.bish4l.constants.LiquidGlassNavBarEnabledKey
import hyro.music.bish4l.ui.component.DeviceTier
import hyro.music.bish4l.ui.component.GlassEffectConfig
import hyro.music.bish4l.ui.component.LocalGlassEffectConfig
import hyro.music.bish4l.ui.component.backdrop.backdrops.LayerBackdrop
import hyro.music.bish4l.ui.component.backdrop.internal.AmbientHighlightShaderString
import hyro.music.bish4l.ui.component.backdrop.internal.DefaultHighlightShaderString
import hyro.music.bish4l.ui.component.backdrop.internal.RoundedRectRefractionShaderString
import hyro.music.bish4l.ui.component.backdrop.internal.RoundedRectRefractionWithDispersionShaderString
import hyro.music.bish4l.ui.component.isGlassSupported
import hyro.music.bish4l.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/*
 * Liquid Glass diagnostics.
 *
 * Read-only: this file mirrors the gates the glass surfaces already use
 * (isGlassSupported, PerformanceProfile, layout and preference checks) and
 * reports which one decides the outcome. It does not change how glass renders.
 *
 * It also runs a one-time, off-screen probe that compiles each AGSL shader and
 * builds each RenderEffect the glass pipeline uses, so a device whose GPU stack
 * rejects them is reported as a shader failure instead of being confused with
 * a capability gate.
 *
 * Privacy: only device class information is collected (manufacturer, model,
 * SoC, Android version, RAM and core counts, app version). No identifiers,
 * account data, network data or user content. Output goes to logcat (tag
 * [GlassDiagnostics.TAG]) and to an in-app dialog the user can copy from.
 */

/** Which kind of cause decided a surface's outcome. */
enum class GlassCause(val label: String) {
    NONE("ok"),
    DEBUG_OVERRIDE("debug: tier forced for testing"),
    PLATFORM_UNSUPPORTED("platform: Android version lacks the required API"),
    HARDWARE_CLASS("hardware: Android Go (low-RAM) device"),
    PERFORMANCE_POLICY("policy: reduced by the app's performance rules"),
    CONFIGURATION("configuration: app-side config error"),
    LAYOUT("layout: no content behind this surface"),
    USER_SETTING("user setting: turned off in Appearance settings"),
    SHADER_FAILURE("shader: AGSL or RenderEffect failed on this device"),
    RENDER_FAILURE("rendering: gates pass but the backdrop is not being recorded"),
}

/** What a surface draws. */
enum class GlassMaterial { NONE, FULL, HAZE, TRANSLUCENT, OPAQUE }

data class GlassSurfaceStatus(
    val surface: String,
    /** False when this surface is not on screen in the current layout/settings. */
    val shown: Boolean,
    val material: GlassMaterial,
    val cause: GlassCause,
    val detail: String,
)

data class GlassProbeItem(val name: String, val ok: Boolean, val error: String?)

data class GlassProbeResult(
    /** Null when the probe does not apply (API below 31). */
    val renderEffect: GlassProbeItem?,
    /** Empty when the probe does not apply (API below 33). */
    val shaders: List<GlassProbeItem>,
    val durationMs: Long = 0,
) {
    /** True when both lens shaders compiled and built a RenderEffect. */
    val lensShadersOk: Boolean
        get() = shaders.filter { it.name.startsWith("Lens") }.let { lens -> lens.isNotEmpty() && lens.all { it.ok } }

    val anyFailure: Boolean
        get() = renderEffect?.ok == false || shaders.any { !it.ok }
}

data class GlassDiagnosticsReport(
    val lines: List<String>,
    val surfaces: List<GlassSurfaceStatus>,
    val probe: GlassProbeResult?,
) {
    val text: String get() = lines.joinToString("\n")
}

object GlassDiagnostics {
    const val TAG = "GlassDiagnostics"

    private val _report = MutableStateFlow<GlassDiagnosticsReport?>(null)

    /** Latest report, for the in-app diagnostics dialog. */
    val report: StateFlow<GlassDiagnosticsReport?> = _report.asStateFlow()

    @Volatile
    private var cachedProbe: GlassProbeResult? = null

    private val _probeResult = MutableStateFlow<GlassProbeResult?>(null)

    /**
     * Result of [probe], or null while it has not run. [PerformanceProfile] reads it so
     * the lens effect is only used once its shader is known to compile on this device
     * (the backdrop library's shader cache would otherwise crash on a compile error).
     */
    val probeResult: StateFlow<GlassProbeResult?> = _probeResult.asStateFlow()

    private var lastLoggedText: String? = null

    internal fun publish(report: GlassDiagnosticsReport) {
        _report.value = report
        synchronized(this) {
            if (report.text == lastLoggedText) return
            lastLoggedText = report.text
        }
        // Log.i / Log.w are kept in release builds (proguard strips only v/d).
        report.lines.forEach { line ->
            if (line.contains("FAIL") || line.contains("[OFF]")) Log.w(TAG, line) else Log.i(TAG, line)
        }
    }

    /**
     * Runs the shader / RenderEffect probe once per process. Safe on any API level.
     * Synchronized: a second caller waits for the run in progress instead of repeating it.
     */
    @Synchronized
    internal fun probe(): GlassProbeResult {
        cachedProbe?.let { return it }
        val startNs = System.nanoTime()
        val result = GlassProbeResult(
            renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) probeRenderEffect() else null,
            shaders = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) probeShaders() else emptyList(),
            durationMs = (System.nanoTime() - startNs) / 1_000_000,
        )
        cachedProbe = result
        _probeResult.value = result
        return result
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun probeRenderEffect(): GlassProbeItem = try {
        // Same building blocks as backdrop/effects: blur, color filter, chain.
        val blur = RenderEffect.createBlurEffect(8f, 8f, Shader.TileMode.CLAMP)
        val color = RenderEffect.createColorFilterEffect(
            android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(1.5f) })
        )
        RenderEffect.createChainEffect(blur, color)
        GlassProbeItem("RenderEffect blur/colorFilter/chain", ok = true, error = null)
    } catch (t: Throwable) {
        GlassProbeItem("RenderEffect blur/colorFilter/chain", ok = false, error = t.describe())
    }

    // Every RuntimeShader reference stays inside @RequiresApi(33) functions so this
    // probe cannot reintroduce the NoClassDefFoundError fixed in 1.0.8 on API < 33.
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun probeShaders(): List<GlassProbeItem> = listOf(
        probeShader("Lens refraction", RoundedRectRefractionShaderString, childName = "content") {
            setLensUniforms(it, dispersion = false)
        },
        probeShader("Lens refraction + dispersion", RoundedRectRefractionWithDispersionShaderString, childName = "content") {
            setLensUniforms(it, dispersion = true)
        },
        probeShader("Highlight (default)", DefaultHighlightShaderString, childName = null) {
            it.setFloatUniform("size", 200f, 60f)
            it.setFloatUniform("cornerRadii", floatArrayOf(30f, 30f, 30f, 30f))
            it.setColorUniform("color", android.graphics.Color.WHITE)
            it.setFloatUniform("angle", 0.78f)
            it.setFloatUniform("falloff", 1f)
        },
        probeShader("Highlight (ambient)", AmbientHighlightShaderString, childName = null) {
            it.setFloatUniform("size", 200f, 60f)
            it.setFloatUniform("cornerRadii", floatArrayOf(30f, 30f, 30f, 30f))
            it.setFloatUniform("angle", 0.78f)
            it.setFloatUniform("falloff", 1f)
        },
    )

    /** Mirrors the uniforms backdrop/effects/Lens.kt sets. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun setLensUniforms(shader: RuntimeShader, dispersion: Boolean) {
        shader.setFloatUniform("size", 200f, 60f)
        shader.setFloatUniform("offset", 0f, 0f)
        shader.setFloatUniform("cornerRadii", floatArrayOf(30f, 30f, 30f, 30f))
        shader.setFloatUniform("refractionHeight", 12f)
        shader.setFloatUniform("refractionAmount", -12f)
        shader.setFloatUniform("depthEffect", 1f)
        if (dispersion) shader.setFloatUniform("chromaticAberration", 1f)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private inline fun probeShader(
        name: String,
        source: String,
        childName: String?,
        setUniforms: (RuntimeShader) -> Unit,
    ): GlassProbeItem = try {
        val shader = RuntimeShader(source)
        setUniforms(shader)
        if (childName != null) {
            RenderEffect.createRuntimeShaderEffect(shader, childName)
        }
        GlassProbeItem(name, ok = true, error = null)
    } catch (t: Throwable) {
        GlassProbeItem(name, ok = false, error = t.describe())
    }

    /** Exception class plus the first line of its message; shader errors carry line info only. */
    private fun Throwable.describe(): String =
        "${javaClass.simpleName}: ${message?.lineSequence()?.firstOrNull()?.take(200) ?: "(no message)"}"
}

private fun Double.fmt2(): String = String.format(java.util.Locale.US, "%.2f", this)

/** Device-class inputs the tier heuristic uses, recomputed here for reporting only. */
private data class TierInputs(val totalRamGiB: Double, val isLowRamDevice: Boolean, val cores: Int)

private fun readTierInputs(context: Context): TierInputs {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val mem = ActivityManager.MemoryInfo().apply { am?.getMemoryInfo(this) }
    return TierInputs(
        totalRamGiB = mem.totalMem / (1024.0 * 1024.0 * 1024.0),
        isLowRamDevice = am?.isLowRamDevice == true,
        cores = Runtime.getRuntime().availableProcessors(),
    )
}

/**
 * Collects the current glass state and publishes it to [GlassDiagnostics]. Call once
 * inside the app's CompositionLocal scope; it draws nothing.
 *
 * [playerExpanded] is a lambda so the bottom-sheet state is read here, not in the
 * caller's (app-wide) scope.
 */
@Composable
fun GlassDiagnosticsEffect(
    appBackdrop: LayerBackdrop,
    showRail: Boolean,
    playerExpanded: () -> Boolean,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val profile = LocalPerformanceProfile.current
    val config = LocalGlassEffectConfig.current
    val navToggle by rememberPreference(LiquidGlassNavBarEnabledKey, defaultValue = hyro.music.bish4l.constants.DEFAULT_LIQUID_GLASS)
    val tierInputs = remember(context) { readTierInputs(context.applicationContext) }

    var probe by remember { mutableStateOf<GlassProbeResult?>(null) }
    LaunchedEffect(Unit) {
        probe = withContext(Dispatchers.Default) { GlassDiagnostics.probe() }
    }

    // MainActivity attaches Modifier.layerBackdrop when allowBackdropGlass is true and
    // the full player is collapsed. Check that the layer actually gets placed.
    val backdropExpected = profile.glassTier == GlassTier.FULL || profile.allowBackdropGlass || profile.allowBarHaze
    // null = not checked yet, true/false = result after the settle delay.
    var backdropRecorded by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(appBackdrop, backdropExpected) {
        backdropRecorded = null
        if (!backdropExpected) return@LaunchedEffect
        delay(3_000) // let layout and the first frames settle
        snapshotFlow {
            // Skipped while the full player is open: the backdrop is detached on purpose.
            if (playerExpanded()) null
            else appBackdrop.layerCoordinates != null &&
                appBackdrop.graphicsLayer.size.width > 0 &&
                appBackdrop.graphicsLayer.size.height > 0
        }.collectLatest { recorded ->
            if (recorded == null) return@collectLatest
            delay(1_500) // ignore the brief detach/attach when the player collapses
            backdropRecorded = recorded
        }
    }

    val report = buildGlassReport(
        profile = profile,
        config = config,
        tierInputs = tierInputs,
        hardwareAccelerated = view.isHardwareAccelerated,
        windowWidthDp = configuration.screenWidthDp,
        windowHeightDp = configuration.screenHeightDp,
        showRail = showRail,
        navToggle = navToggle,
        backdropExpected = backdropExpected,
        backdropRecorded = backdropRecorded,
        probe = probe,
    )
    // Publish only complete reports: probe finished and backdrop check settled.
    val complete = probe != null && !(backdropExpected && backdropRecorded == null)
    LaunchedEffect(report.text, complete) {
        if (complete) GlassDiagnostics.publish(report)
    }
}

private fun buildGlassReport(
    profile: PerformanceProfile,
    config: GlassEffectConfig,
    tierInputs: TierInputs,
    hardwareAccelerated: Boolean,
    windowWidthDp: Int,
    windowHeightDp: Int,
    showRail: Boolean,
    navToggle: Boolean,
    backdropExpected: Boolean,
    backdropRecorded: Boolean?,
    probe: GlassProbeResult?,
): GlassDiagnosticsReport {
    val sdk = Build.VERSION.SDK_INT
    val configProvided = config != GlassEffectConfig()
    val glassTier = profile.glassTier

    // Why the tier is below FULL, in the same order PerformanceProfile.glassTier checks.
    val tierReason: Pair<GlassCause, String>? = when {
        glassTier == GlassTier.FULL -> null
        profile.glassTierOverride != null -> GlassCause.DEBUG_OVERRIDE to "debug_glass_tier=${profile.glassTierOverride}"
        !profile.hardwareAccelerated -> GlassCause.RENDER_FAILURE to "window is not hardware accelerated"
        sdk < Build.VERSION_CODES.S -> GlassCause.PLATFORM_UNSUPPORTED to "API $sdk < 31 (no RenderEffect)"
        profile.isLowRamDevice -> GlassCause.HARDWARE_CLASS to "isLowRamDevice=true"
        profile.renderEffectOk == false -> GlassCause.SHADER_FAILURE to "RenderEffect probe failed"
        profile.isPowerSave -> GlassCause.PERFORMANCE_POLICY to "Battery Saver is on"
        else -> GlassCause.CONFIGURATION to "unknown"
    }

    fun surface(
        name: String,
        notShownBecause: String?,
        vararg glassOff: Pair<GlassCause, String>?,
        translucentBecause: Pair<GlassCause, String>? = null,
    ): GlassSurfaceStatus {
        if (notShownBecause != null) {
            return GlassSurfaceStatus(name, shown = false, material = GlassMaterial.NONE, cause = GlassCause.NONE, detail = notShownBecause)
        }
        // Without live glass the bars have barHaze(): the blurred page, or its tint alone.
        val withoutGlass = if (profile.allowBarHaze) GlassMaterial.HAZE else GlassMaterial.OPAQUE
        glassOff.firstOrNull { it != null }?.let { (cause, detail) ->
            return GlassSurfaceStatus(name, shown = true, material = withoutGlass, cause = cause, detail = detail)
        }
        return when (glassTier) {
            GlassTier.OPAQUE, GlassTier.TRANSLUCENT -> GlassSurfaceStatus(name, true, withoutGlass, tierReason!!.first, tierReason.second)
            GlassTier.FULL -> when {
                translucentBecause != null ->
                    GlassSurfaceStatus(name, true, GlassMaterial.TRANSLUCENT, translucentBecause.first, translucentBecause.second)
                backdropRecorded == false ->
                    GlassSurfaceStatus(name, true, GlassMaterial.FULL, GlassCause.RENDER_FAILURE, "backdrop layer not placed after 3 s")
                else -> GlassSurfaceStatus(name, true, GlassMaterial.FULL, GlassCause.NONE, "live glass")
            }
        }
    }

    // Layout: MainActivity swaps the bottom bar for AppNavigationRail when the window is wider than tall.
    val navNotShown = if (showRail) "landscape window: navigation rail replaces the bottom bar" else null
    val navSwitchGate = if (!navToggle) GlassCause.USER_SETTING to "Glass switch is off" else null

    val surfaces = listOf(
        surface(
            "Floating nav bar",
            navNotShown,
            navSwitchGate,
        ),
        surface(
            "Mini-player docked in nav bar",
            navNotShown,
            navSwitchGate,
        ),
        surface(
            "Floating mini-player (landscape / screens without nav bar)",
            null,
            navSwitchGate,
        ),
        surface(
            "Navigation rail",
            if (!showRail) "portrait window" else null,
            translucentBecause = GlassCause.LAYOUT to "rail sits beside the content, nothing behind it to blur",
        ),
    )

    // Lens refraction ("liquid") is a finer gate on top of live glass.
    val lensStatus = when {
        glassTier != GlassTier.FULL -> "[OFF] lens: no live glass on this tier"
        sdk < Build.VERSION_CODES.TIRAMISU -> "[REDUCED] lens: blur only (${GlassCause.PLATFORM_UNSUPPORTED.label}: RuntimeShader needs API 33, device is $sdk)"
        profile.tier == DeviceTier.LOW -> "[REDUCED] lens: blur only (${GlassCause.PERFORMANCE_POLICY.label}: device tier LOW keeps the lighter glass)"
        profile.glassShadersOk == false -> "[FAIL] lens: ${GlassCause.SHADER_FAILURE.label}"
        profile.glassShadersOk == null -> "lens: waiting for shader probe"
        profile.allowGlassLens -> "[ON] lens refraction"
        else -> "[REDUCED] lens: blur only (${GlassCause.PERFORMANCE_POLICY.label})"
    }
    val dispersionStatus = when {
        !profile.allowChromaticAberration -> "chromatic aberration: off (needs tier HIGH, no Battery Saver, animations on)"
        else -> "chromatic aberration: allowed"
    }

    val lines = buildList {
        add("=== Hyro Liquid Glass diagnostics ===")
        add("app ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${if (BuildConfig.CAST_AVAILABLE) "gms" else "foss"} ${BuildConfig.BUILD_TYPE} | abi ${Build.SUPPORTED_ABIS.firstOrNull()}")
        add("device ${Build.MANUFACTURER} ${Build.MODEL}" + if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) " | SoC ${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else "")
        add("android ${Build.VERSION.RELEASE} (API $sdk)")
        add("tier ${profile.tier} | RAM ${tierInputs.totalRamGiB.fmt2()} GiB | cores ${tierInputs.cores} | lowRam ${tierInputs.isLowRamDevice}")
        add("batterySaver ${profile.isPowerSave} | reduceMotion ${profile.reduceMotion} | hwAccel $hardwareAccelerated")
        add("window ${windowWidthDp}x${windowHeightDp}dp | rail $showRail | navGlassSwitch $navToggle")
        add("glassConfig ${if (configProvided) "provided" else "NOT PROVIDED (defaults)"} | style ${config.glassStyle}")
        add("glassTier $glassTier${tierReason?.let { " (${it.second})" } ?: ""} | lens ${profile.allowGlassLens} | highlight ${profile.allowGlassHighlight}")
        add("dialogs/sheets blur (unchanged gate): allowBackdropGlass ${profile.allowBackdropGlass}")
        add(
            "backdrop: " + when {
                !backdropExpected -> "not attached (glass gated off)"
                backdropRecorded == null -> "checking..."
                backdropRecorded -> "recorded OK"
                else -> "FAIL not recorded"
            }
        )
        when {
            probe == null -> add("probe: running...")
            else -> {
                add("probe: ${probe.durationMs} ms")
                probe.renderEffect?.let { add("probe ${if (it.ok) "OK  " else "FAIL"} ${it.name}${it.error?.let { e -> " -> $e" } ?: ""}") }
                    ?: add("probe: RenderEffect n/a (API < 31)")
                if (probe.shaders.isEmpty()) add("probe: AGSL n/a (API < 33)")
                probe.shaders.forEach {
                    add("probe ${if (it.ok) "OK  " else "FAIL"} AGSL ${it.name}${it.error?.let { e -> " -> $e" } ?: ""}")
                }
            }
        }
        add(lensStatus)
        add(dispersionStatus)
        surfaces.forEach {
            add(
                when {
                    !it.shown -> "[--]   ${it.surface}: not on screen (${it.detail})"
                    it.material == GlassMaterial.FULL && it.cause == GlassCause.NONE ->
                        "[ON]   ${it.surface}: live glass (all app gates pass)"
                    it.material == GlassMaterial.FULL -> "[FAIL] ${it.surface}: ${it.cause.label} (${it.detail})"
                    it.material == GlassMaterial.TRANSLUCENT ->
                        "[LITE] ${it.surface}: translucent glass, ${it.cause.label} (${it.detail})"
                    it.material == GlassMaterial.HAZE -> "[HAZE] ${it.surface}: blurred page, ${it.cause.label} (${it.detail})"
                    else -> "[OFF]  ${it.surface}: opaque, ${it.cause.label} (${it.detail})"
                }
            )
        }
        // Verdict. The probe only checks that shaders compile and effects can be built;
        // the GPU driver compiles them later, on the RenderThread, when they are drawn.
        val shownGlass = surfaces.filter { it.shown && it.material == GlassMaterial.FULL && it.cause == GlassCause.NONE }
        val shownBlocked = surfaces.filter { it.shown && it.cause != GlassCause.NONE }
        add(
            "verdict: " + when {
                probe?.anyFailure == true -> "SHADER FAILURE on this device (see probe FAIL lines)"
                backdropRecorded == false -> "RENDERING BUG: gates pass but the backdrop layer is not placed"
                shownGlass.isNotEmpty() -> "app gates pass for ${shownGlass.size} visible surface(s). If glass still looks " +
                    "wrong here, it is a draw-time GPU/driver issue: send a screenshot and a full adb log"
                shownBlocked.isNotEmpty() -> "reduced or blocked by ${shownBlocked.map { it.cause }.distinct().joinToString { it.name }}"
                else -> "no glass surface on screen"
            }
        )
    }
    return GlassDiagnosticsReport(lines = lines, surfaces = surfaces, probe = probe)
}
