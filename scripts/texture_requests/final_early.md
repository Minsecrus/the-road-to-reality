# Texture requests: final round, early modules (docs/briefs/final_round.md, line A)

Until painted, `scripts/paint_final_early_textures.py` writes stand-ins for the rows below (only where no PNG exists).
All are 16x16.

| Path | Used by | Description |
|---|---|---|
| `assets/trtr/textures/block/rock_glow.png` | `rockbreak.RockGlowClient` (drawn additively over hot rock faces, tinted dark red to orange by temperature) | Thin branching crack lines in white on pure black: black is invisible, white glows. Three or four forking cracks crossing the face, a few one-pixel flecks; no frame, no fill |
