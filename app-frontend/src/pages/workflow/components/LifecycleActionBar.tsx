import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Card, Group, Paper, Stack, Text, Textarea, Button } from '@mantine/core';
import type { WorkflowJobState } from '@api/model';
import type { WorkflowCommand } from '../../../services/workflow.service';
import tone from '../tone.module.css';

export interface LifecycleActionBarProps {
  state: WorkflowJobState;
  canGoBack: boolean;
  canHandover: boolean;
  canReview: boolean;
  busy: boolean;
  blocked: boolean;
  terminationJustification?: string;
  onTerminationJustificationChange?: (justification: string) => void;
  onCommand: (cmd: WorkflowCommand['command'], justification?: string) => Promise<void>;
}

export function LifecycleActionBar({
  state,
  canGoBack,
  canHandover,
  canReview,
  busy,
  blocked,
  terminationJustification: controlledTerminationJustification,
  onTerminationJustificationChange,
  onCommand,
}: LifecycleActionBarProps) {
  const { t } = useTranslation();
  const [isTerminatingOpen, setIsTerminatingOpen] = useState(false);
  const [internalTerminationJustification, setInternalTerminationJustification] = useState('');

  const terminationJustification =
    controlledTerminationJustification ?? internalTerminationJustification;

  const handleTerminationJustificationChange = (val: string) => {
    setInternalTerminationJustification(val);
    onTerminationJustificationChange?.(val);
  };

  const hasCursor = !!state.cursor?.occurrenceId && !!state.cursor.ruleId;
  const showInProgressActions = state.lifecycle === 'IN_PROGRESS';
  const showHoldResume = canHandover && ['IN_PROGRESS', 'ON_HOLD', 'REPAIRED'].includes(state.lifecycle);
  const showUndo = canReview && ['COMPLETED', 'SCRAPPED'].includes(state.lifecycle);
  const showTerminate =
    (canReview && ['IN_PROGRESS', 'ON_HOLD', 'ESCALATED', 'IN_REPAIR', 'REPAIRED', 'PENDING_EVIDENCE'].includes(state.lifecycle)) ||
    (canHandover && ['IN_PROGRESS', 'ON_HOLD', 'REPAIRED'].includes(state.lifecycle));

  const isTerminating = isTerminatingOpen || !!terminationJustification.trim();

  if (!showInProgressActions && !showHoldResume && !showUndo && !showTerminate) {
    return null;
  }

  return (
    <Card withBorder shadow="sm" radius="md" p="md" mb="md">
      <Stack gap="md">
        {showUndo && (
          <Text size="sm" c="dimmed">
            {t('lifecycleActions.undoInstruction')}
          </Text>
        )}

        <Group gap="sm" wrap="wrap">
          {showInProgressActions && (
            <>
              <Button
                type="button"
                variant="default"
                size="md"
                mih={48}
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
                mih={48}
                disabled={busy || blocked || !hasCursor}
                onClick={() => void onCommand('TECH_REVIEW')}
              >
                {t('workflow.requestReview')}
              </Button>
            </>
          )}

          {showHoldResume && (
            <Button
              type="button"
              variant="outline"
              size="md"
              mih={48}
              disabled={busy || blocked || !hasCursor}
              onClick={() => void onCommand(state.lifecycle === 'IN_PROGRESS' ? 'HOLD' : 'RESUME')}
            >
              {t(state.lifecycle === 'IN_PROGRESS' ? 'workflow.hold' : 'workflow.resume')}
            </Button>
          )}

          {showUndo && (
            <Button
              type="button"
              variant="light"
              color="warning"
              size="md"
              mih={48}
              disabled={busy || blocked || !hasCursor}
              onClick={() => void onCommand('UNDO')}
            >
              {t('lifecycleActions.undo')}
            </Button>
          )}

          {showTerminate && (
            <Button
              type="button"
              color="danger"
              variant={isTerminating ? 'filled' : 'outline'}
              size="md"
              mih={48}
              disabled={busy || blocked || !hasCursor}
              onClick={() => setIsTerminatingOpen((prev) => !prev)}
            >
              {t('lifecycleActions.terminate')}
            </Button>
          )}
        </Group>

        {showTerminate && isTerminating && (
          <Paper withBorder p="md" radius="md" className={tone.panel} mod={{ tone: 'danger' }}>
            <Stack gap="sm">
              <Text fw={600} size="sm">
                {t('lifecycleActions.terminationTitle', 'Termination Request')}
              </Text>
              <Textarea
                label={t('lifecycleActions.terminationJustification')}
                id="termination-justification"
                size="md"
                minRows={2}
                placeholder="Enter justification for terminating this workflow..."
                value={terminationJustification}
                onChange={(e) => handleTerminationJustificationChange(e.target.value)}
              />
              <Group gap="sm">
                <Button
                  type="button"
                  color="danger"
                  variant="filled"
                  size="md"
                  mih={48}
                  disabled={busy || blocked || !terminationJustification.trim() || !hasCursor}
                  onClick={async () => {
                    if (controlledTerminationJustification !== undefined) {
                      await onCommand('TERMINATE');
                    } else {
                      await onCommand('TERMINATE', terminationJustification);
                    }
                    setIsTerminatingOpen(false);
                    handleTerminationJustificationChange('');
                  }}
                >
                  {t('lifecycleActions.confirmTerminate', 'Confirm termination')}
                </Button>
                <Button
                  type="button"
                  variant="default"
                  size="md"
                  mih={48}
                  onClick={() => {
                    setIsTerminatingOpen(false);
                    handleTerminationJustificationChange('');
                  }}
                >
                  {t('cancel')}
                </Button>
              </Group>
            </Stack>
          </Paper>
        )}
      </Stack>
    </Card>
  );
}

export default LifecycleActionBar;
