import { useTranslation } from 'react-i18next';
import { Link } from 'react-router-dom';
import {
  Badge,
  Button,
  Card,
  Group,
  Paper,
  SimpleGrid,
  Stack,
  Text,
  ThemeIcon,
  Title,
} from '@mantine/core';
import {
  CheckCircleIcon,
  ClipboardDocumentListIcon,
  ExclamationTriangleIcon,
  PlusIcon,
  TrashIcon,
  XCircleIcon,
} from '@heroicons/react/24/outline';
import type { WorkflowJobState } from '@api/model';

export interface WorkflowCompletionCardProps {
  state: WorkflowJobState;
}

export function WorkflowCompletionCard({ state }: WorkflowCompletionCardProps) {
  const { t } = useTranslation();

  if (!['COMPLETED', 'SCRAPPED', 'TERMINATED', 'FAILED'].includes(state.lifecycle)) {
    return null;
  }

  let outcomeColor = 'slate';
  let OutcomeIcon = CheckCircleIcon;
  let outcomeTitle = t('workflow.completionTitle', 'Device Reconditioning Complete');
  let outcomeDescription = t(
    'workflow.completionDescription',
    'This device has successfully completed all required workflow sections and quality checks.',
  );

  switch (state.lifecycle) {
    case 'COMPLETED':
      outcomeColor = 'green';
      OutcomeIcon = CheckCircleIcon;
      outcomeTitle = t('workflow.completionTitle', 'Device Reconditioning Complete');
      outcomeDescription = t(
        'workflow.completionDescription',
        'This device has successfully completed all required workflow sections and quality checks.',
      );
      break;
    case 'SCRAPPED':
      outcomeColor = 'slate';
      OutcomeIcon = TrashIcon;
      outcomeTitle = t('workflow.scrappedTitle', 'Device Scrapped');
      outcomeDescription = t(
        'workflow.scrappedDescription',
        'This device was marked as scrapped for material recycling or parts harvesting.',
      );
      break;
    case 'TERMINATED':
      outcomeColor = 'danger';
      OutcomeIcon = ExclamationTriangleIcon;
      outcomeTitle = t('workflow.terminatedTitle', 'Workflow Terminated');
      outcomeDescription = t(
        'workflow.terminatedDescription',
        'This workflow was terminated before completion.',
      );
      break;
    case 'FAILED':
      outcomeColor = 'danger';
      OutcomeIcon = XCircleIcon;
      outcomeTitle = t('workflow.failedTitle', 'Workflow Failed');
      outcomeDescription = t(
        'workflow.failedDescription',
        'The workflow could not be completed due to rule failure or hard-stop.',
      );
      break;
  }

  const lastJustificationEvent = [...state.history]
    .reverse()
    .find((e) => e.review?.justification || e.repair?.justification);
  const justificationText =
    lastJustificationEvent?.review?.justification ||
    lastJustificationEvent?.repair?.justification;

  return (
    <Card withBorder shadow="sm" radius="md" p="xl" mb="md" data-testid="workflow-completion-card">
      <Stack align="center" gap="md" ta="center" py="md">
        <ThemeIcon size={64} radius="xl" color={outcomeColor} variant="light">
          <OutcomeIcon style={{ width: 36, height: 36 }} />
        </ThemeIcon>

        <Stack gap={4}>
          <Title order={2} size="h3">
            {outcomeTitle}
          </Title>
          <Text size="sm" c="dimmed" maw={600}>
            {outcomeDescription}
          </Text>
        </Stack>

        <SimpleGrid cols={{ base: 1, sm: 3 }} spacing="md" w="100%" my="xs">
          <Paper withBorder p="sm" radius="md">
            <Text size="xs" c="dimmed">
              {t('assignedWorkflows.jobId', 'Job ID')}
            </Text>
            <Text fw={600}>Job {state.jobId}</Text>
          </Paper>
          <Paper withBorder p="sm" radius="md">
            <Text size="xs" c="dimmed">
              {t('workflow.finalStatus', 'Final Status')}
            </Text>
            <Badge color={outcomeColor} variant="light" size="md">
              {state.lifecycle}
            </Badge>
          </Paper>
          <Paper withBorder p="sm" radius="md">
            <Text size="xs" c="dimmed">
              {t('assignedWorkflows.status', 'Audit Events')}
            </Text>
            <Text fw={600}>
              {t('workflow.recordedEvents', {
                count: state.history.length,
                defaultValue: `${state.history.length} events recorded`,
              })}
            </Text>
          </Paper>
        </SimpleGrid>

        {justificationText && (
          <Paper withBorder p="sm" radius="md" bg="var(--mantine-color-default-hover)" w="100%" ta="left">
            <Text size="xs" fw={600} c="dimmed" mb={2}>
              {t('workflow.justification', 'Termination / scrap justification:')}
            </Text>
            <Text size="sm">{justificationText}</Text>
          </Paper>
        )}

        <Group justify="center" gap="md" mt="sm" w="100%">
          <Button
            component={Link}
            to="/workflow-jobs"
            size="lg"
            color="brand"
            mih={48}
            leftSection={<PlusIcon style={{ width: 18, height: 18 }} />}
          >
            {t('workflow.intakeNext', 'Intake Next Device')}
          </Button>
          <Button
            component={Link}
            to="/"
            size="lg"
            variant="default"
            mih={48}
            leftSection={<ClipboardDocumentListIcon style={{ width: 18, height: 18 }} />}
          >
            {t('workflow.returnToJobs', 'Back to Job Queue')}
          </Button>
        </Group>
      </Stack>
    </Card>
  );
}

export default WorkflowCompletionCard;
