import { useTranslation } from 'react-i18next';
import { GB, NL } from 'country-flag-icons/react/3x2';

export function LanguageSwitcher() {
  const { i18n } = useTranslation();

  const changeLanguage = (lng: string) => {
    i18n.changeLanguage(lng);
  };

  const currentLanguage = i18n.resolvedLanguage || i18n.language;

  return (
    <div className="inline-flex items-center bg-slate-100 border border-slate-200 rounded-md p-[2px] gap-[2px]">
      <button
        type="button"
        className={`px-2 py-1 font-sans text-xs font-bold rounded-[4px] cursor-pointer transition-colors duration-200 flex items-center justify-center ${
          currentLanguage === 'nl'
            ? 'text-brand-500 bg-white shadow-xs cursor-default'
            : 'text-slate-600 hover:text-brand-500 hover:bg-brand-500/10'
        }`}
        onClick={() => changeLanguage('nl')}
        disabled={currentLanguage === 'nl'}
        aria-label="Nederlands"
      >
        <NL title="Nederlands" className="w-5 h-auto block rounded-[2px]" />
      </button>
      <button
        type="button"
        className={`px-2 py-1 font-sans text-xs font-bold rounded-[4px] cursor-pointer transition-colors duration-200 flex items-center justify-center ${
          currentLanguage === 'en'
            ? 'text-brand-500 bg-white shadow-xs cursor-default'
            : 'text-slate-600 hover:text-brand-500 hover:bg-brand-500/10'
        }`}
        onClick={() => changeLanguage('en')}
        disabled={currentLanguage === 'en'}
        aria-label="English"
      >
        <GB title="English" className="w-5 h-auto block rounded-[2px]" />
      </button>
    </div>
  );
}

export default LanguageSwitcher;
