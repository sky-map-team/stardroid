import en from './strings.json';
import { DEFAULT_LOCALE, LOCALES, type Locale } from './locales';

export type { Locale };
export type Key = keyof typeof en;
type Catalog = Partial<Record<Key, string>>;

// A catalog below this share of English keys would publish a mostly-English page as another language.
const MIN_COVERAGE = 0.9;

const found = import.meta.glob<Catalog>('./strings_*.json', { eager: true, import: 'default' });
const catalogs: Partial<Record<Locale, Catalog>> = {};
for (const [path, catalog] of Object.entries(found)) {
  const code = path.slice('./strings_'.length, -'.json'.length);
  if (code === DEFAULT_LOCALE) continue;
  if (!(LOCALES as readonly string[]).includes(code)) {
    console.warn(`i18n: ignoring ${path}; "${code}" is not in LOCALES`);
    continue;
  }
  const coverage = Object.entries(catalog).filter(([k, v]) => k in en && v).length / Object.keys(en).length;
  if (coverage < MIN_COVERAGE) {
    throw new Error(`i18n: ${path} covers ${Math.round(coverage * 100)}% of keys; need ${Math.round(MIN_COVERAGE * 100)}%`);
  }
  catalogs[code as Locale] = catalog;
}

export const available: Locale[] = LOCALES.filter((l) => l === DEFAULT_LOCALE || catalogs[l]);

export function isLocale(value: string | undefined): value is Locale {
  return (LOCALES as readonly string[]).includes(value ?? '');
}

// Falls back to English so a missing or empty translation never renders a bare key.
export function useT(locale: Locale = DEFAULT_LOCALE) {
  return (key: Key): string => catalogs[locale]?.[key] || en[key];
}

// `/history` -> `/es/history`; the default locale has no prefix.
export function localePath(locale: Locale, path: string): string {
  if (locale === DEFAULT_LOCALE || !path.startsWith('/')) return path;
  return path === '/' ? `/${locale}` : `/${locale}${path}`;
}

// For `[...locale]` pages: one path per built locale, with no param for the default.
export function staticLocalePaths() {
  return available.map((l) => ({ params: { locale: l === DEFAULT_LOCALE ? undefined : l } }));
}

// `lang` for English-only content (quotes, legal text) on a translated page; omitted on English.
export function englishLang(locale: Locale): 'en' | undefined {
  return locale === DEFAULT_LOCALE ? undefined : 'en';
}

export function currentLocale(astro: { currentLocale?: string }): Locale {
  return isLocale(astro.currentLocale) ? astro.currentLocale : DEFAULT_LOCALE;
}
