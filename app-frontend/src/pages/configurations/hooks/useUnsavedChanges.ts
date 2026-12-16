import { useCallback, useEffect } from 'react';
import { useBlocker } from 'react-router-dom';
import { useTranslation } from 'react-i18next';

export function useUnsavedChanges(dirty: boolean) {
  const { t } = useTranslation();
  useBlocker(useCallback(() => dirty && !window.confirm(t('configuration.discard')), [dirty, t]));
  useEffect(() => {
    const handler = (e: BeforeUnloadEvent) => {
      if (dirty) e.preventDefault();
    };
    window.addEventListener('beforeunload', handler);
    return () => window.removeEventListener('beforeunload', handler);
  }, [dirty]);
}
