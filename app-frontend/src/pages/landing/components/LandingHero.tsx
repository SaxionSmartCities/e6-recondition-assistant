import React from 'react';
import { Badge, Button, Container, Group, Paper, SimpleGrid, Stack, Text, ThemeIcon, Title } from '@mantine/core';
import {
  ArrowRightIcon,
  ShieldCheckIcon,
  ClipboardDocumentCheckIcon,
  SparklesIcon,
} from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import classes from '../landing.module.css';

export interface LandingHeroProps {
  onLogin: () => void;
  loading?: boolean;
}

export const LandingHero: React.FC<LandingHeroProps> = ({ onLogin, loading = false }) => {
  const { t } = useTranslation();

  const features = [
    {
      id: 'guided-workflows',
      title: t('landing.features.guidedWorkflows', 'Guided Workflows'),
      desc: t(
        'landing.features.guidedWorkflowsDesc',
        'Step-by-step non-technical guidance preventing human error',
      ),
      icon: <SparklesIcon width={24} height={24} />,
      color: 'brand',
    },
    {
      id: 'safety-first',
      title: t('landing.features.safetyFirst', 'Safety Hard-Stops'),
      desc: t(
        'landing.features.safetyFirstDesc',
        'Deterministic safety gating with supervisor escalation protocols',
      ),
      icon: <ShieldCheckIcon width={24} height={24} />,
      color: 'danger',
    },
    {
      id: 'traceability',
      title: t('landing.features.traceability', 'Full Traceability'),
      desc: t(
        'landing.features.traceabilityDesc',
        'Immutable audit trails for circular economy certification',
      ),
      icon: <ClipboardDocumentCheckIcon width={24} height={24} />,
      color: 'secondary',
    },
  ];

  return (
    <Container size="lg" py="xl">
      <Stack gap="xl" align="center" ta="center">
        {/* Main Hero Card */}
        <Paper
          withBorder
          p={{ base: 'lg', md: '2.5rem' }}
          radius="lg"
          shadow="md"
          w="100%" className={classes.heroCard}
        >
          <Stack gap="md" align="center" maw={760} mx="auto">
            <Badge color="brand" variant="light" size="lg" radius="xl" tt="none" fw={600}>
              {t('applicationName', 'Reconditioning Assistant')} • Circular Economy Workflows
            </Badge>

            <Title
              order={1}
              fz={{ base: '1.875rem', sm: '2.25rem', md: '3rem' }} fw={800} lts="-0.025em" c="bright"
            >
              {t('landing.heroTitle', 'Standardized, Traceable & Guided Reconditioning')}
            </Title>

            <Text size="lg" c="dimmed" maw={640}>
              {t(
                'landing.heroSubtitle',
                'Empowering repair operators and technicians with role-adaptive workflow guidance, safety hard-stops, and traceable quality verification.',
              )}
            </Text>

            <Group gap="md" mt="md" justify="center">
              <Button
                size="lg"
                color="brand"
                radius="md"
                onClick={onLogin}
                loading={loading}
                rightSection={<ArrowRightIcon width={20} height={20} />}
                className={classes.liftButton}
              >
                {t('landing.heroLoginCta', 'Sign In via Keycloak IAM')}
              </Button>
            </Group>

            <Text size="xs" c="dimmed" mt="xs">
              {t(
                'landing.heroGuestNotice',
                'Authenticate to access station workflows, technical diagnostics, and escalation queues.',
              )}
            </Text>
          </Stack>
        </Paper>

        {/* Feature Cards Grid */}
        <SimpleGrid cols={{ base: 1, sm: 3 }} spacing="lg" w="100%" ta="left">
          {features.map((f) => (
            <Paper
              key={f.id}
              withBorder
              p="lg"
              radius="md"
              shadow="xs"
              className={classes.frosted}
            >
              <ThemeIcon color={f.color} variant="light" size="xl" radius="md" mb="md">
                {f.icon}
              </ThemeIcon>
              <Title order={4} fz="lg" fw={700} c="bright" mb={4}>
                {f.title}
              </Title>
              <Text size="sm" c="dimmed">
                {f.desc}
              </Text>
            </Paper>
          ))}
        </SimpleGrid>
      </Stack>
    </Container>
  );
};

export default LandingHero;
