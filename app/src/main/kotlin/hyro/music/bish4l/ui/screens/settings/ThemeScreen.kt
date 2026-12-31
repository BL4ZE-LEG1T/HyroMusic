@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package hyro.music.bish4l.ui.screens.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.materialkolor.PaletteStyle
import com.materialkolor.rememberDynamicColorScheme
import androidx.annotation.DrawableRes
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.component.pageInk
import hyro.music.bish4l.ui.component.frosted
import hyro.music.bish4l.ui.component.SettingsHeading
import hyro.music.bish4l.ui.component.SettingsBarTitle
import hyro.music.bish4l.ui.component.SettingsTitle
import hyro.music.bish4l.ui.component.SettingsSwitch
import hyro.music.bish4l.constants.DarkModeKey
import hyro.music.bish4l.constants.DynamicThemeKey
import hyro.music.bish4l.constants.PureBlackKey
import hyro.music.bish4l.constants.SelectedThemeColorKey
import hyro.music.bish4l.ui.theme.DefaultThemeColor
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.utils.rememberEnumPreference
import hyro.music.bish4l.utils.rememberPreference

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue


@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ThemeScreen(
    navController: NavController,
highlightKey: String? = null) {
    val (darkMode, onDarkModeChange) = rememberEnumPreference(DarkModeKey, DarkMode.ON)
    val (pureBlack, onPureBlackChange) = rememberPreference(PureBlackKey, defaultValue = true)
    val (selectedThemeColorInt, onSelectedThemeColorChange) = rememberPreference(
        SelectedThemeColorKey,
        DefaultThemeColor.toArgb()
    )
    val (_, onDynamicThemeChange) = rememberPreference(DynamicThemeKey, defaultValue = true)

    val selectedThemeColor = Color(selectedThemeColorInt)

    val handleColorSelection: (Color) -> Unit = { color ->
        onSelectedThemeColorChange(color.toArgb())
        onDynamicThemeChange(color == DefaultThemeColor)
    }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { SettingsBarTitle(stringResource(R.string.theme_colors)) { listState.firstVisibleItemIndex > 0 } },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(painterResource(R.drawable.arrow_back), contentDescription = stringResource(R.string.cd_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { SettingsTitle(stringResource(R.string.theme_colors)) }
            item {
                SettingsHeading(stringResource(R.string.theme_mode))
                
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ThemeModeCard(
                            modifier = Modifier.weight(1f),
                            title = stringResource(R.string.dark_theme_follow_system),
                            icon = R.drawable.settings_appearance,
                            isSelected = darkMode == DarkMode.AUTO,
                            onClick = { onDarkModeChange(DarkMode.AUTO); onPureBlackChange(false) }
                        )
                        ThemeModeCard(
                            modifier = Modifier.weight(1f),
                            title = "Light",
                            icon = R.drawable.settings_sun,
                            isSelected = darkMode == DarkMode.OFF,
                            onClick = { onDarkModeChange(DarkMode.OFF); onPureBlackChange(false) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ThemeModeCard(
                            modifier = Modifier.weight(1f),
                            title = "Dark",
                            icon = R.drawable.settings_moon,
                            isSelected = darkMode == DarkMode.ON && !pureBlack,
                            onClick = { onDarkModeChange(DarkMode.ON); onPureBlackChange(false) }
                        )
                        ThemeModeCard(
                            modifier = Modifier.weight(1f),
                            title = "AMOLED",
                            icon = R.drawable.settings_black,
                            isSelected = pureBlack,
                            onClick = { onDarkModeChange(DarkMode.ON); onPureBlackChange(true) }
                        )
                    }
                }
            }

            if (!pureBlack) {
                item {
                    val showPaletteEditor = darkMode != DarkMode.ON
                    
                    if (showPaletteEditor) {
                        SettingsHeading(stringResource(R.string.color_palette))
                    }
                
                Box(Modifier.fillMaxWidth().frosted(RoundedCornerShape(24.dp))) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isDynamic = selectedThemeColor == DefaultThemeColor
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    if (!isDynamic) {
                                        handleColorSelection(DefaultThemeColor)
                                    } else {
                                        handleColorSelection(Color(0xFF1E88E5))
                                    }
                                }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Icon(painterResource(R.drawable.settings_palette), contentDescription = null, tint = pageInk, modifier = Modifier.size(24.dp))
                                Text(
                                    text = stringResource(R.string.palette_dynamic),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = pageInk
                                )
                            }
                            SettingsSwitch(
                                checked = isDynamic,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        handleColorSelection(DefaultThemeColor)
                                    } else {
                                        handleColorSelection(Color(0xFF1E88E5))
                                    }
                                }
                            )
                        }

                        AnimatedVisibility(visible = !isDynamic && showPaletteEditor) {
                            HsvColorPicker(
                                modifier = Modifier.padding(8.dp),
                                initialColor = if (selectedThemeColor == DefaultThemeColor) Color(0xFF1E88E5) else selectedThemeColor,
                                onColorCommit = { handleColorSelection(it) }
                            )
                        }
                    }
                }
                }
            }
        }
    }

}

@Composable
private fun ThemeModeCard(
    title: String,
    @DrawableRes icon: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(24.dp)
    val ink = pageInk.copy(alpha = if (isSelected) 1f else 0.55f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .frosted(shape)
            .then(if (isSelected) Modifier.border(1.5.dp, pageInk, shape) else Modifier)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 22.dp, horizontal = 12.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = ink, modifier = Modifier.size(28.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun HsvColorPicker(
    modifier: Modifier = Modifier,
    initialColor: Color,
    onColorCommit: (Color) -> Unit
) {
    var hsv by remember {
        val h = FloatArray(3)
        android.graphics.Color.colorToHSV(initialColor.toArgb(), h)
        mutableStateOf(h)
    }
    
    LaunchedEffect(initialColor) {
        val currentC = android.graphics.Color.HSVToColor(hsv)
        if (currentC != initialColor.toArgb()) {
            val h = FloatArray(3)
            android.graphics.Color.colorToHSV(initialColor.toArgb(), h)
            hsv = h
        }
    }

    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var saturation by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2]) }

    LaunchedEffect(hsv) {
        hue = hsv[0]
        saturation = hsv[1]
        value = hsv[2]
    }

    fun getLocalColor(): Color = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, value)))

    fun commitColor() {
        hsv = floatArrayOf(hue, saturation, value)
        onColorCommit(getLocalColor())
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(getLocalColor())
        )
        
        CustomColorSlider(
            value = hue,
            onValueChange = { hue = it },
            onValueChangeFinished = { commitColor() },
            valueRange = 0f..360f,
            label = "Hue",
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red
                )
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomColorSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    label: String,
    brush: Brush
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(brush),
            contentAlignment = Alignment.CenterStart
        ) {
            Slider(
                value = value,
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                valueRange = valueRange,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

