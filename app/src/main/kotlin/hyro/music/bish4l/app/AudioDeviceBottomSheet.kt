package hyro.music.bish4l.app

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.AudioQuality
import hyro.music.bish4l.constants.AudioQualityKey
import hyro.music.bish4l.ui.component.AppleVolumeSlider
import hyro.music.bish4l.ui.component.FrostedGlass
import hyro.music.bish4l.ui.component.LocalHazeState
import dev.chrisbanes.haze.HazeState
import hyro.music.bish4l.ui.component.ReadySheet
import hyro.music.bish4l.ui.component.ReadySheetState
import hyro.music.bish4l.ui.component.frosted
import hyro.music.bish4l.ui.theme.OnDarkGlass
import hyro.music.bish4l.utils.rememberEnumPreference
import kotlin.math.abs
import kotlin.math.roundToInt
import timber.log.Timber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext

data class AudioDevice(
    val name: String,
    val type: AudioDeviceType,
    val isConnected: Boolean,
    val isActive: Boolean = false,
    val batteryLevel: Int? = null,
    val deviceId: Int? = null,
)

enum class AudioDeviceType {
    BLUETOOTH,
    WIRED_HEADPHONES,
    PHONE_SPEAKER,
    EXTERNAL_SPEAKER,
    USB_HEADSET,
    HDMI,
    CHROMECAST,
}

/** Where the music plays, how loud and how good. Ready to open soon after [prepare] turns true. */
@Composable
fun AudioDeviceBottomSheet(sheet: ReadySheetState, prepare: Boolean) {
    ReadySheet(sheet, prepare) { SoundSheetContent(sheet) }
}

@Composable
private fun BoxScope.SoundSheetContent(sheet: ReadySheetState) {
    val context = LocalContext.current
    var audioDevices by remember { mutableStateOf<List<AudioDevice>>(emptyList()) }
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    val playerConnection = LocalPlayerConnection.current
    val service = playerConnection?.service

    // Cast volume support
    val castHandler = remember(service) {
        try { service?.castConnectionHandler } catch (_: Exception) { null }
    }
    val isCasting by castHandler?.isCasting?.collectAsState() ?: remember { mutableStateOf(false) }
    val castDeviceName by castHandler?.castDeviceName?.collectAsState() ?: remember { mutableStateOf(null) }
    val castVolume by castHandler?.castVolume?.collectAsState() ?: remember { mutableFloatStateOf(1f) }

    // For Cast: use 0-100 range. For local: use system max.
    val phoneMaxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
    val effectiveMaxVolume = if (isCasting) 100 else phoneMaxVolume

    var currentVolume by remember {
        mutableFloatStateOf(
            if (isCasting) castVolume * 100f
            else audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
        )
    }
    var isUserDragging by remember { mutableStateOf(false) }
    var maxVolume by remember { mutableStateOf(effectiveMaxVolume) }
    var lastCastVolumeSend by remember { mutableLongStateOf(0L) }

    // Sync maxVolume when casting state changes
    LaunchedEffect(isCasting) {
        maxVolume = effectiveMaxVolume
        if (!isUserDragging) {
            currentVolume = if (isCasting) castVolume * 100f
                else audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
        }
    }

    // Sync Cast volume changes from remote
    LaunchedEffect(castVolume, isCasting) {
        if (isCasting && !isUserDragging) {
            currentVolume = castVolume * 100f
        }
    }

    // Asking the phone for its devices takes a while. Done elsewhere, the sheet opens smoothly; several wishes at once are one.
    val refreshes = remember { Channel<Unit>(Channel.CONFLATED) }
    LaunchedEffect(Unit) {
        for (wish in refreshes) {
            var found: List<AudioDevice>? = null
            withContext(Dispatchers.IO) { loadDevices(context, service?.preferredDeviceId) { found = it } }
            found?.let { if (it != audioDevices) audioDevices = it }
        }
    }

    fun refreshDevices() {
        refreshes.trySend(Unit)
    }

    val bluetoothLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        // Without the permission the list still works, only the battery level is missing.
        refreshDevices()
    }

    // Keep a stable reference for BroadcastReceiver inside DisposableEffect
    val isCastingUpdated by rememberUpdatedState(isCasting)

    // Known before the first opening: a list that comes in on the way up changes the height of the sheet.
    LaunchedEffect(Unit) { refreshDevices() }

    val scroll = rememberScrollState()
    // It has waited unseen since it was built.
    LaunchedEffect(sheet) {
        snapshotFlow { sheet.isOpen }.collect { open ->
            if (!open) return@collect
            scroll.scrollTo(0)
            if (!isCasting) currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
        }
    }

    // Listens only while it is there. That begins and ends when it does not move, or the movement would stutter.
    var listens by remember { mutableStateOf(false) }
    LaunchedEffect(sheet) {
        snapshotFlow { if (sheet.isSettled) true else if (!sheet.isShown) false else null }.collect { if (it != null) listens = it }
    }
    DisposableEffect(listens) {
        if (!listens) return@DisposableEffect onDispose { }
        val volumeChangeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == "android.media.VOLUME_CHANGED_ACTION") {
                    val streamType = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
                    if (streamType == AudioManager.STREAM_MUSIC && !isUserDragging && !isCastingUpdated) {
                        currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                    }
                }
            }
        }

        val audioDeviceReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                refreshDevices()
            }
        }

        context.registerReceiver(
            volumeChangeReceiver,
            IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            context.registerReceiver(
                audioDeviceReceiver,
                IntentFilter().apply {
                    addAction(AudioManager.ACTION_HEADSET_PLUG)
                    addAction(AudioManager.ACTION_HDMI_AUDIO_PLUG)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
                    }
                }
            )
        }

        // What changed on its way up
        if (!isCasting && !isUserDragging) currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
        refreshDevices()
        if (!checkBluetoothPermission(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            bluetoothLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }

        val handler = Handler(Looper.getMainLooper())

        val audioDeviceCallback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            object : android.media.AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out android.media.AudioDeviceInfo>?) {
                    refreshDevices()
                }
                override fun onAudioDevicesRemoved(removedDevices: Array<out android.media.AudioDeviceInfo>?) {
                    refreshDevices()
                }
            }
        } else null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && audioDeviceCallback != null) {
            audioManager.registerAudioDeviceCallback(audioDeviceCallback, handler)
        }

        val bluetoothReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                refreshDevices()
                handler.postDelayed({ refreshDevices() }, 1000)
                handler.postDelayed({ refreshDevices() }, 2500)
            }
        }

        context.registerReceiver(
            bluetoothReceiver,
            IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            }
        )

        val batteryPollingRunnable = object : Runnable {
            override fun run() {
                refreshDevices()
                handler.postDelayed(this, 30000)
            }
        }
        handler.postDelayed(batteryPollingRunnable, 30000)

        onDispose {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && audioDeviceCallback != null) {
                    audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
                }
                context.unregisterReceiver(volumeChangeReceiver)
                context.unregisterReceiver(audioDeviceReceiver)
                context.unregisterReceiver(bluetoothReceiver)
                handler.removeCallbacksAndMessages(null)
            } catch (e: IllegalArgumentException) {
            }
        }
    }

    fun setVolume(fraction: Float) {
        val volume = fraction * maxVolume
        val stepChanged = volume.roundToInt() != currentVolume.roundToInt()
        currentVolume = volume
        if (isCasting) {
            // Not more often than the device can take; the last value is sent when the finger lifts.
            val now = SystemClock.elapsedRealtime()
            if (now - lastCastVolumeSend > 200L) {
                castHandler?.setVolume(fraction)
                lastCastVolumeSend = now
            }
        } else if (stepChanged) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volume.roundToInt(), 0)
        }
    }

    val hazeState = LocalHazeState.current
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Box(Modifier.fillMaxWidth().clip(shape)) {
        GlassWhileShown(sheet, hazeState)
        OnDarkGlass {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(scroll)
                        .navigationBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
                ) {
                    Box(
                        Modifier
                            .align(Alignment.CenterHorizontally)
                            .size(width = 36.dp, height = 4.dp)
                            .background(Color.White.copy(alpha = 0.35f), CircleShape),
                    )

                    SectionTitle(stringResource(R.string.sound_play_on))
                    val local = audioDevices.ifEmpty {
                        listOf(AudioDevice("", AudioDeviceType.PHONE_SPEAKER, isConnected = true, isActive = true))
                    }
                    DeviceList(
                        devices = if (isCasting) {
                            val cast = AudioDevice(
                                name = castDeviceName ?: stringResource(R.string.sound_cast_device),
                                type = AudioDeviceType.CHROMECAST,
                                isConnected = true,
                                isActive = true,
                            )
                            listOf(cast) + local.map { it.copy(isActive = false) }
                        } else {
                            local
                        },
                        onPick = {
                            if (it.type != AudioDeviceType.CHROMECAST) {
                                service?.setPreferredAudioDevice(it.deviceId)
                                refreshDevices()
                            }
                        },
                    )

                    SectionTitle(stringResource(R.string.volume))
                    AppleVolumeSlider(
                        value = if (maxVolume > 0) currentVolume / maxVolume else 0f,
                        label = stringResource(R.string.volume),
                        onChange = ::setVolume,
                        onHold = { isUserDragging = true },
                        onRelease = {
                            isUserDragging = false
                            if (isCasting) {
                                castHandler?.setVolume(currentVolume / maxVolume)
                                lastCastVolumeSend = SystemClock.elapsedRealtime()
                            } else {
                                // The phone has steps, and it can refuse a volume that is too loud.
                                currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                            }
                        },
                    )

                    SectionTitle(stringResource(R.string.audio_quality_title))
                    MusicQualityRow()
                }
            }
        }
    }
}

/** On its own, so that nothing else is built when the sheet opens. The page behind is only captured while this is there. */
@Composable
private fun BoxScope.GlassWhileShown(sheet: ReadySheetState, hazeState: HazeState) {
    if (sheet.isShown || sheet.isWarmingUp) with(FrostedGlass) { Background(hazeState) }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = FrostedGlass.SecondaryTextColor,
        modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp).semantics { heading() },
    )
}

@Composable
private fun DeviceList(devices: List<AudioDevice>, onPick: (AudioDevice) -> Unit) {
    Column(Modifier.fillMaxWidth().frosted(RoundedCornerShape(20.dp)).selectableGroup()) {
        devices.forEachIndexed { index, device ->
            if (index > 0) HorizontalDivider(thickness = 1.dp, color = Color.White.copy(alpha = 0.08f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = device.isActive, role = Role.RadioButton) { onPick(device) }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = when (device.type) {
                        AudioDeviceType.BLUETOOTH, AudioDeviceType.WIRED_HEADPHONES -> Icons.Filled.Headphones
                        AudioDeviceType.USB_HEADSET -> Icons.Filled.Usb
                        AudioDeviceType.HDMI -> Icons.Filled.Tv
                        AudioDeviceType.EXTERNAL_SPEAKER -> Icons.Filled.Speaker
                        AudioDeviceType.PHONE_SPEAKER -> Icons.Filled.PhoneAndroid
                        AudioDeviceType.CHROMECAST -> Icons.Filled.Cast
                    },
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (device.type == AudioDeviceType.PHONE_SPEAKER) stringResource(R.string.this_phone) else device.name,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (device.batteryLevel != null) {
                        Text(
                            text = stringResource(R.string.sound_battery, device.batteryLevel),
                            style = MaterialTheme.typography.bodySmall,
                            color = FrostedGlass.SecondaryTextColor,
                        )
                    }
                }
                if (device.isActive) {
                    Icon(painterResource(R.drawable.check), contentDescription = null, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

/** The four qualities in one row, with a line that says what the chosen one does. */
@Composable
private fun MusicQualityRow() {
    val (saved, save) = rememberEnumPreference(key = AudioQualityKey, defaultValue = AudioQuality.AUTO)
    // The pill starts at the tap, not only when the choice is stored.
    var tapped by remember { mutableStateOf<AudioQuality?>(null) }
    val chosen = (tapped ?: saved).let { if (it == AudioQuality.OPUS) AudioQuality.HIGH else it }
    val choices = listOf(AudioQuality.AUTO, AudioQuality.HIGH, AudioQuality.NORMAL, AudioQuality.LOW)
    val pill = animateFloatAsState(
        targetValue = choices.indexOf(chosen).toFloat(),
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f),
        label = "quality pill",
    )

    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .frosted(CircleShape)
            .padding(3.dp)
            .drawBehind {
                val wide = size.width / choices.size
                val at = pill.value.coerceIn(0f, choices.lastIndex.toFloat())
                val left = if (layoutDirection == LayoutDirection.Rtl) size.width - (at + 1) * wide else at * wide
                drawRoundRect(Color.White, Offset(left, 0f), Size(wide, size.height), CornerRadius(size.height / 2))
            }
            .selectableGroup(),
    ) {
        choices.forEachIndexed { index, quality ->
            val on = quality == chosen
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .selectable(selected = on, interactionSource = null, indication = null, role = Role.RadioButton) {
                        tapped = quality
                        save(quality)
                    }
                    .padding(horizontal = 6.dp),
            ) {
                BasicText(
                    text = stringResource(
                        when (quality) {
                            AudioQuality.HIGH, AudioQuality.OPUS -> R.string.audio_quality_high
                            AudioQuality.NORMAL -> R.string.audio_quality_normal
                            AudioQuality.LOW -> R.string.audio_quality_low
                            AudioQuality.AUTO -> R.string.audio_quality_auto
                        },
                    ),
                    // Turns black exactly where the pill passes, so it is readable on the way too.
                    color = { lerp(Color.White, Color.Black, (1f - abs(pill.value - index)).coerceIn(0f, 1f)) },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    Text(
        text = stringResource(
            when (chosen) {
                AudioQuality.HIGH, AudioQuality.OPUS -> R.string.sound_quality_high
                AudioQuality.NORMAL -> R.string.sound_quality_normal
                AudioQuality.LOW -> R.string.sound_quality_low
                AudioQuality.AUTO -> R.string.sound_quality_auto
            },
        ),
        style = MaterialTheme.typography.bodySmall,
        color = FrostedGlass.SecondaryTextColor,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp),
    )
}

private fun loadDevices(
    context: Context,
    preferredDeviceId: Int?,
    onSuccess: (List<AudioDevice>) -> Unit,
) {
    try {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val devices = mutableListOf<AudioDevice>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val audioDevices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            var hasActiveDevice = false

            audioDevices.forEach { deviceInfo ->
                val device = when (deviceInfo.type) {
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> {
                        val batteryLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            try {
                                if (ActivityCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.BLUETOOTH_CONNECT
                                    ) == PackageManager.PERMISSION_GRANTED
                                ) {
                                    val bluetoothManager = context.getSystemService(
                                        Context.BLUETOOTH_SERVICE
                                    ) as BluetoothManager
                                    val bluetoothAdapter = bluetoothManager.adapter
                                    val pairedDevices = bluetoothAdapter?.bondedDevices
                                    val btDevice = pairedDevices?.find {
                                        it.name == deviceInfo.productName.toString()
                                    }

                                    @SuppressLint("MissingPermission")
                                    val battery = btDevice?.let { device ->
                                        try {
                                            val method = android.bluetooth.BluetoothDevice::class.java.getMethod(
                                                "getBatteryLevel"
                                            )
                                            val level = method.invoke(device) as? Int
                                            level
                                        } catch (e: Exception) {
                                            null
                                        }
                                    }
                                    if (battery != null && battery >= 0 && battery <= 100) battery else null
                                } else null
                            } catch (e: Exception) {
                                null
                            }
                        } else null

                        AudioDevice(
                            name = deviceInfo.productName?.toString() ?: "Bluetooth Device",
                            type = AudioDeviceType.BLUETOOTH,
                            isConnected = true,
                            isActive = false,
                            batteryLevel = batteryLevel,
                            deviceId = deviceInfo.id
                        )
                    }

                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> {
                        AudioDevice(
                            name = context.getString(R.string.wired_headphones),
                            type = AudioDeviceType.WIRED_HEADPHONES,
                            isConnected = true,
                            isActive = false,
                            deviceId = deviceInfo.id
                        )
                    }
                    AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> {
                        AudioDevice(
                            name = deviceInfo.productName?.toString() ?: "USB Audio",
                            type = AudioDeviceType.USB_HEADSET,
                            isConnected = true,
                            isActive = false,
                            deviceId = deviceInfo.id
                        )
                    }
                    AudioDeviceInfo.TYPE_HDMI -> {
                        AudioDevice(
                            name = context.getString(R.string.hdmi),
                            type = AudioDeviceType.HDMI,
                            isConnected = true,
                            isActive = false,
                            deviceId = deviceInfo.id
                        )
                    }
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> {
                        AudioDevice(
                            name = context.getString(R.string.phone_speaker),
                            type = AudioDeviceType.PHONE_SPEAKER,
                            isConnected = true,
                            isActive = false,
                            deviceId = deviceInfo.id
                        )
                    }
                    else -> null
                }
                device?.let { devices.add(it) }
            }

            val activeDevice = determineActiveDevice(audioManager, audioDevices, preferredDeviceId)
            val updatedDevices = devices.map { device ->
                device.copy(isActive = device.deviceId == activeDevice?.id)
            }

            
            val sortedDevices = updatedDevices.sortedWith(compareBy<AudioDevice> {
                when (it.type) {
                    AudioDeviceType.PHONE_SPEAKER -> 0
                    AudioDeviceType.WIRED_HEADPHONES -> 1
                    AudioDeviceType.USB_HEADSET -> 2
                    AudioDeviceType.BLUETOOTH -> 3
                    else -> 4
                }
            }.thenBy { it.name })

            onSuccess(sortedDevices.distinctBy { it.name })
        } else {
            loadDevicesLegacy(context, onSuccess)
        }
    } catch (e: Exception) {
        Timber.w(e, "Could not list the audio devices")
    }
}

private fun determineActiveDevice(
    audioManager: AudioManager,
    audioDevices: Array<AudioDeviceInfo>,
    preferredDeviceId: Int?
): AudioDeviceInfo? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        val preferred = if (preferredDeviceId != null) {
            audioDevices.find { it.id == preferredDeviceId }
        } else null

        preferred ?: when {
            audioDevices.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP } ->
                audioDevices.find { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
            audioDevices.any {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
            } ->
                audioDevices.find {
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
                }
            else -> audioDevices.find { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        }
    } else null

@Suppress("DEPRECATION")
private fun loadDevicesLegacy(context: Context, onSuccess: (List<AudioDevice>) -> Unit) {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val devices = mutableListOf<AudioDevice>()

    if (audioManager.isBluetoothA2dpOn) {
        devices.add(AudioDevice("Bluetooth Device", AudioDeviceType.BLUETOOTH, true, true))
    }
    if (audioManager.isWiredHeadsetOn) {
        devices.add(AudioDevice("Wired Headphones", AudioDeviceType.WIRED_HEADPHONES, true, true))
    }
    if (audioManager.isSpeakerphoneOn) {
        devices.add(AudioDevice("External Speaker", AudioDeviceType.EXTERNAL_SPEAKER, true, true))
    }
    if (devices.isEmpty() || !devices.any { it.isActive }) {
        devices.add(AudioDevice("Phone Speaker", AudioDeviceType.PHONE_SPEAKER, true, true))
    }
    onSuccess(devices.filter { it.isActive }.take(1))
}

private fun checkBluetoothPermission(context: Context): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.BLUETOOTH_CONNECT
    ) == PackageManager.PERMISSION_GRANTED
} else true
