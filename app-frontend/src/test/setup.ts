import '@testing-library/jest-dom/vitest';
import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';

Object.defineProperty(window, 'matchMedia', {
  writable: true,
  value: (query: string) => ({
    matches: false,
    media: query,
    onchange: null,
    addListener: () => {},
    removeListener: () => {},
    addEventListener: () => {},
    removeEventListener: () => {},
    dispatchEvent: () => false,
  }),
});

// Configure i18n for tests
if (!i18n.isInitialized) {
  i18n.use(initReactI18next).init({
    lng: 'en',
    fallbackLng: 'en',
    resources: {
      en: {
        translation: {
          applicationName: 'Reconditioning Assistant',
          menuHome: 'Home',
          menuSessions: 'Sessions',
          menuPrompts: 'Prompts',
          logIn: 'Log In',
          logOut: 'Log Out',
          openUserMenu: 'Open user menu',
          areYouSure: 'Are you sure?',
          confirm: 'Confirm',
          cancel: 'Cancel',
          busy: 'Processing...',
          logo: 'Logo',
        },
      },
      nl: {
        translation: {
          applicationName: 'Reconditioning Assistant',
          menuHome: 'Start',
          menuSessions: 'Sessies',
          menuPrompts: 'Prompts',
          logIn: 'Inloggen',
          logOut: 'Uitloggen',
          openUserMenu: 'Open gebruikersmenu',
          areYouSure: 'Weet u het zeker?',
          confirm: 'Bevestigen',
          cancel: 'Annuleren',
          busy: 'Bezig...',
          logo: 'Logo',
        },
      },
    },
    interpolation: {
      escapeValue: false,
    },
  });
}
