import React from 'react';
import {
  Badge,
  Box,
  Button,
  Group,
  Paper,
  SimpleGrid,
  Stack,
  Text,
  ThemeIcon,
  Title,
} from '@mantine/core';
import {
  QrCodeIcon,
  PlayIcon,
  WrenchScrewdriverIcon,
  ShieldExclamationIcon,
  AdjustmentsHorizontalIcon,
} from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type { RolePerspective } from '../role-perspective';
import classes from '../landing.module.css';

export interface QuickActionGridProps {
  perspective: RolePerspective;
  onOpenIntake: () => void;
  onResumeActiveJob: () => void;
  onOpenTechQueue: () => void;
  onOpenEscalations: () => void;
  onOpenConfigurations?: () => void;
  activeJobCount?: number;
  escalationCount?: number;
  techReviewCount?: number;
}

interface QuickActionItem {
  id: string;
  title: string;
  desc: string;
  icon: React.ReactNode;
  color: string;
  buttonText: string;
  onClick: () => void;
  primary: boolean;
  badge?: string;
}

export const QuickActionGrid: React.FC<QuickActionGridProps> = ({
  perspective,
  onOpenIntake,
  onResumeActiveJob,
  onOpenTechQueue,
  onOpenEscalations,
  onOpenConfigurations,
  activeJobCount = 0,
  escalationCount = 0,
  techReviewCount = 0,
}) => {
  const { t } = useTranslation();

  // Action definitions
  const intakeAction = {
    id: 'intake',
    title: t('landing.actions.scanIntake', 'Scan / Intake Device'),
    desc: t(
      'landing.actions.scanIntakeDesc',
      'Barcode intake and automatic UNU-category classification',
    ),
    icon: <QrCodeIcon width={24} height={24} />,
    color: 'brand',
    buttonText: t('landing.actions.scanIntake', 'Scan / Intake Device'),
    onClick: onOpenIntake,
    primary: perspective === 'OPERATOR',
  };

  const resumeAction = {
    id: 'resume',
    title: t('landing.actions.resumeJob', 'Resume In-Progress'),
    desc: t(
      'landing.actions.resumeJobDesc',
      'Continue active station workflow without interruption',
    ),
    icon: <PlayIcon width={24} height={24} />,
    color: 'secondary',
    buttonText: t('landing.actions.resumeJob', 'Resume In-Progress'),
    badge: activeJobCount > 0 ? `${activeJobCount} shown` : undefined,
    onClick: onResumeActiveJob,
    primary: perspective === 'OPERATOR' || perspective === 'TECHNICIAN',
  };

  const techReviewQueueAction = {
    id: 'techQueue',
    title: t('landing.actions.techQueue', 'Technical Diagnostics Queue'),
    desc: t(
      'landing.actions.techQueueDesc',
      'Hardware repairs, component replacements & test benches',
    ),
    icon: <WrenchScrewdriverIcon width={24} height={24} />,
    color: 'secondary',
    buttonText: t('landing.queues.actionDiagnose', 'Diagnose Devices'),
    badge: techReviewCount > 0 ? `${techReviewCount} shown` : undefined,
    onClick: onOpenTechQueue,
    primary: perspective === 'TECHNICIAN',
  };

  const techEscalationQueueAction = {
    id: 'escalations',
    title: t('landing.actions.supervisorReview', 'Escalation & Hard-Stops'),
    desc: t(
      'landing.actions.supervisorReviewDesc',
      'Urgent safety override approvals and scrap resolutions',
    ),
    icon: <ShieldExclamationIcon width={24} height={24} />,
    color: 'danger',
    buttonText: t('landing.queues.actionReview', 'Review & Resolve'),
    badge: escalationCount > 0 ? `${escalationCount} shown` : undefined,
    onClick: onOpenEscalations,
    primary: perspective === 'TECHNICIAN',
  };

  const supervisorConfigAction: QuickActionItem = {
    id: 'configurations',
    title: t('landing.actions.configurations', 'Configuration Rules'),
    desc: t(
      'landing.actions.configurationsDesc',
      'Inspect layered JSON workflow parameters & safety limits',
    ),
    icon: <AdjustmentsHorizontalIcon width={24} height={24} />,
    color: 'slate',
    buttonText: t('landing.actions.configurations', 'Configuration Rules'),
    onClick: onOpenConfigurations || onOpenIntake,
    primary: perspective === 'SUPERVISOR',
  };

  let actions: QuickActionItem[] = [intakeAction, resumeAction];

  if (perspective === 'TECHNICIAN') {
    actions = [intakeAction, techEscalationQueueAction, techReviewQueueAction];
  } else if (perspective === 'SUPERVISOR') {
    actions = [
      intakeAction,
      techEscalationQueueAction,
      techReviewQueueAction,
      supervisorConfigAction,
    ];
  }

  return (
    <SimpleGrid cols={{ base: 1, sm: 2, lg: actions.length > 3 ? 4 : 3 }} spacing="md">
      {actions.map((act) => (
        <Paper
          key={act.id}
          withBorder
          p="lg"
          radius="md"
          shadow="xs"
          className={classes.hoverCard}
          display="flex"
          style={{ flexDirection: 'column', justifyContent: 'space-between' }}
        >
          <Stack gap="sm" mb="md">
            <Group justify="space-between" align="center">
              <ThemeIcon color={act.color} variant="light" size="xl" radius="md">
                {act.icon}
              </ThemeIcon>
              {act.badge && (
                <Badge color={act.color} variant="filled" size="sm">
                  {act.badge}
                </Badge>
              )}
            </Group>

            <Box>
              <Title order={4} fz="md" fw={700} c="bright">
                {act.title}
              </Title>
              <Text size="xs" c="dimmed" mt={4} lineClamp={2}>
                {act.desc}
              </Text>
            </Box>
          </Stack>

          <Button
            color={act.color}
            variant={act.primary ? 'filled' : 'light'}
            radius="md"
            size="sm"
            fullWidth
            onClick={act.onClick}
          >
            {act.buttonText}
          </Button>
        </Paper>
      ))}
    </SimpleGrid>
  );
};

export default QuickActionGrid;
