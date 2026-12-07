package com.stungeye.any.ui.generate

import com.stungeye.any.apps.AppId
import com.stungeye.any.generator.MakeFailure
import com.stungeye.llm.SavedModel
import com.stungeye.llm.SavedModelId

sealed interface GenerateUiState {
    data object Loading : GenerateUiState

    data object LoadFailed : GenerateUiState

    /**
     * [picked] is null only when there are no [models]. [changing] is true when the screen changes
     * an app, not makes one. [errorsToFix] is how many page errors a fix sends, and 0 for any other
     * change. A fix needs no description. [progress] is set while the app is being made or changed.
     * [ended] says how the last try ended, if it did not make or change an app.
     */
    data class Form(
        val models: List<SavedModel>,
        val picked: SavedModelId?,
        val changing: Boolean = false,
        val errorsToFix: Int = 0,
        val description: String = "",
        val progress: MakeProgress? = null,
        val ended: MakeEnd? = null,
        val askingToStop: Boolean = false,
    ) : GenerateUiState {
        val isMaking: Boolean
            get() = progress != null

        val canMake: Boolean
            get() = picked != null && (description.isNotBlank() || errorsToFix > 0) && !isMaking
    }

    /** The app is made or changed, and saved. The screen gives way to it. */
    data class Made(val id: AppId) : GenerateUiState

    /** The user left. */
    data object Closed : GenerateUiState
}

/**
 * [tokens] is about how many tokens have come: characters over 4, since the real count comes only
 * at the end. [seconds] is the time since Make.
 */
data class MakeProgress(val tokens: Int = 0, val seconds: Long = 0) {
    /** [seconds] as minutes and seconds, such as `1:05`. */
    val time: String
        get() = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

sealed interface MakeEnd {
    data object Stopped : MakeEnd

    data class Failed(val failure: MakeFailure) : MakeEnd
}
