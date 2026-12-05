## Issue 23: Deleting an app can race a grants update (Low)

Status: FIXED 2026-12-04. Identified: 2026-12-04. Effort: Small.

- Files: `apps/FileAppStore.kt`
- `delete` does not take `grantsLock`. An `updateGrants` that has passed its folder check while the folder is deleted writes `grants.json`, and `replaceFile` creates the folder again. The folder has no `app.json`, so it is not listed, but a later save with the same ID would find old grants. IDs are random, so this needs a re-save of a deleted app.
- Possible direction: `delete` takes `grantsLock` around `deleteRecursively`.
- Acceptance: a test that runs `delete` and `updateGrants` at once leaves no folder.

### Repair

- `delete` removes the folder inside `synchronized(grantsLock)`, the lock `updateGrants` already holds while it checks the folder, reads, and writes. A delete waits for an update under way, and an update after it finds no folder and does nothing.
- The lock is for every app, so a delete briefly holds up grants changes to other apps. Deletes are rare, so this is fine.
- Not done: a `save` racing a `delete`. That is another race, and it is not logged.
- Checked: the new test `delete_whileAGrantsUpdateIsUnderWay_waitsForIt_andLeavesNoFolder` failed before the change and passes after it. `FileAppStoreTest` and `standardCheck` pass.
- Files: `apps/FileAppStore.kt`, `app/src/test/kotlin/com/stungeye/any/apps/FileAppStoreTest.kt`, `docs/technical-details.md`.
