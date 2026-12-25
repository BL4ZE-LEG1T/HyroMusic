package hyro.music.bish4l.ui.screens.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import hyro.music.bish4l.ui.utils.rememberIosOverscrollFactory

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(navController: NavController) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
    val isTransitionRunning = lifecycleState != Lifecycle.State.RESUMED

    val iosOverscrollFactory = rememberIosOverscrollFactory(
        isTransitionRunning = { isTransitionRunning }
    )

    DisposableEffect(Unit) {
        iosOverscrollFactory.reset()
        onDispose {
            iosOverscrollFactory.reset()
        }
    }

    CompositionLocalProvider(LocalOverscrollFactory provides iosOverscrollFactory) {
        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            LibraryMixScreen(navController = navController)
        }
    }
}
