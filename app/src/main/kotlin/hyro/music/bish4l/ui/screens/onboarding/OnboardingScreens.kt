package hyro.music.bish4l.ui.screens.onboarding

import hyro.music.bish4l.ui.theme.bricolageGrotesque
import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.valentinilk.shimmer.shimmer
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.component.LocalBottomSheetPageState
import hyro.music.bish4l.ui.component.LocalMenuState
import hyro.music.bish4l.ui.component.ShinyButton
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile
import hyro.music.bish4l.ui.utils.resize
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.roundToInt

val ArtistPickerPalette = listOf(
    Color(0xFFD9402A), Color(0xFFCF1F35), Color(0xFFE8940F),
    Color(0xFFB52A84), Color(0xFFF2772E), Color(0xFF1F9468),
    Color(0xFFB06522), Color(0xFF128A96), Color(0xFF9C2F63),
)

private val GenreCardAlignments: Map<String, Alignment> = mapOf(
    "Hindi" to BiasAlignment(0f, -0.4f),
    "Punjabi" to BiasAlignment(0f, -0.4f),
    "Malayalam" to BiasAlignment(0f, -0.4f),
    "Bengali" to BiasAlignment(0f, -0.4f),
    "English Pop" to BiasAlignment(0f, -0.2f),
)

private val Body = Color.White.copy(alpha = 0.84f)
private val Field = Color.White.copy(alpha = 0.14f)
private val Ease = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/** Side by side when the screen is wide and too low to stack things. */
private data class Room(val width: Dp, val height: Dp) {
    val sideBySide get() = width > height && height < 600.dp

    /** How far down the words of a step start, in px, once they were placed. */
    val wordsTop = mutableStateMapOf<Step, Int>()
}

private enum class Step {
    WELCOME, SIGN_IN, GENRES, ARTISTS, NOTIFICATIONS, DONE;

    val isPicker get() = this == GENRES || this == ARTISTS
}

@Composable
fun WelcomeScreen(navController: NavController) = OnboardingFlow(navController, Step.WELCOME)

@Composable
fun LanguageGenrePickerScreen(navController: NavController) = OnboardingFlow(navController, Step.GENRES)

@Composable
fun ArtistPickerScreen(navController: NavController) = OnboardingFlow(navController, Step.ARTISTS)

/**
 * Welcome, sign in, genres and artists (guests only), notifications (Android 13 and up) and done.
 * People who sign in skip the pickers: their YouTube Music history already shapes Home.
 */
@Composable
private fun OnboardingFlow(navController: NavController, first: Step, viewModel: OnboardingViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val signedIn by viewModel.signedIn.collectAsState()
    var step by rememberSaveable { mutableStateOf(first) }
    // Decided once, so the step doesn't vanish from under someone who just allowed them.
    val asksNotifications = rememberSaveable {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    }
    val path = remember(signedIn, asksNotifications) {
        buildList {
            add(Step.WELCOME)
            if (!signedIn) {
                add(Step.SIGN_IN)
                add(Step.GENRES)
                add(Step.ARTISTS)
            }
            if (asksNotifications) add(Step.NOTIFICATIONS)
            add(Step.DONE)
        }
    }

    fun next() {
        OnboardingProgress.started = true
        step = path.getOrElse(path.indexOf(step) + 1) { Step.DONE }
    }

    fun back() {
        step = path.getOrElse(path.indexOf(step) - 1) { Step.WELCOME }
    }

    // Also after Android restarted the app halfway through.
    LaunchedEffect(step) { if (step != Step.WELCOME) OnboardingProgress.started = true }

    // Back from a successful sign-in: this step, and the pickers, no longer apply.
    LaunchedEffect(path) { if (step !in path) step = path[1] }

    val menu = LocalMenuState.current
    val sheet = LocalBottomSheetPageState.current
    BackHandler(enabled = step != Step.WELCOME && !menu.isVisible && !sheet.isVisible) { back() }
    LightBarIcons()

    val profile = LocalPerformanceProfile.current
    val position = animateFloatAsState(step.ordinal.toFloat(), if (profile.reduceMotion) snap() else tween(1100, easing = Ease), label = "position")

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val room = remember(maxWidth, maxHeight) { Room(maxWidth, maxHeight) }
        ChromeBackground({ position.value })
        Shade(room, step)
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val side = if (targetState > initialState) 1 else -1
                if (profile.reduceMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                else (slideInHorizontally(tween(420, easing = Ease)) { it / 10 * side } + fadeIn(tween(260, 90))) togetherWith
                    (slideOutHorizontally(tween(420, easing = Ease)) { -it / 10 * side } + fadeOut(tween(160)))
            },
            label = "step",
        ) { shown ->
            // Taps on a screen that is already leaving would skip a step.
            val go: () -> Unit = { if (shown == step) next() }
            when (shown) {
                Step.WELCOME -> Welcome(room, go)
                Step.SIGN_IN -> SignIn(room, onSignIn = {
                    if (shown == step) navController.navigate("onboarding_login") { launchSingleTop = true }
                }, onGuest = go, onBack = ::back)
                Step.GENRES -> Genres(room, viewModel, onNext = go, onBack = ::back)
                Step.ARTISTS -> Artists(room, viewModel, onNext = go, onBack = ::back)
                Step.NOTIFICATIONS -> Notifications(room, onNext = go, onBack = ::back)
                Step.DONE -> Done(room, viewModel, signedIn) {
                    viewModel.completeOnboarding { navController.navigate("home") { popUpTo(0) { inclusive = true } } }
                }
            }
        }
    }
}

/** These screens are black in either theme, so the clock and battery have to be white. */
@Composable
private fun LightBarIcons() {
    val window = (LocalContext.current as? Activity)?.window ?: return
    val lightTheme by rememberUpdatedState(MaterialTheme.colorScheme.surface.luminance() > 0.5f)
    DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = false
        onDispose {
            bars.isAppearanceLightStatusBars = lightTheme
            bars.isAppearanceLightNavigationBars = lightTheme
        }
    }
}

private fun artistColor(name: String) = ArtistPickerPalette[Math.floorMod(name.hashCode(), ArtistPickerPalette.size)]

// ---- Shared pieces ----

@Composable
private fun Title(text: String) = Text(
    text, Modifier.semantics { heading() },
    color = Color.White, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em,
    style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading),
)

/** The app's name as the website writes it. It fills the width like a logo, so it doesn't follow the text size. */
@Composable
private fun Wordmark(text: String) = BoxWithConstraints(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
    val size = with(LocalDensity.current) { (maxWidth * 0.215f).toSp() }
    Text(
        text, Modifier.semantics { heading() },
        color = Color.White, fontSize = size, lineHeight = 1.em, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.045).em,
        fontFamily = bricolageGrotesque, maxLines = 1, softWrap = false,
    )
}

@Composable
private fun Subtitle(text: String) = Text(text, Modifier.padding(top = 8.dp), color = Body, fontSize = 17.sp, lineHeight = 24.sp)

@Composable
private fun QuietButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.padding(top = 4.dp).widthIn(max = 480.dp).fillMaxWidth().heightIn(min = 48.dp).clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 12.dp),
        Alignment.Center,
    ) { Text(text, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center) }
}

private val ButtonWidth = Modifier.widthIn(max = 480.dp).fillMaxWidth()

@Composable
private fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) {
        Icon(painterResource(R.drawable.arrow_back), stringResource(R.string.onboarding_back), Modifier.size(22.dp), tint = Color.White)
    }
}

/** Scales the picture down on small screens and with large text, instead of squashing or cutting it. */
private fun Modifier.shrinkToFit() = layout { measurable, constraints ->
    val content = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val scale = if (constraints.hasBoundedHeight && content.height > constraints.maxHeight) constraints.maxHeight / content.height.toFloat() else 1f
    layout(content.width, (content.height * scale).toInt()) {
        content.placeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

/** Darkens the chrome where there is text: all of it behind the lists, only the lower part or the right half elsewhere. */
@Composable
private fun Shade(room: Room, step: Step) {
    val picker by animateFloatAsState(if (step.isPicker) 1f else 0f, tween(500), label = "shade")
    val words by animateFloatAsState((room.wordsTop[step] ?: 0).toFloat(), tween(500), label = "words")
    Canvas(Modifier.fillMaxSize()) {
        fun black(alpha: Float) = Color.Black.copy(alpha = alpha)
        if (picker < 1f) {
            val quiet = 1f - picker
            // The clock, the battery and the back arrow.
            drawRect(Brush.verticalGradient(0f to black(0.66f), 0.5f to black(0.42f), 1f to Color.Transparent, endY = 132.dp.toPx()), alpha = quiet)
            if (room.sideBySide) drawRect(
                Brush.horizontalGradient(0.3f to Color.Transparent, 0.52f to black(0.86f), 1f to black(0.94f)), alpha = quiet,
            ) else if (words > 0f) {
                val top = words / size.height
                drawRect(
                    Brush.verticalGradient(
                        (top - 0.22f).coerceAtLeast(0f) to Color.Transparent, (top - 0.02f).coerceAtLeast(0.01f) to black(0.84f),
                        (top + 0.2f).coerceAtMost(1f) to Color.Black,
                    ),
                    alpha = quiet,
                )
            }
        }
        if (picker > 0f) drawRect(Brush.verticalGradient(0f to black(0.66f), 0.6f to black(0.64f), 0.92f to black(0.9f)), alpha = picker)
    }
}

/** A picture on top and the words and buttons at the bottom, or next to each other on a low screen. */
@Composable
private fun TalkScreen(
    room: Room,
    step: Step,
    title: String,
    body: String,
    onBack: (() -> Unit)? = null,
    picture: @Composable () -> Unit = {},
    buttons: @Composable ColumnScope.() -> Unit,
) {
    @Composable
    fun Words(modifier: Modifier) = Column(modifier.onPlaced { room.wordsTop[step] = it.positionInRoot().y.roundToInt() }.verticalScroll(rememberScrollState())) {
        if (step == Step.WELCOME) Wordmark(title) else Title(title)
        Subtitle(body)
        Spacer(Modifier.height(28.dp))
        buttons()
    }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        if (room.sideBySide) Row(
            Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).padding(start = 32.dp).shrinkToFit()) { picture() }
            Words(Modifier.weight(1f))
        } else Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            // Gives way first when the words need the room.
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 64.dp, bottom = 24.dp), BiasAlignment(-1f, -0.6f)) {
                Box(Modifier.widthIn(max = 480.dp).shrinkToFit()) { picture() }
            }
            Words(Modifier)
        }
        if (onBack != null) BackButton(onBack, Modifier.padding(4.dp))
    }
}

/** Rows fade out above the button instead of being cut off. */
private fun Modifier.fadeOutBelow() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val top = size.height - 40.dp.toPx()
    drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), top, size.height), blendMode = BlendMode.DstIn)
}

/** A title, a list to pick from and the button that counts down. */
@Composable
private fun PickScreen(
    room: Room,
    title: String,
    body: String,
    missing: Int,
    done: String,
    onNext: () -> Unit,
    onBack: () -> Unit,
    controls: @Composable ColumnScope.() -> Unit = {},
    list: @Composable (Modifier) -> Unit,
) {
    // The keyboard takes half of a small screen. The search results need the rest.
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val button = @Composable {
        ShinyButton(
            if (missing > 0) stringResource(R.string.onboarding_pick_more, missing) else done,
            onNext, ChromeRim, ButtonWidth, enabled = missing <= 0,
        )
    }
    if (room.sideBySide) Row(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Column(Modifier.weight(0.42f).fillMaxHeight()) {
            BackButton(onBack, Modifier.padding(start = 4.dp, top = 4.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
                if (!typing) {
                    Title(title)
                    Subtitle(body)
                }
                controls()
            }
            if (!typing) Box(Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp)) { button() }
        }
        list(Modifier.weight(0.58f).fillMaxHeight().fadeOutBelow())
    } else Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        BackButton(onBack, Modifier.padding(start = 4.dp, top = 4.dp))
        Column(Modifier.padding(horizontal = 24.dp)) {
            if (!typing) {
                Title(title)
                Subtitle(body)
            }
            controls()
        }
        list(Modifier.weight(1f).fillMaxWidth().fadeOutBelow())
        if (!typing) Box(Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp)) { button() }
    }
}

// ---- Steps ----

@Composable
private fun Welcome(room: Room, onStart: () -> Unit) {
    TalkScreen(
        room, Step.WELCOME, stringResource(R.string.app_name), stringResource(R.string.onboarding_welcome_body),
    ) { ShinyButton(stringResource(R.string.onboarding_start), onStart, ChromeRim, ButtonWidth) }
}

@Composable
private fun SignIn(room: Room, onSignIn: () -> Unit, onGuest: () -> Unit, onBack: () -> Unit) {
    TalkScreen(
        room, Step.SIGN_IN, stringResource(R.string.onboarding_signin_title), stringResource(R.string.onboarding_signin_body), onBack,
    ) {
        ShinyButton(stringResource(R.string.onboarding_signin), onSignIn, ChromeRim, ButtonWidth)
        QuietButton(stringResource(R.string.onboarding_guest), onGuest)
    }
}

@Composable
private fun Genres(room: Room, viewModel: OnboardingViewModel, onNext: () -> Unit, onBack: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val selected by viewModel.selectedGenres.collectAsState()
    val images by viewModel.genreImages.collectAsState()
    PickScreen(
        room, stringResource(R.string.onboarding_genres_title), stringResource(R.string.onboarding_genres_body),
        missing = 2 - selected.size, done = stringResource(R.string.onboarding_next),
        onNext = { viewModel.saveGenres(onNext) }, onBack = onBack,
    ) { modifier ->
        LazyVerticalGrid(
            GridCells.Adaptive(124.dp), modifier,
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(genreItems, key = { it.first }) { (name, detail) ->
                GenreCard(name, detail, name in selected, images[name]) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.toggleGenre(name)
                }
            }
        }
    }
}

@Composable
private fun GenreCard(name: String, detail: String, selected: Boolean, imageUrl: String?, onClick: () -> Unit) {
    val context = LocalContext.current
    val mark by animateFloatAsState(if (selected) 1f else 0f, tween(200, easing = Ease), label = "mark")
    // Black and white like the chrome, until it is picked.
    val color = (GenreColors[name] ?: ArtistPickerPalette[0]).toned(mark)
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 100.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(color.behindText(), color.behindText().copy(alpha = 0.45f))))
            .border(2.5.dp, Color.White.copy(alpha = mark), shape)
            .toggleable(selected, role = Role.Checkbox, onValueChange = { onClick() }),
    ) {
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = remember(imageUrl) {
                    ImageRequest.Builder(context).data(imageUrl.resize(400, 240)).size(400, 240).crossfade(200)
                        .memoryCachePolicy(CachePolicy.ENABLED).diskCachePolicy(CachePolicy.ENABLED).build()
                },
                contentDescription = null,
                modifier = Modifier.matchParentSize().then(if (name == "English Pop") Modifier.scale(1.2f) else Modifier),
                contentScale = ContentScale.Crop,
                alignment = GenreCardAlignments[name] ?: Alignment.Center,
                colorFilter = tone(mark),
            )
            // The genre's color over its photo: faint on top, deep under the words.
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(color.copy(alpha = 0.18f), color.behindText().copy(alpha = 0.92f)))))
        }
        if (selected) Box(Modifier.matchParentSize().border(2.5.dp, Color.White.copy(alpha = mark), shape))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, top = 36.dp, bottom = 12.dp)) {
            Text(name, color = Color.White, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Body, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Tick(Modifier.align(Alignment.TopEnd).padding(10.dp).graphicsLayer {
            alpha = mark
            scaleX = 0.6f + 0.4f * mark
            scaleY = scaleX
        })
    }
}

@Composable
private fun Artists(room: Room, viewModel: OnboardingViewModel, onNext: () -> Unit, onBack: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val focus = LocalFocusManager.current
    val grid = rememberLazyGridState()
    val selected by viewModel.selectedArtists.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val chip by viewModel.selectedChip.collectAsState()
    val chips by viewModel.chips.collectAsState()
    val searching by viewModel.isSearching.collectAsState()
    val entries by viewModel.visibleEntries.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(grid, query, entries.size) {
        if (query.isNotBlank()) return@LaunchedEffect
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.distinctUntilChanged().collect { last ->
            if (entries.isNotEmpty() && last >= entries.size - 9) viewModel.loadMoreArtists()
        }
    }

    PickScreen(
        room, stringResource(R.string.onboarding_artists_title), stringResource(R.string.onboarding_artists_body),
        missing = 3 - selected.size, done = stringResource(R.string.onboarding_continue),
        onNext = { viewModel.saveArtists(onNext) }, onBack = onBack,
        controls = {
            SearchField(query, searching, viewModel::onSearchQueryChanged)
            LazyRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(chips, key = { it }) { name -> Chip(name, name == chip) { viewModel.selectChip(name) } }
            }
        },
    ) { modifier ->
        if (query.trim().length >= 2 && !searching && entries.isEmpty()) Box(modifier.padding(24.dp), Alignment.Center) {
            Text(stringResource(R.string.onboarding_no_artists), color = Body, fontSize = 15.sp, textAlign = TextAlign.Center)
        } else LazyVerticalGrid(
            GridCells.Adaptive(92.dp), modifier, grid,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(entries, key = { it.key }, contentType = { "artist" }) { entry ->
                val resolved = entry.artist ?: entry.seedName?.let(ArtistPickerCache::cachedSeed)
                val name = resolved?.title ?: entry.name
                if (resolved == null && entry.seedName != null) {
                    LaunchedEffect(entry.seedName) { viewModel.resolveSeedIfNeeded(entry.seedName) }
                }
                val local = remember(name) { getLocalArtistDrawableId(context, name) }
                ArtistItem(
                    name = name,
                    photoUrl = entry.photoUrl ?: resolved?.thumbnail?.takeIf(String::isNotBlank),
                    local = local,
                    selected = selected.containsArtistName(name),
                    loading = local == 0 && (entry.isResolving || (resolved == null && entry.seedName != null)),
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    focus.clearFocus()
                    viewModel.toggleArtist(name)
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, searching: Boolean, onChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    BasicTextField(
        query, onChange,
        Modifier.padding(top = 20.dp).fillMaxWidth(),
        textStyle = LocalTextStyle.current.copy(color = Color.White, fontSize = 16.sp),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        cursorBrush = SolidColor(Color.White),
        decorationBox = { field ->
            Row(
                Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(Field).padding(horizontal = 14.dp),
                Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
            ) {
                if (searching) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                else Icon(painterResource(R.drawable.search), null, Modifier.size(20.dp), tint = Body)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(stringResource(R.string.onboarding_search), color = Body, fontSize = 16.sp)
                    field()
                }
            }
        },
    )
}

@Composable
private fun Chip(name: String, selected: Boolean, onClick: () -> Unit) {
    val fill by animateColorAsState(if (selected) Color.White else Field, tween(180), label = "chip")
    Box(
        Modifier.heightIn(min = 40.dp).clip(CircleShape).background(fill)
            .selectable(selected, role = Role.Tab, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        Alignment.Center,
    ) { Text(name, color = if (selected) Color.Black else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
}

@Composable
private fun ArtistItem(name: String, photoUrl: String?, local: Int, selected: Boolean, loading: Boolean, onClick: () -> Unit) {
    val mark by animateFloatAsState(if (selected) 1f else 0f, tween(200, easing = Ease), label = "mark")
    Column(
        Modifier.toggleable(
            selected, remember { MutableInteractionSource() }, indication = null, role = Role.Checkbox, onValueChange = { onClick() },
        ),
        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(92.dp), Alignment.Center) {
            Box(Modifier.matchParentSize().border(2.5.dp, Color.White.copy(alpha = mark), CircleShape))
            ArtistPhoto(name, photoUrl, local, loading, mark, Modifier.size(92.dp).graphicsLayer {
                scaleX = 1f - 0.12f * mark
                scaleY = scaleX
            })
            Tick(Modifier.align(Alignment.BottomEnd).graphicsLayer {
                alpha = mark
                scaleX = 0.6f + 0.4f * mark
                scaleY = scaleX
            })
        }
        Text(
            name, color = Color.White, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ArtistPhoto(name: String, photoUrl: String?, local: Int, loading: Boolean, mark: Float, modifier: Modifier) {
    val context = LocalContext.current
    val color = artistColor(name).toned(mark)
    val data: Any? = if (local != 0) local else photoUrl?.takeIf(String::isNotBlank)?.resize(264, 264)
    Box(
        modifier.clip(CircleShape).background(Brush.linearGradient(listOf(color.behindText(), color.behindText().copy(alpha = 0.5f))))
            .then(if (loading && data == null) Modifier.shimmer().background(Field) else Modifier),
        Alignment.Center,
    ) {
        if (!loading || data != null) Text(
            name.split(Regex("\\s+")).mapNotNull { it.firstOrNull()?.toString() }.take(2).joinToString("").uppercase(),
            color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
        )
        if (data != null) AsyncImage(
            model = remember(data) {
                ImageRequest.Builder(context).data(data).size(264, 264).crossfade(150)
                    .memoryCachePolicy(CachePolicy.ENABLED).diskCachePolicy(CachePolicy.ENABLED).build()
            },
            contentDescription = null,
            imageLoader = ArtistImageLoader.get(context),
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop,
            colorFilter = tone(mark),
        )
    }
}

@Composable
private fun Notifications(room: Room, onNext: () -> Unit, onBack: () -> Unit) {
    // Goes on whatever the answer is. Android answers "no" by itself after two refusals.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onNext() }
    TalkScreen(
        room, Step.NOTIFICATIONS, stringResource(R.string.onboarding_notifications_title), stringResource(R.string.onboarding_notifications_body), onBack,
        picture = {
            Row(Modifier.fillMaxWidth().frosted().padding(14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).background(Color(0xFFF3F1EE), RoundedCornerShape(10.dp)), Alignment.Center) {
                    Icon(painterResource(R.drawable.notification), null, Modifier.size(24.dp), tint = Color(0xFF111111))
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.onboarding_downloading), color = Color.White, fontSize = 15.sp, lineHeight = 20.sp)
                    Text(stringResource(R.string.onboarding_download_progress), color = Body, fontSize = 13.sp, lineHeight = 18.sp)
                    Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f))) {
                        Box(Modifier.fillMaxWidth(8 / 13f).fillMaxHeight().background(Color.White))
                    }
                }
            }
        },
    ) {
        ShinyButton(stringResource(R.string.onboarding_notifications_on), {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else onNext()
        }, ChromeRim, ButtonWidth)
        QuietButton(stringResource(R.string.onboarding_not_now), onNext)
    }
}

@Composable
private fun Done(room: Room, viewModel: OnboardingViewModel, signedIn: Boolean, onListen: () -> Unit) {
    val artists by viewModel.selectedArtists.collectAsState()
    val named = artists.take(3)
    TalkScreen(
        room, Step.DONE, stringResource(R.string.onboarding_done_title),
        when {
            signedIn -> stringResource(R.string.onboarding_done_account)
            named.size == 3 -> stringResource(R.string.onboarding_done_artists, named[0], named[1], named[2])
            else -> stringResource(R.string.onboarding_done_plain)
        },
    ) { ShinyButton(stringResource(R.string.onboarding_listen), onListen, ChromeRim, ButtonWidth) }
}
