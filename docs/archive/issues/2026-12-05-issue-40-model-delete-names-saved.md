## Issue 40: The model's delete dialog names the typed name, not the saved one (Low)

Status: FIXED 2026-12-05. Identified: 2026-12-05. Effort: Small.

- Files: `ui/model/ModelScreen.kt`
- The dialog uses `state.name`. Open saved model "Fast", change the name to "Faster" or clear it, tap Delete: it asks "Delete Faster?" or "Delete ?", and Yes removes "Fast". The provider form uses `state.saved?.name`, and a screen test pins it.
- Possible direction: use `state.saved?.name`, as the provider form does.
- Acceptance: a Robolectric test like the provider's, with an edited name.

### Repair

- The dialog names `state.saved?.name`, as the provider form does.
- Test: `whileAskingToDelete_namesTheSavedModel_notTheTypedName` in `ModelScreenTest`.
- Files: `ui/model/ModelScreen.kt`.
