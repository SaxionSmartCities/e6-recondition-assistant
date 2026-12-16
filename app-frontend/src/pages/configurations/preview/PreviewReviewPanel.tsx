import { useState } from 'react';
import { Button, Card, Group, Stack, Text, Textarea, Title } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { WorkflowPreviewEvent, WorkflowPreviewState } from '@api/model';

export interface PreviewReviewPanelProps {
  cursor: WorkflowPreviewState['cursor'];
  busy: boolean;
  onApply: (event: WorkflowPreviewEvent) => Promise<void>;
}

export function PreviewReviewPanel({ cursor, busy, onApply }: PreviewReviewPanelProps) {
  const { t } = useTranslation();
  const [justification, setJustification] = useState('');

  if (!cursor) return null;

  return (
    <Card withBorder shadow="sm" radius="md" p="md" mt="md">
      <Stack gap="sm">
        <Title order={3} size="h4">
          {t('preview.values.ESCALATED')}
        </Title>
        <Text size="sm" c="dimmed">
          This simulated job is escalated and awaiting review. Provide a justification and select an outcome.
        </Text>
        <Textarea
          label={t('preview.justification')}
          maxLength={4096}
          minRows={3}
          value={justification}
          onChange={(e) => setJustification(e.currentTarget.value)}
        />
        <Group wrap="wrap" gap="sm">
          {(['RESUME', 'REPAIR', 'SCRAP_DEVICE', 'TERMINATE'] as const).map((decision) => {
            const color =
              decision === 'RESUME'
                ? 'teal'
                : decision === 'REPAIR'
                  ? 'warning'
                  : 'danger';
            const variant = decision === 'TERMINATE' ? 'outline' : 'filled';

            return (
              <Button
                key={decision}
                color={color}
                variant={variant}
                disabled={busy || !justification.trim()}
                onClick={() =>
                  void onApply({
                    type: 'REVIEW',
                    cursor,
                    decision,
                    justification: justification.trim(),
                  })
                }
              >
                {t(`preview.values.${decision}`)}
              </Button>
            );
          })}
        </Group>
      </Stack>
    </Card>
  );
}

export default PreviewReviewPanel;
