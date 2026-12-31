package hyro.music.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.ui.components.TextBtn
import hyro.music.desktop.ui.components.ThinSlider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Surface
import java.awt.FileDialog
import java.awt.Frame
import java.awt.KeyboardFocusManager
import java.io.File
import kotlin.math.min
import kotlin.math.pow
import org.jetbrains.skia.Rect as SkiaRect

/** The square part of a picture that becomes the cover. It never leaves the picture. */
internal class CropFrame(private val width: Int, private val height: Int) {
    private val short = min(width, height).toFloat()

    /** Not so far that the cover would be made of a few large dots. */
    val maxZoom = (short / 200).coerceIn(1f, 5f)
    var zoom by mutableFloatStateOf(1f)
        private set
    private var x by mutableFloatStateOf(width / 2f)
    private var y by mutableFloatStateOf(height / 2f)

    val part: Rect get() = (short / zoom / 2).let { Rect(x - it, y - it, x + it, y + it) }

    /** Moves the picture under the frame, in parts of the frame's side. */
    fun drag(byX: Float, byY: Float) = put(x - byX * short / zoom, y - byY * short / zoom)

    /** Keeps what is at [atX], [atY] of the frame where it is. */
    fun zoomTo(value: Float, atX: Float = 0.5f, atY: Float = 0.5f) {
        val before = short / zoom
        zoom = value.coerceIn(1f, maxZoom)
        val after = short / zoom
        put(x + (atX - 0.5f) * (before - after), y + (atY - 0.5f) * (before - after))
    }

    private fun put(toX: Float, toY: Float) {
        val half = short / zoom / 2
        x = toX.coerceIn(half, (width - half).coerceAtLeast(half))
        y = toY.coerceIn(half, (height - half).coerceAtLeast(half))
    }
}

internal object Pictures {
    private const val MaxBytes = 60L * 1024 * 1024
    private const val MaxDots = 150_000_000L
    private val smooth = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)

    /** The picture the right way up, at most 2400 on its longer side. Null when it can't be read. */
    fun open(file: File): ImageBitmap? = runCatching {
        if (file.length() !in 1..MaxBytes) return null
        Image.makeFromEncoded(file.readBytes()).use { image ->
            if (image.width.toLong() * image.height > MaxDots) return null
            val scale = min(1f, 2400f / maxOf(image.width, image.height))
            draw(image, SkiaRect.makeWH(image.width.toFloat(), image.height.toFloat()), (image.width * scale).toInt().coerceAtLeast(1), (image.height * scale).toInt().coerceAtLeast(1))
                .use { it.toComposeImageBitmap() }
        }
    }.getOrNull()

    /** The [part] of the picture as a square JPEG. */
    fun cut(picture: ImageBitmap, part: Rect): ByteArray {
        val side = part.width.toInt().coerceIn(400, 1000)
        return Image.makeFromBitmap(picture.asSkiaBitmap()).use { image ->
            draw(image, SkiaRect.makeLTRB(part.left, part.top, part.right, part.bottom), side, side).use { it.encodeToData(EncodedImageFormat.JPEG, 90)!!.bytes }
        }
    }

    /** On black, which is what see-through parts become on the phone. */
    private fun draw(image: Image, from: SkiaRect, width: Int, height: Int): Image = Surface.makeRasterN32Premul(width, height).use { surface ->
        surface.canvas.clear(0xFF000000.toInt())
        surface.canvas.drawImageRect(image, from, SkiaRect.makeWH(width.toFloat(), height.toFloat()), smooth, null, true)
        surface.makeImageSnapshot()
    }

    /** Windows' own window for opening a file. */
    fun ask(): File? {
        val owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow as? Frame
        val dialog = FileDialog(owner, "Choose a picture", FileDialog.LOAD).apply {
            // Windows takes this as the kinds of files to show.
            file = "*.jpg;*.jpeg;*.png;*.webp;*.bmp;*.gif"
            isVisible = true
        }
        return dialog.file?.let { File(dialog.directory, it) }
    }
}

/** Asks for a picture and lets the person crop it for the playlist. */
fun AppState.pickCover(playlistId: String) {
    scope.launch {
        val file = Pictures.ask() ?: return@launch
        val picture = withContext(Dispatchers.IO) { Pictures.open(file) }
        if (picture == null) say("Couldn't open that picture. Try a JPG or PNG.") else dialog = Dialog.CropCover(playlistId, picture)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun ColumnScope.CropPicture(app: AppState, dialog: Dialog.CropCover, close: () -> Unit) {
    val c = HyroTheme.colors
    val picture = dialog.picture
    val frame = remember(picture) { CropFrame(picture.width, picture.height) }
    var saving by remember { mutableStateOf(false) }
    Text("Playlist picture", style = HyroTheme.type.title)
    Text(
        if (app.sync.active) "Drag to move it, scroll to zoom. It is also saved to your YouTube Music account." else "Drag to move it, scroll to zoom.",
        style = HyroTheme.type.body, color = c.textSecondary,
    )
    Canvas(
        Modifier.align(Alignment.CenterHorizontally).size(300.dp).clip(Corner.card).border(1.dp, c.borderStrong, Corner.card)
            .semantics { contentDescription = "The part of the picture that is used" }
            .pointerInput(frame) {
                detectDragGestures { change, by ->
                    change.consume()
                    frame.drag(by.x / size.width, by.y / size.height)
                }
            }
            .onPointerEvent(PointerEventType.Scroll) { event ->
                val change = event.changes.first()
                frame.zoomTo(frame.zoom * 1.12f.pow(-change.scrollDelta.y), change.position.x / size.width, change.position.y / size.height)
                change.consume()
            },
    ) {
        val part = frame.part
        val scale = size.width / part.width
        withTransform({
            scale(scale, scale, androidx.compose.ui.geometry.Offset.Zero)
            translate(-part.left, -part.top)
        }) {
            drawImage(picture, IntOffset.Zero, IntSize(picture.width, picture.height), filterQuality = FilterQuality.Medium)
        }
    }
    if (frame.maxZoom > 1f) ThinSlider(
        value = { (frame.zoom - 1) / (frame.maxZoom - 1) }, label = "Zoom", onDrag = { frame.zoomTo(1 + it * (frame.maxZoom - 1)) }, onRelease = {},
        onStep = { frame.zoomTo(frame.zoom + it * 0.1f) }, modifier = Modifier.fillMaxWidth(),
    )
    Row(Modifier.align(Alignment.End), Arrangement.spacedBy(8.dp)) {
        TextBtn("Cancel", close)
        TextBtn("Save", {
            saving = true
            app.scope.launch {
                val cover = withContext(Dispatchers.Default) { runCatching { Pictures.cut(picture, frame.part) } }
                    .mapCatching { app.store.setCover(dialog.playlistId, it) }
                close()
                app.say(if (cover.isSuccess) "Picture saved" else "Couldn't save the picture")
            }
        }, primary = true, enabled = !saving)
    }
}
