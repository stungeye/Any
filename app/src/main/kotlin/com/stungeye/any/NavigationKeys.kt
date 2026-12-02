package com.stungeye.any

import androidx.navigation3.runtime.NavKey
import com.stungeye.llm.ProviderId
import com.stungeye.llm.SavedModelId
import java.util.UUID
import kotlinx.serialization.Serializable

@Serializable data object Main : NavKey

@Serializable data object Settings : NavKey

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

private fun newVisit() = UUID.randomUUID().toString()
