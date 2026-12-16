import { Badge, Code, Group, Paper, Stack, Text, Tooltip } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type {
  ConfigurationRuleRead,
  ConfigurationSectionRuleRead,
  DeviceFamily,
  RiskCharacteristic,
} from '@api/model';

export function phaseColor(phase?: string | null): string {
  switch (phase) {
    case 'SAFETY_CHECK':
      return 'orange';
    case 'INSPECTION':
      return 'blue';
    case 'ACTION':
      return 'teal';
    default:
      return 'gray';
  }
}

export function ruleTypeColor(type?: string | null): string {
  switch (type) {
    case 'SAFETY_GATE':
      return 'red';
    case 'INSPECTION_POINT':
      return 'blue';
    case 'APPROVED_ACTION':
      return 'teal';
    default:
      return 'gray';
  }
}

export interface DisplayRule {
  id?: string | number;
  ruleKey?: string;
  ruleId?: string;
  displayName: string;
  ruleType: string;
  weight?: number | null;
  instructions?: string | null;
  prompt?: string | null;
  hazardousAnswer?: string | null;
  safetyPriority?: string | null;
  scrapOnFailure?: boolean | null;
  handlingInstructions?: string | null;
  photoRequired?: boolean | null;
  fixable?: boolean | null;
  correctiveAction?: string | null;
  deviceFamily?: string | null;
  deviceFamilyId?: number | null;
  riskCharacteristic?: string | null;
  recordVersion?: number | null;
  retired?: boolean | null;
}

export interface ResolvedWorkflowRuleLike {
  ruleId: string;
  displayName: string;
  type: string;
  instructions?: string | null;
  weight?: number | null;
  hazardousAnswer?: string | null;
  safetyPriority?: string | null;
  scrapOnFailure?: boolean | null;
  handlingInstructions?: string | null;
}

export function fromResolvedWorkflowRule(rule: ResolvedWorkflowRuleLike): DisplayRule {
  return {
    id: rule.ruleId,
    ruleKey: rule.ruleId,
    ruleId: rule.ruleId,
    displayName: rule.displayName,
    ruleType: rule.type,
    weight: rule.weight,
    instructions: rule.instructions,
    hazardousAnswer: rule.hazardousAnswer,
    safetyPriority: rule.safetyPriority,
    scrapOnFailure: rule.scrapOnFailure,
    handlingInstructions: rule.handlingInstructions,
  };
}

export function fromConfigurationSectionRule(
  sectionRule: ConfigurationSectionRuleRead,
): DisplayRule {
  const item = sectionRule.rule;
  return {
    id: item.id,
    ruleKey: item.ruleKey,
    ruleId: item.ruleKey,
    displayName: item.displayName,
    ruleType: item.ruleType,
    weight: sectionRule.scoreWeight,
    instructions: item.prompt,
    prompt: item.prompt,
    hazardousAnswer: item.hazardousAnswer,
    safetyPriority: item.safetyPriority,
    scrapOnFailure: item.scrapOnFailure,
    handlingInstructions: item.handlingInstructions,
    photoRequired: item.photoRequired,
    fixable: item.fixable,
    correctiveAction: item.correctiveAction,
  };
}

export function formatRiskCharacteristic(
  riskCharacteristicId?: number | null,
  riskCharacteristics?: RiskCharacteristic[],
): string | null {
  if (riskCharacteristicId == null) return null;
  const found = riskCharacteristics?.find((rc) => rc.id === riskCharacteristicId);
  return found ? `${found.characteristic}` : String(riskCharacteristicId);
}

export function formatDeviceFamily(
  deviceFamilyId?: number | null,
  deviceFamilies?: DeviceFamily[],
): string | null {
  if (deviceFamilyId == null) return null;
  const found = deviceFamilies?.find((df) => df.id === deviceFamilyId);
  return found?.displayName ?? String(deviceFamilyId);
}

export function fromConfigurationRule(
  rule: ConfigurationRuleRead,
  riskCharacteristics?: RiskCharacteristic[],
  deviceFamilies?: DeviceFamily[],
): DisplayRule {
  return {
    id: rule.id,
    ruleKey: rule.ruleKey,
    ruleId: rule.ruleKey,
    displayName: rule.displayName,
    ruleType: rule.ruleType,
    prompt: rule.prompt,
    instructions: rule.prompt,
    hazardousAnswer: rule.hazardousAnswer,
    safetyPriority: rule.safetyPriority,
    scrapOnFailure: rule.scrapOnFailure,
    photoRequired: rule.photoRequired,
    fixable: rule.fixable,
    correctiveAction: rule.correctiveAction,
    handlingInstructions: rule.handlingInstructions,
    deviceFamily: formatDeviceFamily(rule.deviceFamilyId, deviceFamilies),
    deviceFamilyId: rule.deviceFamilyId,
    riskCharacteristic: formatRiskCharacteristic(rule.riskCharacteristicId, riskCharacteristics),
    retired: rule.retired,
    recordVersion: rule.recordVersion,
  };
}

export interface RuleCardProps {
  rule: DisplayRule;
  inlineKey?: boolean;
  actions?: React.ReactNode;
}

export function RuleCard({ rule, inlineKey = false, actions }: RuleCardProps) {
  const { t } = useTranslation();
  const key = rule.ruleKey ?? rule.ruleId;
  const instructionsText = rule.instructions ?? rule.prompt;

  return (
    <Paper withBorder p="sm" radius="sm">
      <Stack gap="xs">
        <Group justify="space-between" align="flex-start" wrap="wrap">
          <Stack gap={2}>
            <Group gap="xs" align="center" wrap="wrap">
              <Tooltip label={key} withArrow disabled={!key}>
                <Text fw={600}>
                  {rule.displayName}
                  {inlineKey && key ? ` (${key})` : ''}
                </Text>
              </Tooltip>
              {rule.id != null && (
                <Badge variant="outline" color="gray" size="xs">
                  ID: {rule.id}
                </Badge>
              )}
              {rule.retired && (
                <Badge color="gray" size="xs">
                  {t('ruleCatalog.retiredBadge', 'Retired')}
                </Badge>
              )}
            </Group>
            {!inlineKey && key ? (
              <Text size="xs" c="dimmed">
                {t('configuration.ruleKey')}: <Code>{key}</Code>
              </Text>
            ) : null}
          </Stack>
          <Group gap="xs" wrap="wrap" align="center">
            {rule.ruleType ? (
              <Badge color={ruleTypeColor(rule.ruleType)} variant="filled">
                {t('configuration.ruleType')}: {rule.ruleType}
              </Badge>
            ) : null}
            {rule.weight != null ? (
              <Badge variant="outline" color="gray">
                {t('configuration.ruleWeight', { weight: rule.weight })}
              </Badge>
            ) : null}
            {rule.deviceFamily ? (
              <Badge variant="light" color="indigo">
                <Tooltip
                  label={String(rule.deviceFamilyId)}
                  withArrow
                  disabled={
                    !rule.deviceFamilyId || rule.deviceFamily === String(rule.deviceFamilyId)
                  }
                >
                  <Text span inherit>
                    {rule.deviceFamily}
                  </Text>
                </Tooltip>
              </Badge>
            ) : null}
            {rule.riskCharacteristic ? (
              <Badge color="orange" variant="light">
                {rule.riskCharacteristic}
              </Badge>
            ) : null}
            {rule.hazardousAnswer ? (
              <Badge color="red" variant="outline">
                Hazardous answer: {rule.hazardousAnswer}
              </Badge>
            ) : null}
            {rule.safetyPriority ? (
              <Badge
                color={rule.safetyPriority === 'URGENT' ? 'red' : 'blue'}
                variant={rule.safetyPriority === 'URGENT' ? 'filled' : 'light'}
              >
                Safety priority: {rule.safetyPriority}
              </Badge>
            ) : null}
            {rule.scrapOnFailure ? (
              <Badge color="red" variant="filled">
                {t('effectiveView.scrapOnFailure', 'Scrap on failure')}
              </Badge>
            ) : null}
            {rule.photoRequired ? (
              <Badge color="blue" variant="outline">
                {t('configuration.photoRequired')}: {t('configuration.yes')}
              </Badge>
            ) : null}
            {rule.fixable ? (
              <Badge color="teal" variant="outline">
                {t('configuration.fixable')}: {t('configuration.yes')}
                {rule.correctiveAction ? ` (${rule.correctiveAction})` : ''}
              </Badge>
            ) : rule.correctiveAction ? (
              <Badge color="teal" variant="outline">
                {t('configuration.correctiveAction')}: {rule.correctiveAction}
              </Badge>
            ) : null}
            {rule.recordVersion != null ? (
              <Badge variant="outline" color="gray" size="xs">
                {t('ruleCatalog.recordVersion', 'Version')}: {rule.recordVersion}
              </Badge>
            ) : null}
            {actions}
          </Group>
        </Group>

        {instructionsText ? (
          <Paper withBorder p="xs" bg="var(--mantine-color-gray-0)" radius="xs">
            <Text size="sm">{instructionsText}</Text>
          </Paper>
        ) : null}

        {rule.handlingInstructions ? (
          <Text size="xs" c="red.8" fw={500}>
            {rule.handlingInstructions}
          </Text>
        ) : null}
      </Stack>
    </Paper>
  );
}
