import { useState } from 'react';
import { Button, Group, Select, Stack, Text, TextInput } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { ConfigurationVersionRead } from '@api/model';

export interface CreateDraftSectionProps {
  versions: ConfigurationVersionRead[];
  disabled: boolean;
  onCreate: (
    source: string | null,
    statusInstructions: Record<string, string>,
  ) => Promise<void>;
}

export function CreateDraftSection({ versions, disabled, onCreate }: CreateDraftSectionProps) {
  const { t } = useTranslation();
  const [source, setSource] = useState<string | null>(null);
  const [showInstructions, setShowInstructions] = useState(false);
  const [instructions, setInstructions] = useState<Record<string, string>>({
    ON_HOLD: '',
    ESCALATED: '',
    IN_REPAIR: '',
    COMPLETED: '',
    SCRAPPED: '',
  });
  const [saving, setSaving] = useState(false);

  const handleCreate = async () => {
    setSaving(true);
    const activeInstructions = Object.fromEntries(
      Object.entries(instructions).filter(([_, v]) => v.trim()),
    );
    try {
      await onCreate(source, activeInstructions);
    } finally {
      setSaving(false);
    }
  };

  return (
    <Stack gap="xs">
      <Group align="end">
        <Select
          label={t('configuration.copy')}
          clearable
          value={source}
          onChange={setSource}
          data={versions.map((v) => ({
            value: String(v.id),
            label: `#${v.versionNumber} — ${v.status}`,
          }))}
        />
        <Button
          variant="subtle"
          size="sm"
          onClick={() => setShowInstructions((prev) => !prev)}
        >
          {t('configuration.statusInstructions')} {showInstructions ? '▲' : '▼'}
        </Button>
        <Button disabled={disabled} loading={saving} onClick={() => void handleCreate()}>
          {t('configuration.createDraft')}
        </Button>
      </Group>
      {showInstructions && (
        <Stack
          gap="xs"
          p="xs"
          style={{
            border: '1px solid var(--mantine-color-gray-3)',
            borderRadius: 'var(--mantine-radius-sm)',
          }}
        >
          <Text fw={600}>{t('configuration.statusInstructions')}</Text>
          {['ON_HOLD', 'ESCALATED', 'IN_REPAIR', 'COMPLETED', 'SCRAPPED'].map((status) => (
            <TextInput
              key={status}
              label={t('configuration.statusInstruction', { status })}
              value={instructions[status] ?? ''}
              onChange={(e) =>
                setInstructions((prev) => ({ ...prev, [status]: e.currentTarget.value }))
              }
            />
          ))}
        </Stack>
      )}
    </Stack>
  );
}
