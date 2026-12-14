import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Accordion, Badge, Group, List, Stack, Text } from '@mantine/core';
import type { WorkflowJobState } from '@api/model';
import type { WorkflowPayload } from '../../../services/workflow.service';
import { EvidenceRequirements } from '../EvidenceRequirements';
import { EvidenceLinks } from '../EvidenceLinks';

export interface EvidenceAccordionProps {
  state: WorkflowJobState;
  disabled: boolean;
  disabledLinks: boolean;
  pendingResolution?: boolean;
  pendingCorrection?: boolean;
  onState: React.Dispatch<React.SetStateAction<WorkflowJobState | null>>;
  onPendingResolution: (pending: boolean) => void;
  onPendingCorrection: (pending: boolean) => void;
  onReload: () => void;
  payload?: WorkflowPayload | null;
}

export function EvidenceAccordion({
  state,
  disabled,
  disabledLinks,
  pendingResolution = false,
  pendingCorrection = false,
  onState,
  onPendingResolution,
  onPendingCorrection,
  onReload,
  payload,
}: EvidenceAccordionProps) {
  const { t } = useTranslation();
  const [userValue, setUserValue] = useState<string | null | undefined>(undefined);
  const [requirementsCount, setRequirementsCount] = useState(0);
  const [photosCount, setPhotosCount] = useState(0);

  const repairEvents = state.history.filter((event) => event.repair);
  const hasRepairHistory = repairEvents.length > 0;

  const [prevParams, setPrevParams] = useState({ jobId: state.jobId, revision: state.revision });
  if (prevParams.jobId !== state.jobId || prevParams.revision !== state.revision) {
    setPrevParams({ jobId: state.jobId, revision: state.revision });
    setRequirementsCount(0);
    setPhotosCount(0);
    setUserValue(undefined);
  }

  const autoValue =
    requirementsCount > 0 || pendingResolution
      ? 'requirements'
      : pendingCorrection
        ? 'history'
        : null;

  const activeValue = userValue !== undefined ? userValue : autoValue;

  return (
    <Accordion
      variant="separated"
      radius="md"
      value={activeValue}
      onChange={(val) => setUserValue(val)}
      defaultValue={null}
      mb="md"
    >
      <Accordion.Item value="requirements">
        <Accordion.Control>
          <Group justify="space-between" pr="sm">
            <Text fw={500} size="sm">{t('evidenceRequirements.title')}</Text>
            <Badge size="sm" variant="light" color={requirementsCount > 0 ? 'brand' : 'gray'}>
              {requirementsCount}
            </Badge>
          </Group>
        </Accordion.Control>
        <Accordion.Panel>
          <EvidenceRequirements
            state={state}
            disabled={disabled}
            onState={onState}
            onPending={onPendingResolution}
            onReload={onReload}
            onCountChange={setRequirementsCount}
          />
        </Accordion.Panel>
      </Accordion.Item>

      <Accordion.Item value="history">
        <Accordion.Control>
          <Group justify="space-between" pr="sm">
            <Text fw={500} size="sm">{t('photo.associated')}</Text>
            <Badge size="sm" variant="light" color={photosCount > 0 ? 'brand' : 'gray'}>
              {photosCount}
            </Badge>
          </Group>
        </Accordion.Control>
        <Accordion.Panel>
          <EvidenceLinks
            jobId={state.jobId}
            revision={state.revision}
            disabled={disabledLinks}
            onPending={onPendingCorrection}
            onState={onState}
            onReload={onReload}
            payload={payload}
            onCountChange={setPhotosCount}
          />
        </Accordion.Panel>
      </Accordion.Item>

      {hasRepairHistory && (
        <Accordion.Item value="repair-history">
          <Accordion.Control>
            <Group justify="space-between" pr="sm">
              <Text fw={500} size="sm">{t('repair.history')}</Text>
              <Badge size="sm" variant="light" color="gray">
                {repairEvents.length}
              </Badge>
            </Group>
          </Accordion.Control>
          <Accordion.Panel>
            <Stack gap="xs">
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
          </Accordion.Panel>
        </Accordion.Item>
      )}
    </Accordion>
  );
}

export default EvidenceAccordion;
