package hyro.music.bish4l.utils

import android.content.Context
import android.os.SystemClock
import com.google.firebase.FirebaseApp
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import hyro.music.bish4l.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber

/**
 * Remote kill switches for risky features, controlled from Firebase Remote Config.
 *
 * The defaults leave every feature on, so the app behaves normally when Remote
 * Config is unreachable, not yet fetched, or not configured (forks without
 * google-services.json). Set a "disable" flag to true, or an "enabled" flag to false, in the
 * Firebase console to turn the feature off; it applies on the next app start or within an hour of the next fetch.
 */
object RemoteFlags {

    const val KEY_DISABLE_RUNTIME_SHADERS = "disable_runtime_shaders"
    const val KEY_DISABLE_LIQUID_GLASS = "disable_liquid_glass"
    const val KEY_DISABLE_LENS_EFFECTS = "disable_lens_effects"
    const val KEY_DISABLE_PLAY_IN_APP_UPDATES = "disable_play_in_app_updates"
    const val KEY_LISTEN_TOGETHER_ENABLED = "listen_together_enabled"
    const val KEY_LISTEN_TOGETHER_SERVER = "listen_together_server"
    const val KEY_MIN_SUPPORTED_VERSION = "min_supported_version"
    const val KEY_FORCE_UPDATE = "force_update"
    const val KEY_ANNOUNCEMENT = "announcement"

    data class Flags(
        /** Animated AGSL backgrounds (onboarding, recognition) use their gradient fallback. */
        val disableRuntimeShaders: Boolean = false,
        /** Liquid Glass uses the translucent material instead of live blur. */
        val disableLiquidGlass: Boolean = false,
        /** Liquid Glass keeps blur but drops lens refraction and the shader highlight. */
        val disableLensEffects: Boolean = false,
        /** Stops the Google Play in-app update prompt. */
        val disablePlayInAppUpdates: Boolean = false,
        /** False hides Listen Together (beta) everywhere in the app. */
        val listenTogetherEnabled: Boolean = true,
        /** Listen Together server address (wss://...) replacing the built-in one. Blank: unchanged. */
        val listenTogetherServer: String = "",
        /** Oldest supported version: a version code ("163") or name ("1.2.0"). Blank: off. */
        val minSupportedVersion: String = "",
        /** With [minSupportedVersion]: the update screen can't be put off with "Later". */
        val forceUpdate: Boolean = false,
        /** News shown to everyone one time, as JSON (see Announcements). Blank: none. */
        val announcement: String = "",
    )

    private val defaults: Map<String, Any> = mapOf(
        KEY_DISABLE_RUNTIME_SHADERS to false,
        KEY_DISABLE_LIQUID_GLASS to false,
        KEY_DISABLE_LENS_EFFECTS to false,
        KEY_DISABLE_PLAY_IN_APP_UPDATES to false,
        KEY_LISTEN_TOGETHER_ENABLED to true,
        KEY_LISTEN_TOGETHER_SERVER to "",
        KEY_MIN_SUPPORTED_VERSION to "",
        KEY_FORCE_UPDATE to false,
        KEY_ANNOUNCEMENT to "",
    )

    private val _flags = MutableStateFlow(Flags())
    val flags: StateFlow<Flags> = _flags.asStateFlow()

    /** Call once from Application.onCreate. Non-blocking. */
    fun init(context: Context) {
        if (FirebaseApp.getApps(context.applicationContext).isEmpty()) return
        val config = runCatching { FirebaseRemoteConfig.getInstance() }.getOrNull() ?: return
        config.setConfigSettingsAsync(
            FirebaseRemoteConfigSettings.Builder()
                .setMinimumFetchIntervalInSeconds(if (BuildConfig.DEBUG) 0 else 3600)
                .build()
        )
        config.setDefaultsAsync(defaults)
        // Values activated in a previous session apply as soon as they load from disk.
        config.ensureInitialized().addOnCompleteListener { publish(config) }
        fetch(config)
    }

    private var lastFetch = 0L

    /** The music can keep the app running for days, so opening it asks again, at most once an hour. */
    fun refresh(context: Context) {
        if (lastFetch == 0L || SystemClock.elapsedRealtime() - lastFetch < 3_600_000) return
        if (FirebaseApp.getApps(context.applicationContext).isEmpty()) return
        fetch(runCatching { FirebaseRemoteConfig.getInstance() }.getOrNull() ?: return)
    }

    private fun fetch(config: FirebaseRemoteConfig) {
        lastFetch = SystemClock.elapsedRealtime()
        config.fetchAndActivate().addOnCompleteListener { task ->
            if (!task.isSuccessful) Timber.w(task.exception, "Remote Config fetch failed; keeping cached values")
            publish(config)
        }
    }

    private fun publish(config: FirebaseRemoteConfig) {
        val updated = Flags(
            disableRuntimeShaders = config.getBoolean(KEY_DISABLE_RUNTIME_SHADERS),
            disableLiquidGlass = config.getBoolean(KEY_DISABLE_LIQUID_GLASS),
            disableLensEffects = config.getBoolean(KEY_DISABLE_LENS_EFFECTS),
            disablePlayInAppUpdates = config.getBoolean(KEY_DISABLE_PLAY_IN_APP_UPDATES),
            // Until the defaults are in, an unknown key would read as false and hide the feature.
            listenTogetherEnabled = config.getValue(KEY_LISTEN_TOGETHER_ENABLED).let {
                it.source == FirebaseRemoteConfig.VALUE_SOURCE_STATIC || config.getBoolean(KEY_LISTEN_TOGETHER_ENABLED)
            },
            listenTogetherServer = config.getString(KEY_LISTEN_TOGETHER_SERVER).trim(),
            minSupportedVersion = config.getString(KEY_MIN_SUPPORTED_VERSION).trim(),
            forceUpdate = config.getBoolean(KEY_FORCE_UPDATE),
            announcement = config.getString(KEY_ANNOUNCEMENT).trim(),
        )
        if (updated != _flags.value) {
            ErrorReporter.breadcrumb("remote flags: $updated")
            _flags.value = updated
        }
    }
}
