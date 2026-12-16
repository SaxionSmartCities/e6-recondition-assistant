import { useCallback, useState } from 'react';
import {
  Button,
  Group,
  Paper,
  Select,
  Stack,
  Switch,
  Text,
  TextInput,
} from '@mantine/core';
import { MagnifyingGlassIcon } from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type { deviceTypesService } from '../../../../services/device-types.service';
import { fromResolvedWorkflowRule, RuleCard } from '../../components/RuleCard';
import { SectionCard } from '../../components/SectionCard';

export type EffectiveSection = NonNullable<
  Awaited<ReturnType<typeof deviceTypesService.getEffectiveConfiguration>>
>['sections'][number];

export interface EffectiveSectionsViewerProps {
  sections: EffectiveSection[];
}

export function EffectiveSectionsViewer({ sections }: EffectiveSectionsViewerProps) {
  const { t } = useTranslation();
  const [searchQuery, setSearchQuery] = useState('');
  const [ruleTypeFilter, setRuleTypeFilter] = useState('ALL');
  const [safetyCriticalOnly, setSafetyCriticalOnly] = useState(false);
  const [collapsedSections, setCollapsedSections] = useState<Record<string, boolean>>({});

  const handleExpandAll = useCallback(() => {
    setCollapsedSections({});
  }, []);

  const handleCollapseAll = useCallback(() => {
    const allCollapsed: Record<string, boolean> = {};
    for (const section of sections) {
      allCollapsed[section.occurrenceId] = true;
    }
    setCollapsedSections(allCollapsed);
  }, [sections]);

  const toggleSection = (occurrenceId: string) => {
    setCollapsedSections((prev) => ({
      ...prev,
      [occurrenceId]: !prev[occurrenceId],
    }));
  };

  const normalizedQuery = searchQuery.trim().toLowerCase();

  return (
    <>
      {sections.length > 0 && (
        <Paper withBorder p="sm" radius="md" shadow="xs">
          <Group justify="space-between" align="center" wrap="wrap" gap="md">
            <Group gap="sm" style={{ flex: 1, minWidth: 280 }} wrap="wrap">
              <TextInput
                placeholder={t('effectiveView.searchPlaceholder', 'Search sections and rules...')}
                leftSection={<MagnifyingGlassIcon style={{ width: 16, height: 16 }} />}
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.currentTarget.value)}
                style={{ minWidth: 220, flex: 1 }}
              />
              <Select
                value={ruleTypeFilter}
                onChange={(val) => setRuleTypeFilter(val ?? 'ALL')}
                data={[
                  { value: 'ALL', label: t('effectiveView.allRuleTypes', 'All rule types') },
                  {
                    value: 'SAFETY_GATE',
                    label: t('configuration.ruleTypes.SAFETY_GATE', 'Safety Gate'),
                  },
                  {
                    value: 'INSPECTION_POINT',
                    label: t('configuration.ruleTypes.INSPECTION_POINT', 'Inspection Point'),
                  },
                  {
                    value: 'APPROVED_ACTION',
                    label: t('configuration.ruleTypes.APPROVED_ACTION', 'Approved Action'),
                  },
                ]}
                style={{ width: 180 }}
              />
              <Switch
                label={t('effectiveView.urgentOnly', 'Safety critical only')}
                checked={safetyCriticalOnly}
                onChange={(e) => setSafetyCriticalOnly(e.currentTarget.checked)}
              />
            </Group>
            <Group gap="xs">
              <Button size="xs" variant="subtle" onClick={handleExpandAll}>
                {t('effectiveView.expandAll', 'Expand all')}
              </Button>
              <Button size="xs" variant="subtle" onClick={handleCollapseAll}>
                {t('effectiveView.collapseAll', 'Collapse all')}
              </Button>
            </Group>
          </Group>
        </Paper>
      )}

      {sections.length === 0 && <Text>{t('effectiveView.emptySections')}</Text>}

      {sections.map((section) => {
        const isCollapsed = !!collapsedSections[section.occurrenceId];
        const sectionMatches = normalizedQuery
          ? section.displayName.toLowerCase().includes(normalizedQuery) ||
            section.sectionKey.toLowerCase().includes(normalizedQuery)
          : false;

        const filteredRules = section.rules.filter((rule) => {
          if (ruleTypeFilter !== 'ALL' && rule.type !== ruleTypeFilter) return false;
          if (
            safetyCriticalOnly &&
            rule.safetyPriority !== 'URGENT' &&
            !rule.hazardousAnswer &&
            !rule.scrapOnFailure
          ) {
            return false;
          }
          if (normalizedQuery && !sectionMatches) {
            const matchName = rule.displayName.toLowerCase().includes(normalizedQuery);
            const matchId = rule.ruleId.toLowerCase().includes(normalizedQuery);
            const matchInst = rule.instructions?.toLowerCase().includes(normalizedQuery);
            if (!matchName && !matchId && !matchInst) return false;
          }
          return true;
        });

        return (
          <SectionCard
            key={section.occurrenceId}
            displayName={section.displayName}
            phase={section.phase}
            occurrenceId={section.occurrenceId}
            rulesCount={section.rules.length}
            scrapCutoff={section.scrapCutoff}
            escalationCutoff={section.escalationCutoff}
            scrapOnAllScoredRulesFail={section.scrapOnAllScoredRulesFail}
            isCollapsed={isCollapsed}
            onToggleCollapse={() => toggleSection(section.occurrenceId)}
          >
            <Stack gap="sm">
              {section.rules.length === 0 && <Text>{t('effectiveView.emptyRules')}</Text>}
              {section.rules.length > 0 && filteredRules.length === 0 && (
                <Text c="dimmed" fs="italic">
                  {t('effectiveView.noMatchingRules', 'No rules match the current filters.')}
                </Text>
              )}
              {filteredRules.map((rule) => (
                <RuleCard key={rule.ruleId} rule={fromResolvedWorkflowRule(rule)} />
              ))}
            </Stack>
          </SectionCard>
        );
      })}
    </>
  );
}
