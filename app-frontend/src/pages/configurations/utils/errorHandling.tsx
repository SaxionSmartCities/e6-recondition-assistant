import { Alert, Button } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import axios from 'axios';

export function errorKey(
  error: unknown,
): 'validation' | 'denied' | 'missing' | 'conflict' | 'network' {
  if (axios.isAxiosError(error)) {
    switch (error.response?.status) {
      case 400:
        return 'validation';
      case 403:
        return 'denied';
      case 404:
        return 'missing';
      case 409:
        return 'conflict';
    }
  }
  return 'network';
}

export function Message({ error, retry }: { error: unknown; retry?: () => void }) {
  const { t } = useTranslation();
  if (!error) return null;
  return (
    <Alert color="red" role="alert">
      {t(`configuration.${errorKey(error)}`)}{' '}
      {retry && (
        <Button size="xs" onClick={retry}>
          {t('configuration.retry')}
        </Button>
      )}
    </Alert>
  );
}
