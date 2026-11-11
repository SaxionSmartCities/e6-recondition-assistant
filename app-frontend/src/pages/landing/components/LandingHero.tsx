import React from 'react';
import { Container, Paper, Title, Text, Button, Group, Stack, SimpleGrid, ThemeIcon } from '@mantine/core';
import {
  ArrowRightIcon,
  ShieldCheckIcon,
  ClipboardDocumentCheckIcon,
  SparklesIcon,
} from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';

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
      icon: <SparklesIcon className="w-6 h-6" />,
      color: 'brand',
    },
    {
      id: 'safety-first',
      title: t('landing.features.safetyFirst', 'Safety Hard-Stops'),
      desc: t(
        'landing.features.safetyFirstDesc',
        'Deterministic safety gating with supervisor escalation protocols',
      ),
      icon: <ShieldCheckIcon className="w-6 h-6" />,
      color: 'danger',
    },
    {
      id: 'traceability',
      title: t('landing.features.traceability', 'Full Traceability'),
      desc: t(
        'landing.features.traceabilityDesc',
        'Immutable audit trails for circular economy certification',
      ),
      icon: <ClipboardDocumentCheckIcon className="w-6 h-6" />,
      color: 'secondary',
    },
  ];

  return (
    <Container size="lg" py="xl">
      <Stack gap="xl" align="center" className="text-center">
        {/* Main Hero Card */}
        <Paper
          withBorder
          p={{ base: 'lg', md: '2.5rem' }}
          radius="lg"
          shadow="md"
          className="w-full bg-gradient-to-b from-white to-slate-50 dark:from-slate-900 dark:to-slate-950 border-slate-200 dark:border-slate-800"
        >
          <Stack gap="md" align="center" maw={760} mx="auto">
            <span className="inline-flex items-center px-3 py-1 rounded-full text-xs font-semibold bg-brand-50 text-brand-700 dark:bg-brand-950 dark:text-brand-300 border border-brand-200 dark:border-brand-800">
              {t('applicationName', 'Reconditioning Assistant')} • Circular Economy Workflows
            </span>

            <Title
              order={1}
              className="text-3xl sm:text-4xl md:text-5xl font-extrabold tracking-tight text-slate-900 dark:text-white"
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
                rightSection={<ArrowRightIcon className="w-5 h-5" />}
                className="shadow-md hover:shadow-lg transition-all"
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
        <SimpleGrid cols={{ base: 1, sm: 3 }} spacing="lg" className="w-full text-left">
          {features.map((f) => (
            <Paper
              key={f.id}
              withBorder
              p="lg"
              radius="md"
              shadow="xs"
              className="bg-white/80 dark:bg-slate-900/80 backdrop-blur-sm border-slate-200 dark:border-slate-800"
            >
              <ThemeIcon color={f.color} variant="light" size="xl" radius="md" mb="md">
                {f.icon}
              </ThemeIcon>
              <Title order={4} className="text-lg font-bold text-slate-900 dark:text-white mb-1">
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
