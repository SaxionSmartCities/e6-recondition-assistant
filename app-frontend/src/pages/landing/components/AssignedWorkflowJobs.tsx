import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Alert,
  Badge,
  Button,
  Group,
  Paper,
  Skeleton,
  Stack,
  Text,
  ThemeIcon,
  Title,
  Tooltip,
} from '@mantine/core';
import {
  ArrowPathIcon,
  ChevronLeftIcon,
  ChevronRightIcon,
  ClipboardDocumentListIcon,
  ExclamationCircleIcon,
} from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router-dom';
import axios from 'axios';
import type { DeviceFamily, DeviceType, WorkflowDashboardJob } from '@api/model';
import { useAuth } from '../../../context/useAuth';
import type OidcUser from '../../../models/oidc-user';
import { workflowService } from '../../../services/workflow.service';
import { deviceTypesService } from '../../../services/device-types.service';
import { deviceFamiliesService } from '../../../services/device-families.service';
import ActiveJobsTable from './ActiveJobsTable';

const PAGE_SIZE = 25;

export interface AssignedWorkflowJobsProps {
  jobs?: WorkflowDashboardJob[];
  loading?: boolean;
  onRefresh?: () => void;
  onResume?: (job: WorkflowDashboardJob) => void;
  onViewDetails?: (job: WorkflowDashboardJob) => void;
  typeMap?: Map<number, DeviceType>;
  familyMap?: Map<number, DeviceFamily>;
  deviceTypes?: DeviceType[];
  deviceFamilies?: DeviceFamily[];
}

export function isJobAssignedToUser(
  job: WorkflowDashboardJob,
  user: OidcUser | null | undefined,
): boolean {
  if (!user || !job.operatorDisplayName) return false;
  const operator = job.operatorDisplayName.trim().toLowerCase();
  const userName = user.name?.trim().toLowerCase();
  const userEmail = user.email?.trim().toLowerCase();
  return Boolean(
    (userName && operator === userName) ||
    (userEmail && operator === userEmail),
  );
}

export function sortJobsDescending(jobs: WorkflowDashboardJob[]): WorkflowDashboardJob[] {
  return [...jobs].sort((a, b) => {
    const timeA = Date.parse(a.createdAt);
    const timeB = Date.parse(b.createdAt);
    if (!Number.isNaN(timeA) && !Number.isNaN(timeB) && timeA !== timeB) {
      return timeB - timeA;
    }
    return b.jobId - a.jobId;
  });
}

export default function AssignedWorkflowJobs({
  jobs: propJobs,
  loading: propLoading,
  onRefresh: propOnRefresh,
  onResume,
  onViewDetails,
  typeMap: propTypeMap,
  familyMap: propFamilyMap,
  deviceTypes: propDeviceTypes,
  deviceFamilies: propDeviceFamilies,
}: AssignedWorkflowJobsProps = {}) {
  const { t } = useTranslation();
  const { user } = useAuth();
  const navigate = useNavigate();

  const [fetchedJobs, setFetchedJobs] = useState<WorkflowDashboardJob[] | null>(null);
  const [error, setError] = useState<'unavailable' | 'denied' | 'error' | null>(null);
  const [attempt, setAttempt] = useState(0);
  const [page, setPage] = useState(0);

  // Fetch device types and families if not passed as maps
  const [fetchedTypes, setFetchedTypes] = useState<DeviceType[]>([]);
  const [fetchedFamilies, setFetchedFamilies] = useState<DeviceFamily[]>([]);

  useEffect(() => {
    if (propTypeMap && propFamilyMap) return;
    if (propDeviceTypes && propDeviceFamilies) return;
    let active = true;
    Promise.all([
      propDeviceTypes ? Promise.resolve(propDeviceTypes) : deviceTypesService.searchDeviceTypes(),
      propDeviceFamilies
        ? Promise.resolve(propDeviceFamilies)
        : deviceFamiliesService.searchDeviceFamilies(),
    ])
      .then(([types, families]) => {
        if (active) {
          if (!propDeviceTypes) setFetchedTypes(types ?? []);
          if (!propDeviceFamilies) setFetchedFamilies(families ?? []);
        }
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [propTypeMap, propFamilyMap, propDeviceTypes, propDeviceFamilies]);

  const deviceTypes = propDeviceTypes ?? fetchedTypes;
  const deviceFamilies = propDeviceFamilies ?? fetchedFamilies;

  const typeMap = useMemo(
    () =>
      propTypeMap ??
      new Map<number, DeviceType>(
        deviceTypes
          .filter((item): item is DeviceType & { id: number } => item.id != null)
          .map((item) => [item.id, item]),
      ),
    [propTypeMap, deviceTypes],
  );

  const familyMap = useMemo(
    () =>
      propFamilyMap ??
      new Map<number, DeviceFamily>(
        deviceFamilies
          .filter((item): item is DeviceFamily & { id: number } => item.id != null)
          .map((item) => [item.id, item]),
      ),
    [propFamilyMap, deviceFamilies],
  );

  useEffect(() => {
    if (propJobs != null) return;
    let active = true;
    Promise.all([
      workflowService.getActiveJobs(),
      workflowService.getRecentCompleted(),
      workflowService.getEscalations(),
    ])
      .then(([activeList, completedList, escList]) => {
        if (!active) return;
        const map = new Map<number, WorkflowDashboardJob>();
        for (const job of [...activeList, ...escList, ...completedList]) {
          map.set(job.jobId, job);
        }
        setFetchedJobs(Array.from(map.values()));
      })
      .catch((err: unknown) => {
        if (!active) return;
        const status = axios.isAxiosError(err) ? err.response?.status : undefined;
        setError(status === 404 ? 'unavailable' : status === 403 ? 'denied' : 'error');
      });
    return () => {
      active = false;
    };
  }, [propJobs, attempt]);

  const handleRefresh = useCallback(() => {
    if (propOnRefresh) {
      propOnRefresh();
    } else {
      setFetchedJobs(null);
      setError(null);
      setAttempt((val) => val + 1);
    }
  }, [propOnRefresh]);

  const handleResume = useCallback(
    (job: WorkflowDashboardJob) => {
      if (onResume) {
        onResume(job);
      } else {
        navigate(`/workflow-jobs/${job.jobId}`);
      }
    },
    [onResume, navigate],
  );

  const handleViewDetails = useCallback(
    (job: WorkflowDashboardJob) => {
      if (onViewDetails) {
        onViewDetails(job);
      } else {
        navigate(`/workflow-jobs/${job.jobId}`);
      }
    },
    [onViewDetails, navigate],
  );

  const rawJobs = propJobs ?? fetchedJobs;
  const assignedJobs = useMemo(() => {
    if (!rawJobs) return null;
    const filtered = rawJobs.filter((job) => isJobAssignedToUser(job, user));
    return sortJobsDescending(filtered);
  }, [rawJobs, user]);

  const isLoading = propLoading ?? (!error && assignedJobs === null);

  const paginatedJobs = useMemo(() => {
    if (!assignedJobs) return [];
    const start = page * PAGE_SIZE;
    return assignedJobs.slice(start, start + PAGE_SIZE);
  }, [assignedJobs, page]);

  return (
    <Paper withBorder p="md" radius="md" shadow="xs">
      <Stack gap="md">
        <Group justify="space-between" align="center" wrap="wrap" gap="xs">
          <Group gap="xs" align="center">
            <ThemeIcon color="brand" variant="light" size="lg" radius="md">
              <ClipboardDocumentListIcon width={20} height={20} />
            </ThemeIcon>
            <div>
              <Title order={4} fz="md" fw={700}>
                {t('assignedWorkflows.title', 'My assigned workflow jobs')}
              </Title>
              <Text size="xs" c="dimmed">
                {t(
                  'assignedWorkflows.subtitle',
                  'Jobs currently assigned to you for execution and review',
                )}
              </Text>
            </div>
          </Group>
          <Group gap="xs">
            {assignedJobs && assignedJobs.length > 0 && (
              <Badge variant="light" color="brand" size="sm">
                {t('assignedWorkflows.countBadge', '{{count}} jobs', { count: assignedJobs.length })}
              </Badge>
            )}
            <Tooltip label={t('assignedWorkflows.refresh', 'Refresh')} withArrow>
              <Button
                variant="subtle"
                color="gray"
                size="xs"
                onClick={handleRefresh}
                loading={isLoading}
                leftSection={<ArrowPathIcon width={14} height={14} />}
                aria-label={t('assignedWorkflows.refresh', 'Refresh')}
              >
                {t('assignedWorkflows.refresh', 'Refresh')}
              </Button>
            </Tooltip>
          </Group>
        </Group>

        {error && (
          <Alert
            icon={<ExclamationCircleIcon width={18} height={18} />}
            color="red"
            radius="md"
            role="alert"
          >
            <Group justify="space-between" align="center" wrap="wrap" gap="xs">
              <Text size="sm">{t(`assignedWorkflows.${error}`)}</Text>
              <Button size="xs" color="red" variant="filled" onClick={handleRefresh}>
                {t('assignedWorkflows.retry', 'Retry')}
              </Button>
            </Group>
          </Alert>
        )}

        {isLoading && (
          <Stack gap="xs">
            <Text size="xs" c="dimmed">
              {t('assignedWorkflows.loading', 'Loading assigned workflow jobs...')}
            </Text>
            <Skeleton height={40} radius="sm" />
            <Skeleton height={40} radius="sm" />
            <Skeleton height={40} radius="sm" />
          </Stack>
        )}

        {!isLoading && !error && assignedJobs && (
          <>
            <ActiveJobsTable
              jobs={paginatedJobs}
              onResume={handleResume}
              onViewDetails={handleViewDetails}
              emptyMessage={t('assignedWorkflows.empty', 'No assigned workflow jobs.')}
              typeMap={typeMap}
              familyMap={familyMap}
            />

            {assignedJobs.length > PAGE_SIZE && (
              <Group justify="space-between" align="center" wrap="wrap" gap="sm">
                <Text size="xs" c="dimmed">
                  {t('assignedWorkflows.pageInfo', 'Showing {{start}}–{{end}} of {{total}}', {
                    start: page * PAGE_SIZE + 1,
                    end: Math.min((page + 1) * PAGE_SIZE, assignedJobs.length),
                    total: assignedJobs.length,
                  })}
                </Text>
                <Group gap="xs">
                  <Button
                    variant="default"
                    size="xs"
                    disabled={page === 0}
                    leftSection={<ChevronLeftIcon width={14} height={14} />}
                    onClick={() => setPage((p) => Math.max(0, p - 1))}
                  >
                    {t('assignedWorkflows.previous', 'Previous')}
                  </Button>
                  <Button
                    variant="default"
                    size="xs"
                    disabled={(page + 1) * PAGE_SIZE >= assignedJobs.length}
                    rightSection={<ChevronRightIcon width={14} height={14} />}
                    onClick={() => setPage((p) => p + 1)}
                  >
                    {t('assignedWorkflows.next', 'Next')}
                  </Button>
                </Group>
              </Group>
            )}
          </>
        )}
      </Stack>
    </Paper>
  );
}
