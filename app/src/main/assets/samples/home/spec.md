# Home

Air, internet, and ad blocking at home, from the home server at `frame.stungeye.com`. It works only on home Wi-Fi.

## Data
- None saved. Every reading comes from the home server each time.

## Behaviour
- On opening and on Refresh, it asks the server (`any.fetch`) for air readings, internet readings, and Pi-hole's blocking state, all at once.
- Air shows temperature, humidity, CO₂, PM2.5, and radon, each marked "(old)" when past its sensor's `stale_after_seconds`.
- Internet shows the last speed test against the plan, the ping to Cloudflare, and the link kind.
- Ad blocking shows On, Off, or the time left in a pause. "Pause for 3 minutes" POSTs to the server.
- It checks again every minute, or every 15 seconds while blocking is paused.
- If every call fails, it says it cannot reach home, or what to change in App settings for `denied` or `private-address`.
