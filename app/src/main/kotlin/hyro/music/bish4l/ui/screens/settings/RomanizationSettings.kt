

package hyro.music.bish4l.ui.screens.settings

import androidx.compose.foundation.layout.Column

import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.component.SettingsBarTitle
import hyro.music.bish4l.ui.component.SettingsTitle
import hyro.music.bish4l.ui.component.SettingsSwitch
import hyro.music.bish4l.constants.LyricsRomanizeAsMainKey
import hyro.music.bish4l.constants.LyricsRomanizeBelarusianKey
import hyro.music.bish4l.constants.LyricsRomanizeBulgarianKey
import hyro.music.bish4l.constants.LyricsRomanizeChineseKey
import hyro.music.bish4l.constants.LyricsRomanizeHindiKey
import hyro.music.bish4l.constants.LyricsRomanizePunjabiKey
import hyro.music.bish4l.constants.LyricsRomanizeCyrillicByLineKey
import hyro.music.bish4l.constants.LyricsRomanizeJapaneseKey
import hyro.music.bish4l.constants.LyricsRomanizeKoreanKey
import hyro.music.bish4l.constants.LyricsRomanizeKyrgyzKey
import hyro.music.bish4l.constants.LyricsRomanizeMacedonianKey
import hyro.music.bish4l.constants.LyricsRomanizeRussianKey
import hyro.music.bish4l.constants.LyricsRomanizeSerbianKey
import hyro.music.bish4l.constants.LyricsRomanizeUkrainianKey
import hyro.music.bish4l.ui.component.ActionPromptDialog
import hyro.music.bish4l.ui.component.IconButton
import hyro.music.bish4l.ui.component.Material3SettingsGroup
import hyro.music.bish4l.ui.component.Material3SettingsItem
import hyro.music.bish4l.ui.utils.backToMain
import hyro.music.bish4l.utils.rememberPreference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RomanizationSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
highlightKey: String? = null) {
    val scrollState = androidx.compose.foundation.rememberScrollState()

    val context = LocalContext.current

    val (lyricsRomanizeAsMain, onLyricsRomanizeAsMainChange) = rememberPreference(LyricsRomanizeAsMainKey, defaultValue = false)
    val (lyricsRomanizeJapanese, onLyricsRomanizeJapaneseChange) = rememberPreference(LyricsRomanizeJapaneseKey, defaultValue = true)
    val (lyricsRomanizeKorean, onLyricsRomanizeKoreanChange) = rememberPreference(LyricsRomanizeKoreanKey, defaultValue = true)
    val (lyricsRomanizeChinese, onLyricsRomanizeChineseChange) = rememberPreference(LyricsRomanizeChineseKey, defaultValue = true)
    val (lyricsRomanizeHindi, onLyricsRomanizeHindiChange) = rememberPreference(LyricsRomanizeHindiKey, defaultValue = true)
    val (lyricsRomanizePunjabi, onLyricsRomanizePunjabiChange) = rememberPreference(LyricsRomanizePunjabiKey, defaultValue = true)
    val (lyricsRomanizeRussian, onLyricsRomanizeRussianChange) = rememberPreference(LyricsRomanizeRussianKey, defaultValue = true)
    val (lyricsRomanizeUkrainian, onLyricsRomanizeUkrainianChange) = rememberPreference(LyricsRomanizeUkrainianKey, defaultValue = true)
    val (lyricsRomanizeSerbian, onLyricsRomanizeSerbianChange) = rememberPreference(LyricsRomanizeSerbianKey, defaultValue = true)
    val (lyricsRomanizeBulgarian, onLyricsRomanizeBulgarianChange) = rememberPreference(LyricsRomanizeBulgarianKey, defaultValue = true)
    val (lyricsRomanizeBelarusian, onLyricsRomanizeBelarusianChange) = rememberPreference(LyricsRomanizeBelarusianKey, defaultValue = true)
    val (lyricsRomanizeKyrgyz, onLyricsRomanizeKyrgyzChange) = rememberPreference(LyricsRomanizeKyrgyzKey, defaultValue = true)
    val (lyricsRomanizeMacedonian, onLyricsRomanizeMacedonianChange) = rememberPreference(LyricsRomanizeMacedonianKey, defaultValue = true)
    val (lyricsRomanizeCyrillicByLine, onLyricsRomanizeCyrillicByLineChange) = rememberPreference(LyricsRomanizeCyrillicByLineKey, defaultValue = false)
    val (showDialog, setShowDialog) = remember { mutableStateOf(false) }

    val pageTitle = stringResource(R.string.lyrics_romanize_title)
    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal))
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top)))
        SettingsTitle(pageTitle)

        Spacer(modifier = Modifier.height(16.dp))

        Material3SettingsGroup(scrollState = scrollState, 
            title = stringResource(R.string.general),
            items = listOf(
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.lyrics_romanize_as_main)),
                    icon = painterResource(R.drawable.settings_lyrics),
                    title = { Text(stringResource(R.string.lyrics_romanize_as_main)) },
                    description = { Text(stringResource(R.string.lyrics_romanize_as_main_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = lyricsRomanizeAsMain,
                            onCheckedChange = onLyricsRomanizeAsMainChange,
                        )
                    },
                    onClick = { onLyricsRomanizeAsMainChange(!lyricsRomanizeAsMain) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.lyrics_romanize_japanese)),
                    icon = painterResource(R.drawable.settings_japanese),
                    title = { Text(stringResource(R.string.lyrics_romanize_japanese)) },
                    description = { Text(stringResource(R.string.lyrics_romanize_japanese_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = lyricsRomanizeJapanese,
                            onCheckedChange = onLyricsRomanizeJapaneseChange,
                        )
                    },
                    onClick = { onLyricsRomanizeJapaneseChange(!lyricsRomanizeJapanese) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.lyrics_romanize_korean)),
                    icon = painterResource(R.drawable.settings_korean),
                    title = { Text(stringResource(R.string.lyrics_romanize_korean)) },
                    description = { Text(stringResource(R.string.lyrics_romanize_korean_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = lyricsRomanizeKorean,
                            onCheckedChange = onLyricsRomanizeKoreanChange,
                        )
                    },
                    onClick = { onLyricsRomanizeKoreanChange(!lyricsRomanizeKorean) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.lyrics_romanize_chinese)),
                    icon = painterResource(R.drawable.settings_chinese),
                    title = { Text(stringResource(R.string.lyrics_romanize_chinese)) },
                    description = { Text(stringResource(R.string.lyrics_romanize_chinese_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = lyricsRomanizeChinese,
                            onCheckedChange = onLyricsRomanizeChineseChange,
                        )
                    },
                    onClick = { onLyricsRomanizeChineseChange(!lyricsRomanizeChinese) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.lyrics_romanize_hindi)),
                    icon = painterResource(R.drawable.settings_translate),
                    title = { Text(stringResource(R.string.lyrics_romanize_hindi)) },
                    description = { Text(stringResource(R.string.lyrics_romanize_hindi_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = lyricsRomanizeHindi,
                            onCheckedChange = onLyricsRomanizeHindiChange,
                        )
                    },
                    onClick = { onLyricsRomanizeHindiChange(!lyricsRomanizeHindi) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.lyrics_romanize_punjabi)),
                    icon = painterResource(R.drawable.settings_translate),
                    title = { Text(stringResource(R.string.lyrics_romanize_punjabi)) },
                    description = { Text(stringResource(R.string.lyrics_romanize_punjabi_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = lyricsRomanizePunjabi,
                            onCheckedChange = onLyricsRomanizePunjabiChange,
                        )
                    },
                    onClick = { onLyricsRomanizePunjabiChange(!lyricsRomanizePunjabi) }
                )
            )
        )

        

        Spacer(modifier = Modifier.height(16.dp))

        Material3SettingsGroup(scrollState = scrollState, 
            title = stringResource(R.string.lyrics_romanization_cyrillic),
            items = listOf(
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.lyrics_romanize_russian)),
                    icon = painterResource(R.drawable.settings_cyrillic),
                    title = { Text(stringResource(R.string.lyrics_romanize_russian)) },
                    description = { Text(stringResource(R.string.lyrics_romanize_russian_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = lyricsRomanizeRussian,
                            onCheckedChange = onLyricsRomanizeRussianChange,
                        )
                    },
                    onClick = { onLyricsRomanizeRussianChange(!lyricsRomanizeRussian) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.lyrics_romanize_ukrainian)),
                    icon = painterResource(R.drawable.settings_cyrillic),
                    title = { Text(stringResource(R.string.lyrics_romanize_ukrainian)) },
                    description = { Text(stringResource(R.string.lyrics_romanize_ukrainian_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = lyricsRomanizeUkrainian,
                            onCheckedChange = onLyricsRomanizeUkrainianChange,
                        )
                    },
                    onClick = { onLyricsRomanizeUkrainianChange(!lyricsRomanizeUkrainian) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.lyrics_romanize_serbian)),
                    icon = painterResource(R.drawable.settings_cyrillic),
                    title = { Text(stringResource(R.string.lyrics_romanize_serbian)) },
                    description = { Text(stringResource(R.string.lyrics_romanize_serbian_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = lyricsRomanizeSerbian,
                            onCheckedChange = onLyricsRomanizeSerbianChange,
                        )
                    },
                    onClick = { onLyricsRomanizeSerbianChange(!lyricsRomanizeSerbian) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.lyrics_romanize_bulgarian)),
                    icon = painterResource(R.drawable.settings_cyrillic),
                    title = { Text(stringResource(R.string.lyrics_romanize_bulgarian)) },
                    description = { Text(stringResource(R.string.lyrics_romanize_bulgarian_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = lyricsRomanizeBulgarian,
                            onCheckedChange = onLyricsRomanizeBulgarianChange,
                        )
                    },
                    onClick = { onLyricsRomanizeBulgarianChange(!lyricsRomanizeBulgarian) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.lyrics_romanize_belarusian)),
                    icon = painterResource(R.drawable.settings_cyrillic),
                    title = { Text(stringResource(R.string.lyrics_romanize_belarusian)) },
                    description = { Text(stringResource(R.string.lyrics_romanize_belarusian_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = lyricsRomanizeBelarusian,
                            onCheckedChange = onLyricsRomanizeBelarusianChange,
                        )
                    },
                    onClick = { onLyricsRomanizeBelarusianChange(!lyricsRomanizeBelarusian) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.lyrics_romanize_kyrgyz)),
                    icon = painterResource(R.drawable.settings_cyrillic),
                    title = { Text(stringResource(R.string.lyrics_romanize_kyrgyz)) },
                    description = { Text(stringResource(R.string.lyrics_romanize_kyrgyz_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = lyricsRomanizeKyrgyz,
                            onCheckedChange = onLyricsRomanizeKyrgyzChange,
                        )
                    },
                    onClick = { onLyricsRomanizeKyrgyzChange(!lyricsRomanizeKyrgyz) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.lyrics_romanize_macedonian)),
                    icon = painterResource(R.drawable.settings_cyrillic),
                    title = { Text(stringResource(R.string.lyrics_romanize_macedonian)) },
                    description = { Text(stringResource(R.string.lyrics_romanize_macedonian_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = lyricsRomanizeMacedonian,
                            onCheckedChange = onLyricsRomanizeMacedonianChange,
                        )
                    },
                    onClick = { onLyricsRomanizeMacedonianChange(!lyricsRomanizeMacedonian) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.line_by_line_option_title)),
                    icon = painterResource(R.drawable.settings_warning),
                    title = { Text(stringResource(R.string.line_by_line_option_title)) },
                    description = { Text(stringResource(R.string.line_by_line_option_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = lyricsRomanizeCyrillicByLine,
                            onCheckedChange = {
                                if (it) {
                                    setShowDialog(true)
                                } else {
                                    onLyricsRomanizeCyrillicByLineChange(false)
                                }
                            },
                        )
                    },
                    onClick = {
                        if (!lyricsRomanizeCyrillicByLine) {
                            setShowDialog(true)
                        } else {
                            onLyricsRomanizeCyrillicByLineChange(false)
                        }
                    }
                )
            )
        )
        if (showDialog) {
            ActionPromptDialog(
                title = stringResource(R.string.line_by_line_dialog_title),
                onDismiss = { setShowDialog(false) },
                onConfirm = {
                    onLyricsRomanizeCyrillicByLineChange(true)
                    setShowDialog(false)
                },
                onCancel = { setShowDialog(false) },
                content = {
                    Text(stringResource(R.string.line_by_line_dialog_desc))
                }
            )
        }
    
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)))
    }

    TopAppBar(
        title = { SettingsBarTitle(pageTitle) { scrollState.value > 120 } },
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = navController::backToMain,
            ) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = null,
                )
            }
        }
    )
}
