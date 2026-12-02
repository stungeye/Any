# Issues That Do Not Warrant a Fix

Issues here are real enough to record but not worth fixing now: the risk is low, the fix would add more complexity than it removes, or the behaviour is fine for this app. Each entry keeps its original number and says what would make it worth reopening.

Entry format:

```markdown
## Issue NN: Short problem statement

Status: NO FIX PLANNED. Identified: YYYY-MM-DD. Decided: YYYY-MM-DD.

- Files: paths
- The problem, and the risk in practice.
- Decision: why not, and what would change the decision. If there is a known fix, say what it is.
```

---

## Issue 9: The phone's autofill services see a typed key

Status: NO FIX PLANNED. Identified: 2026-12-01. Decided: 2026-12-01.

- Files: `MainActivity.kt`, `ui/provider/ProviderScreen.kt`
- The key field is a password field. As with any password field on Android, the phone's autofill service (Google's, or the user's password manager) gets the typed text, marked as sensitive, and may offer to save it. Accessibility services see only dots (issue 11).
- Decision: keep it. The human trusts their autofill service and wants to fill keys from a password manager such as 1Password. Blocking autofill would leave only pasting. Reopen if Any is meant for users who should not trust their autofill service. The fix then: set `importantForAutofill` to `noExcludeDescendants` on the activity's window, with a device test that `dumpsys autofill` shows no session for the key field.
