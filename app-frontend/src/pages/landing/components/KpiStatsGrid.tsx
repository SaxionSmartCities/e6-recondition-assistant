import React from 'react';
import { SimpleGrid, Paper, Group, Stack, Text, ThemeIcon, Skeleton } from '@mantine/core';
import { PlayIcon, CheckCircleIcon, ExclamationTriangleIcon } from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type { WorkflowDashboardStats } from '@api/model';
import classes from '../landing.module.css';

export interface KpiStatsGridProps {
  stats: WorkflowDashboardStats | null;
  loading?: boolean;
}

export const KpiStatsGrid: React.FC<KpiStatsGridProps> = ({ stats, loading = false }) => {
  const { t } = useTranslation();

  if (loading || !stats) {
    return (
      <SimpleGrid cols={{ base: 1, sm: 3 }} spacing="md">
        {[1, 2, 3].map((i) => (
          <Paper key={i} withBorder p="md" radius="md">
            <Skeleton height={20} width="60%" mb="xs" />
            <Skeleton height={36} width="40%" mb="xs" />
            <Skeleton height={12} width="80%" />
          </Paper>
        ))}
      </SimpleGrid>
    );
  }

  const escalated = stats.escalated > 0;

  return (
    <SimpleGrid cols={{ base: 1, sm: 3 }} spacing="md">
      <Paper withBorder p="md" radius="md" shadow="xs" className={classes.hoverCard}>
        <Group justify="space-between" align="flex-start">
          <Stack gap={2}>
            <Text size="xs" c="dimmed" fw={600} tt="uppercase">
              {t('landing.kpi.activeJobs', 'Active Jobs')}
            </Text>
            <Text size="xl" fw={700} fz={24} c="bright">
              {stats.active}
            </Text>
          </Stack>
          <ThemeIcon color="brand" variant="light" size="lg" radius="md">
            <PlayIcon width={20} height={20} />
          </ThemeIcon>
        </Group>
        <Text size="xs" c="dimmed" mt="xs">
          {t('landing.kpi.activeJobsHint', 'Open jobs, including escalated jobs')}
        </Text>
      </Paper>

      <Paper withBorder p="md" radius="md" shadow="xs" className={classes.hoverCard}>
        <Group justify="space-between" align="flex-start">
          <Stack gap={2}>
            <Text size="xs" c="dimmed" fw={600} tt="uppercase">
              {t('landing.kpi.closedJobs', 'Closed jobs (all outcomes)')}
            </Text>
            <Text size="xl" fw={700} fz={24} c="secondary">
              {stats.completed}
            </Text>
          </Stack>
          <ThemeIcon color="secondary" variant="light" size="lg" radius="md">
            <CheckCircleIcon width={20} height={20} />
          </ThemeIcon>
        </Group>
      </Paper>

      <Paper
        withBorder
        p="md"
        radius="md"
        shadow="xs"
        className={classes.hoverCard}
        style={escalated ? { borderColor: 'var(--mantine-color-danger-3)' } : undefined}
      >
        <Group justify="space-between" align="flex-start">
          <Stack gap={2}>
            <Text size="xs" c="dimmed" fw={600} tt="uppercase">
              {t('landing.kpi.escalationsPending', 'Escalations Pending')}
            </Text>
            <Text size="xl" fw={700} fz={24} c={escalated ? 'danger' : 'bright'}>
              {stats.escalated}
            </Text>
          </Stack>
          <ThemeIcon color={escalated ? 'danger' : 'gray'} variant="light" size="lg" radius="md">
            <ExclamationTriangleIcon width={20} height={20} />
          </ThemeIcon>
        </Group>
        <Text size="xs" c={escalated ? 'danger' : 'dimmed'} mt="xs" fw={escalated ? 600 : 400}>
          {t('landing.kpi.escalationsHint', 'Currently escalated jobs')}
        </Text>
      </Paper>
    </SimpleGrid>
  );
};

export default KpiStatsGrid;
