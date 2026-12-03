# IAU chart follow-up (read-only)

Companion to `tools/iau-constellations/README.md`. No data was changed. Read by eye from the GIFs in
`source-data/iau/`; treat the shape descriptions as approximate.

## Figures with no IAU chart

None. The IAU publishes 88 charts and boundary files, and one of them (Serpens) has two charts
(`SER/SERCP.gif`, `SER/SERCD.gif`) and two boundary files (`ser1.txt`, `ser2.txt`). Our
`iau.json` has 89 figures: the same 88 with Serpens split into Caput and Cauda. The only name
differences are `Boötes` (ours is ASCII `bootes`) and that split.

## The four non-standard figures, from the charts

- **Phoenix.** The chart draws Ankaa (alpha) joined to beta and, via kappa, to epsilon, which
  closes back to beta. Beta continues to nu and gamma. Gamma runs down through delta to zeta, and
  zeta back up to beta. One closed, lopsided figure around beta.
- **Puppis.** The chart draws a long, thin figure across the boundary: rho to xi (omicron
  side-branch), xi down a chain through pi to nu and on towards tau, and a separate long line from
  rho down through zeta to the Vela edge. Most of it lies below declination -20 deg and part of it
  runs into Vela and Carina. This is the least like a compact shape of the four.
- **Serpens Caput.** A closed loop of iota, kappa, gamma and beta, then beta down through chi, delta,
  alpha and epsilon to mu, and a line from mu west to the Ophiuchus figure.
- **Serpens Cauda.** Two short pieces: theta to eta, continuing south-west to join an Ophiuchus star,
  and xi to nu. The chart hangs Cauda off Ophiuchus' figure rather than giving it a figure of
  its own, which is why our Cauda has no strokes (see `constellation-figure-audit.md`).

Verdicts and the decision on whether to follow the IAU patterns stay with the maintainers
(`constellation-figure-audit.md`, "Needs a maintainer decision").
