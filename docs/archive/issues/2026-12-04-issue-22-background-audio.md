## Issue 22: Audio keeps playing while Any is in the background (Low)

Status: FIXED 2026-12-04. Identified: 2026-12-03. Effort: Small.

- Files: `runtime/AppWebView.kt`, `ui/app/AppScreen.kt`
- The fix for issue 18 pauses the WebView and its timers when Any stops, but audio plays on. Checked on the emulator with a probe app playing a WAV through `<audio>`: in the background, `dumpsys audio` still showed Any's player as `started`, and `currentTime` went from 1.0 s to 7.0 s over 5 seconds away.
- Possible direction: `WebViewCompat.setAudioMuted` (feature `MUTE_AUDIO`) silences it but does not pause it. Pausing needs a script that pauses every media element and suspends every `AudioContext` on stop, and resumes only the ones it paused on start. Decide first whether muting is enough.
- Acceptance: a device test that plays audio, sends Any to the background, and finds the audio has not moved on when it returns (or, if muting is chosen, that the WebView is muted while away).

### Repair

- `pauseApp` also mutes the WebView, and `resumeApp` unmutes it, with `WebViewCompat.setAudioMuted` on a WebView that has `MUTE_AUDIO`. Muting is per WebView, so unlike `pauseTimers` it reaches no other WebView.
- Decided: muting is enough. True pausing would need a document-start script that tracks every `Audio` and `AudioContext` an app makes, a new pattern for a small gain. The generator item in `docs/spec/overview.md` notes that apps should pause their own sound when hidden.
- Checked on the emulator with a probe app playing a 30-second tone: away, `dumpsys audio` showed the player `stopped`, and `started` again on return. The tone's position moved on about 9 s over 9 s away, so audio plays on silently.
- Files: `runtime/AppWebView.kt`, and the device test `RunAppTest`, which sends Any to the background and finds the app's WebView muted, then unmuted on return.
