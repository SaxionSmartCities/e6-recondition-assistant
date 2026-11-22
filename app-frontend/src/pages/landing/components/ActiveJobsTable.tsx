import React from 'react';
import { Table, Badge, Button, Group, Text, Paper, Tooltip } from '@mantine/core';
import { PlayIcon, ArrowTopRightOnSquareIcon, ClockIcon } from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import { JobQueueItem, JobStatus } from '@api/model';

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
    INTAKE: 'cyan',
    IN_PROGRESS: 'brand',
    SAFETY_GATE: 'warning',
    ESCALATED: 'danger',
    TECH_REVIEW: 'secondary',
    COMPLETED: 'teal',
    SCRAPPED: 'gray',
    FAILED: 'danger',
    INITIALIZING : 'cyan',
    AWAITING_SUPERVISOR: 'secondary'
  };

  if (jobs.length === 0) {
    return (
      <Paper p="xl" withBorder radius="md" className="text-center bg-slate-50/50 dark:bg-slate-900/50">
        <Text c="dimmed" size="sm">
          {emptyMessage || t('landing.queues.emptyActive', 'No active jobs in queue.')}
        </Text>
      </Paper>
    );
  }

  return (
    <Paper withBorder radius="md" className="overflow-hidden bg-white dark:bg-slate-900">
      <Table.ScrollContainer minWidth={700}>
        <Table verticalSpacing="sm" horizontalSpacing="md" highlightOnHover>
          <Table.Thead className="bg-slate-50 dark:bg-slate-800/80">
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
                  <Text fw={600} size="sm" className="font-mono text-slate-800 dark:text-slate-200">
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
                  <Text size="xs" c="dimmed" className="font-mono bg-slate-100 dark:bg-slate-800 px-2 py-0.5 rounded inline-block">
                    {job.currentSection}
                  </Text>
                </Table.Td>
                <Table.Td>
                  <Badge color={statusColorMap[job.status] || 'gray'} variant="light" size="sm">
                    {job.status?.replaceAll('_', ' ') || '—'}
                  </Badge>
                </Table.Td>
                <Table.Td>
                  <Text size="xs" c="dimmed">
                    {job.assignedOperator}
                  </Text>
                </Table.Td>
                <Table.Td>
                  <Group gap={4} wrap="nowrap">
                    <ClockIcon className="w-3.5 h-3.5 text-slate-400" />
                    <Text size="xs" c="dimmed">
                      {job.elapsedMinutes != null ? `${job.elapsedMinutes}m` : '—'}
                    </Text>
                  </Group>
                </Table.Td>
                <Table.Td style={{ textAlign: 'right' }}>
                  <Group justify="flex-end" gap="xs">
                    {job.status === 'COMPLETED' || job.status === 'SCRAPPED' ? (
                      <Button
                        variant="subtle"
                        size="xs"
                        color="gray"
                        rightSection={<ArrowTopRightOnSquareIcon className="w-3.5 h-3.5" />}
                        onClick={() => onViewDetails?.(job)}
                      >
                        {t('landing.queues.actionView', 'Details')}
                      </Button>
                    ) : (
                      <Button
                        variant="filled"
                        size="xs"
                        color={job.status === 'TECH_REVIEW' ? 'secondary' : 'brand'}
                        leftSection={<PlayIcon className="w-3.5 h-3.5" />}
                        onClick={() => onResume(job)}
                      >
                        {job.status === 'TECH_REVIEW'
                          ? t('landing.queues.actionDiagnose', 'Diagnose')
                          : t('landing.queues.actionResume', 'Resume')}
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
