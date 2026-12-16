import { Alert, Badge, Button, Group, Paper, Select, Stack, Text, Title } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { DeviceType } from '@api/model';

export interface PreviewVersionItem {
  id: number;
  versionNumber: number;
  status: string;
  setName: string;
  setId: number;
}

export interface PreviewHeaderProps {
  identity?: { status?: string; organization?: { id?: number; displayName?: string } };
  ownOrg: boolean;
  displayError: '' | 'loadError' | 'startError' | 'actionError';
  loadErrorDetail: boolean;
  onRetry: () => void;
  selectedType?: DeviceType;
  typeId: string;
  onTypeChange: (value: string | null) => void;
  availableTypes: DeviceType[];
  selectedVersion?: PreviewVersionItem;
  versionId: string;
  onVersionChange: (value: string | null) => void;
  availableVersions: PreviewVersionItem[];
  applicableSets: Array<{ id: number; displayName: string }>;
  busy: boolean;
  hasPreview: boolean;
  onStart: () => void;
}

export function PreviewHeader({
  identity,
  ownOrg,
  displayError,
  loadErrorDetail,
  onRetry,
  selectedType,
  typeId,
  onTypeChange,
  availableTypes,
  selectedVersion,
  versionId,
  onVersionChange,
  availableVersions,
  applicableSets,
  busy,
  hasPreview,
  onStart,
}: PreviewHeaderProps) {
  const { t } = useTranslation();

  return (
    <Stack gap="sm">
      <Group justify="space-between" align="flex-start" wrap="wrap">
        <div>
          <Title order={1}>{t('preview.title')}</Title>
          <Text c="dimmed" mt={4}>
            {t('preview.description')}
          </Text>
        </div>
        <Badge size="lg" color="blue" variant="light">
          SIMULATION ONLY
        </Badge>
      </Group>

      {displayError && (
        <Alert color="red" role="alert">
          {t(`preview.${displayError}`)}{' '}
          {loadErrorDetail && !identity && (
            <Button size="xs" ml="xs" onClick={onRetry}>
              {t('preview.retry')}
            </Button>
          )}
        </Alert>
      )}

      {identity && !ownOrg && (
        <Alert role="alert">{t('preview.organizationRequired')}</Alert>
      )}

      {ownOrg && (
        <Stack gap="xs">
          <Text size="sm" fw={500}>
            {t('preview.ownOrganization')}:{' '}
            {identity?.organization?.displayName ?? identity?.organization?.id}
          </Text>
          <Paper withBorder p="md" radius="md" shadow="xs">
            <Group align="end" wrap="wrap">
              <Select
                label={t('preview.deviceType')}
                searchable
                clearable
                value={selectedType ? typeId : null}
                onChange={onTypeChange}
                data={availableTypes.map((type) => ({
                  value: String(type.id),
                  label: type.displayName ?? String(type.id),
                }))}
                style={{ minWidth: 260, flex: 1 }}
                disabled={busy}
              />
              <Select
                label={t('preview.version')}
                placeholder={t('preview.selectVersion')}
                searchable
                clearable
                disabled={!selectedType || availableVersions.length === 0 || busy}
                value={selectedVersion ? versionId : null}
                onChange={onVersionChange}
                data={availableVersions.map((item) => ({
                  value: String(item.id),
                  label:
                    applicableSets.length > 1
                      ? `${item.setName} - Version ${item.versionNumber} (${item.status})`
                      : `Version ${item.versionNumber} (${item.status})`,
                }))}
                style={{ minWidth: 220, flex: 1 }}
              />
              <Button onClick={onStart} disabled={!typeId || busy}>
                {t(hasPreview ? 'preview.restart' : 'preview.start')}
              </Button>
            </Group>
          </Paper>
        </Stack>
      )}
    </Stack>
  );
}

export default PreviewHeader;
