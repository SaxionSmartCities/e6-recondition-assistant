import { useMemo, useState } from 'react';
import {
  Badge,
  Button,
  Card,
  Checkbox,
  Group,
  Modal,
  ScrollArea,
  Select,
  Stack,
  Text,
  TextInput,
} from '@mantine/core';
import { MagnifyingGlassIcon, PlusIcon } from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type { ConfigurationRuleRead } from '@api/model';
import { ruleTypeForPhase } from '../../utils/ruleMapping';

export interface LinkCatalogRuleModalProps {
  opened: boolean;
  onClose: () => void;
  sectionTitle?: string;
  sectionPhaseType?: string;
  catalogRules: ConfigurationRuleRead[];
  alreadyLinkedRuleIds: number[];
  effectiveFamilyId?: number;
  scopeType?: string;
  organizationId?: number;
  onLinkRule: (ruleId: number) => void;
}

export function LinkCatalogRuleModal({
  opened,
  onClose,
  sectionTitle,
  sectionPhaseType,
  catalogRules,
  alreadyLinkedRuleIds,
  effectiveFamilyId,
  scopeType,
  organizationId,
  onLinkRule,
}: LinkCatalogRuleModalProps) {
  const { t } = useTranslation();
  const defaultRuleType = ruleTypeForPhase(sectionPhaseType);
  const [search, setSearch] = useState('');
  const [selectedType, setSelectedType] = useState<string>(defaultRuleType ?? 'ALL');
  const [compatibleOnly, setCompatibleOnly] = useState(true);

  // Filter rules based on search, type, and compatibility
  const filteredRules = useMemo(() => {
    return catalogRules.filter((rule) => {
      // 1. Text search
      if (search.trim()) {
        const query = search.toLowerCase();
        const matchName = rule.displayName?.toLowerCase().includes(query);
        const matchKey = rule.ruleKey?.toLowerCase().includes(query);
        const matchPrompt = rule.prompt?.toLowerCase().includes(query);
        if (!matchName && !matchKey && !matchPrompt) {
          return false;
        }
      }

      // 2. Rule type filter
      if (selectedType !== 'ALL' && rule.ruleType !== selectedType) {
        return false;
      }

      // 3. Compatibility filter
      if (compatibleOnly) {
        if (rule.deviceFamilyId != null && effectiveFamilyId != null && rule.deviceFamilyId !== effectiveFamilyId) {
          return false;
        }
        if (rule.organizationId != null && (scopeType !== 'ORGANIZATION' || rule.organizationId !== organizationId)) {
          return false;
        }
      }

      return true;
    });
  }, [catalogRules, search, selectedType, compatibleOnly, effectiveFamilyId, scopeType, organizationId]);

  return (
    <Modal
      opened={opened}
      onClose={onClose}
      title={
        <Group gap="xs">
          <Text fw={600} size="lg">
            {t('configuration.linkRuleModalTitle', 'Link Rule from Catalog')}
          </Text>
          {sectionTitle && (
            <Badge variant="light" size="sm">
              {sectionTitle}
            </Badge>
          )}
        </Group>
      }
      size="xl"
    >
      <Stack gap="md">
        <TextInput
          leftSection={<MagnifyingGlassIcon className="h-4 w-4 text-gray-500" />}
          placeholder={t(
            'configuration.searchCatalogRules',
            'Search rules by name, key, or prompt...',
          )}
          value={search}
          onChange={(e) => setSearch(e.currentTarget.value)}
          aria-label={t('configuration.searchCatalogRules', 'Search rules by name, key, or prompt...')}
        />

        <Group justify="space-between" align="center" wrap="wrap">
          <Select
            label={t('configuration.ruleType', 'Rule type')}
            value={selectedType}
            onChange={(val) => setSelectedType(val || 'ALL')}
            data={[
              { value: 'ALL', label: t('configuration.allRuleTypes', 'All rule types') },
              { value: 'SAFETY_GATE', label: t('configuration.ruleTypes.SAFETY_GATE', 'Safety Gate') },
              {
                value: 'INSPECTION_POINT',
                label: t('configuration.ruleTypes.INSPECTION_POINT', 'Inspection Point'),
              },
              {
                value: 'APPROVED_ACTION',
                label: t('configuration.ruleTypes.APPROVED_ACTION', 'Approved Action'),
              },
            ]}
            style={{ width: 220 }}
          />

          <Checkbox
            label={t('configuration.filterCompatibleOnly', 'Show compatible rules only')}
            checked={compatibleOnly}
            onChange={(e) => setCompatibleOnly(e.currentTarget.checked)}
            mt="lg"
          />
        </Group>

        <ScrollArea.Autosize
          mah="calc(80vh - 240px)"
          offsetScrollbars
          type="auto"
        >
          <Stack gap="sm" pr="xs">
            {filteredRules.length === 0 ? (
              <Text c="dimmed" ta="center" py="xl">
                {t('configuration.noMatchingCatalogRules', 'No matching rules found in catalog.')}
              </Text>
            ) : (
              filteredRules.map((rule) => {
                const isLinked = alreadyLinkedRuleIds.includes(rule.id);
                const typeColor =
                  rule.ruleType === 'SAFETY_GATE'
                    ? 'red'
                    : rule.ruleType === 'INSPECTION_POINT'
                      ? 'blue'
                      : 'teal';

                return (
                  <Card key={rule.id} withBorder p="sm" radius="sm" style={{ flexShrink: 0 }}>
                    <Group justify="space-between" align="flex-start" wrap="nowrap">
                      <Stack gap={4} style={{ flex: 1, minWidth: 0 }}>
                        <Group gap="xs" align="center" wrap="wrap">
                          <Text fw={600} size="sm">
                            {rule.displayName}
                          </Text>
                          <Badge size="xs" color={typeColor}>
                            {t(`configuration.ruleTypes.${rule.ruleType}`, rule.ruleType)}
                          </Badge>
                          <Text size="xs" c="dimmed">
                            ({rule.ruleKey})
                          </Text>
                          {rule.deviceFamilyId != null && (
                            <Badge size="xs" variant="outline" color="indigo">
                              {t('configuration.deviceFamily', 'Family')} #{rule.deviceFamilyId}
                            </Badge>
                          )}
                        </Group>

                        {rule.prompt && (
                          <Text size="xs" c="dimmed" fs="italic">
                            "{rule.prompt}"
                          </Text>
                        )}

                        <Group gap="xs" mt={2} wrap="wrap">
                          {rule.ruleType === 'SAFETY_GATE' && rule.hazardousAnswer && (
                            <Badge size="xs" variant="light" color="red">
                              {t('configuration.hazardousAnswer', 'Hazardous')}: {rule.hazardousAnswer}
                            </Badge>
                          )}
                          {rule.ruleType === 'SAFETY_GATE' && rule.safetyPriority && (
                            <Badge size="xs" variant="light" color="orange">
                              {t('configuration.safetyPriority', 'Priority')}: {rule.safetyPriority}
                            </Badge>
                          )}
                          {rule.scrapOnFailure && (
                            <Badge size="xs" variant="light" color="red">
                              {t('configuration.scrapOnFailure', 'Scrap on fail')}
                            </Badge>
                          )}
                          {rule.photoRequired && (
                            <Badge size="xs" variant="light" color="cyan">
                              {t('configuration.photoRequired', 'Photo req.')}
                            </Badge>
                          )}
                          {rule.fixable && (
                            <Badge size="xs" variant="light" color="green">
                              {t('configuration.fixable', 'Fixable')}
                            </Badge>
                          )}
                          {rule.correctiveAction && (
                            <Text size="xs" c="dimmed">
                              {t('configuration.correctiveAction', 'Action')}: {rule.correctiveAction}
                            </Text>
                          )}
                          {rule.handlingInstructions && (
                            <Text size="xs" c="dimmed">
                              {t('configuration.handlingInstructions', 'Handling')}: {rule.handlingInstructions}
                            </Text>
                          )}
                        </Group>
                      </Stack>

                      <Group gap="xs" align="center" style={{ flexShrink: 0 }} mt={2}>
                        {isLinked ? (
                          <Badge color="gray" variant="filled">
                            {t('configuration.alreadyLinked', 'Already linked')}
                          </Badge>
                        ) : (
                          <Button
                            size="xs"
                            variant="light"
                            leftSection={<PlusIcon className="h-3.5 w-3.5" />}
                            onClick={() => onLinkRule(rule.id)}
                          >
                            {t('configuration.linkRule', 'Link rule')}
                          </Button>
                        )}
                      </Group>
                    </Group>
                  </Card>
                );
              })
            )}
          </Stack>
        </ScrollArea.Autosize>

        <Group justify="flex-end" mt="sm">
          <Button variant="default" onClick={onClose}>
            {t('close', 'Close')}
          </Button>
        </Group>
      </Stack>
    </Modal>
  );
}
