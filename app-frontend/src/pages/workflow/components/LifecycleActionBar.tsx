import { useTranslation } from 'react-i18next';
import { Card, Group, Stack, Text, Textarea } from '@mantine/core';
import { Button } from './WorkflowButton';
import type { WorkflowJobState } from '@api/model';
import type { WorkflowCommand } from '../../../services/workflow.service';

export interface LifecycleActionBarProps {
  state: WorkflowJobState;
  canGoBack: boolean;
  canHandover: boolean;
  canReview: boolean;
  busy: boolean;
  blocked: boolean;
  terminationJustification: string;
  onTerminationJustificationChange: (justification: string) => void;
  onCommand: (cmd: WorkflowCommand['command'], justification?: string) => Promise<void>;
}

export function LifecycleActionBar({
  state,
  canGoBack,
  canHandover,
  canReview,
  busy,
  blocked,
  terminationJustification,
  onTerminationJustificationChange,
  onCommand,
}: LifecycleActionBarProps) {
  const { t } = useTranslation();

  const hasCursor = !!state.cursor?.occurrenceId && !!state.cursor.ruleId;
  const showInProgressActions = state.lifecycle === 'IN_PROGRESS';
  const showHoldResume = canHandover && ['IN_PROGRESS', 'ON_HOLD', 'REPAIRED'].includes(state.lifecycle);
  const showUndo = canReview && ['COMPLETED', 'SCRAPPED'].includes(state.lifecycle);
  const showTerminate =
    (canReview && ['IN_PROGRESS', 'ON_HOLD', 'ESCALATED', 'IN_REPAIR', 'REPAIRED', 'PENDING_EVIDENCE'].includes(state.lifecycle)) ||
    (canHandover && ['IN_PROGRESS', 'ON_HOLD', 'REPAIRED'].includes(state.lifecycle));

  return (
    <Card withBorder shadow="sm" radius="md" p="md" mb="md">
      <Stack gap="md">
        {showInProgressActions && (
          <Group gap="md" grow>
            <Button
              type="button"
              variant="default"
              size="md"
              className="min-h-[48px]"
              disabled={busy || blocked || !canGoBack}
              onClick={() => void onCommand('GO_BACK')}
            >
              {t('goBack')}
            </Button>
            <Button
              type="button"
              variant="outline"
              color="brand"
              size="md"
              className="min-h-[48px]"
              disabled={busy || blocked || !hasCursor}
              onClick={() => void onCommand('TECH_REVIEW')}
            >
              {t('workflow.requestReview')}
            </Button>
          </Group>
        )}

        {showHoldResume && (
          <div>
            <Button
              type="button"
              variant="outline"
              size="md"
              className="min-h-[48px] w-full sm:w-auto"
              disabled={busy || blocked || !hasCursor}
              onClick={() => void onCommand(state.lifecycle === 'IN_PROGRESS' ? 'HOLD' : 'RESUME')}
            >
              {t(state.lifecycle === 'IN_PROGRESS' ? 'workflow.hold' : 'workflow.resume')}
            </Button>
          </div>
        )}

        {showUndo && (
          <Stack gap="xs">
            <Text size="sm" c="dimmed">
              {t('lifecycleActions.undoInstruction')}
            </Text>
            <div>
              <Button
                type="button"
                variant="light"
                color="warning"
                size="md"
                className="min-h-[48px] w-full sm:w-auto"
                disabled={busy || blocked || !hasCursor}
                onClick={() => void onCommand('UNDO')}
              >
                {t('lifecycleActions.undo')}
              </Button>
            </div>
          </Stack>
        )}

        {showTerminate && (
          <Stack gap="xs">
            <Textarea
              label={t('lifecycleActions.terminationJustification')}
              id="termination-justification"
              size="md"
              minRows={2}
              value={terminationJustification}
              onChange={(e) => onTerminationJustificationChange(e.target.value)}
            />
            <div>
              <Button
                type="button"
                color="danger"
                variant="filled"
                size="md"
                className="min-h-[48px] w-full sm:w-auto"
                disabled={busy || blocked || !terminationJustification.trim() || !hasCursor}
                onClick={() => void onCommand('TERMINATE')}
              >
                {t('lifecycleActions.terminate')}
              </Button>
            </div>
          </Stack>
        )}
      </Stack>
    </Card>
  );
}

export default LifecycleActionBar;
