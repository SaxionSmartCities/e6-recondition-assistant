import { useTranslation } from 'react-i18next';
import { Center, SegmentedControl, VisuallyHidden } from '@mantine/core';
import { GB, NL } from 'country-flag-icons/react/3x2';

const flagStyle = { width: 20, height: 'auto', display: 'block', borderRadius: 2 };

export function LanguageSwitcher() {
  const { i18n } = useTranslation();
  const currentLanguage = i18n.resolvedLanguage || i18n.language;

  return (
    <SegmentedControl
      size="xs"
      radius="md"
      value={currentLanguage}
      onChange={(lng) => void i18n.changeLanguage(lng)}
      data={[
        {
          value: 'nl',
          label: (
            <Center>
              <NL aria-hidden style={flagStyle} />
              <VisuallyHidden>Nederlands</VisuallyHidden>
            </Center>
          ),
        },
        {
          value: 'en',
          label: (
            <Center>
              <GB aria-hidden style={flagStyle} />
              <VisuallyHidden>English</VisuallyHidden>
            </Center>
          ),
        },
      ]}
    />
  );
}

export default LanguageSwitcher;
