# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 27. Numbers are never reused.

Statuses:

- `OPEN`: logged, not scheduled.
- `PLANNED (Phase N)`: scheduled in `docs/PLAN.md`.
- `NEEDS DECISION`: waiting on a decision from the human.

Fixed issues move to `docs/archive/issues/` with status `FIXED YYYY-MM-DD`. Issues decided as not worth fixing move to `docs/no-fix-issues.md` with status `NO FIX PLANNED`.

Entry format:

```markdown
## Issue NN: Short problem statement (High | Medium | Low)

Status: OPEN. Identified: YYYY-MM-DD. Effort: Small | Medium | Large.

- Files: paths
- What is wrong, and how to see it.
- Possible direction.
- Acceptance: how we will know it is fixed.
```

Kotlin paths below are relative to `app/src/main/kotlin/com/stungeye/any/` unless they start with `app/`.

---

## Issue 23: Deleting an app can race a grants update (Low)

Status: OPEN. Identified: 2026-12-04. Effort: Small.

- Files: `apps/FileAppStore.kt`
- `delete` does not take `grantsLock`. An `updateGrants` that has passed its folder check while the folder is deleted writes `grants.json`, and `replaceFile` creates the folder again. The folder has no `app.json`, so it is not listed, but a later save with the same ID would find old grants. IDs are random, so this needs a re-save of a deleted app.
- Possible direction: `delete` takes `grantsLock` around `deleteRecursively`.
- Acceptance: a test that runs `delete` and `updateGrants` at once leaves no folder.

## Issue 24: Saving grants drops fields this version does not know (Low)

Status: OPEN. Identified: 2026-12-04. Effort: Small.

- Files: `apps/FileAppStore.kt`, `apps/AppGrants.kt`
- `grantsFormat` ignores unknown keys so grants from a newer version, restored from a backup, still read. But `updateGrants` writes back only the known fields, so the next model or host answer drops the rest.
- Possible direction: keep the unknown fields as a `JsonObject` and merge them back on write, or decide that a downgrade may lose grants and say so in `technical-details.md`.
- Acceptance: a test that a grants file with an unknown field keeps it after `updateGrants`, or the decision is written down.

## Issue 25: SettingsNavigationTest fails now and then (Low)

Status: OPEN. Identified: 2026-12-04. Effort: Small.

- Files: `app/src/androidTest/kotlin/com/stungeye/any/SettingsNavigationTest.kt`
- In building Checkpoint 2b, the class failed 3 times in 6 runs on the emulator and passed 2 of 2 on the commit before. Each failure was a 15 s `waitUntil` timeout, in a different test: `modelTest_afterRotation_stillShowsTheResult` waiting for the provider row (twice), and `addProvider_againWhileTheLastFormIsClosing_staysOpen`. Each passes alone. The failures came while the emulator was busy, such as with unit tests running beside it. 2b did not change the settings screens; its one new work at launch is building `BridgeHttp`'s `OkHttpClient` as `MainActivity` composes.
- Possible direction: run the class 10 times on the commit before 2b and on 2b to see if the rate differs. If it does, build `BridgeHttp` on first use. If not, find what the waits race with.
- Acceptance: the class passes 10 runs in a row.

## Issue 26: Some addresses that reach the phone itself are not blocked (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `runtime/BridgeHttp.kt` (`isNotThisDevice`, `ipv4Inside`)
- Found in Phase 3's code review, not tested. `isNotThisDevice` blocks the phone's own addresses through `NetworkInterface`, which lists unicast addresses only. While the phone is a hotspot, Linux also gives it the subnet-router anycast address of each IPv6 prefix it serves (the prefix with the last 64 bits zero). That address looks public, so even an unmarked host resolving to it passes, if a TCP connection to it is answered. Also, `ipv4Inside` does not read the local NAT64 prefix `64:ff9b:1::/48` or a network's own NAT64 prefix, so the phone's own IPv4 address in those forms is not seen as its own. That needs a translator on the LAN to send traffic back in.
- Possible direction: also block an IPv6 address with the last 64 bits zero whose prefix matches one of the phone's own (`InterfaceAddress.networkPrefixLength`). First check on a phone with its hotspot on whether such a connection is answered at all.
- Acceptance: a test that a marked and an unmarked host at the phone's subnet-router anycast address get `private-address`.
