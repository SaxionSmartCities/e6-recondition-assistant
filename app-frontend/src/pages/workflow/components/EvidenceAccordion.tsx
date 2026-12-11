import { useTranslation } from 'react-i18next';
import { Card, List, Stack, Title } from '@mantine/core';
import type { WorkflowJobState } from '@api/model';
import { EvidenceRequirements } from '../EvidenceRequirements';
import { EvidenceLinks } from '../EvidenceLinks';

export interface EvidenceAccordionProps {
  state: WorkflowJobState;
  disabled: boolean;
  disabledLinks: boolean;
  onState: React.Dispatch<React.SetStateAction<WorkflowJobState | null>>;
  onPendingResolution: (pending: boolean) => void;
  onPendingCorrection: (pending: boolean) => void;
  onReload: () => void;
}

export function EvidenceAccordion({
  state,
  disabled,
  disabledLinks,
  onState,
  onPendingResolution,
  onPendingCorrection,
  onReload,
}: EvidenceAccordionProps) {
  const { t } = useTranslation();
  const hasRepairHistory = state.history.some((event) => event.repair);

  return (
    <Card withBorder shadow="sm" radius="md" p="md" mb="md">
      <Stack gap="md">
        <EvidenceRequirements
          state={state}
          disabled={disabled}
          onState={onState}
          onPending={onPendingResolution}
          onReload={onReload}
        />

        <EvidenceLinks
          jobId={state.jobId}
          revision={state.revision}
          disabled={disabledLinks}
          onPending={onPendingCorrection}
          onState={onState}
          onReload={onReload}
        />

        {hasRepairHistory && (
          <Stack gap="xs">
            <Title order={2} size="h4" c="slate.8">{t('repair.history')}</Title>
            <List spacing={4} withPadding>
              {state.history.map(
                (event) =>
                  event.repair && (
                    <List.Item key={event.id}>
                      {t(`repair.values.${event.repair.decision}`)} — {event.repair.cursor.occurrenceId} /{' '}
                      {event.repair.cursor.ruleId} — {event.repair.issuer} / {event.repair.subject}:{' '}
                      {event.repair.justification}
                    </List.Item>
                  )
              )}
            </List>
          </Stack>
        )}
      </Stack>
    </Card>
  );
}

export default EvidenceAccordion;
