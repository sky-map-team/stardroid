// Renders public/og-<code>.png from docs/design/og.html with headless Chrome, one per locale that
// has a strings file. Base.astro picks the image by locale. public/og.png (English) is the original
// 2026-11 render and is left alone.
import { execFileSync } from 'node:child_process';
import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { fileURLToPath, pathToFileURL } from 'node:url';

const web = fileURLToPath(new URL('..', import.meta.url));
const chrome = process.env.CHROME ?? '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome';
if (!existsSync(chrome)) throw new Error(`Chrome not found at ${chrome}; set CHROME`);
const page = pathToFileURL(`${web}docs/design/og.html`).href;
const i18n = `${web}src/i18n/`;

const shoot = (url, out) => {
  execFileSync(chrome, ['--headless', '--hide-scrollbars', '--window-size=1200,630',
    `--screenshot=${web}public/${out}`, url], { stdio: 'ignore' });
  console.log(out);
};

for (const file of readdirSync(i18n).filter((f) => /^strings_\w+\.json$/.test(f))) {
  const lang = file.slice('strings_'.length, -'.json'.length);
  const t = JSON.parse(readFileSync(i18n + file, 'utf8'));
  // hero.eyebrow is "Free · Open source · No ads · Since 2009"; the English card leaves out "No ads".
  const parts = t['hero.eyebrow'].split(' · ');
  if (parts.length !== 4) throw new Error(`${file}: hero.eyebrow no longer has four parts`);
  const eyebrow = parts.filter((_, i) => i !== 2).join(' · ');
  const copy = { lang, eyebrow, a: t['hero.title.a'], b: t['hero.title.b'] };
  shoot(`${page}#${encodeURIComponent(JSON.stringify(copy))}`, `og-${lang}.png`);
}
