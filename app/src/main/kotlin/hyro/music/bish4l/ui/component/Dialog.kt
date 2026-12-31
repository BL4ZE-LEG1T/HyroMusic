

package hyro.music.bish4l.ui.component
import hyro.music.bish4l.ui.theme.OnDarkGlass
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.draw.drawWithContent
import android.view.WindowManager
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.DialogWindowProvider
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import dev.chrisbanes.haze.HazeState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import hyro.music.bish4l.R

import kotlinx.coroutines.delay

@Composable
fun DefaultDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    buttons: (@Composable RowScope.() -> Unit)? = null,
    horizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.padding(24.dp),
            shape = AlertDialogDefaults.shape,
            color = AlertDialogDefaults.containerColor,
            tonalElevation = AlertDialogDefaults.TonalElevation
        ) {
            Column(
                horizontalAlignment = horizontalAlignment,
                modifier = modifier
                    .padding(24.dp)
            ) {
                if (icon != null) {
                    CompositionLocalProvider(LocalContentColor provides AlertDialogDefaults.iconContentColor) {
                        Box(
                            Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            icon()
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                }
                if (title != null) {
                    CompositionLocalProvider(LocalContentColor provides AlertDialogDefaults.titleContentColor) {
                        ProvideTextStyle(MaterialTheme.typography.headlineSmall) {
                            Box(

                                Modifier.align(if (icon == null) Alignment.Start else Alignment.CenterHorizontally)
                            ) {
                                title()
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                }

                content()

                if (buttons != null) {
                    Spacer(Modifier.height(24.dp))

                    FlowRow(
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
                            ProvideTextStyle(
                                value = MaterialTheme.typography.labelLarge
                            ) {
                                buttons()
                            }
                        }
                    }
                }
            }
        }
    }
}



@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionPromptDialog(
    title: String? = null,
    titleBar: @Composable (RowScope.() -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onReset: (() -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {}
) {
    DefaultDialog(
        onDismiss = onDismiss,
        title = if (titleBar != null) {
            { Row { titleBar() } }
        } else if (title != null) {
            {
                Text(
                    text = title,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
        } else null,
        buttons = {
            if (onReset != null) {
                Row(modifier = Modifier.weight(1f)) {
                    TextButton(
                        onClick = { onReset() },
                    ) {
                        Text(stringResource(R.string.reset))
                    }
                }
            }

            if (onCancel != null) {
                TextButton(
                    onClick = { onCancel() }
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            }

            Button(
                onClick = { onConfirm() }
            ) {
                Text(stringResource(android.R.string.ok))
            }
        }
    ) {
        content()
    }
}

@Composable
fun ListDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    content: LazyListScope.() -> Unit,
) {
    FrostedCardDialog(
        onDismiss = onDismiss,
        modifier = modifier,
        cardWidthFraction = 0.80f,
        hazeState = hazeState,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}

val LocalInsideHazeSource = compositionLocalOf { false }

@Composable
fun FrostedBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val effectiveHazeState = hazeState ?: LocalHazeState.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val maxSheetHeight = (configuration.screenHeightDp.dp - statusBarTop - 16.dp).coerceAtLeast(240.dp)
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val topBorderBrush = remember {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.16f),
            0.10f to Color.White.copy(alpha = 0.10f),
            0.28f to Color.Transparent,
        )
    }

    val coroutineScope = rememberCoroutineScope()
    var visible by remember { mutableStateOf(false) }
    var isDismissing by remember { mutableStateOf(false) }
    val dragOffsetY = remember { Animatable(0f) }
    val dismissThresholdPx = with(density) { 100.dp.toPx() }

    LaunchedEffect(Unit) {
        visible = true
    }

    val triggerDismiss: () -> Unit = remember(onDismiss) {
        {
            if (!isDismissing) {
                isDismissing = true
                coroutineScope.launch {
                    visible = false
                    delay(180)
                    onDismiss()
                }
            }
        }
    }

    val nestedScrollConnection = remember(dismissThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0f && dragOffsetY.value > 0f) {
                    val prev = dragOffsetY.value
                    val next = (prev + available.y).coerceAtLeast(0f)
                    val consumedY = next - prev
                    coroutineScope.launch { dragOffsetY.snapTo(next) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    val prev = dragOffsetY.value
                    val next = (prev + available.y).coerceAtLeast(0f)
                    val consumedY = next - prev
                    coroutineScope.launch { dragOffsetY.snapTo(next) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffsetY.value > 0f) {
                    if (dragOffsetY.value > dismissThresholdPx || available.y > 600f) {
                        triggerDismiss()
                    } else {
                        dragOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                    }
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val scrimAlphaMultiplier = 1f - (dragOffsetY.value / (dismissThresholdPx * 3.5f)).coerceIn(0f, 0.6f)
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)),
            exit = fadeOut(animationSpec = tween(160, easing = FastOutLinearInEasing)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FrostedGlass.ScrimColor.copy(alpha = FrostedGlass.ScrimColor.alpha * scrimAlphaMultiplier))
                    .pointerInput(Unit) {
                        detectTapGestures { triggerDismiss() }
                    }
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(260, easing = FastOutSlowInEasing),
            ) + fadeIn(animationSpec = tween(180, easing = FastOutSlowInEasing)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(180, easing = FastOutLinearInEasing),
            ) + fadeOut(animationSpec = tween(140, easing = FastOutLinearInEasing)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxSheetHeight)
                    .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
                    .clip(sheetShape)
                    .border(width = 1.dp, brush = topBorderBrush, shape = sheetShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .nestedScroll(nestedScrollConnection),
            ) {
                // A sheet that is part of the captured page itself cannot blur that page.
                with(FrostedGlass) { Background(effectiveHazeState, liveBlur = !LocalInsideHazeSource.current) }
                OnDarkGlass {
                    CompositionLocalProvider(
                        LocalContentColor provides Color.White,
                        LocalHazeState provides effectiveHazeState,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .imePadding(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .draggable(
                                        orientation = Orientation.Vertical,
                                        state = rememberDraggableState { delta ->
                                            val next = (dragOffsetY.value + delta).coerceAtLeast(0f)
                                            coroutineScope.launch { dragOffsetY.snapTo(next) }
                                        },
                                        onDragStopped = { velocity ->
                                            if (dragOffsetY.value > dismissThresholdPx || velocity > 600f) {
                                                triggerDismiss()
                                            } else {
                                                coroutineScope.launch {
                                                    dragOffsetY.animateTo(
                                                        0f,
                                                        spring(stiffness = Spring.StiffnessMediumLow),
                                                    )
                                                }
                                            }
                                        },
                                    )
                                    .padding(top = 12.dp, bottom = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 36.dp, height = 4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color.White.copy(alpha = 0.35f)),
                                )
                            }

                            content()
                        }
                    }
                }
            }
        }

        BackHandler(enabled = true) {
            triggerDismiss()
        }
    }
}

@Composable
fun FrostedCardDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    cardWidthFraction: Float = 0.80f,
    hazeState: HazeState? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val effectiveHazeState = hazeState ?: LocalHazeState.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.dp
    val cardWidth = (screenWidth * cardWidthFraction).coerceIn(280.dp, 440.dp)
    val maxCardHeight = configuration.screenHeightDp.dp * 0.85f

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FrostedGlass.ScrimColor)
                .pointerInput(Unit) {
                    detectTapGestures { onDismiss() }
                },
            contentAlignment = Alignment.Center
        ) {
            var visible by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                visible = true
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = visible,
                enter = androidx.compose.animation.fadeIn(animationSpec = androidx.compose.animation.core.tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                        androidx.compose.animation.scaleIn(
                            initialScale = 0.88f,
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.5f),
                            animationSpec = androidx.compose.animation.core.tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                        ),
                exit = androidx.compose.animation.fadeOut(animationSpec = androidx.compose.animation.core.tween(150, easing = androidx.compose.animation.core.FastOutLinearInEasing)) +
                       androidx.compose.animation.scaleOut(
                           targetScale = 0.88f,
                           transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.5f),
                           animationSpec = androidx.compose.animation.core.tween(150, easing = androidx.compose.animation.core.FastOutLinearInEasing)
                       )
            ) {
                FrostedCard(effectiveHazeState, modifier.width(cardWidth).heightIn(max = maxCardHeight), content)
            }

            BackHandler(enabled = visible) {
                onDismiss()
            }
        }
    }
}

/** The frosted card itself, without the window and the dark layer behind it. */
@Composable
private fun FrostedCard(
    hazeState: HazeState,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cardShape = RoundedCornerShape(28.dp)
    Box(
        modifier = modifier
            .clip(cardShape)
            .border(width = 1.dp, color = FrostedGlass.BorderColor, shape = cardShape)
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        with(FrostedGlass) { Background(hazeState) }
        OnDarkGlass {
            CompositionLocalProvider(
                LocalContentColor provides Color.White,
                LocalHazeState provides hazeState,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                        .imePadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = content
                )
            }
        }
    }
}

/** How dark the page gets behind a pop-up that opens from an icon. */
private const val POPUP_DIM = 0.25f

/** A pop-up opens anyway if the page behind it is not captured by then. */
private const val PAGE_CAPTURE_MAX_FRAMES = 6

/**
 * A frosted card that grows out of the icon that was tapped and shrinks back into it.
 * [anchor] is the icon's place on the screen, see [clickableWithBounds]; without it the card
 * opens in the middle.
 */
@Composable
fun FrostedPopup(
    anchor: Rect?,
    onDismiss: () -> Unit,
    widthFraction: Float = 0.82f,
    maxWidth: Dp = 380.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val hazeState = LocalHazeState.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val cardWidth = (configuration.screenWidthDp.dp * widthFraction).coerceIn(280.dp, maxWidth)
    val scope = rememberCoroutineScope()
    val shown = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                shown.animateTo(0f, tween(160, easing = FastOutLinearInEasing))
                onDismiss()
            }
        }
    }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // Android's own dark layer also covers the status bar, so it is the only one used here.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window?.setDimAmount(POPUP_DIM)
        }
        // The page is only captured for the glass once a pop-up is open. Drawn before that, the card
        // would keep the plain surface that stands in for the glass.
        val glassPossible = LocalPerformanceProfile.current.allowBackdropGlass
        var pageCaptured by remember { mutableStateOf(!glassPossible || hazeState.contentLayer != null) }
        LaunchedEffect(Unit) {
            var frames = 0
            while (!pageCaptured) {
                withFrameNanos { }
                pageCaptured = hazeState.contentLayer != null || ++frames >= PAGE_CAPTURE_MAX_FRAMES
            }
            if (!closing) shown.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
        }
        var growsFrom by remember { mutableStateOf(Offset.Zero) }

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { close() } },
        ) {
            if (pageCaptured) FrostedCard(
                hazeState = hazeState,
                // The card is scaled as a finished picture. Scaling the card itself moves the glass on
                // every frame; the blur is then rebuilt each time and is missing on some frames.
                modifier = Modifier
                    .graphicsLayer { alpha = (shown.value * 2f).coerceAtMost(1f) }
                    .drawWithContent {
                        scale(scale = 0.2f + 0.8f * shown.value, pivot = growsFrom) {
                            this@drawWithContent.drawContent()
                        }
                    }
                    .layout { measurable, constraints ->
                        val margin = 12.dp.roundToPx()
                        val card = measurable.measure(
                            constraints.copy(minWidth = 0, minHeight = 0, maxHeight = (constraints.maxHeight - 2 * margin).coerceAtLeast(0)),
                        )
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            // The dialog is a window of its own, so its corner is not the screen's corner.
                            val corner = coordinates?.positionOnScreen() ?: Offset.Zero
                            val (offset, origin) = popupPlacement(
                                anchor = anchor?.translate(-corner.x, -corner.y),
                                card = IntSize(card.width, card.height),
                                area = IntSize(constraints.maxWidth, constraints.maxHeight),
                                margin = margin,
                                gap = 8.dp.roundToPx(),
                            )
                            growsFrom = Offset(
                                offset.x + origin.pivotFractionX * card.width,
                                offset.y + origin.pivotFractionY * card.height,
                            )
                            card.placeWithLayer(offset)
                        }
                    }
                    .width(cardWidth),
                content = content,
            )
        }
    }
}

/** Where a card goes that belongs to [anchor] (in the coordinates of [area]), and the point it grows from. */
internal fun popupPlacement(
    anchor: Rect?,
    card: IntSize,
    area: IntSize,
    margin: Int,
    gap: Int,
): Pair<IntOffset, TransformOrigin> {
    if (anchor == null) {
        return IntOffset((area.width - card.width) / 2, (area.height - card.height) / 2) to TransformOrigin.Center
    }
    val x = (anchor.center.x - card.width / 2f).roundToInt()
        .coerceAtMost(area.width - card.width - margin).coerceAtLeast(margin)
    val y = (anchor.bottom.roundToInt() + gap)
        .coerceAtMost(area.height - card.height - margin).coerceAtLeast(margin)
    val origin = TransformOrigin(
        pivotFractionX = (anchor.center.x - x) / card.width,
        pivotFractionY = (anchor.center.y - y) / card.height,
    )
    return IntOffset(x, y) to origin
}

/** Like clickable, and tells where on the screen the tapped element is. */
@Composable
fun Modifier.clickableWithBounds(onClickLabel: String? = null, onClick: (Rect?) -> Unit): Modifier {
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onGloballyPositioned { place[0] = it }.clickable(onClickLabel = onClickLabel) {
        onClick(place[0]?.takeIf { it.isAttached }?.let { Rect(it.positionOnScreen(), it.size.toSize()) })
    }
}

@Composable
fun InfoLabel(
    text: String
) = Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.padding(horizontal = 8.dp)
) {
    Icon(
        painter = painterResource(id = R.drawable.info),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(4.dp)
    )
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
fun TextFieldDialog(
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    initialTextFieldValue: TextFieldValue = TextFieldValue(),
    placeholder: @Composable (() -> Unit)? = null,
    singleLine: Boolean = true,
    autoFocus: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 10,
    isInputValid: (String) -> Boolean = { it.isNotEmpty() },
    keyboardType: KeyboardType = KeyboardType.Text,
    onDone: (String) -> Unit = {},


    textFields: List<Pair<String, TextFieldValue>>? = null,
    onTextFieldsChange: ((Int, TextFieldValue) -> Unit)? = null,
    onDoneMultiple: ((List<String>) -> Unit)? = null,

    onDismiss: () -> Unit,
    autoDismiss: Boolean = true,
    extraContent: (@Composable () -> Unit)? = null,
) {
    val legacyFieldState = remember { mutableStateOf(initialTextFieldValue) }

    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (autoFocus) {
            delay(300)
            focusRequester.requestFocus()
        }
    }

    DefaultDialog(
        onDismiss = onDismiss,
        modifier = modifier,
        icon = icon,
        title = title,
        buttons = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(android.R.string.cancel))
            }

            val isValid = textFields?.all { isInputValid(it.second.text) }
                ?: isInputValid(legacyFieldState.value.text)

            Button(
                enabled = isValid,
                onClick = {
                    if (autoDismiss) onDismiss()
                    if (textFields != null && onDoneMultiple != null) {
                        onDoneMultiple(textFields.map { it.second.text })
                    } else {
                        onDone(legacyFieldState.value.text)
                    }
                }
            ) {
                Text(text = stringResource(android.R.string.ok))
            }
        }
    ) {
        Column(
            modifier = Modifier.weight(weight = 1f, fill = false)
        ) {
            if (textFields != null) {
                textFields.forEachIndexed { index, (label, value) ->
                    OutlinedTextField(
                        value = value,
                        onValueChange = { onTextFieldsChange?.invoke(index, it) },
                        placeholder = { Text(label) },
                        singleLine = singleLine,
                        maxLines = maxLines,
                        colors = OutlinedTextFieldDefaults.colors(),
                        shape = RoundedCornerShape(24.dp),
                        keyboardOptions = KeyboardOptions(
                            imeAction = if (singleLine) ImeAction.Done else ImeAction.None,
                            keyboardType = keyboardType
                        ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (onDoneMultiple != null) {
                                onDoneMultiple(textFields.map { it.second.text })
                                if (autoDismiss) onDismiss()
                            }
                        }
                    ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = if (index < textFields.size - 1) 12.dp else 0.dp)
                            .then(if (index == 0) Modifier.focusRequester(focusRequester) else Modifier)
                    )
                }
            } else {
                OutlinedTextField(
                    value = legacyFieldState.value,
                    onValueChange = { legacyFieldState.value = it },
                    placeholder = placeholder,
                    singleLine = singleLine,
                    maxLines = maxLines,
                    colors = OutlinedTextFieldDefaults.colors(),
                    shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(
                        imeAction = if (singleLine) ImeAction.Done else ImeAction.None,
                        keyboardType = keyboardType
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            onDone(legacyFieldState.value.text)
                            if (autoDismiss) onDismiss()
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            }

            extraContent?.invoke()
        }
    }
}
