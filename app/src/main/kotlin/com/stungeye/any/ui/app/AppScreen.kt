package com.stungeye.any.ui.app

import android.content.Context
import android.view.View
import android.webkit.WebView
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stungeye.any.R
import com.stungeye.any.apps.App
import com.stungeye.any.apps.AssetReader
import com.stungeye.any.runtime.AppRequests
import com.stungeye.any.runtime.PageError
import com.stungeye.any.runtime.PageListener
import com.stungeye.any.runtime.buildAppPage
import com.stungeye.any.runtime.newAppWebView
import com.stungeye.any.runtime.pauseApp
import com.stungeye.any.runtime.resumeApp
import com.stungeye.any.ui.common.BackTopBar
import com.stungeye.llm.SavedModelId

@Composable
fun AppRoute(
    viewModel: AppViewModel,
    assets: AssetReader,
    onBack: () -> Unit,
    onChangeApp: () -> Unit,
    onFixErrors: (List<PageError>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AppScreen(
        state = state,
        assets = assets,
        page = viewModel,
        onBack = onBack,
        onAnswerDialog = viewModel::answerDialog,
        onDismissErrors = viewModel::dismissErrors,
        onFixErrors = onFixErrors,
        onAnswerQuestion = viewModel::answerQuestion,
        onOpenAppSettings = viewModel::openAppSettings,
        onChangeApp = onChangeApp,
        onAskToUndo = viewModel::askToUndo,
        onCancelUndo = viewModel::cancelUndo,
        onConfirmUndo = viewModel::confirmUndo,
        onChooseModel = viewModel::chooseModel,
        onRemoveHost = viewModel::removeHost,
        onSetHomeNetwork = viewModel::setHomeNetwork,
        onCloseAppSettings = viewModel::closeAppSettings,
        onWebViewUnavailable = viewModel::onWebViewUnavailable,
        modifier = modifier,
    )
}

/**
 * The app's page, full-screen under a thin top bar with its name and a menu. [page] hears what the
 * page tells Any.
 */
@Composable
fun AppScreen(
    state: AppUiState,
    assets: AssetReader,
    page: PageListener,
    onBack: () -> Unit,
    onAnswerDialog: (String?) -> Unit,
    onDismissErrors: () -> Unit,
    onFixErrors: (List<PageError>) -> Unit,
    onAnswerQuestion: (BridgeQuestion, QuestionAnswer) -> Unit,
    onOpenAppSettings: () -> Unit,
    onChangeApp: () -> Unit,
    onAskToUndo: () -> Unit,
    onCancelUndo: () -> Unit,
    onConfirmUndo: () -> Unit,
    onChooseModel: (SavedModelId) -> Unit,
    onRemoveHost: (String) -> Unit,
    onSetHomeNetwork: (String, Boolean) -> Unit,
    onCloseAppSettings: () -> Unit,
    onWebViewUnavailable: () -> Unit,
    modifier: Modifier = Modifier,
    buildWebView: (Context, AppRequests, PageListener, Float) -> WebView = ::newAppWebView,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            BackTopBar(
                title = (state as? AppUiState.Running)?.app?.info?.name.orEmpty(),
                onBack = onBack,
                expandedHeight = 48.dp,
                actions = {
                    if (state is AppUiState.Running) {
                        AppMenu(state.canUndo, onOpenAppSettings, onChangeApp, onAskToUndo)
                    }
                },
            )
        },
    ) { innerPadding ->
        val contentModifier =
            Modifier.fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        when (state) {
            AppUiState.Loading -> {}
            is AppUiState.Running ->
                Box(contentModifier) {
                    // A new version, such as after Undo, gets a new page.
                    key(state.app) {
                        AppPage(
                            state.app,
                            assets,
                            page,
                            onWebViewUnavailable,
                            buildWebView,
                            Modifier.fillMaxSize(),
                        )
                    }
                    state.errors?.let {
                        ErrorBar(
                            it,
                            onDismissErrors,
                            { onFixErrors(it.kept) },
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
                        )
                    }
                    val name = state.app.info.name
                    state.dialog?.let { JsDialog(it, name, onAnswerDialog) }
                    state.question?.let { question ->
                        // A fresh dialog for each question, so nothing carries over to the next.
                        key(question) {
                            BridgeQuestionDialog(question, name, { onAnswerQuestion(question, it) })
                        }
                    }
                    if (state.askingToUndo) UndoDialog(name, onConfirmUndo, onCancelUndo)
                    state.settings?.let {
                        AppSettingsSheet(
                            it,
                            name,
                            state.app.spec,
                            state.app.info.tokens,
                            onChooseModel,
                            onRemoveHost,
                            onSetHomeNetwork,
                            onCloseAppSettings,
                        )
                    }
                }
            AppUiState.CouldNotOpen ->
                Message(stringResource(R.string.app_could_not_open), contentModifier)
            AppUiState.CannotKeepOffline ->
                Message(stringResource(R.string.app_cannot_keep_offline), contentModifier)
            AppUiState.WebViewUnavailable ->
                Message(stringResource(R.string.app_webview_unavailable), contentModifier)
            AppUiState.Stopped -> Message(stringResource(R.string.app_stopped), contentModifier)
        }
    }
}

/** Undo last change shows only when there is a version to put back. */
@Composable
private fun AppMenu(
    canUndo: Boolean,
    onOpenAppSettings: () -> Unit,
    onChangeApp: () -> Unit,
    onAskToUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ic_more), stringResource(R.string.app_more_options))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.app_settings)) },
                onClick = {
                    open = false
                    onOpenAppSettings()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.change_title)) },
                onClick = {
                    open = false
                    onChangeApp()
                },
            )
            if (canUndo) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.app_undo)) },
                    onClick = {
                        open = false
                        onAskToUndo()
                    },
                )
            }
        }
    }
}

@Composable
private fun UndoDialog(appName: String, onUndo: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        confirmButton = {
            TextButton(onClick = onUndo) { Text(stringResource(R.string.app_undo_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        },
        title = { Text(stringResource(R.string.app_undo_question)) },
        text = { Text(stringResource(R.string.app_undo_explanation, appName)) },
    )
}

@Composable
private fun Message(text: String, modifier: Modifier = Modifier) {
    Box(modifier.padding(24.dp), contentAlignment = Alignment.Center) { Text(text) }
}

/**
 * The page is built once, with the colours and font size of the moment. A change to either restarts
 * the activity, which builds it again. The page pauses while Any is out of sight. Stop, not pause,
 * marks that: in split screen Any is paused but still in sight. If WebView cannot be loaded, such
 * as while it updates, [onWebViewUnavailable] hears it, and an empty view stands in. [buildWebView]
 * is [newAppWebView], except in tests.
 */
@Composable
private fun AppPage(
    app: App,
    assets: AssetReader,
    page: PageListener,
    onWebViewUnavailable: () -> Unit,
    buildWebView: (Context, AppRequests, PageListener, Float) -> WebView,
    modifier: Modifier = Modifier,
) {
    val theme = pageThemeOf(MaterialTheme.colorScheme, isSystemInDarkTheme())
    val fontScale = LocalDensity.current.fontScale
    var webView by remember { mutableStateOf<WebView?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { webView?.pauseApp() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { webView?.resumeApp() }
    AndroidView(
        factory = { context ->
            val requests = AppRequests(app.info.id, buildAppPage(app, theme), assets)
            try {
                buildWebView(context, requests, page, fontScale).apply {
                    loadUrl(requests.pageUrl)
                    webView = this
                }
            } catch (_: RuntimeException) {
                onWebViewUnavailable()
                View(context)
            }
        },
        modifier = modifier,
        onRelease = {
            webView = null
            page.onClosed()
            if (it is WebView) {
                // Back stops this screen before it releases the page. Timers paused then would
                // stay paused in every WebView, such as the one that wipes a deleted app's data.
                it.resumeApp()
                it.destroy()
            }
        },
    )
}
