// Locales the site is set up for, and their names in their own language. A locale is only built
// once it has a catalog file (see index.ts), so adding a code here ships nothing by itself.
// Russian is excluded on purpose.
export const LOCALES = ['en', 'es', 'pt', 'de', 'id', 'fr', 'it', 'ja'] as const;
export type Locale = (typeof LOCALES)[number];
export const DEFAULT_LOCALE: Locale = 'en';

export const NATIVE_NAMES: Record<Locale, string> = {
  en: 'English',
  es: 'Español',
  pt: 'Português',
  de: 'Deutsch',
  id: 'Bahasa Indonesia',
  fr: 'Français',
  it: 'Italiano',
  ja: '日本語',
};
