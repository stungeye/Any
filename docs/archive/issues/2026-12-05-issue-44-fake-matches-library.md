## Issue 44: `FakeLlm` differs from the library on the default model and the host (Low)

Status: FIXED 2026-12-05. Identified: 2026-12-05. Effort: Small.

- Files: `app/src/test/kotlin/com/stungeye/any/testing/FakeLlm.kt`
- `addModel` says "Like the real one, the first model becomes the default", but sets a default whenever there is none. The real library sets one only when no models are saved, so deleting the default leaves none even after another save (`FileLlmSettingsTest`).
- Its `Provider.host` uses `java.net.URI`, the rule before issue 15. The library now uses OkHttp's host, so they differ for underscore and IPv6 hosts.
- App tests can pass on the fake where the real library behaves differently.
- Possible direction: match both rules, or run these ViewModel tests on the real `FileLlmSettings` with the memory vault from `llm/src/testFixtures`.
- Acceptance: a fake test that deleting the default and saving a model leaves no default, and the fake's host matches `Provider.host` for an underscore host.

### Repair

- `FakeLlm` sets a default model only when none are saved, as the library does, and reads a provider's host with OkHttp. The host test failed first because `java.net.URI` reads no host for an underscore. No other app test changed outcome.
- Tests: `FakeLlmTest`.
- Files: `app/src/test/kotlin/com/stungeye/any/testing/FakeLlm.kt`.
