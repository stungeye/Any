package com.stungeye.any.ui.app

import com.stungeye.any.apps.App
import com.stungeye.any.apps.HostGrant
import com.stungeye.any.runtime.PageDialog
import com.stungeye.any.runtime.PageError
import com.stungeye.llm.SavedModel
import com.stungeye.llm.SavedModelId

sealed interface AppUiState {
    data object Loading : AppUiState

    /**
     * [dialog] is a JavaScript dialog the page waits on. [errors] are the page's, until dismissed.
     * [question] is the first that a call through the bridge waits on. [settings] is the App
     * settings sheet, when open. [canUndo] is true when the app has a previous version, and
     * [askingToUndo] while Undo last change asks first.
     */
    data class Running(
        val app: App,
        val canUndo: Boolean = false,
        val askingToUndo: Boolean = false,
        val dialog: PageDialog? = null,
        val errors: PageErrors? = null,
        val question: BridgeQuestion? = null,
        val settings: AppSettings? = null,
    ) : AppUiState

    /** The app is gone, or its files cannot be read. */
    data object CouldNotOpen : AppUiState

    /** This phone's WebView cannot keep apps off the network, so none can open. */
    data object CannotKeepOffline : AppUiState

    /** WebView cannot be loaded, such as while it updates. Opening the app again tries again. */
    data object WebViewUnavailable : AppUiState

    /** The page's renderer crashed or was killed. */
    data object Stopped : AppUiState
}

/**
 * The errors since the bar was last dismissed: the first [MAX_KEPT] of them, in order, in [kept],
 * and how many there have been in all.
 */
data class PageErrors(val kept: List<PageError>, val count: Int) {
    /** Usually the cause of the rest. */
    val first: PageError
        get() = kept.first()

    /** With [error] counted, and kept if there is room. */
    operator fun plus(error: PageError) =
        PageErrors(if (kept.size < MAX_KEPT) kept + error else kept, count + 1)

    companion object {
        /** The most errors kept, and sent to the LLM by Fix. */
        const val MAX_KEPT = 20
    }
}

/** What a call through the bridge asks the user. */
sealed interface BridgeQuestion {
    /** Which of [models] the app should use, with [picked] chosen at first. */
    data class Model(val models: List<SavedModel>, val picked: SavedModelId?) : BridgeQuestion

    /** The app needs a model, and none are saved. */
    data object NoModels : BridgeQuestion

    /** Whether the app may reach [host]. */
    data class Host(val host: String) : BridgeQuestion
}

/** How the user answered a [BridgeQuestion]. */
sealed interface QuestionAnswer {
    /** Use, with the model picked. */
    data class UseModel(val model: SavedModelId) : QuestionAnswer

    /** Allow, with whether the user ticked that the host is on their home network. */
    data class AllowHost(val homeNetwork: Boolean) : QuestionAnswer

    data object DenyHost : QuestionAnswer

    /** Cancel, OK, or the dialog dismissed. */
    data object Dismissed : QuestionAnswer
}

/**
 * The App settings sheet: the saved [models], the app's [model], if it has one, and the [hosts] it
 * asked to reach, in order by name.
 */
data class AppSettings(
    val models: List<SavedModel>,
    val model: SavedModelId?,
    val hosts: Map<String, HostGrant> = emptyMap(),
)
