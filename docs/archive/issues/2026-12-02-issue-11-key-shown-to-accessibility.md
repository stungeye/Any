## Issue 11: A UI dump shows the typed key in plain text (Medium)

Status: FIXED 2026-12-02. Identified: 2026-12-02. Effort: Small.

- Files: `ui/provider/ProviderScreen.kt`, `docs/no-fix-issues.md` (issue 9)
- In the release build on the emulator, `adb shell uiautomator dump` lists the key field as `password="true"` with the typed key as its `text`. `uiautomator` reads through the accessibility framework, so other accessibility services may see it too. Issue 9 says accessibility does not see the key; that may be wrong. Not yet checked with a normal accessibility service, or whether a classic `EditText` password field does the same.
- Possible direction: first find out whether a normal accessibility service gets the text. If it does, check Compose's semantics for `OutlinedSecureTextField`, and correct issue 9's note.
- Acceptance: a device test that the key field's accessibility node holds no key text, or a recorded decision that this is how Android password fields work.

### Repair

- A spike (branch `spike/key-field-a11y`) read three fields through `UiAutomation`, which gets what an accessibility service gets. `OutlinedSecureTextField` gave the typed key. A classic `EditText` password field gave dots. This was on Compose 1.13 (BOM 2026.11.01). The Compose 1.11 source, the newest with sources to hand, agrees: it hands over the field's text and only marks it as a password.
- The key field now overrides its `editableText` semantics with one dot per character. Accessibility services get dots. The field still holds the key, so typing, pasting, Save, and the tests that read the field are unchanged.
- Autofill still gets the key. The code review found that Compose also builds the autofill snapshot from `editableText`. Checked on the emulator with Google's autofill service and verbose autofill logs: with the override set to a single dot, a key typed, the phone rotated, and the field tapped again with no edit, the session's value was still the key's 19 characters. Compose sends the real text as a value change when the session starts, and that is what a save uses.
- Issue 9's note was wrong and is corrected.
- Known gap: replacing a key with one of the same length (select all, then paste) leaves the dots unchanged, so TalkBack may not announce the change. A classic password field does.
- Not checked by automation: what TalkBack says while typing.
- Files: `app/src/main/kotlin/com/stungeye/any/ui/provider/ProviderScreen.kt`, `docs/spec/llm.md`, `docs/no-fix-issues.md`, and the device test `keyField_givesAccessibilityServicesDots_notTheKey` in `SettingsNavigationTest`.
