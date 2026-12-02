## Issue 8: One failed disk read sets aside good settings (Low)

Status: FIXED 2026-12-02. Identified: 2026-12-01. Effort: Small.

- Files: `llm/src/main/kotlin/com/stungeye/llm/SettingsFile.kt`
- `decode()` treats an `IOException` like a damaged file. If a read fails once, a good file is renamed and settings start empty. Providers added again get new IDs, so their old key files stay on disk, encrypted and unused. Found by reading, not seen.
- Possible direction: set the file aside only when its content is bad. Let an `IOException` reach the caller. A test now expects a file the disk cannot read to be set aside, so this changes a decision.
- Acceptance: a JVM test where a read fails once and the settings are there on the next read.

### Repair

- `SettingsFile.read()` sets the file aside only when its content is bad or from another version. If the disk cannot read the file, it stays in place and the read throws `IOException`.
- `FileLlmSettings` caches only a read that worked, so the next read tries again. Settings and both forms show "could not load", and a call fails as other.
- The cost, decided in the plan: a file the phone can never read now shows "could not load" on every visit instead of starting over.
- Files: `llm/src/main/kotlin/com/stungeye/llm/SettingsFile.kt`, the KDoc in `LlmSettings.kt` and `ApiKeys.kt`, `docs/spec/llm.md`, `docs/technical-details.md`, and the tests `FileLlmSettingsTest` and `LlmClientFormatTest`.
