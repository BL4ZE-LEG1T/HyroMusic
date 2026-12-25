package hyro.music.desktop.ui.lyrics

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.use
import hyro.music.desktop.data.ArtLoader
import hyro.music.desktop.data.Track
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.HyroTypography
import hyro.music.desktop.theme.Space
import hyro.music.desktop.theme.coverPalette
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.components.Segmented
import hyro.music.desktop.ui.components.TextBtn
import hyro.music.desktop.ui.components.tap
import hyro.music.desktop.ui.shell.HyroLogo
import hyro.music.desktop.ui.shell.soften
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import java.awt.FileDialog
import java.awt.Frame
import java.awt.KeyboardFocusManager
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO

enum class CardStyle(val label: String) { BLUR("Blur"), GRADIENT("Gradient"), SOLID("Solid") }

/** How a lyrics picture looks. [background] only counts for [CardStyle.SOLID]. */
data class CardLook(val style: CardStyle = CardStyle.BLUR, val background: Color = Color(0xFF121212), val text: Color = Color.White)

/** Everything a card draws, loaded beforehand so that it is complete in its first frame. */
class CardPictures(val cover: ImageBitmap?) {
    val soft: ImageBitmap? = cover?.let { soften(it).toComposeImageBitmap() }
    val colors: List<Color> = cover?.let(::coverPalette).orEmpty()
}

/** Space between two lines of lyrics, as a part of the text size. */
private const val LineGap = 0.4f

/** The side of a card in its own measure. Previews and files show the same card at different scales. */
private val CardSide = 340.dp

/** Song, lines and app name on a square, like the picture the phone shares. */
@Composable
fun LyricsCard(track: Track, text: String, look: CardLook, pictures: CardPictures) {
    val quiet = look.text.copy(alpha = 0.7f)
    Box(Modifier.requiredSize(CardSide)) {
        when (look.style) {
            CardStyle.SOLID -> Box(Modifier.fillMaxSize().background(look.background))
            CardStyle.GRADIENT -> {
                val first = pictures.colors.firstOrNull() ?: Color(0xFF3A3A3C)
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(lerp(first, Color.Black, 0.18f), lerp(pictures.colors.getOrNull(1) ?: first, Color.Black, 0.68f)))))
            }
            CardStyle.BLUR -> {
                Box(Modifier.fillMaxSize().background(Color(0xFF1C1C1E)))
                pictures.soft?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                // Keeps the text readable on bright covers, whichever color it has.
                Box(Modifier.fillMaxSize().background((if (look.text.luminance() > 0.5f) Color.Black else Color.White).copy(alpha = 0.42f)))
            }
        }
        Column(Modifier.fillMaxSize().padding(26.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                pictures.cover?.let { Image(it, null, Modifier.size(54.dp).clip(Corner.small), contentScale = ContentScale.Crop) }
                Column(Modifier.weight(1f)) {
                    Text(track.title, color = look.text, style = HyroTypography.headline.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.subtitle, color = quiet, style = HyroTypography.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 14.dp), Alignment.CenterStart) {
                val measurer = rememberTextMeasurer()
                val room = constraints
                val density = LocalDensity.current
                val style = remember(text, room) {
                    // The largest size at which every line can be read in full.
                    (28 downTo 10).map { HyroTypography.lyric.copy(fontSize = it.sp, lineHeight = (it * 1.28f).sp) }.firstOrNull {
                        val lines = text.lines()
                        lines.sumOf { line -> measurer.measure(AnnotatedString(line), it.suiting(line), constraints = Constraints(maxWidth = room.maxWidth)).size.height } +
                            (lines.size - 1) * LineGap * it.fontSize.value * density.density <= room.maxHeight
                    } ?: HyroTypography.lyric.copy(fontSize = 10.sp, lineHeight = 13.sp)
                }
                // A little space between lines tells them from lines that only wrap.
                Column(verticalArrangement = Arrangement.spacedBy((style.fontSize.value * LineGap).dp)) { text.lines().forEach { Text(it, color = look.text, style = style.suiting(it)) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                HyroLogo?.let { Image(it, null, Modifier.size(20.dp).clip(Corner.tiny)) }
                Text("Hyro Music", color = quiet, style = HyroTypography.headline.copy(fontSize = 13.sp))
            }
        }
    }
}

/** The card as a PNG file of [px] by [px] pixels. The phone makes them just as large. */
suspend fun cardPicture(track: Track, text: String, look: CardLook, pictures: CardPictures, px: Int = 2160): ByteArray {
    val image = ImageComposeScene(px, px, Density(px / CardSide.value)) { LyricsCard(track, text, look, pictures) }.use { it.render() }
    // Packing takes longer than drawing, so the window doesn't wait for it.
    return withContext(Dispatchers.Default) { image.encodeToData(EncodedImageFormat.PNG)!!.bytes }
}

/** A file name Windows accepts. */
internal fun pictureName(track: Track): String =
    track.title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "").trim().trimEnd('.').take(80).ifEmpty { "Lyrics" } + " - lyrics.png"

private class PictureOnClipboard(private val picture: BufferedImage) : Transferable {
    override fun getTransferDataFlavors() = arrayOf(DataFlavor.imageFlavor)
    override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.imageFlavor
    override fun getTransferData(flavor: DataFlavor): Any = if (isDataFlavorSupported(flavor)) picture else throw UnsupportedFlavorException(flavor)
}

/** Windows' clipboard can't hold pictures with transparency. */
internal fun opaque(png: ByteArray): BufferedImage {
    val from = ImageIO.read(ByteArrayInputStream(png))
    return BufferedImage(from.width, from.height, BufferedImage.TYPE_INT_RGB).apply {
        createGraphics().run {
            drawImage(from, 0, 0, null)
            dispose()
        }
    }
}

internal fun AppState.copyText(text: String, done: String) {
    runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null) }
        .onSuccess { say(done) }.onFailure { say("Couldn't copy. Another app is using the clipboard.") }
}

/** Preview on one side, choices on the other. */
@Composable
internal fun ShareLyrics(app: AppState, track: Track, text: String, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    var look by remember { mutableStateOf(CardLook()) }
    var pictures by remember { mutableStateOf<CardPictures?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(track.thumb) {
        val cover = track.thumb?.let { ArtLoader.load(ArtLoader.sized(it, 800)) }
        pictures = withContext(Dispatchers.Default) { CardPictures(cover) }
    }
    val ready = pictures

    /** Draws the picture, then hands it to [use]. */
    fun make(use: suspend (ByteArray) -> Unit) {
        if (ready == null || busy) return
        busy = true
        scope.launch {
            try {
                use(cardPicture(track, text, look, ready))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                app.say("Couldn't make the picture")
            } finally {
                busy = false
            }
        }
    }

    Text("Share lyrics", style = HyroTheme.type.title)
    BoxWithConstraints {
        val wide = maxWidth > 600.dp
        val side = if (wide) 320.dp else minOf(maxWidth, 260.dp)
        val choices: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                Segmented(CardStyle.entries, look.style, CardStyle::label, { look = look.copy(style = it) }, segment = 92.dp)
                if (look.style == CardStyle.SOLID) Swatches("Background", ready?.colors.orEmpty() + listOf(Color(0xFF121212), Color(0xFF3A3A3C), Color(0xFFF5F5F5)), look.background) {
                    look = look.copy(background = it, text = if (it.luminance() > 0.4f) Color.Black else Color.White)
                }
                Swatches("Text", listOf(Color.White, Color.Black) + ready?.colors.orEmpty(), look.text) { look = look.copy(text = it) }
            }
        }
        val actions: @Composable () -> Unit = {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                TextBtn("Copy image", {
                    make { png ->
                        val picture = withContext(Dispatchers.Default) { opaque(png) }
                        runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(PictureOnClipboard(picture), null) }
                            .onSuccess { app.say("Image copied. Paste it anywhere.") }.onFailure { app.say("Couldn't copy. Another app is using the clipboard.") }
                    }
                }, primary = true, enabled = ready != null && !busy)
                TextBtn("Save image", {
                    make { png ->
                        val file = askWhere(pictureName(track)) ?: return@make
                        withContext(Dispatchers.IO) { runCatching { file.writeBytes(png) } }
                            .onSuccess { app.say("Saved as ${file.name}") }.onFailure { app.say("Couldn't save there. Choose another folder.") }
                    }
                }, enabled = ready != null && !busy)
                TextBtn("Close", close)
            }
        }
        val preview: @Composable () -> Unit = { Preview(side) { if (ready != null) LyricsCard(track, text, look, ready) } }
        if (wide) Row(horizontalArrangement = Arrangement.spacedBy(Space.l)) {
            preview()
            Column(Modifier.weight(1f), Arrangement.spacedBy(Space.l)) {
                choices()
                actions()
            }
        } else Column(verticalArrangement = Arrangement.spacedBy(Space.m), horizontalAlignment = Alignment.CenterHorizontally) {
            preview()
            choices()
            actions()
        }
    }
}

/** Shows a card smaller without laying it out again, so it wraps exactly as in the file. */
@Composable
private fun Preview(side: Dp, card: @Composable () -> Unit) {
    val c = HyroTheme.colors
    Box(Modifier.size(side).clip(Corner.card).background(c.surface).border(1.dp, c.border, Corner.card), Alignment.Center) {
        Box(Modifier.scaled(side / CardSide)) { card() }
    }
}

/** Draws at another scale while the layout keeps its own size. */
private fun Modifier.scaled(by: Float) = graphicsLayer {
    scaleX = by
    scaleY = by
}

@Composable
private fun Swatches(title: String, colors: List<Color>, selected: Color, onSelect: (Color) -> Unit) {
    val c = HyroTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        Text(title, style = HyroTheme.type.footnote, color = c.textSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            colors.distinct().take(7).forEachIndexed { i, color ->
                val on = color == selected
                Box(
                    Modifier.size(32.dp).semantics { this.selected = on }
                        .tap(remember { MutableInteractionSource() }, Corner.round, "$title color ${i + 1}", Role.RadioButton) { onSelect(color) },
                    Alignment.Center,
                ) {
                    if (on) Box(Modifier.fillMaxSize().border(2.dp, c.textPrimary, Corner.round))
                    Box(Modifier.size(24.dp).clip(Corner.round).background(color).border(1.dp, c.borderStrong, Corner.round))
                }
            }
        }
    }
}

/** Windows' own save window. */
private fun askWhere(name: String): File? {
    val owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow as? Frame
    val dialog = FileDialog(owner, "Save image", FileDialog.SAVE).apply {
        file = name
        isVisible = true
    }
    val chosen = dialog.file ?: return null
    return File(dialog.directory, if (chosen.endsWith(".png", ignoreCase = true)) chosen else "$chosen.png")
}
