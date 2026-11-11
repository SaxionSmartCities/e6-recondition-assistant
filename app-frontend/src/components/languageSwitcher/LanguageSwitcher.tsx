import './LanguageSwitcher.scss';
import { useTranslation } from 'react-i18next';
import { GB, NL } from 'country-flag-icons/react/3x2';

export function LanguageSwitcher() {
  const { i18n } = useTranslation();

  const changeLanguage = (lng: string) => {
    i18n.changeLanguage(lng);
  };

  const currentLanguage = i18n.resolvedLanguage || i18n.language;

  return (
    <div className="language-switcher">
      <button
        type="button"
        className={`language-switcher__button ${currentLanguage === 'nl' ? 'language-switcher__button--active' : ''}`}
        onClick={() => changeLanguage('nl')}
        disabled={currentLanguage === 'nl'}
        aria-label="Nederlands"
      >
        <NL title="Nederlands" />
      </button>
      <button
        type="button"
        className={`language-switcher__button ${currentLanguage === 'en' ? 'language-switcher__button--active' : ''}`}
        onClick={() => changeLanguage('en')}
        disabled={currentLanguage === 'en'}
        aria-label="English"
      >
        <GB title="English" />
      </button>
    </div>
  );
}

export default LanguageSwitcher;
