import { useTranslation } from 'react-i18next';
import { Card, Stack } from '@mantine/core';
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
          <div>
            <h2 className="text-lg font-semibold text-slate-800 mb-2">{t('repair.history')}</h2>
            <ul className="list-disc pl-5 space-y-1">
              {state.history.map(
                (event, index) =>
                  event.repair && (
                    <li key={index}>
                      {t(`repair.values.${event.repair.decision}`)} — {event.repair.cursor.occurrenceId} /{' '}
                      {event.repair.cursor.ruleId} — {event.repair.issuer} / {event.repair.subject}:{' '}
                      {event.repair.justification}
                    </li>
                  )
              )}
            </ul>
          </div>
        )}
      </Stack>
    </Card>
  );
}

export default EvidenceAccordion;
