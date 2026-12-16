import { useState } from 'react';
import { Checkbox, Stack, Text, Title } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { ConfigurationVersionRead, ConfigurationSetRead } from '@api/model';
import { updateVersionSettings } from '../../../../services/configurations.service';
import { Message } from '../../utils/errorHandling';

export function VersionSettingsCard({
  version,
  set,
  writable,
  onUpdated,
}: {
  version: ConfigurationVersionRead;
  set: ConfigurationSetRead;
  writable: boolean;
  onUpdated: () => Promise<void> | void;
}) {
  const { t } = useTranslation();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>();
  const isFamily = set.deviceFamilyId != null;

  async function updateSetting(val: boolean) {
    setBusy(true);
    setError(undefined);
    try {
      await updateVersionSettings(version.id, {
        recordVersion: version.recordVersion,
        ...(isFamily ? { familyOnlyStart: val } : { typeUsesFamily: val }),
      });
      await onUpdated();
    } catch (e) {
      setError(e);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Stack
      gap="xs"
      p="sm"
      style={{
        border: '1px solid var(--mantine-color-gray-3)',
        borderRadius: 'var(--mantine-radius-md)',
      }}
    >
      <Title order={3}>{t('configuration.versionSettings')}</Title>
      {isFamily ? (
        writable ? (
          <Checkbox
            label={t('configuration.familyOnlyStart')}
            description={t('configuration.familyOnlyStartDesc')}
            checked={version.familyOnlyStart !== false}
            disabled={busy}
            onChange={(e) => void updateSetting(e.currentTarget.checked)}
          />
        ) : (
          <Text>
            <Text span fw={600}>
              {t('configuration.familyOnlyStart')}:
            </Text>{' '}
            {t(version.familyOnlyStart !== false ? 'configuration.yes' : 'configuration.no')}
          </Text>
        )
      ) : writable ? (
        <Checkbox
          label={t('configuration.typeUsesFamily')}
          description={t('configuration.typeUsesFamilyDesc')}
          checked={version.typeUsesFamily !== false}
          disabled={busy}
          onChange={(e) => void updateSetting(e.currentTarget.checked)}
        />
      ) : (
        <Text>
          <Text span fw={600}>
            {t('configuration.typeUsesFamily')}:
          </Text>{' '}
          {t(version.typeUsesFamily !== false ? 'configuration.yes' : 'configuration.no')}
        </Text>
      )}
      <Message error={error} retry={() => void onUpdated()} />
    </Stack>
  );
}
