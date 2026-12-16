import { useState } from 'react';
import { Button, Card, Group, Stack, Text, Textarea, Title } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { WorkflowPreviewEvent, WorkflowPreviewState } from '@api/model';

export interface PreviewRepairPanelProps {
  cursor: WorkflowPreviewState['cursor'];
  busy: boolean;
  onApply: (event: WorkflowPreviewEvent) => Promise<void>;
}

export function PreviewRepairPanel({ cursor, busy, onApply }: PreviewRepairPanelProps) {
  const { t } = useTranslation();
  const [justification, setJustification] = useState('');

  if (!cursor) return null;

  return (
    <Card withBorder shadow="sm" radius="md" p="md" mt="md">
      <Stack gap="xs">
        <Title order={3}>{t('preview.repairTitle')}</Title>
        <Text size="sm" c="dimmed">
          This simulated device is in repair. Enter the repair details and select an action to resolve repair.
        </Text>
        <Textarea
          label={t('preview.repairJustification')}
          maxLength={4096}
          minRows={3}
          value={justification}
          onChange={(e) => setJustification(e.currentTarget.value)}
        />
        <Group wrap="wrap" gap="sm">
          <Button
            color="teal"
            disabled={busy || !justification.trim()}
            onClick={() =>
              void onApply({
                type: 'REPAIR_DECISION',
                cursor,
                repairDecision: 'REPAIR_DONE',
                justification: justification.trim(),
              })
            }
          >
            {t('preview.repairDone')}
          </Button>
          <Button
            color="warning"
            variant="outline"
            disabled={busy || !justification.trim()}
            onClick={() =>
              void onApply({
                type: 'REPAIR_DECISION',
                cursor,
                repairDecision: 'HOLD',
                justification: justification.trim(),
              })
            }
          >
            {t('preview.repairHold')}
          </Button>
          <Button
            color="red"
            disabled={busy || !justification.trim()}
            onClick={() =>
              void onApply({
                type: 'REPAIR_DECISION',
                cursor,
                repairDecision: 'SCRAP_DEVICE',
                justification: justification.trim(),
              })
            }
          >
            {t('preview.repairScrap')}
          </Button>
        </Group>
      </Stack>
    </Card>
  );
}

export default PreviewRepairPanel;
