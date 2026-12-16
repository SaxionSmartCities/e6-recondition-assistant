import React from 'react';
import { Badge, Button, Code, Group, Paper, Table, Text, Tooltip } from '@mantine/core';
import { ArrowTopRightOnSquareIcon, ClockIcon, PlayIcon } from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type { DeviceFamily, DeviceType, WorkflowDashboardJob } from '@api/model';
import {
  elapsedMinutes,
  familyLabel,
  formatElapsed,
  isClosed,
  sectionLabel,
  statusColor,
  statusLabel,
} from '../dashboard-job';

export interface JobTableRowProps {
  job: WorkflowDashboardJob;
  onResume: (job: WorkflowDashboardJob) => void;
  onViewDetails?: (job: WorkflowDashboardJob) => void;
  typeMap?: Map<number, DeviceType>;
  familyMap?: Map<number, DeviceFamily>;
}

export const JobTableRow: React.FC<JobTableRowProps> = ({
  job,
  onResume,
  onViewDetails,
  typeMap,
  familyMap,
}) => {
  const { t } = useTranslation();

  return (
    <Table.Tr key={job.jobId}>
      <Table.Td>
        <Text fw={600} size="sm" ff="monospace" c="bright">
          {job.jobId}
        </Text>
      </Table.Td>
      <Table.Td>
        <Text size="sm" fw={500}>
          {job.deviceIdentifier}
        </Text>
        {typeMap?.get(job.deviceTypeId)?.displayName && (
          <Text size="xs" c="dimmed">
            {typeMap.get(job.deviceTypeId)?.displayName}
          </Text>
        )}
        <Text size="xs" c="dimmed">
          {t('landing.queues.deviceType', 'Type {{id}}', { id: job.deviceTypeId })}
        </Text>
      </Table.Td>
      <Table.Td>
        <Tooltip label={t('landing.queues.categoryKey', 'UNU key')} withArrow>
          <Badge variant="outline" color="gray" size="sm">
            {familyLabel(job.deviceFamilyId)}
          </Badge>
        </Tooltip>
        {job.deviceFamilyId != null && familyMap?.get(job.deviceFamilyId)?.displayName && (
          <Text size="xs" c="dimmed" mt={2}>
            {familyMap.get(job.deviceFamilyId)?.displayName}
          </Text>
        )}
      </Table.Td>
      <Table.Td>
        <Code fz="xs" c="dimmed">
          {sectionLabel(job)}
        </Code>
      </Table.Td>
      <Table.Td>
        <Badge color={statusColor(job.status)} variant="light" size="sm">
          {statusLabel(job.status)}
        </Badge>
      </Table.Td>
      <Table.Td>
        <Text size="xs" c="dimmed">
          {job.operatorDisplayName || '—'}
        </Text>
      </Table.Td>
      <Table.Td>
        <Group gap={4} wrap="nowrap">
          <ClockIcon
            width={14}
            height={14}
            style={{ color: 'var(--mantine-color-dimmed)' }}
          />
          <Text size="xs" c="dimmed">
            {formatElapsed(elapsedMinutes(job))}
          </Text>
        </Group>
      </Table.Td>
      <Table.Td style={{ textAlign: 'right' }}>
        <Group justify="flex-end" gap="xs">
          {isClosed(job.status) ? (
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
  );
};

export interface ActiveJobsTableProps {
  jobs: WorkflowDashboardJob[];
  onResume: (job: WorkflowDashboardJob) => void;
  onViewDetails?: (job: WorkflowDashboardJob) => void;
  emptyMessage?: string;
  typeMap?: Map<number, DeviceType>;
  familyMap?: Map<number, DeviceFamily>;
}

export const ActiveJobsTable: React.FC<ActiveJobsTableProps> = ({
  jobs,
  onResume,
  onViewDetails,
  emptyMessage,
  typeMap,
  familyMap,
}) => {
  const { t } = useTranslation();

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
              <Table.Th style={{ textAlign: 'right' }}>
                {t('landing.queues.actions', 'Actions')}
              </Table.Th>
            </Table.Tr>
          </Table.Thead>
          <Table.Tbody>
            {jobs.map((job) => (
              <JobTableRow
                key={job.jobId}
                job={job}
                onResume={onResume}
                onViewDetails={onViewDetails}
                typeMap={typeMap}
                familyMap={familyMap}
              />
            ))}
          </Table.Tbody>
        </Table>
      </Table.ScrollContainer>
    </Paper>
  );
};

export default ActiveJobsTable;
