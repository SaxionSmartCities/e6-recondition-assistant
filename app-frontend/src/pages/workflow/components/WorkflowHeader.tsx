import { Badge, Card, Group } from '@mantine/core';
import type { WorkflowJobState } from '@api/model';
import { Button } from './WorkflowButton';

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
        <div>
          <p className="text-lg font-bold text-slate-900">Job {jobId}</p>
          {state && (
            <Group gap="xs" align="center" mt={4}>
              <p className="text-sm text-slate-600 font-medium">Status: {state.lifecycle}</p>
              <Badge color={getStatusColor(state.lifecycle)} variant="light" size="sm">
                {state.lifecycle}
              </Badge>
            </Group>
          )}
        </div>

        <Button
          type="button"
          variant="light"
          size="sm"
          className="min-h-[44px]"
          disabled={busy}
          onClick={onReload}
        >
          Reload workflow
        </Button>
      </Group>
      {busy && <p role="status" className="mt-2 text-sm text-slate-500">Loading…</p>}
    </Card>
  );
}

export default WorkflowHeader;
