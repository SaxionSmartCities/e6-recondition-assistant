import React, { useState, useMemo } from 'react';
import { Tabs, TextInput, Group, Badge, Stack, Paper, Text } from '@mantine/core';
import {
  MagnifyingGlassIcon,
  PlayCircleIcon,
  ShieldExclamationIcon,
  CheckBadgeIcon,
} from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type { WorkflowDashboardJob } from '@api/model';
import type { RolePerspective } from '../role-perspective';
import { matchesSearch } from '../dashboard-job';
import { useDebouncedSearch } from '../../../hooks/useDebouncedSearch';
import ActiveJobsTable from './ActiveJobsTable';
import EscalationsTable from './EscalationsTable';

export interface JobQueueSectionProps {
  activeJobs: WorkflowDashboardJob[];
  escalations: WorkflowDashboardJob[];
  completedJobs: WorkflowDashboardJob[];
  currentPerspective: RolePerspective;
  onResumeJob: (job: WorkflowDashboardJob) => void;
  onReviewEscalation: (item: WorkflowDashboardJob) => void;
  onViewJobDetails?: (job: WorkflowDashboardJob) => void;
  activeTab?: string;
  onTabChange?: (tab: string) => void;
}

export const JobQueueSection: React.FC<JobQueueSectionProps> = ({
  activeJobs,
  escalations,
  completedJobs,
  currentPerspective,
  onResumeJob,
  onReviewEscalation,
  onViewJobDetails,
  activeTab: controlledActiveTab,
  onTabChange: controlledOnTabChange,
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

  // Filter queues based on search query
  const filteredActiveJobs = useMemo(
    () => activeJobs.filter((job) => matchesSearch(job, effectiveSearch)),
    [activeJobs, effectiveSearch],
  );
  const filteredEscalations = useMemo(
    () => escalations.filter((job) => matchesSearch(job, effectiveSearch)),
    [escalations, effectiveSearch],
  );
  const filteredCompletedJobs = useMemo(
    () => completedJobs.filter((job) => matchesSearch(job, effectiveSearch)),
    [completedJobs, effectiveSearch],
  );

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
            leftSection={<MagnifyingGlassIcon width={16} height={16} style={{ color: 'var(--mantine-color-dimmed)' }} />}
            size="sm"
            radius="md"
            w={{ base: '100%', sm: 320 }}
          />
        </Group>

        <Tabs value={currentTab} onChange={handleTabChange} color="brand" variant="pills" radius="md">
          <Tabs.List pb="xs" style={{ gap: 8 }}>
            <Tabs.Tab
              value="active"
              leftSection={<PlayCircleIcon width={16} height={16} />}
              rightSection={
                <Badge size="xs" variant={currentTab === 'active' ? 'filled' : 'light'} color="brand">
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
                  variant={currentTab === 'escalations' ? 'filled' : 'light'}
                  color="danger"
                >
                  {filteredEscalations.length}
                </Badge>
              }
            >
              {t('landing.queues.tabEscalations')}
            </Tabs.Tab>

            <Tabs.Tab
              value="completed"
              leftSection={<CheckBadgeIcon width={16} height={16} />}
              rightSection={
                <Badge size="xs" variant={currentTab === 'completed' ? 'filled' : 'light'} color="teal">
                  {filteredCompletedJobs.length}
                </Badge>
              }
            >
              {t('landing.queues.tabCompleted')}
            </Tabs.Tab>
          </Tabs.List>

          <Tabs.Panel value="active" pt="xs">
            <Text size="xs" c="dimmed" mb="xs">{t('landing.queues.firstPageNotice', 'First 25 jobs in this live queue; search filters only these jobs.')}</Text>
            <ActiveJobsTable
              jobs={filteredActiveJobs}
              onResume={onResumeJob}
              onViewDetails={onViewJobDetails}
              emptyMessage={t('landing.queues.emptyActive', 'No active jobs in queue.')}
            />
          </Tabs.Panel>

          <Tabs.Panel value="escalations" pt="xs">
            <Text size="xs" c="dimmed" mb="xs">{t('landing.queues.firstPageNotice', 'First 25 jobs in this live queue; search filters only these jobs.')}</Text>
            <EscalationsTable
              escalations={filteredEscalations}
              onReview={onReviewEscalation}
              emptyMessage={t('landing.queues.emptyEscalations', 'No pending escalations. All clear.')}
            />
          </Tabs.Panel>

          <Tabs.Panel value="completed" pt="xs">
            <Text size="xs" c="dimmed" mb="xs">{t('landing.queues.firstPageNotice', 'First 25 jobs in this live queue; search filters only these jobs.')}</Text>
            <ActiveJobsTable
              jobs={filteredCompletedJobs}
              onResume={onResumeJob}
              onViewDetails={onViewJobDetails}
              emptyMessage={t('landing.queues.emptyCompleted', 'No completed jobs recorded.')}
            />
          </Tabs.Panel>
        </Tabs>
      </Stack>
    </Paper>
  );
};

export default JobQueueSection;
