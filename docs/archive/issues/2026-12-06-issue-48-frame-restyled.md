## Issue 48: Generated apps restyle the frame that Any's CSS already makes (Low)

Status: FIXED 2026-12-06. Identified: 2026-12-06. Effort: Small.

- Files: `assets/generator/system.md` (The app format), `assets/any/any.css` (the app frame).
- `any.css` already makes `body` a flex column where `header` and `footer` stay put and only `main` scrolls. The prompt says to use that frame but not that it is already styled, so 3 of the first 4 apps made on the phone (2026-12-06) repeat it in their own `<style>` (`body { display: flex; height: 100dvh; ... }`). It works, but costs tokens, and an app's copy can drift from Any's.
- Possible direction: one line in `system.md`: Any's CSS already makes this frame, so do not style `body`, `header`, `main`, or `footer` for layout. A canvas game may still fill `main`.
- Acceptance: a guard test that `system.md` says the frame is already styled, and a few apps made with a real model no longer restyle `body`.

### Repair

- `system.md` says, after naming the frame: Any's CSS already makes this frame, so do not style `body`, `header`, `main`, or `footer` for layout; a canvas game may still fill `main`.
- Tests: `GeneratorReplyTest.systemPrompt_saysAnysCssMakesTheFrame_soTheAppDoesNotStyleItForLayout`. The check with a real model is the human's, at the Phase 1 review.
- Files: `assets/generator/system.md`.
