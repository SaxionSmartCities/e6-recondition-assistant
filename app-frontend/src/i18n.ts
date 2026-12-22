import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import HttpBackend from 'i18next-http-backend';
import LanguageDetector from 'i18next-browser-languagedetector';

i18n
  .use(HttpBackend) // Loads translations from /public/locales/{lng}/{ns}.json
  .use(LanguageDetector) // Detects user language from localStorage, browser settings, etc.
  .use(initReactI18next) // Passes i18n down to react-i18next
  .init({
    fallbackLng: 'en',
    supportedLngs: ['nl', 'en'],
    defaultNS: 'translation',

    backend: {
      // Cache-busting in development by adding a date
      loadPath: import.meta.env.DEV
        ? '/locales/{{lng}}/{{ns}}.json?v=' + Date.now()
        : `${import.meta.env.BASE_URL}locales/{{lng}}/{{ns}}.json`,
    },
    detection: {
      order: ['localStorage', 'navigator', 'htmlTag'],
      caches: ['localStorage'], // Saves user language selection
    },

    interpolation: {
      escapeValue: false, // React already escapes values by default
    },
    react: {
      transSupportBasicHtmlNodes: true,
      transKeepBasicHtmlNodesFor: ['br', 'strong', 'b', 'i', 'em', 'p', 'span'],
    },
  });

export default i18n;
