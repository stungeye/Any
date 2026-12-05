## Issue 42: A key with a space or line break inside is saved, then "not accepted" (Low)

Status: FIXED 2026-12-05. Identified: 2026-12-05. Effort: Small.

- Files: `ui/provider/ProviderViewModel.kt`, `llm/src/main/kotlin/com/stungeye/llm/StoredApiKeys.kt`, `llm/src/main/kotlin/com/stungeye/llm/HttpLlmClient.kt`
- Save checks only that the key is not blank. A key pasted from a wrapped terminal can hold a line break, which the single-line field keeps and draws as a space. Settings says "Key saved". `HttpLlmClient.prepare` then refuses any character outside visible ASCII and returns `BAD_KEY` without sending, so every Test says "The provider did not accept the key." though no request went out.
- Possible direction: reject such a key at Save with its own form error (trimmed ends are fine, as today).
- Acceptance: a ViewModel test that a key with an inner space or line break is not saved and the form says why.

### Repair

- `ProviderViewModel.save` refuses a key with whitespace inside it after trimming, and the key field says "The key has a space or line break in it. Paste it again."
- Tests: `save_withAKeyWithASpaceInside_saysWhy_andStoresNothing`, `save_withAKeyWithALineBreakInside_saysWhy_andStoresNothing`, and `changingTheKey_clearsTheSpaceProblem` in `ProviderViewModelTest`; `providerScreen_keyWithASpaceInside_saysWhy` in `ProviderScreenTest`.
- Files: `ui/provider/ProviderViewModel.kt`, `ui/provider/ProviderUiState.kt`, `ui/provider/ProviderScreen.kt`, `app/src/main/res/values/strings.xml`.
