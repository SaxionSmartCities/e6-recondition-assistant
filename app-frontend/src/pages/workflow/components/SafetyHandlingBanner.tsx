import { useTranslation } from 'react-i18next';
import { Alert, List, Paper, Stack, Text } from '@mantine/core';
import type { WorkflowJobState } from '@api/model';
import { hasInstruction } from '../workflowStorage';
import tone from '../tone.module.css';

export interface SafetyHandlingBannerProps {
  jobId: number;
  state: WorkflowJobState;
  urgent: boolean;
  technicians: { jobId: number; status: 'loading' | 'loaded' | 'error'; names: string[] } | null;
}

export function SafetyHandlingBanner({ jobId, state, urgent, technicians }: SafetyHandlingBannerProps) {
  const { t } = useTranslation();

  const isStopped = state.lifecycle !== 'IN_PROGRESS' && state.lifecycle !== 'ON_HOLD';
  const instruction = hasInstruction(state.lifecycle)
    ? !['REPAIRED', 'FAILED', 'TERMINATED'].includes(state.lifecycle) && state.statusInstruction?.trim()
      ? state.statusInstruction
      : t(`workflowPresentation.statusInstruction.${state.lifecycle}`)
    : null;

  return (
    <Stack gap="sm" mb="md">
      {isStopped && <Text role="status">Workflow stopped: {state.lifecycle}.</Text>}

      {instruction && <Text>{instruction}</Text>}

      {state.handlingInstructions && (
        <Alert color="danger" variant="light" title={`${t('workflow.handlingInstructions', 'Handling Instructions')}:`}>
          <Text fw={500} className={tone.text} mod={{ tone: 'danger' }}>{state.handlingInstructions}</Text>
        </Alert>
      )}

      {state.lifecycle === 'ESCALATED' && state.safetyEscalationPriority && (
        <Text fw={500} className={tone.text} mod={{ tone: 'warning' }}>
          {t('workflow.safetyPriority')}: {t(`workflow.priority.${state.safetyEscalationPriority}`)}
        </Text>
      )}

      {state.lifecycle === 'ESCALATED' && state.escalationPriority && (
        <Paper withBorder p="sm" className={tone.panel} mod={{ tone: 'warning' }}>
          <Text fw={600}>
            {t('workflow.escalationPriority')}: {t(`workflow.priority.${state.escalationPriority}`)}
          </Text>
          <Text size="sm">
            {t(state.escalationPriority === 'URGENT' ? 'workflow.urgentGuidance' : 'workflow.reviewGuidance')}
          </Text>
        </Paper>
      )}

      {urgent && (
        <Paper withBorder p="sm" className={tone.panel} mod={{ tone: 'danger' }}>
          <Stack gap={4}>
            <Text fw={600}>{t('workflowPresentation.technicians')}</Text>
            {(!technicians || technicians.jobId !== jobId || technicians.status === 'loading') && (
              <Text role="status">{t('workflowPresentation.techniciansLoading')}</Text>
            )}
            {technicians?.jobId === jobId && technicians.status === 'error' && (
              <Text role="alert">{t('workflowPresentation.techniciansError')}</Text>
            )}
            {technicians?.jobId === jobId && technicians.status === 'loaded' && (
              technicians.names.length ? (
                <List withPadding>
                  {technicians.names.map((name) => (
                    <List.Item key={name}>{name}</List.Item>
                  ))}
                </List>
              ) : (
                <Text>{t('workflowPresentation.techniciansEmpty')}</Text>
              )
            )}
          </Stack>
        </Paper>
      )}
    </Stack>
  );
}

export default SafetyHandlingBanner;
