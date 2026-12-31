package hyro.music.bish4l.ui.component

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton as M3IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeChild
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.utils.backToMain

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoxScope.PlaylistTopBar(
    navController: NavController,
    hazeState: HazeState,
    lazyListState: LazyListState,
    title: String,
    modifier: Modifier = Modifier,
    inSelectMode: Boolean = false,
    selectionTitle: String? = null,
    isSearching: Boolean = false,
    query: TextFieldValue = TextFieldValue(),
    onQueryChange: (TextFieldValue) -> Unit = {},
    onStartSearch: () -> Unit = {},
    onDismissSearch: () -> Unit = {},
    onExitSelectionMode: () -> Unit = {},
    /** Null hides the download button; for pages that have none of their own further down. */
    downloadState: Int? = null,
    onDownload: () -> Unit = {},
    onMore: (() -> Unit)? = null,
    selectionActions: @Composable RowScope.() -> Unit = {},
) {
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    val topBarAlpha by remember {
        derivedStateOf {
            if (lazyListState.firstVisibleItemIndex > 0) {
                1f
            } else {
                val px = with(density) { 350.dp.toPx() }
                (lazyListState.firstVisibleItemScrollOffset / px).coerceIn(0f, 1f)
            }
        }
    }
    val showGlass by remember { derivedStateOf { topBarAlpha > 0.05f } }
    val showTopBarTitle by remember {
        derivedStateOf {
            lazyListState.firstVisibleItemIndex > 0
        }
    }

    Box(
        modifier = modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
    ) {
        if (showGlass) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = topBarAlpha }
                    .let {
                        if (Build.VERSION.SDK_INT >= 31) {
                            it.hazeChild(
                                state = hazeState,
                                style = AppGlassStyle
                            )
                        } else {
                            it.background(AppGlassStyle.backgroundColor.copy(alpha = 0.75f))
                        }
                    }
            )
        }

        TopAppBar(
            title = {
                when {
                    inSelectMode -> {
                        selectionTitle?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    isSearching -> {
                        TextField(
                            value = query,
                            onValueChange = onQueryChange,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.search),
                                    style = MaterialTheme.typography.titleLarge
                                )
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.titleLarge,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                        LaunchedEffect(Unit) {
                            focusRequester.requestFocus()
                        }
                    }
                    showTopBarTitle -> {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            navigationIcon = {
                if (inSelectMode) {
                    M3IconButton(onClick = onExitSelectionMode) {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = null,
                        )
                    }
                } else {
                    IconButton(
                        modifier = Modifier.padding(start = 10.dp).size(44.dp).frostedOverPicture(CircleShape),
                        onClick = {
                            if (isSearching) {
                                onDismissSearch()
                                focusManager.clearFocus()
                            } else {
                                navController.navigateUp()
                            }
                        },
                        onLongClick = {
                            if (!isSearching) {
                                navController.backToMain()
                            }
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = stringResource(R.string.cd_back),
                            tint = pageInk,
                        )
                    }
                }
            },
            actions = {
                if (inSelectMode) {
                    selectionActions()
                } else {
                    if (!isSearching) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .height(44.dp)
                                .frostedOverPicture(CircleShape)
                                .padding(horizontal = 2.dp),
                        ) {
                            M3IconButton(onClick = onStartSearch, modifier = Modifier.size(44.dp)) {
                                Icon(
                                    painter = painterResource(R.drawable.search),
                                    contentDescription = stringResource(R.string.search),
                                    tint = pageInk,
                                )
                            }
                            if (downloadState != null) {
                                M3IconButton(onClick = onDownload, modifier = Modifier.size(44.dp)) { DownloadSymbol(downloadState) }
                            }
                            onMore?.let {
                                M3IconButton(onClick = it, modifier = Modifier.size(44.dp)) {
                                    Icon(
                                        painter = painterResource(R.drawable.more_vert),
                                        contentDescription = stringResource(R.string.more_options),
                                        tint = pageInk,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent
            )
        )
    }
}
