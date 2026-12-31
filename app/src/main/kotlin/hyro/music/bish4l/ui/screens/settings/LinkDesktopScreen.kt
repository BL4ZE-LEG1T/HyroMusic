package hyro.music.bish4l.ui.screens.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.component.SettingsBarTitle
import hyro.music.bish4l.ui.component.SettingsTitle
import com.music.innertube.utils.parseCookieString
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.bish4l.constants.InnerTubeCookieKey
import hyro.music.bish4l.ui.component.IconButton
import hyro.music.bish4l.ui.utils.backToMain
import hyro.music.bish4l.utils.DesktopLink
import hyro.music.link.LinkCrypto
import hyro.music.link.LinkInvite
import hyro.music.link.RelayException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Where the person is in logging a computer in. */
private sealed interface LinkStep {
    data object Scan : LinkStep
    data object TypeCode : LinkStep
    class Confirm(val invite: LinkInvite, val typed: Boolean) : LinkStep
    data object Sending : LinkStep
    class Sent(val label: String) : LinkStep
    class Problem(val message: Int) : LinkStep
}

/**
 * "Scan QR to log in on desktop": scan the code on the computer (or type its six digits), confirm,
 * and the sign-in is sealed for that computer and handed over.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkDesktopScreen(navController: NavController, scrollBehavior: TopAppBarScrollBehavior) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf<LinkStep>(LinkStep.Scan) }
    var hint by remember { mutableStateOf<Int?>(null) }
    val relay = remember { DesktopLink.relay(context) }

    fun problem(e: Throwable): LinkStep.Problem = LinkStep.Problem(
        when ((e as? RelayException)?.kind) {
            RelayException.Kind.OFFLINE -> R.string.link_offline
            RelayException.Kind.REFUSED -> R.string.link_expired
            RelayException.Kind.NOT_SET_UP -> R.string.link_not_set_up
            else -> R.string.link_failed
        },
    )

    fun send(invite: LinkInvite) {
        val relay = relay ?: return run { step = LinkStep.Problem(R.string.link_not_set_up) }
        step = LinkStep.Sending
        scope.launch {
            // The computer joins this phone's linked devices; the login works even if that doesn't.
            val group = if (DesktopLink.credentials(context) != null) DesktopLink.prepareGroup(context, relay, invite.session) else null
            val credentials = DesktopLink.credentials(context, group)
            if (credentials == null) {
                step = LinkStep.Problem(R.string.link_not_signed_in)
                return@launch
            }
            step = try {
                val sealed = withContext(Dispatchers.Default) { LinkCrypto.seal(credentials.toBytes(), invite.key, invite.session) }
                relay.send(invite.session, sealed)
                LinkStep.Sent(invite.label)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                problem(e)
            }
        }
    }

    fun refuse(invite: LinkInvite) {
        // Lets the computer know right away; if that fails, its code simply runs out.
        scope.launch { runCatching { relay?.refuse(invite.session) } }
        navController.navigateUp()
    }

    val scrollState = rememberScrollState()
    val cookie by rememberPreference(InnerTubeCookieKey, "")
    val isLoggedIn = remember(cookie) { "SAPISID" in parseCookieString(cookie) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { SettingsBarTitle(stringResource(R.string.link_desktop_title)) { scrollState.value > 120 } },
                navigationIcon = {
                    IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
                        Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(scrollState).padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SettingsTitle(stringResource(R.string.link_desktop_title))
            if (relay == null) {
                Text(stringResource(R.string.link_not_set_up), style = MaterialTheme.typography.bodyLarge)
                return@Column
            }
            if (!isLoggedIn) {
                Text(stringResource(R.string.link_not_signed_in), style = MaterialTheme.typography.bodyLarge)
                Button(onClick = { navController.navigate("login") }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_login)) }
                return@Column
            }
            when (val current = step) {
                LinkStep.Scan -> ScanStep(
                    hint = hint,
                    onCode = { text ->
                        val invite = LinkInvite.parse(text)
                        if (invite == null) hint = R.string.link_not_hyro_code
                        else {
                            hint = null
                            step = LinkStep.Confirm(invite, typed = false)
                        }
                    },
                    onTypeCode = { step = LinkStep.TypeCode },
                )
                LinkStep.TypeCode -> CodeStep(
                    onLookUp = { code ->
                        try {
                            val invite = relay.lookUp(code)
                            if (invite == null) R.string.link_code_unknown
                            else {
                                step = LinkStep.Confirm(invite, typed = true)
                                null
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            problem(e).message
                        }
                    },
                    onScan = { step = LinkStep.Scan },
                )
                is LinkStep.Confirm -> ConfirmStep(current, onConfirm = { send(current.invite) }, onCancel = { refuse(current.invite) })
                LinkStep.Sending -> Row(Modifier.fillMaxWidth().padding(top = 40.dp), Arrangement.Center) { CircularProgressIndicator() }
                is LinkStep.Sent -> {
                    Text(stringResource(R.string.link_sent_title), style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.link_sent_body, current.label), style = MaterialTheme.typography.bodyLarge)
                    PhonePlaylistsOffer(Modifier.padding(top = 8.dp))
                    OutlinedButton(onClick = navController::navigateUp, Modifier.fillMaxWidth()) { Text(stringResource(R.string.link_done)) }
                }
                is LinkStep.Problem -> {
                    Text(stringResource(current.message), style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = { step = LinkStep.Scan }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.link_try_again)) }
                }
            }
        }
    }
}

@Composable
private fun ScanStep(hint: Int?, onCode: (String) -> Unit, onTypeCode: () -> Unit) {
    val context = LocalContext.current
    var allowed by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var noCamera by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    Text(stringResource(R.string.link_scan_hint), style = MaterialTheme.typography.bodyLarge)
    when {
        noCamera -> Text(stringResource(R.string.link_no_camera), style = MaterialTheme.typography.bodyMedium)
        allowed -> CameraScanner(onCode, onNoCamera = { noCamera = true }, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp)))
        else -> {
            Text(stringResource(R.string.link_camera_needed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = { ask.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.link_allow_camera)) }
        }
    }
    if (hint != null) Text(stringResource(hint), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    OutlinedButton(onClick = onTypeCode, Modifier.fillMaxWidth()) { Text(stringResource(R.string.link_enter_code)) }
}

/** The back camera's picture, read for QR codes on a background thread, the newest frame only. */
@Composable
private fun CameraScanner(onCode: (String) -> Unit, onNoCamera: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val latest by rememberUpdatedState(onCode)
    val view = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    DisposableEffect(owner) {
        val worker = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        val found = AtomicBoolean(false)
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            val cameras = runCatching { future.get() }.getOrNull() ?: return@addListener onNoCamera()
            provider = cameras
            val selector = when {
                runCatching { cameras.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false) -> CameraSelector.DEFAULT_BACK_CAMERA
                runCatching { cameras.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false) -> CameraSelector.DEFAULT_FRONT_CAMERA
                else -> return@addListener onNoCamera()
            }
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(worker) { image ->
                val text = try {
                    if (found.get()) null else DesktopLink.decode(image)
                } finally {
                    image.close()
                }
                // A wrong code is reported and scanning goes on; a right one ends it.
                if (text != null) main.execute {
                    if (LinkInvite.parse(text) != null) found.set(true)
                    latest(text)
                }
            }
            runCatching {
                cameras.unbindAll()
                cameras.bindToLifecycle(owner, selector, preview, analysis)
            }.onFailure { onNoCamera() }
        }, main)
        onDispose {
            provider?.unbindAll()
            worker.shutdown()
        }
    }
    AndroidView({ view }, modifier)
}

@Composable
private fun CodeStep(onLookUp: suspend (String) -> Int?, onScan: () -> Unit) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    OutlinedTextField(
        value = code,
        onValueChange = { typed -> code = typed.filter(Char::isDigit).take(6); error = null },
        label = { Text(stringResource(R.string.link_code_label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        isError = error != null,
        supportingText = error?.let { { Text(stringResource(it)) } },
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        onClick = {
            busy = true
            scope.launch {
                error = onLookUp(code)
                busy = false
            }
        },
        enabled = code.length == 6 && !busy,
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.link_continue)) }
    OutlinedButton(onClick = onScan, Modifier.fillMaxWidth()) { Text(stringResource(R.string.link_scan_instead)) }
}

@Composable
private fun ColumnScope.ConfirmStep(step: LinkStep.Confirm, onConfirm: () -> Unit, onCancel: () -> Unit) {
    Spacer(Modifier.height(8.dp))
    Icon(painterResource(R.drawable.link), contentDescription = null, Modifier.align(Alignment.CenterHorizontally).padding(8.dp))
    Text(
        stringResource(R.string.link_confirm_title, step.invite.label), Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
    )
    Text(stringResource(R.string.link_confirm_body, step.invite.label), style = MaterialTheme.typography.bodyLarge)
    if (step.typed) {
        // A swapped key on the way would show other digits here than on the computer.
        Text(stringResource(R.string.link_confirm_check), style = MaterialTheme.typography.bodyMedium)
        Text(
            LinkCrypto.checkCode(step.invite.key), Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
        )
    }
    Button(onClick = onConfirm, Modifier.fillMaxWidth()) { Text(stringResource(R.string.link_confirm)) }
    OutlinedButton(onClick = onCancel, Modifier.fillMaxWidth()) { Text(stringResource(R.string.link_cancel)) }
}

