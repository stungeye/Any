## Issue 41: A model effort its type lacks, from a hand-edited file, crashes Any on Save (Low)

Status: FIXED 2026-12-05. Identified: 2026-12-05. Effort: Small.

- Files: `ui/model/ModelViewModel.kt`, `ui/provider/ProviderViewModel.kt`, `ui/settings/SettingsViewModel.kt`, `llm/src/main/kotlin/com/stungeye/llm/SettingsFile.kt`
- `SettingsFile.decode` checks none of the save-time rules, so a file can hold a Claude model at effort `NONE`, through a hand edit or a later change to `effortChoices`. Open that model, change only the name, Save: `saveModel` throws `IllegalArgumentException`. The three ViewModels catch only `IOException` inside `viewModelScope.launch`, so Any crashes. The bridge would also send that effort.
- Possible direction: in `ModelViewModel.load`, show an effort the type lacks as model default, as an unsaved change. Or report `IllegalArgumentException` as not saved.
- Acceptance: a ViewModel test that loads such a model and saves it without a crash.

### Repair

- `ModelViewModel` opens a saved model whose effort its type lacks with model default selected, as an unsaved change, so Save stores that (Open question 4 of the review fixes plan). The library is unchanged: calls send the saved effort until then.
- Tests: `savedModel_withAnEffortItsTypeLacks_opensWithModelDefault_asAnUnsavedChange` and `savedModel_withAnEffortItsTypeLacks_savesModelDefault` in `ModelViewModelTest`.
- Files: `ui/model/ModelViewModel.kt`.
