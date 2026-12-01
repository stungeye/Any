## Issue 6: The launch window is always light (Low)

Status: FIXED 2026-11-30. Identified: 2026-11-30. Effort: Small.

- Files: `app/src/main/res/values/themes.xml`
- `Theme.Any` extends `android:Theme.Material.Light.NoActionBar`, so the launch window may flash white in dark mode before Compose draws. Not checked on a device. Compose itself follows dark mode.
- Direction: use a day/night parent, or a dark theme in `values-night/`.
- Acceptance: in dark mode, a cold launch shows no light window.

### Repair

- `values-night/themes.xml` gives `Theme.Any` the dark parent `android:Theme.Material.NoActionBar`. The SDK's public day/night theme, `Theme.DeviceDefault.DayNight`, keeps the action bar, so it was not used.
- `LaunchThemeTest` checks the theme is light in light mode (pinned before the change) and dark in dark mode.
- Checked by hand on the emulator with screen recordings. Before: a dark cold launch showed a near-white window for about 1.5 seconds. After: it shows a dark grey window. Light launches look the same as before.
- Accepted: the dark window is grey, then the screen is near-black, because Compose's colours come from the wallpaper.
- Side effect: in dark mode Android leaves out the blue circle behind the launch icon.
- Not tested on the phone.
- Files: `app/src/main/res/values-night/themes.xml`, `app/src/test/kotlin/com/stungeye/any/ui/theme/LaunchThemeTest.kt`, `docs/technical-details.md`, `docs/build-and-release.md`, `docs/issues-and-fixes.md`
