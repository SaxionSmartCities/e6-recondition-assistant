import { Button, Card, Group, Stack, Text } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { WorkflowPreviewEvent, WorkflowPreviewState } from '@api/model';

export interface PreviewLifecycleBarProps {
  cursor: WorkflowPreviewState['cursor'];
  busy: boolean;
  previous: boolean;
  onApply: (event: WorkflowPreviewEvent) => Promise<void>;
}

export function PreviewLifecycleBar({
  cursor,
  busy,
  previous,
  onApply,
}: PreviewLifecycleBarProps) {
  const { t } = useTranslation();

  if (!cursor) return null;

  return (
    <Card withBorder shadow="xs" radius="md" p="md" mt="md">
      <Stack gap="xs">
        <Text size="xs" fw={700} tt="uppercase" c="dimmed">
          Lifecycle Commands
        </Text>
        <Group gap="sm" wrap="wrap">
          <Button
            type="button"
            variant="default"
            disabled={busy || !previous}
            onClick={() => void onApply({ type: 'COMMAND', cursor, command: 'GO_BACK' })}
          >
            {t('preview.values.GO_BACK')}
          </Button>
          <Button
            type="button"
            variant="outline"
            color="brand"
            disabled={busy}
            onClick={() => void onApply({ type: 'COMMAND', cursor, command: 'TECH_REVIEW' })}
          >
            {t('preview.values.TECH_REVIEW')}
          </Button>
          <Button
            type="button"
            variant="outline"
            color="warning"
            disabled={busy}
            onClick={() => void onApply({ type: 'COMMAND', cursor, command: 'HOLD' })}
          >
            {t('preview.values.HOLD')}
          </Button>
        </Group>
      </Stack>
    </Card>
  );
}

export default PreviewLifecycleBar;
