import React from 'react';
import { Table, Badge, Button, Group, Text, Paper, Tooltip, Stack } from '@mantine/core';
import { ShieldExclamationIcon, ClockIcon } from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type { EscalationQueueItem, RiskLevel } from '../../../models/landing';

export interface EscalationsTableProps {
  escalations: EscalationQueueItem[];
  onReview: (item: EscalationQueueItem) => void;
  emptyMessage?: string;
}

export const EscalationsTable: React.FC<EscalationsTableProps> = ({
  escalations,
  onReview,
  emptyMessage,
}) => {
  const { t } = useTranslation();

  const severityColorMap: Record<RiskLevel, { color: string; variant: 'filled' | 'light' }> = {
    CRITICAL: { color: 'danger', variant: 'filled' },
    HIGH: { color: 'danger', variant: 'light' },
    MEDIUM: { color: 'warning', variant: 'light' },
    LOW: { color: 'secondary', variant: 'light' },
  };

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
              <Table.Th>{t('landing.queues.category', 'Category')}</Table.Th>
              <Table.Th>{t('landing.queues.reason', 'Escalation Reason')}</Table.Th>
              <Table.Th>{t('landing.queues.severity', 'Severity')}</Table.Th>
              <Table.Th>{t('landing.queues.operator', 'Operator')}</Table.Th>
              <Table.Th>Escalated at</Table.Th>
              <Table.Th>{t('landing.queues.elapsed', 'Elapsed')}</Table.Th>
              <Table.Th style={{ textAlign: 'right' }}>{t('landing.queues.actions', 'Actions')}</Table.Th>
            </Table.Tr>
          </Table.Thead>
          <Table.Tbody>
            {escalations.map((item) => {
              const sev = item.severity;
              const sevConfig = sev ? severityColorMap[sev] : { color: 'gray', variant: 'light' as const };

              return (
                <Table.Tr key={item.jobId}>
                  <Table.Td>
                    <Text fw={600} size="sm" ff="monospace" c="bright">
                      {item.jobId}
                    </Text>
                  </Table.Td>
                  <Table.Td>
                    <Text size="sm" fw={500}>
                      {item.deviceId}
                    </Text>
                    {(item.deviceTypeName || item.deviceTypeId != null) && (
                      <Text size="xs" c="dimmed">{item.deviceTypeName || String(item.deviceTypeId)}</Text>
                    )}
                  </Table.Td>
                  <Table.Td>
                    <Tooltip label={item.unuCategory || 'Unavailable'} withArrow>
                      <Badge variant="outline" color="gray" size="sm">
                        {item.unuCategoryName || item.deviceTypeName || '—'}
                      </Badge>
                    </Tooltip>
                  </Table.Td>
                  <Table.Td>
                    <Stack gap={2}>
                      <Text size="xs" fw={600} c="danger">
                        {item.escalationReason || '—'}
                      </Text>
                      {item.failedRuleId && (
                        <Text size="xs" c="dimmed" ff="monospace">
                          Rule: {item.failedRuleId}
                        </Text>
                      )}
                    </Stack>
                  </Table.Td>
                  <Table.Td>
                    <Badge color={sevConfig.color} variant={sevConfig.variant} size="sm">
                      {sev || '—'}
                    </Badge>
                  </Table.Td>
                  <Table.Td>
                    <Text size="xs" c="dimmed">
                      {item.assignedOperator}
                    </Text>
                  </Table.Td>
                  <Table.Td>
                    <Text size="xs">{item.escalatedAt || 'Unavailable'}</Text>
                  </Table.Td>
                  <Table.Td>
                    <Group gap={4} wrap="nowrap">
                      <ClockIcon width={14} height={14} style={{ color: 'var(--mantine-color-danger-4)' }} />
                      <Text size="xs" c="danger.6" fw={500}>
                        {item.elapsedMinutes != null ? `${item.elapsedMinutes}m` : '—'}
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
              );
            })}
          </Table.Tbody>
        </Table>
      </Table.ScrollContainer>
    </Paper>
  );
};

export default EscalationsTable;
