import { useState } from 'react';
import { Button, Checkbox, Group, Select, Stack, Table, Text, TextInput } from '@mantine/core';
import { LinkIcon } from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type {
  ConfigurationRuleRead,
  ConfigurationVersionRead,
  OverrideMode,
} from '@api/model';
import { Message, ruleTypeForPhase } from './configurationShared';

export interface DraftSectionEditorProps {
  section: ConfigurationVersionRead['sections'][number];
  isFamilySet: boolean;
  order: string;
  setOrder: (v: string) => void;
  required: boolean;
  setRequired: (v: boolean) => void;
  mode: OverrideMode;
  setMode: (v: OverrideMode) => void;
  lowerCutoff: string;
  setLowerCutoff: (v: string) => void;
  upperCutoff: string;
  setUpperCutoff: (v: string) => void;
  resetCutoffs: boolean;
  setResetCutoffs: (v: boolean) => void;
  scrapOnAllScoredRulesFail: boolean;
  setScrapOnAllScoredRulesFail: (v: boolean) => void;
  ruleIds: number[];
  ruleWeights: Record<number, string>;
  setRuleWeights: (v: Record<number, string>) => void;
  moveRule: (index: number, delta: number) => void;
  removeRule: (id: number) => void;
  linkRule: (id: number) => void;
  catalogRules: ConfigurationRuleRead[];
  catalogError: unknown;
  reloadCatalog: () => void;
  deviceOrFamilyError: unknown;
  reloadDeviceOrFamily: () => void;
  effectiveFamilyId: number | undefined;
  scopeType: string | undefined;
  organizationId: number | undefined;
  sectionPhaseType: string | undefined;
  conflicted: boolean;
  dirty: boolean;
  saving: boolean;
  setDirty: (v: boolean) => void;
  onSave: () => void;
  onOpenLinkModal?: () => void;
}

export function DraftSectionEditor({
  section,
  isFamilySet,
  order,
  setOrder,
  required,
  setRequired,
  mode,
  setMode,
  lowerCutoff,
  setLowerCutoff,
  upperCutoff,
  setUpperCutoff,
  resetCutoffs,
  setResetCutoffs,
  scrapOnAllScoredRulesFail,
  setScrapOnAllScoredRulesFail,
  ruleIds,
  ruleWeights,
  setRuleWeights,
  moveRule,
  removeRule,
  linkRule,
  catalogRules,
  catalogError,
  reloadCatalog,
  deviceOrFamilyError,
  reloadDeviceOrFamily,
  effectiveFamilyId,
  scopeType,
  organizationId,
  sectionPhaseType,
  conflicted,
  dirty,
  saving,
  setDirty,
  onSave,
  onOpenLinkModal,
}: DraftSectionEditorProps) {
  const { t } = useTranslation();
  const [selectedRule, setSelectedRule] = useState<string | null>(null);

  return (
    <Stack>
      <TextInput
        type="number"
        label={t('configuration.order')}
        value={order}
        onChange={(e) => {
          setOrder(e.currentTarget.value);
          setDirty(true);
        }}
      />
      <Checkbox
        label={t('configuration.required')}
        checked={required}
        onChange={(e) => {
          setRequired(e.currentTarget.checked);
          setDirty(true);
        }}
      />
      {isFamilySet ? (
        <Text size="sm" c="dimmed">
          {t('configuration.baseSection')}
        </Text>
      ) : (
        <Select
          label={t('configuration.mode')}
          value={mode}
          data={['REPLACE', 'MERGE']}
          onChange={(v) => {
            if (v) {
              setMode(v as OverrideMode);
              setDirty(true);
            }
          }}
        />
      )}
      <Group grow>
        <TextInput
          type="number"
          min={0}
          max={10}
          step={0.1}
          label={t('configuration.scoreLowerCutoff')}
          value={lowerCutoff}
          disabled={resetCutoffs}
          onChange={(e) => {
            setLowerCutoff(e.currentTarget.value);
            setDirty(true);
          }}
        />
        <TextInput
          type="number"
          min={0}
          max={10}
          step={0.1}
          label={t('configuration.scoreUpperCutoff')}
          value={upperCutoff}
          disabled={resetCutoffs}
          onChange={(e) => {
            setUpperCutoff(e.currentTarget.value);
            setDirty(true);
          }}
        />
      </Group>
      <Checkbox
        label={t('configuration.resetScoreCutoffs')}
        checked={resetCutoffs}
        onChange={(e) => {
          setResetCutoffs(e.currentTarget.checked);
          if (e.currentTarget.checked) {
            setLowerCutoff('');
            setUpperCutoff('');
          }
          setDirty(true);
        }}
      />
      <Checkbox
        label={t('configuration.scrapOnAllScoredRulesFail')}
        checked={scrapOnAllScoredRulesFail}
        onChange={(e) => {
          setScrapOnAllScoredRulesFail(e.currentTarget.checked);
          setDirty(true);
        }}
      />
      {ruleIds.length > 0 && (
        <Table.ScrollContainer minWidth={480}>
          <Table withTableBorder withRowBorders verticalSpacing="xs">
            <Table.Thead>
              <Table.Tr>
                <Table.Th>{t('configuration.rule', 'Rule')}</Table.Th>
                <Table.Th style={{ width: 140 }}>{t('configuration.scoreWeight')}</Table.Th>
                <Table.Th style={{ width: 280, textAlign: 'right' }}>
                  {t('configuration.actions', 'Actions')}
                </Table.Th>
              </Table.Tr>
            </Table.Thead>
            <Table.Tbody>
              {ruleIds.map((id, index) => (
                <Table.Tr key={id}>
                  <Table.Td>
                    <Text size="sm" fw={500}>
                      {section.rules.find((r) => r.rule.id === id)?.rule.displayName ??
                        catalogRules.find((r) => r.id === id)?.displayName ??
                        id}
                    </Text>
                  </Table.Td>
                  <Table.Td>
                    <TextInput
                      style={{ width: 120 }}
                      size="xs"
                      type="number"
                      min={0}
                      max={10}
                      step={0.1}
                      placeholder={t('configuration.scoreWeight')}
                      value={ruleWeights[id] ?? ''}
                      onChange={(e) => {
                        setRuleWeights({ ...ruleWeights, [id]: e.currentTarget.value });
                        setDirty(true);
                      }}
                    />
                  </Table.Td>
                  <Table.Td>
                    <Group gap="xs" justify="flex-end" wrap="nowrap">
                      <Button
                        size="xs"
                        variant="default"
                        style={{ minWidth: 85 }}
                        disabled={index === 0}
                        onClick={() => moveRule(index, -1)}
                      >
                        {t('configuration.up')}
                      </Button>
                      <Button
                        size="xs"
                        variant="default"
                        style={{ minWidth: 85 }}
                        disabled={index === ruleIds.length - 1}
                        onClick={() => moveRule(index, 1)}
                      >
                        {t('configuration.down')}
                      </Button>
                      <Button
                        size="xs"
                        color="red"
                        variant="light"
                        onClick={() => {
                          removeRule(id);
                        }}
                      >
                        {t('configuration.removeRule')}
                      </Button>
                    </Group>
                  </Table.Td>
                </Table.Tr>
              ))}
            </Table.Tbody>
          </Table>
        </Table.ScrollContainer>
      )}
      {onOpenLinkModal && (
        <Group justify="flex-start">
          <Button
            variant="light"
            leftSection={<LinkIcon className="h-4 w-4" />}
            onClick={onOpenLinkModal}
          >
            {t('configuration.browseCatalog', 'Browse Catalog & Link...')}
          </Button>
        </Group>
      )}
      <Group align="end">
        <Select
          label={t('configuration.existingRule')}
          value={selectedRule}
          onChange={setSelectedRule}
          data={catalogRules
            .filter(
              (item) =>
                (item.deviceFamilyId == null ||
                  (effectiveFamilyId != null &&
                    item.deviceFamilyId === effectiveFamilyId)) &&
                (item.organizationId == null ||
                  (scopeType === 'ORGANIZATION' &&
                    item.organizationId === organizationId)) &&
                item.ruleType ===
                  ruleTypeForPhase(sectionPhaseType) &&
                !ruleIds.includes(item.id),
            )
            .map((item) => ({
              value: String(item.id),
              label: `${item.displayName} (${item.ruleKey})`,
            }))}
        />
        <Button
          disabled={!selectedRule}
          onClick={() => {
            if (selectedRule && !ruleIds.includes(Number(selectedRule))) {
              linkRule(Number(selectedRule));
            }
            setSelectedRule(null);
          }}
        >
          {t('configuration.linkRule')}
        </Button>
      </Group>
      <Message error={catalogError} retry={reloadCatalog} />
      <Message
        error={deviceOrFamilyError}
        retry={reloadDeviceOrFamily}
      />
      <Button
        disabled={
          conflicted ||
          !dirty ||
          !order.trim() ||
          !Number.isInteger(Number(order))
        }
        loading={saving}
        onClick={onSave}
      >
        {t('configuration.save')}
      </Button>
    </Stack>
  );
}
