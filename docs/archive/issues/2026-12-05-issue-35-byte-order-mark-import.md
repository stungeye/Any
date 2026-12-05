## Issue 35: An `app.json` that starts with a byte order mark may fail to import (Low)

Status: FIXED 2026-12-05. Identified: 2026-12-05. Effort: Small.

- Files: `apps/AppImporter.kt`
- `decodeToString()` keeps a leading U+FEFF, which the JSON parser likely rejects, so the import says the manifest does not parse. Windows tools add one easily, PowerShell 5.1's `Out-File -Encoding utf8` among them.
- Not reproduced: the parser's handling of U+FEFF.
- Possible direction: drop one leading U+FEFF from fetched text before use.
- Acceptance: an `AppImporterTest` that an `app.json` with a byte order mark imports.

### Repair

- `AppImporter.fetch` drops one leading U+FEFF from each file's text. The test failed first because the manifest did not parse, so the parser does reject the mark.
- Test: `import_filesThatStartWithAByteOrderMark_import_withoutTheMark` in `AppImporterTest`.
- Files: `apps/AppImporter.kt`.
