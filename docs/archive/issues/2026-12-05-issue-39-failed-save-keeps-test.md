## Issue 39: A failed model Save or Delete puts back an old copy of a running Test (Low)

Status: FIXED 2026-12-05. Identified: 2026-12-05. Effort: Small.

- Files: `ui/model/ModelViewModel.kt` (`change`)
- `change()` copies the form when it starts and puts that copy back on `IOException`. Save and Delete stay enabled while a Test runs, and `changeTest` keeps writing to the live state while the save waits, so a failure throws those Test events away. The screen then shows the Test still running, with Stop, after the call has ended. A Stop tapped during the save is undone the same way.
- To see it: `FakeLlm` with `gate` set and `saveModelFails = true`. Start a Test, change the name, Save, send `Text("Hi")` and `Done`, then open the gate.
- Possible direction: on failure, copy from the current state with `isBusy = false` and the failure, rather than the busy copy.
- Acceptance: that scenario as a ViewModel test, ending with the Test done and its reply shown.

### Repair

- On failure, `ModelViewModel.change` builds the form from the live state, not the copy it took at the start.
- Tests: `aFailedSave_keepsWhatTheTestDidMeanwhile` and `aFailedDelete_keepsAStopTappedMeanwhile` in `ModelViewModelTest`.
- Files: `ui/model/ModelViewModel.kt`.
