import { useState } from 'react';
import { Alert, Button, Checkbox, Select, Stack, TextInput } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { ConfigurationRuleRead, RuleType } from '@api/model';

export interface DraftRuleFormData {
  ruleKey: string;
  ruleName: string;
  ruleType: RuleType;
  prompt: string;
  family: string;
  handlingInstructions: string;
  hazardousAnswer: string | null;
  safetyPriority: string | null;
  riskCharacteristicId: string | null;
  scrapOnFailure: boolean;
  photoRequired: boolean;
  fixable: boolean;
  correctiveAction: string;
}

export interface DraftRuleEditorProps {
  rule: ConfigurationRuleRead | 'new';
  createdRuleId: number | null;
  conflicted: boolean;
  saving: boolean;
  riskCharacteristics: Array<{ id: number; characteristic: string; code: string }>;
  defaultRuleType?: RuleType;
  defaultFamilyId?: number;
  onRuleTypeChange?: (v: RuleType) => void;
  setDirty: (v: boolean) => void;
  onSave: (data: DraftRuleFormData) => void;
}

export function DraftRuleEditor({
  rule,
  createdRuleId,
  conflicted,
  saving,
  riskCharacteristics,
  defaultRuleType = 'SAFETY_GATE',
  defaultFamilyId,
  onRuleTypeChange,
  setDirty,
  onSave,
}: DraftRuleEditorProps) {
  const { t } = useTranslation();

  const [ruleKey, setRuleKey] = useState(() => (rule === 'new' ? '' : rule.ruleKey));
  const [ruleName, setRuleName] = useState(() => (rule === 'new' ? '' : rule.displayName));
  const [ruleType, setRuleType] = useState<RuleType>(() =>
    rule === 'new' ? defaultRuleType : rule.ruleType,
  );
  const [prompt, setPrompt] = useState(() => (rule === 'new' ? '' : (rule.prompt ?? '')));
  const [limitToFamily, setLimitToFamily] = useState(() =>
    rule === 'new' ? true : rule.deviceFamilyId != null,
  );
  const [handlingInstructions, setHandlingInstructions] = useState(() =>
    rule === 'new' ? '' : (rule.handlingInstructions ?? ''),
  );
  const [hazardousAnswer, setHazardousAnswer] = useState<string | null>(() =>
    rule === 'new' ? null : (rule.hazardousAnswer ?? null),
  );
  const [safetyPriority, setSafetyPriority] = useState<string | null>(() =>
    rule === 'new' ? null : (rule.safetyPriority ?? null),
  );
  const [riskCharacteristicId, setRiskCharacteristicId] = useState<string | null>(() =>
    rule === 'new' || rule.riskCharacteristicId == null
      ? null
      : String(rule.riskCharacteristicId),
  );
  const [scrapOnFailure, setScrapOnFailure] = useState(() =>
    rule === 'new' ? false : !!rule.scrapOnFailure,
  );
  const [photoRequired, setPhotoRequired] = useState(() =>
    rule === 'new' ? false : !!rule.photoRequired,
  );
  const [fixable, setFixable] = useState(() => (rule === 'new' ? false : !!rule.fixable));
  const [correctiveAction, setCorrectiveAction] = useState(() =>
    rule === 'new' ? '' : (rule.correctiveAction ?? ''),
  );

  function markDirty() {
    setDirty(true);
  }

  return (
    <Stack>
      {createdRuleId && (
        <Alert color="yellow">{t('configuration.linkPending', { id: createdRuleId })}</Alert>
      )}
      <TextInput
        label={t('configuration.ruleKey')}
        disabled={rule !== 'new' || !!createdRuleId}
        value={ruleKey}
        onChange={(e) => {
          setRuleKey(e.currentTarget.value);
          markDirty();
        }}
      />
      <TextInput
        label={t('configuration.ruleName')}
        placeholder={ruleType === 'SAFETY_GATE' ? t('configuration.riskFactorPlaceholder', 'e.g. Power Cable Damage') : undefined}
        description={
          ruleType === 'SAFETY_GATE'
            ? t('configuration.riskFactorHeaderDesc', 'Short header about the risk factor being checked')
            : undefined
        }
        disabled={!!createdRuleId}
        value={ruleName}
        onChange={(e) => {
          setRuleName(e.currentTarget.value);
          markDirty();
        }}
      />
      <Select
        label={t('configuration.ruleType')}
        disabled={!!createdRuleId}
        value={ruleType}
        data={['SAFETY_GATE', 'INSPECTION_POINT', 'APPROVED_ACTION']}
        onChange={(v) => {
          if (v) {
            const nextType = v as RuleType;
            setRuleType(nextType);
            onRuleTypeChange?.(nextType);
            markDirty();
            if (nextType === 'SAFETY_GATE') {
              setPhotoRequired(false);
              setFixable(false);
              setCorrectiveAction('');
            } else if (nextType === 'INSPECTION_POINT') {
              setHazardousAnswer(null);
              setSafetyPriority(null);
              setScrapOnFailure(false);
              setRiskCharacteristicId(null);
            } else if (nextType === 'APPROVED_ACTION') {
              setHazardousAnswer(null);
              setSafetyPriority(null);
              setScrapOnFailure(false);
              setRiskCharacteristicId(null);
              setPhotoRequired(false);
              setFixable(false);
              setCorrectiveAction('');
            }
          }
        }}
      />
      <TextInput
        label={t('configuration.prompt', 'Prompt')}
        placeholder={ruleType === 'SAFETY_GATE' ? t('configuration.safetyQuestionPlaceholder', 'e.g. Is the power cable, plug, or battery connector damaged?') : undefined}
        description={
          ruleType === 'SAFETY_GATE'
            ? t('configuration.safetyQuestionDesc', 'Safety question presented to the operator')
            : undefined
        }
        disabled={!!createdRuleId}
        value={prompt}
        onChange={(e) => {
          setPrompt(e.currentTarget.value);
          markDirty();
        }}
      />
      <Checkbox
        label={t('configuration.limitToFamily', 'Limit to device family')}
        disabled={!!createdRuleId}
        checked={limitToFamily}
        onChange={(e) => {
          setLimitToFamily(e.currentTarget.checked);
          markDirty();
        }}
      />
      <TextInput
        label={t('configuration.handlingInstructions')}
        disabled={!!createdRuleId}
        value={handlingInstructions}
        onChange={(e) => {
          setHandlingInstructions(e.currentTarget.value);
          markDirty();
        }}
      />
      {ruleType === 'SAFETY_GATE' && (
        <>
          <Select
            label={t('configuration.hazardousAnswer')}
            clearable={false}
            disabled={!!createdRuleId}
            value={hazardousAnswer}
            data={['YES', 'NO']}
            onChange={(v) => {
              setHazardousAnswer(v);
              markDirty();
            }}
          />
          <Select
            label={t('configuration.safetyPriority')}
            clearable
            disabled={!!createdRuleId}
            value={safetyPriority}
            data={['NORMAL', 'URGENT']}
            onChange={(v) => {
              setSafetyPriority(v);
              markDirty();
            }}
          />
          <Select
            label={t('configuration.riskCharacteristic')}
            clearable
            disabled={!!createdRuleId}
            value={riskCharacteristicId}
            data={riskCharacteristics.map((rc) => ({
              value: String(rc.id),
              label: `${rc.characteristic} (${rc.code})`,
            }))}
            onChange={(v) => {
              setRiskCharacteristicId(v);
              markDirty();
            }}
          />
          <Checkbox
            label={t('configuration.scrapOnFailure')}
            disabled={!!createdRuleId}
            checked={scrapOnFailure}
            onChange={(e) => {
              setScrapOnFailure(e.currentTarget.checked);
              markDirty();
            }}
          />
        </>
      )}
      {ruleType === 'INSPECTION_POINT' && (
        <>
          <Checkbox
            label={t('configuration.photoRequired')}
            disabled={!!createdRuleId}
            checked={photoRequired}
            onChange={(e) => {
              setPhotoRequired(e.currentTarget.checked);
              markDirty();
            }}
          />
          <Checkbox
            label={t('configuration.fixable')}
            disabled={!!createdRuleId}
            checked={fixable}
            onChange={(e) => {
              setFixable(e.currentTarget.checked);
              markDirty();
            }}
          />
          {fixable && (
            <TextInput
              label={t('configuration.correctiveAction')}
              disabled={!!createdRuleId}
              value={correctiveAction}
              onChange={(e) => {
                setCorrectiveAction(e.currentTarget.value);
                markDirty();
              }}
            />
          )}
        </>
      )}
      <Button
        loading={saving}
        disabled={
          conflicted ||
          !ruleName.trim() ||
          (rule === 'new' && !ruleKey.trim()) ||
          (ruleType === 'SAFETY_GATE' && !hazardousAnswer)
        }
        onClick={() => {
          const targetFamilyId =
            rule !== 'new' && rule.deviceFamilyId != null
              ? rule.deviceFamilyId
              : defaultFamilyId;
          const family = limitToFamily && targetFamilyId != null ? String(targetFamilyId) : '';
          onSave({
            ruleKey,
            ruleName,
            ruleType,
            prompt,
            family,
            handlingInstructions,
            hazardousAnswer,
            safetyPriority,
            riskCharacteristicId,
            scrapOnFailure,
            photoRequired,
            fixable,
            correctiveAction,
          });
        }}
      >
        {createdRuleId ? t('configuration.retryLink') : t('configuration.saveRule')}
      </Button>
    </Stack>
  );
}
