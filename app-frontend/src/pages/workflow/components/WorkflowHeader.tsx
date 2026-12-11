import { Badge, Button, Card, Group, Stack, Text } from '@mantine/core';
import type { WorkflowJobState } from '@api/model';

export interface WorkflowHeaderProps {
  jobId: number;
  state: WorkflowJobState | null;
  busy: boolean;
  onReload: () => void;
}

function getStatusColor(status?: string): string {
  switch (status) {
    case 'IN_PROGRESS':
      return 'brand';
    case 'COMPLETED':
      return 'green';
    case 'ON_HOLD':
    case 'IN_REPAIR':
      return 'warning';
    case 'ESCALATED':
    case 'FAILED':
    case 'TERMINATED':
      return 'danger';
    case 'SCRAPPED':
    default:
      return 'slate';
  }
}

export function WorkflowHeader({ jobId, state, busy, onReload }: WorkflowHeaderProps) {
  return (
    <Card withBorder shadow="sm" radius="md" p="md" mb="md">
      <Group justify="space-between" align="center" wrap="wrap">
        <Stack gap={4}>
          <Text size="lg" fw={700} c="slate.9">Job {jobId}</Text>
          {state && (
            <Group gap="xs" align="center">
              <Text size="sm" fw={500} c="slate.6">Status: {state.lifecycle}</Text>
              <Badge color={getStatusColor(state.lifecycle)} variant="light" size="sm">
                {state.lifecycle}
              </Badge>
            </Group>
          )}
        </Stack>

        <Button
          type="button"
          variant="light"
          size="sm"
          mih={44}
          disabled={busy}
          onClick={onReload}
        >
          Reload workflow
        </Button>
      </Group>
      {busy && <Text role="status" size="sm" c="dimmed" mt="xs">Loading…</Text>}
    </Card>
  );
}

export default WorkflowHeader;
