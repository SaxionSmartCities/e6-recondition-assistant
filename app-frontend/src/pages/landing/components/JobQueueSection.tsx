import React, { useState, useMemo, useEffect } from 'react';
import { Tabs, TextInput, Group, Badge, Stack, Paper, Text } from '@mantine/core';
import {
  MagnifyingGlassIcon,
  PlayCircleIcon,
  ShieldExclamationIcon,
  CheckBadgeIcon,
  WrenchScrewdriverIcon,
} from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type { DeviceFamily, DeviceType, WorkflowDashboardJob } from '@api/model';
import type { RolePerspective } from '../role-perspective';
import { isTechReviewJob, matchesSearch } from '../dashboard-job';
import { useDebouncedSearch } from '../../../hooks/useDebouncedSearch';
import { deviceTypesService } from '../../../services/device-types.service';
import { deviceFamiliesService } from '../../../services/device-families.service';
import ActiveJobsTable from './ActiveJobsTable';
import EscalationsTable from './EscalationsTable';

export interface JobQueueSectionProps {
  activeJobs: WorkflowDashboardJob[];
  escalations: WorkflowDashboardJob[];
  completedJobs: WorkflowDashboardJob[];
  techReviewJobs?: WorkflowDashboardJob[];
  currentPerspective: RolePerspective;
  onResumeJob: (job: WorkflowDashboardJob) => void;
  onReviewEscalation: (item: WorkflowDashboardJob) => void;
  onViewJobDetails?: (job: WorkflowDashboardJob) => void;
  activeTab?: string;
  onTabChange?: (tab: string) => void;
  deviceTypes?: DeviceType[];
  deviceFamilies?: DeviceFamily[];
}

export const JobQueueSection: React.FC<JobQueueSectionProps> = ({
  activeJobs,
  escalations,
  completedJobs,
  techReviewJobs: propTechReviewJobs,
  currentPerspective,
  onResumeJob,
  onReviewEscalation,
  onViewJobDetails,
  activeTab: controlledActiveTab,
  onTabChange: controlledOnTabChange,
  deviceTypes: propDeviceTypes,
  deviceFamilies: propDeviceFamilies,
}) => {
  const { t } = useTranslation();

  const defaultTab = useMemo(() => {
    if (currentPerspective === 'SUPERVISOR' && escalations.length > 0) {
      return 'escalations';
    }
    return 'active';
  }, [currentPerspective, escalations.length]);

  const [internalTab, setInternalTab] = useState<string>(defaultTab);
  const {
    input: searchQuery,
    effectiveSearch,
    handleChange: setSearchQuery,
  } = useDebouncedSearch('', { delay: 250, minChars: 2 });

  const currentTab = controlledActiveTab !== undefined ? controlledActiveTab : internalTab;

  const handleTabChange = (val: string | null) => {
    const nextTab = val || 'active';
    if (controlledOnTabChange) {
      controlledOnTabChange(nextTab);
    } else {
      setInternalTab(nextTab);
    }
  };

  const [fetchedTypes, setFetchedTypes] = useState<DeviceType[]>([]);
  const [fetchedFamilies, setFetchedFamilies] = useState<DeviceFamily[]>([]);

  useEffect(() => {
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
  }, [propDeviceTypes, propDeviceFamilies]);

  const deviceTypes = propDeviceTypes ?? fetchedTypes;
  const deviceFamilies = propDeviceFamilies ?? fetchedFamilies;

  const typeMap = useMemo(
    () =>
      new Map<number, DeviceType>(
        deviceTypes
          .filter((t): t is DeviceType & { id: number } => t.id != null)
          .map((t) => [t.id, t]),
      ),
    [deviceTypes],
  );

  const familyMap = useMemo(
    () =>
      new Map<number, DeviceFamily>(
        deviceFamilies
          .filter((f): f is DeviceFamily & { id: number } => f.id != null)
          .map((f) => [f.id, f]),
      ),
    [deviceFamilies],
  );

  const techReviewJobs = useMemo(() => {
    if (propTechReviewJobs) {
      return propTechReviewJobs;
    }
    const combined = [...activeJobs, ...escalations];
    const seen = new Set<number>();
    const result: WorkflowDashboardJob[] = [];
    for (const job of combined) {
      if (!seen.has(job.jobId)) {
        seen.add(job.jobId);
        if (isTechReviewJob(job)) {
          result.push(job);
        }
      }
    }
    return result;
  }, [propTechReviewJobs, activeJobs, escalations]);

  // Filter queues based on search query
  const filteredActiveJobs = useMemo(
    () =>
      activeJobs.filter((job) =>
        matchesSearch(
          job,
          effectiveSearch,
          typeMap.get(job.deviceTypeId)?.displayName,
          job.deviceFamilyId != null ? familyMap.get(job.deviceFamilyId)?.displayName : null,
        ),
      ),
    [activeJobs, effectiveSearch, typeMap, familyMap],
  );
  const filteredEscalations = useMemo(
    () =>
      escalations.filter((job) =>
        matchesSearch(
          job,
          effectiveSearch,
          typeMap.get(job.deviceTypeId)?.displayName,
          job.deviceFamilyId != null ? familyMap.get(job.deviceFamilyId)?.displayName : null,
        ),
      ),
    [escalations, effectiveSearch, typeMap, familyMap],
  );
  const filteredTechReviewJobs = useMemo(
    () =>
      techReviewJobs.filter((job) =>
        matchesSearch(
          job,
          effectiveSearch,
          typeMap.get(job.deviceTypeId)?.displayName,
          job.deviceFamilyId != null ? familyMap.get(job.deviceFamilyId)?.displayName : null,
        ),
      ),
    [techReviewJobs, effectiveSearch, typeMap, familyMap],
  );
  const filteredCompletedJobs = useMemo(
    () =>
      completedJobs.filter((job) =>
        matchesSearch(
          job,
          effectiveSearch,
          typeMap.get(job.deviceTypeId)?.displayName,
          job.deviceFamilyId != null ? familyMap.get(job.deviceFamilyId)?.displayName : null,
        ),
      ),
    [completedJobs, effectiveSearch, typeMap, familyMap],
  );

  const normalizedCurrentTab = currentTab === 'techQueue' ? 'techReview' : currentTab;

  return (
    <Paper withBorder p="md" radius="md" shadow="xs">
      <Stack gap="md">
        <Group justify="space-between" align="center" wrap="wrap" gap="sm">
          <TextInput
            placeholder={t(
              'landing.queues.searchPlaceholder',
              'Search by Job ID, Device Barcode, or UNU Category...',
            )}
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.currentTarget.value)}
            leftSection={
              <MagnifyingGlassIcon
                width={16}
                height={16}
                style={{ color: 'var(--mantine-color-dimmed)' }}
              />
            }
            size="sm"
            radius="md"
            w={{ base: '100%', sm: 320 }}
          />
        </Group>

        <Tabs
          value={normalizedCurrentTab}
          onChange={handleTabChange}
          color="brand"
          variant="pills"
          radius="md"
        >
          <Tabs.List pb="xs" style={{ gap: 8 }}>
            <Tabs.Tab
              value="active"
              leftSection={<PlayCircleIcon width={16} height={16} />}
              rightSection={
                <Badge
                  size="xs"
                  variant={normalizedCurrentTab === 'active' ? 'filled' : 'light'}
                  color="brand"
                >
                  {filteredActiveJobs.length}
                </Badge>
              }
            >
              {t('landing.queues.tabActive')}
            </Tabs.Tab>

            <Tabs.Tab
              value="escalations"
              leftSection={<ShieldExclamationIcon width={16} height={16} />}
              rightSection={
                <Badge
                  size="xs"
                  variant={normalizedCurrentTab === 'escalations' ? 'filled' : 'light'}
                  color="danger"
                >
                  {filteredEscalations.length}
                </Badge>
              }
            >
              {t('landing.queues.tabEscalations')}
            </Tabs.Tab>

            <Tabs.Tab
              value="techReview"
              leftSection={<WrenchScrewdriverIcon width={16} height={16} />}
              rightSection={
                <Badge
                  size="xs"
                  variant={normalizedCurrentTab === 'techReview' ? 'filled' : 'light'}
                  color="secondary"
                >
                  {filteredTechReviewJobs.length}
                </Badge>
              }
            >
              {t('landing.queues.tabTechReview', 'Technical Review')}
            </Tabs.Tab>

            <Tabs.Tab
              value="completed"
              leftSection={<CheckBadgeIcon width={16} height={16} />}
              rightSection={
                <Badge
                  size="xs"
                  variant={normalizedCurrentTab === 'completed' ? 'filled' : 'light'}
                  color="teal"
                >
                  {filteredCompletedJobs.length}
                </Badge>
              }
            >
              {t('landing.queues.tabCompleted')}
            </Tabs.Tab>
          </Tabs.List>

          <Tabs.Panel value="active" pt="xs">
            <Text size="xs" c="dimmed" mb="xs">
              {t(
                'landing.queues.firstPageNotice',
                'First 25 jobs in this live queue; search filters only these jobs.',
              )}
            </Text>
            <ActiveJobsTable
              jobs={filteredActiveJobs}
              onResume={onResumeJob}
              onViewDetails={onViewJobDetails}
              emptyMessage={t('landing.queues.emptyActive', 'No active jobs in queue.')}
              typeMap={typeMap}
              familyMap={familyMap}
            />
          </Tabs.Panel>

          <Tabs.Panel value="escalations" pt="xs">
            <Text size="xs" c="dimmed" mb="xs">
              {t(
                'landing.queues.firstPageNotice',
                'First 25 jobs in this live queue; search filters only these jobs.',
              )}
            </Text>
            <EscalationsTable
              escalations={filteredEscalations}
              onReview={onReviewEscalation}
              emptyMessage={t(
                'landing.queues.emptyEscalations',
                'No pending escalations. All clear.',
              )}
              typeMap={typeMap}
              familyMap={familyMap}
            />
          </Tabs.Panel>

          <Tabs.Panel value="techReview" pt="xs">
            <Text size="xs" c="dimmed" mb="xs">
              {t(
                'landing.queues.firstPageNotice',
                'First 25 jobs in this live queue; search filters only these jobs.',
              )}
            </Text>
            <ActiveJobsTable
              jobs={filteredTechReviewJobs}
              onResume={onResumeJob}
              onViewDetails={onViewJobDetails}
              emptyMessage={t(
                'landing.queues.emptyTechReview',
                'No jobs requiring technical review or repair.',
              )}
              typeMap={typeMap}
              familyMap={familyMap}
            />
          </Tabs.Panel>

          <Tabs.Panel value="completed" pt="xs">
            <Text size="xs" c="dimmed" mb="xs">
              {t(
                'landing.queues.firstPageNotice',
                'First 25 jobs in this live queue; search filters only these jobs.',
              )}
            </Text>
            <ActiveJobsTable
              jobs={filteredCompletedJobs}
              onResume={onResumeJob}
              onViewDetails={onViewJobDetails}
              emptyMessage={t('landing.queues.emptyCompleted', 'No completed jobs recorded.')}
              typeMap={typeMap}
              familyMap={familyMap}
            />
          </Tabs.Panel>
        </Tabs>
      </Stack>
    </Paper>
  );
};

export default JobQueueSection;
