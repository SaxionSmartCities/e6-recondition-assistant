import { ActionIcon, Badge, Group, Table, Text, Tooltip } from '@mantine/core';
import { TrashIcon } from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type { ConfigurationRuleRead, DeviceFamily, RiskCharacteristic, RuleType } from '@api/model';

function formatRiskCharacteristic(
  riskCharacteristicId?: number | null,
  riskCharacteristics?: RiskCharacteristic[],
) {
  if (riskCharacteristicId == null) return '—';
  const found = riskCharacteristics?.find((rc) => rc.id === riskCharacteristicId);
  return found ? `${found.characteristic}` : String(riskCharacteristicId);
}

function formatDeviceFamily(deviceFamilyId?: number | null, deviceFamilies?: DeviceFamily[]) {
  if (deviceFamilyId == null) return '—';
  const found = deviceFamilies?.find((df) => df.id === deviceFamilyId);
  return found?.displayName ?? String(deviceFamilyId);
}

export interface RulesTableProps {
  rules: ConfigurationRuleRead[];
  ruleType: RuleType;
  riskCharacteristics?: RiskCharacteristic[];
  deviceFamilies?: DeviceFamily[];
  onDeleteRule?: (rule: ConfigurationRuleRead) => void;
}

export function RulesTable({
  rules,
  ruleType,
  riskCharacteristics,
  deviceFamilies,
  onDeleteRule,
}: RulesTableProps) {
  const { t } = useTranslation();

  if (rules.length === 0) {
    return <Text>{t('ruleCatalog.empty')}</Text>;
  }

  return (
    <Table.ScrollContainer minWidth={1000}>
      <Table striped highlightOnHover verticalSpacing="xs">
        <Table.Thead>
          <Table.Tr>
            <Table.Th>{t('landing.escalationModal.ruleId', 'Rule ID')}</Table.Th>
            <Table.Th>{t('configuration.ruleName')}</Table.Th>
            <Table.Th>{t('configuration.prompt', 'Prompt')}</Table.Th>
            <Table.Th>{t('configuration.deviceFamily', 'Device family')}</Table.Th>
            {ruleType === 'SAFETY_GATE' && (
              <>
                <Table.Th>{t('configuration.riskCharacteristic', 'Risk characteristic')}</Table.Th>
                <Table.Th>{t('configuration.hazardousAnswer')}</Table.Th>
                <Table.Th>{t('configuration.safetyPriority')}</Table.Th>
                <Table.Th>{t('configuration.scrapOnFailure')}</Table.Th>
              </>
            )}
            {ruleType === 'INSPECTION_POINT' && (
              <>
                <Table.Th>{t('configuration.photoRequired')}</Table.Th>
                <Table.Th>{t('configuration.fixable')}</Table.Th>
                <Table.Th>{t('configuration.correctiveAction')}</Table.Th>
              </>
            )}
            <Table.Th>{t('configuration.handlingInstructions')}</Table.Th>
            <Table.Th>{t('ruleCatalog.recordVersion')}</Table.Th>
            <Table.Th>{t('ruleCatalog.actions', 'Actions')}</Table.Th>
          </Table.Tr>
        </Table.Thead>
        <Table.Tbody>
          {rules.map((rule) => (
            <Table.Tr key={rule.id}>
              <Table.Td>{rule.id}</Table.Td>
              <Table.Td miw={200}>
                <Tooltip label={rule.ruleKey} withArrow>
                  <Text span inherit>
                    {rule.displayName}
                  </Text>
                </Tooltip>
              </Table.Td>
              <Table.Td miw={300}>{rule.prompt ?? '—'}</Table.Td>
              <Table.Td>
                {rule.deviceFamilyId != null ? (
                  <Tooltip
                    label={String(rule.deviceFamilyId)}
                    withArrow
                    disabled={
                      formatDeviceFamily(rule.deviceFamilyId, deviceFamilies) ===
                      String(rule.deviceFamilyId)
                    }
                  >
                    <Text span inherit>
                      {formatDeviceFamily(rule.deviceFamilyId, deviceFamilies)}
                    </Text>
                  </Tooltip>
                ) : (
                  '—'
                )}
              </Table.Td>
              {ruleType === 'SAFETY_GATE' && (
                <>
                  <Table.Td>
                    {formatRiskCharacteristic(rule.riskCharacteristicId, riskCharacteristics)}
                  </Table.Td>
                  <Table.Td>{rule.hazardousAnswer ?? '—'}</Table.Td>
                  <Table.Td>{rule.safetyPriority ?? '—'}</Table.Td>
                  <Table.Td>
                    {rule.scrapOnFailure ? t('configuration.yes') : t('configuration.no')}
                  </Table.Td>
                </>
              )}
              {ruleType === 'INSPECTION_POINT' && (
                <>
                  <Table.Td>
                    {rule.photoRequired ? t('configuration.yes') : t('configuration.no')}
                  </Table.Td>
                  <Table.Td>
                    {rule.fixable ? t('configuration.yes') : t('configuration.no')}
                  </Table.Td>
                  <Table.Td>{rule.correctiveAction ?? '—'}</Table.Td>
                </>
              )}
              <Table.Td>{rule.handlingInstructions ?? '—'}</Table.Td>
              <Table.Td>{rule.recordVersion}</Table.Td>
              <Table.Td>
                <Group gap="xs" wrap="nowrap">
                  {rule.retired && (
                    <Badge color="gray" size="sm">
                      {t('ruleCatalog.retiredBadge', 'Retired')}
                    </Badge>
                  )}
                  {onDeleteRule && (
                    <ActionIcon
                      size="sm"
                      variant="subtle"
                      color="red"
                      onClick={() => onDeleteRule(rule)}
                      aria-label={t('ruleCatalog.removeRule', 'Remove rule')}
                    >
                      <TrashIcon className="h-4 w-4" />
                    </ActionIcon>
                  )}
                </Group>
              </Table.Td>
            </Table.Tr>
          ))}
        </Table.Tbody>
      </Table>
    </Table.ScrollContainer>
  );
}

export default RulesTable;
