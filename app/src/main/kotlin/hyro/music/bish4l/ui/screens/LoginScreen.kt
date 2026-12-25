

package hyro.music.bish4l.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import hyro.music.bish4l.ui.component.LocalBottomSheetPageState
import hyro.music.bish4l.ui.component.LocalMenuState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.datastore.preferences.core.edit
import androidx.navigation.NavController
import com.music.innertube.YouTube
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.AccountChannelHandleKey
import hyro.music.bish4l.constants.AccountEmailKey
import hyro.music.bish4l.constants.AccountNameKey
import hyro.music.bish4l.constants.AccountThumbnailUrlKey
import hyro.music.bish4l.constants.DataSyncIdKey
import hyro.music.bish4l.constants.InnerTubeCookieKey
import hyro.music.bish4l.constants.VisitorDataKey
import hyro.music.bish4l.ui.component.IconButton
import hyro.music.bish4l.ui.utils.backToMain
import hyro.music.bish4l.utils.dataStore
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.bish4l.utils.reportException
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber

import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import hyro.music.bish4l.models.AccountData
import hyro.music.bish4l.constants.SavedAccountsKey


@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class, DelicateCoroutinesApi::class)
@Composable
fun LoginScreen(
    navController: NavController,
    /** Replaces going Home after a successful sign-in. Onboarding uses it to carry on with its next step. */
    onSignedIn: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var visitorData by rememberPreference(VisitorDataKey, "")
    var dataSyncId by rememberPreference(DataSyncIdKey, "")
    var innerTubeCookie by rememberPreference(InnerTubeCookieKey, "")
    var accountName by rememberPreference(AccountNameKey, "")
    var accountEmail by rememberPreference(AccountEmailKey, "")
    var accountChannelHandle by rememberPreference(AccountChannelHandleKey, "")
    var accountThumbnailUrl by rememberPreference(AccountThumbnailUrlKey, "")
    var savedAccountsJson by rememberPreference(SavedAccountsKey, "[]")
    var hasCompletedLogin by remember { mutableStateOf(false) }

    var webView: WebView? = null

    AndroidView(
        modifier = Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current)
            .fillMaxSize(),
        factory = { webViewContext ->
            WebView(webViewContext).apply {
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        loadUrl("javascript:Android.onRetrieveVisitorData(window.yt.config_.VISITOR_DATA)")
                        loadUrl("javascript:Android.onRetrieveDataSyncId(window.yt.config_.DATASYNC_ID)")

                        if (url?.startsWith("https://music.youtube.com") == true && !hasCompletedLogin) {
                            val cookie = CookieManager.getInstance().getCookie(url)
                            if (cookie.isNullOrBlank()) return
                            innerTubeCookie = cookie
                            hasCompletedLogin = true

                            coroutineScope.launch {
                                delay(500)

                                YouTube.cookie = cookie
                                YouTube.dataSyncId = dataSyncId
                                YouTube.visitorData = visitorData

                                Timber.d("Login: YouTube object initialized, validating...")

                                YouTube.accountInfo().onSuccess {
                                    accountName = it.name
                                    accountEmail = it.email.orEmpty()
                                    accountChannelHandle = it.channelHandle.orEmpty()
                                    accountThumbnailUrl = it.thumbnailUrl.orEmpty()
                                    
                                    val newAccount = AccountData(
                                        name = it.name,
                                        email = it.email.orEmpty(),
                                        channelHandle = it.channelHandle.orEmpty(),
                                        cookie = cookie,
                                        visitorData = visitorData,
                                        dataSyncId = dataSyncId,
                                        avatarUrl = it.thumbnailUrl.orEmpty()
                                    )
                                    val accounts = try { Json.decodeFromString<List<AccountData>>(savedAccountsJson) } catch (e: Exception) { emptyList() }.toMutableList()
                                    accounts.removeAll { acc -> acc.name == newAccount.name }
                                    accounts.add(newAccount)
                                    savedAccountsJson = Json.encodeToString(accounts)

                                    context.dataStore.edit { settings ->
                                        settings[InnerTubeCookieKey] = cookie
                                        if (visitorData.isNotBlank()) settings[VisitorDataKey] = visitorData
                                        if (dataSyncId.isNotBlank()) settings[DataSyncIdKey] = dataSyncId
                                        settings[AccountNameKey] = it.name
                                        settings[AccountEmailKey] = it.email.orEmpty()
                                        settings[AccountChannelHandleKey] = it.channelHandle.orEmpty()
                                        val thumb = it.thumbnailUrl
                                        if (!thumb.isNullOrBlank()) {
                                            settings[AccountThumbnailUrlKey] = thumb
                                        }
                                        settings[SavedAccountsKey] = Json.encodeToString(accounts)
                                    }

                                    Timber.d("Login: Successfully logged in as ${it.name}")

                                    webView?.apply {
                                        stopLoading()
                                        clearHistory()
                                        clearCache(true)
                                        clearFormData()
                                    }

                                    if (onSignedIn != null) {
                                        onSignedIn()
                                        return@onSuccess
                                    }

                                    navController.backToMain()
                                    if (navController.currentBackStackEntry?.destination?.route !in Screens.MainScreens.map { s -> s.route }) {
                                        navController.navigate(Screens.Home.route) {
                                            popUpTo(0) { inclusive = true }
                                        }
                                    }
                                }.onFailure {
                                    Timber.e(it, "Login: Authentication validation failed")
                                    hasCompletedLogin = false 
                                    hyro.music.bish4l.utils.ErrorReporter.record(
                                        it, hyro.music.bish4l.utils.ErrorReporter.Category.LOGIN, "account validation",
                                    )
                                }
                            }
                        }
                    }
                }
                settings.apply {
                    javaScriptEnabled = true
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                }
                addJavascriptInterface(object {
                    @JavascriptInterface
                    fun onRetrieveVisitorData(newVisitorData: String?) {
                        if (newVisitorData != null) {
                            visitorData = newVisitorData
                        }
                    }
                    @JavascriptInterface
                    fun onRetrieveDataSyncId(newDataSyncId: String?) {
                        if (newDataSyncId != null) {
                            dataSyncId = newDataSyncId.substringBefore("||")
                        }
                    }
                }, "Android")
                webView = this
                
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                loadUrl("https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com")

            }
        }
    )

    TopAppBar(
        title = { Text(stringResource(R.string.login)) },
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = navController::backToMain
            ) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = null
                )
            }
        }
    )

    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    BackHandler(enabled = webView?.canGoBack() == true && !menuState.isVisible && !bottomSheetPageState.isVisible) {
        webView?.goBack()
    }
}
