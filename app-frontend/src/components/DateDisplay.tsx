import React from 'react';
import { useTranslation } from 'react-i18next';

export const DateDisplay: React.FC<{ date: string | Date }> = ({ date }) => {
  const { i18n } = useTranslation();

  // `resolvedLanguage` returns the actual matched language (e.g., 'nl' or 'en')
  const currentLanguage = i18n.resolvedLanguage || i18n.language;

  const formattedDate = new Date(date).toLocaleString(currentLanguage, {
    dateStyle: 'medium',
    timeStyle: 'short',
  });

  return <span>{formattedDate}</span>;
};
