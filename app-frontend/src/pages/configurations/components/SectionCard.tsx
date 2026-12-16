import React from 'react';
import { Badge, Button, Card, Code, Group, Stack, Title } from '@mantine/core';
import { ChevronDownIcon, ChevronUpIcon } from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import { phaseColor } from './RuleCard';

export interface SectionCardProps {
  displayName: string;
  sortOrder?: number | null;
  required?: boolean | null;
  overrideMode?: string | null;
  phase?: string | null;
  occurrenceId?: string | null;
  rulesCount: number;
  scrapCutoff?: number | null;
  escalationCutoff?: number | null;
  scoreLowerCutoff?: number | null;
  scoreUpperCutoff?: number | null;
  scrapOnAllScoredRulesFail?: boolean | null;
  booleanCutoffFormat?: 'boolean' | 'yesNo';
  isCollapsed?: boolean;
  onToggleCollapse?: () => void;
  children?: React.ReactNode;
}

export function SectionCard({
  displayName,
  sortOrder,
  required,
  overrideMode,
  phase,
  occurrenceId,
  rulesCount,
  scrapCutoff,
  escalationCutoff,
  scoreLowerCutoff,
  scoreUpperCutoff,
  scrapOnAllScoredRulesFail,
  booleanCutoffFormat = 'boolean',
  isCollapsed = false,
  onToggleCollapse,
  children,
}: SectionCardProps) {
  const { t } = useTranslation();

  return (
    <Card withBorder radius="md" p="md" shadow="xs">
      <Stack gap="md">
        <Group justify="space-between" align="flex-start" wrap="wrap">
          <Group gap="sm" wrap="wrap">
            <Title order={3}>{displayName}</Title>
            {sortOrder != null && (
              <Badge variant="outline" color="gray">
                {t('configuration.order', 'Order')}: {sortOrder}
              </Badge>
            )}
            {phase ? (
              <Badge color={phaseColor(phase)} variant="light">
                Phase: {phase}
              </Badge>
            ) : null}
            {occurrenceId ? <Code>{occurrenceId}</Code> : null}
            {overrideMode ? (
              <Badge variant="light" color="violet">
                {t('configuration.mode', 'Mode')}: {overrideMode}
              </Badge>
            ) : null}
            {required != null && (
              <Badge variant="light" color={required ? 'blue' : 'gray'}>
                {t('configuration.required', 'Required')}:{' '}
                {t(required ? 'configuration.yes' : 'configuration.no')}
              </Badge>
            )}
            <Badge variant="outline" color="gray">
              {rulesCount} {t('configuration.rules', 'Rules')}
            </Badge>
          </Group>
          <Group gap="xs" wrap="wrap">
            {scrapCutoff != null ? (
              <Badge color="red" variant="light">
                Scrap cutoff: {scrapCutoff}
              </Badge>
            ) : null}
            {escalationCutoff != null ? (
              <Badge color="yellow" variant="light">
                Escalation cutoff: {escalationCutoff}
              </Badge>
            ) : null}
            {(scoreLowerCutoff != null || scoreUpperCutoff != null) && (
              <Badge color="yellow" variant="light">
                {t('configuration.scoreCutoffs', 'Score cutoffs')}:{' '}
                {scoreLowerCutoff ?? '—'} – {scoreUpperCutoff ?? '—'}
              </Badge>
            )}
            {scrapOnAllScoredRulesFail != null ? (
              <Badge color="gray" variant="light">
                {t('configuration.scrapOnAllScoredRulesFail', 'Scrap on all scored rules fail')}:{' '}
                {booleanCutoffFormat === 'yesNo'
                  ? t(scrapOnAllScoredRulesFail ? 'configuration.yes' : 'configuration.no')
                  : String(scrapOnAllScoredRulesFail)}
              </Badge>
            ) : null}
            {onToggleCollapse ? (
              <Button
                variant="subtle"
                size="xs"
                onClick={onToggleCollapse}
                rightSection={
                  isCollapsed ? (
                    <ChevronDownIcon style={{ width: 14, height: 14 }} />
                  ) : (
                    <ChevronUpIcon style={{ width: 14, height: 14 }} />
                  )
                }
              >
                {isCollapsed
                  ? t('effectiveView.expand', 'Expand')
                  : t('effectiveView.collapse', 'Collapse')}
              </Button>
            ) : null}
          </Group>
        </Group>

        {!isCollapsed && children}
      </Stack>
    </Card>
  );
}
