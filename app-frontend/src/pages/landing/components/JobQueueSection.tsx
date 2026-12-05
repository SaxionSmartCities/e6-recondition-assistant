import React, { useState, useMemo } from 'react';
import { Tabs, TextInput, Group, Badge, Stack, Paper, Text } from '@mantine/core';
import {
  MagnifyingGlassIcon,
  PlayCircleIcon,
  ShieldExclamationIcon,
  CheckBadgeIcon,
} from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type {
  RolePerspective,
} from '../../../models/landing';
import ActiveJobsTable from './ActiveJobsTable';
import EscalationsTable from './EscalationsTable';
import type { EscalationQueueItem, JobQueueItem } from '../../../models/landing';

export interface JobQueueSectionProps {
  activeJobs: JobQueueItem[];
  escalations: EscalationQueueItem[];
  completedJobs: JobQueueItem[];
  currentPerspective: RolePerspective;
  onResumeJob: (job: JobQueueItem) => void;
  onReviewEscalation: (item: EscalationQueueItem) => void;
  onViewJobDetails?: (job: JobQueueItem) => void;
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
  const [searchQuery, setSearchQuery] = useState('');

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
  const filteredActiveJobs = useMemo(() => {
    if (!searchQuery.trim()) return activeJobs;
    const q = searchQuery.toLowerCase();
    return activeJobs.filter(
      (j) =>
        j.jobId.toLowerCase().includes(q) ||
        j.deviceId?.toLowerCase().includes(q) ||
        j.deviceTypeName?.toLowerCase().includes(q) ||
        j.unuCategoryName?.toLowerCase().includes(q) ||
        j.currentSectionKey?.toLowerCase().includes(q) ||
        j.currentSection?.toLowerCase().includes(q) ||
        j.assignedOperator?.toLowerCase().includes(q),
    );
  }, [activeJobs, searchQuery]);

  const filteredEscalations = useMemo(() => {
    if (!searchQuery.trim()) return escalations;
    const q = searchQuery.toLowerCase();
    return escalations.filter(
      (e) =>
        e.jobId.toLowerCase().includes(q) ||
        e.deviceId?.toLowerCase().includes(q) ||
        e.deviceTypeName?.toLowerCase().includes(q) ||
        e.unuCategoryName?.toLowerCase().includes(q) ||
        e.escalationReason?.toLowerCase().includes(q) ||
        e.assignedOperator?.toLowerCase().includes(q),
    );
  }, [escalations, searchQuery]);

  const filteredCompletedJobs = useMemo(() => {
    if (!searchQuery.trim()) return completedJobs;
    const q = searchQuery.toLowerCase();
    return completedJobs.filter(
      (j) =>
        j.jobId.toLowerCase().includes(q) ||
        j.deviceId?.toLowerCase().includes(q) ||
        j.deviceTypeName?.toLowerCase().includes(q) ||
        j.unuCategoryName?.toLowerCase().includes(q) ||
        j.assignedOperator?.toLowerCase().includes(q),
    );
  }, [completedJobs, searchQuery]);

  return (
    <Paper withBorder p="md" radius="md" shadow="xs" className="bg-white dark:bg-slate-900 border-slate-200 dark:border-slate-800">
      <Stack gap="md">
        <Group justify="space-between" align="center" wrap="wrap" gap="sm">
          <TextInput
            placeholder={t(
              'landing.queues.searchPlaceholder',
              'Search by Job ID, Device Barcode, or UNU Category...',
            )}
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.currentTarget.value)}
            leftSection={<MagnifyingGlassIcon className="w-4 h-4 text-slate-400" />}
            size="sm"
            radius="md"
            className="w-full sm:w-80"
          />
        </Group>

        <Tabs value={currentTab} onChange={handleTabChange} color="brand" variant="pills" radius="md">
          <Tabs.List className="gap-2 pb-2">
            <Tabs.Tab
              value="active"
              leftSection={<PlayCircleIcon className="w-4 h-4" />}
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
              leftSection={<ShieldExclamationIcon className="w-4 h-4" />}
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
              leftSection={<CheckBadgeIcon className="w-4 h-4" />}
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
            <Text size="xs" c="dimmed" mb="xs">First 25 jobs in this live queue; search filters only these jobs.</Text>
            <ActiveJobsTable
              jobs={filteredActiveJobs}
              onResume={onResumeJob}
              onViewDetails={onViewJobDetails}
              emptyMessage={t('landing.queues.emptyActive', 'No active jobs in queue.')}
            />
          </Tabs.Panel>

          <Tabs.Panel value="escalations" pt="xs">
            <Text size="xs" c="dimmed" mb="xs">First 25 jobs in this live queue; search filters only these jobs.</Text>
            <EscalationsTable
              escalations={filteredEscalations}
              onReview={onReviewEscalation}
              emptyMessage={t('landing.queues.emptyEscalations', 'No pending escalations. All clear.')}
            />
          </Tabs.Panel>

          <Tabs.Panel value="completed" pt="xs">
            <Text size="xs" c="dimmed" mb="xs">First 25 jobs in this live queue; search filters only these jobs.</Text>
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
