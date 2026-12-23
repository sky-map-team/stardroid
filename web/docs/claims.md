# Site claims register

Every factual claim on getskymap.app traces to a row here. Add the row before the copy.
Status: `verified` (source checked on the date), `unverified` (do not publish), `planned`
(roadmap only; must be labelled "coming"), `false` (never publish).

| Claim | Where used | Status | Source / how to check | Checked |
|---|---|---|---|---|
| Free | hero | verified | Play listing; no IAP gate on features (tip jar only) | 2026-11-01 |
| Open source | hero, footer | verified | github.com/sky-map-team/stardroid | 2026-11-01 |
| Since 2009 | hero | verified | Confirm date of first public release | |
| GitHub stars ≈ 1,900 | hero stats | verified | GitHub repo page | 2026-11-01 |
| Play rating 4.2★ | hero stats | verified (owner-stated) | Play Console; v2-only rating wanted | 2026-11-01 |
| v2 rating 4.6★ (n=244) | hero stats | verified | Play Console, versions 2.x with >10 ratings, 90 days to 2026-11-01; weighted by me | 2026-11-01 |
| Monthly active users (~1M) | none | do not publish | Competitively sensitive | |
| Downloads 104M+ | hero stats | verified (owner-stated) | Play Console; confirm before launch | 2026-11-01 |
| Analytics are opt-out (Google Analytics / Firebase) | privacy line | verified | `PRIVACY_POLICY.md`, Settings opt-out | 2026-11-01 |
| Website uses cookieless aggregate analytics (Cloudflare Web Analytics) | privacy line | unverified | Snippet is live in `Base.astro`; confirm "cookieless / no personal data" wording in `PRIVACY_POLICY.md` "This website" against Cloudflare's docs | 2026-11-02 |
| "No tracking" / "no analytics" | any | **false** | We use opt-out analytics | |
| "Works offline" | any | unverified | True today (whole catalogue ships); will change with base-catalog-only packs | |
| Terrain-aware horizon | any | **false** | Horizon is a flat line today; real horizon is a future feature | |
| "100,000+ stars" | any | unverified | Count from the shipped catalogue DB | |
| Satellites: ISS and Tiangong on the map, pass table, optional pass alerts | feature card | unverified (flip to verified when `satellites_v2_enabled` is at 100%) | CHANGELOG 2.3.0 and 2.4.0. Gradual rollout via Remote Config `satellites_v2_enabled`: confirm it is at 100% before this ships | 2026-12-11 |
| Languages count (28) | v2 band | verified | `stardroid-v2/docs/improvements-over-v1.md` (28 core languages at 100% since 2.0.0-beta07). Recheck with `tm languages` | 2026-12-11 |
| v2 band cards: new sky renderer, Tonight sheet, sky alerts, widgets (Moon & Sun, Tonight), richer info cards, 28 languages | v2 band | verified | CHANGELOG 2.2.0 to 2.5.0 (renderer default in 2.4.0, star colours in 2.5.0; Tonight and widgets 2.4.0; live info-card facts 2.3.0, magnitudes 2.5.0). Renderer wording is platform-neutral on purpose | 2026-12-11 |
| Faintest-object slider, sky presets, "Check my sky" | feature card | verified | CHANGELOG 2.5.0 | 2026-12-11 |
| 1600–3000 time travel, 8 layers | features | verified-in-doc | same file | 2026-11-01 |
| Camera / AR mode, share | any | planned | Flagged off. Do not mention until announced and enabled | |
| Widgets (Moon & Sun, Tonight), resizable | v2 band | verified | CHANGELOG 2.3.0 (1×1 Moon widget) and 2.4.0 (resizable Moon & Sun and Tonight widgets) | 2026-12-11 |
| Sky alerts: meteor shower peaks and the nightly digest are on by default; eclipse and satellite-pass alerts are optional | v2 band | verified | CHANGELOG 2.2.0, 2.4.0. The copy says only "choose which in Settings" | 2026-12-11 |
| Tonight sheet: sunset, sunrise, dark-sky window, timeline, Find buttons (the redesign) | feature card, screenshot | pre-release, shown on purpose | Merged 2026-12-10 (PRs 1486 to 1499); in `v2.6.0-beta`, not in `v2.5.0`. Maintainer approved publishing the screenshot and card ahead of the 2.6.0 release (2026-12-11) | 2026-12-11 |
| Info card "What you'll see" tips | screenshot | pre-release, shown on purpose | In `v2.6.0-beta`, not `v2.5.0`. The Orion Nebula screenshot shows one; approved ahead of release (2026-12-11) | 2026-12-11 |
| "Maintained as a passion project by those who created it" | story | owner-approved | Wording chosen by maintainer 2026-11-01 | 2026-11-01 |
| Ten 5★ review quotes (verbatim, anonymous) | quotes | verified | Play Console 2026 review export; owner approved all ten 2026-11-01 | 2026-11-01 |
| 2009 Google 20% project; 2012 open-sourced; 2026 v2 | history | verified (from the old site) | Text from skymapforandroid.com bundle; owner to add detail | 2026-11-01 |
| Two App Store 5★ review quotes (verbatim, anonymous) | quotes | verified | First App Store review, supplied by owner 2026-11-20; second (review title "Love Sky Map", quoted in place of its body, "Support freeware like this app") supplied by owner 2026-12-15 | 2026-12-15 |
| Nine Buy Me a Coffee supporter notes (verbatim, anonymous, no PII) | quotes | verified | BMC `get-recent-supports` pages 1–5; owner approved 2026-11-01 | 2026-11-01 |
| One further Buy Me a Coffee supporter note (verbatim, anonymous, no PII) | quotes | verified | Supplied by owner 2026-12-23 | 2026-12-23 |
| Team wording | about | rule | One maintainer. Never imply a team | |
| iOS App Store | CTAs, banner, history | verified | Live; link in `links.json` | 2026-12-11 |

Store-listing text, quotes and numbers must come from this file's verified rows.
