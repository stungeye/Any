# Grid Flip

A puzzle: a 5 by 5 grid of tiles, each on or off. Turn every tile off.

## Data
- None saved. The game lives in memory, so closing the app starts a new one.

## Behaviour
- Tapping a tile flips it and the tiles above, below, left, and right of it.
- A new game starts from all off and makes 8 random flips, so every game can be solved.
- The header shows the number of moves, then "Done in *n* moves!" once every tile is off. Taps do nothing after that.
- New game, in the footer, starts again.
