package com.stungeye.any

import androidx.navigation3.runtime.NavKey
import com.stungeye.any.apps.AppId
import com.stungeye.any.runtime.PageError
import com.stungeye.llm.ProviderId
import com.stungeye.llm.SavedModelId
import java.util.UUID
import kotlinx.serialization.Serializable

@Serializable data object Main : NavKey

@Serializable data object Settings : NavKey

/** Like [EditProvider]: each opening is its own screen, so an app still closing is never reused. */
@Serializable
data class OpenApp(val id: AppId, val visit: String) : NavKey {
    companion object {
        fun of(id: AppId) = OpenApp(id, newVisit())
    }
}

/** Like [OpenApp]: each opening is its own screen, so one still closing is never reused. */
@Serializable
data class NewApp(val visit: String) : NavKey {
    companion object {
        fun create() = NewApp(newVisit())
    }
}

/**
 * The change screen for the [app] screen below it, fixing the page [errors] if there are any. Like
 * [OpenApp], each opening is its own screen.
 */
@Serializable
data class ChangeApp(val app: OpenApp, val errors: List<PageError>, val visit: String) : NavKey {
    companion object {
        fun of(app: OpenApp, errors: List<PageError> = emptyList()) =
            ChangeApp(app, errors, newVisit())
    }
}

/**
 * A new provider gets its ID here, so the form keeps it if Android kills the app. [visit] makes
 * each opening its own screen, so a form that is still closing is never reused.
 */
@Serializable
data class EditProvider(val id: ProviderId, val isNew: Boolean, val visit: String) : NavKey {
    companion object {
        fun adding() = EditProvider(ProviderId.random(), isNew = true, newVisit())

        fun editing(id: ProviderId) = EditProvider(id, isNew = false, newVisit())
    }
}

/** Like [EditProvider]: a new model gets its ID here, and each opening is its own screen. */
@Serializable
data class EditModel(val id: SavedModelId, val isNew: Boolean, val visit: String) : NavKey {
    companion object {
        fun adding() = EditModel(SavedModelId.random(), isNew = true, newVisit())

        fun editing(id: SavedModelId) = EditModel(id, isNew = false, newVisit())
    }
}

/** Like [OpenApp]: each opening is its own screen, so a form still closing is never reused. */
@Serializable
data class EditSharedRepo(val visit: String) : NavKey {
    companion object {
        fun create() = EditSharedRepo(newVisit())
    }
}

private fun newVisit() = UUID.randomUUID().toString()
