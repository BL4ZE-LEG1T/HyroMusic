package hyro.music.desktop.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hyro.music.desktop.data.Languages
import hyro.music.desktop.data.TranslateMode
import hyro.music.desktop.data.TranslationServices
import hyro.music.desktop.data.safeAddress
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.Space
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.components.Glyph
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.components.Segmented
import hyro.music.desktop.ui.components.TextBtn
import hyro.music.desktop.ui.components.TextInput
import hyro.music.desktop.ui.components.tap
import java.awt.Desktop
import java.net.URI

private enum class Choosing { SERVICE, LANGUAGE }

/** Who translates, with which key and into which language. Nothing is saved until Save. */
@Composable
internal fun ColumnScope.TranslationSetup(app: AppState, close: () -> Unit) {
    val c = HyroTheme.colors
    val lyrics = app.lyrics
    val settings = app.store.settings
    var choosing by remember { mutableStateOf<Choosing?>(null) }
    var service by remember { mutableStateOf(lyrics.service) }
    var language by remember { mutableStateOf(settings.translateTo) }
    var mode by remember { mutableStateOf(settings.translateMode) }
    var key by remember(service) { mutableStateOf(TextFieldValue()) }
    var model by remember(service) { mutableStateOf(TextFieldValue(settings.translateModels[service.name] ?: service.models.firstOrNull().orEmpty())) }
    var address by remember { mutableStateOf(TextFieldValue(settings.translateAt)) }
    var problem by remember(service) { mutableStateOf<String?>(null) }

    when (choosing) {
        Choosing.SERVICE -> Choice("Service", TranslationServices.map { it.name to it.name }, service.name, { choosing = null }) { name ->
            service = lyrics.serviceNamed(name)
            choosing = null
        }
        Choosing.LANGUAGE -> Choice("Language", Languages, language, { choosing = null }) { code ->
            language = code
            choosing = null
        }
        null -> {
            val custom = service.name == "Custom"
            val saved = lyrics.hasKey(service.name)
            val start = remember { FocusRequester() }
            LaunchedEffect(service) { if (!saved && !custom) start.requestFocus() }
            Text("Translate lyrics", style = HyroTheme.type.title)
            Text(
                "Lyrics are sent to ${if (custom) "your server" else service.name} with your own key. The key stays on this PC, encrypted for your Windows account.",
                style = HyroTheme.type.body, color = c.textSecondary,
            )
            Field("Service") { Opener(service.name, "Service") { choosing = Choosing.SERVICE } }
            if (custom) Field("Address") { Entry("https://…/v1/chat/completions", address, { address = it }) }
            Field(if (custom) "Key, if it needs one" else "Key") {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.s), Alignment.CenterVertically) {
                    Entry(if (saved) "Saved. Type to replace it" else "Paste your key", key, { key = it }, Modifier.weight(1f).focusRequester(start), PasswordVisualTransformation())
                    when {
                        saved && key.text.isEmpty() -> TextBtn("Remove", { lyrics.saveKey(service.name, null) }, label = "Remove translation key")
                        !saved && service.keyPage.isNotEmpty() -> TextBtn("Get a key", {
                            runCatching { Desktop.getDesktop().browse(URI(service.keyPage)) }.onFailure { app.say("Open ${service.keyPage} in your browser") }
                        })
                    }
                }
            }
            if (service.name != "DeepL") Field("Model") { Entry("Model name", model, { model = it }) }
            Field("Translate into") { Opener(Languages.firstOrNull { it.first == language }?.second ?: language, "Language") { choosing = Choosing.LANGUAGE } }
            if (service.name != "DeepL") Field("Show") { Segmented(TranslateMode.entries, mode, TranslateMode::label, { mode = it }) }
            problem?.let { Text(it, style = HyroTheme.type.body, color = c.textPrimary) }
            Row(Modifier.align(Alignment.End), Arrangement.spacedBy(8.dp)) {
                TextBtn("Cancel", close)
                TextBtn("Save", label = "Save translation", onClick = {
                    problem = when {
                        custom && !safeAddress(address.text) -> "The address has to start with https://"
                        !custom && !saved && key.text.isBlank() -> "Paste your key first."
                        key.text.isNotBlank() && !lyrics.saveKey(service.name, key.text) -> "Windows couldn't store the key safely, so it wasn't saved."
                        else -> null
                    }
                    if (problem == null) {
                        app.store.updateSettings {
                            it.copy(
                                translateWith = service.name, translateTo = language, translateMode = if (service.name == "DeepL") TranslateMode.MEANING else mode,
                                translateAt = address.text.trim(), translateModels = it.translateModels + (service.name to model.text.trim()),
                            )
                        }
                        close()
                        app.say("Translation is ready")
                    }
                }, primary = true)
            }
        }
    }
}

@Composable
private fun Field(title: String, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(title, style = HyroTheme.type.footnote, color = HyroTheme.colors.textSecondary)
    content()
}

@Composable
private fun Entry(
    hint: String, value: TextFieldValue, onChange: (TextFieldValue) -> Unit, modifier: Modifier = Modifier.fillMaxWidth(),
    look: VisualTransformation = VisualTransformation.None,
) {
    val c = HyroTheme.colors
    TextInput(
        value, { if (it.text.length <= 600) onChange(it) }, hint,
        modifier.background(c.surface, Corner.control).border(1.dp, c.borderStrong, Corner.control).padding(horizontal = 12.dp, vertical = 8.dp), look = look,
    )
}

/** Looks like a field and opens a list. */
@Composable
private fun Opener(value: String, what: String, onClick: () -> Unit) {
    val c = HyroTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Row(
        Modifier.fillMaxWidth().clip(Corner.control).background(if (hovered) c.raised else c.surface).border(1.dp, c.borderStrong, Corner.control)
            .tap(source, Corner.control, "$what: $value", onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(value, Modifier.weight(1f), style = HyroTheme.type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Glyph(HyroIcons.ChevronDown, c.textSecondary, 14.dp)
    }
}

@Composable
private fun Choice(title: String, options: List<Pair<String, String>>, selected: String, back: () -> Unit, onSelect: (String) -> Unit) {
    val c = HyroTheme.colors
    Text(title, style = HyroTheme.type.title)
    val list = rememberLazyListState((options.indexOfFirst { it.first == selected } - 3).coerceAtLeast(0))
    LazyColumn(Modifier.fillMaxWidth().height(340.dp), list) {
        items(options, key = { it.first }) { (code, label) ->
            val source = remember { MutableInteractionSource() }
            val hovered by source.collectIsHoveredAsState()
            val on = code == selected
            Row(
                Modifier.fillMaxWidth().clip(Corner.small).background(if (hovered) c.hover else Color.Transparent).semantics { this.selected = on }
                    .tap(source, Corner.small, label) { onSelect(code) }.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, Modifier.weight(1f), style = if (on) HyroTheme.type.headline else HyroTheme.type.body, maxLines = 1)
                if (on) Glyph(HyroIcons.Check, c.textPrimary, 16.dp)
            }
        }
    }
    TextBtn("Back", back, label = "Back to translation")
}
