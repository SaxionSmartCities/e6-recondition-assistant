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

export interface DraftSectionFormData {
  order: string;
  required: boolean;
  mode: OverrideMode;
  lowerCutoff: string;
  upperCutoff: string;
  resetCutoffs: boolean;
  scrapOnAllScoredRulesFail: boolean;
  ruleIds: number[];
  ruleWeights: Record<number, string>;
}

export interface DraftSectionEditorProps {
  section: ConfigurationVersionRead['sections'][number];
  isFamilySet: boolean;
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
  saving: boolean;
  setDirty: (v: boolean) => void;
  onSave: (data: DraftSectionFormData) => void;
  onOpenLinkModal?: () => void;
  externalRuleToLink?: { sectionId: number; ruleId: number } | null;
  onRuleIdsChange?: (ids: number[]) => void;
}

export function DraftSectionEditor({
  section,
  isFamilySet,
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
  saving,
  setDirty,
  onSave,
  onOpenLinkModal,
  externalRuleToLink,
  onRuleIdsChange,
}: DraftSectionEditorProps) {
  const { t } = useTranslation();
  const [selectedRule, setSelectedRule] = useState<string | null>(null);

  const [order, setOrder] = useState(() => String(section.sortOrder));
  const [required, setRequired] = useState(() => section.required);
  const [mode, setMode] = useState<OverrideMode>(() => section.overrideMode);
  const [lowerCutoff, setLowerCutoff] = useState(
    () => (section.scoreLowerCutoff != null ? String(section.scoreLowerCutoff) : ''),
  );
  const [upperCutoff, setUpperCutoff] = useState(
    () => (section.scoreUpperCutoff != null ? String(section.scoreUpperCutoff) : ''),
  );
  const [resetCutoffs, setResetCutoffs] = useState(false);
  const [scrapOnAllScoredRulesFail, setScrapOnAllScoredRulesFail] = useState(
    () => !!section.scrapOnAllScoredRulesFail,
  );
  const [ruleIds, setRuleIds] = useState<number[]>(() => section.rules.map((r) => r.rule.id));
  const [ruleWeights, setRuleWeights] = useState<Record<number, string>>(() => {
    const weights: Record<number, string> = {};
    section.rules.forEach((r) => {
      if (r.scoreWeight != null) {
        weights[r.rule.id] = String(r.scoreWeight);
      }
    });
    return weights;
  });
  const [localDirty, setLocalDirty] = useState(false);

  function markDirty() {
    setLocalDirty(true);
    setDirty(true);
  }

  const [prevExternalRule, setPrevExternalRule] = useState(externalRuleToLink);
  if (externalRuleToLink !== prevExternalRule) {
    setPrevExternalRule(externalRuleToLink);
    if (
      externalRuleToLink &&
      externalRuleToLink.sectionId === section.id &&
      !ruleIds.includes(externalRuleToLink.ruleId)
    ) {
      const next = [...ruleIds, externalRuleToLink.ruleId];
      setRuleIds(next);
      setLocalDirty(true);
    }
  }

  function moveRule(index: number, delta: number) {
    const target = index + delta;
    if (target < 0 || target >= ruleIds.length) return;
    const next = [...ruleIds];
    [next[index], next[target]] = [next[target], next[index]];
    setRuleIds(next);
    onRuleIdsChange?.(next);
    markDirty();
  }

  function removeRule(id: number) {
    const next = ruleIds.filter((item) => item !== id);
    setRuleIds(next);
    onRuleIdsChange?.(next);
    markDirty();
  }

  function linkRule(id: number) {
    if (!ruleIds.includes(id)) {
      const next = [...ruleIds, id];
      setRuleIds(next);
      onRuleIdsChange?.(next);
      markDirty();
    }
  }

  return (
    <Stack>
      <TextInput
        type="number"
        label={t('configuration.order')}
        value={order}
        onChange={(e) => {
          setOrder(e.currentTarget.value);
          markDirty();
        }}
      />
      <Checkbox
        label={t('configuration.required')}
        checked={required}
        onChange={(e) => {
          setRequired(e.currentTarget.checked);
          markDirty();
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
              markDirty();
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
            markDirty();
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
            markDirty();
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
          markDirty();
        }}
      />
      <Checkbox
        label={t('configuration.scrapOnAllScoredRulesFail')}
        checked={scrapOnAllScoredRulesFail}
        onChange={(e) => {
          setScrapOnAllScoredRulesFail(e.currentTarget.checked);
          markDirty();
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
                        markDirty();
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
          !localDirty ||
          !order.trim() ||
          !Number.isInteger(Number(order))
        }
        loading={saving}
        onClick={() =>
          onSave({
            order,
            required,
            mode,
            lowerCutoff,
            upperCutoff,
            resetCutoffs,
            scrapOnAllScoredRulesFail,
            ruleIds,
            ruleWeights,
          })
        }
      >
        {t('configuration.save')}
      </Button>
    </Stack>
  );
}
