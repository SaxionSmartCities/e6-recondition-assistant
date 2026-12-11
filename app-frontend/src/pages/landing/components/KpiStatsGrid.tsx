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
import classes from '../landing.module.css';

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
        className={classes.hoverCard}
      >
        <Group justify="space-between" align="flex-start">
          <Stack gap={2}>
            <Text size="xs" c="dimmed" fw={600} tt="uppercase">
              {t('landing.kpi.activeJobs', 'Active Jobs')}
            </Text>
            <Text size="xl" fw={700} fz={24} c="bright">
              {stats.activeJobsCount}
            </Text>
          </Stack>
          <ThemeIcon color="brand" variant="light" size="lg" radius="md">
            <PlayIcon width={20} height={20} />
          </ThemeIcon>
        </Group>
        <Text size="xs" c="dimmed" mt="xs">
          Demo average cycle time:{' '}
          <Text span fw={600} c="bright">
            {stats.averageCycleTimeMinutes}m
          </Text>
        </Text>
      </Paper>

      {/* 2. Completed Today */}
      <Paper
        withBorder
        p="md"
        radius="md"
        shadow="xs"
        className={classes.hoverCard}
      >
        <Group justify="space-between" align="flex-start">
          <Stack gap={2}>
            <Text size="xs" c="dimmed" fw={600} tt="uppercase">
              Closed jobs (all outcomes)
            </Text>
            <Text size="xl" fw={700} fz={24} c="secondary">
              {stats.completedTodayCount}
            </Text>
          </Stack>
          <ThemeIcon color="secondary" variant="light" size="lg" radius="md">
            <CheckCircleIcon width={20} height={20} />
          </ThemeIcon>
        </Group>
      </Paper>

      {/* 3. Escalations Pending */}
      <Paper
        withBorder
        p="md"
        radius="md"
        shadow="xs"
        className={classes.hoverCard}
        style={stats.escalationsPendingCount > 0 ? { borderColor: 'var(--mantine-color-danger-3)' } : undefined}
      >
        <Group justify="space-between" align="flex-start">
          <Stack gap={2}>
            <Text size="xs" c="dimmed" fw={600} tt="uppercase">
              {t('landing.kpi.escalationsPending', 'Escalations Pending')}
            </Text>
            <Text
              size="xl"
              fw={700}
              fz={24}
              c={stats.escalationsPendingCount > 0 ? 'danger' : 'bright'}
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
            <ExclamationTriangleIcon width={20} height={20} />
          </ThemeIcon>
        </Group>
        <Text
          size="xs"
          c={stats.escalationsPendingCount > 0 ? 'danger' : 'dimmed'}
          mt="xs"
          fw={stats.escalationsPendingCount > 0 ? 600 : 400}
        >
          Currently escalated jobs
        </Text>
      </Paper>

      {/* 4. First-Pass Quality Yield */}
      <Paper
        withBorder
        p="md"
        radius="md"
        shadow="xs"
        className={classes.hoverCard}
      >
        <Group justify="space-between" align="flex-start">
          <Stack gap={2}>
            <Text size="xs" c="dimmed" fw={600} tt="uppercase">
              Demo first-pass yield
            </Text>
            <Text size="xl" fw={700} fz={24} c="brand">
              {stats.firstPassYieldPercentage.toFixed(1)}%
            </Text>
          </Stack>
          <ThemeIcon color="brand" variant="light" size="lg" radius="md">
            <ChartBarIcon width={20} height={20} />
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
