# getskymap.app

Static Astro site for Sky Map, served by Cloudflare (Workers static assets; see `wrangler.jsonc`;
build `npm run build`, output `dist`,
root `web/`).

- `npm run dev` / `npm run build` / `npm run preview`
- `/privacy`, `/terms` and `/help` are rendered at build time from the repo root's
  `PRIVACY_POLICY.md`, `TERMS.md` and `troubleshooting.md`; edit those, not the pages.
- Copy lives in `src/i18n/strings.json` (English); use `useT(locale)` with `currentLocale(Astro)`. Pages sit in
  `src/pages/[...locale]/` and export `getStaticPaths = staticLocalePaths`; English has no URL
  prefix, others get `/<code>/...`. Link with `localePath()`.
- Locales: the list is `src/i18n/locales.ts` (Russian is excluded on purpose).
  A locale is built only once `src/i18n/strings_<code>.json` exists (missing keys fall back to English), so adding the file
  turns it on (it must cover 90% of the English keys or the build fails, so after changing English strings run
  `tm translate <code> --source web` from `stardroid-v2/` for each locale; a new locale must be in
  the website's `languages` in `stardroid-v2/.tmconfig.toml` too): pages, `hreflang` alternates, sitemap entries and the footer language switcher.
- `/privacy`, `/terms` and `/help` bodies stay English in every locale, with a note.
- Share cards: `public/og-<code>.png`, one per locale, rendered from `docs/design/og.html` by
  `npm run og` (needs Chrome) using `hero.eyebrow` and `hero.title.*`. Re-run it when those strings
  change or a locale is added; until then the locale shares the English `og.png`.
- Numbers and store links: `src/data/stats.json` (shown only when `verified`) and `links.json`.
- Claims: `docs/claims.md`. Design reference: `docs/design/landing-mockup.html` (visual only;
  its copy contains claims that are false).

## Analytics
Cloudflare Web Analytics, via the manual snippet at the end of `src/layouts/Base.astro` (automatic
injection did not work for Worker static assets). Keep the dashboard on "JS Snippet installation",
not automatic, or visits are counted twice.
Donation intent = visits to `/support`, which then forwards to Buy Me a Coffee. The Play button
carries a `referrer=utm_...` so Play Console reports installs from the site. Share links from the
app should use `utm_source=skymap&utm_medium=app&utm_campaign=<flavor>`. Update
`PRIVACY_POLICY.md` when this goes live.
