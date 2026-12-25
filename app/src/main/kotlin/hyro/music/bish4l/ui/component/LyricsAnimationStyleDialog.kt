package hyro.music.bish4l.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.datastore.preferences.core.edit
import dev.chrisbanes.haze.HazeState
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.LyricsAnimationStyle
import hyro.music.bish4l.constants.LyricsAnimationStyleKey
import hyro.music.bish4l.extensions.toEnum
import hyro.music.bish4l.utils.dataStore
import hyro.music.bish4l.utils.get
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun LyricsAnimationStyle.getDisplayName(): String = when (this) {
    LyricsAnimationStyle.NONE -> stringResource(R.string.none)
    LyricsAnimationStyle.FADE -> stringResource(R.string.fade)
    LyricsAnimationStyle.GLOW -> stringResource(R.string.glow)
    LyricsAnimationStyle.SLIDE -> stringResource(R.string.slide)
    LyricsAnimationStyle.KARAOKE -> stringResource(R.string.karaoke)
    LyricsAnimationStyle.APPLE -> stringResource(R.string.apple_music_style)
    LyricsAnimationStyle.APPLE_V2 -> stringResource(R.string.apple_music_style_letter)
    LyricsAnimationStyle.vivi_fluid -> stringResource(R.string.vivi_fluid)
    LyricsAnimationStyle.LYRICS_V2 -> stringResource(R.string.lyrics_v2_fluid)
    LyricsAnimationStyle.METRO_LYRICS -> stringResource(R.string.lyrics_animation_metro)
    LyricsAnimationStyle.BETTER_LYRICS -> stringResource(R.string.better_lyrics)
}

@Composable
fun LyricsAnimationStyleDialog(
    current: LyricsAnimationStyle,
    onDismiss: () -> Unit,
    onSelect: (LyricsAnimationStyle) -> Unit,
    hazeState: HazeState? = null,
) {
    EnumDialog(
        onDismiss = onDismiss,
        onSelect = { onSelect(it.toEffectiveStyle()) },
        title = stringResource(R.string.lyrics_animation_style),
        current = current.toEffectiveStyle(),
        values = LyricsAnimationStyle.AVAILABLE_STYLES,
        valueText = { it.getDisplayName() },
        hazeState = hazeState,
    )
}

@Composable
fun rememberLyricsAnimationStylePreference(
    defaultValue: LyricsAnimationStyle = LyricsAnimationStyle.DEFAULT,
): MutableState<LyricsAnimationStyle> {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val safeDefault = defaultValue.toEffectiveStyle()

    fun sanitize(value: Any?): LyricsAnimationStyle {
        val str = if (value != null && value is String) value else null
        val parsed = str.toEnum(defaultValue = safeDefault)
        return parsed.toEffectiveStyle()
    }

    val initialValue = run {
        val raw = try { context.dataStore.get(LyricsAnimationStyleKey) } catch (e: Exception) { null }
        sanitize(raw)
    }

    LaunchedEffect(Unit) {
        val raw = try { context.dataStore.get(LyricsAnimationStyleKey) } catch (e: Exception) { null }
        if (raw is String) {
            val parsed = raw.toEnum(defaultValue = safeDefault)
            if (parsed !in LyricsAnimationStyle.AVAILABLE_STYLES) {
                context.dataStore.edit {
                    it[LyricsAnimationStyleKey] = LyricsAnimationStyle.METRO_LYRICS.name
                }
            }
        }
    }

    val state = remember {
        context.dataStore.data
            .map { prefs ->
                val raw = try { prefs[LyricsAnimationStyleKey] } catch (e: Exception) { null }
                if (raw is String) {
                    val parsed = raw.toEnum(defaultValue = safeDefault)
                    if (parsed !in LyricsAnimationStyle.AVAILABLE_STYLES) {
                        coroutineScope.launch {
                            context.dataStore.edit {
                                it[LyricsAnimationStyleKey] = LyricsAnimationStyle.METRO_LYRICS.name
                            }
                        }
                        LyricsAnimationStyle.METRO_LYRICS
                    } else {
                        parsed
                    }
                } else {
                    safeDefault
                }
            }
            .distinctUntilChanged()
    }.collectAsState(initialValue)

    return remember {
        object : MutableState<LyricsAnimationStyle> {
            override var value: LyricsAnimationStyle
                get() = state.value.toEffectiveStyle()
                set(value) {
                    val effective = value.toEffectiveStyle()
                    coroutineScope.launch {
                        context.dataStore.edit {
                            it[LyricsAnimationStyleKey] = effective.name
                        }
                    }
                }

            override fun component1() = value

            override fun component2(): (LyricsAnimationStyle) -> Unit = { value = it }
        }
    }
}
