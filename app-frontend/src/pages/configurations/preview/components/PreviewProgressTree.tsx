import { useEffect, useRef } from 'react';
import {
  Badge,
  Card,
  Divider,
  Group,
  Paper,
  ScrollArea,
  Stack,
  Text,
  ThemeIcon,
  Title,
} from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { WorkflowPreviewCreated, WorkflowPreviewState } from '@api/model';
import classes from '../styles/PreviewProgressTree.module.css';

export interface PreviewProgressTreeProps {
  snapshot: WorkflowPreviewCreated['snapshot'];
  state: WorkflowPreviewState;
  eventCount: number;
}

export function PreviewProgressTree({ snapshot, state, eventCount }: PreviewProgressTreeProps) {
  const { t } = useTranslation();
  const activeSectionRef = useRef<HTMLDivElement | null>(null);
  const activeRuleRef = useRef<HTMLDivElement | null>(null);
  const prevOccurrenceIdRef = useRef(state.cursor?.occurrenceId);

  useEffect(() => {
    const isNewSection = prevOccurrenceIdRef.current !== state.cursor?.occurrenceId;
    prevOccurrenceIdRef.current = state.cursor?.occurrenceId;

    if (isNewSection && activeSectionRef.current) {
      activeSectionRef.current.scrollIntoView?.({
        behavior: 'smooth',
        block: 'nearest',
      });
    } else if (activeRuleRef.current) {
      activeRuleRef.current.scrollIntoView?.({
        behavior: 'smooth',
        block: 'nearest',
      });
    }
  }, [state.cursor?.occurrenceId, state.cursor?.ruleId]);

  const getStatusColor = (status: string) => {
    switch (status) {
      case 'IN_PROGRESS':
        return 'blue';
      case 'COMPLETED':
      case 'REPAIRED':
        return 'teal';
      case 'ON_HOLD':
      case 'IN_REPAIR':
        return 'orange';
      case 'ESCALATED':
      case 'SCRAPPED':
      case 'FAILED':
      case 'TERMINATED':
        return 'red';
      default:
        return 'gray';
    }
  };

  return (
    <Stack gap="md" className={classes.sidebar}>
      {/* Provenance Card */}
      <Card withBorder radius="md" p="md" shadow="xs">
        <Stack gap="xs">
          <Group justify="space-between" align="center">
            <Title order={2} size="h4">
              {t('preview.provenance')}
            </Title>
            <Badge color="blue" variant="light" size="sm">
              Snapshot v{snapshot.formatVersion}
            </Badge>
          </Group>
          <Stack gap={2}>
            {snapshot.sourceConfigurations.map((source) => (
              <Text key={source.id} size="sm">
                {source.configurationSet.displayName}: {source.versionNumber}
              </Text>
            ))}
          </Stack>

          <Divider my="xs" />

          {/* Simulation State Summary */}
          <Stack gap={4}>
            <Group justify="space-between">
              <Text size="sm">
                {t('preview.status')}:{' '}
                {t(`preview.values.${state.status}`, { defaultValue: state.status })}
              </Text>
              <Badge color={getStatusColor(state.status)} size="sm">
                {t(`preview.values.${state.status}`, { defaultValue: state.status })}
              </Badge>
            </Group>

            {state.priority && (
              <Text size="sm">
                {t('preview.priority')}:{' '}
                {t(`preview.values.${state.priority}`, { defaultValue: state.priority })}
              </Text>
            )}

            {state.intendedDisposition && (
              <Text size="sm">
                {t('preview.disposition')}:{' '}
                {t(`preview.values.${state.intendedDisposition}`, {
                  defaultValue: state.intendedDisposition,
                })}
              </Text>
            )}

            <Text size="xs" c="dimmed" mt={4}>
              {t('preview.acceptedEvents', { count: eventCount })}
            </Text>
          </Stack>
        </Stack>
      </Card>

      {/* Progress & Simulated Outcomes Tree */}
      <Card withBorder radius="md" p="md" shadow="xs">
        <Stack gap="sm">
          <Group justify="space-between" align="center">
            <Title order={2} size="h4">
              {t('preview.outcomes')}
            </Title>
            <Badge variant="outline" color="gray" size="sm">
              {snapshot.sections.length} {snapshot.sections.length === 1 ? 'Section' : 'Sections'}
            </Badge>
          </Group>

          <ScrollArea.Autosize
            mah={{ base: 450, md: 'max(360px, calc(100vh - 400px))' }}
            offsetScrollbars
            scrollbarSize={8}
            scrollbars="y"
            type="auto"
            data-testid="preview-outcomes-scroll-area"
          >
            <Stack gap="md" pr={4}>
              {snapshot.sections.map((s, i) => {
                const isCurrentSection = state.cursor?.occurrenceId === s.occurrenceId;
                const hasScore = !!state.scores[i];

                return (
                  <Paper
                    key={s.occurrenceId}
                    ref={isCurrentSection ? activeSectionRef : undefined}
                    withBorder
                    p="sm"
                    radius="md"
                    style={{
                      borderColor: isCurrentSection ? 'var(--mantine-color-blue-4)' : undefined,
                      backgroundColor: isCurrentSection
                        ? 'var(--mantine-color-blue-0)'
                        : undefined,
                    }}
                  >
                    <Stack gap="xs">
                      <Group justify="space-between" align="center" wrap="nowrap">
                        <div>
                          <Text fw={600} size="sm">
                            {s.displayName}
                          </Text>
                          <Group gap={4} mt={2}>
                            <Badge size="xs" variant="light" color="blue">
                              {t(`preview.values.${s.phase}`, { defaultValue: s.phase })}
                            </Badge>
                            {(s.scrapCutoff != null || s.escalationCutoff != null) && (
                              <Text size="xs" c="dimmed">
                                Cutoffs: {s.scrapCutoff != null ? `Scrap ≤ ${s.scrapCutoff}` : ''}
                                {s.scrapCutoff != null && s.escalationCutoff != null ? ' | ' : ''}
                                {s.escalationCutoff != null ? `Escalate < ${s.escalationCutoff}` : ''}
                              </Text>
                            )}
                          </Group>
                        </div>
                        {isCurrentSection && (
                          <Badge size="xs" color="blue" variant="filled">
                            Active
                          </Badge>
                        )}
                      </Group>

                      <Stack gap={4} mt="xs">
                        {s.rules.map((r, j) => {
                          const isCurrentRule =
                            isCurrentSection && state.cursor?.ruleId === r.ruleId;
                          const outcome = state.outcomes[i]?.[j];

                          return (
                            <Paper
                              key={r.ruleId}
                              ref={isCurrentRule ? activeRuleRef : undefined}
                              p={6}
                              radius="sm"
                              withBorder={isCurrentRule}
                              style={{
                                backgroundColor: isCurrentRule
                                  ? 'var(--mantine-color-white)'
                                  : 'transparent',
                                borderColor: isCurrentRule
                                  ? 'var(--mantine-color-blue-5)'
                                  : undefined,
                              }}
                            >
                              <Group justify="space-between" align="center" wrap="nowrap">
                                <Group gap="xs" wrap="nowrap" flex={1} miw={0}>
                                  {outcome === 'PASS' ? (
                                    <ThemeIcon size={20} radius="xl" color="teal" variant="light">
                                      ✓
                                    </ThemeIcon>
                                  ) : outcome === 'FAIL' ? (
                                    <ThemeIcon size={20} radius="xl" color="danger" variant="light">
                                      ⚠
                                    </ThemeIcon>
                                  ) : (
                                    <ThemeIcon size={20} radius="xl" color="gray" variant="subtle">
                                      •
                                    </ThemeIcon>
                                  )}
                                  <Text
                                    size="sm"
                                    fw={outcome ? 600 : 400}
                                    c={
                                      outcome === 'PASS'
                                        ? 'teal'
                                        : outcome === 'FAIL'
                                          ? 'red'
                                          : undefined
                                    }
                                    truncate
                                  >
                                    {r.displayName}:{' '}
                                    {outcome
                                      ? t(`preview.values.${outcome}`, {
                                          defaultValue: outcome ?? '',
                                        })
                                      : t('preview.notAnswered')}
                                  </Text>
                                </Group>
                                {isCurrentRule && (
                                  <Badge size="xs" color="blue" variant="dot">
                                    Current
                                  </Badge>
                                )}
                              </Group>
                            </Paper>
                          );
                        })}
                      </Stack>

                      {hasScore && (
                        <Group justify="space-between" mt="xs" pt="xs" style={{ borderTop: '1px solid var(--mantine-color-gray-2)' }}>
                          <Text size="xs" fw={600}>
                            {t('preview.score')}: {state.scores[i]?.numerator} /{' '}
                            {state.scores[i]?.denominator}
                          </Text>
                        </Group>
                      )}
                    </Stack>
                  </Paper>
                );
              })}
            </Stack>
          </ScrollArea.Autosize>
        </Stack>
      </Card>
    </Stack>
  );
}

export default PreviewProgressTree;
