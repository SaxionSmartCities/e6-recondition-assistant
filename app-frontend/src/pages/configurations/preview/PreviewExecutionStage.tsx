import { Alert, Badge, Button, Card, Group, Paper, Stack, Text, ThemeIcon, Title } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type {
  WorkflowPreviewCreated,
  WorkflowPreviewEvent,
  WorkflowPreviewState,
} from '@api/model';
import { PreviewAnswerTiles } from './PreviewAnswerTiles';
import { PreviewLifecycleBar } from './PreviewLifecycleBar';
import { PreviewReviewPanel } from './PreviewReviewPanel';
import { PreviewRepairPanel } from './PreviewRepairPanel';

export interface PreviewExecutionStageProps {
  preview: WorkflowPreviewCreated;
  state: WorkflowPreviewState;
  section?: WorkflowPreviewCreated['snapshot']['sections'][number];
  rule?: WorkflowPreviewCreated['snapshot']['sections'][number]['rules'][number];
  cursor?: WorkflowPreviewState['cursor'] | null;
  previous: boolean;
  busy: boolean;
  onApply: (event: WorkflowPreviewEvent) => Promise<void>;
}

export function PreviewExecutionStage({
  preview: _preview,
  state,
  section,
  rule,
  cursor,
  previous,
  busy,
  onApply,
}: PreviewExecutionStageProps) {
  const { t } = useTranslation();

  const isTerminal = ['COMPLETED', 'SCRAPPED', 'TERMINATED', 'FAILED'].includes(state.status);

  return (
    <Stack gap="md">
      {/* Physical Handling Instructions Banner */}
      {state.handlingInstructions && (
        <Alert color="orange" title={t('preview.handlingInstructions')}>
          {state.handlingInstructions}
        </Alert>
      )}

      {/* Active Rule Workspace Card */}
      {section && rule && (
        <Card withBorder radius="md" p="xl" shadow="sm">
          <Stack gap="md">
            <Group justify="space-between" align="flex-start" wrap="wrap">
              <div>
                <Text size="xs" fw={700} tt="uppercase" c="brand" style={{ letterSpacing: '0.05em' }}>
                  {t('preview.section')}: {section.displayName} (
                  {t(`preview.values.${section.phase}`, { defaultValue: section.phase })})
                </Text>
                <Title order={2} size="h3" fw={600} mt={4}>
                  {t('preview.currentRule')}: {rule.displayName}
                </Title>
              </div>
              <Group gap="xs">
                <Badge color="blue" variant="light" size="md">
                  {t('preview.ruleType')}:{' '}
                  {t(`preview.values.${rule.type}`, { defaultValue: rule.type })}
                </Badge>
                {rule.scrapOnFailure && (
                  <Badge color="red" variant="light" size="md">
                    Direct Scrap
                  </Badge>
                )}
              </Group>
            </Group>

            {rule.instructions && (
              <Text size="sm" c="dimmed">
                {rule.instructions}
              </Text>
            )}

            {rule.handlingInstructions && !state.handlingInstructions && (
              <Paper withBorder p="xs" radius="sm" style={{ backgroundColor: 'var(--mantine-color-orange-0)', borderColor: 'var(--mantine-color-orange-3)' }}>
                <Text c="orange" fw={500} size="sm">
                  {t('preview.handlingInstructions')}: {rule.handlingInstructions}
                </Text>
              </Paper>
            )}

            {rule.scrapOnFailure && (
              <Text c="dimmed" size="sm">
                {t('preview.directScrapNotice')}
              </Text>
            )}

            {/* Answer and Action Controls for IN_PROGRESS */}
            {cursor && state.status === 'IN_PROGRESS' && (
              <Stack gap="md" mt="xs">
                <PreviewAnswerTiles
                  rule={rule}
                  cursor={cursor}
                  busy={busy}
                  onApply={onApply}
                />
                <PreviewLifecycleBar
                  cursor={cursor}
                  busy={busy}
                  previous={previous}
                  onApply={onApply}
                />
              </Stack>
            )}
          </Stack>
        </Card>
      )}

      {/* State-specific Resolution Panels */}
      {cursor && state.status === 'ON_HOLD' && (
        <Card withBorder radius="md" p="md" shadow="sm">
          <Stack gap="sm">
            <Group justify="space-between" align="center">
              <div>
                <Title order={3} size="h4">
                  {t('preview.values.ON_HOLD')}
                </Title>
                <Text size="sm" c="dimmed">
                  The workflow simulation is currently paused. Resume to continue.
                </Text>
              </div>
              <Badge color="orange" size="lg">
                On Hold
              </Badge>
            </Group>
            <Group>
              <Button
                color="warning"
                disabled={busy}
                onClick={() => void onApply({ type: 'COMMAND', cursor, command: 'RESUME' })}
              >
                {t('preview.values.RESUME')}
              </Button>
            </Group>
          </Stack>
        </Card>
      )}

      {cursor && state.status === 'ESCALATED' && (
        <PreviewReviewPanel
          key={`${cursor.occurrenceId}:${cursor.ruleId}`}
          cursor={cursor}
          busy={busy}
          onApply={onApply}
        />
      )}

      {cursor && state.status === 'IN_REPAIR' && (
        <PreviewRepairPanel
          key={`${cursor.occurrenceId}:${cursor.ruleId}`}
          cursor={cursor}
          busy={busy}
          onApply={onApply}
        />
      )}

      {cursor && state.status === 'REPAIRED' && (
        <Card withBorder radius="md" p="md" shadow="sm">
          <Stack gap="sm">
            <Group justify="space-between" align="center">
              <div>
                <Title order={3} size="h4">
                  {t('preview.values.REPAIRED')}
                </Title>
                <Text size="sm" c="dimmed">
                  Repair actions simulated. You may now resume the workflow.
                </Text>
              </div>
              <Badge color="teal" size="lg">
                Repaired
              </Badge>
            </Group>
            <Group>
              <Button
                color="teal"
                disabled={busy}
                onClick={() => void onApply({ type: 'COMMAND', cursor, command: 'RESUME' })}
              >
                {t('preview.resumeWorkflow')}
              </Button>
            </Group>
          </Stack>
        </Card>
      )}

      {cursor && state.status === 'PENDING_EVIDENCE' && (
        <Card withBorder radius="md" p="md" shadow="sm">
          <Stack gap="xs">
            <Title order={3}>{t('preview.evidenceTitle')}</Title>
            <Text size="sm" c="dimmed">
              Simulate capturing mandatory photos or waiving photographic evidence requirements.
            </Text>
            <Group mt="xs">
              <Button
                color="brand"
                disabled={busy}
                onClick={() =>
                  void onApply({ type: 'RESOLVE_EVIDENCE', cursor, evidenceAction: 'ATTACH' })
                }
              >
                {t('preview.simulateAttach')}
              </Button>
              <Button
                variant="outline"
                color="warning"
                disabled={busy}
                onClick={() =>
                  void onApply({ type: 'RESOLVE_EVIDENCE', cursor, evidenceAction: 'WAIVE' })
                }
              >
                {t('preview.simulateWaive')}
              </Button>
            </Group>
          </Stack>
        </Card>
      )}

      {/* Terminal State Banner */}
      {isTerminal && !cursor && (
        <Card withBorder radius="md" p="xl" shadow="sm">
          <Stack align="center" gap="md" py="lg">
            <ThemeIcon
              size={56}
              radius="xl"
              color={state.status === 'COMPLETED' ? 'teal' : 'red'}
              variant="light"
            >
              {state.status === 'COMPLETED' ? '✓' : '✕'}
            </ThemeIcon>
            <Stack align="center" gap={4}>
              <Title order={3} size="h3">
                {state.status === 'COMPLETED'
                  ? 'Workflow Simulation Completed'
                  : state.status === 'SCRAPPED'
                    ? 'Device Scrapped in Simulation'
                    : `Simulation Ended: ${state.status}`}
              </Title>
              <Text size="sm" c="dimmed" ta="center">
                All rules have been processed or a terminal outcome was reached. You can restart the preview with other answers.
              </Text>
            </Stack>
          </Stack>
        </Card>
      )}
    </Stack>
  );
}

export default PreviewExecutionStage;
