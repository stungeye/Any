# Weather

The weather now and for the next 5 days, for one place, from Open-Meteo.

## Data
- `localStorage.place`: the chosen place as JSON, `{ name, latitude, longitude }`.

## Behaviour
- The header's search box finds places with Open-Meteo's geocoding API (`any.fetch`), and lists up to 5 to pick from.
- Picking one saves it and shows its weather: the temperature, sky, feels-like, wind, and humidity now, then each day's high, low, sky, and chance of rain.
- On opening, the saved place's weather loads at once.
- Only the latest search or forecast changes the screen, so a slow answer cannot replace a newer one.
- A failed call shows a plain message by the error's `code`, such as `denied` or `offline`.
