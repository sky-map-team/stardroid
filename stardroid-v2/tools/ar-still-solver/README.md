# AR still star-matching prototype

Throwaway Python prototypes (Dec 2026) for the question "can we match the stars in an AR share
still to the catalog?" Findings and measurements are in
[`docs/ar-still-investigation.md`](../../docs/ar-still-investigation.md) ("Star-matching
prototype"). These are not shipped code; the production version would be Kotlin in `shared`.

Needs `pillow numpy scipy` (use a venv). Run with `python -I` and the share PNG as an argument.

- `solve_stamped.py image.png pane_w ra_h dec_deg fov_deg out.png` — the one that works. Take the
  RA (hours), Dec and `map fov` from the image's debug stamp. `pane_w` is the camera pane width
  (921 Xiaomi, 945 S26 Ultra, 918 Pixel 9 Pro). Detects star blobs in the left pane, votes on a
  similarity transform against `source-data/stars.csv`, refits, adds a radial `k1`, writes an
  annotated copy.
- `solve_stampless.py image.png pane_w ra_h dec_deg fov_guess [label]` — WIP. Tries to solve the
  camera pane and the map pane without a stamp and compare them. Solved 1 of 12 Pixel 9 Pro
  camera panes and none of the map panes; the map-dot detector and the voting need work.
  Needs a rough centre and FOV guess.

Known limits: horizon cut at 72% of the height, no Moon or planets, similarity plus `k1` only.
