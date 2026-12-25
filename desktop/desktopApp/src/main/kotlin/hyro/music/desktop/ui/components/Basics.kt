@file:OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)

package hyro.music.desktop.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import hyro.music.desktop.data.ArtLoader
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.IconSize
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.MenuEntry
import hyro.music.desktop.ui.OpenMenu

// --- Interaction -----------------------------------------------------------------------------

/** Click, hover and a focus ring that shows only for keyboard users. Replaces the touch ripple. */
fun Modifier.tap(
    source: MutableInteractionSource,
    shape: Shape,
    label: String? = null,
    role: Role = Role.Button,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier = composed {
    val focused by source.collectIsFocusedAsState()
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    this
        .then(if (focused && keyboard) Modifier.border(2.dp, HyroTheme.colors.textPrimary, shape) else Modifier)
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
        .clickable(source, indication = null, enabled = enabled, role = role, onClick = onClick)
}

/** Shrinks slightly while pressed and springs back (Motion's `whileTap`). */
fun Modifier.pressScale(source: MutableInteractionSource, to: Float = 0.975f): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) to else 1f, HyroTheme.motion.press())
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Opens Hyro's own menu on right-click, at the pointer. */
fun Modifier.contextMenu(entries: () -> List<MenuEntry?>): Modifier = composed {
    val app = LocalApp.current
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    onGloballyPositioned { coordinates = it }.onPointerEvent(PointerEventType.Press) { event ->
        if (event.buttons.isSecondaryPressed) {
            val change = event.changes.first()
            coordinates?.takeIf { it.isAttached }
                ?.let { app.menu = OpenMenu(it.localToRoot(change.position), entries()) }
            change.consume()
        }
    }
}

// --- Buttons ---------------------------------------------------------------------------------

@Composable
fun Glyph(icon: ImageVector, tint: Color, size: Dp = IconSize.normal, modifier: Modifier = Modifier) =
    Icon(icon, contentDescription = null, tint = tint, modifier = modifier.size(size))

@Composable
fun Tooltip(text: String?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (text == null) return Box(modifier) { content() }
    val c = HyroTheme.colors
    TooltipArea(
        tooltip = {
            val shape = Corner.small
            Text(
                text, style = HyroTheme.type.footnote, color = c.textPrimary,
                modifier = Modifier.background(c.menu, shape).border(1.dp, c.borderStrong, shape)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
            )
        },
        modifier = modifier,
        delayMillis = 600,
        tooltipPlacement = TooltipPlacement.ComponentRect(Alignment.TopCenter, Alignment.TopCenter, DpOffset(0.dp, (-4).dp)),
        content = content,
    )
}

@Composable
fun IconBtn(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    size: Dp = 34.dp,
    iconSize: Dp = IconSize.normal,
    shortcut: String? = null,
    tooltip: Boolean = true,
    tint: Color? = null,
) {
    val c = HyroTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val shape = CircleShape
    val ink = when {
        !enabled -> c.textSecondary.copy(alpha = 0.4f)
        active || hovered -> c.textPrimary
        else -> tint ?: c.textSecondary
    }
    Tooltip(if (tooltip) label + shortcut?.let { " ($it)" }.orEmpty() else null, modifier) {
        Box(
            Modifier.size(size).pressScale(source, 0.9f).clip(shape)
                .background(if (active) c.fill else if (hovered && enabled) c.hover else Color.Transparent)
                .semantics { selected = active }
                .tap(source, shape, label, enabled = enabled, onClick = onClick),
            Alignment.Center,
        ) { Glyph(icon, ink, iconSize) }
    }
}

/** The solid round play button on cards and album pages. */
@Composable
fun PlayButton(
    size: Dp,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = HyroIcons.Play,
    loading: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val grow by animateFloatAsState(if (hovered) 1.06f else 1f, HyroTheme.motion.fast())
    Box(
        modifier.size(size).pressScale(source, 0.9f).graphicsLayer { scaleX = grow; scaleY = grow }
            .background(HyroTheme.colors.textPrimary, CircleShape)
            .tap(source, CircleShape, label, enabled = !loading, onClick = onClick),
        Alignment.Center,
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(size * 0.4f), color = HyroTheme.colors.base, strokeWidth = 2.dp)
        else Glyph(icon, HyroTheme.colors.base, size * 0.44f)
    }
}

/** A round button on its own, such as Back. */
@Composable
fun CircleBtn(
    icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shortcut: String? = null,
) {
    val c = HyroTheme.colors
    Box(modifier.background(if (enabled) c.fill else c.hover, CircleShape)) {
        IconBtn(icon, label, onClick, enabled = enabled, shortcut = shortcut, tint = c.textPrimary)
    }
}

@Composable
fun TextBtn(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    /** Says more than [text] to screen readers. */
    label: String? = null,
) {
    val c = HyroTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val shape = Corner.control
    val solid = primary || danger
    val fill = when {
        danger -> c.danger
        primary -> c.textPrimary
        hovered -> c.raised
        else -> c.surface
    }
    val ink = if (danger) Color.White else if (primary) c.base else c.textPrimary
    Row(
        modifier.height(36.dp).pressScale(source, 0.96f)
            .graphicsLayer { alpha = if (!enabled) 0.45f else if (hovered && solid) 0.9f else 1f }
            .clip(shape).background(fill).border(1.dp, if (solid) Color.Transparent else c.border, shape)
            .tap(source, shape, label, enabled = enabled, onClick = onClick).padding(horizontal = 14.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        if (icon != null) Glyph(icon, ink, 16.dp)
        Text(text, style = HyroTheme.type.headline, color = ink, maxLines = 1, softWrap = false)
    }
}

/** A quiet text button for the end of a heading. */
@Composable
fun LinkBtn(text: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = HyroTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val shape = Corner.small
    Text(
        text, style = HyroTheme.type.headline, color = if (hovered) c.textPrimary else c.textSecondary, maxLines = 1,
        modifier = modifier.clip(shape).background(if (hovered) c.hover else Color.Transparent)
            .tap(source, shape, label, onClick = onClick).padding(horizontal = 9.dp, vertical = 5.dp),
    )
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = HyroTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val shape = Corner.control
    Box(
        modifier.pressScale(source, 0.94f).clip(shape)
            .background(if (selected) c.textPrimary else if (hovered) c.raised else c.surface)
            .border(1.dp, if (selected) Color.Transparent else c.border, shape)
            .semantics { this.selected = selected }
            .tap(source, shape, role = Role.Tab, onClick = onClick).padding(horizontal = 13.dp, vertical = 7.dp),
    ) {
        Text(text, style = HyroTheme.type.headline, color = if (selected) c.base else c.textPrimary, maxLines = 1, softWrap = false)
    }
}

// --- Artwork ---------------------------------------------------------------------------------

/** A cover at about [px] pixels, fading in once loaded, with an icon when there is none. */
@Composable
fun Art(
    url: String?,
    px: Int,
    modifier: Modifier = Modifier,
    shape: Shape = Corner.small,
    fallback: ImageVector = HyroIcons.Note,
    onLoaded: ((ImageBitmap) -> Unit)? = null,
) {
    val c = HyroTheme.colors
    val source = url?.takeIf { it.isNotBlank() }?.let { ArtLoader.sized(it, px) }
    var image by remember(source) { mutableStateOf(source?.let { ArtLoader.cached(it) ?: ArtLoader.anySize(url) }) }
    val fade = remember(source) { Animatable(if (image != null) 1f else 0f) }
    val motion = HyroTheme.motion
    LaunchedEffect(source) {
        image?.let { onLoaded?.invoke(it) }
        if (source != null && ArtLoader.cached(source) !== image || image == null) {
            source?.let { ArtLoader.load(it) }?.let { image = it; onLoaded?.invoke(it) }
        }
        fade.animateTo(1f, motion.fast())
    }
    Box(modifier.clip(shape).background(c.raised), Alignment.Center) {
        val loaded = image
        if (loaded != null) {
            Image(
                loaded, null, Modifier.fillMaxSize().graphicsLayer { alpha = fade.value },
                contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium,
            )
        } else {
            Icon(fallback, null, Modifier.fillMaxSize(0.36f), tint = c.textSecondary.copy(alpha = 0.6f))
        }
    }
}

/** Three moving bars next to the song that is playing. Only redraws, never recomposes. */
@Composable
fun Equalizer(playing: Boolean, modifier: Modifier = Modifier) {
    val color = HyroTheme.colors.textPrimary
    val sized = modifier.size(13.dp)
    if (!playing || HyroTheme.motion.reduced) {
        Canvas(sized) { bars(color, 0.4f, 0.9f, 0.6f) }
        return
    }
    val transition = rememberInfiniteTransition()
    val heights = List(3) { i ->
        val length = 900 + i * 170
        transition.animateFloat(
            0.3f, 0.3f,
            infiniteRepeatable(
                keyframes {
                    durationMillis = length
                    1f at length / 4
                    0.45f at length / 2
                    0.8f at length * 3 / 4
                },
                RepeatMode.Restart,
            ),
        )
    }
    Canvas(sized) { bars(color, heights[0].value, heights[1].value, heights[2].value) }
}

private fun DrawScope.bars(color: Color, vararg heights: Float) {
    val gap = 2.dp.toPx()
    val width = (size.width - gap * 2) / 3
    heights.forEachIndexed { i, h ->
        val top = size.height * (1 - h)
        drawRoundRect(color, Offset(i * (width + gap), top), Size(width, size.height - top), CornerRadius(1.dp.toPx()))
    }
}

// --- Text input ------------------------------------------------------------------------------

/** A plain text field that tells the app someone is typing, so Space and arrows stay in the field. */
@Composable
fun TextInput(
    value: TextFieldValue,
    onChange: (TextFieldValue) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    style: TextStyle = HyroTheme.type.body,
    look: VisualTransformation = VisualTransformation.None,
    onFocus: (Boolean) -> Unit = {},
) {
    val app = LocalApp.current
    val c = HyroTheme.colors
    var focused by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (focused) app.typing = false } }
    BasicTextField(
        value, onChange,
        modifier.semantics { contentDescription = placeholder }.onFocusChanged {
            if (it.isFocused != focused) {
                focused = it.isFocused
                app.typing = focused
                onFocus(focused)
            }
        },
        singleLine = true,
        visualTransformation = look,
        textStyle = style.copy(color = c.textPrimary),
        cursorBrush = SolidColor(c.textPrimary),
        decorationBox = { field ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.text.isEmpty()) {
                    Text(placeholder, style = style, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                field()
            }
        },
    )
}

// --- Loading, empty and error states ---------------------------------------------------------

@Composable
fun Skeleton(modifier: Modifier, shape: Shape = Corner.small) {
    val c = HyroTheme.colors
    if (HyroTheme.motion.reduced) return Box(modifier.background(c.raised, shape))
    val pulse = rememberInfiniteTransition().animateFloat(
        0.45f, 1f, infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Reverse),
    )
    Box(modifier.clip(shape).drawBehind { drawRect(c.raised, alpha = pulse.value) })
}

@Composable
fun Message(
    icon: ImageVector,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    val c = HyroTheme.colors
    Column(
        modifier.padding(horizontal = 24.dp, vertical = 48.dp).widthIn(max = 380.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
    ) {
        Glyph(icon, c.textSecondary, 30.dp, Modifier.padding(bottom = 4.dp))
        Text(title, style = HyroTheme.type.title, textAlign = TextAlign.Center)
        Text(text, style = HyroTheme.type.body, color = c.textSecondary, textAlign = TextAlign.Center)
        if (action != null) {
            TextBtn(action, onAction, Modifier.padding(top = 8.dp).defaultMinSize(minWidth = 96.dp), primary = true)
        }
    }
}
