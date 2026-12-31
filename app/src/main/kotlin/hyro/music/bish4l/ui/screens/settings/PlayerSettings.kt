

package hyro.music.bish4l.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import hyro.music.bish4l.BuildConfig
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.LocalDatabase
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.component.SettingsBarTitle
import hyro.music.bish4l.ui.component.SettingsTitle
import hyro.music.bish4l.ui.component.SettingsSlider
import hyro.music.bish4l.ui.component.SettingsSwitch
import hyro.music.bish4l.constants.AudioNormalizationKey
import hyro.music.bish4l.constants.AudioOffload
import hyro.music.bish4l.constants.AudioQuality
import hyro.music.bish4l.constants.AudioQualityKey
import hyro.music.bish4l.constants.AutoDownloadOnLikeKey
import hyro.music.bish4l.constants.AutomixCrossfadeKey
import hyro.music.bish4l.constants.AutomixDebugOverlayKey
import hyro.music.bish4l.constants.CrossfadeDurationKey
import hyro.music.bish4l.constants.CrossfadeEnabledKey
import hyro.music.bish4l.constants.CrossfadeGaplessKey
import hyro.music.bish4l.constants.AutoLoadMoreKey
import hyro.music.bish4l.constants.AutoSkipNextOnErrorKey
import hyro.music.bish4l.constants.DisableLoadMoreWhenRepeatAllKey
import hyro.music.bish4l.constants.EnableGoogleCastKey
import hyro.music.bish4l.constants.HistoryDuration
import hyro.music.bish4l.constants.DefaultMusicVideoMode
import hyro.music.bish4l.constants.MusicVideoMode
import hyro.music.bish4l.constants.MusicVideoModeKey
import hyro.music.bish4l.constants.MusicVideoQuality
import hyro.music.bish4l.constants.MusicVideoQualityKey
import hyro.music.bish4l.constants.KeepScreenOn
import hyro.music.bish4l.constants.PauseOnMute
import hyro.music.bish4l.constants.PersistentQueueKey
import hyro.music.bish4l.constants.PersistentShuffleAcrossQueuesKey
import hyro.music.bish4l.constants.PreventDuplicateTracksInQueueKey
import hyro.music.bish4l.constants.RememberShuffleAndRepeatKey
import hyro.music.bish4l.constants.ResumeOnBluetoothConnectKey
import hyro.music.bish4l.constants.SeekExtraSeconds
import hyro.music.bish4l.constants.ShufflePlaylistFirstKey
import hyro.music.bish4l.constants.SimilarContent

import hyro.music.bish4l.constants.SkipSilenceInstantKey
import hyro.music.bish4l.constants.SkipSilenceKey
import hyro.music.bish4l.constants.StopMusicOnTaskClearKey
import hyro.music.bish4l.constants.EnableExportAsMp3Key

import hyro.music.bish4l.constants.PreloadNextSongEnabledKey
import hyro.music.bish4l.constants.PreloadNextSongLimitKey
import hyro.music.bish4l.constants.PreloadLyricsEnabledKey

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import hyro.music.bish4l.ui.component.DefaultDialog
import hyro.music.bish4l.ui.component.EnumDialog
import hyro.music.bish4l.ui.component.IconButton
import hyro.music.bish4l.ui.component.Material3SettingsGroup
import hyro.music.bish4l.ui.component.LocalSettingLevel
import hyro.music.bish4l.ui.component.Material3SettingsItem
import hyro.music.bish4l.ui.component.SettingLevel
import hyro.music.bish4l.ui.utils.backToMain
import hyro.music.bish4l.utils.rememberEnumPreference
import hyro.music.bish4l.utils.rememberPreference
import kotlin.math.roundToInt
import android.content.Intent
import android.net.Uri

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
highlightKey: String? = null) {
    val scrollState = androidx.compose.foundation.rememberScrollState()

    val (audioQuality, onAudioQualityChange) = rememberEnumPreference(
        AudioQualityKey,
        defaultValue = AudioQuality.AUTO
    )

    val (crossfadeEnabled, onCrossfadeEnabledChange) = rememberPreference(
        CrossfadeEnabledKey,
        defaultValue = false
    )
    val (crossfadeDuration, onCrossfadeDurationChange) = rememberPreference(
        CrossfadeDurationKey,
        defaultValue = 5f
    )
    val (automixCrossfade, onAutomixCrossfadeChange) = rememberPreference(
        AutomixCrossfadeKey,
        defaultValue = false
    )
    val database = LocalDatabase.current
    // Playlists have a Mix switch of their own; left on, their songs would go on mixing.
    val stopMixing = {
        onCrossfadeEnabledChange(false)
        onAutomixCrossfadeChange(false)
        database.query { turnOffPlaylistMixes() }
    }
    val (automixDebugOverlay, onAutomixDebugOverlayChange) = rememberPreference(
        AutomixDebugOverlayKey,
        defaultValue = false
    )
    val (crossfadeGapless, onCrossfadeGaplessChange) = rememberPreference(
        CrossfadeGaplessKey,
        defaultValue = true
    )
    val (persistentQueue, onPersistentQueueChange) = rememberPreference(
        PersistentQueueKey,
        defaultValue = true
    )
    val (skipSilence, onSkipSilenceChange) = rememberPreference(
        SkipSilenceKey,
        defaultValue = false
    )
    val (skipSilenceInstant, onSkipSilenceInstantChange) = rememberPreference(
        SkipSilenceInstantKey,
        defaultValue = false
    )
    val (audioNormalization, onAudioNormalizationChange) = rememberPreference(
        AudioNormalizationKey,
        defaultValue = true
    )

    val (audioOffload, onAudioOffloadChange) = rememberPreference(
        key = AudioOffload,
        defaultValue = false
    )


    val (preloadNextSongEnabled, onPreloadNextSongEnabledChange) = rememberPreference(
        key = PreloadNextSongEnabledKey,
        defaultValue = true
    )

    val (preloadNextSongLimit, onPreloadNextSongLimitChange) = rememberPreference(
        key = PreloadNextSongLimitKey,
        defaultValue = 10
    )

    val (preloadLyricsEnabled, onPreloadLyricsEnabledChange) = rememberPreference(
        key = PreloadLyricsEnabledKey,
        defaultValue = true
    )

    val (dataSaverEnabled, onDataSaverEnabledChange) = rememberPreference(
        key = hyro.music.bish4l.constants.DataSaverEnabledKey,
        defaultValue = false
    )

    val (enableExportAsMp3, onEnableExportAsMp3Change) = rememberPreference(
        key = EnableExportAsMp3Key,
        defaultValue = false
    )

    val context = androidx.compose.ui.platform.LocalContext.current

    val (enableGoogleCast, onEnableGoogleCastChange) = rememberPreference(
        key = EnableGoogleCastKey,
        defaultValue = true
    )

    val (seekExtraSeconds, onSeekExtraSeconds) = rememberPreference(
        SeekExtraSeconds,
        defaultValue = false
    )

    val (autoLoadMore, onAutoLoadMoreChange) = rememberPreference(
        AutoLoadMoreKey,
        defaultValue = true
    )
    val (disableLoadMoreWhenRepeatAll, onDisableLoadMoreWhenRepeatAllChange) = rememberPreference(
        DisableLoadMoreWhenRepeatAllKey,
        defaultValue = false
    )
    val (autoDownloadOnLike, onAutoDownloadOnLikeChange) = rememberPreference(
        AutoDownloadOnLikeKey,
        defaultValue = false
    )
    val (similarContentEnabled, similarContentEnabledChange) = rememberPreference(
        key = SimilarContent,
        defaultValue = true
    )
    val (autoSkipNextOnError, onAutoSkipNextOnErrorChange) = rememberPreference(
        AutoSkipNextOnErrorKey,
        defaultValue = false
    )
    val (persistentShuffleAcrossQueues, onPersistentShuffleAcrossQueuesChange) = rememberPreference(
        PersistentShuffleAcrossQueuesKey,
        defaultValue = false
    )
    val (rememberShuffleAndRepeat, onRememberShuffleAndRepeatChange) = rememberPreference(
        RememberShuffleAndRepeatKey,
        defaultValue = true
    )
    val (shufflePlaylistFirst, onShufflePlaylistFirstChange) = rememberPreference(
        ShufflePlaylistFirstKey,
        defaultValue = false
    )
    val (preventDuplicateTracksInQueue, onPreventDuplicateTracksInQueueChange) = rememberPreference(
        PreventDuplicateTracksInQueueKey,
        defaultValue = false
    )
    val (stopMusicOnTaskClear, onStopMusicOnTaskClearChange) = rememberPreference(
        StopMusicOnTaskClearKey,
        defaultValue = true
    )
    val (pauseOnMute, onPauseOnMuteChange) = rememberPreference(
        PauseOnMute,
        defaultValue = false
    )
    val (resumeOnBluetoothConnect, onResumeOnBluetoothConnectChange) = rememberPreference(
        ResumeOnBluetoothConnectKey,
        defaultValue = false
    )
    val (keepScreenOn, onKeepScreenOnChange) = rememberPreference(
        KeepScreenOn,
        defaultValue = false
    )
    val (historyDuration, onHistoryDurationChange) = rememberPreference(
        HistoryDuration,
        defaultValue = 1f
    )

    var showAudioQualityDialog by remember { mutableStateOf(false) }
    var showDownloadQualityDialog by remember { mutableStateOf(false) }
    var showMusicVideoDialog by remember { mutableStateOf(false) }
    var showMusicVideoQualityDialog by remember { mutableStateOf(false) }

    val (musicVideoMode, onMusicVideoModeChange) = rememberEnumPreference(
        MusicVideoModeKey,
        defaultValue = DefaultMusicVideoMode
    )
    val (musicVideoQuality, onMusicVideoQualityChange) = rememberEnumPreference(
        MusicVideoQualityKey,
        defaultValue = MusicVideoQuality.AUTO
    )
    var showPlaybackEngineDialog by remember { mutableStateOf(false) }

    val (playbackEngine, onPlaybackEngineChange) = rememberEnumPreference(
        hyro.music.bish4l.constants.PlaybackEngineKey,
        defaultValue = hyro.music.bish4l.constants.PlaybackEngine.AUTO
    )

    val (downloadQuality, onDownloadQualityChange) = rememberEnumPreference(
        hyro.music.bish4l.constants.DownloadQualityKey,
        defaultValue = hyro.music.bish4l.constants.DownloadQuality.YOUTUBE
    )

    if (showAudioQualityDialog) {
        EnumDialog(
            onDismiss = { showAudioQualityDialog = false },
            onSelect = {
                onAudioQualityChange(it)
                showAudioQualityDialog = false
            },
            title = stringResource(R.string.audio_quality),
            current = audioQuality,
            values = listOf(AudioQuality.AUTO, AudioQuality.HIGH, AudioQuality.NORMAL, AudioQuality.LOW),
            valueText = {
                when (it) {
                    AudioQuality.AUTO -> stringResource(R.string.audio_quality_auto)
                    AudioQuality.HIGH -> stringResource(R.string.audio_quality_high)
                    AudioQuality.NORMAL -> stringResource(R.string.audio_quality_normal)
                    AudioQuality.LOW -> stringResource(R.string.audio_quality_low_saver)
                    AudioQuality.OPUS -> stringResource(R.string.audio_quality_high)
                }
            },
            valueDescription = {
                when (it) {
                    AudioQuality.AUTO -> "Selects best quality based on network strength"
                    AudioQuality.HIGH -> "Highest available bitrate (160 kbps Opus / 128 kbps AAC)"
                    AudioQuality.NORMAL -> "Balanced quality and data usage (~128 kbps)"
                    AudioQuality.LOW -> "Data saver format (48-70 kbps Opus/AAC)"
                    AudioQuality.OPUS -> ""
                }
            }
        )
    }

    if (showMusicVideoDialog) {
        EnumDialog(
            onDismiss = { showMusicVideoDialog = false },
            onSelect = {
                onMusicVideoModeChange(it)
                showMusicVideoDialog = false
            },
            title = stringResource(R.string.music_video),
            current = musicVideoMode,
            values = MusicVideoMode.entries,
            valueText = { musicVideoModeText(it) },
        )
    }

    if (showMusicVideoQualityDialog) {
        EnumDialog(
            onDismiss = { showMusicVideoQualityDialog = false },
            onSelect = {
                onMusicVideoQualityChange(it)
                showMusicVideoQualityDialog = false
            },
            title = stringResource(R.string.music_video_quality),
            current = musicVideoQuality,
            values = MusicVideoQuality.entries,
            valueText = { musicVideoQualityText(it) },
        )
    }

    if (showDownloadQualityDialog) {
        EnumDialog(
            onDismiss = { showDownloadQualityDialog = false },
            onSelect = {
                onDownloadQualityChange(it)
                showDownloadQualityDialog = false
            },
            title = stringResource(R.string.download_quality_title),
            current = downloadQuality,
            values = listOf(hyro.music.bish4l.constants.DownloadQuality.YOUTUBE),
            valueText = {
                when (it) {
                    hyro.music.bish4l.constants.DownloadQuality.YOUTUBE -> "YouTube Music (AAC/Default)"
                    else -> ""
                }
            }
        )
    }

    if (showPlaybackEngineDialog) {
        EnumDialog(
            onDismiss = { showPlaybackEngineDialog = false },
            onSelect = {
                onPlaybackEngineChange(it)
                hyro.music.bish4l.utils.YTPlayerUtils.playbackEngine = it
                showPlaybackEngineDialog = false
            },
            title = "Playback Engine",
            current = playbackEngine,
            values = listOf(
                hyro.music.bish4l.constants.PlaybackEngine.POTOKEN,
                hyro.music.bish4l.constants.PlaybackEngine.BRAVEPIPE,
                hyro.music.bish4l.constants.PlaybackEngine.AUTO,
            ),
            valueText = {
                when (it) {
                    hyro.music.bish4l.constants.PlaybackEngine.POTOKEN -> "PoToken (Recommended)"
                    hyro.music.bish4l.constants.PlaybackEngine.BRAVEPIPE -> "BravePipe (NewPipe)"
                    hyro.music.bish4l.constants.PlaybackEngine.AUTO -> "Auto (Try Both)"
                }
            },
            valueDescription = {
                when (it) {
                    hyro.music.bish4l.constants.PlaybackEngine.POTOKEN -> "Uses WebView PoToken + CipherDeobfuscator. Most reliable and future-proof."
                    hyro.music.bish4l.constants.PlaybackEngine.BRAVEPIPE -> "Uses NewPipe extractor for stream resolution. Lightweight but may break with YouTube updates."
                    hyro.music.bish4l.constants.PlaybackEngine.AUTO -> "Tries PoToken first, falls back to BravePipe if it fails."
                }
            }
        )
    }

    val pageTitle = stringResource(if (LocalSettingLevel.current == SettingLevel.ADVANCED) R.string.advanced_player else R.string.player_and_audio)
    Column(
        Modifier
            .windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Horizontal
                )
            )
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp)
    ) {
        var showCrossfadeBetaDialog by remember { mutableStateOf(false) }

        if (showCrossfadeBetaDialog) {
            DefaultDialog(
                onDismiss = { showCrossfadeBetaDialog = false },
                title = { Text(stringResource(R.string.crossfade_beta_title)) },
                buttons = {
                    TextButton(onClick = { showCrossfadeBetaDialog = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                    TextButton(onClick = {
                        showCrossfadeBetaDialog = false
                        onCrossfadeEnabledChange(true)
                    }) {
                        Text(stringResource(R.string.enable))
                    }
                }
            ) {
                Text(stringResource(R.string.crossfade_beta_message))
            }
        }





        Spacer(
            Modifier.windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Top
                )
            )
        )
        SettingsTitle(pageTitle)

        Material3SettingsGroup(
            scrollState = scrollState,
            title = "Data Saver",
            items = buildList {
                add(Material3SettingsItem(
                    isHighlighted = (highlightKey == "Data Saver Mode (Beta)"),
                    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_data),
                    title = { Text("Data Saver Mode (Beta)") },
                    description = { Text("Disable lyrics, videos, preloading, background syncs, and force Opus audio to save data.") },
                    trailingContent = {
                        SettingsSwitch(
                            checked = dataSaverEnabled,
                            onCheckedChange = onDataSaverEnabledChange,
                        )
                    },
                    onClick = { onDataSaverEnabledChange(!dataSaverEnabled) }
                ))
            }
        )

        Material3SettingsGroup(scrollState = scrollState, 
            title = stringResource(R.string.player),
            items = buildList {
                add(Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.audio_quality)),
    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_wave),
                    title = { Text(stringResource(R.string.audio_quality)) },
                    value = {
                        Text(
                            when (audioQuality) {
                                AudioQuality.AUTO -> stringResource(R.string.audio_quality_auto)
                                AudioQuality.HIGH -> stringResource(R.string.audio_quality_high)
                                AudioQuality.NORMAL -> stringResource(R.string.audio_quality_normal)
                                AudioQuality.LOW -> stringResource(R.string.audio_quality_low_saver)
                                AudioQuality.OPUS -> stringResource(R.string.audio_quality_high)
                            }
                        )
                    },
                    onClick = { showAudioQualityDialog = true }
                ))

                add(Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.music_video)),
                    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_video),
                    title = { Text(stringResource(R.string.music_video)) },
                    description = {
                        Text(musicVideoModeText(musicVideoMode) + "\n" + stringResource(R.string.music_video_desc))
                    },
                    onClick = { showMusicVideoDialog = true }
                ))

                add(Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.music_video_quality)),
                    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_hd),
                    title = { Text(stringResource(R.string.music_video_quality)) },
                    description = {
                        Text(musicVideoQualityText(musicVideoQuality) + "\n" + stringResource(R.string.music_video_quality_desc))
                    },
                    enabled = musicVideoMode != MusicVideoMode.OFF,
                    onClick = { showMusicVideoQualityDialog = true }
                ))
                
                add(Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.download_quality_title)),
    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_backup),
                    title = { Text(stringResource(R.string.download_quality_title)) },
                    description = {
                        Text(
                            when (downloadQuality) {
                                hyro.music.bish4l.constants.DownloadQuality.YOUTUBE -> "YouTube Music (AAC/Default)"
                                else -> "YouTube Music (AAC/Default)"
                            }
                        )
                    },
                    onClick = { showDownloadQualityDialog = true }
                ))

                add(Material3SettingsItem(
    isHighlighted = (highlightKey == "Playback Engine"),
    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_engine),
                    title = { Text("Playback Engine") },
                    description = {
                        Text(
                            when (playbackEngine) {
                                hyro.music.bish4l.constants.PlaybackEngine.POTOKEN -> "PoToken (Recommended)"
                                hyro.music.bish4l.constants.PlaybackEngine.BRAVEPIPE -> "BravePipe (NewPipe)"
                                hyro.music.bish4l.constants.PlaybackEngine.AUTO -> "Auto (Try Both)"
                            }
                        )
                    },
                    onClick = { showPlaybackEngineDialog = true }
                ))


                add(Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.crossfade)),
    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_crossfade),
                    title = { Text(stringResource(R.string.crossfade)) },
                    description = { 
                        Text(stringResource(R.string.crossfade_desc)) 
                    },
                    showBadge = true,
                    trailingContent = {
                        SettingsSwitch(
                            checked = crossfadeEnabled,
                            onCheckedChange = {
                                if (!crossfadeEnabled) {
                                    showCrossfadeBetaDialog = true
                                } else {
                                    stopMixing()
                                }
                            },
                        )
                    },
                    onClick = {
                        if (!crossfadeEnabled) {
                            showCrossfadeBetaDialog = true
                        } else {
                            stopMixing()
                        }
                    }
                ))
                if (crossfadeEnabled) {
                    add(Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.crossfade_duration)),
    level = SettingLevel.EVERYDAY,
                        icon = painterResource(R.drawable.settings_timer),
                        title = { Text(stringResource(R.string.crossfade_duration)) },
                        description = {
                            Column {
                                Text(pluralStringResource(R.plurals.seconds, crossfadeDuration.toInt(), crossfadeDuration.toInt()))
                                SettingsSlider(
                                    value = crossfadeDuration,
                                    onValueChange = onCrossfadeDurationChange,
                                    valueRange = 1f..15f,
                                    steps = 14
                                )
                            }
                        }
                    ))
                    add(Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.crossfade_gapless)),
                        icon = painterResource(R.drawable.settings_disc),
                        title = { Text(stringResource(R.string.crossfade_gapless)) },
                        description = { Text(stringResource(R.string.crossfade_gapless_desc)) },
                        trailingContent = {
                            SettingsSwitch(
                                checked = crossfadeGapless,
                                onCheckedChange = onCrossfadeGaplessChange,
                            )
                        },
                        onClick = { onCrossfadeGaplessChange(!crossfadeGapless) }
                    ))
                }
                
                add(Material3SettingsItem(
                    isHighlighted = highlightKey == stringResource(R.string.automix),
                    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_automix),
                    title = { Text(stringResource(R.string.automix)) },
                    description = { Text(stringResource(R.string.automix_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = automixCrossfade,
                            onCheckedChange = {
                                if (it) {
                                    onAutomixCrossfadeChange(true)
                                    onCrossfadeEnabledChange(true)
                                } else {
                                    stopMixing()
                                }
                            },
                        )
                    },
                    onClick = {
                        if (!automixCrossfade) {
                            onAutomixCrossfadeChange(true)
                            onCrossfadeEnabledChange(true)
                        } else {
                            stopMixing()
                        }
                    }
                ))
                if (automixCrossfade) {
                    add(Material3SettingsItem(
                        isHighlighted = highlightKey == stringResource(R.string.automix_debug),
                        level = SettingLevel.EVERYDAY,
                        icon = painterResource(R.drawable.settings_log),
                        title = { Text(stringResource(R.string.automix_debug)) },
                        description = { Text(stringResource(R.string.automix_debug_desc)) },
                        trailingContent = {
                            SettingsSwitch(
                                checked = automixDebugOverlay,
                                onCheckedChange = onAutomixDebugOverlayChange,
                            )
                        },
                        onClick = { onAutomixDebugOverlayChange(!automixDebugOverlay) }
                    ))
                }
                
                add(Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.history_duration)),
                    icon = painterResource(R.drawable.settings_history),
                    title = { Text(stringResource(R.string.history_duration)) },
                    description = {
                        SettingsSlider(
                            value = historyDuration,
                            onValueChange = { onHistoryDurationChange(it.roundToInt().toFloat()) },
                            valueRange = 1f..100f,
                            steps = 9
                        )
                    },
                    trailingContent = {
                        Text(text = historyDuration.roundToInt().toString())
                    }
                ))
                add(Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.skip_silence)),
                    icon = painterResource(R.drawable.settings_forward),
                    title = { Text(stringResource(R.string.skip_silence)) },
                    description = { Text(stringResource(R.string.skip_silence_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = skipSilence,
                            onCheckedChange = onSkipSilenceChange,
                        )
                    },
                    onClick = { onSkipSilenceChange(!skipSilence) }
                ))
                add(Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.skip_silence_instant)),
                    icon = painterResource(R.drawable.settings_skip),
                    title = { Text(stringResource(R.string.skip_silence_instant)) },
                    description = { Text(stringResource(R.string.skip_silence_instant_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = skipSilenceInstant,
                            onCheckedChange = { onSkipSilenceInstantChange(it) },
                            enabled = skipSilence,
                        )
                    },
                    onClick = { if (skipSilence) onSkipSilenceInstantChange(!skipSilenceInstant) }
                ))
                add(Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.audio_normalization)),
    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_volume),
                    title = { Text(stringResource(R.string.audio_normalization)) },
                    description = { Text(stringResource(R.string.audio_normalization_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = audioNormalization,
                            onCheckedChange = onAudioNormalizationChange,
                        )
                    },
                    onClick = { onAudioNormalizationChange(!audioNormalization) }
                ))
                add(Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.audio_offload)),
                    icon = painterResource(R.drawable.settings_wave),
                    title = { Text(stringResource(R.string.audio_offload)) },
                    description = {
                        Text(
                            if (crossfadeEnabled) stringResource(R.string.audio_offload_disabled_by_crossfade)
                            else stringResource(R.string.audio_offload_description)
                        )
                    },
                    trailingContent = {
                        SettingsSwitch(
                            checked = if (crossfadeEnabled) false else audioOffload,
                            onCheckedChange = onAudioOffloadChange,
                            enabled = !crossfadeEnabled,
                        )
                    },
                    onClick = { if (!crossfadeEnabled) onAudioOffloadChange(!audioOffload) }
                ))
                

                add(Material3SettingsItem(
    isHighlighted = (highlightKey == "Preload Next Song"),
                    icon = painterResource(R.drawable.settings_skip),
                    title = { Text("Preload Next Song") },
                    description = { Text("Cache the next song for gapless playback") },
                    trailingContent = {
                        SettingsSwitch(
                            checked = preloadNextSongEnabled,
                            onCheckedChange = onPreloadNextSongEnabledChange,
                        )
                    },
                    onClick = { onPreloadNextSongEnabledChange(!preloadNextSongEnabled) }
                ))

                if (preloadNextSongEnabled) {
                    add(Material3SettingsItem(
    isHighlighted = (highlightKey == "Preload Limit"),
                        icon = painterResource(R.drawable.settings_library),
                        title = { Text("Preload Limit") },
                        description = {
                            SettingsSlider(
                                value = preloadNextSongLimit.toFloat(),
                                onValueChange = { onPreloadNextSongLimitChange(it.roundToInt()) },
                                valueRange = 1f..10f,
                                steps = 9
                            )
                        },
                        trailingContent = {
                            Text(text = preloadNextSongLimit.toString())
                        }
                    ))
                    
                    add(Material3SettingsItem(
    isHighlighted = (highlightKey == "Preload Lyrics"),
                        icon = painterResource(R.drawable.settings_queue),
                        title = { Text("Preload Lyrics") },
                        description = { Text("Also cache lyrics for the preloaded songs") },
                        trailingContent = {
                            SettingsSwitch(
                                checked = preloadLyricsEnabled,
                                onCheckedChange = onPreloadLyricsEnabledChange,
                            )
                        },
                        onClick = { onPreloadLyricsEnabledChange(!preloadLyricsEnabled) }
                    ))
                }
                
                if (BuildConfig.CAST_AVAILABLE) {
                    add(Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.google_cast)),
                        icon = painterResource(R.drawable.settings_cast),
                        title = { Text(stringResource(R.string.google_cast)) },
                        description = { Text(stringResource(R.string.google_cast_description)) },
                        trailingContent = {
                            SettingsSwitch(
                                checked = enableGoogleCast,
                                onCheckedChange = onEnableGoogleCastChange,
                            )
                        },
                        onClick = { onEnableGoogleCastChange(!enableGoogleCast) }
                    ))
                }
                add(Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.seek_seconds_addup)),
                    icon = painterResource(R.drawable.settings_seek),
                    title = { Text(stringResource(R.string.seek_seconds_addup)) },
                    description = { Text(stringResource(R.string.seek_seconds_addup_description)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = seekExtraSeconds,
                            onCheckedChange = onSeekExtraSeconds,
                        )
                    },
                    onClick = { onSeekExtraSeconds(!seekExtraSeconds) }
                ))
                add(Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.echo_equalizer)),
    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_equalizer),
                    title = { Text(stringResource(R.string.echo_equalizer)) },
                    description = { Text(stringResource(R.string.echo_equalizer_desc)) },
                    onClick = { navController.navigate("settings/equalizer") }
                ))
            }
        )

        

        Material3SettingsGroup(scrollState = scrollState, 
            title = stringResource(R.string.queue),
            items = listOf(
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.persistent_queue)),
                    icon = painterResource(R.drawable.settings_queue),
                    title = { Text(stringResource(R.string.persistent_queue)) },
                    description = { Text(stringResource(R.string.persistent_queue_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = persistentQueue,
                            onCheckedChange = onPersistentQueueChange,
                        )
                    },
                    onClick = { onPersistentQueueChange(!persistentQueue) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.auto_load_more)),
    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_playlist_add),
                    title = { Text(stringResource(R.string.auto_load_more)) },
                    description = { Text(stringResource(R.string.auto_load_more_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = autoLoadMore,
                            onCheckedChange = onAutoLoadMoreChange,
                        )
                    },
                    onClick = { onAutoLoadMoreChange(!autoLoadMore) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.disable_load_more_when_repeat_all)),
                    icon = painterResource(R.drawable.settings_repeat),
                    title = { Text(stringResource(R.string.disable_load_more_when_repeat_all)) },
                    description = { Text(stringResource(R.string.disable_load_more_when_repeat_all_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = disableLoadMoreWhenRepeatAll,
                            onCheckedChange = onDisableLoadMoreWhenRepeatAllChange,
                        )
                    },
                    onClick = { onDisableLoadMoreWhenRepeatAllChange(!disableLoadMoreWhenRepeatAll) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.auto_download_on_like)),
                    icon = painterResource(R.drawable.settings_backup),
                    title = { Text(stringResource(R.string.auto_download_on_like)) },
                    description = { Text(stringResource(R.string.auto_download_on_like_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = autoDownloadOnLike,
                            onCheckedChange = onAutoDownloadOnLikeChange,
                        )
                    },
                    onClick = { onAutoDownloadOnLikeChange(!autoDownloadOnLike) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.enable_similar_content)),
                    icon = painterResource(R.drawable.settings_sparks),
                    title = { Text(stringResource(R.string.enable_similar_content)) },
                    description = { Text(stringResource(R.string.similar_content_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = similarContentEnabled,
                            onCheckedChange = similarContentEnabledChange,
                        )
                    },
                    onClick = { similarContentEnabledChange(!similarContentEnabled) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.persistent_shuffle_title)),
                    icon = painterResource(R.drawable.settings_shuffle),
                    title = { Text(stringResource(R.string.persistent_shuffle_title)) },
                    description = { Text(stringResource(R.string.persistent_shuffle_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = persistentShuffleAcrossQueues,
                            onCheckedChange = onPersistentShuffleAcrossQueuesChange,
                        )
                    },
                    onClick = { onPersistentShuffleAcrossQueuesChange(!persistentShuffleAcrossQueues) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.remember_shuffle_and_repeat)),
                    icon = painterResource(R.drawable.settings_shuffle),
                    title = { Text(stringResource(R.string.remember_shuffle_and_repeat)) },
                    description = { Text(stringResource(R.string.remember_shuffle_and_repeat_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = rememberShuffleAndRepeat,
                            onCheckedChange = onRememberShuffleAndRepeatChange,
                        )
                    },
                    onClick = { onRememberShuffleAndRepeatChange(!rememberShuffleAndRepeat) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.shuffle_playlist_first)),
                    icon = painterResource(R.drawable.settings_shuffle),
                    title = { Text(stringResource(R.string.shuffle_playlist_first)) },
                    description = { Text(stringResource(R.string.shuffle_playlist_first_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = shufflePlaylistFirst,
                            onCheckedChange = onShufflePlaylistFirstChange,
                        )
                    },
                    onClick = { onShufflePlaylistFirstChange(!shufflePlaylistFirst) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.prevent_duplicate_tracks_in_queue)),
                    icon = painterResource(R.drawable.settings_library),
                    title = { Text(stringResource(R.string.prevent_duplicate_tracks_in_queue)) },
                    description = { Text(stringResource(R.string.prevent_duplicate_tracks_in_queue_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = preventDuplicateTracksInQueue,
                            onCheckedChange = onPreventDuplicateTracksInQueueChange,
                        )
                    },
                    onClick = { onPreventDuplicateTracksInQueueChange(!preventDuplicateTracksInQueue) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.auto_skip_next_on_error)),
                    icon = painterResource(R.drawable.settings_skip),
                    title = { Text(stringResource(R.string.auto_skip_next_on_error)) },
                    description = { Text(stringResource(R.string.auto_skip_next_on_error_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = autoSkipNextOnError,
                            onCheckedChange = onAutoSkipNextOnErrorChange,
                        )
                    },
                    onClick = { onAutoSkipNextOnErrorChange(!autoSkipNextOnError) }
                )
            )
        )

        

        Material3SettingsGroup(scrollState = scrollState, 
            title = stringResource(R.string.misc),
            items = listOf(
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.stop_music_on_task_clear)),
                    icon = painterResource(R.drawable.settings_stop),
                    title = { Text(stringResource(R.string.stop_music_on_task_clear)) },
                    description = { Text(stringResource(R.string.stop_music_on_task_clear_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = stopMusicOnTaskClear,
                            onCheckedChange = onStopMusicOnTaskClearChange,
                        )
                    },
                    onClick = { onStopMusicOnTaskClearChange(!stopMusicOnTaskClear) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.pause_music_when_media_is_muted)),
                    icon = painterResource(R.drawable.settings_mute),
                    title = { Text(stringResource(R.string.pause_music_when_media_is_muted)) },
                    description = { Text(stringResource(R.string.pause_music_when_media_is_muted_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = pauseOnMute,
                            onCheckedChange = onPauseOnMuteChange,
                        )
                    },
                    onClick = { onPauseOnMuteChange(!pauseOnMute) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.resume_on_bluetooth_connect)),
                    icon = painterResource(R.drawable.settings_bluetooth),
                    title = { Text(stringResource(R.string.resume_on_bluetooth_connect)) },
                    description = { Text(stringResource(R.string.resume_on_bluetooth_connect_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = resumeOnBluetoothConnect,
                            onCheckedChange = onResumeOnBluetoothConnectChange,
                        )
                    },
                    onClick = { onResumeOnBluetoothConnectChange(!resumeOnBluetoothConnect) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.keep_screen_on_when_player_is_expanded)),
                    icon = painterResource(R.drawable.settings_screen),
                    title = { Text(stringResource(R.string.keep_screen_on_when_player_is_expanded)) },
                    description = { Text(stringResource(R.string.keep_screen_on_when_player_is_expanded_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = keepScreenOn,
                            onCheckedChange = onKeepScreenOnChange,
                        )
                    },
                    onClick = { onKeepScreenOnChange(!keepScreenOn) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.export_desc)),
                    icon = painterResource(R.drawable.settings_export),
                    title = { Text(stringResource(R.string.export_desc)) },
                    description = { Text("Show 'Export as MP3' in menus") },
                    trailingContent = {
                        SettingsSwitch(
                            checked = enableExportAsMp3,
                            onCheckedChange = onEnableExportAsMp3Change,
                        )
                    },
                    onClick = { onEnableExportAsMp3Change(!enableExportAsMp3) }
                ),
            )
        )
        Spacer(modifier = Modifier.height(16.dp))
    
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)))
    }

    TopAppBar(
        title = { SettingsBarTitle(pageTitle) { scrollState.value > 120 } },
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = navController::backToMain
            ) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = null
                )
            }
        }
    )
}

@Composable
private fun musicVideoModeText(mode: MusicVideoMode): String = stringResource(
    when (mode) {
        MusicVideoMode.ALWAYS -> R.string.music_video_always
        MusicVideoMode.WIFI_ONLY -> R.string.music_video_wifi_only
        MusicVideoMode.OFF -> R.string.music_video_off
    }
)

@Composable
private fun musicVideoQualityText(quality: MusicVideoQuality): String =
    quality.maxHeight?.let { "${it}p" } ?: stringResource(R.string.music_video_quality_auto)
