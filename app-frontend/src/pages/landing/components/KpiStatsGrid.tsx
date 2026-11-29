import React from 'react';
import { SimpleGrid, Paper, Group, Stack, Text, ThemeIcon, Progress, Skeleton } from '@mantine/core';
import {
  PlayIcon,
  CheckCircleIcon,
  ExclamationTriangleIcon,
  ChartBarIcon,
} from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type { ShopKpiStats } from '../../../models/landing';

export interface KpiStatsGridProps {
  stats: ShopKpiStats | null;
  loading?: boolean;
}

export const KpiStatsGrid: React.FC<KpiStatsGridProps> = ({ stats, loading = false }) => {
  const { t } = useTranslation();

  if (loading || !stats) {
    return (
      <SimpleGrid cols={{ base: 1, sm: 2, lg: 4 }} spacing="md">
        {[1, 2, 3, 4].map((i) => (
          <Paper key={i} withBorder p="md" radius="md">
            <Skeleton height={20} width="60%" mb="xs" />
            <Skeleton height={36} width="40%" mb="xs" />
            <Skeleton height={12} width="80%" />
          </Paper>
        ))}
      </SimpleGrid>
    );
  }

  return (
    <SimpleGrid cols={{ base: 1, sm: 2, lg: 4 }} spacing="md">
      {/* 1. Active Jobs */}
      <Paper
        withBorder
        p="md"
        radius="md"
        shadow="xs"
        className="transition-all hover:shadow-md bg-white dark:bg-slate-900 border-slate-200 dark:border-slate-800"
      >
        <Group justify="space-between" align="flex-start">
          <Stack gap={2}>
            <Text size="xs" c="dimmed" fw={600} tt="uppercase">
              {t('landing.kpi.activeJobs', 'Active Jobs')}
            </Text>
            <Text size="xl" fw={700} className="text-2xl text-slate-900 dark:text-white">
              {stats.activeJobsCount}
            </Text>
          </Stack>
          <ThemeIcon color="brand" variant="light" size="lg" radius="md">
            <PlayIcon className="w-5 h-5" />
          </ThemeIcon>
        </Group>
        <Text size="xs" c="dimmed" mt="xs">
          {t('landing.kpi.avgCycleTime', 'Avg Cycle Time')}:{' '}
          <span className="font-semibold text-slate-700 dark:text-slate-300">
            {stats.averageCycleTimeMinutes}m
          </span>
        </Text>
      </Paper>

      {/* 2. Completed Today */}
      <Paper
        withBorder
        p="md"
        radius="md"
        shadow="xs"
        className="transition-all hover:shadow-md bg-white dark:bg-slate-900 border-slate-200 dark:border-slate-800"
      >
        <Group justify="space-between" align="flex-start">
          <Stack gap={2}>
            <Text size="xs" c="dimmed" fw={600} tt="uppercase">
              {t('landing.kpi.completedToday', 'Completed Today')}
            </Text>
            <Text size="xl" fw={700} className="text-2xl text-secondary-600 dark:text-secondary-400">
              {stats.completedTodayCount}
            </Text>
          </Stack>
          <ThemeIcon color="secondary" variant="light" size="lg" radius="md">
            <CheckCircleIcon className="w-5 h-5" />
          </ThemeIcon>
        </Group>
        <Text size="xs" c="secondary.6" mt="xs" fw={500}>
          +100% safety verified
        </Text>
      </Paper>

      {/* 3. Escalations Pending */}
      <Paper
        withBorder
        p="md"
        radius="md"
        shadow="xs"
        className={`transition-all hover:shadow-md bg-white dark:bg-slate-900 ${
          stats.escalationsPendingCount > 0
            ? 'border-danger-300 dark:border-danger-900/50'
            : 'border-slate-200 dark:border-slate-800'
        }`}
      >
        <Group justify="space-between" align="flex-start">
          <Stack gap={2}>
            <Text size="xs" c="dimmed" fw={600} tt="uppercase">
              {t('landing.kpi.escalationsPending', 'Escalations Pending')}
            </Text>
            <Text
              size="xl"
              fw={700}
              className={`text-2xl ${
                stats.escalationsPendingCount > 0
                  ? 'text-danger-600 dark:text-danger-400'
                  : 'text-slate-900 dark:text-white'
              }`}
            >
              {stats.escalationsPendingCount}
            </Text>
          </Stack>
          <ThemeIcon
            color={stats.escalationsPendingCount > 0 ? 'danger' : 'gray'}
            variant="light"
            size="lg"
            radius="md"
          >
            <ExclamationTriangleIcon className="w-5 h-5" />
          </ThemeIcon>
        </Group>
        <Text
          size="xs"
          c={stats.escalationsPendingCount > 0 ? 'danger' : 'dimmed'}
          mt="xs"
          fw={stats.escalationsPendingCount > 0 ? 600 : 400}
        >
          {stats.escalationsPendingCount > 0 ? 'Requires supervisor review' : 'All clear'}
        </Text>
      </Paper>

      {/* 4. First-Pass Quality Yield */}
      <Paper
        withBorder
        p="md"
        radius="md"
        shadow="xs"
        className="transition-all hover:shadow-md bg-white dark:bg-slate-900 border-slate-200 dark:border-slate-800"
      >
        <Group justify="space-between" align="flex-start">
          <Stack gap={2}>
            <Text size="xs" c="dimmed" fw={600} tt="uppercase">
              {t('landing.kpi.firstPassYield', 'First-Pass Yield')}
            </Text>
            <Text size="xl" fw={700} className="text-2xl text-brand-600 dark:text-brand-400">
              {stats.firstPassYieldPercentage.toFixed(1)}%
            </Text>
          </Stack>
          <ThemeIcon color="brand" variant="light" size="lg" radius="md">
            <ChartBarIcon className="w-5 h-5" />
          </ThemeIcon>
        </Group>
        <Progress
          value={stats.firstPassYieldPercentage}
          size="sm"
          radius="xl"
          color="brand"
          mt="xs"
          aria-label={t('landing.kpi.firstPassYield', 'First-Pass Yield')}
        />
      </Paper>
    </SimpleGrid>
  );
};

export default KpiStatsGrid;
