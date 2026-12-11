import React from 'react';
import { Table, Badge, Button, Code, Group, Text, Paper, Tooltip } from '@mantine/core';
import { PlayIcon, ArrowTopRightOnSquareIcon, ClockIcon } from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type { JobQueueItem, JobStatus } from '../../../models/landing';
import { sectionLabel, statusLabel } from '../../../models/job-display';

export interface ActiveJobsTableProps {
  jobs: JobQueueItem[];
  onResume: (job: JobQueueItem) => void;
  onViewDetails?: (job: JobQueueItem) => void;
  emptyMessage?: string;
}

export const ActiveJobsTable: React.FC<ActiveJobsTableProps> = ({
  jobs,
  onResume,
  onViewDetails,
  emptyMessage,
}) => {
  const { t } = useTranslation();

  const statusColorMap: Record<JobStatus, string> = {
    IN_PROGRESS: 'brand',
    SAFETY_STOP: 'warning',
    ON_HOLD: 'secondary',
    ESCALATED: 'danger',
    COMPLETED: 'teal',
    SCRAPPED: 'gray',
    REJECTED: 'gray',
    FAILED: 'danger',
    AWAITING_SUPERVISOR: 'secondary'
  };

  if (jobs.length === 0) {
    return (
      <Paper p="xl" withBorder radius="md" ta="center" bg="var(--mantine-color-default-hover)">
        <Text c="dimmed" size="sm">
          {emptyMessage || t('landing.queues.emptyActive', 'No active jobs in queue.')}
        </Text>
      </Paper>
    );
  }

  return (
    <Paper withBorder radius="md" style={{ overflow: 'hidden' }}>
      <Table.ScrollContainer minWidth={700}>
        <Table verticalSpacing="sm" horizontalSpacing="md" highlightOnHover>
          <Table.Thead bg="var(--mantine-color-default-hover)">
            <Table.Tr>
              <Table.Th>{t('landing.queues.jobId', 'Job ID')}</Table.Th>
              <Table.Th>{t('landing.queues.device', 'Device / Barcode')}</Table.Th>
              <Table.Th>{t('landing.queues.category', 'UNU Category')}</Table.Th>
              <Table.Th>{t('landing.queues.section', 'Current Section')}</Table.Th>
              <Table.Th>{t('landing.queues.status', 'Status')}</Table.Th>
              <Table.Th>{t('landing.queues.operator', 'Operator')}</Table.Th>
              <Table.Th>{t('landing.queues.elapsed', 'Elapsed')}</Table.Th>
              <Table.Th style={{ textAlign: 'right' }}>{t('landing.queues.actions', 'Actions')}</Table.Th>
            </Table.Tr>
          </Table.Thead>
          <Table.Tbody>
            {jobs.map((job) => (
              <Table.Tr key={job.jobId}>
                <Table.Td>
                  <Text fw={600} size="sm" ff="monospace" c="bright">
                    {job.jobId}
                  </Text>
                </Table.Td>
                <Table.Td>
                  <Text size="sm" fw={500}>
                    {job.deviceId}
                  </Text>
                  {(job.deviceTypeName || job.deviceTypeId != null) && (
                    <Text size="xs" c="dimmed">{job.deviceTypeName || String(job.deviceTypeId)}</Text>
                  )}
                </Table.Td>
                <Table.Td>
                  <Tooltip label={job.unuCategory || 'Unavailable'} withArrow>
                    <Badge variant="outline" color="gray" size="sm">
                      {job.unuCategoryName || job.deviceTypeName || '—'}
                    </Badge>
                  </Tooltip>
                </Table.Td>
                <Table.Td>
                  <Code fz="xs" c="dimmed">
                    {sectionLabel(job)}
                  </Code>
                </Table.Td>
                <Table.Td>
                  <Badge color={statusColorMap[job.status] || 'gray'} variant="light" size="sm">
                    {statusLabel(job.status)}
                  </Badge>
                </Table.Td>
                <Table.Td>
                  <Text size="xs" c="dimmed">
                    {job.assignedOperator}
                  </Text>
                </Table.Td>
                <Table.Td>
                  <Group gap={4} wrap="nowrap">
                    <ClockIcon width={14} height={14} style={{ color: 'var(--mantine-color-dimmed)' }} />
                    <Text size="xs" c="dimmed">
                      {job.elapsedMinutes != null ? `${job.elapsedMinutes}m` : '—'}
                    </Text>
                  </Group>
                </Table.Td>
                <Table.Td style={{ textAlign: 'right' }}>
                  <Group justify="flex-end" gap="xs">
                    {job.status === 'COMPLETED' || job.status === 'SCRAPPED' || job.status === 'REJECTED' ? (
                      <Button
                        variant="subtle"
                        size="sm"
                        mih={38}
                        color="gray"
                        rightSection={<ArrowTopRightOnSquareIcon width={14} height={14} />}
                        onClick={() => onViewDetails?.(job)}
                      >
                        {t('landing.queues.actionView', 'Details')}
                      </Button>
                    ) : (
                      <Button
                        variant="filled"
                        size="sm"
                        mih={38}
                        color="brand"
                        leftSection={<PlayIcon width={14} height={14} />}
                        onClick={() => onResume(job)}
                      >
                        {t('landing.queues.actionResume', 'Resume')}
                      </Button>
                    )}
                  </Group>
                </Table.Td>
              </Table.Tr>
            ))}
          </Table.Tbody>
        </Table>
      </Table.ScrollContainer>
    </Paper>
  );
};

export default ActiveJobsTable;
