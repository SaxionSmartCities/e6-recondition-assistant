import React from 'react';
import { Badge, Button, Group, Paper, Stack, Table, Text, Tooltip } from '@mantine/core';
import { ClockIcon, ShieldExclamationIcon } from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type { DeviceFamily, DeviceType, WorkflowDashboardJob } from '@api/model';
import { elapsedMinutes, familyLabel, formatDateTime, formatElapsed } from '../dashboard-job';

export interface EscalationsTableProps {
  escalations: WorkflowDashboardJob[];
  onReview: (item: WorkflowDashboardJob) => void;
  emptyMessage?: string;
  typeMap?: Map<number, DeviceType>;
  familyMap?: Map<number, DeviceFamily>;
}

export const EscalationsTable: React.FC<EscalationsTableProps> = ({
  escalations,
  onReview,
  emptyMessage,
  typeMap,
  familyMap,
}) => {
  const { t } = useTranslation();

  if (escalations.length === 0) {
    return (
      <Paper p="xl" withBorder radius="md" ta="center" bg="var(--mantine-color-default-hover)">
        <Text c="dimmed" size="sm">
          {emptyMessage || t('landing.queues.emptyEscalations', 'No pending escalations. All clear.')}
        </Text>
      </Paper>
    );
  }

  return (
    <Paper withBorder radius="md" style={{ overflow: 'hidden' }}>
      <Table.ScrollContainer minWidth={750}>
        <Table verticalSpacing="sm" horizontalSpacing="md" highlightOnHover highlightOnHoverColor="var(--mantine-color-danger-light)">
          <Table.Thead bg="var(--mantine-color-danger-light)">
            <Table.Tr>
              <Table.Th>{t('landing.queues.jobId', 'Job ID')}</Table.Th>
              <Table.Th>{t('landing.queues.device', 'Device / Barcode')}</Table.Th>
              <Table.Th>{t('landing.queues.category', 'UNU Category')}</Table.Th>
              <Table.Th>{t('landing.queues.reason', 'Escalation Reason')}</Table.Th>
              <Table.Th>{t('landing.queues.operator', 'Operator')}</Table.Th>
              <Table.Th>{t('landing.queues.escalatedAt', 'Escalated at')}</Table.Th>
              <Table.Th>{t('landing.queues.elapsed', 'Elapsed')}</Table.Th>
              <Table.Th style={{ textAlign: 'right' }}>{t('landing.queues.actions', 'Actions')}</Table.Th>
            </Table.Tr>
          </Table.Thead>
          <Table.Tbody>
            {escalations.map((item) => (
              <Table.Tr key={item.jobId}>
                <Table.Td>
                  <Text fw={600} size="sm" ff="monospace" c="bright">
                    {item.jobId}
                  </Text>
                </Table.Td>
                <Table.Td>
                  <Text size="sm" fw={500}>
                    {item.deviceIdentifier}
                  </Text>
                  {typeMap?.get(item.deviceTypeId)?.displayName && (
                    <Text size="xs" c="dimmed">
                      {typeMap.get(item.deviceTypeId)?.displayName}
                    </Text>
                  )}
                  <Text size="xs" c="dimmed">
                    {t('landing.queues.deviceType', 'Type {{id}}', { id: item.deviceTypeId })}
                  </Text>
                </Table.Td>
                <Table.Td>
                  <Tooltip label={t('landing.queues.categoryKey', 'UNU key')} withArrow>
                    <Badge variant="outline" color="gray" size="sm">
                      {familyLabel(item.deviceFamilyId)}
                    </Badge>
                  </Tooltip>
                  {item.deviceFamilyId != null && familyMap?.get(item.deviceFamilyId)?.displayName && (
                    <Text size="xs" c="dimmed" mt={2}>
                      {familyMap.get(item.deviceFamilyId)?.displayName}
                    </Text>
                  )}
                </Table.Td>
                <Table.Td>
                  <Stack gap={2}>
                    <Text size="xs" fw={600} c="danger">
                      {item.escalation
                        ? t(`landing.queues.cause.${item.escalation.cause}`, item.escalation.cause)
                        : '—'}
                    </Text>
                    {(item.escalation?.ruleDisplayName || item.escalation?.ruleId) && (
                      <Text size="xs" c="dimmed">
                        {item.escalation.ruleDisplayName || item.escalation.ruleId}
                      </Text>
                    )}
                    {item.currentSectionName && (
                      <Text size="xs" c="dimmed">
                        {item.currentSectionName}
                      </Text>
                    )}
                  </Stack>
                </Table.Td>
                <Table.Td>
                  <Text size="xs" c="dimmed">
                    {item.operatorDisplayName || '—'}
                  </Text>
                </Table.Td>
                <Table.Td>
                  <Text size="xs">{formatDateTime(item.escalation?.escalatedAt)}</Text>
                </Table.Td>
                <Table.Td>
                  <Group gap={4} wrap="nowrap">
                    <ClockIcon width={14} height={14} style={{ color: 'var(--mantine-color-danger-4)' }} />
                    <Text size="xs" c="danger.6" fw={500}>
                      {formatElapsed(elapsedMinutes(item))}
                    </Text>
                  </Group>
                </Table.Td>
                <Table.Td style={{ textAlign: 'right' }}>
                  <Button
                    variant="filled"
                    size="sm"
                    mih={38}
                    color="danger"
                    leftSection={<ShieldExclamationIcon width={14} height={14} />}
                    onClick={() => onReview(item)}
                  >
                    {t('landing.queues.actionReview', 'Review & Resolve')}
                  </Button>
                </Table.Td>
              </Table.Tr>
            ))}
          </Table.Tbody>
        </Table>
      </Table.ScrollContainer>
    </Paper>
  );
};

export default EscalationsTable;
