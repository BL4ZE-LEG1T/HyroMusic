package hyro.music.bish4l.app.updater

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.component.BarHaze
import hyro.music.bish4l.ui.component.barHaze
import java.util.Locale

private val Card = RoundedCornerShape(14.dp)
private val Link = Color(0xFF7DB2FF)

/** The notes sit under a "What's new" of the pop-up's own, so theirs is left out. */
internal fun withoutOwnTitle(notes: String): String =
    notes.trim().replaceFirst(Regex("""^#+\s*what[’']?s new[^\n]*\n+""", RegexOption.IGNORE_CASE), "")

/**
 * "Software Update": what is new, then Download Now, the progress, and Install Now. Part of the
 * app's own window, because only there the page behind can be blurred like behind the bars.
 */
@Composable
fun UpdateDialog(
    update: UpdateState.UpdateAvailable,
    download: ApkUpdater.State,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onInstall: () -> Unit,
    onOpenWebsite: () -> Unit,
    /** Also taps outside and back. A running download goes on. */
    onLater: () -> Unit,
) {
    val version = update.versionName.removePrefix("v")
    val downloading = (download as? ApkUpdater.State.Downloading)?.takeIf { it.versionCode == update.versionCode }
    val ready = (download as? ApkUpdater.State.Ready)?.versionCode == update.versionCode
    val failed = (download as? ApkUpdater.State.Failed)?.takeIf { it.versionCode == update.versionCode }
    val notesHeight = popupTextHeight()

    PopupCard(onClose = onLater) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 19.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.software_update),
                color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            )
            Text(
                when {
                    downloading != null -> stringResource(R.string.update_downloading, version)
                    ready -> stringResource(R.string.update_ready_to_install, version)
                    failed != null -> stringResource(failed.message)
                    else -> stringResource(R.string.update_available_to_download, version)
                },
                Modifier.padding(top = 4.dp).fillMaxWidth(),
                color = Color.White, fontSize = 13.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
            )
            if (downloading != null) Progress(downloading)
            Rule(Modifier.padding(top = 12.dp))
            Text(
                stringResource(R.string.update_whats_new),
                Modifier.padding(top = 12.dp, bottom = 4.dp).fillMaxWidth(),
                color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            )
            Column(Modifier.heightIn(max = notesHeight).verticalScroll(rememberScrollState())) {
                val notes = withoutOwnTitle(update.changelog).ifBlank { stringResource(R.string.update_no_notes) }
                MarkdownContent(notes, Link)
                if (update.changelogUrl.startsWith("https://")) {
                    val uriHandler = LocalUriHandler.current
                    val more = "[${stringResource(R.string.update_all_notes)}](${update.changelogUrl})"
                    Text(remember(more) { parseInlineMarkdown(more, Link, uriHandler) }, Modifier.padding(top = 8.dp), fontSize = 14.sp)
                }
            }
        }
        when {
            downloading != null -> Action(R.string.cancel, strong = false, onCancel)
            ready -> {
                Action(R.string.update_install_now, strong = true, onInstall)
                Action(R.string.later, strong = false, onLater)
            }
            failed != null -> {
                if (failed.canRetry) Action(R.string.update_try_again, strong = true, onDownload)
                Action(R.string.update_open_website, strong = !failed.canRetry, onOpenWebsite)
                if (!failed.canRetry) Action(R.string.later, strong = false, onLater)
            }
            else -> {
                Action(R.string.update_download_now, strong = true, onDownload)
                Action(R.string.update_remind_later, strong = false, onLater)
            }
        }
    }
}

@Composable
private fun Progress(download: ApkUpdater.State.Downloading) {
    val part = if (download.total > 0) download.done.toFloat() / download.total else 0f
    Box(
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .height(4.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .drawBehind { drawRect(Color.White, size = Size(size.width * part, size.height)) },
    )
    if (download.total > 0) {
        Text(
            stringResource(R.string.update_progress, download.done / 1_000_000, download.total / 1_000_000),
            Modifier.padding(top = 6.dp), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp,
        )
    }
}

@Composable
private fun Action(label: Int, strong: Boolean, onClick: () -> Unit) = PopupAction(stringResource(label), strong, onClick)

/** How high the text may get before it scrolls. */
@Composable
internal fun popupTextHeight() = (LocalConfiguration.current.screenHeightDp.dp - 290.dp).coerceIn(72.dp, 220.dp)

/** The card of the app's own pop-ups. Taps outside and back close it. */
@Composable
internal fun PopupCard(onClose: () -> Unit, width: Dp = 270.dp, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onClose)
    AnimatedVisibility(remember { MutableTransitionState(false).apply { targetState = true } }, enter = fadeIn()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose)
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .width(width)
                    .barHaze(BarHaze.NAV_BAR, Card, dark = true)
                    .clip(Card)
                    .clickable(remember { MutableInteractionSource() }, indication = null) {},
                content = content,
            )
        }
    }
}

/** A hairline, then a button as wide as the card. */
@Composable
internal fun PopupAction(label: String, strong: Boolean, onClick: () -> Unit) {
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    Rule()
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(if (pressed) Color.White.copy(alpha = 0.09f) else Color.Transparent)
            .clickable(touches, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, color = Color.White, fontSize = 17.sp, textAlign = TextAlign.Center,
            fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun Rule(modifier: Modifier = Modifier) =
    Box(modifier.fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = 0.14f)))

private val INLINE_TOKEN_REGEX = Regex(
    "(\\*\\*(.*?)\\*\\*)|" +
    "(`([^`]+)`)|" +
    "(\\[([^\\]]+)\\]\\(([^)]+)\\))|" +
    "((?:https?://|www\\.)[\\w-]+(?:\\.[\\w-]+)+(?:[/?][\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]*)?)"
)

private sealed class MarkdownBlock {
    data class Heading(val text: String) : MarkdownBlock()
    data class BulletItem(val text: String) : MarkdownBlock()
    data class Paragraph(val text: String) : MarkdownBlock()
    object SpacerBlock : MarkdownBlock()
}

private fun parseInlineMarkdown(
    text: String,
    accentColor: Color,
    uriHandler: UriHandler
): AnnotatedString {
    return buildAnnotatedString {
        var currentIndex = 0
        val matches = INLINE_TOKEN_REGEX.findAll(text)
        for (match in matches) {
            if (match.range.first > currentIndex) {
                append(text.substring(currentIndex, match.range.first))
            }

            when {
                match.groups[1] != null -> {
                    // **bold**
                    val boldContent = match.groups[2]!!.value
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Color.White)) {
                        append(boldContent)
                    }
                }
                match.groups[3] != null -> {
                    // `code`
                    val codeContent = match.groups[4]!!.value
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            color = Color.White,
                            background = accentColor.copy(alpha = 0.16f)
                        )
                    ) {
                        append(codeContent)
                    }
                }
                match.groups[5] != null -> {
                    // [text](url)
                    val linkTitle = match.groups[6]!!.value
                    val rawUrl = match.groups[7]!!.value
                    val fullUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                        rawUrl
                    } else {
                        "https://$rawUrl"
                    }
                    val linkAnnotation = LinkAnnotation.Url(
                        url = fullUrl,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = accentColor,
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = TextDecoration.Underline
                            )
                        ),
                        linkInteractionListener = { annotation ->
                            try {
                                val urlToOpen = (annotation as? LinkAnnotation.Url)?.url ?: fullUrl
                                uriHandler.openUri(urlToOpen)
                            } catch (_: Exception) {}
                        }
                    )
                    withLink(linkAnnotation) {
                        append(linkTitle)
                    }
                }
                match.groups[8] != null -> {
                    // bare url
                    val bareUrl = match.groups[8]!!.value
                    val fullUrl = if (bareUrl.startsWith("http://") || bareUrl.startsWith("https://")) {
                        bareUrl
                    } else {
                        "https://$bareUrl"
                    }
                    val linkAnnotation = LinkAnnotation.Url(
                        url = fullUrl,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = accentColor,
                                textDecoration = TextDecoration.Underline
                            )
                        ),
                        linkInteractionListener = { annotation ->
                            try {
                                val urlToOpen = (annotation as? LinkAnnotation.Url)?.url ?: fullUrl
                                uriHandler.openUri(urlToOpen)
                            } catch (_: Exception) {}
                        }
                    )
                    withLink(linkAnnotation) {
                        append(bareUrl)
                    }
                }
            }
            currentIndex = match.range.last + 1
        }

        if (currentIndex < text.length) {
            append(text.substring(currentIndex))
        }
    }
}

private fun isHeading(line: String): Boolean {
    val trimmed = line.trim()
    if (trimmed.isEmpty()) return false
    if (trimmed.startsWith("#")) return true

    val clean = trimmed.removeSuffix(":").trim().removeSurrounding("**").trim()
    if (clean.isEmpty()) return false

    val knownHeaders = setOf(
        "new", "new features", "features", "improvements", "improvement",
        "fixes", "fix", "bug fixes", "bug fix", "changes", "changelog",
        "performance", "performance & bug fixes", "performance and bug fixes",
        "what's new", "whats new", "notes", "release notes", "other", "others",
        "highlights", "general"
    )
    if (clean.lowercase(Locale.ROOT) in knownHeaders) return true

    if (trimmed.endsWith(":") && trimmed.length <= 40 && !trimmed.contains(".") &&
        !trimmed.startsWith("-") && !trimmed.startsWith("*") && !trimmed.startsWith("•")
    ) {
        return true
    }

    return false
}

private fun extractHeadingText(line: String): String {
    return line.trim()
        .trimStart('#')
        .trim()
        .removeSurrounding("**")
        .trim()
        .removeSuffix(":")
        .trim()
}

private fun isBullet(line: String): Boolean {
    val trimmed = line.trim()
    return trimmed.startsWith("- ") ||
        trimmed.startsWith("* ") ||
        trimmed.startsWith("+ ") ||
        trimmed.startsWith("• ") ||
        trimmed.startsWith("•")
}

private fun extractBulletText(line: String): String {
    val trimmed = line.trim()
    return when {
        trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("+ ") || trimmed.startsWith("• ") ->
            trimmed.drop(2).trim()
        trimmed.startsWith("•") -> trimmed.drop(1).trim()
        else -> trimmed
    }
}

@Composable
private fun MarkdownContent(
    markdown: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val uriHandler = LocalUriHandler.current

    val lines = remember(markdown) {
        markdown.replace("\r\n", "\n").replace("\r", "\n").split("\n")
    }

    val blocks = remember(lines) {
        val list = mutableListOf<MarkdownBlock>()
        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            when {
                trimmed.isEmpty() -> {
                    if (list.isNotEmpty() && list.last() !is MarkdownBlock.SpacerBlock && list.last() !is MarkdownBlock.Heading) {
                        list.add(MarkdownBlock.SpacerBlock)
                    }
                }
                isHeading(trimmed) -> {
                    val headingText = extractHeadingText(trimmed)
                    if (headingText.isNotEmpty()) {
                        list.add(MarkdownBlock.Heading(headingText))
                    }
                }
                isBullet(trimmed) -> {
                    val bulletText = extractBulletText(trimmed)
                    if (bulletText.isNotEmpty()) {
                        list.add(MarkdownBlock.BulletItem(bulletText))
                    }
                }
                else -> {
                    list.add(MarkdownBlock.Paragraph(trimmed))
                }
            }
        }
        list
    }

    Column(modifier = modifier.fillMaxWidth()) {
        blocks.forEachIndexed { index, block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    if (index > 0 && blocks[index - 1] !is MarkdownBlock.SpacerBlock) {
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    val headingAnnotated = remember(block.text, accentColor) {
                        parseInlineMarkdown(block.text, accentColor, uriHandler)
                    }
                    Text(
                        text = headingAnnotated,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                is MarkdownBlock.BulletItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            modifier = Modifier.padding(start = 6.dp, end = 8.dp)
                        )
                        val itemAnnotated = remember(block.text, accentColor) {
                            parseInlineMarkdown(block.text, accentColor, uriHandler)
                        }
                        Text(
                            text = itemAnnotated,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                color = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is MarkdownBlock.Paragraph -> {
                    val paragraphAnnotated = remember(block.text, accentColor) {
                        parseInlineMarkdown(block.text, accentColor, uriHandler)
                    }
                    Text(
                        text = paragraphAnnotated,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                    )
                }
                is MarkdownBlock.SpacerBlock -> {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}
