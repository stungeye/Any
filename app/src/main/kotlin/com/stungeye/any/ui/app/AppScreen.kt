package com.stungeye.any.ui.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stungeye.any.R
import com.stungeye.any.apps.App
import com.stungeye.any.apps.AssetReader
import com.stungeye.any.runtime.AppRequests
import com.stungeye.any.runtime.buildAppPage
import com.stungeye.any.runtime.newAppWebView
import com.stungeye.any.ui.common.BackTopBar

@Composable
fun AppRoute(
    viewModel: AppViewModel,
    assets: AssetReader,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AppScreen(state, assets, onBack, modifier)
}

/** The app's page, full-screen under a thin top bar with its name. */
@Composable
fun AppScreen(
    state: AppUiState,
    assets: AssetReader,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            BackTopBar(
                title = (state as? AppUiState.Running)?.app?.info?.name.orEmpty(),
                onBack = onBack,
                expandedHeight = 48.dp,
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
            is AppUiState.Running -> AppPage(state.app, assets, contentModifier)
            AppUiState.CouldNotOpen ->
                Message(stringResource(R.string.app_could_not_open), contentModifier)
            AppUiState.CannotKeepOffline ->
                Message(stringResource(R.string.app_cannot_keep_offline), contentModifier)
        }
    }
}

@Composable
private fun Message(text: String, modifier: Modifier = Modifier) {
    Box(modifier.padding(24.dp), contentAlignment = Alignment.Center) { Text(text) }
}

/**
 * The page is built once, with the colours and font size of the moment. A change to either restarts
 * the activity, which builds it again.
 */
@Composable
private fun AppPage(app: App, assets: AssetReader, modifier: Modifier = Modifier) {
    val theme = pageThemeOf(MaterialTheme.colorScheme, isSystemInDarkTheme())
    val fontScale = LocalDensity.current.fontScale
    AndroidView(
        factory = { context ->
            val requests = AppRequests(app.info.id, buildAppPage(app, theme), assets)
            newAppWebView(context, requests, fontScale).apply { loadUrl(requests.pageUrl) }
        },
        modifier = modifier,
        onRelease = { it.destroy() },
    )
}
